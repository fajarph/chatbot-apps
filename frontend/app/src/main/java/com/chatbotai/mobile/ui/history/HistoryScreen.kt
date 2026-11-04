package com.chatbotai.mobile.ui.history

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.data.model.Conversation
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotDivider
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.components.PageHeader
import com.chatbotai.mobile.ui.components.SectionLabel
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun HistoryScreen(
    conversations: List<Conversation>,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Chat History",
                onBack = onBack,
                onAction = onOpenSearch,
                actionIcon = NetbotIcons.Search,
                actionDescription = "Cari percakapan",
            )
        },
        modifier = modifier,
    ) {
        if (conversations.isEmpty()) {
            EmptyHistory(
                onNewChat = onNewChat,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            ) {
                PageHeader(
                    title = "Keep the thread.",
                    description = "Your questions, ideas and lightbulb moments.",
                )

                val groups = conversations.groupBy { it.group }
                groups.forEach { (group, items) ->
                    SectionLabel(
                        text = group,
                        modifier = Modifier.padding(top = 26.dp, bottom = 2.dp),
                    )
                    items.forEach { conversation ->
                        HistoryRow(
                            conversation = conversation,
                            onClick = { onOpenConversation(conversation) },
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
                text = if (conversations.isEmpty()) "Start your first chat" else "Start a new chat",
                onClick = onNewChat,
                icon = NetbotIcons.Plus,
            )
        }
    }
}

@Composable
private fun HistoryRow(
    conversation: Conversation,
    onClick: () -> Unit,
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
                    text = conversation.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = NetbotIcons.Ellipsis,
                        contentDescription = "Opsi percakapan",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = conversation.preview,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = conversation.time,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun EmptyHistory(
    onNewChat: () -> Unit,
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
            text = "Every idea starts\nwith a question.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 36.dp),
        )

        Text(
            text = "No conversations yet. Start a chat and your learning threads will appear here.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )

        SectionLabel(
            text = "Not sure where to start?",
            modifier = Modifier.padding(top = 36.dp),
        )

        Text(
            text = "\u201CExplain the OSI model simply.\u201D",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )

        Spacer(Modifier.weight(1f))

        Text(
            text = "A fresh space. All yours.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}
