package com.lnconnect.app.ui.screens.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.call.ActiveCallState
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.call.CallPhase
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LNTheme

val LocalCallManager = staticCompositionLocalOf<CallManager?> { null }

/** Jumlah header yang sedang menampilkan pil; bila 0, CallOverlay yang menampilkannya. */
object CallPillHost {
    var headers by mutableIntStateOf(0)
}

/** Pil yang menempel di header Beranda. */
@Composable
fun HeaderCallPill(enabled: Boolean, modifier: Modifier = Modifier) {
    val manager = LocalCallManager.current ?: return
    val active by manager.activeCall.collectAsStateWithLifecycle()
    if (enabled) {
        DisposableEffect(Unit) {
            CallPillHost.headers++
            onDispose { CallPillHost.headers-- }
        }
    }
    val call = active?.takeIf { enabled && it.isMinimizedInApp } ?: return
    val video by manager.remoteVideoTrack.collectAsStateWithLifecycle()
    val egl = remember(call.callId) { manager.getEglContext() }
    CallPill(
        call = call,
        remoteVideoTrack = video,
        eglContext = egl,
        onExpand = { manager.setMinimizedInApp(false) },
        onEnd = { manager.endActiveCall() },
        modifier = modifier
    )
}

@Composable
fun CallPill(
    call: ActiveCallState,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    onExpand: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    Surface(
        shape = CircleShape,
        color = Color(0xE6061A16),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), colors.online.copy(alpha = 0.25f)))
        ),
        shadowElevation = 10.dp,
        modifier = modifier
            .widthIn(max = 240.dp)
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = "Perbesar panggilan", onClick = onExpand)
            .testTag("inapp_call_mini_pip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape)) {
                if (call.kind == "video" && call.remoteVideoEnabled && remoteVideoTrack != null) {
                    WebRtcVideoRenderer(remoteVideoTrack, eglContext, Modifier.fillMaxSize())
                } else {
                    UserAvatar(
                        name = call.peerName,
                        avatarKey = call.peerAvatarKey,
                        size = 36.dp,
                        showOnlineDot = false
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = call.peerName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        call.phase == CallPhase.CONNECTED -> formatCallTimer(call.elapsedSec)
                        call.kind == "video" -> "Video…"
                        else -> "Suara…"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.online,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.danger)
                    .clickable(onClick = onEnd),
                contentAlignment = Alignment.Center
            ) {
                Icon(LnIcons.HangUp, "Akhiri panggilan", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}


/**
 * Bungkus seluruh aplikasi: saat panggilan diperkecil di luar Beranda, bar panggilan penuh
 * muncul di paling atas layar (seperti WhatsApp) dan MENDORONG isi aplikasi ke bawah,
 * jadi tidak menutupi header layar mana pun. Di Beranda pil tetap berada di dalam header.
 */
@Composable
fun CallTopBannerHost(
    inPip: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val manager = LocalCallManager.current
    val active = manager?.activeCall?.collectAsStateWithLifecycle()?.value
    val show = manager != null && active != null && active.isMinimizedInApp &&
        CallPillHost.headers == 0 && !inPip
    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = show,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (manager != null && active != null) {
                CallTopBanner(
                    call = active,
                    onExpand = { manager.setMinimizedInApp(false) },
                    onToggleMute = { manager.toggleMute() },
                    onEnd = { manager.endActiveCall() }
                )
            }
        }
        // Bila bar tampil, status bar sudah ditangani bar itu; isi di bawahnya tidak perlu padding lagi.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (show) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)
        ) { content() }
    }
}

@Composable
private fun CallTopBanner(
    call: ActiveCallState,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit
) {
    val colors = LNTheme.colors
    val status = when {
        call.phase == CallPhase.CONNECTED -> formatCallTimer(call.elapsedSec)
        call.kind == "video" -> "Memanggil video…"
        else -> "Memanggil…"
    }
    Surface(
        color = Color(0xFF0B1F1A),
        modifier = Modifier.fillMaxWidth().testTag("inapp_call_top_banner")
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (call.isMuted) LnIcons.MicOff else LnIcons.Mic,
                    contentDescription = if (call.isMuted) "Buka mikrofon" else "Bisukan mikrofon",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Perbesar panggilan", onClick = onExpand)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(LnIcons.Call, null, tint = colors.online, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = call.peerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "  –  $status",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.online,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.danger)
                    .clickable(onClick = onEnd),
                contentAlignment = Alignment.Center
            ) {
                Icon(LnIcons.HangUp, "Akhiri panggilan", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}
