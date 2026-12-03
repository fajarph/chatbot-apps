package com.chatbotai.mobile.ui.chat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.chatbotai.mobile.data.model.RpsTopic
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.components.NetbotComposer
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.icons.NetbotIcons

@OptIn(ExperimentalMaterial3Api::class)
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var sidebarOpen by rememberSaveable { mutableStateOf(false) }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.uploadAttachment(uri)
    }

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
                    title = "SiRPS",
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
                                name = profile.name.substringBefore(" ").ifBlank { "Sobat" },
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
                AttachmentStrip(
                    attachments = state.attachments,
                    isUploading = state.isUploadingAttachment,
                    error = state.attachmentError,
                    onRemove = viewModel::removeAttachment,
                    onDismissError = viewModel::clearAttachmentError,
                )
                NetbotComposer(
                    value = state.draft,
                    onValueChange = viewModel::updateDraft,
                    onSend = { viewModel.send(state.draft) },
                    onStop = viewModel::stopGenerating,
                    isGenerating = state.isThinking,
                    onAttach = { attachmentPicker.launch(ATTACHMENT_MIME_TYPES) },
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
private fun AttachmentStrip(
    attachments: List<ChatAttachment>,
    isUploading: Boolean,
    error: String?,
    onRemove: (Long) -> Unit,
    onDismissError: () -> Unit,
) {
    if (attachments.isEmpty() && !isUploading && error == null) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        error?.let { message ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Tutup",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clickable(onClick = onDismissError)
                        .padding(start = 8.dp),
                )
            }
        }

        if (isUploading || attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isUploading) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Mengunggah…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }

                attachments.forEach { attachment ->
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = NetbotIcons.FileText,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = attachment.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 150.dp)
                                    .padding(horizontal = 6.dp),
                            )
                            Icon(
                                imageVector = NetbotIcons.X,
                                contentDescription = "Hapus lampiran",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onRemove(attachment.id) },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ATTACHMENT_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "image/*",
)

@Composable
private fun TopicChip(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = label != null
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Topik",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = label ?: "Belum dipilih",
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            )
            Text(
                text = if (selected) "Ganti" else "Pilih",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun TopicSheet(
    state: ChatUiState,
    onSelect: (RpsTopic) -> Unit,
    onClear: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.82f)
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = "Pilih topik RPS",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Konteks pertemuan membantu SiRPS mengaitkan jawaban dengan Sub-CPMK.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )

        if (state.selectedTopicId != null) {
            Surface(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clickable(onClick = onClear),
                shape = RoundedCornerShape(100.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "Hapus pilihan topik",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        when {
            state.isLoadingTopics -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }

            state.topicsError != null -> Column(modifier = Modifier.padding(top = 24.dp)) {
                Text(
                    text = state.topicsError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Coba lagi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clickable(onClick = onRetry),
                )
            }

            state.topics.isEmpty() -> Text(
                text = "Belum ada topik RPS yang tersedia.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp),
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.topics, key = { it.id }) { topic ->
                    TopicCard(
                        topic = topic,
                        selected = topic.id == state.selectedTopicId,
                        onClick = { onSelect(topic) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicCard(
    topic: RpsTopic,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "Pertemuan ${topic.meetingNumber ?: '-'}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = NetbotIcons.Check,
                        contentDescription = "Topik dipilih",
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            Text(
                text = topic.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp),
            )

            topic.subCpmk?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(
                    text = subCpmkDescription(sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Buang prefix "Sub-CPMK 7:" agar kartu tidak repetitif. */
private fun subCpmkDescription(value: String): String =
    value.substringAfter(':', value).trim().ifBlank { value }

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
