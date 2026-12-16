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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt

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

    val call = activeCall ?: return

    if (inPipMode) {
        SystemPipCallView(
            call = call,
            remoteVideoTrack = remoteVideoTrack,
            eglContext = eglContext
        )
        return
    }

    AnimatedVisibility(
        visible = call.isMinimizedInApp,
        enter = scaleIn(tween(200)) + fadeIn(tween(200)),
        exit = scaleOut(tween(180)) + fadeOut(tween(180))
    ) {
        InAppFloatingCallBubble(
            call = call,
            remoteVideoTrack = remoteVideoTrack,
            eglContext = eglContext,
            onExpand = { callManager.setMinimizedInApp(false) },
            onEnd = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                callManager.endActiveCall()
            }
        )
    }

    AnimatedVisibility(
        visible = !call.isMinimizedInApp,
        enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f),
        exit = fadeOut(tween(180))
    ) {
        BackHandler(enabled = call.phase != CallPhase.RINGING_INCOMING && call.phase != CallPhase.ENDED) {
            callManager.setMinimizedInApp(true)
        }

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
                localVideoTrack = localVideoTrack,
                remoteVideoTrack = remoteVideoTrack,
                eglContext = eglContext,
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.toggleMute()
                },
                onToggleCamera = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.toggleCamera()
                },
                onSwitchCamera = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callManager.switchCamera()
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
        if (call.kind == "video" && call.remoteVideoEnabled && remoteVideoTrack != null) {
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
private fun InAppFloatingCallBubble(
    call: ActiveCallState,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    onExpand: () -> Unit,
    onEnd: () -> Unit
) {
    val colors = LNTheme.colors
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Surface(
            shape = LNTheme.shapes.card,
            color = colors.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.5.dp, colors.glassBorderBrush),
            shadowElevation = 18.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                        offsetY += dragAmount.y
                    }
                }
                .clickable(onClick = onExpand)
                .testTag("inapp_call_mini_pip")
        ) {
            if (call.kind == "video" && call.remoteVideoEnabled && remoteVideoTrack != null) {
                Box(modifier = Modifier.size(width = 124.dp, height = 176.dp)) {
                    WebRtcVideoRenderer(
                        videoTrack = remoteVideoTrack,
                        eglBaseContext = eglContext,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (call.phase == CallPhase.CONNECTED) formatCallTimer(call.elapsedSec) else "...",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Perbesar panggilan",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatar(
                        name = call.peerName,
                        avatarKey = call.peerAvatarKey,
                        size = 38.dp,
                        showOnlineDot = false
                    )
                    Column(modifier = Modifier.width(120.dp)) {
                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (call.phase == CallPhase.CONNECTED) formatCallTimer(call.elapsedSec) else "Menghubungkan...",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.online
                        )
                    }
                    IconButton(
                        onClick = onEnd,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.danger)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "Akhiri panggilan",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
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
                            imageVector = if (call.kind == "video") Icons.Rounded.Videocam else Icons.Rounded.Call,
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
                            imageVector = Icons.Rounded.CallEnd,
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
                            imageVector = if (call.kind == "video") Icons.Rounded.Videocam else Icons.Rounded.Call,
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

@Composable
private fun ActiveCallScreen(
    call: ActiveCallState,
    localVideoTrack: org.webrtc.VideoTrack?,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onMinimizeInApp: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onEndCall: () -> Unit
) {
    val colors = LNTheme.colors
    val isVideoCall = call.kind == "video"
    val showRemoteVideo = isVideoCall && call.remoteVideoEnabled && remoteVideoTrack != null

    var pipOffsetX by remember { mutableFloatStateOf(0f) }
    var pipOffsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        if (showRemoteVideo) {
            WebRtcVideoRenderer(
                videoTrack = remoteVideoTrack,
                eglBaseContext = eglContext,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )
        } else {
            AuroraBackground {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(
                            name = call.peerName,
                            avatarKey = call.peerAvatarKey,
                            size = 128.dp,
                            showOnlineDot = false
                        )
                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        val statusLabel = when (call.phase) {
                            CallPhase.RINGING_OUTGOING -> "Memanggil..."
                            CallPhase.RINGING_INCOMING -> "Panggilan masuk..."
                            CallPhase.CONNECTING -> "Menghubungkan..."
                            CallPhase.CONNECTED -> formatCallTimer(call.elapsedSec)
                            CallPhase.ENDED -> call.endMessage ?: "Panggilan berakhir"
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (call.phase == CallPhase.CONNECTED) colors.online else colors.primaryEnd
                        )
                        if (call.remoteMuted) {
                            Surface(
                                shape = LNTheme.shapes.pill,
                                color = colors.elevated.copy(alpha = 0.85f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MicOff,
                                        contentDescription = null,
                                        tint = colors.warning,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${call.peerName} membisukan mikrofon",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local Camera Self-View PiP for Video Call
        if (isVideoCall && call.isCameraEnabled && localVideoTrack != null) {
            Surface(
                shape = LNTheme.shapes.card,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 74.dp, end = 16.dp)
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    .size(width = 112.dp, height = 162.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX += dragAmount.x
                            pipOffsetY += dragAmount.y
                        }
                    }
            ) {
                WebRtcVideoRenderer(
                    videoTrack = localVideoTrack,
                    eglBaseContext = eglContext,
                    mirror = call.isFrontCamera,
                    isOverlay = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onMinimizeInApp,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.35f)
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CloseFullscreen,
                            contentDescription = "Perkecil panggilan",
                            tint = Color.White
                        )
                    }
                }
                if (isVideoCall) {
                    Surface(
                        onClick = onEnterSystemPip,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.35f)
                    ) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture in Picture",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showRemoteVideo) {
                    Text(
                        text = call.peerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (call.phase == CallPhase.CONNECTED) formatCallTimer(call.elapsedSec) else "Menghubungkan...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Surface(
                shape = LNTheme.shapes.pill,
                color = Color.Black.copy(alpha = 0.38f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val qualityColor = when (call.networkQuality) {
                        CallNetworkQuality.GOOD -> colors.online
                        CallNetworkQuality.FAIR -> colors.warning
                        CallNetworkQuality.POOR -> colors.danger
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(qualityColor)
                    )
                    Text(
                        text = call.networkQuality.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom Controls Dock
        Surface(
            shape = LNTheme.shapes.pill,
            color = colors.surface.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, colors.glassBorderBrush),
            shadowElevation = 20.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircleButton(
                    icon = if (call.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    label = if (call.isMuted) "Buka Mic" else "Bisukan",
                    active = call.isMuted,
                    onClick = onToggleMute,
                    tag = "call_btn_mute"
                )

                val audioIcon = when (call.audioRoute) {
                    CallAudioRoute.SPEAKER -> Icons.Rounded.VolumeUp
                    CallAudioRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                    CallAudioRoute.EARPIECE -> Icons.Rounded.Hearing
                }
                CallControlCircleButton(
                    icon = audioIcon,
                    label = call.audioRoute.label,
                    active = call.audioRoute != CallAudioRoute.EARPIECE,
                    onClick = onCycleAudioRoute,
                    tag = "call_btn_audio"
                )

                if (isVideoCall) {
                    CallControlCircleButton(
                        icon = if (call.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = "Kamera",
                        active = !call.isCameraEnabled,
                        onClick = onToggleCamera,
                        tag = "call_btn_camera"
                    )
                    CallControlCircleButton(
                        icon = Icons.Rounded.Cameraswitch,
                        label = "Putar",
                        active = false,
                        onClick = onSwitchCamera,
                        tag = "call_btn_switch_camera"
                    )
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.danger)
                        .clickable(onClick = onEndCall)
                        .testTag("call_btn_end"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Akhiri panggilan",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlCircleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val colors = LNTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(if (active) colors.primaryStart else colors.elevated)
                .clickable(onClick = onClick)
                .testTag(tag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1
        )
    }
}
