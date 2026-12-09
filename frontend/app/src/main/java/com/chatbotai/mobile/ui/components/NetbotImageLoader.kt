package com.chatbotai.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.request.ImageRequest
import com.chatbotai.mobile.data.remote.resolveApiImageUrl

/**
 * ImageLoader bersama dari [com.chatbotai.mobile.AppContainer]; disediakan di
 * MainActivity. Null berarti pakai singleton Coil (mis. di Preview).
 */
val LocalNetbotImageLoader = staticCompositionLocalOf<ImageLoader?> { null }

/** ImageRequest untuk path avatar relatif dari backend; null bila tidak ada foto. */
@Composable
fun rememberApiImageRequest(url: String?): ImageRequest? {
    val context = LocalContext.current
    return remember(url, context) {
        resolveApiImageUrl(url)?.let { resolved ->
            ImageRequest.Builder(context)
                .data(resolved)
                .crossfade(true)
                .build()
        }
    }
}
