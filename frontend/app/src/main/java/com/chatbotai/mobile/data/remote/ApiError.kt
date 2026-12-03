package com.chatbotai.mobile.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException

sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Unauthorized(message: String = "Sesi berakhir. Silakan login kembali.") : ApiError(message)
    class NotFound(message: String = "Data tidak ditemukan.") : ApiError(message)
    class RateLimited(message: String) : ApiError(message)
    class Client(val code: Int, message: String) : ApiError(message)
    class Server(val code: Int, message: String) : ApiError(message)
    class Network(cause: Throwable) :
        ApiError("Tidak dapat terhubung ke server. Periksa koneksi Anda.", cause)

    class Unknown(cause: Throwable? = null) : ApiError("Terjadi kesalahan tak terduga.", cause)
}

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

/**
 * Membungkus panggilan network menjadi [ApiResult] tanpa melempar exception ke ViewModel.
 *
 * Kode gateway (`502`, `503`, `504`) dan kegagalan serialisasi (mis. halaman HTML
 * dari ngrok free) diperlakukan sebagai gangguan sementara, bukan kesalahan token
 * atau kesalahan fatal: sesi tetap tersimpan dan retry bisa berhasil.
 */
suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: HttpException) {
    ApiResult.Failure(
        when (e.code()) {
            401 -> ApiError.Unauthorized()
            404 -> ApiError.NotFound()
            429 -> ApiError.RateLimited(
                e.serverMessage("Terlalu banyak permintaan. Coba lagi nanti.")
            )
            // 502/503/504 sering datang dari ngrok saat tunnel restart.
            in 500..599 -> ApiError.Server(
                e.code(),
                e.serverMessage("Server sedang bermasalah (${e.code()})."),
            )
            // 400/409/413/422 dsb: tampilkan pesan backend yang spesifik
            // (mis. batas upload, format file, email sudah terdaftar).
            in 400..499 -> ApiError.Client(
                e.code(),
                e.serverMessage("Permintaan tidak valid."),
            )
            else -> ApiError.Unknown(e)
        }
    )
} catch (e: IOException) {
    ApiResult.Failure(ApiError.Network(e))
} catch (e: kotlinx.serialization.SerializationException) {
    // Respons bukan JSON yang diharapkan (mis. HTML interstitial ngrok):
    // anggap gangguan koneksi supaya UI menampilkan "coba lagi", bukan error fatal.
    ApiResult.Failure(ApiError.Network(e))
}

/** Membaca `{ "message": "..." }` dari body error; fallback bila tidak tersedia. */
private fun HttpException.serverMessage(fallback: String): String = try {
    val body = response()?.errorBody()?.string().orEmpty()
    if (body.isBlank()) {
        fallback
    } else {
        Json.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull
            ?: fallback
    }
} catch (_: Exception) {
    fallback
}
