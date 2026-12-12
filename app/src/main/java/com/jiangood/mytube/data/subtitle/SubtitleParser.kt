package com.jiangood.mytube.data.subtitle

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

/**
 * Parses the caption formats YouTube exposes (WebVTT, SRT and the JSON3
 * timed-text format) into timestamped cues. The result is cleaned up enough
 * to be joined into paragraphs: markup, styling and sound-effect-only cues are
 * removed, and rolling auto-caption duplicates are collapsed.
 */
object SubtitleParser {

    private val htmlTag = Regex("<[^>]+>")
    private val assTag = Regex("\\{[^}]*}")
    private val whitespace = Regex("\\s+")
    private val soundOnly = Regex("^[\\[(（【].*[\\])）】]$")
    private val numericEntity = Regex("&#(x?)([0-9A-Fa-f]+);")
    private val ttmlParagraph = Regex(
        "<p\\b([^>]*)>(.*?)</p>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val transcriptText = Regex(
        "<text\\b([^>]*)>(.*?)</text>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val ttmlBreak = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val ttmlStart = Regex("\\bt\\s*=\\s*\"(\\d+(?:\\.\\d+)?)\"", RegexOption.IGNORE_CASE)
    private val ttmlDuration = Regex("\\bd\\s*=\\s*\"(\\d+(?:\\.\\d+)?)\"", RegexOption.IGNORE_CASE)
    private val xmlBegin = Regex("\\bbegin\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val xmlEnd = Regex("\\bend\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val xmlStart = Regex("\\bstart\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val xmlDuration = Regex("\\bdur\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)

    private val entities = mapOf(
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&#39;" to "'",
        "&nbsp;" to " ",
    )

    fun parse(raw: String): List<SubtitleCue> {
        val normalized = raw.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (normalized.trimStart().startsWith("{")) {
            return mergeRolling(parseJson3(normalized))
        }
        if (normalized.trimStart().startsWith("<")) {
            // YouTube answers timed-text requests with three different XML shapes:
            // TTML (<p t="...">), and the older srv1/srv3 transcript format
            // (<text start="..." dur="...">). Try both instead of assuming TTML.
            val ttml = parseTtml(normalized)
            return mergeRolling(ttml.ifEmpty { parseTranscriptXml(normalized) })
        }

        val cues = mutableListOf<SubtitleCue>()
        var startMs: Long? = null
        var endMs: Long? = null
        var lines = mutableListOf<String>()

        fun flush() {
            val start = startMs ?: return
            val text = clean(lines)
            if (text.isNotBlank()) {
                cues += SubtitleCue(start, endMs ?: start, text)
            }
            lines = mutableListOf()
        }

        for (rawLine in normalized.split('\n')) {
            val line = rawLine.trim()
            if (line.contains("-->")) {
                flush()
                val timing = line.split("-->")
                startMs = parseTimestamp(timing.getOrNull(0).orEmpty())
                endMs = parseTimestamp(
                    timing.getOrNull(1).orEmpty().trim().takeWhile { !it.isWhitespace() },
                )
                continue
            }
            if (startMs == null) continue
            if (line.isEmpty()) {
                flush()
                startMs = null
                endMs = null
            } else {
                lines += line
            }
        }
        flush()
        return mergeRolling(cues)
    }

    fun clean(lines: List<String>): String {
        val builder = StringBuilder()
        for (line in lines) {
            var value = line
                .replace(assTag, "")
                .replace(htmlTag, "")
            value = decodeEntities(value).trim()
            if (value.isEmpty()) continue
            if (value.startsWith(">>")) value = value.removePrefix(">>").trim()
            if (value.isEmpty() || soundOnly.matches(value)) continue
            if (builder.isNotEmpty() && needsSpace(builder.last(), value.first())) {
                builder.append(' ')
            }
            builder.append(value)
        }
        return whitespace.replace(builder, " ").trim()
    }

    fun decodeEntities(text: String): String {
        var result = text
        entities.forEach { (entity, replacement) ->
            result = result.replace(entity, replacement)
        }
        return numericEntity.replace(result) { match ->
            val hex = match.groupValues[1].isNotEmpty()
            val code = match.groupValues[2].toIntOrNull(if (hex) 16 else 10)
            code?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: match.value
        }
    }

    /**
     * YouTube's default caption format is TTML, where each `<p>` carries
     * millisecond `t`/`d` attributes. Support is kept as a fallback so a
     * timed-text response that ignores `fmt=vtt` still produces a transcript.
     */
    private fun parseTtml(raw: String): List<SubtitleCue> {
        if (!raw.contains("<p", ignoreCase = true)) return emptyList()
        return ttmlParagraph.findAll(raw).mapNotNull { match ->
            val attributes = match.groupValues[1]
            val start = ttmlStart.find(attributes)?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()
                ?: xmlBegin.find(attributes)?.groupValues?.get(1)?.let(::parseOffset)
                ?: return@mapNotNull null
            val duration = ttmlDuration.find(attributes)?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()
            val end = xmlEnd.find(attributes)?.groupValues?.get(1)?.let(::parseOffset)
                ?: (start + (duration ?: 0L))
            val text = ttmlBreak.replace(match.groupValues[2], " ")
            val cleaned = clean(listOf(text))
            cleaned.takeIf { it.isNotEmpty() }?.let {
                SubtitleCue(start, end, it)
            }
        }.toList()
    }

    /**
     * Parses the legacy `srv1`/`srv3` transcript XML
     * (`<text start="1.25" dur="3.5">…</text>`). Their timestamps are expressed
     * in seconds, unlike TTML which uses milliseconds, so a plain timed-text
     * response is still usable when `fmt=vtt` is not honoured.
     */
    private fun parseTranscriptXml(raw: String): List<SubtitleCue> {
        if (!raw.contains("<text", ignoreCase = true)) return emptyList()
        return transcriptText.findAll(raw).mapNotNull { match ->
            val attributes = match.groupValues[1]
            val start = xmlStart.find(attributes)?.groupValues?.get(1)?.let(::parseOffset)
                ?: return@mapNotNull null
            val duration = xmlDuration.find(attributes)?.groupValues?.get(1)?.let(::parseOffset) ?: 0L
            val text = ttmlBreak.replace(match.groupValues[2], " ")
            val cleaned = clean(listOf(text))
            cleaned.takeIf { it.isNotEmpty() }?.let {
                SubtitleCue(start, start + duration, it)
            }
        }.toList()
    }

    private fun parseJson3(raw: String): List<SubtitleCue> = runCatching {
        val root = Json.parseToJsonElement(raw).jsonObject
        root["events"]?.jsonArray.orEmpty().mapNotNull { element ->
            val event = element.jsonObject
            val start = event["tStartMs"]?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val duration = event["dDurationMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val text = event["segs"]?.jsonArray.orEmpty().mapNotNull { segment ->
                segment.jsonObject["utf8"]?.jsonPrimitive?.contentOrNull
            }.joinToString("")
            val cleaned = clean(listOf(text))
            cleaned.takeIf { it.isNotEmpty() }?.let {
                SubtitleCue(start, start + duration, it)
            }
        }
    }.getOrDefault(emptyList())

    /**
     * Auto-generated captions often repeat the previous cue or extend it by a
     * few words. Keeping only the newest, longest version avoids stuttered
     * paragraphs in the generated transcript.
     */
    private fun mergeRolling(cues: List<SubtitleCue>): List<SubtitleCue> {
        val merged = mutableListOf<SubtitleCue>()
        for (cue in cues) {
            val text = cue.text.trim()
            if (text.isEmpty()) continue
            val previous = merged.lastOrNull()
            if (previous == null) {
                merged += cue.copy(text = text)
                continue
            }
            when {
                text == previous.text -> Unit
                text.startsWith(previous.text) -> {
                    merged[merged.lastIndex] = previous.copy(
                        endMs = cue.endMs,
                        text = text,
                    )
                }
                previous.text.endsWith(text) -> {
                    merged[merged.lastIndex] = previous.copy(endMs = cue.endMs)
                }
                previous.text.contains(text) && text.length >= previous.text.length / 2 ->
                    merged[merged.lastIndex] = previous.copy(endMs = cue.endMs)
                else -> merged += cue.copy(text = text)
            }
        }
        return merged
    }

    private fun parseTimestamp(raw: String): Long? {
        val value = raw.trim().replace(',', '.')
        if (value.isEmpty()) return null
        val parts = value.split(':')
        if (parts.size !in 2..3) return null
        val seconds = parts.last().toDoubleOrNull() ?: return null
        val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
        val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
        return ((hours * 3600 + minutes * 60) * 1000 + (seconds * 1000).toLong())
    }

    /**
     * Parses both clock values (`00:01:02.500`) and TTML/SRV offset values
     * (`1.5s`, `1500ms`, or bare seconds). SRV transcript XML uses bare
     * seconds, which is why this differs from [parseTimestamp].
     */
    private fun parseOffset(raw: String): Long? {
        val value = raw.trim().replace(',', '.')
        if (value.isEmpty()) return null
        if (value.contains(':')) return parseTimestamp(value)
        return when {
            value.endsWith("ms", ignoreCase = true) ->
                value.dropLast(2).trim().toDoubleOrNull()?.toLong()
            value.endsWith("s", ignoreCase = true) ->
                value.dropLast(1).trim().toDoubleOrNull()?.let { (it * 1000).toLong() }
            else -> value.toDoubleOrNull()?.let { (it * 1000).toLong() }
        }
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
