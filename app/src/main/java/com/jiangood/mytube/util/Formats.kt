package com.jiangood.mytube.util

import java.util.Locale

object Formats {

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
