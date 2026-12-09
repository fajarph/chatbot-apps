package com.chatbotai.mobile.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface CourseApi {
    /** Mata kuliah yang punya dokumen RPS dan bisa dijadikan fokus belajar. */
    @GET("api/courses")
    suspend fun courses(): CoursesEnvelopeDto
}

@Serializable
data class CoursesEnvelopeDto(
    val courses: List<CourseDto> = emptyList(),
)

@Serializable
data class CourseDto(
    val id: Long,
    val name: String,
    val code: String? = null,
    val sks: Int? = null,
    val semester: Int? = null,
    val meetings: Int? = null,
    val isAvailable: Boolean = true,
)
