package com.lnconnect.app.ui.screens.media

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

private enum class CameraCaptureMode(val label: String) {
    PHOTO("Foto"),
    VIDEO("Video"),
    VIDEO_NOTE("Catatan Video")
}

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

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA] == true || hasCameraPerm
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO] == true || hasAudioPerm
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasAudioPerm) {
            permLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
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
                val previewBuilder = Preview.Builder()
                if (isVideoMode) {
                    previewBuilder.setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                            .build()
                    )
                }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isVideoNoteMode) Color(0xFF051814) else Color.Black)
    ) {
        if (!hasCameraPerm) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                Surface(
                    onClick = onClose,
                    color = Color.Transparent
                ) {
                    Text(
                        text = "Batal",
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            return@Box
        }

        if (isVideoNoteMode) {
            // WhatsApp-style circular viewfinder in the center with animated ring
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val ringProgress = (recordElapsedMs.toFloat() / MAX_VIDEO_NOTE_MS.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier.size(296.dp),
                    contentAlignment = Alignment.Center
                ) {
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

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup kamera", tint = Color.White)
            }

            if (isRecording) {
                Surface(
                    color = colors.danger,
                    shape = LNTheme.shapes.pill
                ) {
                    Text(
                        text = "REC ${MediaHelper.formatDuration(recordElapsedMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        val icon = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                            ImageCapture.FLASH_MODE_OFF -> Icons.Rounded.FlashOff
                            else -> Icons.Rounded.FlashAuto
                        }
                        Icon(icon, contentDescription = "Mode flash", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = { if (!isRecording) useFrontCamera = !useFrontCamera },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Ganti kamera", tint = Color.White)
                }
            }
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

        // Bottom mode selector & shutter
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraCaptureMode.entries.forEach { mode ->
                    val selected = captureMode == mode
                    Surface(
                        onClick = {
                            if (!isRecording) {
                                captureMode = mode
                                if (mode == CameraCaptureMode.VIDEO_NOTE) {
                                    useFrontCamera = true
                                }
                            }
                        },
                        shape = LNTheme.shapes.pill,
                        color = if (selected) colors.primaryStart else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier.testTag("camera_mode_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val icon = when (mode) {
                                CameraCaptureMode.PHOTO -> Icons.Rounded.PhotoCamera
                                CameraCaptureMode.VIDEO -> Icons.Rounded.Videocam
                                CameraCaptureMode.VIDEO_NOTE -> Icons.Rounded.RadioButtonChecked
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(mode.label, color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isVideoMode) colors.danger else Color.White)
                    .clickable {
                        val outDir = File(context.cacheDir, "media_out").apply { mkdirs() }
                        if (!isVideoMode) {
                            val ic = imageCapture ?: return@clickable
                            val outFile = File(outDir, "cam_${UUID.randomUUID()}.jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(outFile)
                                .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = useFrontCamera })
                                .build()
                            ic.takePicture(
                                opts,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        onCaptured(outFile.absolutePath, false, false)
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
                                val vc = videoCapture ?: return@clickable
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
                    .testTag("camera_shutter_button"),
                contentAlignment = Alignment.Center
            ) {
                if (isRecording) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Hentikan rekaman",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}
