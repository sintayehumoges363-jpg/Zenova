package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import java.util.Locale

private val Context.zenovaDataStore by preferencesDataStore(name = "zenova_prefs")

data class UserPreferences(
    val displayName: String = "Local Writer",
    val email: String = "",
    val bio: String = "Private offline journal on this device.",
    val languagePreference: LanguagePreference = LanguagePreference.AUTO,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val hideStarterGuides: Boolean = false,
    val appLockEnabled: Boolean = false,
    val lastExportAt: Long = 0L,
    val lastImportAt: Long = 0L
) {
    val language: AppLanguage
        get() = languagePreference.resolve(Locale.getDefault().language)
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val BIO = stringPreferencesKey("bio")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HIDE_GUIDES = booleanPreferencesKey("hide_guides")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val LAST_EXPORT_AT = longPreferencesKey("last_export_at")
        val LAST_IMPORT_AT = longPreferencesKey("last_import_at")
        val SEEDED_ONCE = booleanPreferencesKey("seeded_once")
    }

    val preferencesFlow: Flow<UserPreferences> = context.zenovaDataStore.data.map { prefs ->
        UserPreferences(
            displayName = prefs[Keys.DISPLAY_NAME] ?: "Local Writer",
            email = prefs[Keys.EMAIL] ?: "",
            bio = prefs[Keys.BIO] ?: "Private offline journal on this device.",
            languagePreference = LanguagePreference.fromCode(
                prefs[Keys.LANGUAGE] ?: LanguagePreference.AUTO.code
            ),
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.key),
            hideStarterGuides = prefs[Keys.HIDE_GUIDES] ?: false,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            lastExportAt = prefs[Keys.LAST_EXPORT_AT] ?: 0L,
            lastImportAt = prefs[Keys.LAST_IMPORT_AT] ?: 0L
        )
    }

    val seededOnceFlow: Flow<Boolean> = context.zenovaDataStore.data.map { prefs ->
        prefs[Keys.SEEDED_ONCE] ?: false
    }

    suspend fun markSeeded() {
        context.zenovaDataStore.edit { it[Keys.SEEDED_ONCE] = true }
    }

    suspend fun updateProfile(name: String, email: String, bio: String) {
        context.zenovaDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = name.trim().ifBlank { "Local Writer" }
            prefs[Keys.EMAIL] = email.trim()
            prefs[Keys.BIO] = bio.trim()
        }
    }

    suspend fun setLanguagePreference(preference: LanguagePreference) {
        context.zenovaDataStore.edit { it[Keys.LANGUAGE] = preference.code }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.zenovaDataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.zenovaDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setHideStarterGuides(hidden: Boolean) {
        context.zenovaDataStore.edit { it[Keys.HIDE_GUIDES] = hidden }
    }

    suspend fun recordExport(timestamp: Long = System.currentTimeMillis()) {
        context.zenovaDataStore.edit { it[Keys.LAST_EXPORT_AT] = timestamp }
    }

    suspend fun recordImport(timestamp: Long = System.currentTimeMillis()) {
        context.zenovaDataStore.edit { it[Keys.LAST_IMPORT_AT] = timestamp }
    }
}
