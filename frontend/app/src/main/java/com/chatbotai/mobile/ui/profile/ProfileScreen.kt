package com.chatbotai.mobile.ui.profile

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.components.NetbotAvatar
import com.chatbotai.mobile.ui.components.NetbotDivider
import com.chatbotai.mobile.ui.components.NetbotRow
import com.chatbotai.mobile.ui.components.NetbotScreen
import com.chatbotai.mobile.ui.components.NetbotTopBar
import com.chatbotai.mobile.ui.components.SectionLabel
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun ProfileScreen(
    profile: UserProfile,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    NetbotScreen(
        topBar = {
            NetbotTopBar(
                title = "Profile",
                onBack = onBack,
                onAction = onOpenSettings,
                actionIcon = NetbotIcons.SlidersHorizontal,
                actionDescription = "Pengaturan",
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
            NetbotAvatar(
                initials = profile.initials,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 28.dp),
            )

            Text(
                text = profile.name,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 26.dp),
            )

            Text(
                text = profile.email,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )

            Row(
                modifier = Modifier
                    .padding(top = 18.dp)
                    .align(Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = NetbotIcons.User,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Demo student profile",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            SectionLabel(
                text = "My learning",
                modifier = Modifier.padding(top = 40.dp),
            )

            NetbotRow(
                title = "Study focus",
                subtitle = profile.focus,
                icon = NetbotIcons.GraduationCap,
                prominent = true,
                onClick = onEditProfile,
            )

            NetbotDivider()

            SectionLabel(
                text = "My account",
                modifier = Modifier.padding(top = 26.dp),
            )

            NetbotRow(
                title = "Privacy & data",
                subtitle = "Manage your learning conversations",
                icon = NetbotIcons.Shield,
                prominent = true,
                onClick = {
                    Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
                },
            )

            NetbotDivider()

            Spacer(Modifier.weight(1f))

            Text(
                text = "Illustrative details · Not a university record",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp, bottom = 14.dp),
            )
        }

        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
            OutlinedButton(
                onClick = onEditProfile,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ),
            ) {
                Icon(
                    imageVector = NetbotIcons.SquarePen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Edit profile",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}
