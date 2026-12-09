package com.chatbotai.mobile.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatbotai.mobile.data.model.ChatFailure
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.ui.components.AssistantText
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotOrb
import com.chatbotai.mobile.ui.components.SourceDisclosure
import com.chatbotai.mobile.ui.components.TypingDots
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun UserMessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Pesan user rata kanan; sisakan ruang di kiri agar tidak menempel
            // ke avatar/label pesan asisten di atasnya.
            .padding(start = 56.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomEnd = 4.dp,
                bottomStart = 16.dp,
            ),
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    lineHeight = 23.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
    }
}

@Composable
fun AssistantIdentity(
    label: String = "Pengetahuan umum",
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        NetbotOrb(size = 28.dp)
        Text(
            text = "SiRPS",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 8.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
fun AssistantMessage(
    message: ChatMessage,
    sourceExpanded: Boolean,
    onToggleSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        AssistantIdentity()
        AssistantText(
            text = message.text.trim(),
            modifier = Modifier.padding(top = 16.dp),
        )
        if (message.images.isNotEmpty()) {
            AnswerImages(
                images = message.images,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        // `source` null berarti pesan ini dimuat dari riwayat: sitasi tidak
        // disimpan backend (PRD §6.4 poin 5), jadi jangan tampilkan panel kosong.
        if (message.source != null) {
            SourceDisclosure(
                source = message.source,
                references = message.references,
                expanded = sourceExpanded,
                onToggle = onToggleSource,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        ResponseActions(modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
fun ResponseActions(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResponseAction(NetbotIcons.Copy, "Salin jawaban")
        ResponseAction(NetbotIcons.ThumbsUp, "Jawaban membantu")
        ResponseAction(NetbotIcons.ThumbsDown, "Jawaban tidak membantu")
        ResponseAction(NetbotIcons.RotateCcw, "Buat ulang jawaban")
    }
}

@Composable
private fun ResponseAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
) {
    IconButton(onClick = {}, modifier = Modifier.size(24.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(17.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ThinkingBlock(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        AssistantIdentity()
        Row(
            modifier = Modifier.padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypingDots(color = MaterialTheme.colorScheme.primary)
            Text(
                text = "Sedang menelaah pertanyaanmu...",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Text(
            text = "Menyiapkan penjelasan langkah demi langkah.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
fun ChatErrorCard(
    failure: ChatFailure,
    onRetry: (() -> Unit)?,
    onCopyQuestion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: String
    val body: String
    val buttonText: String?
    when (failure) {
        ChatFailure.Offline -> {
            title = "Tidak dapat terhubung"
            body = "Periksa koneksi internetmu, lalu coba lagi."
            buttonText = "Coba lagi"
        }
        ChatFailure.ServerBusy -> {
            title = "AI sedang sibuk"
            body = "Kuota model sedang penuh. Coba lagi beberapa saat."
            buttonText = "Coba lagi"
        }
        ChatFailure.SessionMissing -> {
            title = "Percakapan tidak ditemukan"
            body = "Kami akan membuat percakapan baru saat kamu mencoba lagi."
            buttonText = "Mulai lagi"
        }
        ChatFailure.Unauthorized -> {
            title = "Sesi berakhir"
            body = "Silakan login kembali untuk melanjutkan."
            buttonText = null
        }
        ChatFailure.Cancelled -> {
            title = "Dihentikan"
            body = "Jawaban dihentikan. Kamu bisa melanjutkan kapan saja."
            buttonText = "Lanjutkan"
        }
        is ChatFailure.Other -> {
            title = "Terjadi kesalahan"
            body = failure.detail?.takeIf { it.isNotBlank() } ?: "Coba lagi sebentar lagi."
            buttonText = "Coba lagi"
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = NetbotIcons.WifiOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        lineHeight = 28.5.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp),
            )
            if (onRetry != null && buttonText != null) {
                NetbotButton(
                    text = buttonText,
                    onClick = onRetry,
                    icon = NetbotIcons.RotateCcw,
                    modifier = Modifier.padding(top = 18.dp),
                )
            }
            Text(
                text = "Salin pertanyaanku",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clickable(onClick = onCopyQuestion),
            )
        }
    }
}

@Composable
fun OpeningState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        NetbotOrb(size = 96.dp)
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Membuka ruangmu...",
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Menyiapkan semuanya untuk sudut pandang baru.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        TypingDots(color = MaterialTheme.colorScheme.primary, dotSize = 5)
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            repeat(2) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
