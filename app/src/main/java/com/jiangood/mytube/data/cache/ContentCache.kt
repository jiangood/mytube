package com.jiangood.mytube.data.cache

import android.database.sqlite.SQLiteDatabase
import com.jiangood.mytube.data.local.MyTubeDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

data class CacheStats(
    val entries: Int = 0,
    val bytes: Long = 0L,
    val pinnedEntries: Int = 0,
    val pinnedBytes: Long = 0L,
    /** Size of the whole database file, including normalized content. */
    val databaseBytes: Long = 0L,
)

/**
 * SQLite-backed cache for YouTube content.
 *
 * Lists such as a channel's first page, search results and comments are
 * requested often but change slowly, and anonymous YouTube access is easy to
 * rate-limit. Keeping a copy locally means repeated navigation does not spend
 * any of that quota, and a stale copy can still be shown when a request fails
 * (for example after reCaptcha was triggered or while offline).
 *
 * Entries are never deleted automatically. [expiresAt] only marks how long a
 * copy is considered fresh; after that it is still returned by
 * [read] when `allowStale` is set. Only an explicit user action removes rows
 * (see [clear]), and rows pinned for downloaded videos are kept by default.
 *
 * Payloads are opaque JSON strings: the repository owns the schema. Entries are
 * scoped by key, so callers include the locale and the extractor version in the
 * key when the payload depends on them.
 */
