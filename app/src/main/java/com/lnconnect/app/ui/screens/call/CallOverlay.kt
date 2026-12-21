package com.lnconnect.app.ui.screens.call

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.alpha
import com.lnconnect.app.call.CallReactionEvent
import kotlinx.coroutines.flow.Flow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.call.ActiveCallState
import com.lnconnect.app.call.CallAudioRoute
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.call.CallNetworkQuality
import com.lnconnect.app.call.CallPhase
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion

@Composable
fun rememberIsInPipMode(): Boolean {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() } ?: return false
    var pipMode by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val observer = Consumer<PictureInPictureModeChangedInfo> { info ->
            pipMode = info.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(observer)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(observer) }
    }
    return pipMode
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun formatCallTimer(sec: Long): String {
    val mins = sec / 60
    val rem = sec % 60
    val hrs = mins / 60
    return if (hrs > 0) {
        String.format("%d:%02d:%02d", hrs, mins % 60, rem)
    } else {
        String.format("%02d:%02d", mins, rem)
    }
}

@Composable
fun CallOverlay(
    callManager: CallManager,
    pendingAutoAnswer: Boolean,
    onConsumeAutoAnswer: () -> Unit,
    onEnterSystemPip: () -> Unit
) {
    val activeCall by callManager.activeCall.collectAsStateWithLifecycle()
    val localVideoTrack by callManager.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by callManager.remoteVideoTrack.collectAsStateWithLifecycle()
    val inPipMode = rememberIsInPipMode()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val eglContext = remember(activeCall?.callId) {
        if (activeCall != null) callManager.getEglContext() else null
    }

    val answerPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            callManager.acceptIncomingCall()
        }
    }

    val acceptWithPermissionCheck: (ActiveCallState) -> Unit = { state ->
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (state.kind == "video" &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            callManager.acceptIncomingCall()
        } else {
            answerPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(pendingAutoAnswer, activeCall?.callId, activeCall?.phase) {
        val state = activeCall
        if (pendingAutoAnswer && state != null && state.phase == CallPhase.RINGING_INCOMING) {
            onConsumeAutoAnswer()
            acceptWithPermissionCheck(state)
        }
    }

    var pendingCameraToggle by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingCameraToggle) callManager.toggleCamera()
        pendingCameraToggle = false
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        callManager.setScreenPrompt(false)
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            callManager.requestScreenShare(data)
        }
    }

    // Diluncurkan sesaat setelah status diperbarui, supaya auto PiP sudah dimatikan.
    LaunchedEffect(activeCall?.screenPrompt) {
        if (activeCall?.screenPrompt == true) {
            kotlinx.coroutines.delay(150)
            val manager = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
            runCatching { screenCaptureLauncher.launch(manager.createScreenCaptureIntent()) }
                .onFailure { callManager.setScreenPrompt(false) }
        }
    }

    val call = activeCall ?: return

    if (inPipMode) {
        SystemPipCallView(
            call = call,
            remoteVideoTrack = remoteVideoTrack,
            eglContext = eglContext
        )
        return
    }

    // Pil/bar panggilan yang diperkecil kini ditangani CallTopBannerHost (MainActivity) & header Beranda.

    AnimatedVisibility(
        visible = !call.isMinimizedInApp,
        enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f),
        exit = fadeOut(tween(180))
    ) {
        BackHandler(enabled = call.phase != CallPhase.RINGING_INCOMING && call.phase != CallPhase.ENDED) {
            callManager.setMinimizedInApp(true)
        }

        // Layar call harus solid & memblokir sentuhan: tanpa ini ketukan di area kosong
        // tembus ke halaman di bawahnya (NavHost). Tombol di dalam tetap menerima klik
        // karena anak diproses lebih dulu; sisanya dikonsumsi di sini.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF051815))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
        if (call.phase == CallPhase.RINGING_INCOMING) {
            IncomingCallScreen(
                call = call,
                onAccept = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    acceptWithPermissionCheck(call)
                },
                onReject = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    callManager.rejectIncomingCall()
                }
            )
        } else {
            ActiveCallScreen(
                call = call,
                reactions = callManager.reactions,
                onSendReaction = { key ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.sendReaction(key)
                },
                onSelectFilter = callManager::setFaceFilter,
                onSelectEffects = callManager::setVideoEffects,
                localVideoTrack = localVideoTrack,
                remoteVideoTrack = remoteVideoTrack,
                eglContext = eglContext,
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.toggleMute()
                },
                onToggleCamera = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        callManager.toggleCamera()
                    } else {
                        pendingCameraToggle = true
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onSwitchCamera = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.switchCamera()
                },
                onToggleScreenShare = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (call.isSharingScreen) callManager.stopScreenShare()
                    else callManager.setScreenPrompt(true)
                },
                onCycleAudioRoute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.cycleAudioRoute()
                },
                onMinimizeInApp = { callManager.setMinimizedInApp(true) },
                onEnterSystemPip = onEnterSystemPip,
                onEndCall = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    callManager.endActiveCall()
                }
            )
        }
        }
    }
}

