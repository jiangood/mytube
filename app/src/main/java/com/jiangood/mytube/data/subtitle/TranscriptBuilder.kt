package com.jiangood.mytube.data.subtitle

import com.jiangood.mytube.util.Formats

data class SubtitleParagraph(
    val startSeconds: Long,
    val text: String,
)

/**
 * Groups caption cues into readable paragraphs. The player's transcript
 * popup reuses this so auto-generated captions do not appear as a wall of
 * one-line cues.
 */
object TranscriptBuilder {

    private const val MAX_PARAGRAPH_CHARS = 420
    private const val MAX_GAP_MS = 2_600L

    private val sentenceEnd = charArrayOf('.', '!', '?', '。', '！', '？', '…', '；', ';')

    fun toParagraphs(cues: List<SubtitleCue>): List<SubtitleParagraph> {
        val paragraphs = mutableListOf<SubtitleParagraph>()
        var startMs = 0L
        var lastEndMs = 0L
        var builder = StringBuilder()

        fun flush() {
            val text = builder.toString().trim()
            if (text.isNotEmpty()) {
                paragraphs += SubtitleParagraph(startMs / 1000, text)
            }
            builder = StringBuilder()
        }

        for (cue in cues) {
            val text = cue.text.trim()
            if (text.isEmpty()) continue
            if (builder.isNotEmpty()) {
                val gap = cue.startMs - lastEndMs
                val projected = builder.length + text.length + 1
                val ended = builder.lastOrNull()?.let { it in sentenceEnd } == true
                if (gap > MAX_GAP_MS || projected > MAX_PARAGRAPH_CHARS) {
                    flush()
                } else if (ended && gap > 1_200 && builder.length >= 120) {
                    flush()
                }
            }
            if (builder.isEmpty()) {
                startMs = cue.startMs
            } else if (needsSpace(builder.last(), text.first())) {
                builder.append(' ')
            }
            builder.append(text)
            lastEndMs = cue.endMs.coerceAtLeast(cue.startMs)
        }
        flush()
        return paragraphs
    }

    fun plainText(title: String, paragraphs: List<SubtitleParagraph>): String {
        val builder = StringBuilder()
        if (title.isNotBlank()) builder.append(title).append("\n\n")
        paragraphs.forEach { paragraph ->
            val timestamp = Formats.duration(paragraph.startSeconds)
            if (timestamp.isNotEmpty()) builder.append(timestamp).append("  ")
            builder.append(paragraph.text).append("\n\n")
        }
        return builder.toString().trim()
    }

    private fun needsSpace(previous: Char, next: Char): Boolean {
        if (previous.isCjk() && next.isCjk()) return false
        if (next in CJK_PUNCTUATION) return false
        if (previous in CJK_OPENERS) return false
        return true
    }

    private fun Char.isCjk(): Boolean = this in '\u3000'..'\u9fff' ||
        this in '\uac00'..'\ud7af' ||
        this in '\uff00'..'\uffef'

    private const val CJK_PUNCTUATION = "，。！？、；：）】」』”’…"
    private const val CJK_OPENERS = "（【「『“‘"
}
