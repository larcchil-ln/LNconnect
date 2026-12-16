package com.lnconnect.app

import com.lnconnect.app.data.api.AcceptCallResponse
import com.lnconnect.app.data.api.CallRecordDto
import com.lnconnect.app.data.api.CallSignalPayloadDto
import com.lnconnect.app.data.api.CallSignalRequest
import com.lnconnect.app.data.api.CallsListResponse
import com.lnconnect.app.data.api.IceServerDto
import com.lnconnect.app.data.api.IceServersResponse
import com.lnconnect.app.data.api.StartCallRequest
import com.lnconnect.app.data.api.StartCallResponse
import com.lnconnect.app.ui.screens.call.formatCallTimer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase5CallModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `ice server dto handles both single string url and list of urls`() {
        val raw = """
            {
              "ice_servers": [
                {
                  "urls": "stun:stun.cloudflare.com:3478"
                },
                {
                  "urls": ["turn:turn.cloudflare.com:3478?transport=udp", "turns:turn.cloudflare.com:5349?transport=tcp"],
                  "username": "u_turn",
                  "credential": "cred_123"
                }
              ],
              "has_turn": true
            }
        """.trimIndent()
        val resp = json.decodeFromString<IceServersResponse>(raw)
        assertTrue(resp.hasTurn)
        assertEquals(2, resp.iceServers.size)
        assertEquals(listOf("stun:stun.cloudflare.com:3478"), resp.iceServers[0].urls)
        assertEquals(2, resp.iceServers[1].urls.size)
        assertEquals("u_turn", resp.iceServers[1].username)
        assertEquals("cred_123", resp.iceServers[1].credential)
    }

    @Test
    fun `start accept and list call dtos deserialize cleanly`() {
        val startReq = json.decodeFromString<StartCallRequest>(
            json.encodeToString(StartCallRequest(calleeId = "u_2", chatId = "c_1", kind = "video"))
        )
        assertEquals("u_2", startReq.calleeId)
        assertEquals("video", startReq.kind)

        val startRaw = """
            {
              "call": {
                "id": "call_1",
                "caller_id": "u_1",
                "callee_id": "u_2",
                "chat_id": "c_1",
                "kind": "video",
                "state": "ringing",
                "started_at": 1734200000000,
                "peer_id": "u_2",
                "peer_username": "bima",
                "peer_display_name": "Bima",
                "is_incoming": false
              },
              "ice_servers": [
                { "urls": ["stun:stun.cloudflare.com:3478"] }
              ]
            }
        """.trimIndent()
        val startResp = json.decodeFromString<StartCallResponse>(startRaw)
        assertEquals("call_1", startResp.call.id)
        assertFalse(startResp.call.isIncoming)
        assertEquals(1, startResp.iceServers.size)

        val acceptRaw = """
            {
              "ok": true,
              "answered_at": 1734200004000,
              "ice_servers": [],
              "last_offer": { "signal_type": "offer", "sdp": "v=0..." },
              "pending_ice": [
                { "signal_type": "ice", "candidate": "candidate:1 1 udp ...", "sdp_mid": "0", "sdp_mline_index": 0 }
              ]
            }
        """.trimIndent()
        val acceptResp = json.decodeFromString<AcceptCallResponse>(acceptRaw)
        assertTrue(acceptResp.ok)
        assertEquals("v=0...", acceptResp.lastOffer?.sdp)
        assertEquals(1, acceptResp.pendingIce.size)

        val history = json.decodeFromString<CallsListResponse>(
            json.encodeToString(
                CallsListResponse(
                    calls = listOf(
                        CallRecordDto(
                            id = "call_1",
                            callerId = "u_2",
                            calleeId = "u_1",
                            kind = "voice",
                            state = "missed",
                            startedAt = 1734200000000L,
                            endReason = "missed",
                            peerId = "u_2",
                            peerUsername = "bima",
                            peerDisplayName = "Bima",
                            isIncoming = true
                        )
                    )
                )
            )
        )
        assertEquals(1, history.calls.size)
        assertTrue(history.calls.first().isIncoming)
    }

    @Test
    fun `signal payloads and call timer formatting work accurately`() {
        val sigReq = json.decodeFromString<CallSignalRequest>(
            json.encodeToString(
                CallSignalRequest(
                    signalType = "mute_state",
                    audioMuted = true
                )
            )
        )
        assertEquals("mute_state", sigReq.signalType)
        assertEquals(true, sigReq.audioMuted)

        val sigPayload = json.decodeFromString<CallSignalPayloadDto>(
            """{"signal_type":"video_state","video_enabled":false}"""
        )
        assertEquals("video_state", sigPayload.signalType)
        assertEquals(false, sigPayload.videoEnabled)

        assertEquals("00:00", formatCallTimer(0L))
        assertEquals("00:45", formatCallTimer(45L))
        assertEquals("05:09", formatCallTimer(309L))
        assertEquals("1:01:05", formatCallTimer(3665L))
    }
}
