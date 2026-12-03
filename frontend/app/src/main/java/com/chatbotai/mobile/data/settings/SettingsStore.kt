package com.chatbotai.mobile.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Nilai pengaturan yang tersimpan di perangkat. `null` berarti belum pernah
 * disimpan, sehingga pemanggil memakai default aplikasi.
 */
data class StoredSettings(
    val themeMode: String? = null,
    val studyReminders: Boolean? = null,
    val saveChatHistory: Boolean? = null,
    val language: String? = null,
)

private val Context.settingsDataStore by preferencesDataStore(name = "netbot_settings")

/**
 * Penyimpanan preferensi tampilan yang bertahan setelah aplikasi ditutup.
 * Terpisah dari [com.chatbotai.mobile.data.auth.TokenStore] agar perubahan
 * pengaturan tidak menyentuh token login.
 */
class SettingsStore(context: Context) {

    private val dataStore = context.applicationContext.settingsDataStore

    val settings: Flow<StoredSettings> = dataStore.data.map { preferences ->
        StoredSettings(
            themeMode = preferences[THEME_MODE],
            studyReminders = preferences[STUDY_REMINDERS],
            saveChatHistory = preferences[SAVE_CHAT_HISTORY],
            language = preferences[LANGUAGE],
        )
    }

    suspend fun setThemeMode(value: String) {
        dataStore.edit { it[THEME_MODE] = value }
    }

    suspend fun setStudyReminders(value: Boolean) {
        dataStore.edit { it[STUDY_REMINDERS] = value }
    }

    suspend fun setSaveChatHistory(value: Boolean) {
        dataStore.edit { it[SAVE_CHAT_HISTORY] = value }
    }

    suspend fun setLanguage(value: String) {
        dataStore.edit { it[LANGUAGE] = value }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STUDY_REMINDERS = booleanPreferencesKey("study_reminders")
        val SAVE_CHAT_HISTORY = booleanPreferencesKey("save_chat_history")
        val LANGUAGE = stringPreferencesKey("language")
    }
}
