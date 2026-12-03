package com.chatbotai.mobile.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface MaterialApi {

    @Multipart
    @POST("api/materials/upload")
    suspend fun upload(
        @Part file: MultipartBody.Part,
        @Part("conversationId") conversationId: RequestBody?,
        @Part("title") title: RequestBody? = null,
    ): UploadMaterialResponseDto

    @Multipart
    @POST("api/materials/upload-image")
    suspend fun uploadImage(
        @Part file: MultipartBody.Part,
        @Part("conversationId") conversationId: RequestBody?,
        @Part("title") title: RequestBody? = null,
    ): UploadMaterialResponseDto

    @GET("api/materials")
    suspend fun list(@Query("conversationId") conversationId: Long): MaterialsEnvelopeDto

    @DELETE("api/materials/{id}")
    suspend fun delete(@Path("id") id: Long): SimpleMessageDto
}

@Serializable
data class MaterialsEnvelopeDto(
    val materials: List<MaterialDto> = emptyList(),
)

@Serializable
data class UploadMaterialResponseDto(
    val success: Boolean = false,
    val material: MaterialDto? = null,
    val conversationId: Long? = null,
    val charactersExtracted: Int? = null,
    val chunksCreated: Int? = null,
)

@Serializable
data class MaterialDto(
    val id: Long,
    val title: String,
    val filename: String? = null,
    @SerialName("file_type") val fileType: String? = null,
    @SerialName("conversation_id") val conversationId: Long? = null,
    @SerialName("uploaded_at") val uploadedAt: String? = null,
    @SerialName("content_length") val contentLength: Int? = null,
    @SerialName("chunk_count") val chunkCount: Int? = null,
)
