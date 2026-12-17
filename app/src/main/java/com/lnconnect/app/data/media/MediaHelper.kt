package com.lnconnect.app.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.lnconnect.app.data.api.MediaMeta
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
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
        maxEdgePx: Int = 2048,
        quality: Int = 90
    ): PreparedMedia = withContext(Dispatchers.IO) {
        val rawTemp = File(outDir, "raw_${UUID.randomUUID()}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(rawTemp).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca gambar.")

        val exif = runCatching { ExifInterface(rawTemp.absolutePath) }.getOrNull()
        val rotation = exif?.rotationDegrees?.toFloat() ?: 0f
        val flipped = exif?.isFlipped == true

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

        val scaledAndRotated = transformBitmap(decoded, maxEdgePx, rotation, flipped)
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
            // Video potret disimpan lanskap + metadata rotasi: tukar agar rasio benar.
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                width = height.also { height = width }
            }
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
        val originalName = queryFileName(uri) ?: "berkas_${System.currentTimeMillis()}"
        val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(outDir, "${UUID.randomUUID()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca berkas.")

        if (outFile.length() > MAX_MEDIA_BYTES) {
            outFile.delete()
            error("Ukuran berkas melebihi batas 45 MB.")
        }

        val mime = resolveMimeType(originalName, context.contentResolver.getType(uri))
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

    fun deleteDownloaded(mediaKey: String) {
        downloadDir.listFiles()?.filter { it.name.startsWith("${mediaKey.hashCode()}_") }?.forEach { it.delete() }
    }

    suspend fun downloadMediaToCache(mediaKey: String, fileNameHint: String? = null): File? =
        withContext(Dispatchers.IO) {
            val safeKeyName = mediaKey.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
            val safeHint = fileNameHint?.trim()?.takeIf { it.isNotBlank() }
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetName = (safeHint ?: safeKeyName).ifBlank { "media_${UUID.randomUUID()}" }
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

    suspend fun saveImageToGallery(localPathOrKey: String): Boolean = withContext(Dispatchers.IO) {
        val sourceFile = File(localPathOrKey).takeIf { localPathOrKey.startsWith("/") && it.exists() }
            ?: downloadMediaToCache(localPathOrKey, "LNConnect_${System.currentTimeMillis()}.jpg")
            ?: return@withContext false

        val ext = sourceFile.extension.lowercase(Locale.US).ifBlank { "jpg" }
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val displayName = "LNConnect_${System.currentTimeMillis()}.$ext"

        return@withContext runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LNConnect")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: return@runCatching false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun saveFileToDownloads(file: File, fileName: String, mime: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext false
            val resolvedMime = resolveMimeType(fileName, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return@withContext runCatching {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/LNConnect")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(file).use { input -> input.copyTo(out) }
                    } ?: return@runCatching false
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                }.getOrDefault(false)
            } else {
                // Pre-Q fallback without WRITE_EXTERNAL_STORAGE: open share sheet to let user save anywhere
                return@withContext shareLocalFile(file, fileName, resolvedMime)
            }
        }

    fun shareFiles(files: List<File>, mimes: List<String>): Boolean = runCatching {
        val uris = ArrayList(files.map {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        })
        val types = mimes.map { it.substringBefore('/') }.distinct()
        val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = when {
                mimes.distinct().size == 1 -> mimes.first()
                types.size == 1 -> "${types.first()}/*"
                else -> "*/*"
            }
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = android.content.ClipData.newRawUri(null, uris.first()).also { clip ->
                uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Bagikan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess

    fun shareLocalFile(file: File, fileName: String, mime: String): Boolean {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val resolvedMime = resolveMimeType(fileName, mime)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = resolvedMime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Simpan atau bagikan $fileName").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openLocalFile(file: File, mime: String, fileNameHint: String? = null): Boolean {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val resolvedMime = resolveMimeType(fileNameHint ?: file.name, mime)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedDirect = runCatching {
            val chooser = Intent.createChooser(viewIntent, "Buka dengan").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
        if (launchedDirect) return true

        val genericIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(
                Intent.createChooser(genericIntent, "Buka berkas").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    private fun queryFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun transformBitmap(src: Bitmap, maxEdge: Int, rotationDeg: Float, flipped: Boolean = false): Bitmap {
        val largest = max(src.width, src.height)
        val scale = if (largest > maxEdge) maxEdge.toFloat() / largest.toFloat() else 1f
        if (scale == 1f && rotationDeg == 0f && !flipped) return src
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (flipped) postScale(-1f, 1f)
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

        fun resolveMimeType(fileName: String, rawMime: String?): String {
            val cleanedRaw = rawMime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            val mapped = when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                "rar" -> "application/vnd.rar"
                "7z" -> "application/x-7z-compressed"
                "pdf" -> "application/pdf"
                "doc" -> "application/msword"
                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                "xls" -> "application/vnd.ms-excel"
                "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                "ppt" -> "application/vnd.ms-powerpoint"
                "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                "txt", "log" -> "text/plain"
                "csv" -> "text/csv"
                "json" -> "application/json"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "flac" -> "audio/flac"
                "wav" -> "audio/wav"
                "aac" -> "audio/aac"
                "ogg" -> "audio/ogg"
                "mp4" -> "video/mp4"
                "mov" -> "video/quicktime"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }
            return when {
                cleanedRaw.isNotBlank() &&
                    cleanedRaw != "application/octet-stream" &&
                    cleanedRaw != "*/*" -> cleanedRaw
                !mapped.isNullOrBlank() -> mapped
                else -> "application/octet-stream"
            }
        }

        fun buildMediaRequestUrl(mediaKey: String): String {
            val clean = mediaKey.trimStart('/')
            return "https://placeholder.lnconnect.invalid/api/media/$clean"
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "${kb.roundToInt().coerceAtLeast(1)} KB"
            val mb = kb / 1024.0
            return String.format(Locale("id", "ID"), "%.1f MB", mb)
        }

        fun formatDuration(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            return String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}