@Composable
private fun SystemPipCallView(
    call: ActiveCallState,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?
) {
    val colors = LNTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF051815)),
        contentAlignment = Alignment.Center
    ) {
        if (call.remoteSharing && remoteVideoTrack != null) {
            FittedVideo(remoteVideoTrack, eglContext, Modifier.fillMaxSize())
        } else if (call.kind == "video" && call.remoteVideoEnabled && remoteVideoTrack != null) {
            WebRtcVideoRenderer(
                videoTrack = remoteVideoTrack,
                eglBaseContext = eglContext,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UserAvatar(
                    name = call.peerName,
                    avatarKey = call.peerAvatarKey,
                    size = 56.dp,
                    showOnlineDot = false
                )
                Text(
                    text = call.peerName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatCallTimer(call.elapsedSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryEnd
                )
            }
        }
    }
}

@Composable
private fun IncomingCallScreen(
    call: ActiveCallState,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val colors = LNTheme.colors
    val reducedMotion = rememberReducedMotion()
    val pulseTransition = rememberInfiniteTransition(label = "incoming_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    AuroraBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = LNTheme.shapes.pill,
                    color = colors.elevated.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (call.kind == "video") LnIcons.Video else LnIcons.Call,
                            contentDescription = null,
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (call.kind == "video") "Panggilan Video Masuk" else "Panggilan Suara Masuk",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(176.dp)) {
                    if (!reducedMotion) {
                        Box(
                            modifier = Modifier
                                .size(124.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .border(2.5.dp, colors.primaryEnd.copy(alpha = pulseAlpha), CircleShape)
                        )
                    }
                    UserAvatar(
                        name = call.peerName,
                        avatarKey = call.peerAvatarKey,
                        size = 120.dp,
                        showOnlineDot = false
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = call.peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (call.peerUsername.isNotBlank()) {
                    Text(
                        text = "@${call.peerUsername}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primaryEnd
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.danger)
                            .clickable(onClick = onReject)
                            .testTag("incoming_call_reject"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LnIcons.HangUp,
                            contentDescription = "Tolak panggilan",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Tolak", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(colors.online, colors.primaryEnd)))
                            .clickable(onClick = onAccept)
                            .testTag("incoming_call_accept"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (call.kind == "video") LnIcons.Video else LnIcons.Call,
                            contentDescription = "Jawab panggilan",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Jawab", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                }
            }
        }
    }
}

private enum class CallPanel { NONE, EMOTE, FILTER }

@Composable
private fun ActiveCallScreen(
    call: ActiveCallState,
    reactions: Flow<CallReactionEvent>,
    onSendReaction: (String) -> Unit,
    onSelectFilter: (String) -> Unit,
    onSelectEffects: (com.lnconnect.app.call.VideoEffects) -> Unit,
    localVideoTrack: org.webrtc.VideoTrack?,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onMinimizeInApp: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onEndCall: () -> Unit
) {
    val colors = LNTheme.colors
    val isVideoCall = call.kind == "video"
    val connected = call.phase == CallPhase.CONNECTED
    val hasLocal = isVideoCall && call.isCameraEnabled && !call.isSharingScreen && localVideoTrack != null
    val hasRemote = connected && remoteVideoTrack != null &&
        (call.remoteSharing || (isVideoCall && call.remoteVideoEnabled))

    var swapped by remember(call.callId) { mutableStateOf(false) }
    var panel by remember(call.callId) { mutableStateOf(CallPanel.NONE) }

    // Sebelum tersambung layar utama = kita; setelah tersambung = dia. Ketuk kotak kecil untuk menukar.
    val mainIsLocal = hasLocal && (!hasRemote || swapped || panel == CallPanel.FILTER)
    val mainTrack = when {
        mainIsLocal -> localVideoTrack
        hasRemote -> remoteVideoTrack
        else -> null
    }
    val localMirror = call.isFrontCamera

    // Video tersambung: header & tombol sembunyi sendiri, ketuk layar untuk memunculkan.
    val autoHide = connected && mainTrack != null
    var controlsShown by remember(call.callId) { mutableStateOf(true) }
    val showControls = !autoHide || controlsShown
    LaunchedEffect(
        autoHide, controlsShown, panel, swapped,
        call.isMuted, call.isCameraEnabled, call.isFrontCamera, call.audioRoute
    ) {
        if (autoHide && controlsShown && panel == CallPanel.NONE) {
            delay(4_000)
            controlsShown = false
        }
    }

    val statusLabel = when (call.phase) {
        CallPhase.RINGING_OUTGOING -> if (call.peerRinging) "Berdering..." else "Memanggil..."
        CallPhase.RINGING_INCOMING -> "Panggilan masuk..."
        CallPhase.CONNECTING -> "Menghubungkan..."
        CallPhase.CONNECTED -> formatCallTimer(call.elapsedSec)
        CallPhase.ENDED -> call.endMessage ?: "Panggilan berakhir"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        if (mainTrack == null) {
            AuroraBackground {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(
                            name = call.peerName,
                            avatarKey = call.peerAvatarKey,
                            size = 148.dp,
                            showOnlineDot = false
                        )
                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        // Waktu/status: putih di mode gelap, hitam di mode terang.
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (colors.isDark) Color.White else Color.Black
                        )
                        if (call.remoteMuted) {
                            Text(
                                text = "${call.peerName} membisukan mikrofon",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        } else {
            CallVideoStage(
                local = if (hasLocal) StageVideo(localVideoTrack, call.localFilter, localMirror) else null,
                remote = if (hasRemote) StageVideo(
                    remoteVideoTrack,
                    if (call.remoteSharing) "" else call.remoteFilter,
                    false,
                    fit = call.remoteSharing
                ) else null,
                localIsMain = mainIsLocal,
                eglContext = eglContext,
                showScrim = showControls,
                onMainTap = if (autoHide) {
                    {
                        if (panel != CallPanel.NONE) panel = CallPanel.NONE
                        else controlsShown = !controlsShown
                    }
                } else null,
                onPipTap = {
                    if (panel == CallPanel.FILTER) {
                        panel = CallPanel.NONE
                        swapped = !mainIsLocal
                    } else {
                        swapped = !swapped
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        FloatingReactions(events = reactions, modifier = Modifier.fillMaxSize())

        AnimatedVisibility(
            visible = showControls,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it }
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoundIconButton(LnIcons.Minimize, "Perkecil panggilan", onClick = onMinimizeInApp)
            if (isVideoCall) {
                RoundIconButton(LnIcons.Pip, "Picture in Picture", onClick = onEnterSystemPip)
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (mainTrack != null) {
                    Text(
                        text = call.peerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (call.remoteMuted) "$statusLabel, mikrofonnya mati" else statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
            val qualityColor = when (call.networkQuality) {
                CallNetworkQuality.GOOD -> colors.online
                CallNetworkQuality.FAIR -> colors.warning
                CallNetworkQuality.POOR -> colors.danger
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(qualityColor)
            )
        }
        }

        AnimatedVisibility(
            visible = showControls,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it }
        ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isVideoCall && !call.isCameraEnabled && call.remoteVideoEnabled) {
                Text(
                    text = "${call.peerName} menyalakan video. Ketuk Kamera untuk ikut.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .background(colors.elevated, LNTheme.shapes.pill)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            if (call.isSharingScreen) {
                ScreenShareBanner("Layarmu sedang dibagikan", onStop = onToggleScreenShare)
            } else if (call.remoteSharing) {
                ScreenShareBanner("${call.peerName} membagikan layar")
            }

            if (connected) {
                when (panel) {
                    CallPanel.EMOTE -> Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), LNTheme.shapes.pill)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CallEmotes.forEach { (key, icon) ->
                            Image(
                                imageVector = icon,
                                contentDescription = key,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { onSendReaction(key) }
                                    .padding(3.dp)
                            )
                        }
                    }
                    CallPanel.FILTER -> if (hasLocal) {
                        EffectsPanel(
                            effects = call.effects,
                            sticker = call.localFilter,
                            onEffects = onSelectEffects,
                            onSticker = onSelectFilter
                        )
                    }
                    CallPanel.NONE -> Unit
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RoundIconButton(
                        LnIcons.ScreenShare,
                        if (call.isSharingScreen) "Berhenti bagikan layar" else "Bagikan layar",
                        call.isSharingScreen,
                        onClick = onToggleScreenShare
                    )
                    if (isVideoCall) RoundIconButton(LnIcons.Emote, "Emote", panel == CallPanel.EMOTE) {
                        panel = if (panel == CallPanel.EMOTE) CallPanel.NONE else CallPanel.EMOTE
                    }
                    if (hasLocal) {
                        RoundIconButton(LnIcons.Filter, "Efek dan filter", panel == CallPanel.FILTER) {
                            panel = if (panel == CallPanel.FILTER) CallPanel.NONE else CallPanel.FILTER
                        }
                    }
                }
            }

            val controls = buildList {
                add(
                    CallControl(
                        icon = if (isVideoCall && !call.isCameraEnabled) LnIcons.VideoOff else LnIcons.Video,
                        label = if (isVideoCall) "Kamera" else "Video",
                        active = isVideoCall && !call.isCameraEnabled,
                        enabled = (isVideoCall || connected) && !call.isSharingScreen,
                        onClick = onToggleCamera,
                        tag = "call_btn_camera"
                    )
                )
                add(
                    CallControl(
                        icon = if (call.isMuted) LnIcons.MicOff else LnIcons.Mic,
                        label = if (call.isMuted) "Buka Mic" else "Bisukan",
                        active = call.isMuted,
                        onClick = onToggleMute,
                        tag = "call_btn_mute"
                    )
                )
                add(
                    CallControl(
                        icon = when (call.audioRoute) {
                            CallAudioRoute.SPEAKER -> LnIcons.Speaker
                            CallAudioRoute.BLUETOOTH -> LnIcons.Bluetooth
                            CallAudioRoute.BT_SPEAKER -> LnIcons.Bluetooth
                            CallAudioRoute.EARPIECE -> LnIcons.Phone
                        },
                        label = call.audioRoute.label,
                        active = call.audioRoute != CallAudioRoute.EARPIECE,
                        onClick = onCycleAudioRoute,
                        tag = "call_btn_audio"
                    )
                )
                if (hasLocal) {
                    add(
                        CallControl(
                            icon = LnIcons.Flip,
                            label = "Putar",
                            active = false,
                            onClick = onSwitchCamera,
                            tag = "call_btn_switch_camera"
                        )
                    )
                }
                add(
                    CallControl(
                        icon = LnIcons.HangUp,
                        label = "Matikan",
                        active = false,
                        background = colors.danger,
                        onClick = onEndCall,
                        tag = "call_btn_end"
                    )
                )
            }

            // Panel bawah menempel ke tepi layar, sudut atas membulat.
            Surface(
                shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                color = colors.surface.copy(alpha = if (isVideoCall) 0.88f else 0.94f),
                border = BorderStroke(1.dp, colors.glassBorderBrush),
                shadowElevation = 20.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isVideoCall) {
                    // Video call: satu baris supaya gambar lawan bicara tetap terlihat.
                    Row(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(Modifier.weight(1f)) { }
                        controls.forEach { c ->
                            CallControlCircleButton(c, size = 60.dp, modifier = Modifier.weight(1.4f))
                        }
                        Box(Modifier.weight(1f)) { }
                    }
                } else {
                    // Panggilan suara: kisi 2x2 dengan tombol besar.
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 32.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        controls.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Top
                            ) {
                                rowItems.forEach { c ->
                                    CallControlCircleButton(c, size = 76.dp, modifier = Modifier.weight(1f))
                                }
                                if (rowItems.size == 1) Box(Modifier.weight(1f)) { }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private data class CallControl(
    val icon: ImageVector,
    val label: String,
    val active: Boolean,
    val onClick: () -> Unit,
    val tag: String,
    val enabled: Boolean = true,
    val background: Color? = null
)

@Composable
private fun RoundIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) LNTheme.colors.primaryStart else Color.Black.copy(alpha = 0.4f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = Color.White)
    }
}

@Composable
private fun CallControlCircleButton(
    control: CallControl,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.alpha(if (control.enabled) 1f else 0.4f)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(control.background ?: if (control.active) colors.primaryStart else colors.elevated)
                .clickable(enabled = control.enabled, onClick = control.onClick)
                .testTag(control.tag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = control.icon,
                contentDescription = control.label,
                tint = if (control.active || control.background != null) Color.White else colors.textPrimary,
                modifier = Modifier.size(size * 0.46f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = control.label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 1
        )
    }
}

/** Status berbagi layar; tombol Berhenti hanya untuk yang sedang membagikan. */
@Composable
private fun ScreenShareBanner(text: String, onStop: (() -> Unit)? = null) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .background(Color.Black.copy(alpha = 0.72f), LNTheme.shapes.pill)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (onStop != null) colors.danger else colors.online)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp)
        )
        if (onStop != null) {
            Text(
                text = "Berhenti",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .clip(LNTheme.shapes.pill)
                    .background(colors.danger)
                    .clickable(onClick = onStop)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        } else {
            Box(Modifier.size(width = 6.dp, height = 1.dp))
        }
    }
}
