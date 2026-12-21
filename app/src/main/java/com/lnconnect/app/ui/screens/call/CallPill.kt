package com.lnconnect.app.ui.screens.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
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

/** True bila pil panggilan sedang tampil di header Beranda (dipakai untuk menyesuaikan tata letak). */
@Composable
fun rememberHeaderCallVisible(enabled: Boolean): Boolean {
    val manager = LocalCallManager.current ?: return false
    val active by manager.activeCall.collectAsStateWithLifecycle()
    return enabled && active?.isMinimizedInApp == true
}

/** Pil yang menempel di header Beranda (di samping logo). Muncul/hilang dengan animasi. */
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
    val current = active?.takeIf { enabled && it.isMinimizedInApp }
    // Simpan panggilan terakhir supaya animasi keluar masih punya isi untuk digambar.
    var last by remember { mutableStateOf<ActiveCallState?>(null) }
    if (current != null) last = current
    val video by manager.remoteVideoTrack.collectAsStateWithLifecycle()
    val shown = last ?: return
    val egl = remember(shown.callId) { manager.getEglContext() }

    AnimatedVisibility(
        visible = current != null,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = 0.7f)) +
            expandHorizontally(expandFrom = Alignment.Start),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.7f) + shrinkHorizontally(shrinkTowards = Alignment.Start),
        modifier = modifier
    ) {
        HeaderCallPillContent(
            call = shown,
            remoteVideoTrack = video,
            eglContext = egl,
            onExpand = { manager.setMinimizedInApp(false) },
            onEnd = { manager.endActiveCall() }
        )
    }
}

/**
 * Desain pil panggilan di header: kaca hijau gelap, avatar dengan gelombang berdenyut saat tersambung,
 * pewaktu + equalizer mini, dan tombol tutup merah. Lebarnya menyesuaikan sisa ruang (nama dipotong).
 */
@Composable
private fun HeaderCallPillContent(
    call: ActiveCallState,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    onExpand: () -> Unit,
    onEnd: () -> Unit
) {
    val colors = LNTheme.colors
    val reduced = com.lnconnect.app.ui.theme.rememberReducedMotion()
    val connected = call.phase == CallPhase.CONNECTED
    val inf = rememberInfiniteTransition(label = "call_pill")
    val ring by inf.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "ring"
    )
    val borderPulse by inf.animateFloat(
        0.35f, 0.85f,
        infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "border_pulse"
    )
    val ringV = if (reduced) 0f else ring
    val borderA = if (reduced) 0.6f else borderPulse
    val shape = RoundedCornerShape(26.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(100), label = "pill_press")

    Row(
        modifier = Modifier
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .widthIn(max = 210.dp)
            .height(44.dp)
            .shadow(8.dp, shape, ambientColor = colors.online, spotColor = colors.online)
            .clip(shape)
            .background(
                Brush.horizontalGradient(listOf(Color(0xEE07241C), Color(0xEE0F3B2D)))
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        colors.online.copy(alpha = if (connected) borderA else 0.35f),
                        Color.White.copy(alpha = 0.30f)
                    )
                ),
                shape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = "Perbesar panggilan",
                onClick = onExpand
            )
            .padding(start = 5.dp, end = 5.dp)
            .testTag("inapp_call_mini_pip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Avatar + gelombang suara saat tersambung.
        Box(
            Modifier
                .size(36.dp)
                .drawBehind {
                    if (connected) {
                        val r = size.minDimension / 2f
                        drawCircle(
                            color = colors.online.copy(alpha = (1f - ringV) * 0.55f),
                            radius = r * (0.78f + 0.22f * ringV),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(30.dp).clip(CircleShape)) {
                if (call.kind == "video" && call.remoteVideoEnabled && remoteVideoTrack != null) {
                    WebRtcVideoRenderer(remoteVideoTrack, eglContext, Modifier.fillMaxSize())
                } else {
                    UserAvatar(
                        name = call.peerName,
                        avatarKey = call.peerAvatarKey,
                        size = 30.dp,
                        showOnlineDot = false
                    )
                }
            }
        }

        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.Center) {
            Text(
                text = call.peerName,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CallEqualizer(active = connected && !reduced, color = colors.online)
                Text(
                    text = when {
                        connected -> formatCallTimer(call.elapsedSec)
                        call.kind == "video" -> "Video…"
                        else -> "Menyambung…"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.online,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(colors.danger, colors.danger.copy(alpha = 0.78f))))
                .clickable(onClickLabel = "Akhiri panggilan", onClick = onEnd),
            contentAlignment = Alignment.Center
        ) {
            Icon(LnIcons.HangUp, "Akhiri panggilan", tint = Color.White, modifier = Modifier.size(17.dp))
        }
    }
}

/** Equalizer mini (3 batang) yang bergerak saat panggilan tersambung. */
@Composable
private fun CallEqualizer(active: Boolean, color: Color) {
    val inf = rememberInfiniteTransition(label = "eq")
    val durations = listOf(520, 380, 450)
    Row(
        modifier = Modifier.height(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        durations.forEachIndexed { i, d ->
            val h by inf.animateFloat(
                0.3f, 1f,
                infiniteRepeatable(tween(d, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "eq_$i"
            )
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(if (active) h else 0.35f)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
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
        call.phase == CallPhase.CONNECTING -> "Menghubungkan…"
        call.peerRinging -> "Berdering…"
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
