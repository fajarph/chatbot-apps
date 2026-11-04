package com.chatbotai.mobile.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface HealthApi {
    @GET("api/health")
    suspend fun health(): HealthResponse
}

@Serializable
data class HealthResponse(
    val status: String,
    val message: String? = null,
    val timestamp: String? = null,
)
