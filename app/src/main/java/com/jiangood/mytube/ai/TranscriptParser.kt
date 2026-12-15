package com.jiangood.mytube.ai

import com.jiangood.mytube.data.model.SubtitleCue

/**
 * Normalizes subtitle payloads (VTT, SRT, TTML and YouTube XML captions) into
 * timed cues and plain transcript text suitable for the summary prompt.
 */
object TranscriptParser {

    private val cueTiming = Regex("-->")
    private val tag = Regex("<[^>]+>")
    private val ttmlBlock = Regex(
        """<(?:p|text)\b([^>]*)>(.*?)</(?:p|text)>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val xmlAttribute = Regex(
        """([A-Za-z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""",
    )
    private val entity = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")
    private val whitespace = Regex("""\s+""")

    fun parse(raw: String): String =
        parseCues(raw).joinToString(" ") { it.text }

    fun parseCues(raw: String): List<SubtitleCue> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        return when {
            text.contains("WEBVTT", ignoreCase = true) ||
                text.lineSequence().any { it.contains("-->") } -> parseTimedCues(text)
            text.contains("<tt", ignoreCase = true) ||
                text.contains("<p ", ignoreCase = true) ||
                text.contains("<p>", ignoreCase = true) ||
                text.contains("<text", ignoreCase = true) -> parseXmlCues(text)
            else -> {
                val cleaned = clean(text)
                if (cleaned.isEmpty()) {
                    emptyList()
                } else {
                    listOf(SubtitleCue(startMs = 0L, endMs = 0L, text = cleaned))
                }
            }
        }
    }

    private fun parseTimedCues(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val lines = raw.lines()
        var index = 0
        while (index < lines.size) {
            val line = lines[index].trim()
            val timingIndex = line.indexOf("-->")
            if (timingIndex < 0) {
                index++
                continue
            }
            val start = parseTimestamp(line.substring(0, timingIndex).trim())
            val endToken = line.substring(timingIndex + 3).trim().substringBefore(' ')
            val end = parseTimestamp(endToken)
            index++
            val parts = mutableListOf<String>()
            while (index < lines.size) {
                val current = lines[index].trim()
                if (current.isEmpty()) break
                if (current.contains("-->")) break
                if (!current.startsWith("NOTE", ignoreCase = true)) {
                    parts.add(current)
                }
                index++
            }
            val cueText = clean(parts.joinToString(" "))
            if (cueText.isNotEmpty() && cues.lastOrNull()?.text != cueText) {
                cues.add(SubtitleCue(startMs = start, endMs = end, text = cueText))
            }
        }
        return cues
    }

    private fun parseXmlCues(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        ttmlBlock.findAll(raw).forEach { match ->
            val attributes = parseAttributes(match.groupValues[1])
            val inner = match.groupValues[2].replace(
                Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE),
                " ",
            )
            val cueText = clean(inner)
            if (cueText.isEmpty() || cues.lastOrNull()?.text == cueText) {
                return@forEach
            }
            val start = attributes["begin"]?.let(::parseTimestamp)
                ?: attributes["t"]?.let(::parseTimestamp)
                ?: 0L
            val endFromAttrs = attributes["end"]?.let(::parseTimestamp)
            val duration = attributes["dur"]?.let(::parseTimestamp)
                ?: attributes["d"]?.let(::parseTimestamp)
            val end = endFromAttrs ?: if (duration != null && duration > 0L) start + duration else start
            cues.add(SubtitleCue(startMs = start, endMs = end, text = cueText))
        }
        if (cues.isEmpty()) {
            val cleaned = clean(raw)
            if (cleaned.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = 0L, endMs = 0L, text = cleaned))
            }
        }
        return cues
    }

    private fun parseAttributes(raw: String): Map<String, String> {
        val attributes = mutableMapOf<String, String>()
        xmlAttribute.findAll(raw).forEach { match ->
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty { match.groupValues[3] }
            attributes[name] = value
        }
        return attributes
    }

    private fun parseTimestamp(value: String): Long {
        val token = value.trim().substringBefore(' ').replace(',', '.')
        if (token.isEmpty()) return 0L
        if (token.endsWith("ms", ignoreCase = true)) {
            return token.dropLast(2).toDoubleOrNull()?.toLong() ?: 0L
        }
        if (token.endsWith("s", ignoreCase = true)) {
            return ((token.dropLast(1).toDoubleOrNull() ?: 0.0) * 1000).toLong()
        }
        val parts = token.split(':')
        if (parts.size == 1) {
            // TTML's t/d attributes are milliseconds without a unit.
            return parts[0].toDoubleOrNull()?.toLong() ?: 0L
        }
        var total = 0.0
        parts.forEach { part ->
            val number = part.toDoubleOrNull() ?: return 0L
            total = total * 60 + number
        }
        return (total * 1000).toLong()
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
