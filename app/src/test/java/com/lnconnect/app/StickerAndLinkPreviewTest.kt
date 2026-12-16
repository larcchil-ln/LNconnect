package com.lnconnect.app

import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.media.LinkPreviewHelper
import com.lnconnect.app.data.media.LinkVideoPlatform
import com.lnconnect.app.data.media.MediaHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerAndLinkPreviewTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `MediaMeta serializes and defaults sticker and video note flags safely`() {
        val legacyJson = """{"width":800,"height":600,"size":1024,"mime":"image/jpeg"}"""
        val decodedLegacy = json.decodeFromString<MediaMeta>(legacyJson)
        assertFalse(decodedLegacy.isSticker)
        assertFalse(decodedLegacy.isVideoNote)
        assertNull(decodedLegacy.stickerPack)

        val stickerMeta = MediaMeta(
            width = 512,
            height = 512,
            size = 20480L,
            mime = "image/png",
            fileName = "halo.png",
            isSticker = true,
            stickerPack = "Bawaan"
        )
        val encoded = json.encodeToString(stickerMeta)
        val decodedSticker = json.decodeFromString<MediaMeta>(encoded)
        assertTrue(decodedSticker.isSticker)
        assertEquals("Bawaan", decodedSticker.stickerPack)
    }

    @Test
    fun `MediaHelper resolves apk zip and document mime types cleanly`() {
        assertEquals(
            "application/vnd.android.package-archive",
            MediaHelper.resolveMimeType("LNConnect-release.apk", "application/octet-stream")
        )
        assertEquals(
            "application/zip",
            MediaHelper.resolveMimeType("stiker_pack.zip", null)
        )
        assertEquals(
            "application/pdf",
            MediaHelper.resolveMimeType("invoice.pdf", null)
        )
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            MediaHelper.resolveMimeType("laporan.docx", "application/octet-stream")
        )
    }

    @Test
    fun `LinkPreviewHelper extracts urls and classifies YouTube TikTok and direct videos`() {
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ",
            LinkPreviewHelper.extractFirstUrl("Cek video ini dong https://youtu.be/dQw4w9WgXcQ!")
        )

        val ytWatch = LinkPreviewHelper.buildQuickPreview("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals(LinkVideoPlatform.YOUTUBE, ytWatch.videoPlatform)
        assertTrue(ytWatch.isPlayableVideo)
        assertTrue(ytWatch.playableUrl?.contains("youtube.com/embed/dQw4w9WgXcQ") == true)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", ytWatch.imageUrl)

        val ytShorts = LinkPreviewHelper.buildQuickPreview("https://youtube.com/shorts/abcdefghijk?si=123")
        assertEquals(LinkVideoPlatform.YOUTUBE, ytShorts.videoPlatform)
        assertEquals("abcdefghijk", LinkPreviewHelper.extractYouTubeId(ytShorts.url))

        val tiktok = LinkPreviewHelper.buildQuickPreview("https://www.tiktok.com/@creator/video/7321456789012345678")
        assertEquals(LinkVideoPlatform.TIKTOK, tiktok.videoPlatform)
        assertTrue(tiktok.isPlayableVideo)
        assertEquals("https://www.tiktok.com/embed/v2/7321456789012345678", tiktok.playableUrl)

        val direct = LinkPreviewHelper.buildQuickPreview("https://cdn.example.com/clips/demo.mp4?token=abc")
        assertEquals(LinkVideoPlatform.DIRECT_VIDEO, direct.videoPlatform)
        assertTrue(direct.isPlayableVideo)

        val article = LinkPreviewHelper.buildQuickPreview("https://developer.android.com/compose")
        assertEquals(LinkVideoPlatform.NONE, article.videoPlatform)
        assertFalse(article.isPlayableVideo)
        assertNotNull(article.domain)
    }
}
