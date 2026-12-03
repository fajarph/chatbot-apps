package com.chatbotai.mobile.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotDivider
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.components.PageHeader
import com.chatbotai.mobile.ui.components.SectionLabel
import com.chatbotai.mobile.ui.icons.NetbotIcons

/**
 * Riwayat chat dari backend (`GET /api/chats`). Baris hanya menampilkan judul +
 * waktu karena kontrak tidak menyertakan preview (PRD §6.4). Hapus sesi memakai
 * dialog konfirmasi dan diproses lewat `ChatViewModel.deleteSession`.
 */
@Composable
fun HistoryScreen(
    sessions: List<ChatSession>,
    isLoading: Boolean,
    errorMessage: String?,
    deletingSessionId: Long?,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSession: (ChatSession) -> Unit,
    onNewChat: () -> Unit,
    onRefresh: () -> Unit,
    onDeleteSession: (ChatSession) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<ChatSession?>(null) }

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Riwayat chat",
                onBack = onBack,
                onAction = onOpenSearch,
                actionIcon = NetbotIcons.Search,
                actionDescription = "Cari percakapan",
            )
        },
        modifier = modifier,
    ) {
        if (errorMessage != null) {
            HistoryErrorBanner(
                message = errorMessage,
                onRetry = onRefresh,
                onDismiss = onDismissError,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }

        when {
            sessions.isEmpty() && isLoading -> LoadingHistory(modifier = Modifier.weight(1f))

            sessions.isEmpty() -> EmptyHistory(modifier = Modifier.weight(1f))

            else -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            ) {
                PageHeader(
                    title = "Jaga benang merahnya.",
                    description = "Pertanyaan, ide, dan momen pencerahanmu.",
                )

                sessions.groupBy { it.group }.forEach { (group, items) ->
                    SectionLabel(
                        text = group,
                        modifier = Modifier.padding(top = 26.dp, bottom = 2.dp),
                    )
                    items.forEach { session ->
                        HistoryRow(
                            session = session,
                            isDeleting = deletingSessionId == session.id,
                            onClick = { onOpenSession(session) },
                            onDelete = { pendingDelete = session },
                        )
                        NetbotDivider()
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            NetbotButton(
                text = if (sessions.isEmpty()) "Mulai chat pertama" else "Mulai chat baru",
                onClick = onNewChat,
                icon = NetbotIcons.Plus,
            )
        }
    }

    pendingDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus percakapan?") },
            text = {
                Text("\u201C${session.title}\u201D dan seluruh pesannya akan dihapus permanen.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteSession(session)
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    session: ChatSession,
    isDeleting: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isDeleting, onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = NetbotIcons.MessageSquare,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
            tint = MaterialTheme.colorScheme.secondary,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = NetbotIcons.Ellipsis,
                            contentDescription = "Hapus percakapan",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val meta = listOf(session.group, session.time)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (session.preview.isNotBlank()) {
                Text(
                    text = session.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun HistoryErrorBanner(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = "Coba lagi",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable(onClick = onRetry),
                )
                Spacer(Modifier.size(20.dp))
                Text(
                    text = "Tutup",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onDismiss),
                )
            }
        }
    }
}

@Composable
private fun LoadingHistory(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = "Memuat riwayat...",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun EmptyHistory(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(100.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = NetbotIcons.MessageSquare,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }

        Text(
            text = "Setiap ide dimulai\ndari pertanyaan.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 36.dp),
        )

        Text(
            text = "Belum ada percakapan. Mulai chat dan alur belajarmu akan muncul di sini.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )

        SectionLabel(
            text = "Bingung mau mulai dari mana?",
            modifier = Modifier.padding(top = 36.dp),
        )

        Text(
            text = "\u201CJelaskan model OSI dengan sederhana.\u201D",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )

        Spacer(Modifier.weight(1f))

        Text(
            text = "Ruang baru. Sepenuhnya milikmu.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}
