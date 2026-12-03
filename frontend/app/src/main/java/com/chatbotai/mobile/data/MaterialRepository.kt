package com.chatbotai.mobile.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.chatbotai.mobile.data.model.UploadedMaterial
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.MaterialApi
import com.chatbotai.mobile.data.remote.MaterialDto
import com.chatbotai.mobile.data.remote.apiCall
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class AttachmentUpload(
    val material: UploadedMaterial,
    val conversationId: Long,
)

/**
 * Upload lampiran chat: dokumen (PDF/DOCX/PPTX) atau gambar (JPG/PNG/WEBP/GIF).
 * Gambar diproses backend lewat AI vision menjadi teks agar ikut pipeline RAG.
 */
class MaterialRepository(
    private val api: MaterialApi,
    private val contentResolver: ContentResolver,
) {

    suspend fun upload(
        conversationId: Long?,
        uri: Uri,
        title: String? = null,
    ): ApiResult<AttachmentUpload> {
        val filename = resolveDisplayName(uri) ?: "lampiran"
        val mimeType = resolveMimeType(uri, filename)
        val isImage = mimeType.startsWith("image/")

        val bytes = try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        } ?: return ApiResult.Failure(ApiError.Client(400, "File tidak bisa dibaca."))

        if (bytes.isEmpty()) {
            return ApiResult.Failure(ApiError.Client(400, "File kosong."))
        }
        if (bytes.size > MAX_FILE_SIZE_BYTES) {
            return ApiResult.Failure(ApiError.Client(413, "Ukuran file maksimal 10 MB."))
        }

        val filePart = MultipartBody.Part.createFormData(
            name = "file",
            filename = filename,
            body = bytes.toRequestBody(mimeType.toMediaTypeOrNull()),
        )
        val conversationPart = conversationId
            ?.toString()
            ?.toRequestBody(TEXT_PLAIN)
        val titlePart = title?.trim()?.takeIf { it.isNotEmpty() }?.toRequestBody(TEXT_PLAIN)

        return apiCall {
            val response = if (isImage) {
                api.uploadImage(filePart, conversationPart, titlePart)
            } else {
                api.upload(filePart, conversationPart, titlePart)
            }
            val material = response.material?.toModel()
                ?: throw IOException("Respons upload tidak valid")
            val activeConversationId = response.conversationId ?: conversationId
                ?: throw IOException("Conversation ID tidak dikembalikan server")
            AttachmentUpload(material, activeConversationId)
        }
    }

    suspend fun delete(id: Long): ApiResult<Unit> = apiCall {
        api.delete(id)
        Unit
    }

    private fun resolveDisplayName(uri: Uri): String? =
        contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun resolveMimeType(uri: Uri, filename: String): String {
        val fromProvider = contentResolver.getType(uri)
        if (!fromProvider.isNullOrBlank() && fromProvider != OCTET_STREAM) {
            return fromProvider
        }
        return mimeForExtension(filename)
    }

    private fun mimeForExtension(filename: String): String =
        when (filename.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> OCTET_STREAM
        }

    companion object {
        const val MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024
        private const val OCTET_STREAM = "application/octet-stream"
        private val TEXT_PLAIN = "text/plain".toMediaType()
    }
}

private fun MaterialDto.toModel(): UploadedMaterial = UploadedMaterial(
    id = id,
    title = title,
    filename = filename.orEmpty(),
    fileType = fileType,
    uploadedAt = uploadedAt,
    chunkCount = chunkCount ?: 0,
    contentLength = contentLength ?: 0,
)