class ContentCache(
    private val database: MyTubeDatabase,
    private val legacyDirectory: File? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    @Serializable
    private data class LegacyStoredEntry(
        val key: String,
        val savedAt: Long,
        val expiresAt: Long,
        val payload: String,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val migrationMutex = Mutex()

    @Volatile
    private var migrated = false

    /**
     * Returns the payload for [key]. Expired entries are ignored unless
     * [allowStale] is set, which callers use as an offline/last-resort
     * fallback. Expired entries are never deleted here.
     */
    suspend fun read(key: String, allowStale: Boolean = false): String? =
        withContext(Dispatchers.IO) {
            ensureMigrated()
            val now = clock()
            var payload: String? = null
            var hit = false
            database.readableDatabase.rawQuery(
                "SELECT payload, expires_at FROM ${MyTubeDatabase.TABLE_CONTENT_CACHE} " +
                    "WHERE cache_key = ?",
                arrayOf(key),
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val expiresAt = cursor.getLong(1)
                    if (expiresAt > now || allowStale) {
                        payload = cursor.getString(0)
                        hit = true
                    }
                }
            }
            if (hit) touch(key, now)
            payload
        }

    /**
     * Stores [payload]. [ttlMillis] only decides when the copy stops being
     * fresh; the row stays available for stale fallbacks afterwards.
     *
     * [kind] and [entityId] describe the payload (for example `video` and its
     * video id) so downloaded videos can pin their own rows and the cache can
     * be inspected without decoding every payload.
     */
    suspend fun write(
        key: String,
        payload: String,
        ttlMillis: Long,
        kind: String = "",
        entityId: String? = null,
        pinned: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        if (ttlMillis <= 0) return@withContext
        ensureMigrated()
        val savedAt = clock()
        val expiresAt = savedAt + ttlMillis
        val byteSize = payload.toByteArray(Charsets.UTF_8).size.toLong()
        database.writableDatabase.execSQL(
            """
            INSERT INTO ${MyTubeDatabase.TABLE_CONTENT_CACHE}(
                cache_key, kind, entity_id, payload, saved_at, expires_at,
                accessed_at, pinned, byte_size
            ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(cache_key) DO UPDATE SET
                kind = excluded.kind,
                entity_id = excluded.entity_id,
                payload = excluded.payload,
                saved_at = excluded.saved_at,
                expires_at = excluded.expires_at,
                accessed_at = excluded.accessed_at,
                pinned = CASE
                    WHEN ${MyTubeDatabase.TABLE_CONTENT_CACHE}.pinned = 1 THEN 1
                    ELSE excluded.pinned
                END,
                byte_size = excluded.byte_size
            """.trimIndent(),
            arrayOf<Any?>(
                key,
                kind,
                entityId,
                payload,
                savedAt,
                expiresAt,
                savedAt,
                if (pinned) 1 else 0,
                byteSize,
            ),
        )
    }

    /** Keeps this entry when non-pinned cache is cleared. */
    suspend fun pin(key: String) = withContext(Dispatchers.IO) {
        ensureMigrated()
        database.writableDatabase.execSQL(
            "UPDATE ${MyTubeDatabase.TABLE_CONTENT_CACHE} SET pinned = 1 WHERE cache_key = ?",
            arrayOf(key),
        )
    }

    suspend fun unpin(key: String) = withContext(Dispatchers.IO) {
        ensureMigrated()
        database.writableDatabase.execSQL(
            "UPDATE ${MyTubeDatabase.TABLE_CONTENT_CACHE} SET pinned = 0 WHERE cache_key = ?",
            arrayOf(key),
        )
    }

    /** Entity ids of rows pinned for downloaded videos. */
    suspend fun pinnedEntityIds(): Set<String> = withContext(Dispatchers.IO) {
        ensureMigrated()
        database.readableDatabase.rawQuery(
            "SELECT DISTINCT entity_id FROM ${MyTubeDatabase.TABLE_CONTENT_CACHE} " +
                "WHERE pinned = 1 AND entity_id IS NOT NULL",
            null,
        ).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    /**
     * Removes cached data. Pinned rows belong to downloaded videos and are
     * kept unless [includePinned] is set.
     */
    suspend fun clear(includePinned: Boolean = false): Int = withContext(Dispatchers.IO) {
        ensureMigrated()
        val where = if (includePinned) null else "pinned = 0"
        database.writableDatabase.delete(
            MyTubeDatabase.TABLE_CONTENT_CACHE,
            where,
            null,
        )
    }

    suspend fun stats(): CacheStats = withContext(Dispatchers.IO) {
        ensureMigrated()
        database.readableDatabase.rawQuery(
            """
            SELECT COUNT(*),
                   COALESCE(SUM(byte_size), 0),
                   COALESCE(SUM(CASE WHEN pinned = 1 THEN 1 ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN pinned = 1 THEN byte_size ELSE 0 END), 0)
            FROM ${MyTubeDatabase.TABLE_CONTENT_CACHE}
            """.trimIndent(),
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@withContext CacheStats()
            CacheStats(
                entries = cursor.getInt(0),
                bytes = cursor.getLong(1),
                pinnedEntries = cursor.getInt(2),
                pinnedBytes = cursor.getLong(3),
                databaseBytes = databaseSizeBytes(),
            )
        }
    }

    private fun databaseSizeBytes(): Long = runCatching {
        val path = database.readableDatabase.path
        listOf(File(path), File("$path-wal"), File("$path-shm"))
            .sumOf { file -> file.length() }
    }.getOrDefault(0L)

    private fun touch(key: String, now: Long) {
        // Keep last-access useful without writing on every single read.
        runCatching {
            database.writableDatabase.execSQL(
                "UPDATE ${MyTubeDatabase.TABLE_CONTENT_CACHE} " +
                    "SET accessed_at = ? WHERE cache_key = ? AND accessed_at < ?",
                arrayOf<Any?>(now, key, now - TOUCH_INTERVAL_MS),
            )
        }
    }

    private suspend fun ensureMigrated() {
        if (migrated) return
        migrationMutex.withLock {
            if (migrated) return
            withContext(Dispatchers.IO) { migrateLegacyFiles() }
            migrated = true
        }
    }

    /**
     * Imports the JSON files written by older versions into SQLite. The files
     * are only removed after the transaction committed, so an interrupted
     * upgrade can simply run the import again.
     */
    private fun migrateLegacyFiles() {
        val db = database.writableDatabase
        if (metaValue(db, MIGRATION_META) != null) return
        val directory = legacyDirectory
        val files = directory
            ?.takeIf { it.isDirectory }
            ?.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?: emptyArray()
        var imported = 0
        db.beginTransaction()
        try {
            files.forEach { file ->
                val stored = runCatching {
                    json.decodeFromString<LegacyStoredEntry>(file.readText())
                }.getOrNull() ?: return@forEach
                if (stored.key.isBlank()) return@forEach
                val parts = stored.key.split('|')
                val kind = parts.getOrNull(2).orEmpty()
                val entityId = parts.getOrNull(3)
                val byteSize = stored.payload.toByteArray(Charsets.UTF_8).size.toLong()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO ${MyTubeDatabase.TABLE_CONTENT_CACHE}(
                        cache_key, kind, entity_id, payload, saved_at, expires_at,
                        accessed_at, pinned, byte_size
                    ) VALUES(?, ?, ?, ?, ?, ?, ?, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        stored.key,
                        kind,
                        entityId,
                        stored.payload,
                        stored.savedAt,
                        stored.expiresAt,
                        stored.savedAt,
                        byteSize,
                    ),
                )
                imported++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        setMetaValue(db, MIGRATION_META, "1")
        if (imported > 0 || files.isEmpty()) {
            runCatching { directory?.deleteRecursively() }
        }
    }

    private fun metaValue(db: SQLiteDatabase, key: String): String? =
        runCatching {
            db.query(
                MyTubeDatabase.TABLE_META,
                arrayOf("meta_value"),
                "meta_key = ?",
                arrayOf(key),
                null,
                null,
                null,
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()

    private fun setMetaValue(db: SQLiteDatabase, key: String, value: String) {
        runCatching {
            db.execSQL(
                "INSERT OR REPLACE INTO ${MyTubeDatabase.TABLE_META}(meta_key, meta_value) " +
                    "VALUES(?, ?)",
                arrayOf(key, value),
            )
        }
    }

    private companion object {
        const val MIGRATION_META = "content_cache_migrated_v1"
        const val TOUCH_INTERVAL_MS = 60 * 60 * 1000L
    }
}
