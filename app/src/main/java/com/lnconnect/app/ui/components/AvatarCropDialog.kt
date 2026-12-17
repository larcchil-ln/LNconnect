package com.lnconnect.app.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.imageLoader
import coil.request.ImageRequest
import java.io.File
import kotlin.math.max

@Composable
fun AvatarCropDialog(uri: Uri, onDismiss: () -> Unit, onCropped: (Uri) -> Unit) =
    CropDialog(uri, aspect = 1f, circle = true, onDismiss = onDismiss, onCropped = onCropped)

/** Pemotong foto: geser, cubit/slider zoom, putar, dan (opsional) gelapkan. [aspect] = lebar / tinggi. */
@Composable
fun CropDialog(
    uri: Uri,
    aspect: Float,
    circle: Boolean = false,
    allowDim: Boolean = false,
    onDismiss: () -> Unit,
    onCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var dim by remember(uri) { mutableFloatStateOf(0f) }
    var frame by remember { mutableStateOf(Size(1f, 1f)) }

    fun scaleFor(bmp: Bitmap) = max(frame.width / bmp.width, frame.height / bmp.height) * zoom
    fun clamp(bmp: Bitmap, value: Offset): Offset {
        val s = scaleFor(bmp)
        val mx = ((bmp.width * s - frame.width) / 2f).coerceAtLeast(0f)
        val my = ((bmp.height * s - frame.height) / 2f).coerceAtLeast(0f)
        return Offset(value.x.coerceIn(-mx, mx), value.y.coerceIn(-my, my))
    }

    LaunchedEffect(uri) {
        val request = ImageRequest.Builder(context).data(uri).size(2048).allowHardware(false).build()
        bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        failed = bitmap == null
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Text(if (failed) "Foto tidak dapat dibuka" else "Geser dan cubit untuk memotong", color = Color.White, modifier = Modifier.padding(20.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                val fitWidth = minOf(maxWidth, maxHeight * aspect)
                bitmap?.let { bmp ->
                    val image = remember(bmp) { bmp.asImageBitmap() }
                    Canvas(
                        Modifier.width(fitWidth).aspectRatio(aspect).clipToBounds()
                            .onSizeChanged { frame = Size(it.width.toFloat(), it.height.toFloat()) }
                            .pointerInput(bmp) {
                                detectTransformGestures { _, pan, gesture, _ ->
                                    zoom = (zoom * gesture).coerceIn(1f, 6f)
                                    offset = clamp(bmp, offset + pan)
                                }
                            }
                    ) {
                        val s = scaleFor(bmp)
                        val w = (bmp.width * s).toInt()
                        val h = (bmp.height * s).toInt()
                        drawImage(image, dstOffset = IntOffset(((size.width - w) / 2 + offset.x).toInt(), ((size.height - h) / 2 + offset.y).toInt()), dstSize = IntSize(w, h))
                        drawRect(Color.Black.copy(alpha = dim))
                        if (circle) drawCircle(Color.White, radius = size.minDimension / 2 - 2f, style = Stroke(3f))
                        else drawRect(Color.White, style = Stroke(3f))
                    }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Zoom", color = Color.White)
                Slider(value = zoom, valueRange = 1f..6f, onValueChange = { z ->
                    zoom = z
                    bitmap?.let { offset = clamp(it, offset) }
                })
                if (allowDim) {
                    Text("Gelapkan", color = Color.White)
                    Slider(value = dim, valueRange = 0f..0.7f, onValueChange = { dim = it })
                }
                TextButton(enabled = bitmap != null, onClick = {
                    bitmap?.let {
                        bitmap = Bitmap.createBitmap(it, 0, 0, it.width, it.height, Matrix().apply { postRotate(90f) }, true)
                        zoom = 1f
                        offset = Offset.Zero
                    }
                }) { Text("Putar 90°", color = Color.White) }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Batal", color = Color.White) }
                Button(enabled = bitmap != null, onClick = {
                    val bmp = bitmap ?: return@Button
                    val s = scaleFor(bmp)
                    val cw = (frame.width / s).toInt().coerceIn(1, bmp.width)
                    val ch = (frame.height / s).toInt().coerceIn(1, bmp.height)
                    val x = ((bmp.width - cw) / 2f - offset.x / s).toInt().coerceIn(0, bmp.width - cw)
                    val y = ((bmp.height - ch) / 2f - offset.y / s).toInt().coerceIn(0, bmp.height - ch)
                    // Salinan baru agar penggelapan tidak mengubah bitmap asli/cache.
                    val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(out).apply {
                        drawBitmap(bmp, -x.toFloat(), -y.toFloat(), null)
                        drawColor(android.graphics.Color.argb((dim * 255).toInt(), 0, 0, 0))
                    }
                    val file = File(context.cacheDir, "crop_${System.currentTimeMillis()}.jpg")
                    file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    onCropped(Uri.fromFile(file))
                }) { Text("Simpan") }
            }
        }
    }
}
