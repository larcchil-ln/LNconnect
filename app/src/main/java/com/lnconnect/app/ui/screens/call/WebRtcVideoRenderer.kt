package com.lnconnect.app.ui.screens.call

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import org.webrtc.VideoSink
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoTrack
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Berbasis TextureView (bukan SurfaceView) supaya video bisa dipotong membulat,
 * ditumpuk, dan dianimasikan seperti tampilan biasa.
 */
private class TextureVideoView(context: Context, egl: EglBase.Context) :
    TextureView(context), TextureView.SurfaceTextureListener {

    val renderer = EglRenderer("LNVideo")
    var fit = false

    init {
        renderer.init(egl, EglBase.CONFIG_PLAIN, GlRectDrawer())
        surfaceTextureListener = this
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // Isi penuh bingkai (crop), sama dengan perhitungan FaceFilterOverlay.
        if (fit) renderer.setLayoutAspectRatio(0f)
        else if (bottom > top) renderer.setLayoutAspectRatio((right - left).toFloat() / (bottom - top))
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        renderer.createEglSurface(surface)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val done = CountDownLatch(1)
        renderer.releaseEglSurface { done.countDown() }
        runCatching { done.await(150, TimeUnit.MILLISECONDS) }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

@Composable
fun WebRtcVideoRenderer(
    videoTrack: VideoTrack?,
    eglBaseContext: EglBase.Context?,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    fit: Boolean = false
) {
    if (eglBaseContext == null) return

    var view by remember { mutableStateOf<TextureVideoView?>(null) }

    DisposableEffect(view, videoTrack) {
        val renderer = view?.renderer
        if (renderer != null && videoTrack != null) {
            runCatching { videoTrack.addSink(renderer) }
        }
        onDispose {
            if (renderer != null && videoTrack != null) {
                runCatching { videoTrack.removeSink(renderer) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { view?.renderer?.release() }
    }

    AndroidView(
        factory = { context ->
            TextureVideoView(context, eglBaseContext).also {
                it.renderer.setMirror(mirror)
                it.fit = fit
                view = it
            }
        },
        update = {
            it.renderer.setMirror(mirror)
            it.fit = fit
            it.requestLayout()
        },
        modifier = modifier
    )
}

/** Layar yang dibagikan ditampilkan utuh (tidak dipotong), dengan bilah kosong di sisi sisa. */
@Composable
fun FittedVideo(videoTrack: VideoTrack?, eglBaseContext: EglBase.Context?, modifier: Modifier = Modifier) {
    var ratio by remember(videoTrack) { mutableStateOf(9f / 16f) }
    DisposableEffect(videoTrack) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        var last = 0f
        val sink = VideoSink { frame ->
            val next = frame.rotatedWidth.toFloat() / frame.rotatedHeight
            if (next != last) {
                last = next
                main.post { ratio = next }
            }
        }
        runCatching { videoTrack?.addSink(sink) }
        onDispose { runCatching { videoTrack?.removeSink(sink) } }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        WebRtcVideoRenderer(videoTrack, eglBaseContext, Modifier.aspectRatio(ratio), fit = true)
    }
}
