package com.jiangood.mytube.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.net.URLDecoder

/**
 * Disk cache for streamed video and audio.
 *
 * Media3 caches progressive streams while they play, so watching a video
 * again does not download the same bytes from YouTube. The cache is bounded
 * to [MAX_BYTES] with a simple least-recently-used eviction policy; older
 * videos are dropped automatically once the limit is reached.
 */
@OptIn(UnstableApi::class)
object VideoCache {

    const val MAX_BYTES: Long = 512L * 1024L * 1024L
    private const val CACHE_DIR = "video-cache"

    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: create(context.applicationContext).also { cache = it }
        }
    }

    private fun create(context: Context): SimpleCache {
        val directory = File(context.cacheDir, CACHE_DIR)
        if (!directory.exists()) directory.mkdirs()
        return SimpleCache(
            directory,
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    fun sizeBytes(context: Context): Long =
        runCatching { get(context).cacheSpace }.getOrDefault(0L)

    fun clear(context: Context) {
        runCatching {
            val current = get(context)
            current.keys.toList().forEach(current::removeResource)
        }
    }
}

/**
 * Builds a stable cache key for a progressive YouTube stream.
 *
 * Stream URLs are signed and their query parameters change every time the
 * extractor resolves them, so the URL itself cannot be used as the key.
 * The video id, track kind and `itag` (plus the audio track markers) identify
 * the same bytes across resolutions.
 */
internal fun streamCacheKey(videoId: String?, kind: String, url: String): String? {
    if (videoId.isNullOrBlank()) return null
    if (!url.startsWith("http://", ignoreCase = true) &&
        !url.startsWith("https://", ignoreCase = true)
    ) {
        return null
    }
    val query = url.substringBefore('#').substringAfter('?', missingDelimiterValue = "")
    if (query.isEmpty()) return null
    val params = query.split('&').mapNotNull { part ->
        val separator = part.indexOf('=')
        if (separator <= 0) return@mapNotNull null
        decode(part.substring(0, separator)) to decode(part.substring(separator + 1))
    }.toMap()
    val itag = params["itag"]?.takeIf { it.isNotBlank() } ?: return null
    return buildString {
        append("yt|").append(videoId).append('|').append(kind).append('|').append(itag)
        listOf("mime", "lang", "xtags").forEach { name ->
            params[name]?.takeIf { it.isNotBlank() }?.let { value ->
                append('|').append(name).append('=').append(value)
            }
        }
    }
}

private fun decode(value: String): String =
    runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
