package com.jiangood.mytube.data.local

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * One-time import of the Flutter app's SharedPreferences after an in-place
 * upgrade. The package name does not change, so the old
 * FlutterSharedPreferences.xml is still readable in the same data directory.
 */
object FlutterDataImporter {

    suspend fun importIfNeeded(
        context: Context,
        libraryRepository: LibraryRepository,
        settingsRepository: SettingsRepository,
    ) = withContext(Dispatchers.IO) {
        if (settingsRepository.isLegacyImportDone()) return@withContext
        val preferences = runCatching {
            context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)
        }.getOrNull() ?: return@withContext

        val favoriteJson = preferences.getString("flutter.newFavoriteVideos", null)
        val historyJson = preferences.getString("flutter.watchHistory", null)
        val subscriptionJson = preferences.getString("flutter.subscriptions", null)

        if (favoriteJson == null && historyJson == null && subscriptionJson == null) {
            settingsRepository.markLegacyImportDone()
            return@withContext
        }

        val favorites = parseFavoriteVideos(favoriteJson)
        val history = parseVideoArray(historyJson)
        val subscriptions = parseSubscriptions(subscriptionJson)

        if (favorites.isNotEmpty() || history.isNotEmpty() || subscriptions.isNotEmpty()) {
            val existing = libraryRepository.data.first()
            libraryRepository.replaceAll(
                existing.copy(
                    favorites = favorites,
                    history = history,
                    subscriptions = subscriptions,
                ),
            )
        }

        importSettings(context, preferences, settingsRepository)
        settingsRepository.setFirstRun(false)
        settingsRepository.markLegacyImportDone()
    }

    private suspend fun importSettings(
        context: Context,
        preferences: android.content.SharedPreferences,
        settingsRepository: SettingsRepository,
    ) {
        preferences.getString("flutter.SelectedLanguageCode", null)
            ?.let { code ->
                val normalized = if (code == "cn") "zh" else code
                if (normalized == "en" || normalized == "zh") {
                    settingsRepository.setLanguage(normalized)
                    runCatching {
                        val manager = context.getSystemService(LocaleManager::class.java)
                        manager.applicationLocales = LocaleList.forLanguageTags(normalized)
                    }
                }
            }

        if (preferences.contains("flutter.enableWatchHistory")) {
            settingsRepository.setWatchHistory(
                preferences.getBoolean("flutter.enableWatchHistory", true),
            )
        }
        if (preferences.contains("flutter.enableBackgroundListening")) {
            settingsRepository.setBackgroundPlayback(
                preferences.getBoolean("flutter.enableBackgroundListening", true),
            )
        }
        if (preferences.contains("flutter.enableAutoPictureInPictureMode")) {
            settingsRepository.setAutoPictureInPicture(
                preferences.getBoolean("flutter.enableAutoPictureInPictureMode", true),
            )
        }
        if (preferences.contains("flutter.enableMaterialYouColors")) {
            settingsRepository.setDynamicColor(
                preferences.getBoolean("flutter.enableMaterialYouColors", false),
            )
        }
    }

    private fun parseFavoriteVideos(raw: String?): List<StoredVideo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            parseArray(root.optJSONArray("favoriteVideos"))
        }.getOrDefault(emptyList())
    }

    private fun parseVideoArray(raw: String?): List<StoredVideo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { parseArray(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    private fun parseArray(array: JSONArray?): List<StoredVideo> {
        if (array == null) return emptyList()
        val now = System.currentTimeMillis()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").ifBlank {
                YouTubeUrl.videoId(item.optString("url"))
            }.orEmpty()
            if (id.isBlank()) return@mapNotNull null
            StoredVideo(
                videoId = id,
                title = item.optString("name").ifBlank { item.optString("title") },
                uploader = item.optString("uploaderName").takeIf { it.isNotBlank() },
                uploaderId = YouTubeUrl.channelId(item.optString("uploaderUrl")),
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationSeconds = item.optString("duration").toLongOrNull() ?: 0L,
                viewCount = item.optString("viewCount").toLongOrNull() ?: 0L,
                uploaded = item.optString("uploadDate").takeIf { it.isNotBlank() },
                addedAt = now - index,
            )
        }.distinctBy { it.videoId }
    }

    private fun parseSubscriptions(raw: String?): List<StoredChannel> {
        if (raw.isNullOrBlank()) return emptyList()
        val now = System.currentTimeMillis()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString("url")
                val id = item.optString("id").ifBlank { YouTubeUrl.channelId(url) }.orEmpty()
                if (id.isBlank()) return@mapNotNull null
                val avatars = item.optJSONArray("avatars")
                StoredChannel(
                    channelId = id,
                    name = item.optString("name").ifBlank { id },
                    avatarUrl = avatars?.optString(0)?.takeIf { it.isNotBlank() },
                    subscribedAt = now - index,
                )
            }.distinctBy { it.channelId }
        }.getOrDefault(emptyList())
    }
}
