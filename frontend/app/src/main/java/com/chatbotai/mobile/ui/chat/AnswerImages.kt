package com.chatbotai.mobile.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.chatbotai.mobile.data.model.ChatImage
import com.chatbotai.mobile.data.remote.resolveApiImageUrl
import com.chatbotai.mobile.ui.components.LocalNetbotImageLoader

/**
 * Gambar asli dari materi yang dikutip, ditampilkan di bawah jawaban AI.
 *
 * Backend mengirim path relatif (`/api/materials/7/images/12`); byte-nya
 * dilindungi token yang sama dengan API, jadi pemuatan memakai ImageLoader
 * bersama (lihat [LocalNetbotImageLoader]). Ketuk gambar untuk memperbesar.
 */
@Composable
fun AnswerImages(
    images: List<ChatImage>,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return

    var opened by remember { mutableStateOf<ChatImage?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        images.forEach { image ->
            AnswerImageCard(
                image = image,
                onClick = { opened = image },
            )
        }
    }

    opened?.let { image ->
        ImagePreviewDialog(image = image, onDismiss = { opened = null })
    }
}

@Composable
private fun AnswerImageCard(
    image: ChatImage,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val model = remember(image.url, context) {
        ImageRequest.Builder(context)
            .data(resolveApiImageUrl(image.url))
            .crossfade(true)
            .build()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column {
            SubcomposeAsyncImage(
                model = model,
                imageLoader = LocalNetbotImageLoader.current ?: context.imageLoader,
                contentDescription = image.caption.ifBlank { "Gambar dari materi" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 260.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(24.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                },
                error = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Gambar tidak dapat dimuat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                },
            )

            if (image.caption.isNotBlank()) {
                Text(
                    text = image.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ImagePreviewDialog(
    image: ChatImage,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val model = remember(image.url, context) {
        ImageRequest.Builder(context)
            .data(resolveApiImageUrl(image.url))
            .crossfade(true)
            .build()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            SubcomposeAsyncImage(
                model = model,
                imageLoader = LocalNetbotImageLoader.current ?: context.imageLoader,
                contentDescription = image.caption.ifBlank { "Gambar dari materi" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
                error = {
                    Text(
                        text = "Gambar tidak dapat dimuat",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                },
            )
        }
    }
}
