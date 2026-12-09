package com.jiangood.mytube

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
}
