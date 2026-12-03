package com.chatbotai.mobile.ui.auth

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.ui.components.AuthLinkRow
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTextField
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun RegisterScreen(
    onBack: () -> Unit,
    onCreateAccount: (String, String, String) -> Unit,
    onLogIn: () -> Unit,
    onHelp: () -> Unit,
    modifier: Modifier = Modifier,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var agreed by rememberSaveable { mutableStateOf(true) }

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Buat akun",
                onBack = onBack,
                onAction = onHelp,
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
                .imePadding()
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Babak berikutnya dimulai di sini.",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Ruang untuk rasa ingin tahu, dirancang untukmu.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(24.dp))
            NetbotTextField(
                label = "Nama lengkap",
                value = name,
                onValueChange = { name = it },
                placeholder = "Alex Morgan",
                icon = NetbotIcons.User,
            )
            Spacer(Modifier.height(16.dp))
            NetbotTextField(
                label = "Alamat email",
                value = email,
                onValueChange = { email = it },
                placeholder = "alex.morgan@example.com",
                icon = NetbotIcons.Mail,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Spacer(Modifier.height(16.dp))
            NetbotTextField(
                label = "Kata sandi",
                value = password,
                onValueChange = { password = it },
                placeholder = "Buat kata sandi yang kuat",
                icon = if (passwordVisible) NetbotIcons.Eye else NetbotIcons.EyeOff,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                onTrailingAction = { passwordVisible = !passwordVisible },
                trailingActionDescription = if (passwordVisible) {
                    "Sembunyikan password"
                } else {
                    "Tampilkan password"
                },
            )
            Text(
                text = "Gunakan minimal 8 karakter, termasuk angka.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { agreed = !agreed }
                    .padding(top = 20.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp)
                        .background(
                            color = if (agreed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            shape = RoundedCornerShape(4.dp),
                        )
                        .border(
                            width = 1.dp,
                            color = if (agreed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            shape = RoundedCornerShape(4.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (agreed) {
                        Icon(
                            imageVector = NetbotIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Text(
                    text = "Saya setuju dengan Ketentuan Layanan dan Kebijakan Privasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(24.dp))
            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            NetbotButton(
                text = if (isSubmitting) "Memproses..." else "Buat akun",
                onClick = { onCreateAccount(name, email, password) },
                icon = NetbotIcons.ArrowRight,
                enabled = name.isNotBlank() && email.isNotBlank() &&
                    password.isNotBlank() && agreed && !isSubmitting,
            )

            Text(
                text = "Perjalanan belajarmu tetap milikmu.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
            )
        }

        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            AuthLinkRow(
                leading = "Sudah punya akun? ",
                action = "Masuk",
                onClick = onLogIn,
            )
        }
    }
}
