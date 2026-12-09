package com.jiangood.mytube

import com.jiangood.mytube.util.Formats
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
}
