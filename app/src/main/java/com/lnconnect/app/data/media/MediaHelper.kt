package com.lnconnect.app.data.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.lnconnect.app.data.api.MediaMeta
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedMedia(
    val file: File,
    val mime: String,
    val meta: MediaMeta
)

@Singleton
class MediaHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val outDir: File
        get() = File(context.cacheDir, "media_out").apply { mkdirs() }

    private val downloadDir: File
        get() = File(context.cacheDir, "media_dl").apply { mkdirs() }

    suspend fun prepareCompressedImage(
        uri: Uri,
        maxEdgePx: Int = 1600,
        quality: Int = 82
    ): PreparedMedia = withContext(Dispatchers.IO) {
        val rawTemp = File(outDir, "raw_${UUID.randomUUID()}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(rawTemp).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca gambar.")

        val rotation = runCatching {
            ExifInterface(rawTemp.absolutePath).let { exif ->
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrDefault(0f)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(rawTemp.absolutePath, bounds)
        val srcW = bounds.outWidth.coerceAtLeast(1)
        val srcH = bounds.outHeight.coerceAtLeast(1)

        var sample = 1
        val largest = max(srcW, srcH)
        while (largest / sample > maxEdgePx * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(rawTemp.absolutePath, decodeOpts)
            ?: error("Gagal memproses gambar.")
        rawTemp.delete()

        val scaledAndRotated = transformBitmap(decoded, maxEdgePx, rotation)
        if (scaledAndRotated !== decoded) {
            decoded.recycle()
        }

        val outFile = File(outDir, "${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { fos ->
            scaledAndRotated.compress(Bitmap.CompressFormat.JPEG, quality, fos)
        }
        val finalW = scaledAndRotated.width
        val finalH = scaledAndRotated.height
        scaledAndRotated.recycle()

        PreparedMedia(
            file = outFile,
            mime = "image/jpeg",
            meta = MediaMeta(
                width = finalW,
                height = finalH,
                size = outFile.length(),
                mime = "image/jpeg",
                fileName = outFile.name
            )
        )
    }

    suspend fun prepareVideo(uri: Uri): PreparedMedia = withContext(Dispatchers.IO) {
        val outFile = File(outDir, "${UUID.randomUUID()}.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca video.")

        if (outFile.length() > MAX_MEDIA_BYTES) {
            outFile.delete()
            error("Ukuran video melebihi batas 45 MB.")
        }

        var width = 0
        var height = 0
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(outFile.absolutePath)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        }
        runCatching { retriever.release() }

        val mime = context.contentResolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"
        PreparedMedia(
            file = outFile,
            mime = mime,
            meta = MediaMeta(
                width = width,
                height = height,
                durationMs = durationMs,
                size = outFile.length(),
                mime = mime,
                fileName = queryFileName(uri) ?: outFile.name
            )
        )
    }

    suspend fun prepareDocument(uri: Uri): PreparedMedia = withContext(Dispatchers.IO) {
        val originalName = queryFileName(uri) ?: "dokumen_${System.currentTimeMillis()}"
        val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(outDir, "${UUID.randomUUID()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca dokumen.")

        if (outFile.length() > MAX_MEDIA_BYTES) {
            outFile.delete()
            error("Ukuran dokumen melebihi batas 45 MB.")
        }

        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        PreparedMedia(
            file = outFile,
            mime = mime,
            meta = MediaMeta(
                size = outFile.length(),
                mime = mime,
                fileName = originalName
            )
        )
    }

    suspend fun downloadMediaToCache(mediaKey: String, fileNameHint: String? = null): File? =
        withContext(Dispatchers.IO) {
            val safeKeyName = mediaKey.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetName = (fileNameHint ?: safeKeyName).ifBlank { "media_${UUID.randomUUID()}" }
            val dest = File(downloadDir, "${mediaKey.hashCode()}_$targetName")
            if (dest.exists() && dest.length() > 0L) {
                return@withContext dest
            }
            val request = Request.Builder()
                .url(buildMediaRequestUrl(mediaKey))
                .get()
                .build()
            runCatching {
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body ?: return@runCatching null
                    FileOutputStream(dest).use { fos ->
                        body.byteStream().copyTo(fos)
                    }
                    dest
                }
            }.getOrNull()
        }

    fun openLocalFile(file: File, mime: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun transformBitmap(src: Bitmap, maxEdge: Int, rotationDeg: Float): Bitmap {
        val largest = max(src.width, src.height)
        val scale = if (largest > maxEdge) maxEdge.toFloat() / largest.toFloat() else 1f
        if (scale == 1f && rotationDeg == 0f) return src
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDeg != 0f) postRotate(rotationDeg)
        }
        return Bitmap.createBitmap(
            src,
            0,
            0,
            src.width,
            src.height,
            matrix,
            true
        )
    }

    companion object {
        private const val MAX_MEDIA_BYTES = 45L * 1024L * 1024L

        fun buildMediaRequestUrl(mediaKey: String): String {
            val clean = mediaKey.trimStart('/')
            return "https://placeholder.lnconnect.invalid/api/media/$clean"
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "${kb.roundToInt().coerceAtLeast(1)} KB"
            val mb = kb / 1024.0
            return String.format(java.util.Locale("id", "ID"), "%.1f MB", mb)
        }

        fun formatDuration(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            return String.format(java.util.Locale.US, "%d:%02d", m, s)
        }
    }
}
