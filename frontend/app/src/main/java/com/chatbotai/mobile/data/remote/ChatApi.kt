package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ChatApi {
    @POST("api/chats/new")
    suspend fun createSession(): SessionEnvelopeDto

    @POST("api/chat")
    suspend fun send(@Body body: ChatRequestDto): ChatResponseDto

    /** Riwayat sesi milik user, urut `updated_at DESC` (PRD §6.4). */
    @GET("api/chats")
    suspend fun sessions(): SessionsEnvelopeDto

    /** Isi satu sesi, urut `created_at ASC`; `404` bila bukan milik user. */
    @GET("api/chats/{id}")
    suspend fun sessionMessages(@Path("id") sessionId: Long): MessagesEnvelopeDto

    /** Cari pesan milik user. `q` minimal 2 karakter. */
    @GET("api/chats/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): SearchEnvelopeDto

    /** `404` bila sesi tidak ada atau bukan milik user. */
    @DELETE("api/chats/{id}")
    suspend fun deleteSession(@Path("id") sessionId: Long): SimpleMessageDto
}

@Serializable
data class ChatRequestDto(
    @SerialName("session_id") val sessionId: Long,
    val message: String,
    @SerialName("client_message_id") val clientMessageId: String,
    /** Topik RPS yang dipilih; null = tanpa konteks pertemuan. */
    val topicId: Long? = null,
    /** Fokus belajar aktif dari Profil; null = tidak dikirim. */
    val focusCourse: String? = null,
)

@Serializable
data class ChatResponseDto(
    val reply: String,
    val source: String? = null,
    val sessionTitle: String? = null,
    val materialsUsed: List<String>? = null,
    val references: List<ReferenceDto>? = null,
    val images: List<ChatImageDto>? = null,
)

/**
 * Gambar materi yang ikut jawaban. `url` berupa path relatif backend; klien
 * meresolusikannya lewat image loader yang sama dengan avatar.
 */
@Serializable
data class ChatImageDto(
    val id: Long,
    val materialId: Long,
    val url: String,
    val caption: String = "",
    val pageNumber: Int? = null,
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
data class SessionsEnvelopeDto(
    val sessions: List<SessionDto> = emptyList(),
)

@Serializable
data class MessagesEnvelopeDto(
    val messages: List<MessageDto> = emptyList(),
)

@Serializable
data class SimpleMessageDto(
    val message: String? = null,
)

@Serializable
data class SessionDto(
    val id: Long,
    val title: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("last_message") val lastMessage: String? = null,
    @SerialName("last_sender") val lastSender: String? = null,
)

/** `sender` hanya `"user"` atau `"bot"`; sitasi ikut dikirim untuk pesan lama. */
@Serializable
data class MessageDto(
    val id: Long,
    val sender: String,
    val message: String,
    val source: String? = null,
    val references: List<ReferenceDto>? = null,
    val images: List<ChatImageDto>? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class SearchEnvelopeDto(
    val query: String? = null,
    val total: Int = 0,
    val results: List<SearchResultDto> = emptyList(),
)

@Serializable
data class SearchResultDto(
    @SerialName("messageId") val messageId: Long,
    @SerialName("sessionId") val sessionId: Long,
    @SerialName("sessionTitle") val sessionTitle: String? = null,
    val sender: String,
    val snippet: String,
    @SerialName("createdAt") val createdAt: String? = null,
)
