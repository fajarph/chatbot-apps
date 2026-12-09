package com.chatbotai.mobile.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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

@Composable
fun EditProfileScreen(
    profile: UserProfile,
    isSaving: Boolean,
    isUploadingAvatar: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSave: (name: String, email: String, focus: String) -> Unit,
    onPickAvatar: (Uri) -> Unit,
    onOpenStudyFocus: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var email by rememberSaveable { mutableStateOf(profile.email) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) onPickAvatar(uri) }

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
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                NetbotAvatar(
                    initials = profile.initials,
                    avatarUrl = profile.avatarUrl,
                    size = 88.dp,
                    textSize = 28.sp,
                )
                if (isUploadingAvatar) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }

            Text(
                text = if (isUploadingAvatar) "Mengunggah foto…" else "Ganti foto",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(enabled = !isUploadingAvatar) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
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
                    .clickable(onClick = onOpenStudyFocus)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = profile.focus.ifBlank { "Belum dipilih" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = NetbotIcons.ChevronRight,
                    contentDescription = "Atur fokus belajar",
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
                    onSave(name.trim(), email.trim(), profile.focus)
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
}
