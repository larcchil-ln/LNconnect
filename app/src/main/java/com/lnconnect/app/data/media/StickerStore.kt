package com.lnconnect.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.DocumentsContract
import com.lnconnect.app.data.api.MediaMeta
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

enum class StickerShape {
    SQUARE,
    CIRCLE,
    DIE_CUT
}

data class StickerItem(
    val id: String,
    val label: String,
    val packName: String,
    val file: File,
    val isBuiltIn: Boolean
)

@Singleton
class StickerStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: okhttp3.OkHttpClient
) {
    private val builtInDir: File
        get() = File(context.filesDir, "stickers/builtin_v1").apply { mkdirs() }

    private val customDir: File
        get() = File(context.filesDir, "stickers/custom").apply { mkdirs() }

    private val outDir: File
        get() = File(context.cacheDir, "media_out").apply { mkdirs() }

    private val _builtInStickers = MutableStateFlow<List<StickerItem>>(emptyList())
    val builtInStickers: StateFlow<List<StickerItem>> = _builtInStickers.asStateFlow()

    private val _customStickers = MutableStateFlow<List<StickerItem>>(emptyList())
    val customStickers: StateFlow<List<StickerItem>> = _customStickers.asStateFlow()

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (_builtInStickers.value.isEmpty()) {
            ensureBuiltInStickersGenerated()
        }
        reloadStickers()
    }

    private fun reloadStickers() {
        val builtIn = builtInDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase(Locale.US) == "png" }
            ?.sortedBy { it.name }
            ?.map { file ->
                StickerItem(
                    id = "builtin_${file.nameWithoutExtension}",
                    label = file.nameWithoutExtension.substringAfter('_', file.nameWithoutExtension),
                    packName = "Bawaan",
                    file = file,
                    isBuiltIn = true
                )
            }
            .orEmpty()

        val custom = customDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase(Locale.US) in setOf("png", "webp", "gif") }
            ?.sortedWith(compareByDescending<File> { it.name.startsWith("favorit_") }.thenByDescending { it.lastModified() })
            ?.map { file ->
                StickerItem(
                    id = "custom_${file.nameWithoutExtension}",
                    label = file.nameWithoutExtension.substringBeforeLast('_', "Stiker"),
                    packName = "Koleksi Saya",
                    file = file,
                    isBuiltIn = false
                )
            }
            .orEmpty()

        _builtInStickers.value = builtIn
        _customStickers.value = custom
    }

    suspend fun prepareStickerForSend(sticker: StickerItem): PreparedMedia = withContext(Dispatchers.IO) {
        val ext = sticker.file.extension.lowercase(Locale.US).ifBlank { "png" }
        val copyFile = File(outDir, "stk_${UUID.randomUUID()}.$ext")
        sticker.file.copyTo(copyFile, overwrite = true)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(copyFile.absolutePath, bounds)
        val w = bounds.outWidth.takeIf { it > 0 } ?: STICKER_PX
        val h = bounds.outHeight.takeIf { it > 0 } ?: STICKER_PX
        PreparedMedia(
            file = copyFile,
            mime = "image/$ext",
            meta = MediaMeta(
                width = w,
                height = h,
                size = copyFile.length(),
                mime = "image/$ext",
                fileName = "${sticker.label}.$ext",
                isSticker = true,
                stickerPack = sticker.packName
            )
        )
    }

    suspend fun importStickerImage(uri: Uri): StickerItem = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Tidak dapat membaca gambar stiker.")
        val saved = saveNormalizedStickerBytes(bytes, labelHint = "stiker")
            ?: error("Format gambar tidak didukung.")
        reloadStickers()
        StickerItem(
            id = "custom_${saved.nameWithoutExtension}",
            label = "Koleksi",
            packName = "Koleksi Saya",
            file = saved,
            isBuiltIn = false
        )
    }

    /** Impor banyak file stiker sekaligus (mis. dipilih dari folder stiker WhatsApp). */
    suspend fun importStickers(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var count = 0
        uris.take(MAX_FOLDER_IMPORT).forEach { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    // Baca maksimal MAX_ENTRY_BYTES + 1 supaya file raksasa tidak menghabiskan memori.
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var read = input.read(buffer)
                    while (read != -1 && out.size() <= MAX_ENTRY_BYTES) {
                        out.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    if (out.size() <= MAX_ENTRY_BYTES && saveNormalizedStickerBytes(out.toByteArray(), "wa") != null) count++
                }
            }
        }
        if (count > 0) reloadStickers()
        count
    }

    /** Impor semua gambar di folder pilihan pengguna, terbaru lebih dulu (tidak masuk subfolder). */
    suspend fun importStickersFromFolder(tree: Uri): Int = withContext(Dispatchers.IO) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val found = mutableListOf<Pair<Long, Uri>>()
        context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)?.lowercase(Locale.US) ?: continue
                if (name.substringAfterLast('.') !in setOf("webp", "png", "gif")) continue
                found += cursor.getLong(2) to DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
            }
        }
        importStickers(found.sortedByDescending { it.first }.map { it.second })
    }

    suspend fun importStickersFromZip(uri: Uri): Int = withContext(Dispatchers.IO) {
        var importedCount = 0
        context.contentResolver.openInputStream(uri)?.use { rawStream ->
            ZipInputStream(rawStream).use { zis ->
                val buffer = ByteArray(8192)
                var entry = zis.nextEntry
                while (entry != null && importedCount < MAX_ZIP_IMPORT) {
                    val name = entry.name
                    val lower = name.lowercase(Locale.US)
                    val isHidden = name.contains("__MACOSX") || name.substringAfterLast('/').startsWith(".")
                    val isSupportedImage = !entry.isDirectory &&
                        (lower.endsWith(".gif") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
                    if (isSupportedImage && !isHidden) {
                        val baos = ByteArrayOutputStream()
                        var total = 0
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            total += read
                            if (total > MAX_ENTRY_BYTES) break
                            baos.write(buffer, 0, read)
                        }
                        if (total in 1..MAX_ENTRY_BYTES) {
                            val base = name.substringAfterLast('/').substringBeforeLast('.')
                                .replace(Regex("[^A-Za-z0-9_-]"), "")
                                .ifBlank { "pack" }
                            if (saveNormalizedStickerBytes(baos.toByteArray(), base) != null) {
                                importedCount++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: error("Tidak dapat membaca file ZIP.")

        if (importedCount > 0) {
            reloadStickers()
        }
        importedCount
    }

    suspend fun createCustomSticker(
        sourceUri: Uri,
        caption: String,
        shape: StickerShape,
        accentColorArgb: Int
    ): StickerItem = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: error("Tidak dapat membaca foto sumber.")
        val decoded = decodeSampled(rawBytes, STICKER_PX)
            ?: error("Gagal memproses gambar sumber.")

        val outBitmap = renderCustomStickerBitmap(
            source = decoded,
            caption = caption.trim(),
            shape = shape,
            accentColorArgb = accentColorArgb
        )
        decoded.recycle()

        val outFile = File(customDir, "buat_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}.png")
        FileOutputStream(outFile).use { fos ->
            outBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        outBitmap.recycle()
        reloadStickers()
        StickerItem(
            id = "custom_${outFile.nameWithoutExtension}",
            label = caption.trim().ifBlank { "Stiker Baru" },
            packName = "Buatan Saya",
            file = outFile,
            isBuiltIn = false
        )
    }

    suspend fun deleteCustomSticker(sticker: StickerItem) = withContext(Dispatchers.IO) {
        if (!sticker.isBuiltIn && sticker.file.exists()) {
            sticker.file.delete()
            reloadStickers()
        }
    }

    /** Menyimpan stiker dari pesan (path lokal atau URL), ke koleksi atau favorit. */
    suspend fun saveFromMessage(source: Any, favorite: Boolean) = withContext(Dispatchers.IO) {
        val bytes = when (source) {
            is File -> source.readBytes()
            else -> okHttpClient.newCall(okhttp3.Request.Builder().url(source.toString()).build()).execute().use {
                check(it.isSuccessful) { "Gagal mengunduh stiker." }
                it.body!!.bytes()
            }
        }
        saveNormalizedStickerBytes(bytes, if (favorite) "favorit" else "stiker") ?: error("Format stiker tidak didukung.")
        reloadStickers()
    }

    /** "gif"/"webp" bila beranimasi; null untuk gambar diam. */
    private fun animatedExtension(b: ByteArray): String? {
        fun tag(at: Int, t: String) = b.size >= at + t.length && t.indices.all { b[at + it] == t[it].code.toByte() }
        return when {
            tag(0, "GIF8") -> "gif"
            tag(0, "RIFF") && tag(8, "WEBPVP8X") && b.size > 20 && (b[20].toInt() and 0x02) != 0 -> "webp"
            else -> null
        }
    }

    private fun contentId(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }.take(12)

    private fun saveNormalizedStickerBytes(bytes: ByteArray, labelHint: String): File? {
        animatedExtension(bytes)?.let { ext ->
            // Simpan byte asli: menggambar ulang ke Bitmap akan menghilangkan animasi.
            if (bytes.size > MAX_ENTRY_BYTES) return null
            return File(customDir, "${labelHint.take(16)}_${contentId(bytes)}.$ext").apply { writeBytes(bytes) }
        }
        val decoded = decodeSampled(bytes, STICKER_PX) ?: return null
        val scale = min(
            STICKER_PX.toFloat() / decoded.width.coerceAtLeast(1),
            STICKER_PX.toFloat() / decoded.height.coerceAtLeast(1)
        ).coerceAtMost(1f)
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val canvasBmp = Bitmap.createBitmap(STICKER_PX, STICKER_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        val left = (STICKER_PX - targetW) / 2f
        val top = (STICKER_PX - targetH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(decoded, null, RectF(left, top, left + targetW, top + targetH), paint)
        decoded.recycle()

        val safeLabel = labelHint.replace(Regex("[^A-Za-z0-9_-]"), "").take(16).ifBlank { "stiker" }
        val outFile = File(customDir, "${safeLabel}_${contentId(bytes)}.png")
        FileOutputStream(outFile).use { fos ->
            canvasBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        canvasBmp.recycle()
        return outFile
    }

    private fun decodeSampled(bytes: ByteArray, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / sample > maxEdge * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun renderCustomStickerBitmap(
        source: Bitmap,
        caption: String,
        shape: StickerShape,
        accentColorArgb: Int
    ): Bitmap {
        val size = STICKER_PX
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = 26f
        val rect = RectF(pad, pad, size - pad, size - pad)

        // Center-crop square from source
        val minDim = min(source.width, source.height)
        val sx = (source.width - minDim) / 2
        val sy = (source.height - minDim) / 2
        val srcRect = Rect(sx, sy, sx + minDim, sy + minDim)

        val clipPath = Path().apply {
            when (shape) {
                StickerShape.CIRCLE -> addOval(rect, Path.Direction.CW)
                StickerShape.SQUARE -> addRoundRect(rect, 68f, 68f, Path.Direction.CW)
                StickerShape.DIE_CUT -> addRoundRect(rect, 110f, 110f, Path.Direction.CW)
            }
        }

        // White sticker border shadow + clean die-cut outline
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (shape == StickerShape.DIE_CUT) 26f else 18f
            color = Color.WHITE
            setShadowLayer(10f, 0f, 4f, Color.argb(95, 0, 0, 0))
        }
        canvas.drawPath(clipPath, borderPaint)

        val layerSave = canvas.saveLayer(0f, 0f, size.toFloat(), size.toFloat(), null)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawPath(clipPath, maskPaint)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(source, srcRect, rect, imgPaint)
        canvas.restoreToCount(layerSave)

        // Accent inner ring for circle/die-cut
        val accentRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = accentColorArgb
        }
        canvas.drawPath(clipPath, accentRingPaint)

        if (caption.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = if (caption.length <= 10) 56f else 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val textWidth = textPaint.measureText(caption).coerceAtMost(size - 96f)
            val pillW = (textWidth + 68f).coerceAtLeast(150f)
            val pillH = 74f
            val pillRect = RectF(
                (size - pillW) / 2f,
                size - pad - pillH + 8f,
                (size + pillW) / 2f,
                size - pad + 8f
            )
            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorArgb
                setShadowLayer(8f, 0f, 3f, Color.argb(110, 0, 0, 0))
            }
            val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 5f
                color = Color.WHITE
            }
            canvas.drawRoundRect(pillRect, 37f, 37f, pillBgPaint)
            canvas.drawRoundRect(pillRect, 37f, 37f, pillBorderPaint)
            val fm = textPaint.fontMetrics
            val baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(caption.take(18), size / 2f, baseline, textPaint)
        }

        return out
    }

    private fun ensureBuiltInStickersGenerated() {
        val specs = listOf(
            BuiltInStickerSpec("01_halo", "👋", "HALO!", 0xFF059669.toInt(), 0xFF047857.toInt()),
            BuiltInStickerSpec("02_sip", "👍", "SIAP!", 0xFF0D9488.toInt(), 0xFF0F766E.toInt()),
            BuiltInStickerSpec("03_haha", "😂", "HAHA!", 0xFFF59E0B.toInt(), 0xFFD97706.toInt()),
            BuiltInStickerSpec("04_love", "❤️", "MAKASIH", 0xFFE11D48.toInt(), 0xFFBE123C.toInt()),
            BuiltInStickerSpec("05_keren", "🔥", "KEREN!", 0xFFEA580C.toInt(), 0xFFC2410C.toInt()),
            BuiltInStickerSpec("06_mantap", "💯", "MANTAP", 0xFF059669.toInt(), 0xFF065F46.toInt()),
            BuiltInStickerSpec("07_party", "🥳", "SELAMAT", 0xFF7C3AED.toInt(), 0xFF5B21B6.toInt()),
            BuiltInStickerSpec("08_semangat", "💪", "SEMANGAT", 0xFF0284C7.toInt(), 0xFF0369A1.toInt()),
            BuiltInStickerSpec("09_ngopi", "☕", "NGOPI?", 0xFF78350F.toInt(), 0xFF451A03.toInt()),
            BuiltInStickerSpec("10_otw", "🚀", "OTW!", 0xFF0F766E.toInt(), 0xFF134E4A.toInt()),
            BuiltInStickerSpec("11_maaf", "🙏", "MAAF YA", 0xFF4F46E5.toInt(), 0xFF3730A3.toInt()),
            BuiltInStickerSpec("12_ok", "✨", "OKE BANGET", 0xFF10B981.toInt(), 0xFF047857.toInt())
        )
        specs.forEach { spec ->
            val file = File(builtInDir, "${spec.fileKey}.png")
            if (!file.exists()) {
                val bmp = renderBuiltInSticker(spec)
                FileOutputStream(file).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                bmp.recycle()
            }
        }
    }

    private fun renderBuiltInSticker(spec: BuiltInStickerSpec): Bitmap {
        val size = STICKER_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val cx = size / 2f
        val cy = size / 2f - 18f
        val radius = 178f

        // Crisp white die-cut outer sticker border
        val whiteStickerOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(14f, 0f, 6f, Color.argb(85, 0, 0, 0))
        }
        canvas.drawCircle(cx, cy, radius + 16f, whiteStickerOutline)

        // Rich gradient disc
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - radius, cy - radius,
                cx + radius, cy + radius,
                spec.startColor,
                spec.endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, discPaint)

        // Subtle top gloss arc
        val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 255, 255, 255)
        }
        canvas.drawOval(
            RectF(cx - radius * 0.72f, cy - radius * 0.88f, cx + radius * 0.72f, cy - radius * 0.08f),
            glossPaint
        )

        // Large centered emoji artwork
        val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 178f
        }
        val efm = emojiPaint.fontMetrics
        val emojiY = cy - (efm.ascent + efm.descent) / 2f - 6f
        canvas.drawText(spec.emoji, cx, emojiY, emojiPaint)

        // Bold banner ribbon at bottom
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.endColor
            textAlign = Paint.Align.CENTER
            textSize = if (spec.label.length > 7) 44f else 50f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tw = textPaint.measureText(spec.label)
        val pillW = (tw + 74f).coerceIn(220f, size - 56f)
        val pillH = 82f
        val pillRect = RectF(
            cx - pillW / 2f,
            size - 108f,
            cx + pillW / 2f,
            size - 108f + pillH
        )
        val pillShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(12f, 0f, 5f, Color.argb(95, 0, 0, 0))
        }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = spec.startColor
        }
        canvas.drawRoundRect(pillRect, 41f, 41f, pillShadow)
        canvas.drawRoundRect(pillRect, 41f, 41f, pillBorder)

        val tfm = textPaint.fontMetrics
        val ty = pillRect.centerY() - (tfm.ascent + tfm.descent) / 2f
        canvas.drawText(spec.label, cx, ty, textPaint)

        return bmp
    }

    private data class BuiltInStickerSpec(
        val fileKey: String,
        val emoji: String,
        val label: String,
        val startColor: Int,
        val endColor: Int
    )

    companion object {
        private const val STICKER_PX = 512
        private const val MAX_ZIP_IMPORT = 50
        private const val MAX_FOLDER_IMPORT = 200
        private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    }
}
