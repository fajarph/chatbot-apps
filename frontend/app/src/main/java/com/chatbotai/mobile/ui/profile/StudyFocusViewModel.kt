package com.chatbotai.mobile.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.CourseRepository
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.model.StudyCourse
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudyFocusSaved(
    val courseName: String,
    val courseId: Long,
)

data class StudyFocusUiState(
    val courses: List<StudyCourse> = emptyList(),
    val selectedCourseId: Long? = null,
    val initialCourseId: Long? = null,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val saved: StudyFocusSaved? = null,
) {
    val selectedCourse: StudyCourse?
        get() = courses.firstOrNull { it.id == selectedCourseId }

    val availableCourses: List<StudyCourse>
        get() = courses.filter { it.isAvailable }

    /** Mata kuliah lain yang bisa dipilih (selain yang sedang aktif). */
    val otherCourses: List<StudyCourse>
        get() = availableCourses.filter { it.id != selectedCourseId }

    val canSave: Boolean
        get() = !isSaving && selectedCourseId != null && selectedCourseId != initialCourseId
}

/**
 * Memuat daftar mata kuliah RPS + fokus tersimpan dari `GET /api/auth/me`,
 * lalu menyimpannya lewat `PATCH /api/auth/me`.
 */
class StudyFocusViewModel(
    private val courseRepository: CourseRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(StudyFocusUiState())
    val state: StateFlow<StudyFocusUiState> = _state.asStateFlow()

    fun load() {
        if (_state.value.isLoading) return

        _state.update {
            it.copy(isLoading = true, loadError = null, saveError = null, saved = null)
        }
        viewModelScope.launch {
            val (coursesResult, sessionResult) = coroutineScope {
                val courses = async { courseRepository.courses() }
                val session = async { authRepository.me() }
                courses.await() to session.await()
            }

            when {
                coursesResult is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, loadError = coursesResult.error.message)
                }
                sessionResult is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, loadError = sessionResult.error.message)
                }
                coursesResult is ApiResult.Success && sessionResult is ApiResult.Success -> {
                    val courses = coursesResult.data
                    // Fokus tersimpan di server (null = belum pernah memilih).
                    val savedFocusId = sessionResult.data.focusRpsDocumentId
                        ?.takeIf { id -> courses.any { it.id == id } }
                        ?: courses.firstOrNull {
                            it.name.equals(sessionResult.data.focusCourse, ignoreCase = true)
                        }?.id
                    // Satu RPS aktif: praseleksi agar kartu "Mata kuliah aktif"
                    // langsung terisi dan tombol simpan bisa dipakai.
                    val selectedId = savedFocusId
                        ?: courses.firstOrNull { it.isAvailable }?.id

                    _state.update {
                        it.copy(
                            courses = courses,
                            selectedCourseId = selectedId,
                            initialCourseId = savedFocusId,
                            isLoading = false,
                        )
                    }
                }
            }
        }
    }

    fun selectCourse(courseId: Long) {
        _state.update { it.copy(selectedCourseId = courseId, saveError = null) }
    }

    fun save() {
        val current = _state.value
        val course = current.selectedCourse ?: return
        if (!current.canSave) return

        _state.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            when (val result = authRepository.updateStudyFocus(course.name, course.id)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isSaving = false,
                        initialCourseId = course.id,
                        saved = StudyFocusSaved(
                            courseName = result.data.focusCourse ?: course.name,
                            courseId = result.data.focusRpsDocumentId ?: course.id,
                        ),
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isSaving = false, saveError = result.error.message)
                }
            }
        }
    }

    fun retry() = load()

    fun consumeSaved() {
        _state.update { it.copy(saved = null) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StudyFocusViewModel(container.courseRepository, container.authRepository)
            }
        }
    }
}
