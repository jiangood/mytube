package com.jiangood.mytube.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Formats {

    /**
     * Formats an upload timestamp in the device's timezone and locale.
     *
     * YouTube reports dates in the uploader's timezone, which can fall on a
     * different day (and time) for the viewer. Falls back to the raw text when
     * no timestamp is available, for example for relative labels.
     */
    fun uploadDate(
        epochMillis: Long?,
        fallback: String?,
        includeTime: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String? {
        val text = fallback?.takeIf { it.isNotBlank() }
        if (epochMillis == null || epochMillis <= 0L) return text
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val formatter = if (includeTime) {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        }
        return formatter.withLocale(locale).format(dateTime)
    }

    fun compactCount(value: Long): String {
        if (value <= 0) return ""
        return when {
            value >= 1_000_000_000 -> trim(value / 1_000_000_000.0) + "B"
            value >= 1_000_000 -> trim(value / 1_000_000.0) + "M"
            value >= 1_000 -> trim(value / 1_000.0) + "K"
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
