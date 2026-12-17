package com.lnconnect.app.call

import android.graphics.Matrix
import android.graphics.PointF
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import org.webrtc.GlUtil
import org.webrtc.TextureBufferImpl
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import org.webrtc.YuvConverter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.max

private const val TAG = "LnVideoFx"
private const val MAX_SLOTS = 8
private const val DETECT_WARP_MS = 80L
private const val DETECT_MASK_MS = 60L

/**
 * Semua efek digambar dalam satu shader GPU di thread kamera. Tanpa efek aktif, frame
 * diteruskan apa adanya (biaya nol). Deteksi wajah/latar berjalan asinkron agar video
 * tidak pernah menunggu.
 */
class VideoEffectsProcessor(private val handler: Handler) : VideoProcessor {

    @Volatile var effects = VideoEffects()

    private var sink: VideoSink? = null
    private var released = false

    private class Slot(val tex: Int, val fbo: Int, val w: Int, val h: Int) {
        @Volatile var inUse = false
    }

    private val slots = mutableListOf<Slot>()
    private var blurSlot: Slot? = null
    private var yuv: YuvConverter? = null
    private var programOes: Program? = null
    private var programRgb: Program? = null
    private var blurOes: Program? = null
    private var blurRgb: Program? = null
    private var maskTex = 0

    private val quad: FloatBuffer = GlUtil.createFloatBuffer(
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    )

    // ML Kit
    private val mlExecutor = Executors.newSingleThreadExecutor()
    private var faceDetector: FaceDetector? = null
    private var segmenter: Segmenter? = null
    @Volatile private var faceBusy = false
    @Volatile private var maskBusy = false
    private var lastFace = 0L
    private var lastMask = 0L

    /** Titik wajah dalam koordinat tekstur (0..1, asal kiri bawah). */
    private class Face(val eyeA: PointF, val eyeB: PointF, val nose: PointF, val mouth: PointF)

    @Volatile private var targetFace: Face? = null
    @Volatile private var faceSeenAt = 0L
    private var smoothFace: Face? = null

    private class Mask(val data: ByteBuffer, val w: Int, val h: Int)

    @Volatile private var pendingMask: Mask? = null
    private var hasMask = false

    override fun setSink(sink: VideoSink?) {
        this.sink = sink
    }

    override fun onCapturerStarted(success: Boolean) = Unit

    override fun onCapturerStopped() {
        hasMask = false
        pendingMask = null
        targetFace = null
        smoothFace = null
    }

    override fun onFrameCaptured(frame: VideoFrame) {
        val out = sink ?: return
        val fx = effects
        val buffer = frame.buffer
        if (released || fx.isOff || buffer !is VideoFrame.TextureBuffer) {
            if (fx.background.isEmpty()) {
                hasMask = false
                pendingMask = null
            }
            out.onFrame(frame)
            return
        }

        val processed = runCatching { process(frame, buffer, fx) }
            .onFailure { Log.w(TAG, "Efek gagal", it) }
            .getOrNull()

        when {
            processed != null -> {
                out.onFrame(processed)
                processed.release()
            }
            // Jangan bocorkan latar asli kalau pengguna memilih menyembunyikannya.
            fx.background.isEmpty() -> out.onFrame(frame)
        }
    }

