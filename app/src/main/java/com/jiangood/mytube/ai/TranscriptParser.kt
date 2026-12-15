package com.jiangood.mytube.ai

/**
 * Normalizes subtitle payloads (VTT, SRT, TTML and YouTube XML captions) into
 * plain transcript text suitable for the summary prompt.
 */
object TranscriptParser {

    private val cueTiming = Regex("-->")
    private val tag = Regex("<[^>]+>")
    private val ttmlBlock = Regex(
        """<(?:p|text)\b[^>]*>(.*?)</(?:p|text)>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val entity = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")
    private val whitespace = Regex("""\s+""")

    fun parse(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val normalized = when {
            text.contains("WEBVTT", ignoreCase = true) ||
                text.lineSequence().any { it.contains("-->") } -> parseCues(text)
            text.contains("<tt", ignoreCase = true) ||
                text.contains("<p ", ignoreCase = true) ||
                text.contains("<p>", ignoreCase = true) ||
                text.contains("<text", ignoreCase = true) -> parseXmlCues(text)
            else -> clean(text)
        }
        return normalized
    }

    private fun parseCues(raw: String): String {
        val parts = mutableListOf<String>()
        var collecting = false
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.contains(cueTiming) -> collecting = true
                trimmed.isEmpty() -> collecting = false
                collecting && !trimmed.startsWith("NOTE") -> {
                    val cue = clean(trimmed)
                    if (cue.isNotEmpty() && parts.lastOrNull() != cue) {
                        parts.add(cue)
                    }
                }
            }
        }
        return parts.joinToString(" ")
    }

    private fun parseXmlCues(raw: String): String {
        val parts = mutableListOf<String>()
        ttmlBlock.findAll(raw).forEach { match ->
            val cue = clean(
                match.groupValues[1].replace(
                    Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE),
                    " ",
                ),
            )
            if (cue.isNotEmpty() && parts.lastOrNull() != cue) {
                parts.add(cue)
            }
        }
        if (parts.isEmpty()) return clean(raw)
        return parts.joinToString(" ")
    }

    private fun clean(value: String): String {
        val withoutTags = tag.replace(value, " ")
        return whitespace.replace(decodeEntities(withoutTags), " ").trim()
    }

    private fun decodeEntities(value: String): String =
        entity.replace(value) { match ->
            val name = match.groupValues[1]
            when {
                name.startsWith("#x", ignoreCase = true) ->
                    codePoint(name.drop(2).toIntOrNull(16)) ?: match.value
                name.startsWith("#") ->
                    codePoint(name.drop(1).toIntOrNull()) ?: match.value
                else -> when (name.lowercase()) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    else -> match.value
                }
            }
        }

    private fun codePoint(value: Int?): String? {
        if (value == null || !Character.isValidCodePoint(value)) return null
        return String(Character.toChars(value))
    }
}
