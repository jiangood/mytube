package com.jiangood.mytube.ai

import com.jiangood.mytube.data.model.VideoDetails

/**
 * Builds the messages sent to the model. Kept free of Android APIs so the
 * prompt rules are easy to unit test.
 */
object SummaryPrompt {

    const val MAX_TRANSCRIPT_CHARS = 12_000
    const val MAX_DESCRIPTION_CHARS = 4_000

    fun build(
        details: VideoDetails,
        transcript: String,
    ): List<ChatMessage> {
        val system = """
            You are a video summarizer.
            Summarize only the information given in the video metadata, description and transcript.
            Write in Simplified Chinese.
            Lead with the key viewpoints instead of a generic overview: first list 3 to 6 short numbered points under the label "核心观点：".
            Then list 2 to 4 supporting facts, examples or concrete details from the material under the label "事实与细节：".
            Keep every point specific and grounded in the material; do not repeat yourself or invent facts or timestamps.
            If there is not enough information, say so briefly.
            Return plain text only; do not use markdown headings or asterisks.
        """.trimIndent()

        val user = buildString {
            appendMetadata(details)
            val description = details.description.trim()
            if (description.isNotEmpty()) {
                appendLine()
                appendLine("Description:")
                appendLine(description)
            }
            val transcriptText = transcript.trim()
            if (transcriptText.isNotEmpty()) {
                appendLine()
                appendLine("Transcript:")
                appendLine(transcriptText)
            }
        }.trim()

        return listOf(
            ChatMessage("system", system),
            ChatMessage("user", user),
        )
    }

    /**
     * Splits a long transcript into context-sized parts without discarding the
     * later captions. Prefers line or sentence boundaries so words are not cut
     * in the middle.
     */
    fun chunkTranscript(
        transcript: String,
        maxChars: Int = MAX_TRANSCRIPT_CHARS,
    ): List<String> {
        val text = transcript.trim()
        if (text.isEmpty()) return emptyList()
        require(maxChars > 0) { "maxChars must be positive" }
        if (text.length <= maxChars) return listOf(text)

        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val limit = minOf(start + maxChars, text.length)
            var end = limit
            if (limit < text.length) {
                val window = text.substring(start, limit)
                val boundary = window.lastIndexOfAny(CHUNK_BOUNDARIES)
                if (boundary >= maxChars / 2) {
                    end = start + boundary + 1
                }
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) chunks.add(piece)
            start = end
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return chunks
    }

    /** Prompt for summarizing one transcript chunk before the final combine. */
    fun buildChunk(
        details: VideoDetails,
        chunk: String,
        index: Int,
        total: Int,
    ): List<ChatMessage> {
        val system = """
            You are a video summarizer.
            This is part $index of $total of a longer video transcript.
            Extract the key viewpoints and supporting facts from this part only.
            Write in Simplified Chinese as short numbered points.
            Do not invent facts or timestamps.
            Return plain text only; do not use markdown headings or asterisks.
        """.trimIndent()

        val user = buildString {
            appendMetadata(details)
            appendLine()
            appendLine("Transcript part $index of $total:")
            appendLine(chunk.trim())
        }.trim()

        return listOf(
            ChatMessage("system", system),
            ChatMessage("user", user),
        )
    }

    /** Final prompt that combines chunk summaries into the user-facing summary. */
    fun buildCombine(
        details: VideoDetails,
        chunkSummaries: List<String>,
    ): List<ChatMessage> {
        val system = """
            You are a video summarizer.
            Combine the partial transcript summaries into one coherent summary of the whole video.
            Use only the information given in the video metadata, description and partial summaries.
            Write in Simplified Chinese.
            Lead with the key viewpoints instead of a generic overview: first list 3 to 6 short numbered points under the label "核心观点：".
            Then list 2 to 4 supporting facts, examples or concrete details from the material under the label "事实与细节：".
            Keep every point specific and grounded in the material; do not repeat yourself or invent facts or timestamps.
            If there is not enough information, say so briefly.
            Return plain text only; do not use markdown headings or asterisks.
        """.trimIndent()

        val user = buildString {
            appendMetadata(details)
            val description = details.description.trim()
            if (description.isNotEmpty()) {
                appendLine()
                appendLine("Description:")
                appendLine(description)
            }
            appendLine()
            appendLine("Partial summaries:")
            chunkSummaries.forEachIndexed { index, summary ->
                appendLine("Part ${index + 1}:")
                appendLine(summary.trim())
            }
        }.trim()

        return listOf(
            ChatMessage("system", system),
            ChatMessage("user", user),
        )
    }

    private fun StringBuilder.appendMetadata(details: VideoDetails) {
        appendLine("Title: ${details.title.ifBlank { "(unknown)" }}")
        details.uploader?.takeIf { it.isNotBlank() }?.let { appendLine("Channel: $it") }
        if (details.durationSeconds > 0) {
            appendLine("Duration: ${formatDuration(details.durationSeconds)}")
        }
    }

    internal fun truncate(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars).trimEnd() + "\n…"
    }

    private fun formatDuration(seconds: Long): String {
        val total = seconds.coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val secs = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, secs)
        } else {
            "%d:%02d".format(minutes, secs)
        }
    }

    private val CHUNK_BOUNDARIES = charArrayOf(
        '\n', '。', '！', '？', '.', '!', '?', '；', ';', '，', ',', ' ',
    )
}
