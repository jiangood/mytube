package com.jiangood.mytube.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Kept only to migrate the JSON blob written by older versions. New data goes
// into MyTubeDatabase, where favorites and subscriptions are ordinary
// queryable rows.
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
data class WatchHistoryEntry(
    val videoId: String,
    val title: String = "",
    val uploader: String? = null,
    val uploaderId: String? = null,
    val uploaderAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0,
    val viewCount: Long = 0,
    val uploaded: String? = null,
    val uploadedAt: Long? = null,
    val isLive: Boolean = false,
    val watchedAt: Long = 0,
)

@Serializable
data class LibraryData(
    val favorites: List<StoredVideo> = emptyList(),
    val subscriptions: List<StoredChannel> = emptyList(),
    val progress: Map<String, Long> = emptyMap(),
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
)

/**
 * SQLite-backed library store.
 *
 * The in-memory [MutableStateFlow] is the observable copy, while every update
 * is written to typed tables. Channels are stored as rows with their name,
 * avatar and subscriber count, so channel information can be read directly
 * from the database instead of decoding a JSON document.
 */
class LibraryStore(private val context: Context) {

    private val database = MyTubeDatabase.get(context)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val legacyKey = stringPreferencesKey("library_json")

    private val mutex = Mutex()
    private val _data = MutableStateFlow(LibraryData())

    @Volatile
    private var loaded = false

    val data: Flow<LibraryData> = flow {
        ensureLoaded()
        emitAll(_data)
    }

