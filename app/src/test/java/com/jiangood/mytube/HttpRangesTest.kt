package com.jiangood.mytube

import com.jiangood.mytube.util.parseContentRange
import com.jiangood.mytube.util.parseContentRangeTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
    fun rejectsMalformedRanges() {
        assertNull(parseContentRange("bytes 999-100/1000"))
        assertNull(parseContentRange("bytes -100/1000"))
        assertNull(parseContentRange("items 0-1/2"))
        assertNull(parseContentRange("bytes 0-1"))
    }
}
