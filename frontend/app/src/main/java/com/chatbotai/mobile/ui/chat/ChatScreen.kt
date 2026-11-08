package com.chatbotai.mobile.ui.chat

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chatbotai.mobile.data.model.ChatFailure
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.components.NetbotComposer
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun ChatScreen(
    profile: UserProfile,
    suggestions: List<String>,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMaterials: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var sidebarOpen by rememberSaveable { mutableStateOf(false) }

    // Daftar "Recent" di sidebar berasal dari GET /api/chats, jadi diperbarui
    // setiap kali sidebar dibuka.
    LaunchedEffect(sidebarOpen) {
        if (sidebarOpen) viewModel.refreshSessions()
    }

    val recentStatus: String? = when {
        state.sessions.isNotEmpty() -> null
        state.isLoadingSessions -> "Memuat riwayat..."
        state.historyError != null -> "Riwayat gagal dimuat."
        else -> null
    }

    Box(modifier = modifier.fillMaxSize()) {
        NetbotScreen(
            topBar = {
                NetbotTopBar(
                    title = "NETBOT",
                    brand = true,
                    leadingIcon = NetbotIcons.PanelLeft,
                    leadingDescription = "Buka menu",
                    onLeadingClick = { sidebarOpen = true },
                    onAction = {
                        viewModel.newChat()
                        sidebarOpen = false
                    },
                    actionIcon = NetbotIcons.SquarePen,
                    actionDescription = "Mulai percakapan baru",
                )
            },
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            ) {
                when {
                    state.isOpening -> OpeningState(
                        modifier = Modifier.padding(bottom = 8.dp),
                    )

                    state.isEmpty && !state.isThinking -> ChatWelcome(
                        name = profile.name.substringBefore(" "),
                        suggestions = suggestions,
                        onSuggestionClick = { suggestion -> viewModel.send(suggestion) },
                    )

                    else -> ConversationContent(
                        state = state,
                        onToggleSource = viewModel::toggleSource,
                        onRetry = viewModel::retry,
                        onCopyQuestion = {
                            state.messages.lastOrNull { it.role == MessageRole.User }?.let {
                                clipboard.setText(AnnotatedString(it.text))
                                Toast.makeText(context, "Pertanyaan disalin.", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            Column(
                modifier = Modifier
                    .imePadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            ) {
                NetbotComposer(
                    value = state.draft,
                    onValueChange = viewModel::updateDraft,
                    onSend = { viewModel.send(state.draft) },
                    onStop = viewModel::stopGenerating,
                    isGenerating = state.isThinking,
                )
            }
        }

        ChatSidebar(
            visible = sidebarOpen,
            profile = profile,
            recent = state.sessions,
            onClose = { sidebarOpen = false },
            onNewChat = {
                viewModel.newChat()
                sidebarOpen = false
            },
            onSearch = {
                sidebarOpen = false
                onOpenSearch()
            },
            onHistory = {
                sidebarOpen = false
                onOpenHistory()
            },
            onMaterials = {
                sidebarOpen = false
                onOpenMaterials()
            },
            onSettings = {
                sidebarOpen = false
                onOpenSettings()
            },
            onProfile = {
                sidebarOpen = false
                onOpenProfile()
            },
            onOpenSession = { session ->
                sidebarOpen = false
                viewModel.openSession(session)
            },
            recentStatus = recentStatus,
        )
    }
}

@Composable
private fun ConversationContent(
    state: ChatUiState,
    onToggleSource: () -> Unit,
    onRetry: () -> Unit,
    onCopyQuestion: () -> Unit,
) {
    val listState = rememberLazyListState()
    val lastLength = state.messages.lastOrNull()?.text?.length ?: 0
    val itemCount = state.messages.size + if (state.isThinking) 1 else 0

    LaunchedEffect(itemCount, lastLength) {
        if (itemCount > 0) {
            listState.scrollToItem(itemCount - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "${state.title} · ${state.meta}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(
                count = state.messages.size,
                key = { index -> state.messages[index].id },
            ) { index ->
                val message = state.messages[index]
                val failure = message.failure
                when {
                    failure != null -> ChatErrorCard(
                        failure = failure,
                        onRetry = if (failure is ChatFailure.Unauthorized) null else onRetry,
                        onCopyQuestion = onCopyQuestion,
                    )

                    message.role == MessageRole.User -> UserMessageBubble(message)

                    else -> AssistantMessage(
                        message = message,
                        sourceExpanded = state.sourceExpanded,
                        onToggleSource = onToggleSource,
                    )
                }
            }

            if (state.isThinking) {
                item(key = "thinking") {
                    ThinkingBlock()
                }
            }
        }
    }
}
