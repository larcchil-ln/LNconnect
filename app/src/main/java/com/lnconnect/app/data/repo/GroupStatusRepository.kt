package com.lnconnect.app.data.repo

import android.net.Uri
import kotlinx.coroutines.withTimeoutOrNull
import com.lnconnect.app.data.api.AddGroupMembersRequest
import com.lnconnect.app.data.api.ChatApi
import com.lnconnect.app.data.api.CreateGroupRequest
import com.lnconnect.app.data.api.CreateStatusRequest
import com.lnconnect.app.data.api.GroupDetailDto
import com.lnconnect.app.data.api.StatusGroupDto
import com.lnconnect.app.data.api.StatusItemDto
import com.lnconnect.app.data.api.StatusViewerDto
import com.lnconnect.app.data.api.UpdateGroupRequest
import com.lnconnect.app.data.api.UpdateMemberRoleRequest
import com.lnconnect.app.data.db.ChatDao
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.media.MediaHelper
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupStatusRepository @Inject constructor(
    private val chatApi: ChatApi,
    private val chatDao: ChatDao,
    private val chatRepository: ChatRepository,
    private val mediaHelper: MediaHelper,
    private val statusCache: StatusCache
) {
    suspend fun createGroup(title: String, memberIds: List<String>): ApiResult<ChatEntity> {
        return try {
            val resp = chatApi.createGroup(CreateGroupRequest(title = title.trim(), memberIds = memberIds))
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val entity = chatRepository.mapChatDto(body.chat)
                chatDao.upsertChat(entity)
                ApiResult.Success(entity)
            } else {
                ApiResult.Error("Gagal membuat grup (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Koneksi internet terputus.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal membuat grup.")
        }
    }

    suspend fun getGroupDetail(groupId: String): ApiResult<GroupDetailDto> {
        return try {
            val resp = chatApi.getGroupDetail(groupId)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(body.group)
            } else {
                ApiResult.Error("Gagal memuat info grup (${resp.code()})")
            }
        } catch (_: Exception) {
            ApiResult.Error("Tidak dapat terhubung ke server.")
        }
    }

    suspend fun updateGroupTitle(groupId: String, title: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.updateGroup(groupId, UpdateGroupRequest(title = title.trim()))
            if (resp.isSuccessful) {
                chatRepository.refreshChats()
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal mengubah nama grup")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun updateGroupAvatar(groupId: String, uri: Uri): ApiResult<String> {
        return try {
            val prepared = mediaHelper.prepareCompressedImage(uri, maxEdgePx = 720, quality = 85)
            val upload = chatApi.uploadMedia(
                file = MultipartBody.Part.createFormData(
                    "file",
                    prepared.file.name,
                    prepared.file.asRequestBody(prepared.mime.toMediaTypeOrNull())
                ),
                kind = "avatar".toRequestBody("text/plain".toMediaTypeOrNull()),
                chatId = groupId.toRequestBody("text/plain".toMediaTypeOrNull())
            )
            prepared.file.delete()
            val body = upload.body()
            if (upload.isSuccessful && body != null) {
                val resp = chatApi.updateGroup(groupId, UpdateGroupRequest(avatarKey = body.key))
                if (resp.isSuccessful) {
                    chatRepository.refreshChats()
                    ApiResult.Success(body.key)
                } else {
                    ApiResult.Error("Gagal menyimpan foto grup")
                }
            } else {
                ApiResult.Error("Gagal mengunggah foto grup")
            }
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memproses foto grup.")
        }
    }

    suspend fun addGroupMembers(groupId: String, userIds: List<String>): ApiResult<Unit> {
        return try {
            val resp = chatApi.addGroupMembers(groupId, AddGroupMembersRequest(userIds))
            if (resp.isSuccessful) {
                chatRepository.refreshChats()
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal menambah anggota")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun updateMemberRole(groupId: String, memberId: String, role: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.updateMemberRole(groupId, memberId, UpdateMemberRoleRequest(role))
            if (resp.isSuccessful) ApiResult.Success(Unit)
            else ApiResult.Error("Gagal mengubah peran anggota")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun removeOrLeaveGroup(groupId: String, memberId: String, isSelf: Boolean): ApiResult<Unit> {
        return try {
            val resp = chatApi.removeGroupMember(groupId, memberId)
            if (resp.isSuccessful) {
                if (isSelf) {
                    chatDao.clearChatMessages(groupId)
                    chatDao.deleteChat(groupId)
                } else {
                    chatRepository.refreshChats()
                }
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal memproses permintaan")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    // Status (Stories)
    suspend fun cachedStatuses(): List<StatusGroupDto> = statusCache.read()

    suspend fun getStatuses(): ApiResult<List<StatusGroupDto>> {
        return try {
            val resp = withTimeoutOrNull(15_000L) { chatApi.getStatuses() }
                ?: return ApiResult.Error("Jaringan lambat — tarik untuk coba lagi.")
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                statusCache.write(body.groups)
                ApiResult.Success(body.groups)
            } else {
                ApiResult.Error("Gagal memuat status (${resp.code()})")
            }
        } catch (_: Exception) {
            ApiResult.Error("Sedang offline — tidak dapat memuat status.")
        }
    }

    suspend fun postTextStatus(text: String, bg: String): ApiResult<StatusItemDto> {
        return try {
            val resp = chatApi.createStatus(CreateStatusRequest(type = "text", text = text.trim(), bg = bg))
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(body.status)
            } else {
                ApiResult.Error("Gagal mengirim status (${resp.code()})")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun postMediaStatus(uri: Uri, isVideo: Boolean, caption: String? = null): ApiResult<StatusItemDto> {
        return try {
            val prepared = if (isVideo) {
                mediaHelper.prepareVideo(uri)
            } else {
                mediaHelper.prepareCompressedImage(uri, maxEdgePx = 1440, quality = 82)
            }
            val upload = chatApi.uploadMedia(
                file = MultipartBody.Part.createFormData(
                    "file",
                    prepared.file.name,
                    prepared.file.asRequestBody(prepared.mime.toMediaTypeOrNull())
                ),
                kind = "status".toRequestBody("text/plain".toMediaTypeOrNull()),
                chatId = null
            )
            prepared.file.delete()
            val uploadBody = upload.body()
            if (!upload.isSuccessful || uploadBody == null) {
                return ApiResult.Error("Gagal mengunggah media status (${upload.code()})")
            }

            val resp = chatApi.createStatus(
                CreateStatusRequest(
                    type = if (isVideo) "video" else "image",
                    mediaKey = uploadBody.key,
                    text = caption?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(body.status)
            } else {
                ApiResult.Error("Gagal menerbitkan status")
            }
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memproses status.")
        }
    }

    suspend fun markStatusViewed(statusId: String) {
        runCatching { chatApi.markStatusViewed(statusId) }
    }

    suspend fun getStatusViewers(statusId: String): ApiResult<List<StatusViewerDto>> {
        return try {
            val resp = chatApi.getStatusViewers(statusId)
            val body = resp.body()
            if (resp.isSuccessful && body != null) ApiResult.Success(body.viewers)
            else ApiResult.Error("Gagal memuat daftar penonton")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun deleteStatus(statusId: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.deleteStatus(statusId)
            if (resp.isSuccessful) ApiResult.Success(Unit)
            else ApiResult.Error("Gagal menghapus status")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }
}
