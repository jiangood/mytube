package com.jiangood.mytube

import com.jiangood.mytube.util.shuffledSubset
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryTest {

    @Test
    fun picksRequestedNumberOfUniqueItems() {
        val items = (1..100).toList()
        val picked = shuffledSubset(items, 60, Random(7))

        assertEquals(60, picked.size)
        assertEquals(60, picked.toSet().size)
        assertTrue(items.containsAll(picked))
    }

    @Test
    fun returnsAllItemsWhenPoolIsSmallerThanLimit() {
        val items = listOf("a", "b", "c")
        val picked = shuffledSubset(items, 60, Random(1))

        assertEquals(items.toSet(), picked.toSet())
        assertEquals(items.size, picked.size)
    }

    @Test
    fun handlesEmptyPoolsAndNonPositiveLimits() {
        assertTrue(shuffledSubset(emptyList<String>(), 10).isEmpty())
        assertTrue(shuffledSubset(listOf("a", "b"), 0).isEmpty())
        assertTrue(shuffledSubset(listOf("a", "b"), -1).isEmpty())
    }
}
