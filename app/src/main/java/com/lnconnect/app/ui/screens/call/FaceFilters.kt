package com.lnconnect.app.ui.screens.call

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

val FaceFilterOptions = listOf(
    "" to "Polos",
    "anjing" to "Anjing",
    "kucing" to "Kucing",
    "kelinci" to "Kelinci",
    "keren" to "Kacamata",
    "raja" to "Mahkota",
    "kumis" to "Kumis",
    "badut" to "Badut",
    "cinta" to "Mata Hati"
)

/** Titik wajah, ternormalisasi 0..1 terhadap frame yang sudah tegak. */
private data class FacePoints(
    val eyeA: Offset,
    val eyeB: Offset,
    val nose: Offset,
    val mouth: Offset,
    val frame: Size
)

private class FaceSink(
    private val detector: FaceDetector,
    private val onFaces: (List<FacePoints>) -> Unit
) : VideoSink {
    @Volatile private var busy = false
    private var last = 0L

    override fun onFrame(frame: VideoFrame) {
        val now = SystemClock.elapsedRealtime()
        if (busy || now - last < 70) return
        busy = true
        last = now
        runCatching {
            val buffer = frame.buffer
            val ratio = 360f / max(buffer.width, buffer.height)
            val w = (buffer.width * ratio).toInt() and 1.inv()
            val h = (buffer.height * ratio).toInt() and 1.inv()
            val small = buffer.cropAndScale(0, 0, buffer.width, buffer.height, w, h)
            val i420 = small.toI420()!!
            small.release()

            val nv21 = ByteArray(w * h * 3 / 2)
            // Getter buffer mengembalikan salinan posisi baru, jadi simpan sekali.
            val yPlane = i420.dataY
            val uPlane = i420.dataU
            val vPlane = i420.dataV
            for (row in 0 until h) {
                yPlane.position(row * i420.strideY)
                yPlane.get(nv21, row * w, w)
            }
            var out = w * h
            for (row in 0 until h / 2) {
                for (col in 0 until w / 2) {
                    nv21[out++] = vPlane.get(row * i420.strideV + col)
                    nv21[out++] = uPlane.get(row * i420.strideU + col)
                }
            }
            i420.release()

            val rotation = frame.rotation
            val upright = if (rotation % 180 == 0) Size(w.toFloat(), h.toFloat())
            else Size(h.toFloat(), w.toFloat())

            detector.process(InputImage.fromByteArray(nv21, w, h, rotation, InputImage.IMAGE_FORMAT_NV21))
                .addOnSuccessListener { faces ->
                    onFaces(
                        faces.mapNotNull { face ->
                            fun point(type: Int): Offset? = face.getLandmark(type)?.position?.let {
                                Offset(it.x / upright.width, it.y / upright.height)
                            }
                            FacePoints(
                                eyeA = point(FaceLandmark.LEFT_EYE) ?: return@mapNotNull null,
                                eyeB = point(FaceLandmark.RIGHT_EYE) ?: return@mapNotNull null,
                                nose = point(FaceLandmark.NOSE_BASE) ?: return@mapNotNull null,
                                mouth = point(FaceLandmark.MOUTH_BOTTOM) ?: return@mapNotNull null,
                                frame = upright
                            )
                        }
                    )
                }
                .addOnCompleteListener { busy = false }
        }.onFailure { busy = false }
    }
}

/**
 * Filter digambar di atas video. Tiap HP mendeteksi wajah pada video yang ditampilkannya,
 * jadi lawan bicara melihat filter yang sama tanpa mengubah aliran videonya.
 */
@Composable
fun FaceFilterOverlay(
    track: VideoTrack?,
    filter: String,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    if (track == null || filter.isEmpty()) return
    var faces by remember(track) { mutableStateOf<List<FacePoints>>(emptyList()) }

    DisposableEffect(track) {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.15f)
                .build()
        )
        val sink = FaceSink(detector) { faces = it }
        runCatching { track.addSink(sink) }
        onDispose {
            runCatching { track.removeSink(sink) }
            detector.close()
        }
    }

    Canvas(modifier.clipToBounds()) {
        faces.forEach { face ->
            // Sama dengan SCALE_ASPECT_FILL pada renderer.
            val k = max(size.width / face.frame.width, size.height / face.frame.height)
            val shown = Size(face.frame.width * k, face.frame.height * k)
            fun map(p: Offset) = Offset(
                (size.width - shown.width) / 2 + (if (mirror) 1f - p.x else p.x) * shown.width,
                (size.height - shown.height) / 2 + p.y * shown.height
            )
            val a = map(face.eyeA)
            val b = map(face.eyeB)
            val left = if (a.x < b.x) a else b
            val right = if (a.x < b.x) b else a
            val center = (left + right) / 2f
            val u = hypot(right.x - left.x, right.y - left.y)
            val angle = atan2(right.y - left.y, right.x - left.x)
            // Posisi titik relatif tengah mata, dalam koordinat kepala yang tegak.
            fun local(p: Offset): Offset {
                val d = map(p) - center
                return Offset(
                    d.x * cos(angle) + d.y * sin(angle),
                    -d.x * sin(angle) + d.y * cos(angle)
                ) / u
            }
            val nose = local(face.nose)
            val mouth = local(face.mouth)
            translate(center.x, center.y) {
                rotate(Math.toDegrees(angle.toDouble()).toFloat(), Offset.Zero) {
                    scale(u, u, Offset.Zero) { drawFilter(filter, nose, mouth) }
                }
            }
        }
    }
}

private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()

