package com.jiangood.mytube.util

import android.icu.text.Transliterator
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem

/**
 * Converts Traditional Chinese text to Simplified Chinese with the ICU
 * transliterator that ships with Android, so no extra font or dictionary is
 * needed.
 */
object ChineseText {

    private val transliterator: Transliterator by lazy {
        Transliterator.getInstance("Traditional-Simplified")
    }

    private val han = Regex("\\p{IsHan}")
    private val kana = Regex("[\\u3040-\\u30FF]")
    private val htmlTag = Regex("<[^>]*>")

    /**
     * Simplified Chinese passes through unchanged. Text that looks Japanese is
     * left alone so kanji in Japanese comments are not rewritten.
     */
    fun toSimplified(text: String): String {
        if (text.isEmpty() || !han.containsMatchIn(text) || kana.containsMatchIn(text)) {
            return text
        }
        return synchronized(transliterator) {
            runCatching { transliterator.transliterate(text) }.getOrDefault(text)
        }
    }

    /**
     * Converts only the text nodes of a small HTML snippet, leaving tags and
     * attribute values (such as link targets) untouched.
     */
    fun htmlToSimplified(html: String): String {
        if (html.isEmpty() || !han.containsMatchIn(html)) return html
        val result = StringBuilder(html.length)
        var position = 0
        htmlTag.findAll(html).forEach { match ->
            result.append(toSimplified(html.substring(position, match.range.first)))
            result.append(match.value)
            position = match.range.last + 1
        }
        result.append(toSimplified(html.substring(position)))
        return result.toString()
    }
}

/** Video titles from YouTube are often Traditional Chinese; show them simplified. */
fun VideoItem.withSimplifiedTitle(): VideoItem =
    if (title.isEmpty()) this else copy(title = ChineseText.toSimplified(title))

fun VideoDetails.withSimplifiedTitle(): VideoDetails = copy(
    title = ChineseText.toSimplified(title),
    related = related.map { it.withSimplifiedTitle() },
)
