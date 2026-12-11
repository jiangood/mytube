package com.jiangood.mytube

import com.jiangood.mytube.playback.PlaybackQueue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackQueueTest {

    @Before
    fun setUp() {
        PlaybackQueue.clear()
    }

    @After
    fun tearDown() {
        PlaybackQueue.clear()
    }

    @Test
    fun advancesInPlaylistOrder() {
        PlaybackQueue.start(listOf("a", "b", "c"))

        assertTrue(PlaybackQueue.isActive())
        assertEquals("b", PlaybackQueue.next("a"))
        assertEquals("c", PlaybackQueue.next("b"))
        assertNull(PlaybackQueue.next("c"))
    }

    @Test
    fun startsAtSelectedItem() {
        PlaybackQueue.start(listOf("a", "b", "c"), startIndex = 1)

        assertEquals("c", PlaybackQueue.next("b"))
        assertNull(PlaybackQueue.next("c"))
    }

    @Test
    fun ignoresVideosOutsideTheQueue() {
        PlaybackQueue.start(listOf("a", "b"))

        assertNull(PlaybackQueue.next("outside"))
        assertEquals("b", PlaybackQueue.next("a"))
    }

    @Test
    fun removesDuplicateIds() {
        PlaybackQueue.start(listOf("a", "a", "b"))

        assertEquals("b", PlaybackQueue.next("a"))
    }

    @Test
    fun clearDisablesTheQueue() {
        PlaybackQueue.start(listOf("a", "b"))
        PlaybackQueue.clear()

        assertFalse(PlaybackQueue.isActive())
        assertNull(PlaybackQueue.next("a"))
    }
}
