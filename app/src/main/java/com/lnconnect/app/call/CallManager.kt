package com.lnconnect.app.call

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.lnconnect.app.data.api.CallRecordDto
import com.lnconnect.app.data.api.CallSignalRequest
import com.lnconnect.app.data.api.IceServerDto
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.CallRepository
import com.lnconnect.app.data.ws.RealtimeSocketClient
import com.lnconnect.app.data.ws.WsEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import javax.inject.Inject
import javax.inject.Singleton

enum class CallPhase {
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTING,
    CONNECTED,
    ENDED
}

enum class CallNetworkQuality(val label: String) {
    GOOD("Koneksi Jernih"),
    FAIR("Koneksi Sedang"),
    POOR("Koneksi Lemah")
}

data class CallReactionEvent(val id: Long, val key: String, val fromPeer: Boolean)

data class ActiveCallState(
    val callId: String,
    val peerId: String,
    val peerName: String,
    val peerUsername: String,
    val peerAvatarKey: String?,
    val chatId: String?,
    val kind: String,
    val isIncoming: Boolean,
    val phase: CallPhase,
    val elapsedSec: Long = 0L,
    /** Waktu (epoch ms) saat panggilan tersambung. Sumber tunggal untuk timer di app dan notifikasi. */
    val connectedAtMs: Long = 0L,
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val remoteMuted: Boolean = false,
    val remoteVideoEnabled: Boolean = false,
    val audioRoute: CallAudioRoute = CallAudioRoute.EARPIECE,
    val hasBluetooth: Boolean = false,
    val hasBtSpeaker: Boolean = false,
    val networkQuality: CallNetworkQuality = CallNetworkQuality.GOOD,
    val isMinimizedInApp: Boolean = false,
    val endMessage: String? = null,
    val localFilter: String = "",
    val remoteFilter: String = "",
    val effects: VideoEffects = VideoEffects(),
    /** HP lawan sudah menerima panggilan (status "Berdering"). */
    val peerRinging: Boolean = false,
    val isSharingScreen: Boolean = false,
    val remoteSharing: Boolean = false,
    /** Dialog izin rekam layar sedang dibuka. */
    val screenPrompt: Boolean = false
)

private const val RING_TIMEOUT_MS = 60_000L
private const val CONNECT_TIMEOUT_MS = 30_000L
private const val RECONNECT_TIMEOUT_MS = 30_000L

