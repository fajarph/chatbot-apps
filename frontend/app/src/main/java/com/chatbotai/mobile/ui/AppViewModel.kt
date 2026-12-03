package com.chatbotai.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.MockData
import com.chatbotai.mobile.data.model.Material
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.data.settings.SettingsStore
import com.chatbotai.mobile.data.settings.StoredSettings
import com.chatbotai.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.Light,
    val studyReminders: Boolean = true,
    val saveChatHistory: Boolean = true,
    val language: String = "Bahasa Indonesia",
)

class AppViewModel(private val settingsStore: SettingsStore) : ViewModel() {

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    // Profil diisi dari sesi login (SessionManager) lewat [syncSessionProfile].
    // Default kosong agar tidak pernah menampilkan identitas palsu.
    private val _profile = MutableStateFlow(
        UserProfile(
            name = "",
            email = "",
            focus = "Jaringan komputer",
        ),
    )
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _savedMaterials = MutableStateFlow<Set<String>>(emptySet())
    val savedMaterials: StateFlow<Set<String>> = _savedMaterials.asStateFlow()

    val materials: List<Material> = MockData.materials
    val suggestions: List<String> = MockData.suggestions
    val searchHits = MockData.searchHits

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { stored -> applyStoredSettings(stored) }
        }
    }

    private fun applyStoredSettings(stored: StoredSettings) {
        _settings.update { current ->
            current.copy(
                themeMode = stored.themeMode.toThemeMode(current.themeMode),
                studyReminders = stored.studyReminders ?: current.studyReminders,
                saveChatHistory = stored.saveChatHistory ?: current.saveChatHistory,
                language = stored.language ?: current.language,
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _settings.update { it.copy(themeMode = mode) }
        viewModelScope.launch { settingsStore.setThemeMode(mode.name) }
    }

    fun setStudyReminders(enabled: Boolean) {
        _settings.update { it.copy(studyReminders = enabled) }
        viewModelScope.launch { settingsStore.setStudyReminders(enabled) }
    }

    fun setSaveChatHistory(enabled: Boolean) {
        _settings.update { it.copy(saveChatHistory = enabled) }
        viewModelScope.launch { settingsStore.setSaveChatHistory(enabled) }
    }

    fun setLanguage(language: String) {
        _settings.update { it.copy(language = language) }
        viewModelScope.launch { settingsStore.setLanguage(language) }
    }

    /**
     * Menyelaraskan profil dengan akun yang sedang login. Dipanggil setiap
     * `SessionManager.session` berubah; nilai null (logout) mengosongkan profil
     * agar data user sebelumnya tidak tertinggal.
     */
    fun syncSessionProfile(name: String?, email: String?) {
        _profile.update { it.copy(name = name.orEmpty(), email = email.orEmpty()) }
    }

    fun toggleSavedMaterial(id: String) {
        _savedMaterials.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun updateProfile(name: String, email: String, focus: String) {
        _profile.update { it.copy(name = name, email = email, focus = focus) }
    }

    fun materialById(id: String?): Material? = materials.firstOrNull { it.id == id }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(container.settingsStore) }
        }
    }
}

/** Memetakan nilai tersimpan ke enum; nilai tidak dikenal memakai default. */
private fun String?.toThemeMode(fallback: ThemeMode): ThemeMode =
    ThemeMode.values().firstOrNull { it.name == this } ?: fallback
