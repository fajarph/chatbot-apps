package com.chatbotai.mobile.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.ui.components.AuthLinkRow
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTextField
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun ForgotPasswordScreen(
    onBack: () -> Unit,
    onSendResetLink: () -> Unit,
    onContactSupport: () -> Unit,
    onHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var email by rememberSaveable { mutableStateOf("alex.morgan@example.com") }

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Atur ulang kata sandi",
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
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .size(100.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(24.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NetbotIcons.KeyRound,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "Ayo kembalikan akses akunmu.",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Masukkan email akunmu. Kami akan mengirim tautan aman untuk mengatur ulang kata sandi.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(28.dp))
            NetbotTextField(
                label = "Alamat email",
                value = email,
                onValueChange = { email = it },
                placeholder = "alex.morgan@example.com",
                icon = NetbotIcons.Mail,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )

            Spacer(Modifier.height(20.dp))
            NetbotButton(
                text = "Kirim tautan reset",
                onClick = onSendResetLink,
                icon = NetbotIcons.ArrowRight,
                enabled = email.isNotBlank(),
            )

            Text(
                text = "Demi privasimu, kami menampilkan konfirmasi yang sama baik akun itu ada maupun tidak.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 18.dp),
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuthLinkRow(
                leading = "Butuh bantuan? ",
                action = "Hubungi dukungan",
                onClick = onContactSupport,
            )
            Spacer(Modifier.height(10.dp))
            AuthLinkRow(
                leading = "Sudah ingat? ",
                action = "Kembali ke halaman masuk",
                onClick = onBack,
            )
        }
    }
}
