package com.chatbotai.mobile.ui.splash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatbotai.mobile.ui.components.NetbotButton
import com.chatbotai.mobile.ui.components.NetbotOrb
import com.chatbotai.mobile.ui.components.NetbotScreen

/**
 * Splash tidak lagi melakukan navigasi sendiri: [com.chatbotai.mobile.ui.NetbotApp]
 * yang memeriksa token dan menentukan layar berikutnya. Saat pemeriksaan gagal
 * karena jaringan, [showRetry] menampilkan tombol coba lagi tanpa menghapus token.
 */
@Composable
fun SplashScreen(
    modifier: Modifier = Modifier,
    showRetry: Boolean = false,
    onRetry: () -> Unit = {},
) {
    NetbotScreen(topBar = {}, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            NetbotOrb(size = 150.dp)
            Spacer(Modifier.height(48.dp))
            Text(
                text = "NETBOT",
                style = MaterialTheme.typography.displaySmall,
                letterSpacing = 9.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "A little clarity. A lot of possibility.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (showRetry) {
                Spacer(Modifier.height(32.dp))
                Text(
                    text = "Tidak dapat menghubungi server. Periksa koneksi Anda.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                NetbotButton(
                    text = "Coba lagi",
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Text(
            text = "YOUR AI CAMPUS LEARNING ASSISTANT",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 40.dp),
        )
    }
}
