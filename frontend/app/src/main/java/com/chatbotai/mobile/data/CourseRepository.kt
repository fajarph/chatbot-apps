package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.StudyCourse
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.CourseApi
import com.chatbotai.mobile.data.remote.CourseDto
import com.chatbotai.mobile.data.remote.apiCall

/** Daftar mata kuliah RPS yang bisa dipilih sebagai fokus belajar. */
class CourseRepository(
    private val api: CourseApi,
) {

    suspend fun courses(): ApiResult<List<StudyCourse>> = apiCall {
        api.courses().courses.map { it.toModel() }
    }
}

private fun CourseDto.toModel(): StudyCourse = StudyCourse(
    id = id,
    name = name,
    code = code,
    sks = sks,
    semester = semester,
    meetings = meetings,
    isAvailable = isAvailable,
)
