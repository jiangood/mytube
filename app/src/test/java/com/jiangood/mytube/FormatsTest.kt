package com.jiangood.mytube

import com.jiangood.mytube.util.Formats
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {

    @Test
    fun formatsCompactCounts() {
        assertEquals("999", Formats.compactCount(999))
        assertEquals("9999", Formats.compactCount(9_999))
        assertEquals("1万", Formats.compactCount(10_000))
        assertEquals("1.5万", Formats.compactCount(15_000))
        assertEquals("2亿", Formats.compactCount(200_000_000))
        assertEquals("1.2亿", Formats.compactCount(120_000_000))
    }

    @Test
    fun formatsDurations() {
        assertEquals("0:05", Formats.duration(5))
        assertEquals("2:05", Formats.duration(125))
        assertEquals("1:01:01", Formats.duration(3661))
        assertEquals("", Formats.duration(0))
    }

    @Test
    fun formatsRelativeUploadDatesInChinese() {
        val now = Instant.parse("2026-12-16T12:00:00Z").toEpochMilli()
        assertEquals(
            "1年前",
            Formats.uploadDate(
                epochMillis = Instant.parse("2025-12-08T16:30:00Z").toEpochMilli(),
                fallback = "2025-12-08",
                now = now,
            ),
        )
        assertEquals(
            "2个月前",
            Formats.uploadDate(
                epochMillis = Instant.parse("2026-10-01T00:00:00Z").toEpochMilli(),
                fallback = null,
                now = now,
            ),
        )
        assertEquals(
            "3天前",
            Formats.uploadDate(
                epochMillis = Instant.parse("2026-12-13T11:00:00Z").toEpochMilli(),
                fallback = null,
                now = now,
            ),
        )
        assertEquals(
            "2025-12-08",
            Formats.uploadDate(epochMillis = null, fallback = "2025-12-08", now = now),
        )
    }
}
