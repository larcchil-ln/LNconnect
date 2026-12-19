package com.lnconnect.app.ui.screens.media

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

private enum class CameraCaptureMode(val label: String) {
    VIDEO("Video"),
    PHOTO("Foto"),
    VIDEO_NOTE("Catatan video")
}

private enum class CameraEffect(val label: String, val swatch: Color) {
    NORMAL("Normal", Color(0xFFE0E0E0)),
    MONO("Hitam Putih", Color(0xFF757575)),
    NOIR("Noir", Color(0xFF212121)),
    SEPIA("Sepia", Color(0xFF8D6E4B)),
    VINTAGE("Vintage", Color(0xFFB08D57)),
    COOL("Dingin", Color(0xFF4FA3E0)),
    WARM("Hangat", Color(0xFFF2994A)),
    VIVID("Cerah", Color(0xFFE91E8C)),
    FADE("Pudar", Color(0xFFCFC3D6));

    fun matrix(): android.graphics.ColorMatrix? {
        fun cm(vararg v: Float) = android.graphics.ColorMatrix(v)
        fun contrast(scale: Float, offset: Float) = cm(
            scale, 0f, 0f, 0f, offset,
            0f, scale, 0f, 0f, offset,
            0f, 0f, scale, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        )
        return when (this) {
            NORMAL -> null
            MONO -> android.graphics.ColorMatrix().apply { setSaturation(0f) }
            NOIR -> android.graphics.ColorMatrix().apply {
                setSaturation(0f)
                postConcat(contrast(1.35f, -44.6f))
            }
            SEPIA -> cm(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            VINTAGE -> cm(
                0.90f, 0.10f, 0.00f, 0f, 10f,
                0.05f, 0.85f, 0.05f, 0f, 5f,
                0.00f, 0.10f, 0.70f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            COOL -> cm(
                0.90f, 0f, 0f, 0f, 0f,
                0f, 1.00f, 0f, 0f, 0f,
                0f, 0f, 1.15f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            )
            WARM -> cm(
                1.12f, 0f, 0f, 0f, 6f,
                0f, 1.00f, 0f, 0f, 0f,
                0f, 0f, 0.88f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            VIVID -> android.graphics.ColorMatrix().apply {
                setSaturation(1.5f)
                postConcat(contrast(1.1f, -12.8f))
            }
            FADE -> android.graphics.ColorMatrix().apply {
                setSaturation(0.8f)
                postConcat(contrast(0.85f, 31f))
            }
        }
    }
}

/** Pasang filter warna ke pratinjau (TextureView di dalam PreviewView). */
private fun applyPreviewEffect(previewView: PreviewView, effect: CameraEffect) {
    val paint = effect.matrix()?.let {
        android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(it) }
    }
    for (i in 0 until previewView.childCount) {
        (previewView.getChildAt(i) as? android.view.TextureView)?.setLayerPaint(paint)
    }
}

/** Terapkan filter yang sama ke file JPEG hasil jepretan (orientasi EXIF dipertahankan). */
private fun applyEffectToJpeg(file: File, effect: CameraEffect): Boolean = runCatching {
    val cm = effect.matrix() ?: return true
    val path = file.absolutePath
    val orientation = ExifInterface(path).getAttribute(ExifInterface.TAG_ORIENTATION)
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
    val src = android.graphics.BitmapFactory.decodeFile(
        path,
        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: error("decode gagal")
    val out = android.graphics.Bitmap.createBitmap(src.width, src.height, android.graphics.Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(cm)
    }
    android.graphics.Canvas(out).drawBitmap(src, 0f, 0f, paint)
    src.recycle()
    file.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
    out.recycle()
    if (orientation != null) {
        ExifInterface(path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation)
            saveAttributes()
        }
    }
    true
}.getOrDefault(false)

private data class CameraGalleryItem(val uri: Uri, val isVideo: Boolean)

private fun galleryPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasGalleryPermission(context: Context): Boolean {
    fun granted(p: String) =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 33 ->
            (granted(Manifest.permission.READ_MEDIA_IMAGES) && granted(Manifest.permission.READ_MEDIA_VIDEO)) ||
                (Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun loadRecentGallery(context: Context, limit: Int = 30): List<CameraGalleryItem> = runCatching {
    val collection = MediaStore.Files.getContentUri("external")
    val idCol = MediaStore.Files.FileColumns._ID
    val typeCol = MediaStore.Files.FileColumns.MEDIA_TYPE
    val args = Bundle().apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "$typeCol IN (?, ?)")
        putStringArray(
            ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
            arrayOf(
                MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
                MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
            )
        )
        putStringArray(
            ContentResolver.QUERY_ARG_SORT_COLUMNS,
            arrayOf(MediaStore.Files.FileColumns.DATE_ADDED)
        )
        putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
    }
    val out = mutableListOf<CameraGalleryItem>()
    context.contentResolver.query(collection, arrayOf(idCol, typeCol), args, null)?.use { c ->
        val iId = c.getColumnIndexOrThrow(idCol)
        val iType = c.getColumnIndexOrThrow(typeCol)
        while (c.moveToNext()) {
            val isVideo = c.getInt(iType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
            val base = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            out += CameraGalleryItem(ContentUris.withAppendedId(base, c.getLong(iId)), isVideo)
        }
    }
    out
}.getOrDefault(emptyList())

/** Salin media pilihan galeri ke cache supaya alurnya sama dengan hasil kamera. */
private fun copyUriToCache(context: Context, uri: Uri, isVideo: Boolean): File? = runCatching {
    val dir = File(context.cacheDir, "media_out").apply { mkdirs() }
    val mime = context.contentResolver.getType(uri).orEmpty()
    val ext = when {
        isVideo -> "mp4"
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        else -> "jpg"
    }
    val file = File(dir, "gal_${UUID.randomUUID()}.$ext")
    context.contentResolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { output -> input.copyTo(output) }
    } ?: error("tidak bisa dibaca")
    file
}.getOrNull()

private const val MAX_VIDEO_NOTE_MS = 60_000L
// Sedikit di bawah batas unggah 45 MB agar rekaman berhenti & tetap tersimpan.
private const val MAX_RECORD_BYTES = 44L * 1024L * 1024L

@Composable
fun CameraCaptureScreen(
    startVideoNote: Boolean = false,
    onCaptured: (path: String, isVideo: Boolean, isVideoNote: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LNTheme.colors

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var basePermsDone by remember { mutableStateOf(hasCameraPerm && hasAudioPerm) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA] == true || hasCameraPerm
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO] == true || hasAudioPerm
        basePermsDone = true
    }

    var hasGalleryPerm by remember { mutableStateOf(hasGalleryPermission(context)) }
    var galleryItems by remember { mutableStateOf<List<CameraGalleryItem>>(emptyList()) }
    val galleryPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { hasGalleryPerm = hasGalleryPermission(context) }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasAudioPerm) {
            permLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    // Minta izin galeri setelah izin kamera/mikrofon selesai (agar dialog tidak bertabrakan).
    LaunchedEffect(basePermsDone) {
        if (basePermsDone && !hasGalleryPerm) {
            galleryPermLauncher.launch(galleryPermissions())
        }
    }
    LaunchedEffect(hasGalleryPerm) {
        if (hasGalleryPerm) {
            galleryItems = withContext(Dispatchers.IO) { loadRecentGallery(context) }
        }
    }

    var captureMode by remember(startVideoNote) {
        mutableStateOf(if (startVideoNote) CameraCaptureMode.VIDEO_NOTE else CameraCaptureMode.PHOTO)
    }
    val isVideoMode = captureMode != CameraCaptureMode.PHOTO
    val isVideoNoteMode = captureMode == CameraCaptureMode.VIDEO_NOTE

    var useFrontCamera by remember(startVideoNote) { mutableStateOf(startVideoNote) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isRecording by remember { mutableStateOf(false) }
    var recordElapsedMs by remember { mutableLongStateOf(0L) }
    var statusError by remember { mutableStateOf<String?>(null) }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // TextureView: bisa dipotong bulat dan bisa dibalik (anti-mirror).
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var selectedEffect by remember { mutableStateOf(CameraEffect.NORMAL) }
    var effectsOpen by remember { mutableStateOf(false) }

    // Efek hanya untuk mode Foto: reset saat pindah mode.
    LaunchedEffect(captureMode) {
        if (captureMode != CameraCaptureMode.PHOTO) {
            selectedEffect = CameraEffect.NORMAL
            effectsOpen = false
        }
    }
    // TextureView bisa dibuat ulang saat kamera di-bind ulang, jadi pasang beberapa kali.
    LaunchedEffect(selectedEffect, hasCameraPerm, useFrontCamera, isVideoMode, flashMode) {
        listOf(0L, 150L, 400L, 800L, 1500L).forEach {
            delay(it)
            applyPreviewEffect(previewView, selectedEffect)
        }
    }

    LaunchedEffect(isRecording, isVideoNoteMode) {
        if (isRecording) {
            val start = System.currentTimeMillis()
            while (isRecording) {
                val elapsed = System.currentTimeMillis() - start
                recordElapsedMs = elapsed
                if (isVideoNoteMode && elapsed >= MAX_VIDEO_NOTE_MS) {
                    activeRecording?.stop()
                    isRecording = false
                    break
                }
                delay(100L)
            }
        } else {
            recordElapsedMs = 0L
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeRecording?.stop()
        }
    }

    LaunchedEffect(hasCameraPerm, useFrontCamera, isVideoMode, flashMode) {
        if (!hasCameraPerm) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                // PreviewView otomatis me-mirror kamera depan; balik lagi supaya
                // tampilan sama persis dengan hasil foto/video yang dikirim.
                // Kamera depan tampil seperti cermin; hasil foto/video ikut di-mirror.
                previewView.scaleX = 1f
                val ratio169 = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .build()
                val previewBuilder = Preview.Builder().setResolutionSelector(ratio169)
                val preview = previewBuilder.build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                if (isVideoMode) {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                            )
                        )
                        .setTargetVideoEncodingBitRate(if (isVideoNoteMode) 3_000_000 else 5_000_000)
                        .build()
                    val vc = VideoCapture.Builder(recorder)
                        .setMirrorMode(
                            androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY
                        )
                        .build()
                    videoCapture = vc
                    imageCapture = null
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, vc)
                } else {
                    val ic = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setResolutionSelector(ratio169)
                        .setFlashMode(flashMode)
                        .build()
                    imageCapture = ic
                    videoCapture = null
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, ic)
                }
            }.onFailure {
                statusError = "Kamera tidak tersedia pada perangkat ini."
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val scope = rememberCoroutineScope()

    fun deliverGalleryUri(uri: Uri, isVideo: Boolean) {
        scope.launch {
            val file = withContext(Dispatchers.IO) { copyUriToCache(context, uri, isVideo) }
            if (file != null) {
                onCaptured(file.absolutePath, isVideo, false)
            } else {
                statusError = "Gagal membuka media."
            }
        }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val isVideo = context.contentResolver.getType(uri).orEmpty().startsWith("video")
            deliverGalleryUri(uri, isVideo)
        }
    }

    fun onShutter() {
        val outDir = File(context.cacheDir, "media_out").apply { mkdirs() }
        if (!isVideoMode) {
            val ic = imageCapture ?: return
            val outFile = File(outDir, "cam_${UUID.randomUUID()}.jpg")
            val opts = ImageCapture.OutputFileOptions.Builder(outFile)
                .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = useFrontCamera })
                .build()
            ic.takePicture(
                opts,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        val fx = selectedEffect
                        if (fx == CameraEffect.NORMAL) {
                            onCaptured(outFile.absolutePath, false, false)
                        } else {
                            scope.launch {
                                withContext(Dispatchers.IO) { applyEffectToJpeg(outFile, fx) }
                                onCaptured(outFile.absolutePath, false, false)
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        statusError = "Gagal mengambil foto."
                    }
                }
            )
        } else {
            if (isRecording) {
                activeRecording?.stop()
                isRecording = false
            } else {
                val vc = videoCapture ?: return
                val prefix = if (isVideoNoteMode) "vnote" else "vid"
                val outFile = File(outDir, "${prefix}_${UUID.randomUUID()}.mp4")
                val opts = FileOutputOptions.Builder(outFile)
                    .setFileSizeLimit(MAX_RECORD_BYTES)
                    .build()
                var pending = vc.output.prepareRecording(context, opts)
                if (hasAudioPerm) {
                    pending = pending.withAudioEnabled()
                }
                activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> isRecording = true
                        is VideoRecordEvent.Finalize -> {
                            isRecording = false
                            if (!event.hasError() ||
                                event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED
                            ) {
                                onCaptured(outFile.absolutePath, true, isVideoNoteMode)
                            } else {
                                outFile.delete()
                                statusError = "Gagal merekam video."
                            }
                        }
                    }
                }
            }
        }
    }

    if (!hasCameraPerm) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = null,
                tint = colors.iconPrimary,
                modifier = Modifier.size(54.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Izin Kamera Diperlukan",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "LNConnect membutuhkan akses kamera untuk mengambil foto, video, atau catatan video.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            GradientPillButton(
                text = "Izinkan Kamera",
                onClick = {
                    permLauncher.launch(
                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                    )
                }
            )
            Spacer(Modifier.height(12.dp))
            Surface(onClick = onClose, color = Color.Transparent) {
                Text(
                    text = "Batal",
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        return
    }

    val showStrip = captureMode != CameraCaptureMode.VIDEO_NOTE &&
        !isRecording && !effectsOpen && galleryItems.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isVideoNoteMode) Color(0xFF051814) else Color.Black)
    ) {
        // ── Bar atas: tutup · (REC) · flash ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup kamera", tint = Color.White)
            }

            if (isRecording) {
                Surface(color = colors.danger, shape = LNTheme.shapes.pill) {
                    Text(
                        text = "REC ${MediaHelper.formatDuration(recordElapsedMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (!isVideoMode) {
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                            else -> ImageCapture.FLASH_MODE_AUTO
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    val icon = when (flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                        ImageCapture.FLASH_MODE_OFF -> Icons.Rounded.FlashOff
                        else -> Icons.Rounded.FlashAuto
                    }
                    Icon(icon, contentDescription = "Mode flash", tint = Color.White)
                }
            } else {
                Spacer(Modifier.size(44.dp))
            }
        }

        // ── Area pratinjau + strip galeri + tombol ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isVideoNoteMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val ringProgress = (recordElapsedMs.toFloat() / MAX_VIDEO_NOTE_MS.toFloat()).coerceIn(0f, 1f)
                    Box(modifier = Modifier.size(296.dp), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(278.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                        ) {
                            AndroidView(
                                factory = {
                                    (previewView.parent as? ViewGroup)?.removeView(previewView)
                                    previewView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 5.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.24f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke)
                            )
                            if (isRecording && ringProgress > 0f) {
                                drawArc(
                                    color = colors.primaryEnd,
                                    startAngle = -90f,
                                    sweepAngle = 360f * ringProgress,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (isRecording) {
                            "Merekam Catatan Video • ${MediaHelper.formatDuration(recordElapsedMs)} / 1:00"
                        } else {
                            "Ketuk tombol merah untuk merekam catatan video"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                }
            } else {
                AndroidView(
                    factory = {
                        (previewView.parent as? ViewGroup)?.removeView(previewView)
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            statusError?.let { err ->
                Surface(
                    color = colors.danger.copy(alpha = 0.9f),
                    shape = LNTheme.shapes.pill,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Text(
                        text = err,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
                    .padding(top = 24.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (effectsOpen && captureMode == CameraCaptureMode.PHOTO && !isRecording) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_effects_row")
                    ) {
                        items(CameraEffect.entries.toList(), key = { it.name }) { fx ->
                            val sel = fx == selectedEffect
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { selectedEffect = fx }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(fx.swatch)
                                        .border(
                                            if (sel) 3.dp else 1.dp,
                                            if (sel) Color.White else Color.White.copy(alpha = 0.35f),
                                            CircleShape
                                        )
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = fx.label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (showStrip) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(63.dp)
                            .testTag("camera_gallery_strip")
                    ) {
                        items(galleryItems, key = { it.uri.toString() }) { item ->
                            Box(
                                modifier = Modifier
                                    .size(63.dp)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { deliverGalleryUri(item.uri, item.isVideo) }
                            ) {
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (item.isVideo) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // kiri: galeri + efek
                    if (!isRecording) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterStart),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(26.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.5f))
                                    .clickable {
                                        pickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    }
                                    .testTag("camera_gallery_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = "Galeri", tint = Color.White)
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selectedEffect != CameraEffect.NORMAL) Color.White
                                        else Color.Black.copy(alpha = 0.5f)
                                    )
                                    .clickable {
                                        if (captureMode == CameraCaptureMode.PHOTO) {
                                            effectsOpen = !effectsOpen
                                        } else {
                                            Toast.makeText(context, "Efek tersedia di mode Foto", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .testTag("camera_effects_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = "Efek",
                                    tint = if (selectedEffect != CameraEffect.NORMAL) Color.Black else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // tengah: shutter
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(if (isVideoMode) colors.danger else Color.White)
                            .clickable { onShutter() }
                            .testTag("camera_shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRecording) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Hentikan rekaman",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // kanan: ganti kamera
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable { if (!isRecording) useFrontCamera = !useFrontCamera },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Ganti kamera", tint = Color.White)
                    }
                }
            }
        }

        // ── Tab mode di area hitam bawah ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CameraCaptureMode.entries.forEach { mode ->
                val selected = captureMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable {
                            if (!isRecording) {
                                captureMode = mode
                                if (mode == CameraCaptureMode.VIDEO_NOTE) useFrontCamera = true
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .testTag("camera_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = mode.label,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
