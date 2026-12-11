package com.jiangood.mytube.cast

/** Result of parsing an HTTP `Range` request header. */
internal sealed interface RangeRequest {
    /** No range header: serve the whole file. */
    data object None : RangeRequest

    /** A malformed or multi-part range: ignore it and serve the whole file. */
    data object Ignore : RangeRequest

    /** The requested start is past the end of the file. */
    data object Unsatisfiable : RangeRequest

    data class Valid(val start: Long, val end: Long) : RangeRequest
}

/**
 * Parses a single HTTP byte range against a file of [length] bytes.
 *
 * Renderers use range requests heavily while seeking, so the server must
 * handle both bounded ranges and the open (`bytes=100-`) and suffix
 * (`bytes=-500`) forms.
 */
internal fun parseRangeHeader(header: String?, length: Long): RangeRequest {
    val value = header?.trim().orEmpty()
    if (value.isEmpty()) return RangeRequest.None
    if (!value.startsWith("bytes=", ignoreCase = true)) return RangeRequest.Ignore
    val spec = value.substring(6).trim()
    if (spec.contains(',')) return RangeRequest.Ignore
    val dash = spec.indexOf('-')
    if (dash < 0) return RangeRequest.Ignore
    val startText = spec.substring(0, dash).trim()
    val endText = spec.substring(dash + 1).trim()
    if (length <= 0L) return RangeRequest.Unsatisfiable

    if (startText.isEmpty()) {
        val suffix = endText.toLongOrNull() ?: return RangeRequest.Ignore
        if (suffix <= 0L) return RangeRequest.Unsatisfiable
        val start = (length - suffix).coerceAtLeast(0L)
        return RangeRequest.Valid(start, length - 1)
    }

    val start = startText.toLongOrNull() ?: return RangeRequest.Ignore
    if (start < 0L || start >= length) return RangeRequest.Unsatisfiable
    val end = if (endText.isEmpty()) {
        length - 1
    } else {
        endText.toLongOrNull() ?: return RangeRequest.Ignore
    }
    if (end < start) return RangeRequest.Ignore
    return RangeRequest.Valid(start, end.coerceAtMost(length - 1))
}
