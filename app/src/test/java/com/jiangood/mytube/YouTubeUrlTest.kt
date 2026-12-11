package com.jiangood.mytube

import com.jiangood.mytube.util.YouTubeUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeUrlTest {

    @Test
    fun readsExpiryFromSignedMediaUrl() {
        val url = "https://rr1.googlevideo.com/videoplayback?expire=1700000000&id=abc"
        assertEquals(1_700_000_000_000L, YouTubeUrl.mediaUrlExpiry(url))
    }

    @Test
    fun ignoresUrlsWithoutExpiry() {
        assertNull(YouTubeUrl.mediaUrlExpiry("https://rr1.googlevideo.com/videoplayback?id=abc"))
        assertNull(YouTubeUrl.mediaUrlExpiry("https://rr1.googlevideo.com/videoplayback?expire="))
        assertNull(YouTubeUrl.mediaUrlExpiry(null))
    }
}
