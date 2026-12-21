package com.lnconnect.app.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ChatApi {
    @GET("api/users/search")
    suspend fun searchUsers(@Query("q") query: String): Response<UserSearchResponse>

    @GET("api/chats")
    suspend fun getChats(): Response<ChatsResponse>

    @POST("api/chats/start")
    suspend fun startChat(@Body request: StartChatRequest): Response<StartChatResponse>

    @PATCH("api/chats/{id}/prefs")
    suspend fun updatePrefs(
        @Path("id") chatId: String,
        @Body request: ChatPrefsRequest
    ): Response<BasicOkResponse>

    @PATCH("api/chats/{id}/wallpaper")
    suspend fun updateWallpaper(
        @Path("id") chatId: String,
        @Body request: WallpaperRequest
    ): Response<BasicOkResponse>

    @PATCH("api/chats/{id}/disappearing")
    suspend fun updateDisappearing(
        @Path("id") chatId: String,
        @Body request: DisappearingRequest
    ): Response<BasicOkResponse>

    @retrofit2.http.POST("api/chats/{id}/clear")
    suspend fun clearChat(@Path("id") chatId: String): Response<BasicOkResponse>

    @DELETE("api/chats/{id}")
    suspend fun deleteChat(@Path("id") chatId: String): Response<BasicOkResponse>

    @GET("api/chats/{id}/messages")
    suspend fun getMessages(
        @Path("id") chatId: String,
        @Query("cursor") cursor: Long? = null,
        @Query("limit") limit: Int = 40
    ): Response<MessagesResponse>

    @POST("api/messages")
    suspend fun sendMessage(@Body request: SendMessageRequest): Response<SendMessageResponse>

    @PATCH("api/messages/{id}")
    suspend fun editMessage(
        @Path("id") messageId: String,
        @Body request: EditMessageRequest
    ): Response<BasicOkResponse>

    @DELETE("api/messages/{id}")
    suspend fun deleteMessage(
        @Path("id") messageId: String,
        @Query("scope") scope: String = "everyone"
    ): Response<BasicOkResponse>

    @POST("api/messages/{id}/react")
    suspend fun reactMessage(
        @Path("id") messageId: String,
        @Body request: ReactMessageRequest
    ): Response<ReactMessageResponse>

    @POST("api/messages/{id}/pin")
    suspend fun pinMessage(@Path("id") messageId: String): Response<BasicOkResponse>

    @DELETE("api/messages/{id}/pin")
    suspend fun unpinMessage(@Path("id") messageId: String): Response<BasicOkResponse>

    @POST("api/messages/{id}/star")
    suspend fun starMessage(@Path("id") messageId: String): Response<BasicOkResponse>

    @DELETE("api/messages/{id}/star")
    suspend fun unstarMessage(@Path("id") messageId: String): Response<BasicOkResponse>

    @GET("api/stars")
    suspend fun getStarredMessages(): Response<StarredMessagesResponse>

    @POST("api/messages/forward")
    suspend fun forwardMessage(@Body request: ForwardMessageRequest): Response<BasicOkResponse>

    @POST("api/messages/scheduled")
    suspend fun createScheduledMessage(@Body request: CreateScheduledRequest): Response<CreateScheduledResponse>

    @GET("api/chats/{id}/scheduled")
    suspend fun getScheduledMessages(@Path("id") chatId: String): Response<ScheduledListResponse>

    @DELETE("api/messages/scheduled/{id}")
    suspend fun deleteScheduledMessage(@Path("id") id: String): Response<BasicOkResponse>

    @POST("api/messages/{id}/view-once")
    suspend fun markViewOnceOpened(@Path("id") messageId: String): Response<BasicOkResponse>

    @POST("api/messages/delivered")
    suspend fun markDelivered(@Body request: DeliveredRequest): Response<BasicOkResponse>

    @POST("api/messages/read")
    suspend fun markRead(@Body request: ReadRequest): Response<BasicOkResponse>

    @GET("api/search")
    suspend fun searchMessages(@Query("q") query: String): Response<GlobalSearchResponse>

    @Multipart
    @POST("api/media/upload")
    suspend fun uploadMedia(
        @Part file: MultipartBody.Part,
        @Part("kind") kind: RequestBody,
        @Part("chat_id") chatId: RequestBody? = null
    ): Response<MediaUploadResponse>

    // Groups
    @POST("api/groups")
    suspend fun createGroup(@Body request: CreateGroupRequest): Response<StartChatResponse>

    @GET("api/groups/{id}")
    suspend fun getGroupDetail(@Path("id") groupId: String): Response<GroupDetailResponse>

    @PATCH("api/groups/{id}")
    suspend fun updateGroup(
        @Path("id") groupId: String,
        @Body request: UpdateGroupRequest
    ): Response<BasicOkResponse>

    @POST("api/groups/{id}/members")
    suspend fun addGroupMembers(
        @Path("id") groupId: String,
        @Body request: AddGroupMembersRequest
    ): Response<BasicOkResponse>

    @PATCH("api/groups/{id}/members/{memberId}")
    suspend fun updateMemberRole(
        @Path("id") groupId: String,
        @Path("memberId") memberId: String,
        @Body request: UpdateMemberRoleRequest
    ): Response<BasicOkResponse>

    @DELETE("api/groups/{id}/members/{memberId}")
    suspend fun removeGroupMember(
        @Path("id") groupId: String,
        @Path("memberId") memberId: String
    ): Response<BasicOkResponse>

    // Status (Stories)
    @GET("api/statuses")
    suspend fun getStatuses(): Response<StatusFeedResponse>

    @POST("api/statuses")
    suspend fun createStatus(@Body request: CreateStatusRequest): Response<CreateStatusResponse>

    @POST("api/statuses/{id}/view")
    suspend fun markStatusViewed(@Path("id") statusId: String): Response<BasicOkResponse>

    @GET("api/statuses/{id}/viewers")
    suspend fun getStatusViewers(@Path("id") statusId: String): Response<StatusViewersResponse>

    @DELETE("api/statuses/{id}")
    suspend fun deleteStatus(@Path("id") statusId: String): Response<BasicOkResponse>

    // Calls & TURN
    @GET("api/calls/ice-servers")
    suspend fun getIceServers(): Response<IceServersResponse>

    @GET("api/calls")
    suspend fun getCalls(): Response<CallsListResponse>

    @POST("api/calls/start")
    suspend fun startCall(@Body request: StartCallRequest): Response<StartCallResponse>

    @GET("api/calls/{id}/sync")
    suspend fun syncCall(@Path("id") callId: String): Response<com.lnconnect.app.data.api.CallSyncResponse>

    @POST("api/calls/{id}/accept")
    suspend fun acceptCall(@Path("id") callId: String): Response<AcceptCallResponse>

    @POST("api/calls/{id}/reject")
    suspend fun rejectCall(@Path("id") callId: String): Response<BasicOkResponse>

    @POST("api/calls/{id}/end")
    suspend fun endCall(@Path("id") callId: String): Response<BasicOkResponse>

    @POST("api/calls/{id}/signal")
    suspend fun sendCallSignal(
        @Path("id") callId: String,
        @Body request: CallSignalRequest
    ): Response<BasicOkResponse>
}
