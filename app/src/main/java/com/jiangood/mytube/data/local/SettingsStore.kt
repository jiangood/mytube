package com.jiangood.mytube.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiangood.mytube.data.ai.AiProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "mytube_settings")

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val language: String = "system",
    val backgroundPlayback: Boolean = true,
    val autoPictureInPicture: Boolean = true,
    val watchHistory: Boolean = true,
    val autoPlayNext: Boolean = true,
    val audioLanguage: String = "auto",
    val maxConcurrentDownloads: Int = 3,
    val inAppUpdates: Boolean = true,
    val aiProvider: AiProvider = AiProvider.FREE,
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiModel: String = "gpt-4o-mini",
    val aiApiKey: String = "",
    val aiSummaryConsent: Boolean = false,
    val firstRun: Boolean = true,
)

class SettingsRepository(private val context: Context) {

    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyDynamic = booleanPreferencesKey("dynamic_color")
    private val keyLanguage = stringPreferencesKey("language")
    private val keyBackground = booleanPreferencesKey("background_playback")
    private val keyAutoPip = booleanPreferencesKey("auto_pip")
    private val keyHistory = booleanPreferencesKey("watch_history")
    private val keyAutoPlayNext = booleanPreferencesKey("auto_play_next")
    private val keyAudioLanguage = stringPreferencesKey("audio_language")
    private val keyMaxDownloads = intPreferencesKey("max_downloads")
    private val keyInAppUpdates = booleanPreferencesKey("in_app_updates")
    private val keyAiProvider = stringPreferencesKey("ai_provider")
    private val keyAiBaseUrl = stringPreferencesKey("ai_base_url")
    private val keyAiModel = stringPreferencesKey("ai_model")
    private val keyAiApiKey = stringPreferencesKey("ai_api_key")
    private val keyAiConsent = booleanPreferencesKey("ai_summary_consent")
    private val keyLegacyImport = booleanPreferencesKey("legacy_import_done")
    private val keyFirstRun = booleanPreferencesKey("first_run")

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { preferences ->
        AppSettings(
            themeMode = preferences[keyTheme]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            dynamicColor = preferences[keyDynamic] ?: false,
            language = preferences[keyLanguage] ?: "system",
            backgroundPlayback = preferences[keyBackground] ?: true,
            autoPictureInPicture = preferences[keyAutoPip] ?: true,
            watchHistory = preferences[keyHistory] ?: true,
            autoPlayNext = preferences[keyAutoPlayNext] ?: true,
            audioLanguage = preferences[keyAudioLanguage] ?: "auto",
            maxConcurrentDownloads = (preferences[keyMaxDownloads] ?: 3).coerceIn(1, 6),
            inAppUpdates = preferences[keyInAppUpdates] ?: true,
            aiProvider = preferences[keyAiProvider]?.let { AiProvider.fromName(it) }
                ?: if (preferences[keyAiApiKey].isNullOrBlank()) {
                    AiProvider.FREE
                } else {
                    AiProvider.CUSTOM
                },
            aiBaseUrl = preferences[keyAiBaseUrl] ?: "https://api.openai.com/v1",
            aiModel = preferences[keyAiModel] ?: "gpt-4o-mini",
            aiApiKey = preferences[keyAiApiKey].orEmpty(),
            aiSummaryConsent = preferences[keyAiConsent] ?: false,
            firstRun = preferences[keyFirstRun] ?: true,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[keyTheme] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyDynamic] = enabled }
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

    suspend fun setWatchHistory(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyHistory] = enabled }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyAutoPlayNext] = enabled }
    }

    suspend fun setAudioLanguage(language: String) {
        context.settingsDataStore.edit { it[keyAudioLanguage] = language }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.settingsDataStore.edit { it[keyMaxDownloads] = count.coerceIn(1, 6) }
    }

    suspend fun setInAppUpdates(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyInAppUpdates] = enabled }
    }

    suspend fun setAiProvider(provider: AiProvider) {
        context.settingsDataStore.edit { it[keyAiProvider] = provider.name }
    }

    suspend fun setAiBaseUrl(url: String) {
        context.settingsDataStore.edit { it[keyAiBaseUrl] = url.trim() }
    }

    suspend fun setAiModel(model: String) {
        context.settingsDataStore.edit { it[keyAiModel] = model.trim() }
    }

    suspend fun setAiApiKey(apiKey: String) {
        context.settingsDataStore.edit { it[keyAiApiKey] = apiKey.trim() }
    }

    suspend fun setAiSummaryConsent(granted: Boolean) {
        context.settingsDataStore.edit { it[keyAiConsent] = granted }
    }

    suspend fun isLegacyImportDone(): Boolean =
        context.settingsDataStore.data.first()[keyLegacyImport] ?: false

    suspend fun markLegacyImportDone() {
        context.settingsDataStore.edit { it[keyLegacyImport] = true }
    }

    suspend fun setFirstRun(firstRun: Boolean) {
        context.settingsDataStore.edit { it[keyFirstRun] = firstRun }
    }
}
