package com.lnconnect.app

import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.api.MessageDto
import com.lnconnect.app.data.api.SendMessageRequest
import com.lnconnect.app.data.media.MediaHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaModelsAndFormattingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `media meta serializes and deserializes waveform and dimensions`() {
        val original = MediaMeta(
            width = 1600,
            height = 900,
            durationMs = 12_500L,
            size = 245_760L,
            mime = "audio/mp4",
            fileName = "voice_note.m4a",
            waveform = listOf(10, 45, 80, 32, 95, 60)
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<MediaMeta>(encoded)
        assertEquals(1600, decoded.width)
        assertEquals(900, decoded.height)
        assertEquals(12_500L, decoded.durationMs)
        assertEquals(listOf(10, 45, 80, 32, 95, 60), decoded.waveform)
        assertEquals("voice_note.m4a", decoded.fileName)
    }

    @Test
    fun `media message dto and send request deserialize view once and media key`() {
        val raw = """
            {
              "id": "m_media_1",
              "chat_id": "c1",
              "sender_id": "u1",
              "sender_name": "Nadia",
              "type": "image",
              "body": "Lihat ini",
              "media_key": "chat/c1/abc.jpg",
              "media_meta_json": "{\"width\":1200,\"height\":800,\"size\":102400}",
              "view_once": true,
              "created_at": 1734100000000,
              "status": "sent"
            }
        """.trimIndent()
        val msg = json.decodeFromString<MessageDto>(raw)
        assertEquals("image", msg.type)
        assertEquals("chat/c1/abc.jpg", msg.mediaKey)
        assertTrue(msg.viewOnce)

        val req = SendMessageRequest(
            chatId = "c1",
            clientId = "cid-1",
            type = "video",
            body = "",
            mediaKey = "chat/c1/vid.mp4",
            mediaMetaJson = "{}",
            viewOnce = false
        )
        val reqJson = json.encodeToString(req)
        val decodedReq = json.decodeFromString<SendMessageRequest>(reqJson)
        assertEquals("video", decodedReq.type)
        assertEquals("chat/c1/vid.mp4", decodedReq.mediaKey)
        assertFalse(decodedReq.viewOnce)
    }

    @Test
    fun `media helper url and formatting helpers produce expected strings`() {
        assertEquals(
            "https://placeholder.lnconnect.invalid/api/media/avatar/u1/pic.jpg",
            MediaHelper.buildMediaRequestUrl("/avatar/u1/pic.jpg")
        )
        assertEquals(
            "https://placeholder.lnconnect.invalid/api/media/chat/c1/doc.pdf",
            MediaHelper.buildMediaRequestUrl("chat/c1/doc.pdf")
        )

        assertEquals("0 B", MediaHelper.formatFileSize(0L))
        assertEquals("1 KB", MediaHelper.formatFileSize(512L))
        assertEquals("250 KB", MediaHelper.formatFileSize(256_000L))
        assertTrue(MediaHelper.formatFileSize(2L * 1024L * 1024L).contains("MB"))

        assertEquals("0:00", MediaHelper.formatDuration(0L))
        assertEquals("0:09", MediaHelper.formatDuration(9_200L))
        assertEquals("1:05", MediaHelper.formatDuration(65_000L))
    }
}
