package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface ChatApi {
    @POST("api/chats/new")
    suspend fun createSession(): SessionEnvelopeDto

    @POST("api/chat")
    suspend fun send(@Body body: ChatRequestDto): ChatResponseDto
}

@Serializable
data class ChatRequestDto(
    @SerialName("session_id") val sessionId: Long,
    val message: String,
    @SerialName("client_message_id") val clientMessageId: String,
)

@Serializable
data class ChatResponseDto(
    val reply: String,
    val source: String? = null,
    val sessionTitle: String? = null,
    val materialsUsed: List<String>? = null,
    val references: List<ReferenceDto>? = null,
)

@Serializable
data class ReferenceDto(
    val materialTitle: String? = null,
    val displayLabel: String? = null,
    val slideNumbers: List<Int>? = null,
)

@Serializable
data class SessionEnvelopeDto(
    val session: SessionDto,
)

@Serializable
data class SessionDto(
    val id: Long,
    val title: String? = null,
)
