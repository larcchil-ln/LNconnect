package com.lnconnect.app.ui.screens.status

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import coil.imageLoader
import coil.request.ImageRequest
import com.lnconnect.app.data.media.StickerItem
import com.lnconnect.app.ui.components.CropDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.lnconnect.app.ui.theme.LNTheme

/** Ikon editor status dari path SVG (viewBox 24x24), garis membulat. */
private object EditorIcons {
    private fun icon(name: String, stroke: String = "", fill: String = "", width: Float = 1.9f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        if (fill.isNotEmpty()) b.addPath(PathParser().parsePathString(fill).toNodes(), fill = SolidColor(Color.Black))
        if (stroke.isNotEmpty()) b.addPath(
            PathParser().parsePathString(stroke).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
        return b.build()
    }

    val Close = icon("close", "M6 6l12 12 M18 6L6 18", width = 2.2f)
    val CropRotate = icon("crop_rotate", "M7 2.5v14a1.5 1.5 0 0 0 1.5 1.5h13 M2.5 7h14a1.5 1.5 0 0 1 1.5 1.5v13 M15 4h2.5A3.5 3.5 0 0 1 21 7.5V10 M17.5 2l-2.5 2 2.5 2")
    val Sticker = icon("sticker", "M20.5 12.5V8a4.5 4.5 0 0 0 -4.5 -4.5H8A4.5 4.5 0 0 0 3.5 8v8A4.5 4.5 0 0 0 8 20.5h4.5 M20.5 12.5a8 8 0 0 0 -8 8 M20.5 12.5h-3a5 5 0 0 0 -5 5v3")
    val At = icon("at", "M16 12a4 4 0 1 1 -8 0 4 4 0 0 1 8 0z M16 12v1.4a2.6 2.6 0 0 0 5.2 0V12a9.2 9.2 0 1 0 -3.6 7.3")
    val AddPhoto = icon("add_photo", "M11 4H6a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-5 M4 17l4.5 -4.5 3 3 2 -2 6.5 6.5 M16 5h6 M19 2v6")
    val StatusRing = icon("status_ring", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0 -18z M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0 -8z", width = 1.7f)
    val Send = icon("send", fill = "M3.3 20.3l17.6 -7.6a.8.8 0 0 0 0 -1.4L3.3 3.7a.8.8 0 0 0 -1.1 1L4.2 10.6l9.3 1.4 -9.3 1.4 -2 5.9a.8.8 0 0 0 1.1 1z")
}

private val EditorBlack = Color(0xFF000000)
private val EditorChip = Color(0xFF14191D)
private val EditorInput = Color(0xFF111A1F)

@Composable
private fun RoundTool(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(EditorChip).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Satu elemen tempelan di atas foto: teks, emoji, atau stiker. Posisi (cx, cy) berupa pecahan 0..1 dari foto. */
private data class EditorOverlay(
    val id: Long,
    val kind: Int, // 0 = teks, 1 = emoji, 2 = stiker
    val text: String = "",
    val color: Int = android.graphics.Color.WHITE,
    val stickerFile: File? = null,
    val stickerAspect: Float = 1f,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

private const val TEXT_SIZE_FRAC = 0.07f
private const val EMOJI_SIZE_FRAC = 0.18f
private const val STICKER_WIDTH_FRAC = 0.35f
private const val TEXT_MAX_WIDTH_FRAC = 0.8f

private val TextColors = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFFFD54F, 0xFFFF5252, 0xFF69F0AE, 0xFF40C4FF, 0xFFFF80AB
).map { it.toInt() }

private val EditorEmojis = listOf(
    "😀", "😂", "🤣", "🥰", "😍", "🤩", "😎", "🥳",
    "😘", "😉", "😊", "🙂", "😅", "🤔", "😢", "😭",
    "😮", "🤯", "😴", "😡", "🙌", "👍", "👏", "🙏",
    "🔥", "❤️", "💚", "💙", "💜", "💯", "✨", "🎉",
    "🎂", "🎁", "🌟", "⭐", "🌈", "☀️", "🌙", "🌸",
    "🚀", "☕", "🍕", "🍔", "🎵", "📸", "💬", "📞"
)

private val CropOptions = listOf(
    "Layar penuh (9:16)" to (9f / 16f),
    "Persegi (1:1)" to 1f,
    "Potret (4:5)" to (4f / 5f),
    "Lanskap (16:9)" to (16f / 9f)
)

/** Menggambar semua tempelan ke salinan foto, lalu menyimpannya sebagai JPEG di cache. */
private fun bakeEditedImage(context: Context, src: Bitmap, overlays: List<EditorOverlay>): Uri {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(out)
    val bw = out.width.toFloat()
    val bh = out.height.toFloat()
    overlays.forEach { o ->
        canvas.save()
        canvas.translate(o.cx * bw, o.cy * bh)
        canvas.rotate(o.rotation)
        canvas.scale(o.scale, o.scale)
        when (o.kind) {
            2 -> {
                val file = o.stickerFile
                val sticker = file?.let { BitmapFactory.decodeFile(it.absolutePath) }
                if (sticker != null) {
                    val w = STICKER_WIDTH_FRAC * bw
                    val h = w / o.stickerAspect
                    val dst = android.graphics.RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                    canvas.drawBitmap(sticker, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    sticker.recycle()
                }
            }
            else -> {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = o.color
                    textSize = (if (o.kind == 1) EMOJI_SIZE_FRAC else TEXT_SIZE_FRAC) * bw
                    if (o.kind == 0) {
                        typeface = Typeface.DEFAULT_BOLD
                        setShadowLayer(0.006f * bw, 0f, 0.003f * bw, 0x80000000.toInt())
                    }
                }
                val maxW = (TEXT_MAX_WIDTH_FRAC * bw).toInt().coerceAtLeast(1)
                val layout = StaticLayout.Builder.obtain(o.text, 0, o.text.length, paint, maxW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .build()
                canvas.translate(-layout.width / 2f, -layout.height / 2f)
                layout.draw(canvas)
            }
        }
        canvas.restore()
    }
    val file = File(context.cacheDir, "status_edit_${System.currentTimeMillis()}.jpg")
    file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    out.recycle()
    return Uri.fromFile(file)
}

/**
 * Editor status foto/video layar penuh: tombol alat di atas (potong & putar, stiker, teks),
 * pratinjau di tengah, kolom keterangan + chip "Status (N disertakan)" + tombol kirim di bawah.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaStatusEditor(
    pending: PendingStatusMedia,
    isPosting: Boolean,
    includedCount: Int,
    stickers: List<StickerItem>,
    onDismiss: () -> Unit,
    onPickAnother: () -> Unit,
    onPublish: (String, Uri?) -> Unit
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }

    var currentUri by remember(pending.uri) { mutableStateOf(pending.uri) }
    var bitmap by remember(pending.uri) { mutableStateOf<Bitmap?>(null) }
    var overlays by remember(pending.uri) { mutableStateOf(emptyList<EditorOverlay>()) }
    var selectedId by remember(pending.uri) { mutableStateOf<Long?>(null) }
    var nextId by remember(pending.uri) { mutableStateOf(1L) }
    var baking by remember { mutableStateOf(false) }

    var showCropChooser by remember { mutableStateOf(false) }
    var cropAspect by remember { mutableStateOf<Float?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showStickerSheet by remember { mutableStateOf(false) }

    LaunchedEffect(currentUri, pending.isVideo) {
        if (!pending.isVideo) {
            val request = ImageRequest.Builder(context).data(currentUri).size(1440).allowHardware(false).build()
            bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        }
    }

    fun addOverlay(build: (Long) -> EditorOverlay) {
        val id = nextId
        nextId += 1
        overlays = overlays + build(id)
        selectedId = id
    }

    val busy = isPosting || baking
    val canEdit = !pending.isVideo && bitmap != null && !busy

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            Modifier.fillMaxSize().background(EditorBlack).statusBarsPadding().navigationBarsPadding().imePadding()
        ) {
            // Bilah alat atas
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundTool({ if (!busy) onDismiss() }) {
                    Icon(EditorIcons.Close, "Tutup", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                if (!pending.isVideo) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoundTool({ if (canEdit) showCropChooser = true }) {
                            Icon(EditorIcons.CropRotate, "Potong & putar", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        RoundTool({ if (canEdit) showStickerSheet = true }) {
                            Icon(EditorIcons.Sticker, "Stiker", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        RoundTool({ if (canEdit) showTextDialog = true }) {
                            Text("Aa", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        }
                    }
                }
            }

            // Pratinjau media
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                if (pending.isVideo) {
                    AsyncImage(
                        model = pending.uri,
                        contentDescription = "Pratinjau media status",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(36.dp)) }
                } else if (bmp == null) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                } else {
                    val fit = min(constraints.maxWidth / bmp.width.toFloat(), constraints.maxHeight / bmp.height.toFloat())
                    val rw = bmp.width * fit
                    val rh = bmp.height * fit
                    val image = remember(bmp) { bmp.asImageBitmap() }
                    Box(
                        Modifier
                            .size(with(density) { rw.toDp() }, with(density) { rh.toDp() })
                            .clipToBounds()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { selectedId = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(image, "Pratinjau media status", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        overlays.forEach { o ->
                            val selected = selectedId == o.id
                            Box(
                                Modifier
                                    .graphicsLayer {
                                        translationX = (o.cx - 0.5f) * rw
                                        translationY = (o.cy - 0.5f) * rh
                                        scaleX = o.scale
                                        scaleY = o.scale
                                        rotationZ = o.rotation
                                    }
                                    .then(
                                        if (selected) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(6.dp))
                                        else Modifier
                                    )
                                    .pointerInput(o.id) { detectTapGestures(onTap = { selectedId = o.id }) }
                                    .pointerInput(o.id, rw, rh) {
                                        detectTransformGestures { _, pan, zoom, rot ->
                                            selectedId = o.id
                                            overlays = overlays.map { cur ->
                                                if (cur.id != o.id) cur else {
                                                    val rad = Math.toRadians(cur.rotation.toDouble())
                                                    val dx = (pan.x * cos(rad) - pan.y * sin(rad)).toFloat() * cur.scale
                                                    val dy = (pan.x * sin(rad) + pan.y * cos(rad)).toFloat() * cur.scale
                                                    cur.copy(
                                                        cx = (cur.cx + dx / rw).coerceIn(0f, 1f),
                                                        cy = (cur.cy + dy / rh).coerceIn(0f, 1f),
                                                        scale = (cur.scale * zoom).coerceIn(0.3f, 6f),
                                                        rotation = cur.rotation + rot
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    .padding(4.dp)
                            ) {
                                when (o.kind) {
                                    2 -> AsyncImage(
                                        model = o.stickerFile,
                                        contentDescription = "Stiker",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .width(with(density) { (STICKER_WIDTH_FRAC * rw).toDp() })
                                            .aspectRatio(o.stickerAspect)
                                    )
                                    else -> Text(
                                        text = o.text,
                                        color = Color(o.color),
                                        textAlign = TextAlign.Center,
                                        fontSize = with(density) {
                                            ((if (o.kind == 1) EMOJI_SIZE_FRAC else TEXT_SIZE_FRAC) * rw).toSp()
                                        },
                                        fontWeight = if (o.kind == 0) FontWeight.Bold else FontWeight.Normal,
                                        style = if (o.kind == 0) TextStyle(
                                            shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 0.003f * rw), 0.006f * rw)
                                        ) else TextStyle.Default,
                                        modifier = Modifier.widthIn(max = with(density) { (TEXT_MAX_WIDTH_FRAC * rw).toDp() })
                                    )
                                }
                            }
                        }
                    }
                    if (selectedId != null && !busy) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.7f))
                                .clickable {
                                    overlays = overlays.filterNot { it.id == selectedId }
                                    selectedId = null
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) { Text("Hapus", color = Color.White, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            // Kolom keterangan
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(54.dp)
                    .clip(RoundedCornerShape(27.dp)).background(EditorInput).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    EditorIcons.AddPhoto, "Ganti media", tint = Color.White,
                    modifier = Modifier.size(24.dp).clip(CircleShape).clickable { if (!busy) onPickAnother() }
                )
                Spacer(Modifier.width(14.dp))
                BasicTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 200) caption = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(Color.White),
                    maxLines = 3,
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (caption.isEmpty()) {
                                Text(
                                    "Tambah keterangan…",
                                    color = Color.White.copy(alpha = 0.75f),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            inner()
                        }
                    }
                )
                Icon(
                    EditorIcons.At, "Sebut", tint = Color.White,
                    modifier = Modifier.size(26.dp).clip(CircleShape).clickable {
                        if (caption.length < 200) caption += "@"
                    }
                )
            }

            // Baris bawah: chip penerima + tombol kirim
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(EditorChip)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(EditorIcons.StatusRing, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Status ($includedCount disertakan)",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(colors.primaryBrush)
                        .clickable(enabled = !busy) {
                            val bmp = bitmap
                            val list = overlays
                            val text = caption.trim()
                            if (!pending.isVideo && list.isNotEmpty() && bmp != null) {
                                baking = true
                                scope.launch {
                                    val baked = runCatching {
                                        withContext(Dispatchers.Default) { bakeEditedImage(context, bmp, list) }
                                    }.getOrNull()
                                    baking = false
                                    if (baked == null) {
                                        Toast.makeText(context, "Gagal memproses gambar", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onPublish(text, baked)
                                    }
                                }
                            } else {
                                onPublish(text, if (currentUri != pending.uri) currentUri else null)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                    } else {
                        Icon(EditorIcons.Send, "Kirim status", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }

    // Pilih rasio potong
    if (showCropChooser) {
        AlertDialog(
            onDismissRequest = { showCropChooser = false },
            containerColor = EditorChip,
            title = { Text("Potong & putar", color = Color.White) },
            text = {
                Column {
                    CropOptions.forEach { (label, aspect) ->
                        Text(
                            label,
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { showCropChooser = false; cropAspect = aspect }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showCropChooser = false }) { Text("Batal", color = Color.White) } }
        )
    }
    cropAspect?.let { aspect ->
        CropDialog(
            uri = currentUri,
            aspect = aspect,
            onDismiss = { cropAspect = null },
            onCropped = { cropped ->
                currentUri = cropped
                cropAspect = null
            }
        )
    }

    // Tambah teks
    if (showTextDialog) {
        var draft by remember { mutableStateOf("") }
        var draftColor by remember { mutableStateOf(TextColors.first()) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            containerColor = EditorChip,
            title = { Text("Tambah teks", color = Color.White) },
            text = {
                Column {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 120) draft = it },
                        textStyle = TextStyle(color = Color(draftColor), fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        placeholder = { Text("Ketik teks…", color = Color.White.copy(alpha = 0.6f)) },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                            cursorColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextColors.forEach { c ->
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                                    .border(
                                        if (c == draftColor) 3.dp else 1.dp,
                                        if (c == draftColor) Color(0xFF40C4FF) else Color.White.copy(alpha = 0.5f),
                                        CircleShape
                                    )
                                    .clickable { draftColor = c }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        val value = draft.trim()
                        val chosen = draftColor
                        addOverlay { id -> EditorOverlay(id = id, kind = 0, text = value, color = chosen) }
                        showTextDialog = false
                    }
                ) { Text("Selesai", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Batal", color = Color.White) } }
        )
    }

    // Pilih stiker / emoji
    if (showStickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showStickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = EditorChip
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(64.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().height(420.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Emoji", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
                }
                items(EditorEmojis) { emoji ->
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .clickable {
                                addOverlay { id -> EditorOverlay(id = id, kind = 1, text = emoji) }
                                showStickerSheet = false
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(emoji, fontSize = 32.sp) }
                }
                if (stickers.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Stiker", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(stickers, key = { it.id }) { sticker ->
                        Box(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeFile(sticker.file.absolutePath, bounds)
                                    val ratio = if (bounds.outWidth > 0 && bounds.outHeight > 0)
                                        bounds.outWidth / bounds.outHeight.toFloat() else 1f
                                    addOverlay { id ->
                                        EditorOverlay(id = id, kind = 2, stickerFile = sticker.file, stickerAspect = ratio)
                                    }
                                    showStickerSheet = false
                                }
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(sticker.file, sticker.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
        }
    }
}
