package com.lnconnect.app

import com.lnconnect.app.data.api.ChatsResponse
import com.lnconnect.app.data.api.GlobalSearchResponse
import com.lnconnect.app.data.api.MessagesResponse
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.ui.components.TimeFormatters
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChatModelsAndFormattingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `message delivery status parses worker strings with monotonic ranks`() {
        assertEquals(MessageDeliveryStatus.READ, MessageDeliveryStatus.fromApi("read"))
        assertEquals(MessageDeliveryStatus.DELIVERED, MessageDeliveryStatus.fromApi("DELIVERED"))
        assertEquals(MessageDeliveryStatus.SENT, MessageDeliveryStatus.fromApi("sent"))
        assertEquals(MessageDeliveryStatus.FAILED, MessageDeliveryStatus.fromApi("failed"))
        assertEquals(MessageDeliveryStatus.SENT, MessageDeliveryStatus.fromApi(null))

        assertTrue(MessageDeliveryStatus.READ.rank > MessageDeliveryStatus.DELIVERED.rank)
        assertTrue(MessageDeliveryStatus.DELIVERED.rank > MessageDeliveryStatus.SENT.rank)
        assertTrue(MessageDeliveryStatus.SENT.rank > MessageDeliveryStatus.SENDING.rank)
    }

    @Test
    fun `chat list and messages responses deserialize cleanly`() {
        val chatsRaw = """
            {
              "chats": [
                {
                  "id": "c1",
                  "type": "dm",
                  "title": "Raka Pratama",
                  "peer_user_id": "u2",
                  "peer_username": "raka",
                  "peer_display_name": "Raka Pratama",
                  "peer_online": true,
                  "peer_last_seen": 1734000000,
                  "last_message_id": "m1",
                  "last_message_text": "Halo!",
                  "last_message_time": 1734000100000,
                  "last_message_sender_id": "u2",
                  "last_message_status": "delivered",
                  "unread_count": 2,
                  "pinned": true,
                  "archived": false,
                  "muted": false
                }
              ]
            }
        """.trimIndent()
        val parsedChats = json.decodeFromString<ChatsResponse>(chatsRaw)
        assertEquals(1, parsedChats.chats.size)
        val chat = parsedChats.chats.first()
        assertEquals("Raka Pratama", chat.title)
        assertTrue(chat.peerOnline)
        assertTrue(chat.pinned)
        assertFalse(chat.archived)
        assertEquals(2, chat.unreadCount)

        val msgsRaw = """
            {
              "messages": [
                {
                  "id": "m1",
                  "chat_id": "c1",
                  "sender_id": "u2",
                  "sender_name": "Raka Pratama",
                  "type": "text",
                  "body": "Halo!",
                  "reply_to": null,
                  "created_at": 1734000100000,
                  "status": "delivered"
                }
              ],
              "next_cursor": 1734000100000
            }
        """.trimIndent()
        val parsedMsgs = json.decodeFromString<MessagesResponse>(msgsRaw)
        assertEquals(1, parsedMsgs.messages.size)
        assertEquals("Halo!", parsedMsgs.messages.first().body)
        assertEquals(1734000100000L, parsedMsgs.nextCursor)
    }

    @Test
    fun `global search response deserializes fts results`() {
        val raw = """
            {
              "results": [
                {
                  "id": "m9",
                  "chat_id": "c1",
                  "sender_id": "u2",
                  "sender_name": "Raka",
                  "body": "Ketemu jam 7 malam",
                  "created_at": 1734000200000
                }
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<GlobalSearchResponse>(raw)
        assertEquals(1, parsed.results.size)
        assertEquals("Ketemu jam 7 malam", parsed.results.first().body)
    }

    @Test
    fun `time formatters produce expected indonesian labels`() {
        val zone = ZoneId.systemDefault()
        val todayNoon = LocalDate.now(zone).atTime(12, 30).atZone(zone).toInstant().toEpochMilli()
        val yesterdayNoon = LocalDate.now(zone).minusDays(1).atTime(12, 30).atZone(zone).toInstant().toEpochMilli()

        assertEquals("Hari Ini", TimeFormatters.formatDateSeparator(todayNoon))
        assertEquals("Kemarin", TimeFormatters.formatDateSeparator(yesterdayNoon))
        assertEquals("Kemarin", TimeFormatters.formatChatListTime(yesterdayNoon))
        assertEquals("Online", TimeFormatters.formatLastSeen(online = true, lastSeenEpochSec = 0L))
        assertEquals("Offline", TimeFormatters.formatLastSeen(online = false, lastSeenEpochSec = 0L))
        assertTrue(TimeFormatters.formatBubbleTime(todayNoon).contains(":"))
        assertEquals("", TimeFormatters.formatBubbleTime(0L))
        assertTrue(Instant.ofEpochMilli(todayNoon).toEpochMilli() > 0L)
    }
}
