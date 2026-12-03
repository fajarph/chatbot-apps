package com.chatbotai.mobile.ui.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.components.NetbotAvatar
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTextField
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.icons.NetbotIcons

private val focusOptions = listOf(
    "Jaringan komputer",
    "Keamanan siber",
    "Komputasi awan",
    "Sains data",
)

@Composable
fun EditProfileScreen(
    profile: UserProfile,
    isSaving: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSave: (name: String, email: String, focus: String) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var email by rememberSaveable { mutableStateOf(profile.email) }
    var focus by rememberSaveable { mutableStateOf(profile.focus) }
    var showFocusDialog by rememberSaveable { mutableStateOf(false) }

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Edit profil",
                onBack = onBack,
                onAction = onBack,
                actionIcon = NetbotIcons.X,
                actionDescription = "Tutup",
            )
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp),
        ) {
            NetbotAvatar(
                initials = profile.initials,
                size = 88.dp,
                textSize = 28.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 20.dp),
            )

            Text(
                text = "Ganti foto",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable {
                        Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                    }
                    .padding(top = 12.dp, bottom = 20.dp),
            )

            NetbotTextField(
                label = "Nama lengkap",
                value = name,
                onValueChange = { name = it },
                placeholder = "Alex Morgan",
                icon = NetbotIcons.User,
            )

            Spacer(Modifier.height(18.dp))

            NetbotTextField(
                label = "Alamat email",
                value = email,
                onValueChange = { email = it },
                placeholder = "alex.morgan@example.com",
                icon = NetbotIcons.Mail,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Fokus belajar",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .clickable { showFocusDialog = true }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = focus,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = NetbotIcons.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.padding(top = 22.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = NetbotIcons.Lock,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Profilmu mempersonalisasi pengalamanmu. Ini tidak memverifikasi status mahasiswa.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            NetbotButton(
                text = if (isSaving) "Menyimpan…" else "Simpan perubahan",
                onClick = {
                    onClearError()
                    onSave(name.trim(), email.trim(), focus)
                },
                enabled = !isSaving && name.isNotBlank() && email.isNotBlank(),
            )
            TextButton(
                onClick = onBack,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = "Batal",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showFocusDialog) {
        AlertDialog(
            onDismissRequest = { showFocusDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Fokus belajar",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            },
            text = {
                Column {
                    focusOptions.forEach { option ->
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (option == focus) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focus = option
                                    showFocusDialog = false
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFocusDialog = false }) {
                    Text(
                        text = "Tutup",
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            },
        )
    }
}
