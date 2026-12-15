package com.lnconnect.app.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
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

    @POST("api/messages/delivered")
    suspend fun markDelivered(@Body request: DeliveredRequest): Response<BasicOkResponse>

    @POST("api/messages/read")
    suspend fun markRead(@Body request: ReadRequest): Response<BasicOkResponse>

    @GET("api/search")
    suspend fun searchMessages(@Query("q") query: String): Response<GlobalSearchResponse>
}
