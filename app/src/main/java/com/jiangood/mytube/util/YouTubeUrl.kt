package com.jiangood.mytube.util

import android.net.Uri

object YouTubeUrl {

    private val videoIdPattern = Regex("([A-Za-z0-9_-]{11})")

    fun videoId(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = Uri.parse(raw)
            when {
                uri.host?.endsWith("youtu.be") == true ->
                    uri.pathSegments.firstOrNull()?.takeIf(::looksLikeId)
                uri.host?.contains("youtube.com") == true -> {
                    val v = uri.getQueryParameter("v")
                    if (v != null && looksLikeId(v)) {
                        v
                    } else {
                        val first = uri.pathSegments.firstOrNull()
                        if (first == "shorts" || first == "live" || first == "embed") {
                            uri.pathSegments.getOrNull(1)?.takeIf(::looksLikeId)
                        } else {
                            null
                        }
                    }
                }
                else -> videoIdPattern.find(raw)?.value?.takeIf(::looksLikeId)
            }
        }.getOrNull()
    }

    fun playlistId(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { Uri.parse(raw).getQueryParameter("list") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    fun channelId(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = Uri.parse(raw)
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

    private fun looksLikeId(value: String) = value.matches(Regex("[A-Za-z0-9_-]{11}"))
}
