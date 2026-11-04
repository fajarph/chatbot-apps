package com.chatbotai.mobile.data.remote

import retrofit2.HttpException
import java.io.IOException

sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Unauthorized(message: String = "Sesi berakhir. Silakan login kembali.") : ApiError(message)
    class NotFound(message: String = "Data tidak ditemukan.") : ApiError(message)
    class RateLimited(message: String) : ApiError(message)
    class Server(val code: Int, message: String) : ApiError(message)
    class Network(cause: Throwable) :
        ApiError("Tidak dapat terhubung ke server. Periksa koneksi Anda.", cause)

    class Unknown(cause: Throwable? = null) : ApiError("Terjadi kesalahan tak terduga.", cause)
}

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

/** Membungkus panggilan network menjadi [ApiResult] tanpa melempar exception ke ViewModel. */
suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: HttpException) {
    ApiResult.Failure(
        when (e.code()) {
            401 -> ApiError.Unauthorized()
            404 -> ApiError.NotFound()
            429 -> ApiError.RateLimited("Terlalu banyak permintaan. Coba lagi nanti.")
            in 500..599 -> ApiError.Server(e.code(), "Server sedang bermasalah (${e.code()}).")
            else -> ApiError.Unknown(e)
        }
    )
} catch (e: IOException) {
    ApiResult.Failure(ApiError.Network(e))
}
