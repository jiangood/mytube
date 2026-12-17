package com.jiangood.mytube.data.local

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelItem
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem

/**
 * Relational view of everything fetched from YouTube.
 *
 * The repositories keep writing the opaque page payloads to [MyTubeDatabase]'s
 * content cache (needed for pagination tokens), but the actual videos,
 * channels, playlists and comments are also stored as rows here. That makes the
 * local database a complete offline copy and lets screens render their first
 * page from SQLite before asking the network.
 */
class ContentStore(private val database: MyTubeDatabase) {

    private val db: SQLiteDatabase get() = database.writableDatabase

    fun feedVideos(kind: String): List<VideoItem> =
        runCatching {
            readVideos(
                table = MyTubeDatabase.TABLE_FEED_VIDEOS,
                keyColumn = "kind",
                key = kind,
            )
        }.getOrDefault(emptyList())

    fun channelVideos(channelId: String): List<VideoItem> =
        runCatching {
            readVideos(
                table = MyTubeDatabase.TABLE_CHANNEL_VIDEOS,
                keyColumn = "channel_id",
                key = channelId,
            )
        }.getOrDefault(emptyList())

    fun playlistVideos(playlistId: String): List<VideoItem> =
        runCatching {
            readVideos(
                table = MyTubeDatabase.TABLE_PLAYLIST_VIDEOS,
                keyColumn = "playlist_id",
                key = playlistId,
            )
        }.getOrDefault(emptyList())

