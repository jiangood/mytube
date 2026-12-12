package com.jiangood.mytube

import com.jiangood.mytube.data.cache.ContentCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ContentCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_000L

    private fun newCache(dir: File = folder.root) = ContentCache(dir) { now }

    @Test
    fun `reads a fresh entry`() = runBlocking {
        val cache = newCache()
        cache.write("channel", "payload", ttlMillis = 10_000)

        assertEquals("payload", cache.read("channel"))
    }

    @Test
    fun `expired entries are only served as stale fallback`() = runBlocking {
        val cache = newCache()
        cache.write("channel", "payload", ttlMillis = 1_000)
        now += 5_000

        assertEquals("payload", cache.read("channel", allowStale = true))
        assertNull(cache.read("channel"))
    }

    @Test
    fun `very old entries are not served as stale`() = runBlocking {
        val cache = newCache()
        cache.write("channel", "payload", ttlMillis = 1_000)
        now += 8L * 24 * 60 * 60 * 1000

        assertNull(cache.read("channel", allowStale = true))
    }

    @Test
    fun `entries survive a new cache instance`() = runBlocking {
        newCache().write("search", "cached", ttlMillis = 10_000)

        val reopened = newCache()
        assertEquals("cached", reopened.read("search"))
    }

    @Test
    fun `corrupt files are ignored`() = runBlocking {
        newCache().write("channel", "payload", ttlMillis = 10_000)
        folder.root.listFiles()?.forEach { it.writeText("not json") }

        assertNull(newCache().read("channel", allowStale = true))
    }

    @Test
    fun `clear removes every entry`() = runBlocking {
        val cache = newCache()
        cache.write("a", "1", ttlMillis = 10_000)
        cache.write("b", "2", ttlMillis = 10_000)

        cache.clear()

        assertNull(cache.read("a"))
        assertNull(cache.read("b"))
    }

    @Test
    fun `non-positive ttl is not stored`() = runBlocking {
        val cache = newCache()
        cache.write("channel", "payload", ttlMillis = 0)

        assertNull(cache.read("channel"))
    }
}
