package com.jiangood.mytube.util

import java.util.Locale

object Formats {

    /**
     * Formats an upload timestamp as a Chinese relative time such as "1年前".
     * Falls back to the textual value YouTube supplied when no timestamp is
     * available.
     */
    fun uploadDate(
        epochMillis: Long?,
        fallback: String?,
        now: Long = System.currentTimeMillis(),
    ): String? = relativeTime(epochMillis, fallback, now)

    /**
     * Formats a timestamp as a Chinese relative time such as "2分钟前" or
     * "1年前". YouTube's textual date is only used when no timestamp could be
     * parsed.
     */
    fun relativeTime(
        epochMillis: Long?,
        fallback: String?,
        now: Long = System.currentTimeMillis(),
    ): String? {
        val text = fallback?.takeIf { it.isNotBlank() }
        if (epochMillis == null || epochMillis <= 0L) return text

        val elapsedSeconds = ((now - epochMillis) / 1000).coerceAtLeast(0)
        return when {
            elapsedSeconds < 60 -> "刚刚"
            elapsedSeconds < 3_600 -> "${elapsedSeconds / 60}分钟前"
            elapsedSeconds < 86_400 -> "${elapsedSeconds / 3_600}小时前"
            elapsedSeconds < 604_800 -> "${elapsedSeconds / 86_400}天前"
            elapsedSeconds < 2_592_000 -> "${elapsedSeconds / 604_800}周前"
            elapsedSeconds < 31_536_000 -> "${elapsedSeconds / 2_592_000}个月前"
            else -> "${elapsedSeconds / 31_536_000}年前"
        }
    }

    fun compactCount(value: Long): String {
        if (value <= 0) return ""
        return when {
            value >= 100_000_000 -> trim(value / 100_000_000.0) + "亿"
            value >= 10_000 -> trim(value / 10_000.0) + "万"
            else -> value.toString()
        }
    }

    fun duration(seconds: Long): String {
        if (seconds <= 0) return ""
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, secs)
        }
    }

    private fun trim(value: Double): String {
        val rounded = String.format(Locale.US, "%.1f", value)
        return if (rounded.endsWith(".0")) rounded.dropLast(2) else rounded
    }
}
