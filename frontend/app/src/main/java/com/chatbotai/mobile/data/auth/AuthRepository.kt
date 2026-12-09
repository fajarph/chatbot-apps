package com.chatbotai.mobile.data.auth

import android.content.ContentResolver
import android.net.Uri
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.AuthApi
import com.chatbotai.mobile.data.remote.AuthUser
import com.chatbotai.mobile.data.remote.LoginRequest
import com.chatbotai.mobile.data.remote.RegisterRequest
import com.chatbotai.mobile.data.remote.UpdateProfileRequest
import com.chatbotai.mobile.data.remote.apiCall
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class AuthRepository(
    private val api: AuthApi,
    private val sessionManager: SessionManager,
    private val contentResolver: ContentResolver,
) {

    suspend fun login(email: String, password: String): ApiResult<UserSession> = apiCall {
        val response = api.login(LoginRequest(email = email, password = password))
        response.user.toSession(response.token).also { sessionManager.save(it) }
    }

    suspend fun register(name: String, email: String, password: String): ApiResult<UserSession> =
        apiCall {
            val response = api.register(
                RegisterRequest(name = name, email = email, password = password)
            )
            response.user.toSession(response.token).also { sessionManager.save(it) }
        }

    /**
     * Memvalidasi token yang tersimpan lewat `GET /api/auth/me`.
     * Token yang sudah ada dipertahankan; kalau backend menolak (401),
     * [com.chatbotai.mobile.data.remote.AuthInterceptor] yang menghapus sesi.
     */
    suspend fun me(): ApiResult<UserSession> {
        val token = sessionManager.currentToken()
            ?: return ApiResult.Failure(ApiError.Unauthorized())

        return apiCall {
            api.me().user.toSession(token).also { sessionManager.save(it) }
        }
    }

    /**
     * `PATCH /api/auth/me` — partial update. Field null tidak ikut dikirim,
     * jadi pemanggil hanya mengisi yang berubah.
     */
    suspend fun updateProfile(
        name: String? = null,
        email: String? = null,
        focusCourse: String? = null,
        focusRpsDocumentId: Long? = null,
    ): ApiResult<UserSession> = patchMe(
        UpdateProfileRequest(
            name = name,
            email = email,
            focusCourse = focusCourse,
            focusRpsDocumentId = focusRpsDocumentId,
        )
    )

    /** Menetapkan mata kuliah fokus beserta dokumen RPS yang dipakai chatbot. */
    suspend fun updateStudyFocus(
        focusCourse: String,
        focusRpsDocumentId: Long,
    ): ApiResult<UserSession> = patchMe(
        UpdateProfileRequest(
            focusCourse = focusCourse,
            focusRpsDocumentId = focusRpsDocumentId,
        )
    )

    /**
     * `POST /api/auth/me/avatar` (multipart `file`). Mengembalikan path avatar
     * baru (`/api/auth/avatar/{id}?v=...`) untuk ditampilkan lewat Coil.
     */
    suspend fun uploadAvatar(uri: Uri): ApiResult<String?> {
        val mimeType = contentResolver.getType(uri)?.lowercase().orEmpty()
        val extension = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        } ?: return ApiResult.Failure(ApiError.Client(400, "Foto tidak bisa dibaca."))

        if (bytes.isEmpty()) {
            return ApiResult.Failure(ApiError.Client(400, "Foto kosong."))
        }
        if (bytes.size > MAX_AVATAR_SIZE_BYTES) {
            return ApiResult.Failure(ApiError.Client(413, "Ukuran foto maksimal 2 MB."))
        }

        val mediaType = (mimeType.takeIf { it in SUPPORTED_AVATAR_TYPES } ?: "image/jpeg")
            .toMediaType()
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = "avatar.$extension",
            body = bytes.toRequestBody(mediaType),
        )

        return apiCall { api.uploadAvatar(part).avatarUrl }
    }

    /** `DELETE /api/auth/me/avatar` — kembali ke avatar inisial. */
    suspend fun deleteAvatar(): ApiResult<Unit> {
        if (sessionManager.currentToken() == null) {
            return ApiResult.Failure(ApiError.Unauthorized())
        }

        return apiCall {
            api.deleteAvatar()
            sessionManager.session.value?.let { sessionManager.save(it.copy(avatarUrl = null)) }
            Unit
        }
    }

    private suspend fun patchMe(body: UpdateProfileRequest): ApiResult<UserSession> {
        val token = sessionManager.currentToken()
            ?: return ApiResult.Failure(ApiError.Unauthorized())

        return apiCall {
            api.updateProfile(body).user.toSession(token).also { sessionManager.save(it) }
        }
    }

    private fun AuthUser.toSession(token: String): UserSession = UserSession(
        token = token,
        userId = id,
        name = name,
        email = email,
        role = role,
        focusCourse = focusCourse,
        focusRpsDocumentId = focusRpsDocumentId,
        avatarUrl = avatarUrl,
    )

    companion object {
        private const val MAX_AVATAR_SIZE_BYTES = 2 * 1024 * 1024
        private val SUPPORTED_AVATAR_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }
}
