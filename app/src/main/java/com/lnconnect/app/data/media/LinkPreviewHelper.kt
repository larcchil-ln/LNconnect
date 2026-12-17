package com.lnconnect.app.data.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class LinkVideoPlatform {
    NONE,
    YOUTUBE,
    TIKTOK,
    VIMEO,
    INSTAGRAM,
    DIRECT_VIDEO,
    WEB_VIDEO
}

data class LinkPreviewData(
    val url: String,
    val domain: String,
    val title: String,
    val description: String = "",
    val imageUrl: String? = null,
    val siteName: String? = null,
    val videoPlatform: LinkVideoPlatform = LinkVideoPlatform.NONE,
    val playableUrl: String? = null
) {
    val isPlayableVideo: Boolean
        get() = videoPlatform != LinkVideoPlatform.NONE
}

@Singleton
class LinkPreviewHelper @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val cache = ConcurrentHashMap<String, LinkPreviewData>()

    fun getCached(url: String): LinkPreviewData? = cache[url]

    suspend fun fetchPreview(rawUrl: String): LinkPreviewData = withContext(Dispatchers.IO) {
        cache[rawUrl]?.let { return@withContext it }

        val initial = buildQuickPreview(rawUrl)
        val resolved = runCatching {
            when (initial.videoPlatform) {
                LinkVideoPlatform.YOUTUBE -> fetchYoutubePreview(rawUrl, initial)
                LinkVideoPlatform.TIKTOK -> fetchTikTokPreview(rawUrl, initial)
                LinkVideoPlatform.DIRECT_VIDEO -> initial
                else -> fetchOpenGraphPreview(rawUrl, initial)
            }
        }.getOrDefault(initial)

        // Jangan simpan hasil gagal (masih sama dengan pratinjau cepat) agar dicoba lagi nanti.
        if (resolved != initial) cache[rawUrl] = resolved
        resolved
    }

    private fun fetchYoutubePreview(url: String, fallback: LinkPreviewData): LinkPreviewData {
        val videoId = extractYouTubeId(url)
        val thumb = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" } ?: fallback.imageUrl
        val embed = videoId?.let { "https://www.youtube.com/embed/$it?autoplay=1&playsinline=1&rel=0" }
            ?: fallback.playableUrl
        val encoded = URLEncoder.encode(url, "UTF-8")
        val oembedReq = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$encoded&format=json")
            .header("User-Agent", DESKTOP_UA)
            .get()
            .build()
        val oembed = runCatching {
            okHttpClient.newCall(oembedReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string() ?: return@runCatching null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()

        return fallback.copy(
            title = oembed?.get("title")?.jsonPrimitive?.content ?: fallback.title,
            description = oembed?.get("author_name")?.jsonPrimitive?.content ?: "Tonton video YouTube di aplikasi",
            imageUrl = oembed?.get("thumbnail_url")?.jsonPrimitive?.content ?: thumb,
            siteName = "YouTube",
            videoPlatform = LinkVideoPlatform.YOUTUBE,
            playableUrl = embed
        )
    }

    private fun fetchTikTokPreview(url: String, fallback: LinkPreviewData): LinkPreviewData {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val oembedReq = Request.Builder()
            .url("https://www.tiktok.com/oembed?url=$encoded")
            .header("User-Agent", MOBILE_UA)
            .get()
            .build()
        val oembed = runCatching {
            okHttpClient.newCall(oembedReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string() ?: return@runCatching null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()

        val directId = extractTikTokVideoId(url)
        val embedProductId = oembed?.get("embed_product_id")?.jsonPrimitive?.content
        val resolvedId = directId ?: embedProductId
        val embedUrl = resolvedId?.let { "https://www.tiktok.com/embed/v2/$it" } ?: url

        val title = oembed?.get("title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: oembed?.get("author_name")?.jsonPrimitive?.content?.let { "TikTok • @$it" }
            ?: fallback.title
        val author = oembed?.get("author_name")?.jsonPrimitive?.content
        val thumb = oembed?.get("thumbnail_url")?.jsonPrimitive?.content ?: fallback.imageUrl

        if (oembed == null) {
            val og = fetchOpenGraphPreview(url, fallback)
            return og.copy(
                siteName = "TikTok",
                videoPlatform = LinkVideoPlatform.TIKTOK,
                playableUrl = embedUrl
            )
        }

        return fallback.copy(
            title = title,
            description = author?.let { "@$it • Ketuk untuk memutar video" } ?: "Ketuk untuk memutar video TikTok",
            imageUrl = thumb,
            siteName = "TikTok",
            videoPlatform = LinkVideoPlatform.TIKTOK,
            playableUrl = embedUrl
        )
    }

    /**
     * Ambil metadata Open Graph. Banyak situs (Instagram, Facebook, dll) hanya memberi
     * metadata ke crawler seperti WhatsApp/Facebook, jadi coba UA crawler dulu, lalu UA browser.
     */
    private fun fetchOpenGraphPreview(url: String, fallback: LinkPreviewData): LinkPreviewData {
        for (ua in listOf(CRAWLER_UA, MOBILE_UA)) {
            val result = runCatching { fetchOpenGraphOnce(url, fallback, ua) }.getOrNull()
            if (result != null) return result
        }
        return fallback
    }

    /** Mengembalikan null bila halaman tidak memberi judul maupun gambar (supaya UA lain dicoba). */
    private fun fetchOpenGraphOnce(url: String, fallback: LinkPreviewData, userAgent: String): LinkPreviewData? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
            .get()
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
            if (contentType.startsWith("video/")) {
                return fallback.copy(
                    title = finalUrl.substringAfterLast('/').ifBlank { "Video" },
                    description = "Video langsung (${fallback.domain})",
                    videoPlatform = LinkVideoPlatform.DIRECT_VIDEO,
                    playableUrl = finalUrl
                )
            }
            if (!resp.isSuccessful || !contentType.contains("html")) return null
            val html = resp.peekBody(262_144).string()
            if (html.isBlank()) return null

            val ogTitle = extractMetaContent(html, "og:title")
                ?: extractMetaContent(html, "twitter:title")
                ?: extractHtmlTitle(html)
            val ogDesc = extractMetaContent(html, "og:description")
                ?: extractMetaContent(html, "twitter:description")
                ?: extractMetaContent(html, "description")
            val ogImageRaw = extractMetaContent(html, "og:image:secure_url")
                ?: extractMetaContent(html, "og:image")
                ?: extractMetaContent(html, "twitter:image")
                ?: extractMetaContent(html, "twitter:image:src")
            val ogImage = resolveRelativeUrl(finalUrl, ogImageRaw)
            if (ogTitle.isNullOrBlank() && ogImage.isNullOrBlank()) return null

            val ogSite = extractMetaContent(html, "og:site_name")
            val ogVideo = extractMetaContent(html, "og:video:secure_url")
                ?: extractMetaContent(html, "og:video:url")
                ?: extractMetaContent(html, "og:video")
                ?: extractMetaContent(html, "twitter:player")
            val ogType = extractMetaContent(html, "og:type").orEmpty().lowercase(Locale.US)

            val resolvedTikTokId = extractTikTokVideoId(finalUrl)
            val (platform, playable) = when {
                // Instagram: pakai halaman embed (URL video CDN-nya bertanda tangan & cepat kedaluwarsa).
                fallback.videoPlatform == LinkVideoPlatform.INSTAGRAM ->
                    LinkVideoPlatform.INSTAGRAM to fallback.playableUrl
                resolvedTikTokId != null -> LinkVideoPlatform.TIKTOK to "https://www.tiktok.com/embed/v2/$resolvedTikTokId"
                !ogVideo.isNullOrBlank() && isDirectVideoUrl(ogVideo) -> LinkVideoPlatform.DIRECT_VIDEO to ogVideo
                !ogVideo.isNullOrBlank() -> LinkVideoPlatform.WEB_VIDEO to ogVideo
                fallback.videoPlatform != LinkVideoPlatform.NONE -> fallback.videoPlatform to fallback.playableUrl
                ogType.contains("video") -> LinkVideoPlatform.WEB_VIDEO to finalUrl
                else -> LinkVideoPlatform.NONE to null
            }

            return fallback.copy(
                url = url,
                domain = extractDomain(finalUrl).ifBlank { fallback.domain },
                title = ogTitle?.takeIf { it.isNotBlank() } ?: fallback.title,
                description = ogDesc.orEmpty(),
                imageUrl = ogImage ?: fallback.imageUrl,
                siteName = ogSite ?: fallback.siteName,
                videoPlatform = platform,
                playableUrl = playable
            )
        }
    }

    companion object {
        private const val CRAWLER_UA =
            "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private val URL_REGEX = Regex(
            """https?://[^\s<>"'\]\[(){}]+""",
            RegexOption.IGNORE_CASE
        )

        fun extractFirstUrl(text: String): String? {
            val match = URL_REGEX.find(text)?.value ?: return null
            return match.trimEnd('.', ',', ')', '!', '?', '"', '\'', ';', ':')
        }

        fun extractDomain(url: String): String {
            return runCatching {
                URI(url).host?.removePrefix("www.").orEmpty()
            }.getOrDefault("")
        }

        fun extractYouTubeId(url: String): String? {
            val patterns = listOf(
                Regex("""(?:youtube\.com/watch\?.*?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/|youtube\.com/live/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)
            )
            for (regex in patterns) {
                val m = regex.find(url)
                if (m != null) return m.groupValues[1]
            }
            return null
        }

        fun extractTikTokVideoId(url: String): String? {
            val regex = Regex("""tiktok\.com/@[^/]+/video/(\d+)""", RegexOption.IGNORE_CASE)
            return regex.find(url)?.groupValues?.getOrNull(1)
        }

        /** Ubah tautan reel/post Instagram menjadi URL embed agar bisa diputar di WebView. */
        fun instagramEmbedUrl(url: String): String {
            val m = Regex("""instagram\.com/(reel|reels|p|tv)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)
                ?: return url
            val kind = if (m.groupValues[1].equals("reels", true)) "reel" else m.groupValues[1].lowercase()
            return "https://www.instagram.com/$kind/${m.groupValues[2]}/embed"
        }

        fun extractVimeoId(url: String): String? {
            val regex = Regex("""vimeo\.com/(?:video/)?(\d+)""", RegexOption.IGNORE_CASE)
            return regex.find(url)?.groupValues?.getOrNull(1)
        }

        fun isDirectVideoUrl(url: String): Boolean {
            val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
            return path.endsWith(".mp4") ||
                path.endsWith(".m3u8") ||
                path.endsWith(".webm") ||
                path.endsWith(".mov") ||
                path.endsWith(".mkv")
        }

        fun buildQuickPreview(url: String): LinkPreviewData {
            val domain = extractDomain(url)
            val lower = url.lowercase(Locale.US)
            val ytId = extractYouTubeId(url)
            val ttId = extractTikTokVideoId(url)
            val vimeoId = extractVimeoId(url)

            return when {
                ytId != null -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { "youtube.com" },
                    title = "Video YouTube",
                    description = "Ketuk untuk memutar video YouTube",
                    imageUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg",
                    siteName = "YouTube",
                    videoPlatform = LinkVideoPlatform.YOUTUBE,
                    playableUrl = "https://www.youtube.com/embed/$ytId?autoplay=1&playsinline=1&rel=0"
                )
                lower.contains("tiktok.com") -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { "tiktok.com" },
                    title = "Video TikTok",
                    description = "Ketuk untuk memutar video TikTok",
                    siteName = "TikTok",
                    videoPlatform = LinkVideoPlatform.TIKTOK,
                    playableUrl = ttId?.let { "https://www.tiktok.com/embed/v2/$it" } ?: url
                )
                vimeoId != null -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { "vimeo.com" },
                    title = "Video Vimeo",
                    description = "Ketuk untuk memutar video Vimeo",
                    siteName = "Vimeo",
                    videoPlatform = LinkVideoPlatform.VIMEO,
                    playableUrl = "https://player.vimeo.com/video/$vimeoId?autoplay=1"
                )
                lower.contains("instagram.com/reel") || lower.contains("instagram.com/p/") -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { "instagram.com" },
                    title = "Video Instagram",
                    description = "Ketuk untuk memutar video",
                    siteName = "Instagram",
                    videoPlatform = LinkVideoPlatform.INSTAGRAM,
                    playableUrl = instagramEmbedUrl(url)
                )
                isDirectVideoUrl(url) -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { "video" },
                    title = url.substringAfterLast('/').substringBefore('?').ifBlank { "Video" },
                    description = "Ketuk untuk memutar video langsung",
                    siteName = domain,
                    videoPlatform = LinkVideoPlatform.DIRECT_VIDEO,
                    playableUrl = url
                )
                else -> LinkPreviewData(
                    url = url,
                    domain = domain.ifBlank { url },
                    title = domain.ifBlank { url },
                    description = url,
                    siteName = domain
                )
            }
        }

        private val META_TAG_REGEX = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val ATTR_REGEX = Regex(
            """([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""",
            RegexOption.IGNORE_CASE
        )

        /** Baca semua tag <meta>, urutan atribut bebas, dan tanda kutip di dalam konten aman. */
        private fun extractMetaContent(html: String, key: String): String? {
            for (tag in META_TAG_REGEX.findAll(html)) {
                var keyAttr: String? = null
                var content: String? = null
                for (m in ATTR_REGEX.findAll(tag.value)) {
                    val name = m.groupValues[1].lowercase(Locale.US)
                    val value = m.groupValues[2].ifEmpty { m.groupValues[3] }
                    when (name) {
                        "property", "name" -> if (keyAttr == null) keyAttr = value
                        "content" -> content = value
                    }
                }
                if (keyAttr.equals(key, ignoreCase = true) && !content.isNullOrBlank()) {
                    return decodeHtmlEntities(content).trim()
                }
            }
            return null
        }

        private fun extractHtmlTitle(html: String): String? {
            val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            return regex.find(html)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities)?.trim()
        }

        private fun resolveRelativeUrl(baseUrl: String, candidate: String?): String? {
            if (candidate.isNullOrBlank()) return null
            if (candidate.startsWith("http://") || candidate.startsWith("https://")) return candidate
            return runCatching {
                URI(baseUrl).resolve(candidate).toString()
            }.getOrNull()
        }

        private fun decodeHtmlEntities(input: String): String {
            return input
                .replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
                    m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                }
                .replace(Regex("&#(\\d+);")) { m ->
                    m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                }
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex("\\s+"), " ")
        }
    }
}
