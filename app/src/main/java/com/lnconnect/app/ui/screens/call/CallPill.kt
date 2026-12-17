package com.lnconnect.app.ui.screens.call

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
