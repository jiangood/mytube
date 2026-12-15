package com.jiangood.mytube.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiangood.mytube.ai.DEFAULT_OPENCODE_GO_MODEL
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "mytube_settings")

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: String = "system",
    val backgroundPlayback: Boolean = true,
    val autoPictureInPicture: Boolean = true,
    val autoPlayNext: Boolean = true,
    val maxConcurrentDownloads: Int = 3,
    val inAppUpdates: Boolean = true,
    val firstRun: Boolean = true,
    val openCodeGoApiKey: String = "",
    val openCodeGoModel: String = DEFAULT_OPENCODE_GO_MODEL,
)

class SettingsRepository(private val context: Context) {

    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyLanguage = stringPreferencesKey("language")
    private val keyBackground = booleanPreferencesKey("background_playback")
    private val keyAutoPip = booleanPreferencesKey("auto_pip")
    private val keyAutoPlayNext = booleanPreferencesKey("auto_play_next")
    private val keyMaxDownloads = intPreferencesKey("max_downloads")
    private val keyInAppUpdates = booleanPreferencesKey("in_app_updates")
    private val keyLegacyImport = booleanPreferencesKey("legacy_import_done")
    private val keyFirstRun = booleanPreferencesKey("first_run")
    private val keyOpenCodeGoApiKey = stringPreferencesKey("opencode_go_api_key")
    private val keyOpenCodeGoModel = stringPreferencesKey("opencode_go_model")

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { preferences ->
        AppSettings(
            themeMode = preferences[keyTheme]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            language = preferences[keyLanguage] ?: "system",
            backgroundPlayback = preferences[keyBackground] ?: true,
            autoPictureInPicture = preferences[keyAutoPip] ?: true,
            autoPlayNext = preferences[keyAutoPlayNext] ?: true,
            maxConcurrentDownloads = (preferences[keyMaxDownloads] ?: 3).coerceIn(1, 6),
            inAppUpdates = preferences[keyInAppUpdates] ?: true,
            firstRun = preferences[keyFirstRun] ?: true,
            openCodeGoApiKey = preferences[keyOpenCodeGoApiKey] ?: "",
            openCodeGoModel = preferences[keyOpenCodeGoModel]
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_OPENCODE_GO_MODEL,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[keyTheme] = mode.name }
    }

    suspend fun setLanguage(language: String) {
        context.settingsDataStore.edit { it[keyLanguage] = language }
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyBackground] = enabled }
    }

    suspend fun setAutoPictureInPicture(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyAutoPip] = enabled }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyAutoPlayNext] = enabled }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.settingsDataStore.edit { it[keyMaxDownloads] = count.coerceIn(1, 6) }
    }

    suspend fun setInAppUpdates(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyInAppUpdates] = enabled }
    }

    suspend fun isLegacyImportDone(): Boolean =
        context.settingsDataStore.data.first()[keyLegacyImport] ?: false

    suspend fun markLegacyImportDone() {
        context.settingsDataStore.edit { it[keyLegacyImport] = true }
    }

    suspend fun setFirstRun(firstRun: Boolean) {
        context.settingsDataStore.edit { it[keyFirstRun] = firstRun }
    }

    suspend fun setOpenCodeGoApiKey(key: String) {
        context.settingsDataStore.edit { it[keyOpenCodeGoApiKey] = key.trim() }
    }

    suspend fun setOpenCodeGoModel(model: String) {
        val normalized = model.trim().ifBlank { DEFAULT_OPENCODE_GO_MODEL }
        context.settingsDataStore.edit { it[keyOpenCodeGoModel] = normalized }
    }
}
