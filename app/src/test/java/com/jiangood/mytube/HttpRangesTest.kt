package com.jiangood.mytube

import com.jiangood.mytube.util.parseContentRange
import com.jiangood.mytube.util.parseContentRangeTotal
import com.jiangood.mytube.util.parseRetryAfterMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class HttpRangesTest {

    @Test
    fun readsTotalFromPartialContentRange() {
        assertEquals(1000L, parseContentRangeTotal("bytes 100-999/1000"))
    }

    @Test
    fun readsTotalFromUnsatisfiedRange() {
        assertEquals(1000L, parseContentRangeTotal("bytes */1000"))
    }

    @Test
    fun ignoresMissingOrUnknownTotals() {
        assertNull(parseContentRangeTotal(null))
        assertNull(parseContentRangeTotal("bytes 100-999/*"))
        assertNull(parseContentRangeTotal("bytes 100-999"))
        assertNull(parseContentRangeTotal("bytes 100-999/"))
    }

    @Test
    fun parsesStartAndEnd() {
        val range = parseContentRange("bytes 100-999/1000")!!
        assertEquals(100L, range.start)
        assertEquals(999L, range.end)
        assertEquals(1000L, range.total)
    }

    @Test
    fun parsesRetryAfterSeconds() {
        assertEquals(120_000L, parseRetryAfterMillis(" 120 "))
        assertNull(parseRetryAfterMillis("soon"))
        assertNull(parseRetryAfterMillis(null))
    }

    @Test
    fun parsesRetryAfterHttpDate() {
        val now = ZonedDateTime.of(2024, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val header = "Mon, 01 Jan 2024 12:00:30 GMT"
        assertEquals(30_000L, parseRetryAfterMillis(header, now))
        assertEquals(
            0L,
            parseRetryAfterMillis("Mon, 01 Jan 2024 11:59:00 GMT", now),
        )
    }

    @Test
    fun rejectsMalformedRanges() {
        assertNull(parseContentRange("bytes 999-100/1000"))
        assertNull(parseContentRange("bytes -100/1000"))
        assertNull(parseContentRange("items 0-1/2"))
        assertNull(parseContentRange("bytes 0-1"))
    }
}
