package com.jiangood.mytube.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.VideoArticle
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.libraryDataStore by preferencesDataStore(name = "mytube_library")

@Serializable
data class StoredVideo(
    val videoId: String,
    val title: String,
    val uploader: String? = null,
    val uploaderId: String? = null,
    val uploaderAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0,
    val viewCount: Long = 0,
    val uploaded: String? = null,
    val uploadedAt: Long? = null,
    val isLive: Boolean = false,
    val addedAt: Long = 0,
)

@Serializable
data class StoredChannel(
    val channelId: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = 0,
    val subscribedAt: Long = 0,
)

@Serializable
data class StoredArticle(
    val article: VideoArticle,
    val savedAt: Long = 0,
)

@Serializable
data class LibraryData(
    val favorites: List<StoredVideo> = emptyList(),
    val history: List<StoredVideo> = emptyList(),
    val subscriptions: List<StoredChannel> = emptyList(),
    val progress: Map<String, Long> = emptyMap(),
    val savedArticles: List<StoredArticle> = emptyList(),
    val blockedChannels: List<StoredChannel> = emptyList(),
    val blockedVideos: List<StoredVideo> = emptyList(),
    val blockedKeywords: List<String> = emptyList(),
)

class LibraryStore(private val context: Context) {

    private val key = stringPreferencesKey("library_json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val data: Flow<LibraryData> = context.libraryDataStore.data.map { preferences ->
        preferences[key]?.let { raw ->
            runCatching { json.decodeFromString<LibraryData>(raw) }.getOrNull()
        } ?: LibraryData()
    }

    suspend fun update(transform: (LibraryData) -> LibraryData) {
        context.libraryDataStore.edit { preferences ->
            val current = preferences[key]?.let { raw ->
                runCatching { json.decodeFromString<LibraryData>(raw) }.getOrNull()
            } ?: LibraryData()
            preferences[key] = json.encodeToString(transform(current))
        }
    }
}

class LibraryRepository(private val store: LibraryStore) {

    val data: Flow<LibraryData> = store.data

    suspend fun toggleFavorite(video: VideoItem) {
        toggleFavorite(video.toStored())
    }

    suspend fun toggleFavorite(details: VideoDetails) {
        toggleFavorite(details.toStoredVideo())
    }

    private suspend fun toggleFavorite(video: StoredVideo) {
        store.update { current ->
            if (current.favorites.any { it.videoId == video.videoId }) {
                current.copy(favorites = current.favorites.filterNot { it.videoId == video.videoId })
            } else {
                current.copy(
                    favorites = listOf(video.copy(addedAt = System.currentTimeMillis())) +
                        current.favorites,
                )
            }
        }
    }

    suspend fun addHistory(details: VideoDetails) {
        addHistory(details.toStoredVideo())
    }

    suspend fun addHistory(video: StoredVideo) {
        store.update { current ->
            val without = current.history.filterNot { it.videoId == video.videoId }
            current.copy(
                history = (listOf(video.copy(addedAt = System.currentTimeMillis())) + without)
                    .take(200),
            )
        }
    }

    suspend fun clearHistory() {
        store.update { it.copy(history = emptyList()) }
    }

    suspend fun removeFavorite(videoId: String) {
        store.update { current ->
            current.copy(favorites = current.favorites.filterNot { it.videoId == videoId })
        }
    }

    suspend fun toggleSavedArticle(article: VideoArticle) {
        if (article.videoId.isBlank()) return
        store.update { current ->
            if (current.savedArticles.any { it.article.videoId == article.videoId }) {
                current.copy(
                    savedArticles = current.savedArticles.filterNot {
                        it.article.videoId == article.videoId
                    },
                )
            } else {
                current.copy(
                    savedArticles = listOf(
                        StoredArticle(article, System.currentTimeMillis()),
                    ) + current.savedArticles,
                )
            }
        }
    }

    suspend fun removeSavedArticle(videoId: String) {
        store.update { current ->
            current.copy(
                savedArticles = current.savedArticles.filterNot {
                    it.article.videoId == videoId
                },
            )
        }
    }

    suspend fun updateSavedArticle(article: VideoArticle) {
        if (article.videoId.isBlank()) return
        store.update { current ->
            if (current.savedArticles.none { it.article.videoId == article.videoId }) {
                current
            } else {
                current.copy(
                    savedArticles = current.savedArticles.map { stored ->
                        if (stored.article.videoId == article.videoId) {
                            stored.copy(article = article)
                        } else {
                            stored
                        }
                    },
                )
            }
        }
    }

    suspend fun replaceAll(data: LibraryData) {
        store.update { data }
    }