@Singleton
class CallManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callRepository: CallRepository,
    private val socketClient: RealtimeSocketClient,
    private val webRtcClient: WebRtcCallClient,
    private val audioController: CallAudioController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _activeCall = MutableStateFlow<ActiveCallState?>(null)
    val activeCall: StateFlow<ActiveCallState?> = _activeCall.asStateFlow()

    private val _callBannerError = MutableStateFlow<String?>(null)
    val callBannerError: StateFlow<String?> = _callBannerError.asStateFlow()

    val localVideoTrack: StateFlow<VideoTrack?> = webRtcClient.localVideoTrack
    val remoteVideoTrack: StateFlow<VideoTrack?> = webRtcClient.remoteVideoTrack

    private val _reactions = MutableSharedFlow<CallReactionEvent>(extraBufferCapacity = 32)
    val reactions: SharedFlow<CallReactionEvent> = _reactions.asSharedFlow()
    private var reactionSeq = 0L

    private var timerJob: Job? = null
    private var endDismissJob: Job? = null
    private var outgoingIceServers: List<IceServerDto> = emptyList()
    private var outgoingBufferedOfferSdp: String? = null
    private var pendingIncomingOfferSdp: String? = null

    private var sessionCallId: String? = null
    private var appliedOfferSdp: String? = null
    private var appliedAnswerSdp: String? = null
    private val appliedIce = mutableSetOf<String>()

    init {
        observeSignalSync()
        observeCallSounds()
        // Rutingan audio: speaker Bluetooth (A2DP) untuk suara, mikrofon tetap HP.
        audioController.sink = webRtcClient
        webRtcClient.btSpeakerProvider = { audioController.isBtSpeakerAvailable() }
        webRtcClient.onAudioStarted = { audioController.onPlayoutStarted() }
        observeRealtimeCallEvents()
        observeAudioState()
        observeFx()
        observeCallHealth()
    }

    /** Batas waktu supaya panggilan tidak menggantung saat jaringan bermasalah. */
    private fun observeCallHealth() {
        scope.launch {
            _activeCall.map { it?.callId to it?.phase }
                .distinctUntilChanged()
                .collectLatest { (_, phase) ->
                    when (phase) {
                        CallPhase.RINGING_OUTGOING, CallPhase.RINGING_INCOMING -> {
                            delay(RING_TIMEOUT_MS)
                            hangUp("Tidak terjawab")
                        }
                        CallPhase.CONNECTING -> {
                            delay(CONNECT_TIMEOUT_MS)
                            hangUp("Gagal tersambung")
                        }
                        CallPhase.CONNECTED -> watchConnection()
                        else -> Unit
                    }
                }
        }
    }

    private suspend fun watchConnection() {
        webRtcClient.iceState
            .map {
                it == PeerConnection.IceConnectionState.DISCONNECTED ||
                    it == PeerConnection.IceConnectionState.FAILED
            }
            .distinctUntilChanged()
            .collectLatest { lost ->
                if (!lost) return@collectLatest
                delay(3_000) // beri kesempatan pulih sendiri
                val gaveUp = withTimeoutOrNull(RECONNECT_TIMEOUT_MS) {
                    while (true) {
                        // Hanya penelepon yang menawar ulang, agar tidak bentrok.
                        if (_activeCall.value?.isIncoming == false) webRtcClient.restartIce()
                        delay(8_000)
                    }
                } == null
                if (gaveUp) hangUp("Koneksi terputus")
            }
    }

    /** Selama belum tersambung, ambil ulang sinyal yang mungkin terlewat di WebSocket. */
    private fun observeSignalSync() {
        scope.launch {
            _activeCall.map { it?.callId to it?.phase }
                .distinctUntilChanged()
                .collectLatest { (callId, phase) ->
                    if (callId == null ||
                        (phase != CallPhase.RINGING_OUTGOING && phase != CallPhase.CONNECTING)
                    ) return@collectLatest
                    while (true) {
                        delay(1_500)
                        val sync = callRepository.syncCall(callId) ?: continue
                        // Diproses di coroutine lain: perubahan fase membatalkan loop ini.
                        scope.launch { applySync(callId, sync) }
                    }
                }
        }
    }

    private fun applySync(callId: String, sync: com.lnconnect.app.data.api.CallSyncResponse) {
        val current = _activeCall.value ?: return
        if (current.callId != callId || current.phase == CallPhase.ENDED) return
        if (sync.state == "ended" || sync.state == "rejected" || sync.state == "missed") {
            handleRemoteEnded(callId, sync.state)
            return
        }
        if (sync.ringing) markPeerRinging()
        if (sync.state == "active") handleRemoteAccepted(callId)
        sync.offer?.sdp?.let { applyOffer(callId, it) }
        sync.answer?.sdp?.let { applyAnswer(it) }
        sync.ice.forEach { applyIce(it.sdpMid, it.sdpMlineIndex, it.candidate) }
    }

    private fun applyOffer(callId: String, sdp: String) {
        if (sessionCallId != callId) {
            pendingIncomingOfferSdp = sdp
            return
        }
        if (sdp == appliedOfferSdp) return
        appliedOfferSdp = sdp
        processOfferAndSendAnswer(callId, sdp)
    }

    private fun applyAnswer(sdp: String) {
        if (sessionCallId == null || sdp == appliedAnswerSdp) return
        appliedAnswerSdp = sdp
        webRtcClient.setRemoteAnswer(sdp)
    }

    private fun applyIce(mid: String?, index: Int?, candidate: String?) {
        if (sessionCallId == null || mid == null || index == null || candidate.isNullOrBlank()) return
        if (appliedIce.add("$mid|$index|$candidate")) {
            webRtcClient.addRemoteIceCandidate(mid, index, candidate)
        }
    }

    private fun markPeerRinging() {
        val current = _activeCall.value ?: return
        if (current.phase != CallPhase.RINGING_OUTGOING || current.peerRinging) return
        _activeCall.update { it?.copy(peerRinging = true) }
        startOngoingFgs(current.peerName, current.kind == "video")
    }

    private fun observeCallSounds() {
        scope.launch {
            _activeCall.map { it?.phase }
                .distinctUntilChanged()
                .collect { phase ->
                    if (phase == CallPhase.CONNECTING) audioController.startConnectingTone()
                    else audioController.stopConnectingTone()
                    if (phase == CallPhase.ENDED) audioController.playEndTone()
                }
        }
    }

    private fun observeFx() {
        scope.launch {
            webRtcClient.fxMessages.collect { msg ->
                val value = msg.substringAfter(':', "")
                when (msg.substringBefore(':')) {
                    "r" -> _reactions.tryEmit(CallReactionEvent(++reactionSeq, value, true))
                    "f" -> _activeCall.update { it?.copy(remoteFilter = value) }
                    "s" -> {
                        _activeCall.update { it?.copy(remoteSharing = value == "1") }
                        if (value == "1") preferSpeaker()
                    }
                }
            }
        }
        scope.launch {
            webRtcClient.fxReady.collect { ready ->
                val filter = _activeCall.value?.localFilter.orEmpty()
                if (ready && filter.isNotEmpty()) webRtcClient.sendFx("f:$filter")
                if (ready && _activeCall.value?.isSharingScreen == true) webRtcClient.sendFx("s:1")
            }
        }
    }

    fun sendReaction(key: String) {
        if (_activeCall.value?.phase != CallPhase.CONNECTED) return
        webRtcClient.sendFx("r:$key")
        _reactions.tryEmit(CallReactionEvent(++reactionSeq, key, false))
    }

    fun setVideoEffects(effects: VideoEffects) {
        if (_activeCall.value == null) return
        _activeCall.update { it?.copy(effects = effects) }
        webRtcClient.setVideoEffects(effects)
    }

    fun setFaceFilter(key: String) {
        _activeCall.update { it?.copy(localFilter = key) }
        webRtcClient.sendFx("f:$key")
    }

    fun getEglContext(): EglBase.Context? = webRtcClient.getEglContext()

    fun consumeBannerError() {
        _callBannerError.value = null
    }

    private fun observeAudioState() {
        scope.launch {
            audioController.currentRoute.collect { route ->
                _activeCall.update { it?.copy(audioRoute = route) }
            }
        }
        scope.launch {
            audioController.hasBluetooth.collect { bt ->
                _activeCall.update { it?.copy(hasBluetooth = bt) }
            }
        }
        scope.launch {
            audioController.hasBtSpeaker.collect { sp ->
                _activeCall.update { it?.copy(hasBtSpeaker = sp) }
            }
        }
        scope.launch {
            webRtcClient.iceState.collect { ice ->
                val quality = when (ice) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> CallNetworkQuality.GOOD
                    PeerConnection.IceConnectionState.CHECKING,
                    PeerConnection.IceConnectionState.NEW -> CallNetworkQuality.FAIR
                    else -> CallNetworkQuality.POOR
                }
                _activeCall.update { it?.copy(networkQuality = quality) }
            }
        }
    }

    private fun observeRealtimeCallEvents() {
        scope.launch {
            socketClient.events.collect { event ->
                when (event) {
                    is WsEvent.CallIncoming -> handleIncomingCallEvent(event.call)
                    is WsEvent.CallAccepted -> handleRemoteAccepted(event.callId)
                    is WsEvent.CallEnded -> handleRemoteEnded(event.callId, event.reason)
                    is WsEvent.CallSignal -> handleRemoteSignal(event)
                    else -> Unit
                }
            }
        }
    }

    fun handlePushIncomingCall(call: CallRecordDto) {
        scope.launch {
            handleIncomingCallEvent(call)
        }
    }

    fun handlePushCallCancelled(callId: String, reason: String) {
        scope.launch {
            CallForegroundService.cancelIncomingNotification(context)
            handleRemoteEnded(callId, reason)
        }
    }

    private suspend fun handleIncomingCallEvent(call: CallRecordDto) {
        callRepository.saveIncomingCall(call)
        val current = _activeCall.value
        if (current != null && current.phase != CallPhase.ENDED) {
            if (current.callId == call.id) return
            // Busy on another call -> politely reject new incoming call
            callRepository.rejectCall(call.id)
            return
        }

        endDismissJob?.cancel()
        pendingIncomingOfferSdp = null
        _activeCall.value = ActiveCallState(
            callId = call.id,
            peerId = call.peerId,
            peerName = call.peerDisplayName,
            peerUsername = call.peerUsername,
            peerAvatarKey = call.peerAvatarKey,
            chatId = call.chatId,
            kind = call.kind,
            isIncoming = true,
            phase = CallPhase.RINGING_INCOMING,
            isCameraEnabled = call.kind == "video",
            remoteVideoEnabled = call.kind == "video"
        )
        audioController.startIncomingRingtone()
        CallForegroundService.showIncomingNotification(
            context = context,
            callId = call.id,
            callerName = call.peerDisplayName,
            isVideo = call.kind == "video"
        )
        // Beri tahu penelepon bahwa HP ini sudah berdering.
        scope.launch {
            callRepository.sendSignal(call.id, CallSignalRequest(signalType = "ringing"))
        }
    }

    fun startOutgoingCall(
        peerId: String,
        peerName: String,
        peerUsername: String,
        peerAvatarKey: String?,
        chatId: String?,
        isVideo: Boolean
    ) {
        if (_activeCall.value != null && _activeCall.value?.phase != CallPhase.ENDED) {
            _callBannerError.value = "Selesaikan panggilan saat ini terlebih dahulu."
            return
        }

        val kind = if (isVideo) "video" else "voice"
        scope.launch {
            endDismissJob?.cancel()
            when (val res = callRepository.startCall(peerId, chatId, kind)) {
                is ApiResult.Success -> {
                    val call = res.data.call
                    outgoingIceServers = res.data.iceServers
                    outgoingBufferedOfferSdp = null

                    _activeCall.value = ActiveCallState(
                        callId = call.id,
                        peerId = peerId,
                        peerName = peerName,
                        peerUsername = peerUsername,
                        peerAvatarKey = peerAvatarKey,
                        chatId = chatId,
                        kind = kind,
                        isIncoming = false,
                        phase = CallPhase.RINGING_OUTGOING,
                        isCameraEnabled = isVideo,
                        remoteVideoEnabled = isVideo
                    )

                    audioController.startCommunicationAudio(preferSpeaker = isVideo)
                    audioController.startOutgoingRingback()
                    startOngoingFgs(peerName, isVideo)

                    startWebRtcSession(
                        callId = call.id,
                        iceServers = outgoingIceServers,
                        isVideo = isVideo,
                        isCaller = true
                    )
                }
                is ApiResult.Error -> {
                    _callBannerError.value = res.message
                }
            }
        }
    }

    fun acceptIncomingCall() {
        val current = _activeCall.value ?: return
        if (current.phase != CallPhase.RINGING_INCOMING) return

        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _callBannerError.value = "Izin mikrofon diperlukan untuk menjawab panggilan."
            return
        }

        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val useVideo = current.kind == "video" && hasCam

        scope.launch {
            audioController.stopTones()
            CallForegroundService.cancelIncomingNotification(context)

            _activeCall.update {
                it?.copy(
                    phase = CallPhase.CONNECTING,
                    isCameraEnabled = useVideo
                )
            }

            val res = callRepository.acceptCall(current.callId)
            // Pengguna bisa saja sudah menutup saat jaringan lambat.
            val latest = _activeCall.value
            if (latest?.callId != current.callId || latest.phase == CallPhase.ENDED) return@launch
            when (res) {
                is ApiResult.Success -> {
                    val data = res.data
                    audioController.startCommunicationAudio(preferSpeaker = useVideo)
                    startOngoingFgs(current.peerName, useVideo)

                    startWebRtcSession(
                        callId = current.callId,
                        iceServers = data.iceServers,
                        isVideo = useVideo,
                        isCaller = false
                    )

                    val offerSdp = data.lastOffer?.sdp ?: pendingIncomingOfferSdp
                    if (!offerSdp.isNullOrBlank()) {
                        applyOffer(current.callId, offerSdp)
                    }
                    data.pendingIce.forEach { applyIce(it.sdpMid, it.sdpMlineIndex, it.candidate) }
                }
                is ApiResult.Error -> {
                    finishCallLocally(res.message)
                }
            }
        }
    }

    fun rejectIncomingCall() {
        hangUp("Panggilan ditolak")
    }

    fun endActiveCall() {
        hangUp("Panggilan berakhir")
    }

    /** Tutup di HP dulu (instan), baru beri tahu server di belakang layar. */
    private fun hangUp(message: String) {
        val current = _activeCall.value ?: return
        if (current.phase == CallPhase.ENDED) return
        val reject = current.phase == CallPhase.RINGING_INCOMING
        finishCallLocally(message)
        scope.launch {
            for (attempt in 1..3) {
                val res = if (reject) callRepository.rejectCall(current.callId)
                else callRepository.endCall(current.callId)
                if (res is ApiResult.Success) break
                delay(attempt * 2_000L)
            }
        }
    }

    private fun handleRemoteAccepted(callId: String) {
        val current = _activeCall.value ?: return
        if (current.callId != callId || current.phase != CallPhase.RINGING_OUTGOING) return
        audioController.stopTones()
        _activeCall.update { it?.copy(phase = CallPhase.CONNECTING) }
        startOngoingFgs(current.peerName, current.kind == "video")
        outgoingBufferedOfferSdp?.let { sdp ->
            scope.launch {
                callRepository.sendSignal(
                    callId,
                    CallSignalRequest(signalType = "offer", sdp = sdp)
                )
            }
        }
    }

    private fun handleRemoteEnded(callId: String, reason: String) {
        val current = _activeCall.value ?: return
        if (current.callId != callId) return
        val label = when (reason) {
            "rejected" -> "Panggilan ditolak"
            "missed" -> "Tidak terjawab"
            "cancelled" -> "Panggilan dibatalkan"
            else -> "Panggilan selesai"
        }
        finishCallLocally(label)
    }

    private fun handleRemoteSignal(event: WsEvent.CallSignal) {
        val current = _activeCall.value ?: return
        if (current.callId != event.callId) return
        val sig = event.signal
        when (sig.signalType) {
            "offer" -> {
                val sdp = sig.sdp ?: return
                if (current.phase == CallPhase.RINGING_INCOMING) {
                    pendingIncomingOfferSdp = sdp
                } else {
                    applyOffer(event.callId, sdp)
                }
            }
            "ringing" -> markPeerRinging()
            "answer" -> {
                val sdp = sig.sdp ?: return
                applyAnswer(sdp)
            }
            "ice" -> {
                val cand = sig.candidate ?: return
                val mid = sig.sdpMid ?: return
                val idx = sig.sdpMlineIndex ?: return
                applyIce(mid, idx, cand)
            }
            "mute_state" -> {
                val muted = sig.audioMuted ?: return
                _activeCall.update { it?.copy(remoteMuted = muted) }
            }
            "video_state" -> {
                val enabled = sig.videoEnabled ?: return
                val upgraded = enabled && current.kind != "video"
                _activeCall.update {
                    it?.copy(
                        remoteVideoEnabled = enabled,
                        kind = if (enabled) "video" else it.kind
                    )
                }
                if (upgraded) preferSpeaker()
            }
        }
    }

    private fun startWebRtcSession(
        callId: String,
        iceServers: List<IceServerDto>,
        isVideo: Boolean,
        isCaller: Boolean
    ) {
        sessionCallId = null
        appliedOfferSdp = null
        appliedAnswerSdp = null
        appliedIce.clear()
        webRtcClient.startPeerSession(
            iceServersDto = iceServers,
            isVideo = isVideo,
            isCaller = isCaller,
            onLocalSdp = { desc ->
                outgoingBufferedOfferSdp = desc.description
                scope.launch {
                    callRepository.sendSignal(
                        callId,
                        CallSignalRequest(signalType = "offer", sdp = desc.description)
                    )
                }
            },
            onLocalIce = { ice ->
                scope.launch {
                    callRepository.sendSignal(
                        callId,
                        CallSignalRequest(
                            signalType = "ice",
                            candidate = ice.sdp,
                            sdpMid = ice.sdpMid,
                            sdpMlineIndex = ice.sdpMLineIndex
                        )
                    )
                }
            },
            onIceConnected = {
                scope.launch {
                    audioController.stopTones()
                    var firstConnect = false
                    _activeCall.update { state ->
                        if (state != null && state.callId == callId && state.phase != CallPhase.ENDED) {
                            if (state.connectedAtMs == 0L) {
                                firstConnect = true
                                state.copy(phase = CallPhase.CONNECTED, connectedAtMs = System.currentTimeMillis(), elapsedSec = 0L)
                            } else {
                                state.copy(phase = CallPhase.CONNECTED)
                            }
                        } else state
                    }
                    startDurationTicker()
                    // Perbarui notifikasi supaya stopwatch-nya mulai dari detik yang sama dengan timer di app.
                    if (firstConnect) {
                        _activeCall.value?.let { startOngoingFgs(it.peerName, it.kind == "video") }
                    }
                    // Samakan status kamera dengan lawan bicara (mis. izin kamera ditolak).
                    val state = _activeCall.value
                    if (state != null && state.kind == "video") {
                        callRepository.sendSignal(
                            callId,
                            CallSignalRequest(
                                signalType = "video_state",
                                videoEnabled = state.isCameraEnabled
                            )
                        )
                    }
                }
            },
            onIceFailed = {
                scope.launch {
                    _activeCall.update { state ->
                        if (state?.callId == callId) {
                            state.copy(networkQuality = CallNetworkQuality.POOR)
                        } else state
                    }
                }
            }
        )
        sessionCallId = callId
    }

    private fun processOfferAndSendAnswer(callId: String, offerSdp: String) {
        webRtcClient.handleRemoteOfferAndCreateAnswer(offerSdp) { answerDesc ->
            scope.launch {
                callRepository.sendSignal(
                    callId,
                    CallSignalRequest(signalType = "answer", sdp = answerDesc.description)
                )
            }
        }
    }

    private fun startDurationTicker() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                delay(250)
                // Dihitung dari jam dinding (bukan +1 per tick) agar tidak melenceng dan selalu sama dengan notifikasi.
                _activeCall.update { state ->
                    if (state != null && state.connectedAtMs > 0L && state.phase != CallPhase.ENDED) {
                        val sec = ((System.currentTimeMillis() - state.connectedAtMs) / 1000L).coerceAtLeast(0L)
                        if (sec != state.elapsedSec) state.copy(elapsedSec = sec) else state
                    } else state
                }
            }
        }
    }

    fun toggleMute() {
        val current = _activeCall.value ?: return
        val nextMuted = !current.isMuted
        webRtcClient.setMicMuted(nextMuted)
        _activeCall.update { it?.copy(isMuted = nextMuted) }
        scope.launch {
            callRepository.sendSignal(
                current.callId,
                CallSignalRequest(signalType = "mute_state", audioMuted = nextMuted)
            )
        }
    }

    fun setScreenPrompt(open: Boolean) {
        _activeCall.update { it?.copy(screenPrompt = open) }
    }

    /** Setelah pengguna menyetujui: foreground service harus aktif sebelum layar direkam. */
    fun requestScreenShare(permission: Intent) {
        val current = _activeCall.value ?: return
        if (current.phase != CallPhase.CONNECTED) return
        startOngoingFgs(current.peerName, current.kind == "video", permission)
    }

    /** Dipanggil CallForegroundService setelah bertipe mediaProjection. */
    fun beginScreenShare(permission: Intent) {
        if (_activeCall.value?.phase != CallPhase.CONNECTED) return
        if (webRtcClient.startScreenShare(permission) { stopScreenShare() }) {
            _activeCall.update { it?.copy(isSharingScreen = true) }
            webRtcClient.sendFx("s:1")
        } else {
            screenShareFailed()
        }
    }

    fun screenShareFailed() {
        _callBannerError.value = "Layar tidak bisa dibagikan"
        // Kembalikan tipe foreground service ke panggilan biasa.
        _activeCall.value?.let { startOngoingFgs(it.peerName, it.kind == "video") }
    }

    fun stopScreenShare() {
        val current = _activeCall.value ?: return
        if (!current.isSharingScreen) return
        webRtcClient.stopScreenShare()
        _activeCall.update { it?.copy(isSharingScreen = false) }
        webRtcClient.sendFx("s:0")
        startOngoingFgs(current.peerName, current.kind == "video")
    }

    fun toggleCamera() {
        val current = _activeCall.value ?: return
        if (current.phase == CallPhase.ENDED || current.isSharingScreen) return
        val upgrading = current.kind != "video"
        // Beralih ke video hanya setelah tersambung agar sinyalnya sampai.
        if (upgrading && current.phase != CallPhase.CONNECTED) return
        val nextEnabled = upgrading || !current.isCameraEnabled
        webRtcClient.setCameraEnabled(nextEnabled)
        _activeCall.update {
            it?.copy(isCameraEnabled = nextEnabled, kind = "video")
        }
        if (upgrading) preferSpeaker()
        if (nextEnabled) startOngoingFgs(current.peerName, true)
        scope.launch {
            callRepository.sendSignal(
                current.callId,
                CallSignalRequest(signalType = "video_state", videoEnabled = nextEnabled)
            )
        }
    }

    private fun preferSpeaker() {
        if (_activeCall.value?.audioRoute == CallAudioRoute.EARPIECE) {
            audioController.setAudioRoute(CallAudioRoute.SPEAKER)
        }
    }

    fun switchCamera() {
        webRtcClient.switchCamera { isFront ->
            _activeCall.update { it?.copy(isFrontCamera = isFront) }
        }
    }

    fun cycleAudioRoute() {
        val current = _activeCall.value ?: return
        val options = buildList {
            add(CallAudioRoute.EARPIECE)
            add(CallAudioRoute.SPEAKER)
            if (current.hasBtSpeaker) add(CallAudioRoute.BT_SPEAKER)
            if (current.hasBluetooth) add(CallAudioRoute.BLUETOOTH)
        }
        val idx = options.indexOf(current.audioRoute)
        val next = options[(idx + 1) % options.size]
        audioController.setAudioRoute(next)
    }

    fun setAudioRoute(route: CallAudioRoute) {
        audioController.setAudioRoute(route)
    }

    fun setMinimizedInApp(minimized: Boolean) {
        _activeCall.update { it?.copy(isMinimizedInApp = minimized) }
    }

    private fun startOngoingFgs(peerName: String, isVideo: Boolean, screenPermission: Intent? = null) {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        val intent = Intent(context, CallForegroundService::class.java).apply {
            action = CallForegroundService.ACTION_START_ONGOING
            screenPermission?.let { putExtra(CallForegroundService.EXTRA_SCREEN_PERMISSION, it) }
            putExtra(CallForegroundService.EXTRA_SHARING, _activeCall.value?.isSharingScreen == true)
            putExtra(CallForegroundService.EXTRA_PEER_NAME, peerName)
            val state = _activeCall.value
            putExtra(
                CallForegroundService.EXTRA_STATUS,
                when {
                    state?.phase != CallPhase.RINGING_OUTGOING -> "Menghubungkan…"
                    state?.peerRinging == true -> "Berdering…"
                    else -> "Memanggil…"
                }
            )
            putExtra(CallForegroundService.EXTRA_IS_VIDEO, isVideo)
            putExtra(CallForegroundService.EXTRA_CONNECTED_AT, _activeCall.value?.connectedAtMs ?: 0L)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun finishCallLocally(message: String) {
        if (_activeCall.value?.phase == CallPhase.ENDED) return
        timerJob?.cancel()
        timerJob = null
        outgoingBufferedOfferSdp = null
        pendingIncomingOfferSdp = null
        sessionCallId = null

        _activeCall.update { state ->
            state?.copy(
                phase = CallPhase.ENDED,
                isMinimizedInApp = false,
                endMessage = message
            )
        }

        runCatching { audioController.release() }
        webRtcClient.closePeerSession()
        CallForegroundService.stop(context)

        scope.launch { callRepository.refreshCalls() }

        endDismissJob?.cancel()
        endDismissJob = scope.launch {
            delay(1_400)
            _activeCall.value = null
        }
    }
}
