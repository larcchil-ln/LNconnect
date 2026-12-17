package com.lnconnect.app.ui.components

import android.graphics.Bitmap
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
fun AvatarCropDialog(uri: Uri, onDismiss: () -> Unit, onCropped: (Uri) -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var side by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(uri) {
        val request = ImageRequest.Builder(context).data(uri).size(2048).allowHardware(false).build()
        bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        failed = bitmap == null
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(if (failed) "Foto tidak dapat dibuka" else "Geser dan cubit untuk memotong", color = Color.White, modifier = Modifier.padding(20.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
                side = constraints.maxWidth.toFloat()
                bitmap?.let { bmp ->
                    val image = remember(bmp) { bmp.asImageBitmap() }
                    Canvas(Modifier.fillMaxSize().clipToBounds().pointerInput(bmp) {
                        detectTransformGestures { _, pan, gesture, _ ->
                            zoom = (zoom * gesture).coerceIn(1f, 6f)
                            val s = max(side / bmp.width, side / bmp.height) * zoom
                            val mx = (bmp.width * s - side) / 2f
                            val my = (bmp.height * s - side) / 2f
                            offset = Offset((offset.x + pan.x).coerceIn(-mx, mx), (offset.y + pan.y).coerceIn(-my, my))
                        }
                    }) {
                        val s = max(side / bmp.width, side / bmp.height) * zoom
                        val w = (bmp.width * s).toInt()
                        val h = (bmp.height * s).toInt()
                        drawImage(image, dstOffset = IntOffset(((side - w) / 2 + offset.x).toInt(), ((side - h) / 2 + offset.y).toInt()), dstSize = IntSize(w, h))
                        drawCircle(Color.White, radius = side / 2 - 2f, style = Stroke(3f))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Batal", color = Color.White) }
                Button(enabled = bitmap != null, onClick = {
                    val bmp = bitmap ?: return@Button
                    val s = max(side / bmp.width, side / bmp.height) * zoom
                    val size = (side / s).toInt().coerceIn(1, minOf(bmp.width, bmp.height))
                    val x = ((bmp.width - size) / 2f - offset.x / s).toInt().coerceIn(0, bmp.width - size)
                    val y = ((bmp.height - size) / 2f - offset.y / s).toInt().coerceIn(0, bmp.height - size)
                    val file = File(context.cacheDir, "avatar_crop_${System.currentTimeMillis()}.jpg")
                    file.outputStream().use { Bitmap.createBitmap(bmp, x, y, size, size).compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    onCropped(Uri.fromFile(file))
                }) { Text("Simpan") }
            }
        }
    }
}
