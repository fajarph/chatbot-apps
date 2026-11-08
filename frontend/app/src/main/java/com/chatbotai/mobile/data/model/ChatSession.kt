package com.chatbotai.mobile.data.model

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Ringkasan satu sesi chat dari `GET /api/chats`.
 *
 * Backend sengaja tidak mengirim preview atau jumlah pesan (PRD §6.4), jadi baris
 * riwayat hanya menampilkan judul, grup hari, dan jam. [group] dipakai sebagai
 * judul bagian di layar riwayat; [time] ditampilkan sebagai keterangan.
 */
data class ChatSession(
    val id: Long,
    val title: String,
    val group: String,
    val time: String,
)

// java.time butuh minSdk 26, sedangkan aplikasi ini minSdk 24 tanpa desugaring:
// pakai SimpleDateFormat. Pola `XXX` (offset `Z`) tersedia sejak API 24.
private val ISO_PATTERNS = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    "yyyy-MM-dd'T'HH:mm:ssXXX",
)

private val TIME_FORMAT = "HH:mm"

/**
 * Label grup + jam dari timestamp ISO-8601 `updated_at`.
 * Timestamp yang tidak terbaca tidak menghentikan layar riwayat: hasilnya
 * `"Earlier"` tanpa jam.
 */
fun sessionLabels(updatedAt: String?): Pair<String, String> {
    val date = parseIsoTimestamp(updatedAt) ?: return "Earlier" to ""
    return dayGroup(date) to formatTime(date)
}

/** Label untuk sesi yang baru dipakai di perangkat ini (tanpa menunggu refresh). */
fun currentSessionLabels(): Pair<String, String> = "Today" to formatTime(Date())

private fun parseIsoTimestamp(value: String?): Date? {
    if (value.isNullOrBlank()) return null
    for (pattern in ISO_PATTERNS) {
        try {
            return SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(value)
        } catch (_: ParseException) {
            // Pola berikutnya (mis. tanpa milidetik).
        }
    }
    return null
}

private fun dayGroup(date: Date): String {
    val target = Calendar.getInstance().apply { time = date }
    val today = Calendar.getInstance()
    val sameYear = target.get(Calendar.YEAR) == today.get(Calendar.YEAR)
    if (sameYear && target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)) {
        return "Today"
    }
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (sameYear && target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)) {
        return "Yesterday"
    }
    return SimpleDateFormat("d MMM yyyy", Locale.US).format(date)
}

private fun formatTime(date: Date): String =
    SimpleDateFormat(TIME_FORMAT, Locale.US).format(date)
