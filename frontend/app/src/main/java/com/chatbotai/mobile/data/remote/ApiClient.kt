package com.chatbotai.mobile.data.remote

import com.chatbotai.mobile.BuildConfig
import com.chatbotai.mobile.data.auth.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * ApiClient tunggal untuk seluruh aplikasi.
 * Base URL berasal dari BuildConfig.API_BASE_URL (lihat app/build.gradle.kts).
 */
class ApiClient(
    private val sessionManager: SessionManager,
    baseUrl: String = BuildConfig.API_BASE_URL,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // Backend tidak streaming: Gemini bisa butuh waktu, timeout baca 60 detik.
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(
            AuthInterceptor(
                tokenProvider = { sessionManager.currentToken() },
                onUnauthorized = { scope.launch { sessionManager.clear() } },
            )
        )
        .apply {
            if (BuildConfig.DEBUG) {
                // BASIC hanya mencatat method + URL, bukan header/token.
                addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            }
        }
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
        .client(httpClient)
        .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
        .build()

    val health: HealthApi = retrofit.create(HealthApi::class.java)
    val auth: AuthApi = retrofit.create(AuthApi::class.java)
    val chat: ChatApi = retrofit.create(ChatApi::class.java)
}

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
