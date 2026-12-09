package com.chatbotai.mobile.data.remote

import android.content.Context
import coil.ImageLoader
import com.chatbotai.mobile.BuildConfig
import okhttp3.OkHttpClient

/**
 * Satu ImageLoader untuk seluruh aplikasi. Memakai OkHttp milik [ApiClient]
 * sehingga request gambar ikut membawa header `Authorization` dan header
 * bypass ngrok yang sama dengan panggilan API biasa.
 */
fun createImageLoader(context: Context, okHttpClient: OkHttpClient): ImageLoader =
    ImageLoader.Builder(context)
        .okHttpClient(okHttpClient)
        .crossfade(true)
        .build()

/**
 * Backend mengirim path relatif (`/api/auth/avatar/4?v=...`). Coil hanya
 * menerima URL absolut, jadi path diresolusikan terhadap [BuildConfig.API_BASE_URL].
 */
fun resolveApiImageUrl(path: String?): String? {
    if (path.isNullOrBlank()) return null
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    return "${BuildConfig.API_BASE_URL.trimEnd('/')}/${path.trimStart('/')}"
}
