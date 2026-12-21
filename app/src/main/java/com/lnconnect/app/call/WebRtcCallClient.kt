package com.lnconnect.app.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import org.webrtc.ScreenCapturerAndroid
import android.content.Intent
import android.media.projection.MediaProjection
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
import java.lang.reflect.Modifier
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

// Ukuran sensor kamera berorientasi lanskap; WebRTC memutar sendiri ke potret.
private const val CAPTURE_WIDTH = 960
private const val CAPTURE_HEIGHT = 540
private const val CAPTURE_FPS = 30

@Singleton
class WebRtcCallClient @Inject constructor(
    @ApplicationContext private val context: Context
) : CallAudioSink {
    private var initialized = false
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    @Volatile
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    // Konfigurasi audio dipilih saat factory dibangun: ada speaker Bluetooth (A2DP) -> suara lawan
    // bicara memakai USAGE_MEDIA + peredam gema software, supaya bisa keluar di speaker Bluetooth
    // sementara mikrofon tetap mikrofon HP.
    @Volatile
    var btSpeakerProvider: () -> Boolean = { false }

    /** Dipanggil (di thread utama) setiap AudioTrack WebRTC mulai memutar. */
    @Volatile
    var onAudioStarted: (() -> Unit)? = null

    @Volatile
    private var admBtMode = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var cachedTrack: android.media.AudioTrack? = null
    private var cachedFor: JavaAudioDeviceModule? = null

    override val playoutIsMedia: Boolean get() = admBtMode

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

    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenHelper: SurfaceTextureHelper? = null
    private var screenSource: VideoSource? = null
    private var screenTrack: VideoTrack? = null
    private var cameraWasEnabled = false

    /** Ganti video yang dikirim dengan isi layar. onStopped: dihentikan oleh sistem Android. */
    fun startScreenShare(permission: Intent, onStopped: () -> Unit): Boolean {
        val pcFactory = factory ?: return false
        val egl = eglBase ?: return false
        val sender = videoSender ?: return false
        if (screenCapturer != null) return false

        return runCatching {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            var created: ScreenCapturerAndroid? = null
            val capturer = ScreenCapturerAndroid(permission, object : MediaProjection.Callback() {
                override fun onStop() {
                    main.post { if (created != null && screenCapturer === created) onStopped() }
                }
            })
            created = capturer
            screenCapturer = capturer
            val helper = SurfaceTextureHelper.create("LNScreenThread", egl.eglBaseContext)
            screenHelper = helper
            val source = pcFactory.createVideoSource(true)
            screenSource = source
            capturer.initialize(helper, context, source.capturerObserver)

            val (width, height) = screenCaptureSize()
            capturer.startCapture(width, height, 15)
            watchRotation(width, height)

            val track = pcFactory.createVideoTrack("LN_SCREEN_0", source)
            screenTrack = track

            cameraWasEnabled = localVideoTrackInternal?.enabled() == true
            if (cameraWasEnabled) videoCapturer?.stopCapture()
            sender.setTrack(track, false)
            runCatching {
                val params = sender.parameters
                params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
                params.encodings.forEach {
                    it.maxBitrateBps = 2_000_000
                    it.maxFramerate = 15
                }
                sender.parameters = params
            }
        }.onFailure { stopScreenShare() }.isSuccess
    }

    private var rotationListener: android.hardware.display.DisplayManager.DisplayListener? = null

    private fun displayManager() =
        context.getSystemService(android.hardware.display.DisplayManager::class.java)

    // Sisi terpanjang maksimal 1280 px agar teks terbaca tanpa membebani jaringan.
    private fun screenCaptureSize(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        displayManager().getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        val scale = minOf(1f, 1280f / maxOf(metrics.widthPixels, metrics.heightPixels))
        return (metrics.widthPixels * scale).toInt() / 2 * 2 to
            (metrics.heightPixels * scale).toInt() / 2 * 2
    }

    /** Sesuaikan ukuran tangkapan saat HP diputar, supaya lawan bicara tidak melihat bar hitam. */
    private fun watchRotation(startWidth: Int, startHeight: Int) {
        var last = startWidth to startHeight
        val listener = object : android.hardware.display.DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != android.view.Display.DEFAULT_DISPLAY) return
                val size = screenCaptureSize()
                if (size == last) return
                last = size
                runCatching { resizeCapture(size.first, size.second) }
            }
        }
        displayManager().registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        rotationListener = listener
    }

    private fun resizeCapture(width: Int, height: Int) {
        val capturer = screenCapturer ?: return
        if (android.os.Build.VERSION.SDK_INT < 34) {
            capturer.changeCaptureFormat(width, height, 15)
            return
        }
        // Android 14+ melarang membuat VirtualDisplay kedua, jadi yang lama di-resize.
        val field = ScreenCapturerAndroid::class.java.getDeclaredField("virtualDisplay")
        field.isAccessible = true
        val display = field.get(capturer) as? android.hardware.display.VirtualDisplay ?: return
        screenHelper?.setTextureSize(width, height)
        display.resize(width, height, 400)
    }

    fun stopScreenShare() {
        val capturer = screenCapturer ?: return
        screenCapturer = null
        videoSender?.let { sender ->
            runCatching { sender.setTrack(localVideoTrackInternal, false) }
            tuneVideoSender(sender)
        }
        if (cameraWasEnabled) {
            runCatching { videoCapturer?.startCapture(profile.width, profile.height, profile.fps) }
        }
        cameraWasEnabled = false
        releaseScreen(capturer)
    }

    private fun releaseScreen(capturer: ScreenCapturerAndroid) {
        rotationListener?.let { runCatching { displayManager().unregisterDisplayListener(it) } }
        rotationListener = null
        runCatching { capturer.stopCapture() }
        runCatching { capturer.dispose() }
        runCatching { screenTrack?.dispose() }
        screenTrack = null
        runCatching { screenSource?.dispose() }
        screenSource = null
        runCatching { screenHelper?.dispose() }
        screenHelper = null
    }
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

    private class CaptureProfile(val width: Int, val height: Int, val fps: Int, val maxBitrate: Int)

    /** HP kelas bawah memakai 360p/24fps supaya encoder & jaringan tidak tersendat. */
    private val profile: CaptureProfile by lazy {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val lowEnd = am?.isLowRamDevice == true ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            Runtime.getRuntime().availableProcessors() <= 4
        if (lowEnd) CaptureProfile(640, 360, 24, 800_000)
        else CaptureProfile(960, 540, 30, 1_500_000)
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

        buildFactory(egl, btSpeakerProvider())

        initialized = true
    }

    private fun buildFactory(egl: EglBase, btMode: Boolean) {
        val admBuilder = JavaAudioDeviceModule.builder(context)
            // Peredam gema hardware tidak melihat suara yang keluar lewat Bluetooth -> pakai software.
            .setUseHardwareAcousticEchoCanceler(!btMode)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioTrackStateCallback(object : JavaAudioDeviceModule.AudioTrackStateCallback {
                override fun onWebRtcAudioTrackStart() {
                    mainHandler.post { onAudioStarted?.invoke() }
                }

                override fun onWebRtcAudioTrackStop() = Unit
            })
        if (btMode) {
            // USAGE_VOICE_COMMUNICATION tidak dikirim Android ke A2DP; USAGE_MEDIA bisa.
            admBuilder.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
        val adm = admBuilder.createAudioDeviceModule()
        audioDeviceModule = adm
        admBtMode = btMode
        cachedTrack = null
        cachedFor = null

        val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, false, false)
        val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    /**
     * Dipanggil di awal panggilan baru (belum ada PeerConnection). Kalau status speaker Bluetooth
     * berbeda dari saat factory dibangun, bangun ulang ADM + factory dengan konfigurasi yang cocok.
     */
    @Synchronized
    private fun rebuildFactoryIfAudioModeChanged() {
        val want = btSpeakerProvider()
        if (factory == null || want == admBtMode) return
        val egl = eglBase ?: return
        runCatching { factory?.dispose() }
        runCatching { audioDeviceModule?.release() }
        factory = null
        audioDeviceModule = null
        buildFactory(egl, want)
    }

    override fun setPlayoutDevice(device: AudioDeviceInfo?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val track = findPlayoutTrack() ?: return
        runCatching {
            val cur = track.preferredDevice
            val same = if (device == null) cur == null else (cur != null && cur.id == device.id)
            if (!same) track.setPreferredDevice(device)
        }
    }

    override fun setRecordDevice(device: AudioDeviceInfo?) {
        val adm = audioDeviceModule ?: return
        // Lewat refleksi supaya tetap bisa dikompilasi walau versi library belum punya method ini.
        runCatching {
            adm.javaClass.getMethod("setPreferredInputDevice", AudioDeviceInfo::class.java).invoke(adm, device)
        }
    }

    /** AudioTrack milik WebRTC dicari lewat tipe field (tahan terhadap perbedaan versi). Null bila belum memutar. */
    private fun findPlayoutTrack(): android.media.AudioTrack? {
        val adm = audioDeviceModule
        if (adm == null) {
            cachedTrack = null
            cachedFor = null
            return null
        }
        val c = cachedTrack
        if (cachedFor === adm && c != null && c.state == android.media.AudioTrack.STATE_INITIALIZED) return c
        cachedFor = adm
        cachedTrack = null
        try {
            for (f in adm.javaClass.declaredFields) {
                if (f.type.isPrimitive || Modifier.isStatic(f.modifiers)) continue
                f.isAccessible = true
                val owner = f.get(adm) ?: continue
                if (!owner.javaClass.name.startsWith("org.webrtc.")) continue
                for (g in owner.javaClass.declaredFields) {
                    if (g.type != android.media.AudioTrack::class.java) continue
                    g.isAccessible = true
                    val t = g.get(owner) as? android.media.AudioTrack
                    if (t != null) {
                        cachedTrack = t
                        return t
                    }
                }
            }
        } catch (e: Throwable) {
            // tidak ada AudioTrack yang bisa dibaca; dicoba lagi pada pemanggilan berikutnya
        }
        return null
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
        rebuildFactoryIfAudioModeChanged()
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
        runCatching { capturer.startCapture(profile.width, profile.height, profile.fps) }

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
                it.maxBitrateBps = profile.maxBitrate
                // Batas bawah rendah: bitrate minimum tinggi memaksa kirim lebih dari kapasitas
                // jaringan lalu video membeku.
                it.minBitrateBps = 100_000
                it.maxFramerate = profile.fps
            }
            sender.parameters = params
        }
    }

    private var offerCallback: ((SessionDescription) -> Unit)? = null

    fun restartIce() {
        offerCallback?.let { createOffer(it, iceRestart = true) }
    }

    private fun createOffer(onLocalSdp: (SessionDescription) -> Unit, iceRestart: Boolean = false) {
        offerCallback = onLocalSdp
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            if (iceRestart) mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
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
            runCatching { videoCapturer?.startCapture(profile.width, profile.height, profile.fps) }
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

        offerCallback = null
        _fxReady.value = false
        runCatching { fxChannel?.unregisterObserver() }
        runCatching { fxChannel?.close() }
        runCatching { fxChannel?.dispose() }
        fxChannel = null
        videoSender = null

        screenCapturer?.let {
            screenCapturer = null
            releaseScreen(it)
        }
        cameraWasEnabled = false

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
