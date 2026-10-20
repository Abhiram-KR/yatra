package com.echo.yatra.network

import com.echo.yatra.model.ApiResponse
import com.echo.yatra.model.SearchRequest
import com.echo.yatra.model.SpotChatRequest
import com.echo.yatra.model.SpotChatResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface SpotApi {

    @POST("search")
    suspend fun search(
        @Header("Authorization") token: String,
        @Body request: SearchRequest
    ): Response<ApiResponse>

    @POST("spot/chat")
    suspend fun spotChat(
        @Header("Authorization") token: String,
        @Body request: SpotChatRequest
    ): Response<SpotChatResponse>

    data class SpotChatSaveRequest(
        val destination: String?,
        val userMessage: String,
        val spotResponse: String
    )

    data class SpotChatSaveResponse(
        val success: Boolean,
        val chatId: String,
        val saved: Boolean
    )

    @POST("spot/chat/save")
    suspend fun spotChatSave(
        @Header("Authorization") token: String,
        @Body request: SpotChatSaveRequest
    ): Response<SpotChatSaveResponse>

    @retrofit2.http.DELETE("spot/chat/{chatId}")
    suspend fun spotChatDelete(
        @Header("Authorization") token: String,
        @retrofit2.http.Path("chatId") chatId: String
    ): Response<ApiResponse>

    data class ChatHistoryItem(
        val chatId: String,
        val userMessage: String,
        val spotResponse: String,
        val destination: String?,
        val createdAt: String?
    )

    data class SpotChatHistoryResponse(
        val success: Boolean,
        val chats: List<ChatHistoryItem>
    )

    @GET("spot/chat/history")
    suspend fun spotChatHistory(
        @Header("Authorization") token: String,
        @retrofit2.http.Query("limit") limit: Int = 50
    ): Response<SpotChatHistoryResponse>

    data class HealthResponse(
        val message: String
    )

    @GET("/")
    suspend fun testConnection(): Response<HealthResponse>

    data class PlaceDetailsResponse(
        val success: Boolean,
        val place: com.google.gson.JsonElement?
    )

    @GET("places/{place_name}")
    suspend fun getPlaceDetails(
        @retrofit2.http.Path("place_name") placeName: String
    ): Response<PlaceDetailsResponse>

    data class PlaceEnrichmentResponse(
        val success: Boolean,
        val enrichment: com.google.gson.JsonElement?
    )

    @GET("places/{place_name}/enrich")
    suspend fun getPlaceEnrichment(
        @retrofit2.http.Path("place_name") placeName: String
    ): Response<PlaceEnrichmentResponse>

    data class AppVersionResponse(
        val latest_version_code: Int,
        val latest_version_name: String,
        val changelog: String,
        val download_url: String,
        val force_update: Boolean
    )

    @GET("api/admin/app-version")
    suspend fun getAppVersion(): Response<AppVersionResponse>
}