    suspend fun update(transform: (LibraryData) -> LibraryData) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                ensureLoadedLocked()
                val current = _data.value
                val next = transform(current)
                persistDiff(current, next)
                _data.value = next
            }
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) { ensureLoadedLocked() }
        }
    }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        var data = readAll()
        if (data.isEmpty()) {
            val legacy = readLegacyData()
            if (legacy != null && !legacy.isEmpty()) {
                data = legacy
                persistDiff(LibraryData(), data)
            }
        }
        _data.value = data
        loaded = true
    }

    private suspend fun readLegacyData(): LibraryData? {
        val raw = runCatching {
            context.libraryDataStore.data.first()[legacyKey]
        }.getOrNull() ?: return null
        val data = runCatching { json.decodeFromString<LibraryData>(raw) }.getOrNull()
        // Drop the old blob whether or not it decoded; an unreadable value has
        // no use and the DB is authoritative from now on.
        runCatching { context.libraryDataStore.edit { it.remove(legacyKey) } }
        return data
    }

    private fun readAll(): LibraryData {
        val db = database.readableDatabase
        return LibraryData(
            favorites = readVideos(db, KIND_FAVORITE),
            subscriptions = readChannels(db, KIND_SUBSCRIPTION),
            progress = readProgress(db),
            watchHistory = readWatchHistory(db),
        )
    }

    private fun readVideos(db: SQLiteDatabase, kind: String): List<StoredVideo> =
        db.query(
            MyTubeDatabase.TABLE_LIBRARY_VIDEOS,
            null,
            "kind = ?",
            arrayOf(kind),
            null,
            null,
            "added_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        StoredVideo(
                            videoId = cursor.stringValue("video_id"),
                            title = cursor.stringValue("title"),
                            uploader = cursor.stringValueOrNull("uploader"),
                            uploaderId = cursor.stringValueOrNull("uploader_id"),
                            uploaderAvatarUrl = cursor.stringValueOrNull("uploader_avatar_url"),
                            thumbnailUrl = cursor.stringValueOrNull("thumbnail_url"),
                            durationSeconds = cursor.longValue("duration_seconds"),
                            viewCount = cursor.longValue("view_count"),
                            uploaded = cursor.stringValueOrNull("uploaded"),
                            uploadedAt = cursor.longValueOrNull("uploaded_at"),
                            isLive = cursor.intValue("is_live") != 0,
                            addedAt = cursor.longValue("added_at"),
                        ),
                    )
                }
            }
        }

    private fun readChannels(db: SQLiteDatabase, kind: String): List<StoredChannel> =
        db.query(
            MyTubeDatabase.TABLE_LIBRARY_CHANNELS,
            null,
            "kind = ?",
            arrayOf(kind),
            null,
            null,
            "subscribed_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        StoredChannel(
                            channelId = cursor.stringValue("channel_id"),
                            name = cursor.stringValue("name"),
                            avatarUrl = cursor.stringValueOrNull("avatar_url"),
                            subscriberCount = cursor.longValue("subscriber_count"),
                            subscribedAt = cursor.longValue("subscribed_at"),
                        ),
                    )
                }
            }
        }

    private fun readProgress(db: SQLiteDatabase): Map<String, Long> =
        db.query(
            MyTubeDatabase.TABLE_PLAYBACK_PROGRESS,
            arrayOf("video_id", "position_ms"),
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getLong(1))
                }
            }
        }

    private fun readWatchHistory(db: SQLiteDatabase): List<WatchHistoryEntry> =
        db.rawQuery(
            """
            SELECT h.video_id,
                   CASE WHEN h.title != '' THEN h.title
                        ELSE COALESCE(v.title, h.video_id) END AS title,
                   COALESCE(h.uploader, v.uploader) AS uploader,
                   COALESCE(h.uploader_id, v.uploader_id) AS uploader_id,
                   COALESCE(h.uploader_avatar_url, v.uploader_avatar_url)
                       AS uploader_avatar_url,
                   COALESCE(h.thumbnail_url, v.thumbnail_url) AS thumbnail_url,
                   CASE WHEN h.duration_seconds > 0 THEN h.duration_seconds
                        ELSE COALESCE(v.duration_seconds, 0) END AS duration_seconds,
                   CASE WHEN h.view_count > 0 THEN h.view_count
                        ELSE COALESCE(v.view_count, 0) END AS view_count,
                   COALESCE(h.uploaded, v.uploaded) AS uploaded,
                   COALESCE(h.uploaded_at, v.uploaded_at) AS uploaded_at,
                   CASE WHEN h.is_live != 0 THEN 1
                        ELSE COALESCE(v.is_live, 0) END AS is_live,
                   h.watched_at
            FROM ${MyTubeDatabase.TABLE_WATCH_HISTORY} h
            LEFT JOIN ${MyTubeDatabase.TABLE_VIDEOS} v ON v.video_id = h.video_id
            ORDER BY h.watched_at DESC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        WatchHistoryEntry(
                            videoId = cursor.stringValue("video_id"),
                            title = cursor.stringValue("title"),
                            uploader = cursor.stringValueOrNull("uploader"),
                            uploaderId = cursor.stringValueOrNull("uploader_id"),
                            uploaderAvatarUrl = cursor.stringValueOrNull(
                                "uploader_avatar_url",
                            ),
                            thumbnailUrl = cursor.stringValueOrNull("thumbnail_url"),
                            durationSeconds = cursor.longValue("duration_seconds"),
                            viewCount = cursor.longValue("view_count"),
                            uploaded = cursor.stringValueOrNull("uploaded"),
                            uploadedAt = cursor.longValueOrNull("uploaded_at"),
                            isLive = cursor.intValue("is_live") != 0,
                            watchedAt = cursor.longValue("watched_at"),
                        ),
                    )
                }
            }
        }

    /**
     * Writes only the rows that changed. Progress is saved every few seconds
     * while watching, so replacing the whole library on every update would be
     * wasteful.
     */
    private fun persistDiff(current: LibraryData, next: LibraryData) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            syncVideos(db, KIND_FAVORITE, current.favorites, next.favorites)
            syncChannels(db, KIND_SUBSCRIPTION, current.subscriptions, next.subscriptions)
            syncProgress(db, current.progress, next.progress)
            syncWatchHistory(db, current.watchHistory, next.watchHistory)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun syncVideos(
        db: SQLiteDatabase,
        kind: String,
        old: List<StoredVideo>,
        new: List<StoredVideo>,
    ) {
        val oldById = old.associateBy { it.videoId }
        val newIds = new.mapTo(HashSet()) { it.videoId }
        new.forEach { video ->
            if (oldById[video.videoId] != video) {
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_LIBRARY_VIDEOS,
                    null,
                    video.toValues(kind),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
        old.forEach { video ->
            if (video.videoId !in newIds) {
                db.delete(
                    MyTubeDatabase.TABLE_LIBRARY_VIDEOS,
                    "kind = ? AND video_id = ?",
                    arrayOf(kind, video.videoId),
                )
            }
        }
    }

    private fun syncChannels(
        db: SQLiteDatabase,
        kind: String,
        old: List<StoredChannel>,
        new: List<StoredChannel>,
    ) {
        val oldById = old.associateBy { it.channelId }
        val newIds = new.mapTo(HashSet()) { it.channelId }
        new.forEach { channel ->
            if (oldById[channel.channelId] != channel) {
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_LIBRARY_CHANNELS,
                    null,
                    channel.toValues(kind),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
        old.forEach { channel ->
            if (channel.channelId !in newIds) {
                db.delete(
                    MyTubeDatabase.TABLE_LIBRARY_CHANNELS,
                    "kind = ? AND channel_id = ?",
                    arrayOf(kind, channel.channelId),
                )
            }
        }
    }

    private fun syncProgress(
        db: SQLiteDatabase,
        old: Map<String, Long>,
        new: Map<String, Long>,
    ) {
        val now = System.currentTimeMillis()
        new.forEach { (videoId, position) ->
            if (old[videoId] != position) {
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_PLAYBACK_PROGRESS,
                    null,
                    ContentValues().apply {
                        put("video_id", videoId)
                        put("position_ms", position)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
        old.keys.forEach { videoId ->
            if (videoId !in new) {
                db.delete(
                    MyTubeDatabase.TABLE_PLAYBACK_PROGRESS,
                    "video_id = ?",
                    arrayOf(videoId),
                )
            }
        }
    }

    private fun syncWatchHistory(
        db: SQLiteDatabase,
        old: List<WatchHistoryEntry>,
        new: List<WatchHistoryEntry>,
    ) {
        val oldById = old.associateBy { it.videoId }
        val newIds = new.mapTo(HashSet()) { it.videoId }
        new.forEach { entry ->
            if (oldById[entry.videoId] != entry) {
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_WATCH_HISTORY,
                    null,
                    entry.toValues(),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
        old.forEach { entry ->
            if (entry.videoId !in newIds) {
                db.delete(
                    MyTubeDatabase.TABLE_WATCH_HISTORY,
                    "video_id = ?",
                    arrayOf(entry.videoId),
                )
            }
        }
    }

    private fun WatchHistoryEntry.toValues() = ContentValues().apply {
        put("video_id", videoId)
        put("watched_at", watchedAt)
        put("title", title)
        put("uploader", uploader)
        put("uploader_id", uploaderId)
        put("uploader_avatar_url", uploaderAvatarUrl)
        put("thumbnail_url", thumbnailUrl)
        put("duration_seconds", durationSeconds)
        put("view_count", viewCount)
        put("uploaded", uploaded)
        put("uploaded_at", uploadedAt)
        put("is_live", if (isLive) 1 else 0)
    }

    private fun StoredVideo.toValues(kind: String) = ContentValues().apply {
        put("kind", kind)
        put("video_id", videoId)
        put("title", title)
        put("uploader", uploader)
        put("uploader_id", uploaderId)
        put("uploader_avatar_url", uploaderAvatarUrl)
        put("thumbnail_url", thumbnailUrl)
        put("duration_seconds", durationSeconds)
        put("view_count", viewCount)
        put("uploaded", uploaded)
        put("uploaded_at", uploadedAt)
        put("is_live", if (isLive) 1 else 0)
        put("added_at", addedAt)
    }

    private fun StoredChannel.toValues(kind: String) = ContentValues().apply {
        put("kind", kind)
        put("channel_id", channelId)
        put("name", name)
        put("avatar_url", avatarUrl)
        put("subscriber_count", subscriberCount)
        put("subscribed_at", subscribedAt)
    }

    private fun Cursor.stringValue(column: String): String =
        getString(getColumnIndexOrThrow(column))

    private fun Cursor.stringValueOrNull(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    private fun Cursor.longValue(column: String): Long =
        getLong(getColumnIndexOrThrow(column))

    private fun Cursor.intValue(column: String): Int =
        getInt(getColumnIndexOrThrow(column))

    private fun Cursor.longValueOrNull(column: String): Long? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getLong(index)
    }

    private fun LibraryData.isEmpty(): Boolean =
        favorites.isEmpty() &&
            subscriptions.isEmpty() &&
            progress.isEmpty() &&
            watchHistory.isEmpty()

    private companion object {
        const val KIND_FAVORITE = "favorite"
        const val KIND_SUBSCRIPTION = "subscription"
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

    suspend fun removeFavorite(videoId: String) {
        store.update { current ->
            current.copy(favorites = current.favorites.filterNot { it.videoId == videoId })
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

    suspend fun markWatched(details: VideoDetails) {
        if (details.videoId.isBlank()) return
        val stored = details.toStoredVideo()
        markWatched(
            WatchHistoryEntry(
                videoId = stored.videoId,
                title = stored.title,
                uploader = stored.uploader,
                uploaderId = stored.uploaderId,
                uploaderAvatarUrl = stored.uploaderAvatarUrl,
                thumbnailUrl = stored.thumbnailUrl,
                durationSeconds = stored.durationSeconds,
                viewCount = stored.viewCount,
                uploaded = stored.uploaded,
                uploadedAt = stored.uploadedAt,
                isLive = stored.isLive,
            ),
        )
    }

    suspend fun markWatched(videoId: String) {
        if (videoId.isBlank()) return
        markWatched(WatchHistoryEntry(videoId = videoId))
    }

    private suspend fun markWatched(entry: WatchHistoryEntry) {
        if (entry.videoId.isBlank()) return
        store.update { current ->
            val existing = current.watchHistory.firstOrNull { it.videoId == entry.videoId }
            val updated = entry.copy(
                title = entry.title.ifBlank { existing?.title.orEmpty() },
                uploader = entry.uploader ?: existing?.uploader,
                uploaderId = entry.uploaderId ?: existing?.uploaderId,
                uploaderAvatarUrl = entry.uploaderAvatarUrl ?: existing?.uploaderAvatarUrl,
                thumbnailUrl = entry.thumbnailUrl ?: existing?.thumbnailUrl,
                durationSeconds = entry.durationSeconds.takeIf { it > 0 }
                    ?: existing?.durationSeconds
                    ?: 0,
                viewCount = entry.viewCount.takeIf { it > 0 } ?: existing?.viewCount ?: 0,
                uploaded = entry.uploaded ?: existing?.uploaded,
                uploadedAt = entry.uploadedAt ?: existing?.uploadedAt,
                isLive = entry.isLive || existing?.isLive == true,
                watchedAt = System.currentTimeMillis(),
            )
            if (existing == updated) {
                current
            } else {
                current.copy(
                    watchHistory = listOf(updated) +
                        current.watchHistory.filterNot { it.videoId == entry.videoId },
                )
            }
        }
    }

    suspend fun clearWatchHistory() {
        store.update { current ->
            if (current.watchHistory.isEmpty()) {
                current
            } else {
                current.copy(watchHistory = emptyList())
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
