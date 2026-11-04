package com.chatbotai.mobile.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.ui.AppSettings
import com.chatbotai.mobile.ui.components.NetbotDivider
import com.chatbotai.mobile.ui.components.NetbotRow
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.components.SectionLabel
import com.chatbotai.mobile.ui.icons.NetbotIcons
import com.chatbotai.mobile.ui.theme.ThemeMode

private val languageOptions = listOf("English", "Bahasa Indonesia")

@Composable
fun SettingsScreen(
    settings: AppSettings,
    unreadNotifications: Int,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onStudyRemindersChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onLogOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Settings",
                onBack = onBack,
                onAction = {
                    Toast.makeText(context, "Bantuan belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                },
                actionIcon = NetbotIcons.CircleQuestionMark,
                actionDescription = "Bantuan",
            )
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = "Make yourself at home.",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
            )

            SectionLabel(text = "Appearance")

            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeCard(
                    label = "Light",
                    icon = NetbotIcons.Sun,
                    selected = settings.themeMode == ThemeMode.Light,
                    onClick = { onThemeChange(ThemeMode.Light) },
                    modifier = Modifier.weight(1f),
                )
                ThemeCard(
                    label = "Dark",
                    icon = NetbotIcons.Moon,
                    selected = settings.themeMode == ThemeMode.Dark,
                    onClick = { onThemeChange(ThemeMode.Dark) },
                    modifier = Modifier.weight(1f),
                )
                ThemeCard(
                    label = "System",
                    icon = NetbotIcons.Smartphone,
                    selected = settings.themeMode == ThemeMode.System,
                    onClick = { onThemeChange(ThemeMode.System) },
                    modifier = Modifier.weight(1f),
                )
            }

            SectionLabel(
                text = "Your experience",
                modifier = Modifier.padding(top = 30.dp),
            )

            ToggleRow(
                title = "Study reminders",
                description = "A little encouragement to keep going",
                checked = settings.studyReminders,
                onCheckedChange = onStudyRemindersChange,
            )

            NetbotDivider()

            ToggleRow(
                title = "Save chat history",
                description = "Return to your past conversations",
                checked = settings.saveChatHistory,
                onCheckedChange = onSaveHistoryChange,
            )

            NetbotDivider()

            NetbotRow(
                title = "Language",
                onClick = { showLanguageDialog = true },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = settings.language,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = NetbotIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )

            NetbotDivider()

            SectionLabel(
                text = "Account & support",
                modifier = Modifier.padding(top = 26.dp),
            )

            NetbotRow(
                title = "Notifications",
                icon = NetbotIcons.MessageSquare,
                prominent = true,
                onClick = onOpenNotifications,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (unreadNotifications > 0) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(100.dp),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = unreadNotifications.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        Icon(
                            imageVector = NetbotIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )

            NetbotDivider()

            NetbotRow(
                title = "Privacy & data",
                icon = NetbotIcons.Shield,
                prominent = true,
                onClick = {
                    Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                },
            )

            NetbotDivider()

            NetbotRow(
                title = "Help & feedback",
                icon = NetbotIcons.CircleQuestionMark,
                prominent = true,
                onClick = {
                    Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                },
            )

            NetbotDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Log out",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable(onClick = onLogOut),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "NETBOT · v1.0",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Language",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            },
            text = {
                Column {
                    languageOptions.forEach { option ->
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (option == settings.language) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onLanguageChange(option)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(
                        text = "Close",
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            },
        )
    }
}

@Composable
private fun ThemeCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(88.dp)
            .background(
                color = if (selected) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.surface
                },
                shape = RoundedCornerShape(20.dp),
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onBackground
            },
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}
