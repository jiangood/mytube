package com.jiangood.mytube.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Single SQLite database for everything the app keeps on the device.
 *
 * Content that used to be JSON files in the cache directory now lives in
 * [TABLE_CONTENT_CACHE], and the library that used to be a single DataStore
 * preference is stored in typed tables so channels, videos and progress can be
 * queried directly. The database is the source of truth: cache entries are not
 * removed when they expire, they simply become stale fallbacks that are still
 * useful offline.
 */
class MyTubeDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    init {
        // Reads (search, feed, player) and background cache writes happen at
        // the same time; WAL keeps them from blocking each other.
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CONTENT_CACHE (
                cache_key TEXT PRIMARY KEY NOT NULL,
                kind TEXT NOT NULL DEFAULT '',
                entity_id TEXT,
                payload TEXT NOT NULL,
                saved_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                accessed_at INTEGER NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0,
                byte_size INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_content_cache_kind_entity " +
                "ON $TABLE_CONTENT_CACHE(kind, entity_id)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_content_cache_pinned " +
                "ON $TABLE_CONTENT_CACHE(pinned, expires_at)",
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LIBRARY_VIDEOS (
                kind TEXT NOT NULL,
                video_id TEXT NOT NULL,
                title TEXT NOT NULL,
                uploader TEXT,
                uploader_id TEXT,
                uploader_avatar_url TEXT,
                thumbnail_url TEXT,
                duration_seconds INTEGER NOT NULL DEFAULT 0,
                view_count INTEGER NOT NULL DEFAULT 0,
                uploaded TEXT,
                uploaded_at INTEGER,
                is_live INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(kind, video_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LIBRARY_CHANNELS (
                kind TEXT NOT NULL,
                channel_id TEXT NOT NULL,
                name TEXT NOT NULL,
                avatar_url TEXT,
                subscriber_count INTEGER NOT NULL DEFAULT 0,
                subscribed_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(kind, channel_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYBACK_PROGRESS (
                video_id TEXT PRIMARY KEY NOT NULL,
                position_ms INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_WATCH_HISTORY (
                video_id TEXT PRIMARY KEY NOT NULL,
                watched_at INTEGER NOT NULL,
                title TEXT NOT NULL DEFAULT '',
                uploader TEXT,
                uploader_id TEXT,
                uploader_avatar_url TEXT,
                thumbnail_url TEXT,
                duration_seconds INTEGER NOT NULL DEFAULT 0,
                view_count INTEGER NOT NULL DEFAULT 0,
                uploaded TEXT,
                uploaded_at INTEGER,
                is_live INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_META (
                meta_key TEXT PRIMARY KEY NOT NULL,
                meta_value TEXT NOT NULL
            )
            """.trimIndent(),
        )

        // Normalized content. Every page fetched from YouTube is mirrored here
        // so screens can render from the local database before (or instead of)
        // hitting the network.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_VIDEOS (
                video_id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL DEFAULT '',
                uploader TEXT,
                uploader_id TEXT,
                uploader_avatar_url TEXT,
                thumbnail_url TEXT,
                duration_seconds INTEGER NOT NULL DEFAULT 0,
                view_count INTEGER NOT NULL DEFAULT 0,
                uploaded TEXT,
                uploaded_at INTEGER,
                is_live INTEGER NOT NULL DEFAULT 0,
                requires_membership INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CHANNELS (
                channel_id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL DEFAULT '',
                avatar_url TEXT,
                banner_url TEXT,
                subscriber_count INTEGER NOT NULL DEFAULT 0,
                description TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CHANNEL_VIDEOS (
                channel_id TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(channel_id, video_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_channel_videos_position " +
                "ON $TABLE_CHANNEL_VIDEOS(channel_id, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYLISTS (
                playlist_id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL DEFAULT '',
                uploader TEXT,
                uploader_id TEXT,
                thumbnail_url TEXT,
                stream_count INTEGER NOT NULL DEFAULT 0,
                description TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYLIST_VIDEOS (
                playlist_id TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(playlist_id, video_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_playlist_videos_position " +
                "ON $TABLE_PLAYLIST_VIDEOS(playlist_id, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_FEED_VIDEOS (
                kind TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(kind, video_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_feed_videos_position " +
                "ON $TABLE_FEED_VIDEOS(kind, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SEARCH_RESULTS (
                query TEXT NOT NULL,
                filter TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(query, filter, video_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_search_results_position " +
                "ON $TABLE_SEARCH_RESULTS(query, filter, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SEARCH_CHANNELS (
                query TEXT NOT NULL,
                filter TEXT NOT NULL,
                channel_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(query, filter, channel_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_search_channels_position " +
                "ON $TABLE_SEARCH_CHANNELS(query, filter, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_COMMENTS (
                video_id TEXT NOT NULL,
                comment_id TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                author_avatar_url TEXT,
                text TEXT NOT NULL DEFAULT '',
                published_time TEXT,
                published_at INTEGER,
                is_pinned INTEGER NOT NULL DEFAULT 0,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(video_id, comment_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_comments_position " +
                "ON $TABLE_COMMENTS(video_id, position)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_COMMENTS_STATE (
                video_id TEXT PRIMARY KEY NOT NULL,
                comments_disabled INTEGER NOT NULL DEFAULT 0,
                comments_count INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 2 added the relational content tables used for local-first
        // screens. The CREATE statements are idempotent, so running onCreate
        // creates only what an older database is missing.
        if (oldVersion < 2) onCreate(db)
        // Version 3 drops the watch history feature; remove the rows older
        // versions left behind.
        if (oldVersion < 3) {
            db.delete(TABLE_LIBRARY_VIDEOS, "kind = ?", arrayOf("history"))
        }
        // Version 4 drops the channel blacklist; remove the rows older versions
        // left behind.
        if (oldVersion < 4) {
            db.delete(TABLE_LIBRARY_CHANNELS, "kind = ?", arrayOf("blocked"))
        }
        // Version 5 stores the total comment count next to the disabled flag
        // so it can be shown without fetching a fresh comment page.
        if (oldVersion in 2 until 5) {
            db.execSQL(
                "ALTER TABLE $TABLE_COMMENTS_STATE " +
                    "ADD COLUMN comments_count INTEGER NOT NULL DEFAULT 0",
            )
        }
        // Version 6 remembers which videos need a paid channel membership.
        if (oldVersion < 6) {
            db.execSQL(
                "ALTER TABLE $TABLE_VIDEOS " +
                    "ADD COLUMN requires_membership INTEGER NOT NULL DEFAULT 0",
            )
        }
        // Version 7 records playback history separately from resume progress,
        // so finished videos stay hidden from the home feed. Existing progress
        // rows are migrated as watched entries.
        if (oldVersion < 7) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_WATCH_HISTORY (
                    video_id TEXT PRIMARY KEY NOT NULL,
                    watched_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO $TABLE_WATCH_HISTORY (video_id, watched_at)
                SELECT video_id, updated_at FROM $TABLE_PLAYBACK_PROGRESS
                """.trimIndent(),
            )
        }
        // Version 8 keeps the metadata needed to render the playback history
        // panel without looking up every video again.
        if (oldVersion < 8) {
            listOf(
                "title TEXT NOT NULL DEFAULT ''",
                "uploader TEXT",
                "uploader_id TEXT",
                "uploader_avatar_url TEXT",
                "thumbnail_url TEXT",
                "duration_seconds INTEGER NOT NULL DEFAULT 0",
                "view_count INTEGER NOT NULL DEFAULT 0",
                "uploaded TEXT",
                "uploaded_at INTEGER",
                "is_live INTEGER NOT NULL DEFAULT 0",
            ).forEach { column ->
                db.execSQL(
                    "ALTER TABLE $TABLE_WATCH_HISTORY ADD COLUMN $column",
                )
            }
        }
        // Version 9 caches channel search results alongside video results.
        if (oldVersion < 9) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_SEARCH_CHANNELS (
                    query TEXT NOT NULL,
                    filter TEXT NOT NULL,
                    channel_id TEXT NOT NULL,
                    position INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(query, filter, channel_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_search_channels_position " +
                    "ON $TABLE_SEARCH_CHANNELS(query, filter, position)",
            )
        }
    }

    companion object {
        const val TABLE_CONTENT_CACHE = "content_cache"
        const val TABLE_LIBRARY_VIDEOS = "library_videos"
        const val TABLE_LIBRARY_CHANNELS = "library_channels"
        const val TABLE_PLAYBACK_PROGRESS = "playback_progress"
        const val TABLE_WATCH_HISTORY = "watch_history"
        const val TABLE_META = "app_meta"
        const val TABLE_VIDEOS = "videos"
        const val TABLE_CHANNELS = "channels"
        const val TABLE_CHANNEL_VIDEOS = "channel_videos"
        const val TABLE_PLAYLISTS = "playlists"
        const val TABLE_PLAYLIST_VIDEOS = "playlist_videos"
        const val TABLE_FEED_VIDEOS = "feed_videos"
        const val TABLE_SEARCH_RESULTS = "search_results"
        const val TABLE_SEARCH_CHANNELS = "search_channels"
        const val TABLE_COMMENTS = "comments"
        const val TABLE_COMMENTS_STATE = "comments_state"

        private const val DATABASE_NAME = "mytube.db"
        private const val DATABASE_VERSION = 9

        @Volatile
        private var instance: MyTubeDatabase? = null

        fun get(context: Context): MyTubeDatabase =
            instance ?: synchronized(this) {
                instance ?: MyTubeDatabase(context).also { instance = it }
            }
    }
}
