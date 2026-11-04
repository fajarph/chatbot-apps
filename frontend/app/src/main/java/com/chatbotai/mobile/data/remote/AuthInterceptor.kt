package com.chatbotai.mobile.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Menambahkan header Authorization dan meneruskan 401 ke [onUnauthorized].
 * Notifikasi 401 dijaga sekali per siklus agar tidak terjadi loop redirect.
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
            response.code == 401 -> {
                if (unauthorizedNotified.compareAndSet(false, true)) onUnauthorized()
            }

            response.isSuccessful -> unauthorizedNotified.set(false)
        }
        return response
    }
}
