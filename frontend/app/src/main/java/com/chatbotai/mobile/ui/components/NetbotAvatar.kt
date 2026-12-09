package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader

@Composable
fun NetbotAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 90.dp,
    textSize: TextUnit = 30.sp,
    avatarUrl: String? = null,
    contentDescription: String? = "Foto profil",
) {
    val request = rememberApiImageRequest(avatarUrl)
    val imageLoader = LocalNetbotImageLoader.current ?: LocalContext.current.imageLoader

    Box(
        modifier = modifier
            .size(size)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Inisial tetap di bawah gambar: sekaligus placeholder saat memuat
        // dan fallback saat foto gagal dimuat.
        Text(
            text = initials,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = textSize,
                lineHeight = textSize,
            ),
            color = MaterialTheme.colorScheme.secondary,
        )

        if (request != null) {
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape),
            )
        }
    }
}
