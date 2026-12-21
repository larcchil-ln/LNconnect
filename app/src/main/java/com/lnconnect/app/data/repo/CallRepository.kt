package com.lnconnect.app.data.repo

import kotlinx.coroutines.withTimeoutOrNull
import com.lnconnect.app.data.api.AcceptCallResponse
import com.lnconnect.app.data.api.CallRecordDto
import com.lnconnect.app.data.api.CallSignalRequest
import com.lnconnect.app.data.api.ChatApi
import com.lnconnect.app.data.api.StartCallRequest
import com.lnconnect.app.data.api.StartCallResponse
import com.lnconnect.app.data.db.CallEntity
import com.lnconnect.app.data.db.ChatDao
import com.lnconnect.app.data.ws.RealtimeSocketClient
import kotlinx.coroutines.flow.Flow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallRepository @Inject constructor(
    private val chatApi: ChatApi,
    private val chatDao: ChatDao,
    private val socketClient: RealtimeSocketClient
) {
    fun observeCalls(): Flow<List<CallEntity>> = chatDao.observeCalls()

    suspend fun refreshCalls(): ApiResult<Unit> {
        return try {
            val resp = withTimeoutOrNull(15_000L) { chatApi.getCalls() }
                ?: return ApiResult.Error("Jaringan lambat — menampilkan riwayat tersimpan.")
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                chatDao.upsertCalls(body.calls.map { it.toEntity() })
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal memuat riwayat panggilan (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Sedang offline — menampilkan riwayat tersimpan.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memuat panggilan.")
        }
    }

    suspend fun startCall(
        calleeId: String,
        chatId: String?,
        kind: String
    ): ApiResult<StartCallResponse> {
        return try {
            val resp = chatApi.startCall(
                StartCallRequest(calleeId = calleeId, chatId = chatId, kind = kind)
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                chatDao.upsertCall(body.call.toEntity())
                ApiResult.Success(body)
            } else {
                val msg = if (resp.code() == 403) {
                    "Panggilan tidak diizinkan oleh pengaturan pengguna ini."
                } else {
                    "Gagal memulai panggilan (${resp.code()})"
                }
                ApiResult.Error(msg)
            }
        } catch (_: IOException) {
            ApiResult.Error("Koneksi internet terputus.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memulai panggilan.")
        }
    }

    suspend fun acceptCall(callId: String): ApiResult<AcceptCallResponse> {
        return try {
            val resp = chatApi.acceptCall(callId)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error("Panggilan sudah tidak tersedia (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Koneksi internet terputus.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal menerima panggilan.")
        }
    }

    suspend fun rejectCall(callId: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.rejectCall(callId)
            if (resp.isSuccessful) ApiResult.Success(Unit)
            else ApiResult.Error("Gagal menolak panggilan")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun endCall(callId: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.endCall(callId)
            if (resp.isSuccessful) ApiResult.Success(Unit)
            else ApiResult.Error("Gagal mengakhiri panggilan")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun sendSignal(callId: String, request: CallSignalRequest) {
        val isTransientState = request.signalType == "mute_state" || request.signalType == "video_state"
        if (isTransientState) {
            val sentViaWs = socketClient.sendCallSignal(
                callId = callId,
                signalType = request.signalType,
                audioMuted = request.audioMuted,
                videoEnabled = request.videoEnabled
            )
            if (sentViaWs) return
        }
        // Offer/answer/ICE yang gagal terkirim membuat panggilan tidak pernah tersambung: ulangi.
        for (attempt in 1..3) {
            val resp = runCatching { chatApi.sendCallSignal(callId, request) }.getOrNull()
            if (resp != null && (resp.isSuccessful || resp.code() in 400..499)) return
            kotlinx.coroutines.delay(attempt * 700L)
        }
    }

    suspend fun syncCall(callId: String): com.lnconnect.app.data.api.CallSyncResponse? =
        runCatching { chatApi.syncCall(callId).body() }.getOrNull()

    suspend fun saveIncomingCall(dto: CallRecordDto) {
        chatDao.upsertCall(dto.toEntity())
    }

    private fun CallRecordDto.toEntity(): CallEntity {
        return CallEntity(
            id = id,
            callerId = callerId,
            calleeId = calleeId,
            chatId = chatId,
            kind = kind,
            state = state,
            startedAt = startedAt,
            answeredAt = answeredAt,
            endedAt = endedAt,
            endReason = endReason,
            peerId = peerId,
            peerUsername = peerUsername,
            peerDisplayName = peerDisplayName,
            peerAvatarKey = peerAvatarKey,
            isIncoming = isIncoming
        )
    }
}
