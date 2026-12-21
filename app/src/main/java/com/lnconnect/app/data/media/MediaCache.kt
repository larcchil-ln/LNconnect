package com.lnconnect.app.data.media

import android.content.Context
import com.lnconnect.app.data.crypto.E2eeCrypto
import com.lnconnect.app.data.crypto.E2eeKeyStore
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cache permanen untuk semua unduhan /api/media/ (foto, video, suara, stiker, dokumen, avatar).
 * Isi sebuah media key tidak pernah berubah, jadi cukup diunduh sekali.
 */
@Singleton
class MediaCache @Inject constructor(
    @ApplicationContext context: Context,
    private val e2eeKeys: E2eeKeyStore
) : Interceptor {
    private val dir = File(context.noBackupFilesDir, "media_cache")
    private val locks = ConcurrentHashMap<String, Any>()

    private fun fileFor(path: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(path.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir.apply { mkdirs() }, hash)
    }

    fun evict(mediaKey: String) {
        val file = fileFor(java.net.URI(MediaHelper.buildMediaRequestUrl(mediaKey)).rawPath)
        file.delete()
        File(file.path + ".type").delete()
    }

    fun clear() {
        dir.deleteRecursively()
    }

    /** Berkas media yang sudah diunduh dan didekripsi, atau null bila belum ada di cache. */
    fun cachedFile(mediaKey: String): File? {
        val file = fileFor(java.net.URI(MediaHelper.buildMediaRequestUrl(mediaKey)).rawPath)
        return file.takeIf { it.exists() }
    }

    private fun mediaKeyOf(path: String): String =
        java.net.URLDecoder.decode(path.removePrefix("/api/media/"), "UTF-8")

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        if (request.method != "GET" || !path.startsWith("/api/media/")) return chain.proceed(request)

        val file = fileFor(path)
        val typeFile = File(file.path + ".type")
        val isE2eeBlob = path.endsWith(E2EE_BLOB_SUFFIX)
        val e2eeKey = if (isE2eeBlob) e2eeKeys.getMediaKey(mediaKeyOf(path)) else null
        // Blob terenkripsi tanpa kuncinya tidak berguna dan TIDAK boleh masuk cache permanen.
        if (isE2eeBlob && e2eeKey == null && !file.exists()) return chain.proceed(request)

        synchronized(locks.getOrPut(path) { Any() }) {
            if (!file.exists()) {
                val response = chain.proceed(request.newBuilder().removeHeader("Range").build())
                if (response.code != 200) return response
                val tmp = File(dir, "${UUID.randomUUID()}.tmp")
                val plain = File(dir, "${UUID.randomUUID()}.dec")
                try {
                    var contentType = ""
                    response.use { res ->
                        tmp.outputStream().use { res.body!!.byteStream().copyTo(it) }
                        contentType = res.header("Content-Type").orEmpty()
                    }
                    if (e2eeKey != null) {
                        // Dekripsi di perangkat; yang tersimpan di cache hanya plaintext lokal.
                        E2eeCrypto.decryptFile(tmp, plain, e2eeKey.key)
                        contentType = e2eeKey.mime
                        check(plain.renameTo(file))
                    } else {
                        check(tmp.renameTo(file))
                    }
                    typeFile.writeText(contentType)
                } finally {
                    tmp.delete()
                    plain.delete()
                }
            }
        }

        // Layani dari disk, termasuk permintaan Range dari pemutar video/audio.
        val total = file.length()
        val range = request.header("Range")?.let { Regex("bytes=(\\d+)-(\\d*)").matchEntire(it) }
        val start = range?.groupValues?.get(1)?.toLong()?.coerceAtMost(total) ?: 0L
        val end = range?.groupValues?.get(2)?.toLongOrNull()?.coerceAtMost(total - 1) ?: (total - 1)
        val length = (end - start + 1).coerceAtLeast(0L)
        val type = runCatching { typeFile.readText() }.getOrDefault("")
        val stream = FileInputStream(file).apply { channel.position(start) }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (range != null) 206 else 200)
            .message("OK")
            .header("Content-Type", type)
            .header("Content-Length", length.toString())
            .header("Accept-Ranges", "bytes")
            .apply { if (range != null) header("Content-Range", "bytes $start-$end/$total") }
            .body(stream.source().buffer().asResponseBody(type.toMediaTypeOrNull(), length))
            .build()
    }

    private companion object {
        /** Server memberi ekstensi ini untuk MIME application/x-lnc-e2ee. */
        const val E2EE_BLOB_SUFFIX = ".e2ee"
    }
}
