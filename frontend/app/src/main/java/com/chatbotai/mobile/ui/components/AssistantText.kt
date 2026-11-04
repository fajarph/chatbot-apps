package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Renders the small markup the mock assistant replies use:
 * "## " for a heading, "> " for muted context, "**Term**" + newline for a
 * definition pair, blank lines between blocks.
 */
@Composable
fun AssistantText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val body = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 15.sp,
        lineHeight = 23.sp,
    )
    val blocks = remember(text) {
        text.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        blocks.forEach { block ->
            when {
                block.startsWith("## ") -> {
                    val lines = block.removePrefix("## ").split("\n", limit = 2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = lines[0].trim(),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 19.sp,
                                lineHeight = 28.5.sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (lines.size > 1 && lines[1].isNotBlank()) {
                            Text(
                                text = lines[1].trim(),
                                style = body,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }

                block.startsWith("> ") -> Text(
                    text = block.removePrefix("> "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                block.startsWith("**") && block.contains("\n") -> {
                    val parts = block.split("\n", limit = 2)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = parts[0].trim().trim('*'),
                            style = body.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = parts[1].trim(),
                            style = body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> Text(
                    text = block,
                    style = body,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}
