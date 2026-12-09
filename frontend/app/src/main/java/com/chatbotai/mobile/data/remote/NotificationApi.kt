package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface NotificationApi {
    @GET("api/notifications")
    suspend fun list(@Query("limit") limit: Int = 50): NotificationsEnvelopeDto

    @PATCH("api/notifications/{id}/read")
    suspend fun markRead(@Path("id") id: Long): SimpleMessageDto

    @POST("api/notifications/read-all")
    suspend fun markAllRead(): ReadAllResponseDto
}

@Serializable
data class NotificationsEnvelopeDto(
    val notifications: List<NotificationDto> = emptyList(),
    val unread: Int = 0,
)

@Serializable
data class NotificationDto(
    val id: Long,
    val type: String? = null,
    val title: String,
    val body: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class ReadAllResponseDto(
    val updated: Int = 0,
)

@Serializable
data class ChatStreamEventDto(
    val type: String,
    val text: String? = null,
    val reply: String? = null,
    val source: String? = null,
    val sessionTitle: String? = null,
    val references: List<ReferenceDto>? = null,
    val materialsUsed: List<String>? = null,
    val images: List<ChatImageDto>? = null,
    val statusCode: Int? = null,
    val message: String? = null,
)
