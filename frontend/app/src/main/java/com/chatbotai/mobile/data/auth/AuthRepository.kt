package com.chatbotai.mobile.data.auth

import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.AuthApi
import com.chatbotai.mobile.data.remote.LoginRequest
import com.chatbotai.mobile.data.remote.RegisterRequest
import com.chatbotai.mobile.data.remote.UpdateProfileRequest
import com.chatbotai.mobile.data.remote.apiCall

class AuthRepository(
    private val api: AuthApi,
    private val sessionManager: SessionManager,
) {

    suspend fun login(email: String, password: String): ApiResult<UserSession> = apiCall {
        val response = api.login(LoginRequest(email = email, password = password))
        UserSession(
            token = response.token,
            userId = response.user.id,
            name = response.user.name,
            email = response.user.email,
            role = response.user.role,
        ).also { sessionManager.save(it) }
    }

    suspend fun register(name: String, email: String, password: String): ApiResult<UserSession> =
        apiCall {
            val response = api.register(
                RegisterRequest(name = name, email = email, password = password)
            )
            UserSession(
                token = response.token,
                userId = response.user.id,
                name = response.user.name,
                email = response.user.email,
                role = response.user.role,
            ).also { sessionManager.save(it) }
        }

    /**
     * Memvalidasi token yang tersimpan lewat `GET /api/auth/me`.
     * Token yang sudah ada dipertahankan; kalau backend menolak (401),
     * [AuthInterceptor] yang menghapus sesi.
     */
    suspend fun me(): ApiResult<UserSession> {
        val token = sessionManager.currentToken()
            ?: return ApiResult.Failure(ApiError.Unauthorized())

        return apiCall {
            val response = api.me()
            UserSession(
                token = token,
                userId = response.user.id,
                name = response.user.name,
                email = response.user.email,
                role = response.user.role,
            ).also { sessionManager.save(it) }
        }
    }

    /** `PATCH /api/auth/me` — menyimpan nama/email ke backend dan sesi lokal. */
    suspend fun updateProfile(name: String, email: String): ApiResult<UserSession> {
        val token = sessionManager.currentToken()
            ?: return ApiResult.Failure(ApiError.Unauthorized())

        return apiCall {
            val response = api.updateProfile(UpdateProfileRequest(name, email))
            UserSession(
                token = token,
                userId = response.user.id,
                name = response.user.name,
                email = response.user.email,
                role = response.user.role,
            ).also { sessionManager.save(it) }
        }
    }
}
