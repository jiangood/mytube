package com.jiangood.mytube.util

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

/**
 * Chooses the subtitle target language (Simplified Chinese or English) and
 * builds YouTube translated-caption URLs. YouTube's timedtext endpoint accepts
 * a `tlang` query parameter to machine-translate any caption track.
 */
object SubtitleLanguage {
    const val SIMPLIFIED_CHINESE = "zh-Hans"
    const val ENGLISH = "en"

    fun targetFor(localeTag: String?): String {
        val language = localeTag.orEmpty()
            .substringBefore('-')
            .substringBefore('_')
            .lowercase(Locale.ROOT)
        return if (language == "zh") SIMPLIFIED_CHINESE else ENGLISH
    }

    fun preferredBase(target: String): String {
        val normalized = target.lowercase(Locale.ROOT)
        return if (normalized.startsWith("zh")) "zh" else normalized.substringBefore('-')
    }

    fun matches(trackLanguage: String?, target: String): Boolean {
        val code = trackLanguage?.lowercase(Locale.ROOT)?.replace('_', '-') ?: return false
        val wanted = target.lowercase(Locale.ROOT)
        return when (wanted) {
            // Traditional tracks are translated to Simplified Chinese instead of
            // being shown as-is.
            "zh-hans" -> code == "zh" ||
                code.startsWith("zh-hans") ||
                code == "zh-cn" ||
                code == "zh-sg"
            "en" -> code == "en" || code.startsWith("en-")
            else -> code == wanted || code.startsWith("$wanted-")
        }
    }

    fun translatedUrl(contentUrl: String, target: String): String {
        val parsed = contentUrl.toHttpUrlOrNull()
        if (parsed != null) {
            return parsed.newBuilder()
                .setQueryParameter("tlang", target)
                .build()
                .toString()
        }
        val base = contentUrl.replace(Regex("[?&]tlang=[^&]*"), "")
        val separator = if ('?' in base) '&' else '?'
        return "$base${separator}tlang=$target"
    }
}
