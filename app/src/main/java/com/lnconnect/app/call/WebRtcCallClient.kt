package com.lnconnect.app.call

import android.content.Context
import com.lnconnect.app.data.api.IceServerDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

// Ukuran sensor kamera berorientasi lanskap; WebRTC memutar sendiri ke potret.
private const val CAPTURE_WIDTH = 1280
private const val CAPTURE_HEIGHT = 720
private const val CAPTURE_FPS = 30

@Singleton
class WebRtcCallClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var initialized = false
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrackInternal: VideoTrack? = null

    private var effectsProcessor: VideoEffectsProcessor? = null
    private var videoEffects = VideoEffects()

    fun setVideoEffects(effects: VideoEffects) {
        videoEffects = effects
        effectsProcessor?.effects = effects
    }

    private var videoSender: RtpSender? = null
    private var fxChannel: DataChannel? = null

    // Emote & filter wajah dikirim lewat data channel, jadi server tidak perlu diubah.
    private val _fxMessages = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val fxMessages: SharedFlow<String> = _fxMessages.asSharedFlow()

    private val _fxReady = MutableStateFlow(false)
    val fxReady: StateFlow<Boolean> = _fxReady.asStateFlow()

    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _iceState = MutableStateFlow(PeerConnection.IceConnectionState.NEW)
    val iceState: StateFlow<PeerConnection.IceConnectionState> = _iceState.asStateFlow()

    fun getEglContext(): EglBase.Context? {
        ensureFactory()
        return eglBase?.eglBaseContext
    }

    @Synchronized
    private fun ensureFactory() {
        if (initialized && factory != null && eglBase != null) return
        val egl = EglBase.create()
        eglBase = egl

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )

        val adm = JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        audioDeviceModule = adm

        val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()

        initialized = true
    }

    fun startPeerSession(
        iceServersDto: List<IceServerDto>,
        isVideo: Boolean,
        isCaller: Boolean,
        onLocalSdp: (SessionDescription) -> Unit,
        onLocalIce: (IceCandidate) -> Unit,
        onIceConnected: () -> Unit,
        onIceFailed: () -> Unit
    ) {
        closePeerSession()
        ensureFactory()
        val pcFactory = factory ?: return
        val egl = eglBase ?: return

        hasRemoteDescription = false
        synchronized(pendingRemoteIce) { pendingRemoteIce.clear() }

        val rtcIceServers = iceServersDto.flatMap { dto ->
            dto.urls.map { url ->
                val builder = PeerConnection.IceServer.builder(url)
                if (!dto.username.isNullOrBlank()) builder.setUsername(dto.username)
                if (!dto.credential.isNullOrBlank()) builder.setPassword(dto.credential)
                builder.createIceServer()
            }
        }.ifEmpty {
            listOf(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer())
        }

        val rtcConfig = PeerConnection.RTCConfiguration(rtcIceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceCandidatePoolSize = 4
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                if (newState != null) {
                    _iceState.value = newState
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> onIceConnected()
                        PeerConnection.IceConnectionState.FAILED -> onIceFailed()
                        else -> Unit
                    }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null) {
                    onLocalIce(candidate)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    _remoteVideoTrack.value = track
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? VideoTrack
                if (track != null) {
                    _remoteVideoTrack.value = track
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() as? VideoTrack
                if (track != null) {
                    _remoteVideoTrack.value = track
                }
            }
        }) ?: return

        peerConnection = pc
        openFxChannel(pc)

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val aSource = pcFactory.createAudioSource(audioConstraints)
        audioSource = aSource
        val aTrack = pcFactory.createAudioTrack("LN_AUDIO_0", aSource).apply {
            setEnabled(true)
        }
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("LN_STREAM"))

        if (isVideo) {
            setupLocalVideo(pcFactory, egl, pc)
        } else if (isCaller) {
            // Siapkan jalur video kosong agar panggilan suara bisa beralih ke video
            // tanpa negosiasi ulang.
            videoSender = pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                    listOf("LN_STREAM")
                )
            )?.sender
        }

        if (isCaller) {
            createOffer(onLocalSdp)
        }
    }

    private fun setupLocalVideo(
        pcFactory: PeerConnectionFactory,
        egl: EglBase,
        pc: PeerConnection?
    ) {
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return

        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        videoCapturer = capturer

        val sth = SurfaceTextureHelper.create("LNCaptureThread", egl.eglBaseContext)
        surfaceTextureHelper = sth

        val vSource = pcFactory.createVideoSource(capturer.isScreencast)
        videoSource = vSource
        val processor = VideoEffectsProcessor(sth.handler).also { it.effects = videoEffects }
        effectsProcessor = processor
        vSource.setVideoProcessor(processor)
        capturer.initialize(sth, context, vSource.capturerObserver)
        runCatching { capturer.startCapture(CAPTURE_WIDTH, CAPTURE_HEIGHT, CAPTURE_FPS) }

        val vTrack = pcFactory.createVideoTrack("LN_VIDEO_0", vSource).apply {
            setEnabled(true)
        }
        localVideoTrackInternal = vTrack
        _localVideoTrack.value = vTrack
        val existing = videoSender
        if (existing != null) {
            existing.setTrack(vTrack, false)
            tuneVideoSender(existing)
        } else if (pc != null) {
            val sender = pc.addTrack(vTrack, listOf("LN_STREAM"))
            videoSender = sender
            tuneVideoSender(sender)
        }
    }

    // Bitrate cukup untuk 720p; saat jaringan lemah, turunkan secara seimbang agar tetap mulus.
    private fun tuneVideoSender(sender: RtpSender) {
        runCatching {
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
            params.encodings.forEach {
                it.maxBitrateBps = 2_500_000
                it.maxFramerate = CAPTURE_FPS
            }
            sender.parameters = params
        }
    }

    private fun createOffer(onLocalSdp: (SessionDescription) -> Unit) {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        onLocalSdp(desc)
                    }
                }, desc)
            }
        }, constraints)
    }

    fun handleRemoteOfferAndCreateAnswer(
        sdpString: String,
        onLocalAnswer: (SessionDescription) -> Unit
    ) {
        val pc = peerConnection ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpString)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteDescription = true
                flushPendingIce()
                attachVideoTransceiver(pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                onLocalAnswer(answerDesc)
                            }
                        }, answerDesc)
                    }
                }, constraints)
            }
        }, remoteDesc)
    }

    fun setRemoteAnswer(sdpString: String) {
        val pc = peerConnection ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdpString)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteDescription = true
                flushPendingIce()
            }
        }, remoteDesc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateStr: String) {
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        if (!hasRemoteDescription) {
            synchronized(pendingRemoteIce) {
                pendingRemoteIce.add(candidate)
            }
            return
        }
        peerConnection?.addIceCandidate(candidate)
    }

    private fun flushPendingIce() {
        val items: List<IceCandidate>
        synchronized(pendingRemoteIce) {
            items = pendingRemoteIce.toList()
            pendingRemoteIce.clear()
        }
        items.forEach { peerConnection?.addIceCandidate(it) }
    }

    fun setMicMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    private fun attachVideoTransceiver(pc: PeerConnection) {
        val transceiver = pc.transceivers.firstOrNull {
            it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
        } ?: return
        transceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
        videoSender = transceiver.sender
    }

    private fun openFxChannel(pc: PeerConnection) {
        val init = DataChannel.Init().apply {
            negotiated = true
            id = 1
        }
        val channel = pc.createDataChannel("ln_fx", init) ?: return
        fxChannel = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() {
                _fxReady.value = runCatching { channel.state() == DataChannel.State.OPEN }
                    .getOrDefault(false)
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                _fxMessages.tryEmit(String(bytes, Charsets.UTF_8))
            }
        })
    }

    fun sendFx(message: String) {
        val channel = fxChannel ?: return
        runCatching {
            if (channel.state() == DataChannel.State.OPEN) {
                channel.send(DataChannel.Buffer(ByteBuffer.wrap(message.toByteArray()), false))
            }
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (enabled && videoCapturer == null) {
            // Kamera dinyalakan di tengah panggilan suara.
            val pcFactory = factory ?: return
            val egl = eglBase ?: return
            setupLocalVideo(pcFactory, egl, peerConnection)
            return
        }
        localVideoTrackInternal?.setEnabled(enabled)
        if (enabled) {
            runCatching { videoCapturer?.startCapture(CAPTURE_WIDTH, CAPTURE_HEIGHT, CAPTURE_FPS) }
        } else {
            runCatching { videoCapturer?.stopCapture() }
        }
    }

    fun switchCamera(onDone: (Boolean) -> Unit = {}) {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                onDone(isFrontCamera)
            }

            override fun onCameraSwitchError(errorDescription: String?) = Unit
        })
    }

    @Synchronized
    fun closePeerSession() {
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        _iceState.value = PeerConnection.IceConnectionState.CLOSED
        hasRemoteDescription = false
        synchronized(pendingRemoteIce) { pendingRemoteIce.clear() }

        _fxReady.value = false
        runCatching { fxChannel?.unregisterObserver() }
        runCatching { fxChannel?.close() }
        runCatching { fxChannel?.dispose() }
        fxChannel = null
        videoSender = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        // Sumber daya GL harus dilepas di thread kamera, sebelum thread itu ditutup.
        effectsProcessor?.let { processor ->
            surfaceTextureHelper?.handler?.post { runCatching { processor.release() } }
        }
        effectsProcessor = null
        videoEffects = VideoEffects()

        runCatching { localVideoTrackInternal?.dispose() }
        localVideoTrackInternal = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
    }
}

private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(p0: String?) = Unit
    override fun onSetFailure(p0: String?) = Unit
}
