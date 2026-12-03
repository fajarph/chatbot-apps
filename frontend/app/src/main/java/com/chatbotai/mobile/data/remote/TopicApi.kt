package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface TopicApi {
    /** `GET /api/topics` — daftar topik RPS (publik, tidak butuh token). */
    @GET("api/topics")
    suspend fun topics(): List<TopicDto>
}

@Serializable
data class TopicDto(
    val id: Long,
    val title: String,
    @SerialName("meeting_number") val meetingNumber: Int? = null,
    @SerialName("sub_cpmk") val subCpmk: String? = null,
)
