package com.jiangood.mytube.data.cache

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Small two-tier cache for YouTube content.
 *
 * Lists such as a channel's first page, search results and comments are
 * requested often but change slowly, and anonymous YouTube access is easy to
 * rate-limit. Keeping a fresh copy in memory and on disk means repeated
 * navigation does not spend any of that quota, and an expired copy can still be
 * shown when a request fails (for example after reCaptcha was triggered).
 *
 * Payloads are opaque JSON strings: the repository owns the schema. Entries are
 * scoped by key, so callers include the locale and the extractor version in the
 * key when the payload depends on them.
 */
class ContentCache(
    private val directory: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private data class Entry(
        val payload: String,
        val savedAt: Long,
        val expiresAt: Long,
    )

    @Serializable
    private data class StoredEntry(
        val key: String,
        val savedAt: Long,
        val expiresAt: Long,
        val payload: String,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val memory = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > MAX_MEMORY_ENTRIES
    }

    /**
     * Returns the payload for [key]. Expired entries are ignored unless
     * [allowStale] is set, which callers use as a last-resort fallback.
     */
    suspend fun read(key: String, allowStale: Boolean = false): String? =
        withContext(Dispatchers.IO) {
            val now = clock()
            val hit = synchronized(memory) {
                val entry = memory[key]
                when {
                    entry == null -> null
                    entry.expiresAt > now -> entry.payload
                    allowStale && now - entry.savedAt <= MAX_STALE_AGE_MS -> entry.payload
                    else -> {
                        memory.remove(key)
                        null
                    }
                }
            }
            if (hit != null) return@withContext hit

            val stored = readDisk(key) ?: return@withContext null
            val fresh = stored.expiresAt > now
            val staleButAllowed =
                allowStale && now - stored.savedAt <= MAX_STALE_AGE_MS
            if (!fresh && !staleButAllowed) {
                deleteDisk(key)
                return@withContext null
            }
            synchronized(memory) {
                memory[key] = Entry(stored.payload, stored.savedAt, stored.expiresAt)
            }
            stored.payload
        }

    suspend fun write(key: String, payload: String, ttlMillis: Long) =
        withContext(Dispatchers.IO) {
            if (ttlMillis <= 0) return@withContext
            val savedAt = clock()
            val entry = Entry(payload, savedAt, savedAt + ttlMillis)
            synchronized(memory) {
                memory[key] = entry
            }
            writeDisk(key, entry)
            pruneIfNeeded()
        }

    suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(memory) {
            memory.clear()
        }
        directory.listFiles()?.forEach { file -> runCatching { file.delete() } }
    }

    private fun readDisk(key: String): Entry? = runCatching {
        val file = fileFor(key)
        if (!file.isFile) return@runCatching null
        val stored = json.decodeFromString<StoredEntry>(file.readText())
        if (stored.key != key) return@runCatching null
        Entry(stored.payload, stored.savedAt, stored.expiresAt)
    }.getOrNull()

    private fun writeDisk(key: String, entry: Entry) {
        runCatching {
            if (!directory.isDirectory && !directory.mkdirs()) return@runCatching
            val target = fileFor(key)
            val temp = File.createTempFile("entry", ".tmp", directory)
            temp.writeText(
                json.encodeToString(
                    StoredEntry(key, entry.savedAt, entry.expiresAt, entry.payload),
                ),
            )
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText())
                temp.delete()
            }
        }
    }

    private fun deleteDisk(key: String) {
        runCatching { fileFor(key).delete() }
    }

    /**
     * Keeps the cache bundle bounded. Only runs after a write, and only when
     * the number of entries exceeds the cap, so the common path stays cheap.
     */
    private fun pruneIfNeeded() {
        runCatching {
            val files = directory.listFiles { file ->
                file.isFile && file.name.endsWith(".json")
            } ?: return
            if (files.size <= MAX_DISK_ENTRIES) return
            files.sortBy { it.lastModified() }
            val excess = files.size - PRUNE_TARGET_ENTRIES
            files.take(excess).forEach { file -> file.delete() }
        }
    }

    /** Hashed names keep the directory flat and avoid invalid path characters. */
    private fun fileFor(key: String): File = File(directory, sha256(key) + ".json")

    private companion object {
        const val MAX_MEMORY_ENTRIES = 64
        const val MAX_DISK_ENTRIES = 300
        const val PRUNE_TARGET_ENTRIES = 200

        /** Expired entries are still usable as a fallback for one week. */
        const val MAX_STALE_AGE_MS = 7L * 24 * 60 * 60 * 1000

        fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                digest.forEach { byte ->
                    val unsigned = byte.toInt() and 0xFF
                    append(HEX[unsigned ushr 4])
                    append(HEX[unsigned and 0x0F])
                }
            }
        }

        const val HEX = "0123456789abcdef"
    }
}
