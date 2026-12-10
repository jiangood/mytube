package com.jiangood.mytube

import com.jiangood.mytube.data.download.planParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RangePlanTest {

    private val mb = 1024L * 1024L

    @Test
    fun splitsLargeFilesIntoContiguousParts() {
        val total = 100 * mb
        val parts = planParts(total, 0, 4)

        assertEquals(4, parts.size)
        assertEquals(0L, parts.first().start)
        parts.zipWithNext().forEach { (current, next) ->
            assertEquals(current.start + current.length, next.start)
        }
        assertEquals(total, parts.sumOf { it.length })
        assertEquals(total - 1, parts.last().let { it.start + it.length - 1 })
    }

    @Test
    fun keepsResumedBytesAsFirstPart() {
        val total = 100 * mb
        val resumeFrom = 10 * mb
        val parts = planParts(total, resumeFrom, 4)

        assertEquals(0L, parts.first().start)
        assertEquals(resumeFrom, parts.first().length)
        parts.zipWithNext().forEach { (current, next) ->
            assertEquals(current.start + current.length, next.start)
        }
        assertEquals(total, parts.sumOf { it.length })
        // The prefix is already on disk, so the remaining bytes get the full
        // connection count instead of one fewer.
        assertEquals(5, parts.size)
    }

    @Test
    fun usesOneConnectionForSmallFiles() {
        val total = 2 * mb
        assertEquals(1, planParts(total, 0, 8).size)
    }

    @Test
    fun handlesOddSizesAndConnectionCounts() {
        val total = 10 * mb + 123
        for (connections in 0..12) {
            val parts = planParts(total, 0, connections)
            assertTrue(parts.isNotEmpty())
            assertEquals(total, parts.sumOf { it.length })
            parts.zipWithNext().forEach { (current, next) ->
                assertEquals(current.start + current.length, next.start)
            }
        }
    }

    @Test
    fun completedFileNeedsNoExtraPart() {
        val total = 30 * mb
        val parts = planParts(total, total, 4)
        assertEquals(1, parts.size)
        assertEquals(total, parts.first().start + parts.first().length)
    }

    @Test
    fun emptyFileHasNoParts() {
        assertTrue(planParts(0, 0, 4).isEmpty())
        assertTrue(planParts(-1, 0, 4).isEmpty())
    }
}
