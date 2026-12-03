package com.chatbotai.mobile.data.remote

import kotlinx.coroutines.CancellationException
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

/**
 * Pemeriksaan ringan tanpa efek samping, dipakai saat aplikasi kembali ke
 * foreground. `CancellationException` sengaja diteruskan agar pembatalan
 * coroutine (mis. layar ditinggalkan) tidak dianggap "server mati".
 */
suspend fun HealthApi.isReachable(): Boolean = try {
    health().status.equals("ok", ignoreCase = true)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (e: Exception) {
    false
}
