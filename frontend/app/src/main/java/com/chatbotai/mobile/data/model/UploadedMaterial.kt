package com.chatbotai.mobile.data.model

/**
 * Materi yang benar-benar di-upload ke satu sesi chat (bukan konten statis).
 * Dipakai layar Materials dan aksi "Jelaskan materi ini".
 */
data class UploadedMaterial(
    val id: Long,
    val title: String,
    val filename: String,
    val fileType: String?,
    val uploadedAt: String?,
    val chunkCount: Int,
    val contentLength: Int,
) {
    /** Label ringkas untuk baris daftar, mis. "PDF · 24 potongan · Hari ini". */
    val meta: String
        get() {
            val (group, _) = sessionLabels(uploadedAt)
            return listOfNotNull(
                fileType?.uppercase()?.takeIf { it.isNotBlank() },
                chunkCount.takeIf { it > 0 }?.let { "$it potongan" },
                group.takeIf { it != "Sebelumnya" },
            ).joinToString(" · ")
        }
}
