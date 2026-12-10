package com.jiangood.mytube.util

/**
 * A parsed HTTP `Content-Range` header, for example `bytes 100-999/1000`.
 * [start] and [end] are `-1` for the unsatisfied-range form (`bytes * /1000`).
 */
data class ContentRange(
    val start: Long,
    val end: Long,
    val total: Long?,
)

/**
 * Parses a `Content-Range` header. The complete length follows the last slash
 * in both the normal form (`bytes 0-99/1000`) and the unsatisfied-range form
 * (`bytes * /1000`), which lets a resumed download show accurate progress and
 * detect an already completed partial file.
 */
fun parseContentRange(header: String?): ContentRange? {
    if (header == null) return null
    val value = header.trim()
    if (!value.startsWith("bytes", ignoreCase = true)) return null
    val spec = value.substring(5).trim()
    val slash = spec.lastIndexOf('/')
    if (slash < 0) return null
    val range = spec.substring(0, slash).trim()
    val total = spec.substring(slash + 1).trim().toLongOrNull() ?: return null
    if (range == "*") return ContentRange(-1, -1, total)
    val dash = range.indexOf('-')
    if (dash <= 0) return null
    val start = range.substring(0, dash).trim().toLongOrNull() ?: return null
    val end = range.substring(dash + 1).trim().toLongOrNull() ?: return null
    if (start < 0 || end < start) return null
    return ContentRange(start, end, total)
}

/**
 * Extracts the full size from an HTTP `Content-Range` header.
 */
fun parseContentRangeTotal(header: String?): Long? = parseContentRange(header)?.total
