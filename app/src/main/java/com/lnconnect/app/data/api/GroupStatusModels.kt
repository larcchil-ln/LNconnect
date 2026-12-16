package com.lnconnect.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreateGroupRequest(
    val title: String,
    @SerialName("member_ids") val memberIds: List<String>,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("disappearing_sec") val disappearingSec: Int = 0
)

@Serializable
data class UpdateGroupRequest(
    val title: String? = null,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("disappearing_sec") val disappearingSec: Int? = null
)

@Serializable
data class AddGroupMembersRequest(
    @SerialName("user_ids") val userIds: List<String>
)

@Serializable
data class UpdateMemberRoleRequest(
    val role: String
)

@Serializable
data class GroupMemberDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("last_seen") val lastSeen: Long = 0L,
    val role: String = "member",
    val online: Boolean = false
)

@Serializable
data class GroupDetailDto(
    val id: String,
    val title: String,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("disappearing_sec") val disappearingSec: Int = 0,
    @SerialName("wallpaper_key") val wallpaperKey: String? = null,
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("my_role") val myRole: String = "member",
    val members: List<GroupMemberDto> = emptyList()
)

@Serializable
data class GroupDetailResponse(
    val group: GroupDetailDto
)

@Serializable
data class StatusItemDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String,
    @SerialName("media_key") val mediaKey: String? = null,
    val text: String? = null,
    val bg: String? = null,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("expires_at") val expiresAt: Long,
    @SerialName("views_count") val viewsCount: Int = 0,
    @SerialName("viewed_by_me") val viewedByMe: Boolean = false
)

@Serializable
data class StatusGroupDto(
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("is_mine") val isMine: Boolean = false,
    @SerialName("latest_at") val latestAt: Long = 0L,
    @SerialName("has_unviewed") val hasUnviewed: Boolean = false,
    val items: List<StatusItemDto> = emptyList()
)

@Serializable
data class StatusFeedResponse(
    val groups: List<StatusGroupDto> = emptyList()
)

@Serializable
data class CreateStatusRequest(
    val type: String,
    val text: String? = null,
    val bg: String? = null,
    @SerialName("media_key") val mediaKey: String? = null
)

@Serializable
data class CreateStatusResponse(
    val status: StatusItemDto
)

@Serializable
data class StatusViewerDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("viewed_at") val viewedAt: Long
)

@Serializable
data class StatusViewersResponse(
    val viewers: List<StatusViewerDto> = emptyList()
)
