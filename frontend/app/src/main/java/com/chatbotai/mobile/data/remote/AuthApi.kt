package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST

interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @GET("api/auth/me")
    suspend fun me(): MeResponse

    @PATCH("api/auth/me")
    suspend fun updateProfile(@Body body: UpdateProfileRequest): MeResponse
}

@Serializable
data class UpdateProfileRequest(
    val name: String,
    val email: String,
)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String,
)

@Serializable
data class AuthUser(
    val id: Long,
    val name: String,
    val email: String,
    val role: String? = null,
)

@Serializable
data class AuthResponse(
    val message: String? = null,
    val token: String,
    val user: AuthUser,
)

@Serializable
data class MeResponse(
    val user: AuthUser,
)

@Serializable
data class ErrorResponse(
    val message: String? = null,
    @SerialName("success") val success: Boolean? = null,
)
