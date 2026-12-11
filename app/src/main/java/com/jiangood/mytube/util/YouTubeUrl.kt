package com.jiangood.mytube.util

import android.net.Uri
import androidx.core.net.toUri

object YouTubeUrl {

    private val idPattern = Regex("[A-Za-z0-9_-]{11}")
    private val urlPattern = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val expirePattern = Regex("[?&]expire=(\\d+)")

    /**
     * Expiry of a signed media URL (googlevideo) in epoch milliseconds, taken
     * from its `expire` query parameter. Returns `null` for URLs without one.
     */
    fun mediaUrlExpiry(url: String?): Long? {
        val seconds = url
            ?.let { expirePattern.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
            ?: return null
        if (seconds <= 0L) return null
        return seconds * 1_000L
    }

    fun videoId(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (looksLikeId(raw)) return raw
        val uri = parseUrl(raw) ?: return null
        val host = uri.host?.lowercase()
        return when {
            isShortHost(host) ->
                uri.pathSegments.firstOrNull()?.takeIf(::looksLikeId)
            isVideoHost(host) -> {
                uri.getQueryParameter("v")?.takeIf(::looksLikeId)
                    ?: uri.pathSegments.let { segments ->
                        if (segments.firstOrNull() in setOf("shorts", "live", "embed")) {
                            segments.getOrNull(1)?.takeIf(::looksLikeId)
                        } else {
                            null
                        }
                    }
            }
            else -> null
        }
    }

    fun isYouTubeUrl(text: String?): Boolean {
        val host = parseUrl(text?.trim().orEmpty())?.host?.lowercase() ?: return false
        return isShortHost(host) || isVideoHost(host)
    }

    fun playlistId(text: String?): String? = parseUrl(text?.trim().orEmpty())
        ?.getQueryParameter("list")
        ?.takeIf { it.isNotBlank() }

    fun channelId(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = raw.toUri()
            val segments = uri.pathSegments
            when {
                segments.firstOrNull() == "channel" -> segments.getOrNull(1)
                uri.host?.endsWith("youtu.be") == false &&
                    segments.firstOrNull() == "c" -> segments.getOrNull(1)
                segments.firstOrNull() == "user" -> segments.getOrNull(1)
                segments.firstOrNull()?.startsWith("@") == true -> segments.first()
                else -> null
            }
        }.getOrNull()
    }

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    fun channelUrl(channelId: String): String {
        val raw = channelId.trim()
        return when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("@") -> "https://www.youtube.com/$raw"
            raw.startsWith("channel/") ||
                raw.startsWith("user/") ||
                raw.startsWith("c/") -> "https://www.youtube.com/$raw"
            else -> "https://www.youtube.com/channel/$raw"
        }
    }

    private fun parseUrl(raw: String): Uri? {
        if (raw.isEmpty()) return null
        val matched = urlPattern.find(raw)?.value
            ?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '"', '\'')
        val candidate = matched ?: raw.takeIf { it.none(Char::isWhitespace) } ?: return null
        val normalized = if (candidate.startsWith("http://", true) ||
            candidate.startsWith("https://", true)
        ) {
            candidate
        } else {
            "https://$candidate"
        }
        return runCatching { normalized.toUri() }.getOrNull()
    }

    private fun isShortHost(host: String?) =
        host == "youtu.be" || host?.endsWith(".youtu.be") == true

    private fun isVideoHost(host: String?) =
        host == "youtube.com" ||
            host?.endsWith(".youtube.com") == true ||
            host == "youtube-nocookie.com" ||
            host?.endsWith(".youtube-nocookie.com") == true

    private fun looksLikeId(value: String) = idPattern.matches(value)
}
