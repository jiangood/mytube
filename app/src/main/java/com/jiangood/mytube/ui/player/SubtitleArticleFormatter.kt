package com.jiangood.mytube.ui.player

import com.jiangood.mytube.data.model.SubtitleCue

/**
 * Turns timed caption cues into a plain-text article made of natural Chinese
 * paragraphs. Timestamps are dropped and fragmented cues are joined back into
 * sentences, with paragraph breaks at long pauses or after a few sentences.
 */
object SubtitleArticleFormatter {

    private const val MAX_PARAGRAPH_CHARS = 360
    private const val MIN_PARAGRAPH_CHARS = 90
    private const val MAX_SENTENCES_PER_PARAGRAPH = 4
    private const val PARAGRAPH_GAP_MS = 3_000L

    private val whitespace = Regex("""\s+""")

    fun format(cues: List<SubtitleCue>): String =
        paragraphs(cues).joinToString("\n\n")

    fun paragraphs(cues: List<SubtitleCue>): List<String> {
        if (cues.isEmpty()) return emptyList()
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var sentenceCount = 0
        var previousEndMs: Long? = null
        var previousText = ""

        fun flush() {
            if (current.isNotEmpty()) {
                paragraphs.add(current.toString())
                current.clear()
                sentenceCount = 0
            }
        }

        for (cue in cues) {
            val text = normalize(cue.text)
            if (text.isEmpty() || text == previousText) continue
            previousText = text
            val gap = previousEndMs?.let { cue.startMs - it } ?: 0L
            if (current.isNotEmpty() && gap >= PARAGRAPH_GAP_MS) {
                flush()
            }
            if (current.isNotEmpty() && needsSpace(current.last(), text.first())) {
                current.append(' ')
            }
            current.append(text)
            sentenceCount += countSentenceEndings(text)
            if (current.length >= MAX_PARAGRAPH_CHARS ||
                (sentenceCount >= MAX_SENTENCES_PER_PARAGRAPH &&
                    current.length >= MIN_PARAGRAPH_CHARS)
            ) {
                flush()
            }
            previousEndMs = if (cue.endMs > cue.startMs) cue.endMs else cue.startMs
        }
        flush()
        return paragraphs
    }

    private fun normalize(text: String): String =
        whitespace.replace(text, " ").trim()

    private fun needsSpace(previous: Char, next: Char): Boolean {
        if (isChineseLike(previous) || isChineseLike(next)) return false
        if (previous in CHINESE_PUNCTUATION || next in CHINESE_PUNCTUATION) return false
        return true
    }

    private fun isChineseLike(ch: Char): Boolean {
        val code = ch.code
        return code in 0x3400..0x4DBF ||
            code in 0x4E00..0x9FFF ||
            code in 0xF900..0xFAFF ||
            code in 0x3040..0x30FF ||
            code in 0xAC00..0xD7AF
    }

    private fun countSentenceEndings(text: String): Int {
        var count = 0
        for (index in text.indices) {
            val ch = text[index]
            when (ch) {
                '。', '！', '？', '；', '…', '!', '?', ';' -> count++
                '.' -> {
                    val next = text.getOrNull(index + 1)
                    if (next == null || next.isWhitespace()) count++
                }
            }
        }
        return count
    }

    private const val CHINESE_PUNCTUATION =
        "，。、！？；：（）《》【】“”‘’…—·「」『』"
}
