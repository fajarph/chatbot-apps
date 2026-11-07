package com.chatbotai.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.data.model.MessageReference
import com.chatbotai.mobile.ui.icons.NetbotIcons

@Composable
fun SourceDisclosure(
    source: String?,
    references: List<MessageReference>,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = NetbotIcons.FileText,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Sumber materi",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                )
                Icon(
                    imageVector = NetbotIcons.ChevronDown,
                    contentDescription = if (expanded) "Tutup sumber" else "Buka sumber",
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (expanded) 180f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = subtitleFor(references),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Normal,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 43.dp, end = 14.dp, bottom = 14.dp),
            )

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    if (references.isEmpty()) {
                        Text(
                            text = "Jawaban ini tidak memakai materi kuliah.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                        )
                    } else {
                        references.forEach { reference ->
                            SourceRow(
                                label = reference.materialTitle ?: "Materi",
                                value = valueFor(reference),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun subtitleFor(references: List<MessageReference>): String {
    val first = references.firstOrNull() ?: return "Jawaban umum · tanpa materi"
    return first.displayLabel ?: first.materialTitle ?: "Sumber materi tersedia"
}

/**
 * Baris sitasi yang ringkas: nomor slide kalau ada ("Slide 4–5"), kalau tidak
 * pakai displayLabel dari backend.
 */
private fun valueFor(reference: MessageReference): String {
    val slides = reference.slideNumbers
    if (slides.isNotEmpty()) {
        val sorted = slides.sorted()
        val label = if (sorted.size > 1 && sorted.last() - sorted.first() == sorted.size - 1) {
            "${sorted.first()}–${sorted.last()}"
        } else {
            sorted.joinToString(", ")
        }
        return "Slide $label"
    }
    return reference.displayLabel ?: reference.materialTitle ?: "Sumber materi tersedia"
}

@Composable
private fun SourceRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
