package com.lnconnect.app.data.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

object StringOrListSerializer : KSerializer<List<String>> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("StringOrList")

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder ?: return listOf(decoder.decodeString())
        return when (val el = jsonDecoder.decodeJsonElement()) {
            is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.content }
            is JsonPrimitive -> listOf(el.content)
            else -> emptyList()
        }
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        encoder.encodeSerializableValue(ListSerializer(String.serializer()), value)
    }
}

@Serializable
data class IceServerDto(
    @Serializable(with = StringOrListSerializer::class)
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null
)

@Serializable
data class IceServersResponse(
    @SerialName("ice_servers") val iceServers: List<IceServerDto> = emptyList(),
    @SerialName("has_turn") val hasTurn: Boolean = false
)

@Serializable
data class StartCallRequest(
    @SerialName("callee_id") val calleeId: String,
    @SerialName("chat_id") val chatId: String? = null,
    val kind: String
)

@Serializable
data class CallRecordDto(
    val id: String,
    @SerialName("caller_id") val callerId: String,
    @SerialName("callee_id") val calleeId: String? = null,
    @SerialName("chat_id") val chatId: String? = null,
    val kind: String,
    val state: String,
    @SerialName("started_at") val startedAt: Long,
    @SerialName("answered_at") val answeredAt: Long? = null,
    @SerialName("ended_at") val endedAt: Long? = null,
    @SerialName("end_reason") val endReason: String? = null,
    @SerialName("peer_id") val peerId: String = "",
    @SerialName("peer_username") val peerUsername: String = "",
    @SerialName("peer_display_name") val peerDisplayName: String = "Pengguna",
    @SerialName("peer_avatar_key") val peerAvatarKey: String? = null,
    @SerialName("is_incoming") val isIncoming: Boolean = false
)

@Serializable
data class StartCallResponse(
    val call: CallRecordDto,
    @SerialName("ice_servers") val iceServers: List<IceServerDto> = emptyList()
)

@Serializable
data class AcceptCallResponse(
    val ok: Boolean = true,
    @SerialName("answered_at") val answeredAt: Long = 0L,
    @SerialName("ice_servers") val iceServers: List<IceServerDto> = emptyList(),
    @SerialName("last_offer") val lastOffer: CallSignalPayloadDto? = null,
    @SerialName("pending_ice") val pendingIce: List<CallSignalPayloadDto> = emptyList()
)

@Serializable
data class CallsListResponse(
    val calls: List<CallRecordDto> = emptyList()
)

@Serializable
data class CallSignalPayloadDto(
    @SerialName("signal_type") val signalType: String,
    val sdp: String? = null,
    val candidate: String? = null,
    @SerialName("sdp_mid") val sdpMid: String? = null,
    @SerialName("sdp_mline_index") val sdpMlineIndex: Int? = null,
    @SerialName("audio_muted") val audioMuted: Boolean? = null,
    @SerialName("video_enabled") val videoEnabled: Boolean? = null
)

@Serializable
data class CallSyncResponse(
    val state: String = "",
    val ringing: Boolean = false,
    val offer: CallSignalPayloadDto? = null,
    val answer: CallSignalPayloadDto? = null,
    val ice: List<CallSignalPayloadDto> = emptyList()
)

@Serializable
data class CallSignalRequest(
    @SerialName("signal_type") val signalType: String,
    val sdp: String? = null,
    val candidate: String? = null,
    @SerialName("sdp_mid") val sdpMid: String? = null,
    @SerialName("sdp_mline_index") val sdpMlineIndex: Int? = null,
    @SerialName("audio_muted") val audioMuted: Boolean? = null,
    @SerialName("video_enabled") val videoEnabled: Boolean? = null
)