// Satuan gambar: 1 = jarak antar mata, (0,0) = tengah kedua mata.
private val DOG_EAR = svg("M-.7 -1.1C-1.3 -1.6 -1.9 -1 -1.7 -.2C-1.6 .3 -1.2 .3 -1 -.2C-.9 -.6 -.6 -.8 -.7 -1.1Z")
private val CAT_EAR = svg("M-1.25 -.7L-1.2 -1.9L-.35 -1.25Z")
private val CAT_EAR_IN = svg("M-1.08 -.95L-1.05 -1.6L-.6 -1.25Z")
private val CROWN = svg("M-1.05 -1.15L-1.2 -2.15L-.55 -1.65L0 -2.4L.55 -1.65L1.2 -2.15L1.05 -1.15Z")
private val MUSTACHE = svg("M0 -.08C.25 -.3 .6 -.15 .7 .05C.8 .2 1 .15 1.05 0C1.05 .35 .7 .45 .45 .3C.25 .2 .1 .1 0 .15C-.1 .1 -.25 .2 -.45 .3C-.7 .45 -1.05 .35 -1.05 0C-1 .15 -.8 .2 -.7 .05C-.6 -.15 -.25 -.3 0 -.08Z")
private val HEART = svg("M0 .4C-.6 0 -.5 -.45 -.22 -.4C-.08 -.38 0 -.25 0 -.18C0 -.25 .08 -.38 .22 -.4C.5 -.45 .6 0 0 .4Z")

private fun DrawScope.oval(color: Color, cx: Float, cy: Float, rx: Float, ry: Float) =
    drawOval(color, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))

private fun DrawScope.drawFilter(filter: String, nose: Offset, mouth: Offset) {
    val mirrored: (DrawScope.() -> Unit) -> Unit = { block ->
        block()
        scale(-1f, 1f, Offset.Zero) { block() }
    }
    when (filter) {
        "anjing" -> {
            mirrored { drawPath(DOG_EAR, Color(0xFF8A5A36)) }
            oval(Color(0xFFFF6F91), mouth.x, mouth.y + .35f, .28f, .45f)
            oval(Color(0xFF201512), nose.x, nose.y - .08f, .36f, .25f)
            oval(Color.White, nose.x - .12f, nose.y - .17f, .08f, .05f)
        }
        "kucing" -> {
            mirrored {
                drawPath(CAT_EAR, Color(0xFF3B3B46))
                drawPath(CAT_EAR_IN, Color(0xFFFF8FB1))
            }
            oval(Color(0xFFFF6F91), nose.x, nose.y - .05f, .18f, .12f)
            for (side in listOf(-1f, 1f)) for (tilt in listOf(-.2f, .05f, .3f)) {
                drawLine(
                    Color.White, Offset(nose.x + side * .35f, nose.y + tilt * .4f),
                    Offset(nose.x + side * 1.3f, nose.y + tilt), .035f, StrokeCap.Round
                )
            }
        }
        "kelinci" -> {
            mirrored {
                rotate(-12f, Offset(-.55f, -1.1f)) {
                    oval(Color.White, -.55f, -2f, .32f, .95f)
                    oval(Color(0xFFFF9EBB), -.55f, -1.95f, .15f, .68f)
                }
            }
            oval(Color(0xFFFF6F91), nose.x, nose.y - .05f, .16f, .12f)
            drawRect(Color.White, Offset(mouth.x - .2f, mouth.y - .18f), Size(.18f, .3f))
            drawRect(Color.White, Offset(mouth.x + .02f, mouth.y - .18f), Size(.18f, .3f))
        }
        "keren" -> {
            mirrored {
                oval(Color(0xE6101820), -.52f, .05f, .48f, .36f)
                drawOval(Color(0xFFFFC94D), Offset(-1f, -.31f), Size(.96f, .72f), style = Stroke(.07f))
                drawLine(Color(0xFFFFC94D), Offset(-.98f, -.05f), Offset(-1.35f, -.15f), .07f)
            }
            drawLine(Color(0xFFFFC94D), Offset(-.08f, -.05f), Offset(.08f, -.05f), .08f)
        }
        "raja" -> {
            drawPath(CROWN, Color(0xFFFFC52E))
            drawPath(CROWN, Color(0xFFB77900), style = Stroke(.06f))
            oval(Color(0xFFE5386D), 0f, -1.5f, .15f, .2f)
            oval(Color(0xFF2FA8FF), -.6f, -1.38f, .1f, .12f)
            oval(Color(0xFF2FA8FF), .6f, -1.38f, .1f, .12f)
        }
        "kumis" -> translate(mouth.x, (nose.y + mouth.y) / 2) {
            drawPath(MUSTACHE, Color(0xFF2B1A10))
        }
        "badut" -> {
            mirrored {
                oval(Color(0xFF7B4DFF), -1.35f, -.9f, .45f, .45f)
                oval(Color(0xFF21C7A8), -.85f, -1.45f, .45f, .45f)
                oval(Color(0x99FF4D6D), -.85f, .75f, .3f, .22f)
            }
            oval(Color(0xFFFFC52E), 0f, -1.65f, .5f, .5f)
            oval(Color(0xFFFF2D3F), nose.x, nose.y - .1f, .34f, .34f)
            oval(Color.White, nose.x - .1f, nose.y - .22f, .09f, .09f)
        }
        "cinta" -> for (x in listOf(-.5f, .5f)) translate(x, 0f) {
            scale(1.15f, 1.15f, Offset.Zero) { drawPath(HEART, Color(0xFFFF2D6B)) }
        }
    }
}
