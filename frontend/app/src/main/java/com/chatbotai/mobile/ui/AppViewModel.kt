package com.chatbotai.mobile.ui

import androidx.lifecycle.ViewModel
import com.chatbotai.mobile.data.MockData
import com.chatbotai.mobile.data.model.AppNotification
import com.chatbotai.mobile.data.model.Material
import com.chatbotai.mobile.data.model.UserProfile
import com.chatbotai.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.Light,
    val studyReminders: Boolean = true,
    val saveChatHistory: Boolean = true,
    val language: String = "English",
)

class AppViewModel : ViewModel() {

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _profile = MutableStateFlow(
        UserProfile(
            name = "Alex Morgan",
            email = "alex.morgan@example.com",
            focus = "Computer networking",
        ),
    )
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _notifications = MutableStateFlow(MockData.notifications)
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _savedMaterials = MutableStateFlow<Set<String>>(emptySet())
    val savedMaterials: StateFlow<Set<String>> = _savedMaterials.asStateFlow()

    val conversations = MockData.conversations
    val materials: List<Material> = MockData.materials
    val suggestions: List<String> = MockData.suggestions
    val searchHits = MockData.searchHits

    fun setThemeMode(mode: ThemeMode) {
        _settings.update { it.copy(themeMode = mode) }
    }

    fun setStudyReminders(enabled: Boolean) {
        _settings.update { it.copy(studyReminders = enabled) }
    }

    fun setSaveChatHistory(enabled: Boolean) {
        _settings.update { it.copy(saveChatHistory = enabled) }
    }

    fun setLanguage(language: String) {
        _settings.update { it.copy(language = language) }
    }

    fun toggleSavedMaterial(id: String) {
        _savedMaterials.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun updateProfile(name: String, email: String, focus: String) {
        _profile.update { it.copy(name = name, email = email, focus = focus) }
    }

    fun markAllNotificationsRead() {
        _notifications.update { list -> list.map { it.copy(unread = false) } }
    }

    fun materialById(id: String?): Material? = materials.firstOrNull { it.id == id }

    fun unreadNotificationCount(): Int = _notifications.value.count { it.unread }
}
