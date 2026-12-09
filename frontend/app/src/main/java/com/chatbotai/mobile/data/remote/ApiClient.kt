package com.chatbotai.mobile.data.remote

import com.chatbotai.mobile.BuildConfig
import com.chatbotai.mobile.data.auth.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // Backend tidak streaming: Gemini bisa butuh waktu, timeout baca 60 detik.
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        // Backend/ngrok yang baru restart biasanya menolak koneksi lama untuk
        // sesaat; satu kali retry oleh OkHttp menyelamatkan request pertama.
        .retryOnConnectionFailure(true)
        // Soket yang dibuat saat tunnel masih hidup sudah mati ketika ngrok
        // restart. Idle pool pendek memaksa koneksi baru, bukan memakai ulang
        // koneksi basi yang menyebabkan "unexpected end of stream".
        .connectionPool(ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_SECONDS, TimeUnit.SECONDS))
        // Ngrok free menampilkan halaman peringatan HTML pada request pertama
        // setelah tunnel restart; header ini memaksa langsung meneruskan ke
        // backend sehingga respons tetap JSON.
        .addInterceptor(NgrokBypassInterceptor())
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
    val topics: TopicApi = retrofit.create(TopicApi::class.java)
    val materials: MaterialApi = retrofit.create(MaterialApi::class.java)
    val notifications: NotificationApi = retrofit.create(NotificationApi::class.java)
    val courses: CourseApi = retrofit.create(CourseApi::class.java)

    /**
     * OkHttp yang sama dengan API (Authorization + bypass ngrok). Dipakai Coil
     * agar `GET api/auth/avatar/{userId}` ikut terautentikasi.
     */
    val imageHttpClient: OkHttpClient
        get() = httpClient

    /**
     * Membuka koneksi SSE ke `POST /api/chat/stream`. Pemanggil wajib menutup
     * [okhttp3.Response] dan membaca body di dispatcher IO.
     */
    fun openChatStream(bodyJson: String): okhttp3.Response {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/chat/stream")
            .header("Authorization", "Bearer ${sessionManager.currentToken().orEmpty()}")
            .header(NgrokBypassInterceptor.NGROK_BYPASS_HEADER, "true")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return httpClient.newCall(request).execute()
    }

    companion object {
        /** Pool idle sengaja pendek: tunnel/backend bisa restart kapan saja. */
        private const val MAX_IDLE_CONNECTIONS = 5
        private const val KEEP_ALIVE_SECONDS = 30L
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}

/**
 * Melewati interstitial "You are about to visit" milik ngrok free.
 * Header dikirim ke semua host; backend mengabaikan header yang tidak dikenal.
 */
class NgrokBypassInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request().newBuilder()
            .header(NGROK_BYPASS_HEADER, "true")
            .build()
        return chain.proceed(request)
    }

    companion object {
        const val NGROK_BYPASS_HEADER = "ngrok-skip-browser-warning"
    }
}

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
