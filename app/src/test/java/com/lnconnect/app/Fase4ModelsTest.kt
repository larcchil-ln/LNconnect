package com.lnconnect.app

import com.lnconnect.app.data.api.ChatDto
import com.lnconnect.app.data.api.CreateGroupRequest
import com.lnconnect.app.data.api.CreateScheduledRequest
import com.lnconnect.app.data.api.CreateStatusRequest
import com.lnconnect.app.data.api.DisappearingRequest
import com.lnconnect.app.data.api.ForwardMessageRequest
import com.lnconnect.app.data.api.GroupDetailDto
import com.lnconnect.app.data.api.MessageDto
import com.lnconnect.app.data.api.ReactionSummaryDto
import com.lnconnect.app.data.api.ScheduledMessageDto
import com.lnconnect.app.data.api.StarredMessageDto
import com.lnconnect.app.data.api.StatusFeedResponse
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase4ModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `chat and message dtos deserialize fase 4 fields`() {
        val chatRaw = """
            {
              "id": "g_1",
              "type": "group",
              "title": "Tim Produk",
              "disappearing_sec": 86400,
              "member_count": 5,
              "my_role": "admin",
              "pinned_message_id": "m_pin_1",
              "pinned_message_body": "Rilis pukul 19:00",
              "unread_count": 2
            }
        """.trimIndent()
        val chat = json.decodeFromString<ChatDto>(chatRaw)
        assertEquals("group", chat.type)
        assertEquals("Tim Produk", chat.title)
        assertEquals(86400, chat.disappearingSec)
        assertEquals(5, chat.memberCount)
        assertEquals("admin", chat.myRole)
        assertEquals("m_pin_1", chat.pinnedMessageId)

        val msgRaw = """
            {
              "id": "m_1",
              "chat_id": "g_1",
              "sender_id": "u_2",
              "sender_name": "Bima",
              "type": "text",
              "body": "Sudah diperbarui",
              "forwarded": true,
              "edited_at": 1734110000000,
              "expires_at": 1734196400000,
              "created_at": 1734109000000,
              "status": "read",
              "is_starred": true,
              "is_pinned": true,
              "reactions": [
                { "emoji": "🔥", "count": 2, "by_me": true, "user_ids": ["u_1", "u_2"] }
              ]
            }
        """.trimIndent()
        val msg = json.decodeFromString<MessageDto>(msgRaw)
        assertTrue(msg.forwarded)
        assertEquals(1734110000000L, msg.editedAt)
        assertNull(msg.deletedAt)
        assertTrue(msg.isStarred)
        assertTrue(msg.isPinned)
        assertEquals(1, msg.reactions.size)
        assertEquals("🔥", msg.reactions.first().emoji)
        assertTrue(msg.reactions.first().byMe)
    }

    @Test
    fun `group, status, starred, and scheduled dtos serialize cleanly`() {
        val groupReq = json.encodeToString(
            CreateGroupRequest(title = "Keluarga", memberIds = listOf("u2", "u3"), disappearingSec = 604800)
        )
        val decodedGroupReq = json.decodeFromString<CreateGroupRequest>(groupReq)
        assertEquals("Keluarga", decodedGroupReq.title)
        assertEquals(listOf("u2", "u3"), decodedGroupReq.memberIds)
        assertEquals(604800, decodedGroupReq.disappearingSec)

        val groupDetailRaw = """
            {
              "id": "g_1",
              "title": "Keluarga",
              "disappearing_sec": 604800,
              "my_role": "admin",
              "members": [
                { "id": "u1", "username": "nadia", "display_name": "Nadia", "role": "admin", "online": true }
              ]
            }
        """.trimIndent()
        val groupDetail = json.decodeFromString<GroupDetailDto>(groupDetailRaw)
        assertEquals(1, groupDetail.members.size)
        assertTrue(groupDetail.members.first().online)

        val statusFeedRaw = """
            {
              "groups": [
                {
                  "user_id": "u2",
                  "username": "bima",
                  "display_name": "Bima",
                  "is_mine": false,
                  "latest_at": 1734109500000,
                  "has_unviewed": true,
                  "items": [
                    {
                      "id": "st_1",
                      "user_id": "u2",
                      "type": "text",
                      "text": "Selamat pagi!",
                      "bg": "aurora",
                      "created_at": 1734109500000,
                      "expires_at": 1734195900000,
                      "views_count": 3,
                      "viewed_by_me": false
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val feed = json.decodeFromString<StatusFeedResponse>(statusFeedRaw)
        assertEquals(1, feed.groups.size)
        assertTrue(feed.groups.first().hasUnviewed)
        assertFalse(feed.groups.first().items.first().viewedByMe)

        val starred = json.decodeFromString<StarredMessageDto>(
            json.encodeToString(
                StarredMessageDto(
                    id = "m_s1",
                    chatId = "c_1",
                    senderId = "u_2",
                    senderName = "Bima",
                    chatTitle = "Bima",
                    body = "Catatan penting",
                    createdAt = 1734100000000L
                )
            )
        )
        assertEquals("Catatan penting", starred.body)

        val scheduled = json.decodeFromString<ScheduledMessageDto>(
            json.encodeToString(
                ScheduledMessageDto(id = "sch_1", chatId = "c_1", body = "Pengingat rapat", sendAt = 1734200000000L)
            )
        )
        assertEquals("Pengingat rapat", scheduled.body)

        val fwd = json.decodeFromString<ForwardMessageRequest>(
            json.encodeToString(ForwardMessageRequest("m_1", listOf("c_2", "g_1")))
        )
        assertEquals(2, fwd.targetChatIds.size)

        val dis = json.decodeFromString<DisappearingRequest>(json.encodeToString(DisappearingRequest(2592000)))
        assertEquals(2592000, dis.disappearingSec)

        val createStatus = json.decodeFromString<CreateStatusRequest>(
            json.encodeToString(CreateStatusRequest(type = "text", text = "Halo", bg = "ocean"))
        )
        assertEquals("ocean", createStatus.bg)

        val createSched = json.decodeFromString<CreateScheduledRequest>(
            json.encodeToString(CreateScheduledRequest("c_1", "Pagi!", 1734300000000L))
        )
        assertEquals("Pagi!", createSched.body)

        val reaction = json.decodeFromString<ReactionSummaryDto>(
            json.encodeToString(ReactionSummaryDto("❤️", 1, true, listOf("u_1")))
        )
        assertEquals("❤️", reaction.emoji)
    }
}
