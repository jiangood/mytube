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
        transcript: String?,
        languageTag: String,
    ): List<ChatMessage> {
        val language = summaryLanguage(languageTag)
        val system = """
            You are a video summarizer.
            Summarize only the information given in the video metadata, description and transcript.
            Write in $language.
            Start with a one or two sentence overview, then list 3 to 6 short bullet points with the key ideas.
            Do not invent facts or timestamps. If there is not enough information, say so briefly.
            Return plain text only; do not use markdown headings.
        """.trimIndent()

        val user = buildString {
            appendLine("Title: ${details.title.ifBlank { "(unknown)" }}")
            details.uploader?.takeIf { it.isNotBlank() }?.let { appendLine("Channel: $it") }
            if (details.durationSeconds > 0) {
                appendLine("Duration: ${formatDuration(details.durationSeconds)}")
            }
            val description = details.description.trim()
            if (description.isNotEmpty()) {
                appendLine()
                appendLine("Description:")
                appendLine(truncate(description, MAX_DESCRIPTION_CHARS))
            }
            val transcriptText = transcript.orEmpty().trim()
            if (transcriptText.isNotEmpty()) {
                appendLine()
                appendLine("Transcript:")
                appendLine(truncate(transcriptText, MAX_TRANSCRIPT_CHARS))
            } else if (description.isEmpty()) {
                appendLine()
                appendLine("No description or transcript is available.")
            }
        }.trim()

        return listOf(
            ChatMessage("system", system),
            ChatMessage("user", user),
        )
    }

    fun summaryLanguage(languageTag: String): String {
        val language = languageTag.substringBefore('-').lowercase()
        return when (language) {
            "zh" -> "Simplified Chinese"
            "en" -> "English"
            else -> "English"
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
}
