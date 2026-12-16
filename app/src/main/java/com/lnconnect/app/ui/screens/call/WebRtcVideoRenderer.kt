package com.lnconnect.app.ui.screens.call

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun WebRtcVideoRenderer(
    videoTrack: VideoTrack?,
    eglBaseContext: EglBase.Context?,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    isOverlay: Boolean = false
) {
    if (eglBaseContext == null) return

    var attachedTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(rendererRef, videoTrack) {
        val renderer = rendererRef
        if (renderer != null && videoTrack != null) {
            runCatching {
                videoTrack.addSink(renderer)
                attachedTrack = videoTrack
            }
        }
        onDispose {
            val r = rendererRef
            val t = attachedTrack
            if (r != null && t != null) {
                runCatching { t.removeSink(r) }
            }
            attachedTrack = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rendererRef?.let { r ->
                attachedTrack?.let { t -> runCatching { t.removeSink(r) } }
                runCatching { r.release() }
            }
            rendererRef = null
            attachedTrack = null
        }
    }

    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                init(eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                if (isOverlay) {
                    setZOrderMediaOverlay(true)
                }
                rendererRef = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
        },
        modifier = modifier
    )
}