    /**
     * Every video row known locally, newest metadata first. Used by random
     * discovery to mix in videos seen in feeds, searches and related lists.
     */
    fun recentVideos(limit: Int): List<VideoItem> = runCatching {
        db.query(
            MyTubeDatabase.TABLE_VIDEOS,
            null,
            null,
            null,
            null,
            null,
            "updated_at DESC",
            limit.toString(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toVideoItem())
            }
        }
    }.getOrDefault(emptyList())

    fun searchVideos(query: String, filter: String?): List<VideoItem> = runCatching {
        val normalizedFilter = filter ?: "all"
        db.rawQuery(
            """
            SELECT v.video_id, v.title, v.uploader, v.uploader_id,
                   v.uploader_avatar_url, v.thumbnail_url, v.duration_seconds,
                   v.view_count, v.uploaded, v.uploaded_at, v.is_live,
                   v.requires_membership
            FROM ${MyTubeDatabase.TABLE_SEARCH_RESULTS} s
            JOIN ${MyTubeDatabase.TABLE_VIDEOS} v ON v.video_id = s.video_id
            WHERE s.query = ? AND s.filter = ?
            ORDER BY s.position ASC
            """.trimIndent(),
            arrayOf(query, normalizedFilter),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toVideoItem())
            }
        }
    }.getOrDefault(emptyList())

    fun searchChannels(query: String, filter: String?): List<ChannelItem> = runCatching {
        val normalizedFilter = filter ?: "all"
        db.rawQuery(
            """
            SELECT c.channel_id, c.name, c.avatar_url, c.subscriber_count, c.description
            FROM ${MyTubeDatabase.TABLE_SEARCH_CHANNELS} s
            JOIN ${MyTubeDatabase.TABLE_CHANNELS} c ON c.channel_id = s.channel_id
            WHERE s.query = ? AND s.filter = ?
            ORDER BY s.position ASC
            """.trimIndent(),
            arrayOf(query, normalizedFilter),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ChannelItem(
                            channelId = cursor.stringValue("channel_id"),
                            name = cursor.stringValue("name"),
                            avatarUrl = cursor.stringValueOrNull("avatar_url"),
                            subscriberCount = cursor.longValue("subscriber_count"),
                            description = cursor.stringValue("description"),
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    fun video(videoId: String): VideoItem? = runCatching {
        db.query(
            MyTubeDatabase.TABLE_VIDEOS,
            null,
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else cursor.toVideoItem()
        }
    }.getOrNull()

    fun channel(channelId: String): ChannelDetails? = runCatching {
        db.query(
            MyTubeDatabase.TABLE_CHANNELS,
            null,
            "channel_id = ?",
            arrayOf(channelId),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            ChannelDetails(
                channelId = cursor.stringValue("channel_id"),
                name = cursor.stringValue("name"),
                avatarUrl = cursor.stringValueOrNull("avatar_url"),
                bannerUrl = cursor.stringValueOrNull("banner_url"),
                subscriberCount = cursor.longValue("subscriber_count"),
                description = cursor.stringValue("description"),
            )
        }
    }.getOrNull()

    fun playlist(playlistId: String): PlaylistDetails? = runCatching {
        db.query(
            MyTubeDatabase.TABLE_PLAYLISTS,
            null,
            "playlist_id = ?",
            arrayOf(playlistId),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            PlaylistDetails(
                playlistId = cursor.stringValue("playlist_id"),
                name = cursor.stringValue("name"),
                uploader = cursor.stringValueOrNull("uploader"),
                uploaderId = cursor.stringValueOrNull("uploader_id"),
                thumbnailUrl = cursor.stringValueOrNull("thumbnail_url"),
                streamCount = cursor.longValue("stream_count"),
                description = cursor.stringValue("description"),
            )
        }
    }.getOrNull()

    fun comments(videoId: String): List<CommentItem> = runCatching {
        db.query(
            MyTubeDatabase.TABLE_COMMENTS,
            null,
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            "position ASC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        CommentItem(
                            commentId = cursor.stringValue("comment_id"),
                            author = cursor.stringValue("author"),
                            authorAvatarUrl = cursor.stringValueOrNull("author_avatar_url"),
                            text = cursor.stringValue("text"),
                            publishedTime = cursor.stringValueOrNull("published_time"),
                            isPinned = cursor.intValue("is_pinned") != 0,
                            publishedAt = cursor.longValueOrNull("published_at"),
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    fun commentsDisabled(videoId: String): Boolean =
        commentsState(videoId) ?: false

    fun commentsCount(videoId: String): Int? = runCatching {
        db.query(
            MyTubeDatabase.TABLE_COMMENTS_STATE,
            arrayOf("comments_count"),
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else cursor.getInt(0)
        }
    }.getOrNull()

    /** Null when no comment page was stored yet, so an empty list is not
     * mistaken for "comments are disabled". */
    fun commentsState(videoId: String): Boolean? = runCatching {
        db.query(
            MyTubeDatabase.TABLE_COMMENTS_STATE,
            arrayOf("comments_disabled"),
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else cursor.getInt(0) != 0
        }
    }.getOrNull()

    fun saveVideos(items: List<VideoItem>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEach { item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_VIDEOS,
                    null,
                    item.toValues(now),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
                val channelId = item.uploaderId?.takeIf { it.isNotBlank() }
                if (channelId != null) {
                    // A video listing carries enough channel information to
                    // keep a usable channel row before the channel page is
                    // opened; CONFLICT_IGNORE keeps fuller details intact.
                    db.insertWithOnConflict(
                        MyTubeDatabase.TABLE_CHANNELS,
                        null,
                        ContentValues().apply {
                            put("channel_id", channelId)
                            put("name", item.uploader.orEmpty())
                            put("avatar_url", item.uploaderAvatarUrl)
                            put("subscriber_count", 0)
                            put("description", "")
                            put("updated_at", now)
                        },
                        SQLiteDatabase.CONFLICT_IGNORE,
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveVideoDetails(details: VideoDetails) {
        saveVideos(listOf(details.toVideoItem()) + details.related)
        val channelId = details.uploaderId?.takeIf { it.isNotBlank() } ?: return
        // Fill in what a video listing already stored, without replacing a full
        // channel page with the shorter uploader summary.
        runCatching {
            db.execSQL(
                """
                UPDATE ${MyTubeDatabase.TABLE_CHANNELS}
                SET name = CASE WHEN name = '' THEN ? ELSE name END,
                    avatar_url = COALESCE(avatar_url, ?),
                    subscriber_count = CASE
                        WHEN subscriber_count = 0 THEN ?
                        ELSE subscriber_count
                    END
                WHERE channel_id = ?
                """.trimIndent(),
                arrayOf<Any?>(
                    details.uploader.orEmpty(),
                    details.uploaderAvatarUrl,
                    details.uploaderSubscriberCount,
                    channelId,
                ),
            )
        }
    }

    fun saveChannels(items: List<ChannelItem>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEach { item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_CHANNELS,
                    null,
                    ContentValues().apply {
                        put("channel_id", item.channelId)
                        put("name", item.name)
                        put("avatar_url", item.avatarUrl)
                        put("subscriber_count", item.subscriberCount)
                        put("description", item.description)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
                // Fill placeholders created from video listings without
                // replacing the fuller details of an opened channel page.
                db.execSQL(
                    """
                    UPDATE ${MyTubeDatabase.TABLE_CHANNELS}
                    SET name = CASE WHEN name = '' THEN ? ELSE name END,
                        avatar_url = COALESCE(avatar_url, ?),
                        subscriber_count = CASE
                            WHEN subscriber_count = 0 THEN ?
                            ELSE subscriber_count
                        END,
                        description = CASE
                            WHEN description = '' THEN ?
                            ELSE description
                        END
                    WHERE channel_id = ?
                    """.trimIndent(),
                    arrayOf<Any?>(
                        item.name,
                        item.avatarUrl,
                        item.subscriberCount,
                        item.description,
                        item.channelId,
                    ),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveChannel(details: ChannelDetails) {
        val values = ContentValues().apply {
            put("channel_id", details.channelId)
            put("name", details.name)
            put("avatar_url", details.avatarUrl)
            put("banner_url", details.bannerUrl)
            put("subscriber_count", details.subscriberCount)
            put("description", details.description)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            MyTubeDatabase.TABLE_CHANNELS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun savePlaylist(details: PlaylistDetails) {
        val values = ContentValues().apply {
            put("playlist_id", details.playlistId)
            put("name", details.name)
            put("uploader", details.uploader)
            put("uploader_id", details.uploaderId)
            put("thumbnail_url", details.thumbnailUrl)
            put("stream_count", details.streamCount)
            put("description", details.description)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            MyTubeDatabase.TABLE_PLAYLISTS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun replaceFeed(kind: String, items: List<VideoItem>) {
        saveVideos(items)
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(MyTubeDatabase.TABLE_FEED_VIDEOS, "kind = ?", arrayOf(kind))
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_FEED_VIDEOS,
                    null,
                    relationValues(
                        firstColumn = "kind",
                        firstValue = kind,
                        videoId = item.videoId,
                        position = index,
                        now = now,
                    ),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceChannelVideos(channelId: String, items: List<VideoItem>) {
        saveVideos(items)
        replaceRelations(
            table = MyTubeDatabase.TABLE_CHANNEL_VIDEOS,
            keyColumn = "channel_id",
            key = channelId,
            items = items,
        )
    }

    fun appendChannelVideos(channelId: String, items: List<VideoItem>) {
        saveVideos(items)
        appendRelations(
            table = MyTubeDatabase.TABLE_CHANNEL_VIDEOS,
            keyColumn = "channel_id",
            key = channelId,
            items = items,
        )
    }

    fun replacePlaylistVideos(playlistId: String, items: List<VideoItem>) {
        saveVideos(items)
        replaceRelations(
            table = MyTubeDatabase.TABLE_PLAYLIST_VIDEOS,
            keyColumn = "playlist_id",
            key = playlistId,
            items = items,
        )
    }

    fun appendPlaylistVideos(playlistId: String, items: List<VideoItem>) {
        saveVideos(items)
        appendRelations(
            table = MyTubeDatabase.TABLE_PLAYLIST_VIDEOS,
            keyColumn = "playlist_id",
            key = playlistId,
            items = items,
        )
    }

    fun replaceSearchResults(query: String, filter: String?, items: List<VideoItem>) {
        saveVideos(items)
        val normalizedFilter = filter ?: "all"
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                MyTubeDatabase.TABLE_SEARCH_RESULTS,
                "query = ? AND filter = ?",
                arrayOf(query, normalizedFilter),
            )
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_SEARCH_RESULTS,
                    null,
                    ContentValues().apply {
                        put("query", query)
                        put("filter", normalizedFilter)
                        put("video_id", item.videoId)
                        put("position", index)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun appendSearchResults(query: String, filter: String?, items: List<VideoItem>) {
        saveVideos(items)
        val normalizedFilter = filter ?: "all"
        val now = System.currentTimeMillis()
        val start = nextPosition(
            table = MyTubeDatabase.TABLE_SEARCH_RESULTS,
            keyColumn = "query",
            key = query,
            extraWhere = "filter = ?",
            extraArgs = arrayOf(normalizedFilter),
        )
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_SEARCH_RESULTS,
                    null,
                    ContentValues().apply {
                        put("query", query)
                        put("filter", normalizedFilter)
                        put("video_id", item.videoId)
                        put("position", start + index)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceSearchChannels(query: String, filter: String?, items: List<ChannelItem>) {
        saveChannels(items)
        val normalizedFilter = filter ?: "all"
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                MyTubeDatabase.TABLE_SEARCH_CHANNELS,
                "query = ? AND filter = ?",
                arrayOf(query, normalizedFilter),
            )
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_SEARCH_CHANNELS,
                    null,
                    ContentValues().apply {
                        put("query", query)
                        put("filter", normalizedFilter)
                        put("channel_id", item.channelId)
                        put("position", index)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun appendSearchChannels(query: String, filter: String?, items: List<ChannelItem>) {
        saveChannels(items)
        val normalizedFilter = filter ?: "all"
        val now = System.currentTimeMillis()
        val start = nextPosition(
            table = MyTubeDatabase.TABLE_SEARCH_CHANNELS,
            keyColumn = "query",
            key = query,
            extraWhere = "filter = ?",
            extraArgs = arrayOf(normalizedFilter),
        )
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_SEARCH_CHANNELS,
                    null,
                    ContentValues().apply {
                        put("query", query)
                        put("filter", normalizedFilter)
                        put("channel_id", item.channelId)
                        put("position", start + index)
                        put("updated_at", now)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceComments(
        videoId: String,
        items: List<CommentItem>,
        disabled: Boolean,
        commentsCount: Int = 0,
    ) {
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(MyTubeDatabase.TABLE_COMMENTS, "video_id = ?", arrayOf(videoId))
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_COMMENTS,
                    null,
                    item.toValues(videoId, index, now),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.insertWithOnConflict(
                MyTubeDatabase.TABLE_COMMENTS_STATE,
                null,
                ContentValues().apply {
                    put("video_id", videoId)
                    put("comments_disabled", if (disabled) 1 else 0)
                    put("comments_count", commentsCount)
                    put("updated_at", now)
                },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun appendComments(videoId: String, items: List<CommentItem>) {
        val now = System.currentTimeMillis()
        val start = nextPosition(
            table = MyTubeDatabase.TABLE_COMMENTS,
            keyColumn = "video_id",
            key = videoId,
        )
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    MyTubeDatabase.TABLE_COMMENTS,
                    null,
                    item.toValues(videoId, start + index, now),
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Removes the local pages and relational content. Video ids in
     * [keepVideoIds] belong to downloaded videos and keep their metadata and
     * comments so offline playback still has related data.
     */
    fun clear(keepVideoIds: Set<String> = emptySet()) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(MyTubeDatabase.TABLE_FEED_VIDEOS, null, null)
            db.delete(MyTubeDatabase.TABLE_CHANNEL_VIDEOS, null, null)
            db.delete(MyTubeDatabase.TABLE_PLAYLIST_VIDEOS, null, null)
            db.delete(MyTubeDatabase.TABLE_SEARCH_RESULTS, null, null)
            db.delete(MyTubeDatabase.TABLE_SEARCH_CHANNELS, null, null)
            db.delete(MyTubeDatabase.TABLE_CHANNELS, null, null)
            db.delete(MyTubeDatabase.TABLE_PLAYLISTS, null, null)
            if (keepVideoIds.isEmpty()) {
                db.delete(MyTubeDatabase.TABLE_COMMENTS, null, null)
                db.delete(MyTubeDatabase.TABLE_COMMENTS_STATE, null, null)
                db.delete(MyTubeDatabase.TABLE_VIDEOS, null, null)
            } else {
                val ids = keepVideoIds.toList()
                val placeholders = ids.joinToString(",") { "?" }
                val args = ids.toTypedArray()
                db.delete(
                    MyTubeDatabase.TABLE_COMMENTS,
                    "video_id NOT IN ($placeholders)",
                    args,
                )
                db.delete(
                    MyTubeDatabase.TABLE_COMMENTS_STATE,
                    "video_id NOT IN ($placeholders)",
                    args,
                )
                db.delete(
                    MyTubeDatabase.TABLE_VIDEOS,
                    "video_id NOT IN ($placeholders)",
                    args,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // Manual clears are rare; compact the file so deleted pages do not keep
        // occupying storage forever.
        runCatching { db.execSQL("VACUUM") }
    }

    private fun readVideos(table: String, keyColumn: String, key: String): List<VideoItem> =
        db.rawQuery(
            """
            SELECT v.video_id, v.title, v.uploader, v.uploader_id,
                   v.uploader_avatar_url, v.thumbnail_url, v.duration_seconds,
                   v.view_count, v.uploaded, v.uploaded_at, v.is_live,
                   v.requires_membership
            FROM $table t
            JOIN ${MyTubeDatabase.TABLE_VIDEOS} v ON v.video_id = t.video_id
            WHERE t.$keyColumn = ?
            ORDER BY t.position ASC
            """.trimIndent(),
            arrayOf(key),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toVideoItem())
            }
        }

    private fun replaceRelations(
        table: String,
        keyColumn: String,
        key: String,
        items: List<VideoItem>,
    ) {
        val now = System.currentTimeMillis()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete(table, "$keyColumn = ?", arrayOf(key))
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    table,
                    null,
                    relationValues(keyColumn, key, item.videoId, index, now),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun appendRelations(
        table: String,
        keyColumn: String,
        key: String,
        items: List<VideoItem>,
    ) {
        val now = System.currentTimeMillis()
        val start = nextPosition(table, keyColumn, key)
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            items.forEachIndexed { index, item ->
                db.insertWithOnConflict(
                    table,
                    null,
                    relationValues(keyColumn, key, item.videoId, start + index, now),
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun relationValues(
        firstColumn: String,
        firstValue: String,
        videoId: String,
        position: Int,
        now: Long,
    ): ContentValues = ContentValues().apply {
        put(firstColumn, firstValue)
        put("video_id", videoId)
        put("position", position)
        put("updated_at", now)
    }

    private fun nextPosition(
        table: String,
        keyColumn: String,
        key: String,
        extraWhere: String? = null,
        extraArgs: Array<String> = emptyArray(),
    ): Int {
        val where = buildString {
            append(keyColumn)
            append(" = ?")
            if (extraWhere != null) {
                append(" AND ")
                append(extraWhere)
            }
        }
        return db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM $table WHERE $where",
            arrayOf(key) + extraArgs,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    private fun VideoItem.toValues(now: Long) = ContentValues().apply {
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
        put("requires_membership", if (requiresMembership) 1 else 0)
        put("updated_at", now)
    }

    private fun CommentItem.toValues(videoId: String, position: Int, now: Long) =
        ContentValues().apply {
            put("video_id", videoId)
            put("comment_id", commentId)
            put("author", author)
            put("author_avatar_url", authorAvatarUrl)
            put("text", text)
            put("published_time", publishedTime)
            put("published_at", publishedAt)
            put("is_pinned", if (isPinned) 1 else 0)
            put("position", position)
            put("updated_at", now)
        }

    private fun VideoDetails.toVideoItem() = VideoItem(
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
    )

    private fun Cursor.toVideoItem() = VideoItem(
        videoId = stringValue("video_id"),
        title = stringValue("title"),
        uploader = stringValueOrNull("uploader"),
        uploaderId = stringValueOrNull("uploader_id"),
        uploaderAvatarUrl = stringValueOrNull("uploader_avatar_url"),
        thumbnailUrl = stringValueOrNull("thumbnail_url"),
        durationSeconds = longValue("duration_seconds"),
        viewCount = longValue("view_count"),
        uploaded = stringValueOrNull("uploaded"),
        uploadedAt = longValueOrNull("uploaded_at"),
        isLive = intValue("is_live") != 0,
        requiresMembership = intValue("requires_membership") != 0,
    )

    private fun Cursor.stringValueOrNull(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    private fun Cursor.stringValue(column: String): String =
        getString(getColumnIndexOrThrow(column))

    private fun Cursor.longValue(column: String): Long =
        getLong(getColumnIndexOrThrow(column))

    private fun Cursor.intValue(column: String): Int =
        getInt(getColumnIndexOrThrow(column))

    private fun Cursor.longValueOrNull(column: String): Long? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getLong(index)
    }
}
