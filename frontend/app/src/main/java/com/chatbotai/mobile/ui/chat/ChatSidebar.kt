package com.chatbotai.mobile.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.components.NetbotAvatar
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.SectionLabel
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun ChatSidebar(
    visible: Boolean,
    profile: UserProfile,
    recent: List<ChatSession>,
    onClose: () -> Unit,
    onNewChat: () -> Unit,
    onSearch: () -> Unit,
    onHistory: () -> Unit,
    onMaterials: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    onOpenSession: (ChatSession) -> Unit,
    modifier: Modifier = Modifier,
    recentStatus: String? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Scrim memakai durasi yang sama dengan panel: kalau lebih lambat, lapisan
        // gelap masih tersisa sesudah panel hilang (dan sebaliknya saat muncul).
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(durationMillis = PANEL_ENTER_MS)),
            exit = fadeOut(animationSpec = tween(durationMillis = PANEL_EXIT_MS)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            )
        }

        // Panel hanya di-slide, tanpa fade: kalau ikut memudar, isi chat di
        // belakangnya menembus panel selama animasi. Scrim tetap memakai fade.
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = PANEL_ENTER_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { -it },
            ),
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = PANEL_EXIT_MS, easing = FastOutSlowInEasing),
                targetOffsetX = { -it },
            ),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .fillMaxHeight(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SiRPS",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = NetbotIcons.X,
                                contentDescription = "Tutup menu",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    NetbotButton(
                        text = "Chat Baru",
                        onClick = onNewChat,
                        icon = NetbotIcons.Plus,
                        modifier = Modifier.padding(top = 12.dp),
                    )

                    SidebarRow(
                        icon = NetbotIcons.Search,
                        text = "Cari percakapan",
                        muted = true,
                        onClick = onSearch,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                    SidebarRow(
                        icon = NetbotIcons.ClockArrowDown,
                        text = "Riwayat chat",
                        onClick = onHistory,
                    )
                    SidebarRow(
                        icon = NetbotIcons.BookOpen,
                        text = "Materi kuliah",
                        onClick = onMaterials,
                    )

                    SectionLabel(
                        text = "Terbaru",
                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
                    )

                    recent.take(3).forEach { session ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSession(session) }
                                .padding(vertical = 9.dp),
                        ) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (session.preview.isNotBlank()) {
                                Text(
                                    text = session.preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }

                    if (recentStatus != null) {
                        Text(
                            text = recentStatus,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    SidebarRow(
                        icon = NetbotIcons.SlidersHorizontal,
                        text = "Pengaturan",
                        onClick = onSettings,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onProfile)
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetbotAvatar(
                            initials = profile.initials,
                            avatarUrl = profile.avatarUrl,
                            size = 32.dp,
                            textSize = 12.sp,
                        )
                        Column(modifier = Modifier.padding(start = 14.dp)) {
                            Text(
                                text = profile.name.ifBlank { "Pengguna SiRPS" },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Mahasiswa",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = "SiRPS · Ruang untuk memahami.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (muted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onBackground
            },
        )
    }
}

// Durasi eksplisit agar irama panel konsisten dengan transisi layar chat
// (sebelumnya memakai spring default yang terasa "ngebut").
private const val PANEL_ENTER_MS = 240
private const val PANEL_EXIT_MS = 180
