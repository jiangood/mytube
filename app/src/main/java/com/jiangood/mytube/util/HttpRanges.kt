package com.jiangood.mytube.util

/**
 * Extracts the full size from an HTTP `Content-Range` header. The complete
 * length follows the last slash in both the normal form (for example
 * `bytes 0-99/1000`) and the unsatisfied-range form (where the range is
 * reported as an asterisk). This lets a resumed download show accurate
 * progress and detect an already completed partial file.
 */
fun parseContentRangeTotal(header: String?): Long? {
    if (header == null) return null
    val slash = header.lastIndexOf('/')
    if (slash < 0 || slash == header.lastIndex) return null
    return header.substring(slash + 1).trim().toLongOrNull()
}
