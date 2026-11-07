package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val HeadingRegex = Regex("^(#{1,3})[ \t]+")
private val HorizontalRuleRegex = Regex("^-{2,}$")

/**
 * Renderer markdown ringan untuk balasan asisten. Mendukung heading (#/##/###),
 * bullet (* / -), blockquote (> ), garis pemisah (---), serta format inline
 * **bold**, *italic* / _italic_, dan `code` — tanpa library tambahan.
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
        text.split(Regex("\\n[ \t]*\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        blocks.forEach { block ->
            when {
                HorizontalRuleRegex.matches(block) -> {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                else -> renderBlock(block, body)
            }
        }
    }
}

@Composable
private fun renderBlock(block: String, body: TextStyle) {
    val onBackground = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val heading = HeadingRegex.find(block)
    if (heading != null) {
        val level = heading.groupValues[1].length
        val content = block.removeRange(heading.range).trim()
        val (fontSize, lineHeight) = when (level) {
            1 -> 22.sp to 28.sp
            2 -> 19.sp to 26.sp
            else -> 17.sp to 23.sp
        }
        Text(
            text = inline(content),
            style = body.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                lineHeight = lineHeight,
            ),
            color = onBackground,
        )
        return
    }

    val lines = block.lines()
    if (lines.isNotEmpty() && lines.all { it.startsWith("* ") || it.startsWith("- ") }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lines.forEach { line ->
                Text(
                    text = inline("• " + line.removePrefix("* ").removePrefix("- ")),
                    style = body,
                    color = onBackground,
                )
            }
        }
        return
    }

    if (lines.all { it.startsWith("> ") }) {
        Text(
            text = inline(lines.joinToString("\n") { it.removePrefix("> ") }),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        return
    }

    // Tabel markdown: jangan tampilkan pipa mentah. Header dipakai sebagai
    // label kolom, tiap baris data jadi satu kalimat ringkas.
    val tableRows = lines
        .filter { it.trimStart().startsWith("|") }
        .map { parseTableRow(it) }
        .filter { row -> row.isNotEmpty() && !isSeparatorRow(row) }
    if (tableRows.size >= 2) {
        val header = tableRows.first()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tableRows.drop(1).forEach { row ->
                val label = row.firstOrNull().orEmpty()
                val parts = row.drop(1).mapIndexedNotNull { index, cell ->
                    if (cell.isBlank()) return@mapIndexedNotNull null
                    val column = header.getOrNull(index + 1)?.takeIf { it.isNotBlank() }
                    if (column != null) "$column: $cell" else cell
                }
                val text = if (parts.isEmpty()) label else "$label — ${parts.joinToString(" · ")}"
                Text(text = inline(text), style = body, color = onBackground)
            }
        }
        return
    }

    Text(
        text = inline(block),
        style = body,
        color = onBackground,
    )
}

private val SeparatorCellRegex = Regex("^:?-{2,}:?$")

private fun parseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun isSeparatorRow(cells: List<String>): Boolean =
    cells.any { it.isNotBlank() } && cells.all { it.isBlank() || SeparatorCellRegex.matches(it) }

/**
 * Mengubah `**bold**`, `*italic*` / `_italic_`, dan `code` menjadi span
 * ber-anotasi. Urutan penting: `**` diperiksa lebih dulu agar tidak keliru
 * terbaca sebagai dua `*italic*`.
 */
private fun inline(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", startIndex = i + 2)
                if (end > i + 1) {
                    val start = length
                    append(text.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                    i = end + 2
                } else {
                    append("*")
                    i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', startIndex = i + 1)
                if (end > i + 1) {
                    val start = length
                    append(text.substring(i + 1, end))
                    addStyle(SpanStyle(fontFamily = FontFamily.Monospace), start, length)
                    i = end + 1
                } else {
                    append("`")
                    i++
                }
            }

            text[i] == '*' || text[i] == '_' -> {
                val marker = text[i]
                val end = text.indexOf(marker, startIndex = i + 1)
                if (end > i + 1) {
                    val start = length
                    append(text.substring(i + 1, end))
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                    i = end + 1
                } else {
                    append(marker)
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}
