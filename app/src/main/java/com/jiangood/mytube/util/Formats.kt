package com.jiangood.mytube.util

import android.icu.text.RelativeDateTimeFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Formats {

    /**
     * Formats an upload timestamp in the device's timezone using Chinese.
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
        locale: Locale = Locale.SIMPLIFIED_CHINESE,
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

    /**
     * Formats a comment timestamp as a localized relative time such as
     * "2分钟前". YouTube's textual date is only used when no timestamp could be
     * parsed, because its language follows the request locale rather than the
     * app's current locale.
     */
    fun relativeTime(
        epochMillis: Long?,
        fallback: String?,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.SIMPLIFIED_CHINESE,
    ): String? {
        val text = fallback?.takeIf { it.isNotBlank() }
        if (epochMillis == null || epochMillis <= 0L) return text

        val elapsedSeconds = ((now - epochMillis) / 1000).coerceAtLeast(0)
        val (unit, amount) = when {
            elapsedSeconds < 60 ->
                RelativeDateTimeFormatter.RelativeUnit.SECONDS to elapsedSeconds
            elapsedSeconds < 3_600 ->
                RelativeDateTimeFormatter.RelativeUnit.MINUTES to elapsedSeconds / 60
            elapsedSeconds < 86_400 ->
                RelativeDateTimeFormatter.RelativeUnit.HOURS to elapsedSeconds / 3_600
            elapsedSeconds < 604_800 ->
                RelativeDateTimeFormatter.RelativeUnit.DAYS to elapsedSeconds / 86_400
            elapsedSeconds < 2_592_000 ->
                RelativeDateTimeFormatter.RelativeUnit.WEEKS to elapsedSeconds / 604_800
            elapsedSeconds < 31_536_000 ->
                RelativeDateTimeFormatter.RelativeUnit.MONTHS to elapsedSeconds / 2_592_000
            else ->
                RelativeDateTimeFormatter.RelativeUnit.YEARS to elapsedSeconds / 31_536_000
        }
        return RelativeDateTimeFormatter.getInstance(locale).format(
            amount.toDouble(),
            RelativeDateTimeFormatter.Direction.LAST,
            unit,
        )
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
