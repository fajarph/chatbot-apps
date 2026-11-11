package com.chatbotai.mobile.ui.chat

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

    // Layar pembuka ("Opening your space...") tampil lebih dulu setiap sesi lama
    // dibuka. ChatViewModel menahan `isOpening` sedikit lebih lama, jadi animasinya
    // sempat berjalan utuh sebelum isi percakapan di-fade masuk.
    val surface = when {
        state.isOpening -> ChatSurface.Opening
        state.isEmpty && !state.isThinking -> ChatSurface.Welcome
        else -> ChatSurface.Conversation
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
            // Kegagalan membuka sesi lama terjadi setelah pengguna dipindah ke Chat,
            // jadi pesannya ditampilkan di sini (bukan hanya di layar riwayat).
            val notice = state.historyError?.takeIf { state.messages.isEmpty() && !state.isOpening }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            ) {
                if (notice != null) {
                    ChatNotice(
                        text = notice,
                        onDismiss = viewModel::clearHistoryError,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = surface,
                        transitionSpec = {
                            // Fade-through: permukaan lama memudar lebih dulu, permukaan
                            // baru baru muncul sesudahnya (delay = FADE_OUT_MS). Dengan
                            // begitu tidak ada dua layar yang tampak bersamaan
                            // (sebelumnya fade in/out serentak -> "double exposure").
                            fadeIn(
                                animationSpec = tween(
                                    durationMillis = FADE_IN_MS,
                                    delayMillis = FADE_OUT_MS,
                                ),
                            ) togetherWith fadeOut(
                                animationSpec = tween(durationMillis = FADE_OUT_MS),
                            )
                        },
                        label = "chat-surface",
                        modifier = Modifier.fillMaxSize(),
                    ) { target ->
                        when (target) {
                            ChatSurface.Opening -> OpeningState(
                                modifier = Modifier.padding(bottom = 8.dp),
                            )

                            ChatSurface.Welcome -> ChatWelcome(
                                name = profile.name.substringBefore(" "),
                                suggestions = suggestions,
                                onSuggestionClick = { suggestion -> viewModel.send(suggestion) },
                            )

                            ChatSurface.Conversation -> ConversationContent(
                                state = state,
                                onToggleSource = viewModel::toggleSource,
                                onRetry = viewModel::retry,
                                onCopyQuestion = {
                                    state.messages.lastOrNull { it.role == MessageRole.User }?.let {
                                        clipboard.setText(AnnotatedString(it.text))
                                        Toast.makeText(
                                            context,
                                            "Pertanyaan disalin.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            )
                        }
                    }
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
private fun ChatNotice(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Tutup",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun ConversationContent(
    state: ChatUiState,
    onToggleSource: () -> Unit,
    onRetry: () -> Unit,
    onCopyQuestion: () -> Unit,
) {
    // Kunci pada sesi: saat membuka percakapan lama, daftar langsung dibuat pada
    // pesan terakhir sehingga tidak ada lompatan dari atas ke bawah. `Saver` bawaan
    // menjaga posisi scroll saat rotasi (perilaku `rememberLazyListState`).
    val listState = rememberSaveable(state.sessionId, saver = LazyListState.Saver) {
        LazyListState(firstVisibleItemIndex = state.messages.lastIndex.coerceAtLeast(0))
    }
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

/** Isi layar chat; pergantiannya memakai fade agar tidak terasa "patah". */
private enum class ChatSurface { Opening, Welcome, Conversation }

// Fade-through: total ~310ms (110 keluar + 200 masuk) supaya tetap terasa gesit.
private const val FADE_IN_MS = 200
private const val FADE_OUT_MS = 110
