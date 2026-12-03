package com.chatbotai.mobile.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Menambahkan header Authorization dan meneruskan 401 ke [onUnauthorized].
 * Notifikasi 401 dijaga sekali per siklus agar tidak terjadi loop redirect.
 *
 * Sesi HANYA dihapus ketika backend sendiri menjawab 401. Selama backend/ngrok
 * restart, respons yang datang adalah `502`/`503` (bad gateway ngrok),
 * `IOException`, atau interstitial HTML — token tidak boleh ikut hilang, karena
 * pengguna hanya perlu menekan retry.
 */
class AuthInterceptor(
    private val tokenProvider: () -> String?,
    private val onUnauthorized: () -> Unit,
) : Interceptor {

    private val unauthorizedNotified = AtomicBoolean(false)

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val request = chain.request().newBuilder()
            .header("Accept", "application/json")
            .apply { if (!token.isNullOrBlank()) header("Authorization", "Bearer $token") }
            .build()

        val response = chain.proceed(request)
        when {
            // Token yang dikirim harus ada, dan 401 harus berasal dari backend kita
            // (bukan halaman gateway ngrok yang ikut membalas 401).
            response.code == 401 && !token.isNullOrBlank() && !response.isGatewayHtml() -> {
                if (unauthorizedNotified.compareAndSet(false, true)) onUnauthorized()
            }

            response.isSuccessful -> unauthorizedNotified.set(false)
        }
        return response
    }

    /** Interstitial ngrok dan halaman error gateway tidak boleh mencabut sesi. */
    private fun Response.isGatewayHtml(): Boolean {
        val type = body?.contentType()?.toString().orEmpty()
        if (type.contains("html", ignoreCase = true)) return true
        // OkHttp 4.12+ memparse header ke okhttp3.Headers dengan nama case-insensitive.
        val contentType = header("Content-Type").orEmpty()
        val servedByNgrok = header("Server")?.contains("ngrok", ignoreCase = true) == true
        return servedByNgrok && contentType.contains("html", ignoreCase = true)
    }
}