    private fun process(
        frame: VideoFrame,
        input: VideoFrame.TextureBuffer,
        fx: VideoEffects
    ): VideoFrame? {
        val w = input.width
        val h = input.height
        analyze(frame, fx)

        val slot = obtainSlot(w, h) ?: return null
        val oes = input.type == VideoFrame.TextureBuffer.Type.OES
        val target = if (oes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D
        val texMatrix = toGlMatrix(input.transformMatrix)

        uploadMask()

        val blur = if (fx.background == "buram" || (fx.background.isNotEmpty() && !hasMask)) renderBlur(input, oes, target, texMatrix, w, h) else null

        val program = if (oes) {
            programOes ?: Program(VERTEX, fragment(true)).also { programOes = it }
        } else {
            programRgb ?: Program(VERTEX, fragment(false)).also { programRgb = it }
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, slot.fbo)
        GLES20.glViewport(0, 0, w, h)
        program.use()
        bind(0, target, input.textureId, program.loc("uTex"))
        bind(1, GLES20.GL_TEXTURE_2D, blur?.tex ?: 0, program.loc("uBlur"))
        bind(2, GLES20.GL_TEXTURE_2D, maskTex, program.loc("uMask"))
        GLES20.glUniformMatrix4fv(program.loc("uTexMatrix"), 1, false, texMatrix, 0)

        val aspect = w.toFloat() / h
        val step = max(w, h) / 640f
        GLES20.glUniform2f(program.loc("uStep"), step / w, step / h)
        GLES20.glUniform1f(program.loc("uAspect"), aspect)
        GLES20.glUniform1i(program.loc("uRot"), frame.rotation)
        GLES20.glUniform1f(program.loc("uBeauty"), if (fx.beauty) 1f else 0f)
        GLES20.glUniform1i(program.loc("uColor"), COLOR_IDS[fx.color] ?: 0)
        GLES20.glUniform1i(program.loc("uBg"), BG_IDS[fx.background] ?: 0)
        GLES20.glUniform1f(program.loc("uHasMask"), if (hasMask) 1f else 0f)
        setWarpUniforms(program, fx.warp, aspect)

        draw(program)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        for (unit in 2 downTo 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        }
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        GLES20.glFinish()
        GlUtil.checkNoGLES2Error(TAG)

        val converter = yuv ?: YuvConverter().also { yuv = it }
        slot.inUse = true
        val result = TextureBufferImpl(
            w, h, VideoFrame.TextureBuffer.Type.RGB, slot.tex, Matrix(), handler, converter,
            Runnable { slot.inUse = false }
        )
        return VideoFrame(result, frame.rotation, frame.timestampNs)
    }

    private fun renderBlur(
        input: VideoFrame.TextureBuffer,
        oes: Boolean,
        target: Int,
        texMatrix: FloatArray,
        w: Int,
        h: Int
    ): Slot {
        val bw = max(2, w / 8)
        val bh = max(2, h / 8)
        var slot = blurSlot
        if (slot == null || slot.w != bw || slot.h != bh) {
            slot?.let(::deleteSlot)
            slot = createSlot(bw, bh).also { blurSlot = it }
        }
        val program = if (oes) {
            blurOes ?: Program(VERTEX, blurFragment(true)).also { blurOes = it }
        } else {
            blurRgb ?: Program(VERTEX, blurFragment(false)).also { blurRgb = it }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, slot.fbo)
        GLES20.glViewport(0, 0, bw, bh)
        program.use()
        bind(0, target, input.textureId, program.loc("uTex"))
        GLES20.glUniformMatrix4fv(program.loc("uTexMatrix"), 1, false, texMatrix, 0)
        GLES20.glUniform2f(program.loc("uStep"), 2f / w, 2f / h)
        draw(program)
        return slot
    }

    private fun setWarpUniforms(program: Program, warp: String, aspect: Float) {
        val target = targetFace
        if (warp.isEmpty() || target == null || SystemClock.elapsedRealtime() - faceSeenAt > 600) {
            smoothFace = null
            GLES20.glUniform1i(program.loc("uCount"), 0)
            return
        }
        val previous = smoothFace
        fun mix(a: PointF, b: PointF) = PointF(a.x + (b.x - a.x) * 0.45f, a.y + (b.y - a.y) * 0.45f)
        val face = if (previous == null) target else Face(
            mix(previous.eyeA, target.eyeA), mix(previous.eyeB, target.eyeB),
            mix(previous.nose, target.nose), mix(previous.mouth, target.mouth)
        )
        smoothFace = face

        fun metric(p: PointF) = PointF(p.x * aspect, p.y)
        val a = metric(face.eyeA)
        val b = metric(face.eyeB)
        val nose = metric(face.nose)
        val mouth = metric(face.mouth)
        val cx = (a.x + b.x) / 2
        val cy = (a.y + b.y) / 2
        val unit = hypot(b.x - a.x, b.y - a.y)
        if (unit < 0.01f) {
            GLES20.glUniform1i(program.loc("uCount"), 0)
            return
        }
        var rx = (b.x - a.x) / unit
        var ry = (b.y - a.y) / unit
        // Sumbu "bawah" wajah harus mengarah ke mulut.
        var dx = -ry
        var dy = rx
        if (dx * (mouth.x - cx) + dy * (mouth.y - cy) < 0) {
            dx = -dx
            dy = -dy
        }
        fun localY(p: PointF) = ((p.x - cx) * dx + (p.y - cy) * dy) / unit
        val noseY = localY(nose)
        val mouthY = localY(mouth) - 0.15f

        // cx, cy, radiusX, radiusY, kuatX, kuatY (satuan: jarak antar mata)
        fun eyes(r: Float, s: Float) = listOf(
            floatArrayOf(-0.5f, 0f, r, r, s, s),
            floatArrayOf(0.5f, 0f, r, r, s, s)
        )
        val bulges: List<FloatArray> = when (warp) {
            "goof" -> eyes(0.55f, 0.35f) + listOf(
                floatArrayOf(0f, mouthY, 1.4f, 0.85f, 0.45f, -0.2f),
                floatArrayOf(0f, mouthY, 2.0f, 1.6f, 0.2f, 0f)
            )
            "mata" -> eyes(0.65f, 0.38f)
            "tembem" -> listOf(
                floatArrayOf(-0.8f, noseY + 0.2f, 1f, 1f, 0.42f, 0.3f),
                floatArrayOf(0.8f, noseY + 0.2f, 1f, 1f, 0.42f, 0.3f)
            )
            "tirus" -> listOf(floatArrayOf(0f, mouthY, 2.1f, 1.7f, -0.25f, 0f))
            "hidung" -> listOf(floatArrayOf(0f, noseY - 0.1f, 0.8f, 0.8f, 0.55f, 0.45f))
            "mulut" -> listOf(floatArrayOf(0f, mouthY, 1f, 0.7f, 0.5f, 0.5f))
            "alien" -> eyes(0.65f, 0.45f) + listOf(
                floatArrayOf(0f, -1f, 2f, 1.4f, 0.3f, 0.2f),
                floatArrayOf(0f, mouthY + 0.2f, 1.8f, 1.5f, -0.35f, 0f)
            )
            else -> emptyList()
        }

        val data = FloatArray(16)
        val strength = FloatArray(8)
        bulges.take(4).forEachIndexed { i, v ->
            data[i * 4] = cx + (rx * v[0] + dx * v[1]) * unit
            data[i * 4 + 1] = cy + (ry * v[0] + dy * v[1]) * unit
            data[i * 4 + 2] = v[2] * unit
            data[i * 4 + 3] = v[3] * unit
            strength[i * 2] = v[4]
            strength[i * 2 + 1] = v[5]
        }
        GLES20.glUniform1i(program.loc("uCount"), bulges.size.coerceAtMost(4))
        GLES20.glUniform4fv(program.loc("uB"), 4, data, 0)
        GLES20.glUniform2fv(program.loc("uS"), 4, strength, 0)
        GLES20.glUniform2f(program.loc("uRight"), rx, ry)
        GLES20.glUniform2f(program.loc("uDown"), dx, dy)
    }

    private fun analyze(frame: VideoFrame, fx: VideoEffects) {
        val now = SystemClock.elapsedRealtime()
        val needFace = fx.warp.isNotEmpty() && !faceBusy && now - lastFace >= DETECT_WARP_MS
        val needMask = fx.background.isNotEmpty() && !maskBusy && now - lastMask >= DETECT_MASK_MS
        if (!needFace && !needMask) return

        val buffer = frame.buffer
        val ratio = 360f / max(buffer.width, buffer.height)
        val w = (buffer.width * ratio).toInt() and 1.inv()
        val h = (buffer.height * ratio).toInt() and 1.inv()
        val small = buffer.cropAndScale(0, 0, buffer.width, buffer.height, w, h)
        val i420 = small.toI420()
        small.release()
        if (i420 == null) return

        val nv21 = ByteArray(w * h * 3 / 2)
        val yPlane = i420.dataY
        val uPlane = i420.dataU
        val vPlane = i420.dataV
        for (row in 0 until h) {
            yPlane.position(row * i420.strideY)
            yPlane.get(nv21, row * w, w)
        }
        var o = w * h
        for (row in 0 until h / 2) {
            for (col in 0 until w / 2) {
                nv21[o++] = vPlane.get(row * i420.strideV + col)
                nv21[o++] = uPlane.get(row * i420.strideU + col)
            }
        }
        i420.release()

        val rotation = frame.rotation
        val image = InputImage.fromByteArray(nv21, w, h, rotation, InputImage.IMAGE_FORMAT_NV21)
        val uw = if (rotation % 180 == 0) w.toFloat() else h.toFloat()
        val uh = if (rotation % 180 == 0) h.toFloat() else w.toFloat()

        if (needFace) {
            faceBusy = true
            lastFace = now
            detector().process(image)
                .addOnSuccessListener(mlExecutor) { faces ->
                    val face = faces.maxByOrNull { it.boundingBox.width() } ?: return@addOnSuccessListener
                    fun point(type: Int): PointF? = face.getLandmark(type)?.position?.let {
                        toTexture(it.x / uw, it.y / uh, rotation)
                    }
                    targetFace = Face(
                        point(FaceLandmark.LEFT_EYE) ?: return@addOnSuccessListener,
                        point(FaceLandmark.RIGHT_EYE) ?: return@addOnSuccessListener,
                        point(FaceLandmark.NOSE_BASE) ?: return@addOnSuccessListener,
                        point(FaceLandmark.MOUTH_BOTTOM) ?: return@addOnSuccessListener
                    )
                    faceSeenAt = SystemClock.elapsedRealtime()
                }
                .addOnCompleteListener(mlExecutor) { faceBusy = false }
        }
        if (needMask) {
            maskBusy = true
            lastMask = now
            segmenter().process(image)
                .addOnSuccessListener(mlExecutor) { result ->
                    val floats = result.buffer.order(ByteOrder.nativeOrder())
                    floats.rewind()
                    val size = result.width * result.height
                    val bytes = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
                    for (i in 0 until size) bytes.put((floats.float * 255f).toInt().toByte())
                    bytes.rewind()
                    pendingMask = Mask(bytes, result.width, result.height)
                }
                .addOnFailureListener(mlExecutor) { Log.w(TAG, "Segmentasi gagal", it) }
                .addOnCompleteListener(mlExecutor) { maskBusy = false }
        }
    }

    /** Koordinat gambar tegak (asal kiri atas) ke koordinat tekstur buffer. */
    private fun toTexture(x: Float, y: Float, rotation: Int): PointF {
        val (bx, by) = when (rotation) {
            90 -> y to 1f - x
            180 -> 1f - x to 1f - y
            270 -> 1f - y to x
            else -> x to y
        }
        return PointF(bx, 1f - by)
    }

    private fun detector(): FaceDetector = faceDetector ?: FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.15f)
            .build()
    ).also { faceDetector = it }

    private fun segmenter(): Segmenter = segmenter ?: Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
            .enableRawSizeMask()
            .build()
    ).also { segmenter = it }

    private fun uploadMask() {
        if (maskTex == 0) maskTex = GlUtil.generateTexture(GLES20.GL_TEXTURE_2D)
        val mask = pendingMask ?: return
        pendingMask = null
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, mask.w, mask.h, 0,
            GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, mask.data
        )
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        hasMask = true
    }

    private fun obtainSlot(w: Int, h: Int): Slot? {
        val stale = slots.filter { !it.inUse && (it.w != w || it.h != h) }
        stale.forEach(::deleteSlot)
        slots.removeAll(stale)
        slots.firstOrNull { !it.inUse && it.w == w && it.h == h }?.let { return it }
        if (slots.size >= MAX_SLOTS) return null
        return createSlot(w, h).also { slots.add(it) }
    }

    private fun createSlot(w: Int, h: Int): Slot {
        val tex = GlUtil.generateTexture(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        val ids = IntArray(1)
        GLES20.glGenFramebuffers(1, ids, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ids[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return Slot(tex, ids[0], w, h)
    }

    private fun deleteSlot(slot: Slot) {
        GLES20.glDeleteFramebuffers(1, intArrayOf(slot.fbo), 0)
        GLES20.glDeleteTextures(1, intArrayOf(slot.tex), 0)
    }

    /** Wajib dipanggil di thread kamera, sebelum SurfaceTextureHelper dibuang. */
    fun release() {
        if (released) return
        released = true
        sink = null
        slots.forEach(::deleteSlot)
        slots.clear()
        blurSlot?.let(::deleteSlot)
        blurSlot = null
        if (maskTex != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTex), 0)
        listOfNotNull(programOes, programRgb, blurOes, blurRgb).forEach { it.release() }
        yuv?.release()
        yuv = null
        faceDetector?.close()
        segmenter?.close()
        mlExecutor.shutdown()
    }

    private fun bind(unit: Int, target: Int, texture: Int, location: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(target, texture)
        GLES20.glUniform1i(location, unit)
    }

    private fun draw(program: Program) {
        val position = GLES20.glGetAttribLocation(program.id, "aPos")
        GLES20.glEnableVertexAttribArray(position)
        quad.position(0)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(position)
    }

    private fun toGlMatrix(matrix: Matrix): FloatArray {
        val v = FloatArray(9)
        matrix.getValues(v)
        return floatArrayOf(
            v[0], v[3], 0f, v[6],
            v[1], v[4], 0f, v[7],
            0f, 0f, 1f, 0f,
            v[2], v[5], 0f, v[8]
        )
    }

    private class Program(vertex: String, fragment: String) {
        val id: Int = GLES20.glCreateProgram()
        private val locations = HashMap<String, Int>()

        init {
            val shaders = listOf(
                compile(GLES20.GL_VERTEX_SHADER, vertex),
                compile(GLES20.GL_FRAGMENT_SHADER, fragment)
            )
            shaders.forEach { GLES20.glAttachShader(id, it) }
            GLES20.glLinkProgram(id)
            val status = IntArray(1)
            GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, status, 0)
            shaders.forEach { GLES20.glDeleteShader(it) }
            check(status[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(id) }
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(shader) }
            return shader
        }

        fun use() = GLES20.glUseProgram(id)
        fun loc(name: String): Int = locations.getOrPut(name) { GLES20.glGetUniformLocation(id, name) }
        fun release() = GLES20.glDeleteProgram(id)
    }

    private companion object {
        val COLOR_IDS = mapOf("cerah" to 1, "hangat" to 2, "sejuk" to 3, "bw" to 4, "vintage" to 5, "vivid" to 6)
        val BG_IDS = mapOf("buram" to 1, "senja" to 2, "laut" to 3, "studio" to 4, "hutan" to 5)

        const val VERTEX = """
attribute vec2 aPos;
varying vec2 vUv;
void main() {
  vUv = aPos;
  gl_Position = vec4(aPos * 2.0 - 1.0, 0.0, 1.0);
}
"""

        private fun header(oes: Boolean): String {
            val extension = if (oes) "#extension GL_OES_EGL_image_external : require\n" else ""
            val sampler = if (oes) "samplerExternalOES" else "sampler2D"
            return extension + """
precision mediump float;
varying vec2 vUv;
uniform $sampler uTex;
uniform mat4 uTexMatrix;
uniform vec2 uStep;
vec3 src(vec2 uv) { return texture2D(uTex, (uTexMatrix * vec4(uv, 0.0, 1.0)).xy).rgb; }
"""
        }

        fun blurFragment(oes: Boolean): String = header(oes) + """
void main() {
  vec3 c = vec3(0.0);
  for (int x = -1; x <= 1; x++)
    for (int y = -1; y <= 1; y++)
      c += src(vUv + vec2(float(x), float(y)) * uStep * 1.5);
  gl_FragColor = vec4(c / 9.0, 1.0);
}
"""

        fun fragment(oes: Boolean): String = header(oes) + """
uniform sampler2D uBlur;
uniform sampler2D uMask;
uniform float uAspect;
uniform int uRot;
uniform float uBeauty;
uniform int uColor;
uniform int uBg;
uniform float uHasMask;
uniform int uCount;
uniform vec4 uB[4];
uniform vec2 uS[4];
uniform vec2 uRight;
uniform vec2 uDown;

vec2 warp(vec2 uv) {
  vec2 p = vec2(uv.x * uAspect, uv.y);
  for (int i = 0; i < 4; i++) {
    if (i >= uCount) break;
    vec2 d = p - uB[i].xy;
    vec2 l = vec2(dot(d, uRight), dot(d, uDown));
    float f = length(l / uB[i].zw);
    if (f < 1.0) {
      float k = (1.0 - f) * (1.0 - f);
      l *= vec2(1.0) - uS[i] * k;
      p = uB[i].xy + uRight * l.x + uDown * l.y;
    }
  }
  return vec2(p.x / uAspect, p.y);
}

vec3 smoothSkin(vec2 uv, vec3 c) {
  vec3 sum = c;
  float total = 1.0;
  for (int i = 0; i < 12; i++) {
    float a = float(i) * 0.5236;
    float r = mod(float(i), 2.0) < 0.5 ? 2.0 : 4.0;
    vec3 s = src(uv + vec2(cos(a), sin(a)) * uStep * r);
    vec3 d = s - c;
    float w = max(0.0, 1.0 - dot(d, d) * 40.0);
    sum += s * w;
    total += w;
  }
  vec3 soft = sum / total;
  float skin = smoothstep(0.02, 0.09, c.r - c.b) * smoothstep(0.15, 0.35, c.r);
  vec3 o = mix(c, soft, 0.35 + 0.55 * skin);
  return o + o * (1.0 - o) * 0.18;
}

vec3 grade(vec3 c) {
  float l = dot(c, vec3(0.299, 0.587, 0.114));
  if (uColor == 1) return c + c * (1.0 - c) * 0.45;
  if (uColor == 2) return c * vec3(1.10, 1.02, 0.88);
  if (uColor == 3) return c * vec3(0.90, 1.00, 1.12);
  if (uColor == 4) return vec3((l - 0.5) * 1.15 + 0.5);
  if (uColor == 5) return mix(c, vec3(l) * vec3(1.15, 0.98, 0.76), 0.65) * 0.92 + 0.05;
  if (uColor == 6) return (mix(vec3(l), c, 1.4) - 0.5) * 1.08 + 0.5;
  return c;
}

vec3 scene(vec2 t) {
  if (uBg == 2) return mix(vec3(0.98, 0.55, 0.35), vec3(0.30, 0.16, 0.45), 1.0 - t.y);
  if (uBg == 3) return mix(vec3(0.02, 0.20, 0.35), vec3(0.45, 0.82, 0.90), 1.0 - t.y);
  if (uBg == 4) return mix(vec3(0.62, 0.62, 0.65), vec3(0.12, 0.12, 0.15), distance(t, vec2(0.5, 0.35)));
  return mix(vec3(0.05, 0.18, 0.12), vec3(0.45, 0.65, 0.40), 1.0 - t.y);
}

void main() {
  vec2 uv = warp(vUv);
  vec3 c = src(uv);
  if (uBeauty > 0.5) c = smoothSkin(uv, c);
  if (uBg > 0) {
    float bx = uv.x;
    float by = 1.0 - uv.y;
    vec2 t = vec2(bx, by);
    if (uRot == 90) t = vec2(1.0 - by, bx);
    else if (uRot == 180) t = vec2(1.0 - bx, 1.0 - by);
    else if (uRot == 270) t = vec2(by, 1.0 - bx);
    float person = uHasMask > 0.5 ? smoothstep(0.2, 0.6, texture2D(uMask, t).r) : 0.0;
    vec3 back;
    if (uBg == 1 || uHasMask < 0.5) {
      back = vec3(0.0);
      for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
          back += texture2D(uBlur, uv + vec2(float(x), float(y)) * uStep * 8.0).rgb;
      back /= 9.0;
    } else {
      back = scene(t);
    }
    // Masker belum siap: tampilkan diri yang diburamkan, jangan hilang.
    c = mix(back, c, person);
  }
  gl_FragColor = vec4(clamp(grade(c), 0.0, 1.0), 1.0);
}
"""
    }
}
