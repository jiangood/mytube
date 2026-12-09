package com.jiangood.mytube

import com.jiangood.mytube.util.Formats
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {

    @Test
    fun formatsCompactCounts() {
        assertEquals("999", Formats.compactCount(999))
        assertEquals("1K", Formats.compactCount(1_000))
        assertEquals("1.5K", Formats.compactCount(1_500))
        assertEquals("2M", Formats.compactCount(2_000_000))
        assertEquals("1.2B", Formats.compactCount(1_200_000_000))
    }

    @Test
    fun formatsDurations() {
        assertEquals("0:05", Formats.duration(5))
        assertEquals("2:05", Formats.duration(125))
        assertEquals("1:01:01", Formats.duration(3661))
        assertEquals("", Formats.duration(0))
    }

    @Test
    fun formatsUploadDatesInTheDeviceTimezone() {
        val uploadedAt = Instant.parse("2025-12-08T16:30:00Z").toEpochMilli()
        assertEquals(
            "Dec 9, 2025",
            Formats.uploadDate(
                epochMillis = uploadedAt,
                fallback = "2025-12-08",
                zoneId = ZoneId.of("Asia/Shanghai"),
                locale = Locale.US,
            ),
        )
        assertEquals(
            "2025-12-08",
            Formats.uploadDate(epochMillis = null, fallback = "2025-12-08"),
        )
    }
}
