package com.lnconnect.app.ui.screens.call

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.webrtc.EglBase
import org.webrtc.VideoTrack
import kotlin.math.roundToInt

class StageVideo(val track: VideoTrack?, val filter: String, val mirror: Boolean, val fit: Boolean = false)

/**
 * Dua video tetap hidup; menukar tampilan hanya menganimasikan ukuran dan posisinya,
 * jadi tidak ada layar hitam atau lompatan.
 */
@Composable
fun CallVideoStage(
    local: StageVideo?,
    remote: StageVideo?,
    localIsMain: Boolean,
    eglContext: EglBase.Context?,
    onMainTap: (() -> Unit)?,
    onPipTap: () -> Unit,
    modifier: Modifier = Modifier,
    showScrim: Boolean = true
) {
    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.getTop(density)
    var drag by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(modifier) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()
        val pipW: Float
        val pipH: Float
        val margin: Float
        val top: Float
        with(density) {
            pipW = 112.dp.toPx()
            pipH = 162.dp.toPx()
            margin = 16.dp.toPx()
            top = statusBar + 74.dp.toPx()
        }
        val baseX = fullW - pipW - margin
        // Kotak kecil tidak boleh terseret keluar layar.
        fun clamp(value: Offset) = Offset(
            value.x.coerceIn(minOf(margin - baseX, 0f), margin),
            value.y.coerceIn(-top, maxOf(fullH - pipH - top, 0f))
        )
        val position = clamp(drag)
        val bothVisible = local != null && remote != null

        // Lapisan gelap agar nama dan tombol tetap terbaca, di bawah kotak kecil.
        if (showScrim) Box(
            Modifier
                .fillMaxSize()
                .zIndex(1f)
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

        @Composable
        fun Tile(video: StageVideo, isPip: Boolean) {
            val progress by animateFloatAsState(
                targetValue = if (isPip) 1f else 0f,
                animationSpec = tween(360, easing = FastOutSlowInEasing),
                label = "video_tile"
            )
            fun mix(from: Float, to: Float) = from + (to - from) * progress
            val x = mix(0f, baseX + position.x)
            val y = mix(0f, top + position.y)
            val width = with(density) { mix(fullW, pipW).toDp() }
            val height = with(density) { mix(fullH, pipH).toDp() }
            val shape = RoundedCornerShape(20.dp * progress)
            val mainTap by rememberUpdatedState(onMainTap)
            val pipTap by rememberUpdatedState(onPipTap)
            val move by rememberUpdatedState { delta: Offset -> drag = clamp(drag) + delta }

            Box(
                Modifier
                    .zIndex(if (isPip) 2f else 0f)
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(width, height)
                    .clip(shape)
                    .then(
                        if (isPip) Modifier
                            .pointerInput(Unit) {
                                detectDragGestures { change, amount ->
                                    change.consume()
                                    move(amount)
                                }
                            }
                            .testTag("call_video_pip")
                        else Modifier
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = isPip || mainTap != null,
                        onClickLabel = if (isPip) "Tukar tampilan" else "Efek dan filter"
                    ) { if (isPip) pipTap() else mainTap?.invoke() }
            ) {
                if (video.fit) {
                    FittedVideo(video.track, eglContext, Modifier.fillMaxSize())
                } else {
                    WebRtcVideoRenderer(
                        videoTrack = video.track,
                        eglBaseContext = eglContext,
                        mirror = video.mirror,
                        modifier = Modifier.fillMaxSize()
                    )
                    FaceFilterOverlay(
                        track = video.track,
                        filter = video.filter,
                        mirror = video.mirror,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isPip) {
                    Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.35f), shape))
                }
            }
        }

        if (remote != null) Tile(remote, isPip = bothVisible && localIsMain)
        if (local != null) Tile(local, isPip = bothVisible && !localIsMain)
    }
}
