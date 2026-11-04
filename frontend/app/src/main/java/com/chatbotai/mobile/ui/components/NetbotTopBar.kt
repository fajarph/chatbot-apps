package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun NetbotTopBar(
    title: String,
    modifier: Modifier = Modifier,
    brand: Boolean = false,
    onBack: (() -> Unit)? = null,
    leadingIcon: ImageVector? = null,
    leadingDescription: String? = null,
    onLeadingClick: (() -> Unit)? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    actionDescription: String? = null,
) {
    val resolvedLeading = leadingIcon ?: if (onBack != null) NetbotIcons.ArrowLeft else null
    val resolvedLeadingClick = onLeadingClick ?: onBack
    val resolvedLeadingDescription = leadingDescription ?: "Kembali"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Text(
            text = if (brand) title.uppercase() else title,
            style = if (brand) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 64.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (resolvedLeading != null && resolvedLeadingClick != null) {
                IconButton(onClick = resolvedLeadingClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = resolvedLeading,
                        contentDescription = resolvedLeadingDescription,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Box(Modifier.weight(1f))
            if (onAction != null && actionIcon != null) {
                IconButton(onClick = onAction, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = actionDescription,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}