    suspend fun saveProgress(videoId: String, positionMs: Long) {
        if (videoId.isBlank() || positionMs <= 0) return
        store.update { current ->
            if (current.progress[videoId] == positionMs) {
                current
            } else {
                current.copy(progress = current.progress + (videoId to positionMs))
            }
        }
    }

    suspend fun clearProgress(videoId: String) {
        if (videoId.isBlank()) return
        store.update { current ->
            if (current.progress.containsKey(videoId)) {
                current.copy(progress = current.progress - videoId)
            } else {
                current
            }
        }
    }

    suspend fun toggleSubscription(channel: ChannelDetails) {
        if (channel.channelId.isBlank()) return
        store.update { current ->
            if (current.subscriptions.any { it.channelId == channel.channelId }) {
                current.copy(
                    subscriptions = current.subscriptions.filterNot {
                        it.channelId == channel.channelId
                    },
                )
            } else {
                current.copy(
                    subscriptions = listOf(
                        StoredChannel(
                            channelId = channel.channelId,
                            name = channel.name,
                            avatarUrl = channel.avatarUrl,
                            subscriberCount = channel.subscriberCount,
                            subscribedAt = System.currentTimeMillis(),
                        ),
                    ) + current.subscriptions,
                )
            }
        }
    }

    suspend fun blockVideo(video: VideoItem) {
        if (video.videoId.isBlank()) return
        store.update { current ->
            if (current.blockedVideos.any { it.videoId == video.videoId }) {
                current
            } else {
                current.copy(
                    blockedVideos = listOf(video.toStored()) + current.blockedVideos,
                )
            }
        }
    }

    suspend fun unblockVideo(videoId: String) {
        if (videoId.isBlank()) return
        store.update { current ->
            if (current.blockedVideos.none { it.videoId == videoId }) {
                current
            } else {
                current.copy(
                    blockedVideos = current.blockedVideos.filterNot {
                        it.videoId == videoId
                    },
                )
            }
        }
    }

    suspend fun blockChannel(video: VideoItem) {
        val channelId = video.uploaderId?.takeIf { it.isNotBlank() } ?: return
        blockChannel(channelId, video.uploader.orEmpty(), video.uploaderAvatarUrl)
    }

    suspend fun blockChannel(channel: ChannelDetails) {
        if (channel.channelId.isBlank()) return
        blockChannel(channel.channelId, channel.name, channel.avatarUrl)
    }

    suspend fun blockChannel(channelId: String, name: String, avatarUrl: String? = null) {
        if (channelId.isBlank()) return
        store.update { current ->
            if (current.blockedChannels.any { it.channelId == channelId }) {
                current
            } else {
                current.copy(
                    blockedChannels = listOf(
                        StoredChannel(
                            channelId = channelId,
                            name = name,
                            avatarUrl = avatarUrl,
                            subscribedAt = System.currentTimeMillis(),
                        ),
                    ) + current.blockedChannels,
                )
            }
        }
    }

    suspend fun unblockChannel(channelId: String) {
        if (channelId.isBlank()) return
        store.update { current ->
            if (current.blockedChannels.none { it.channelId == channelId }) {
                current
            } else {
                current.copy(
                    blockedChannels = current.blockedChannels.filterNot {
                        it.channelId == channelId
                    },
                )
            }
        }
    }

    suspend fun addBlockedKeyword(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        store.update { current ->
            if (current.blockedKeywords.any { it.equals(trimmed, ignoreCase = true) }) {
                current
            } else {
                current.copy(blockedKeywords = current.blockedKeywords + trimmed)
            }
        }
    }

    suspend fun removeBlockedKeyword(keyword: String) {
        if (keyword.isBlank()) return
        store.update { current ->
            if (current.blockedKeywords.none { it.equals(keyword, ignoreCase = true) }) {
                current
            } else {
                current.copy(
                    blockedKeywords = current.blockedKeywords.filterNot {
                        it.equals(keyword, ignoreCase = true)
                    },
                )
            }
        }
    }

    suspend fun clearBlocklist() {
        store.update {
            it.copy(
                blockedChannels = emptyList(),
                blockedVideos = emptyList(),
                blockedKeywords = emptyList(),
            )
        }
    }
}

private fun VideoItem.toStored() = StoredVideo(
    videoId = videoId,
    title = title,
    uploader = uploader,
    uploaderId = uploaderId,
    uploaderAvatarUrl = uploaderAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploaded = uploaded,
    uploadedAt = uploadedAt,
    isLive = isLive,
    addedAt = System.currentTimeMillis(),
)

private fun VideoDetails.toStoredVideo() = StoredVideo(
    videoId = videoId,
    title = title,
    uploader = uploader,
    uploaderId = uploaderId,
    uploaderAvatarUrl = uploaderAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploaded = uploadDate,
    uploadedAt = uploadedAt,
    isLive = isLive,
    addedAt = System.currentTimeMillis(),
)
