package com.jiangood.mytube.update

private val heading = Regex("^#{1,6}\\s+")
private val bold = Regex("(\\*\\*|__)(.+?)\\1")
private val inlineCode = Regex("`([^`]+)`")
private val link = Regex("\\[([^\\]]+)]\\([^)]*\\)")
private val bullet = Regex("^[-*+]\\s+")
private val fullChangelog = Regex("^\\*{0,2}Full Changelog\\*{0,2}:?\\s+\\S+.*$", RegexOption.IGNORE_CASE)

/**
 * Turns the Markdown release body returned by GitHub into plain text that the
 * update dialog can show without leaking `##`, `**` or link syntax.
 */
fun formatReleaseNotes(markdown: String): String =
    markdown.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !fullChangelog.matches(it) }
        .map { line ->
            line
                .replace(heading, "")
                .replace(bold, "$2")
                .replace(inlineCode, "$1")
                .replace(link, "$1")
                .replace(bullet, "• ")
        }
        .joinToString("\n")
