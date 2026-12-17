package com.jiangood.mytube

import com.jiangood.mytube.playback.streamCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoCacheTest {

    @Test
    fun `progressive stream key ignores signed url parameters`() {
        val first = "https://rr1.googlevideo.com/videoplayback?expire=1&itag=137" +
            "&mime=video%2Fmp4&sig=abc"
        val second = "https://rr2.googlevideo.com/videoplayback?expire=2&mime=video%2Fmp4" +
            "&sig=xyz&itag=137"

        assertEquals(
            streamCacheKey("video123", "video", first),
            streamCacheKey("video123", "video", second),
        )
    }

    @Test
    fun `audio tracks and qualities use distinct keys`() {
        val video = "https://example.com/videoplayback?itag=137&mime=video%2Fmp4"
        val audio = "https://example.com/videoplayback?itag=140&mime=audio%2Fmp4"
        val dubbed = "https://example.com/videoplayback?itag=140&mime=audio%2Fmp4&xtags=lang%3Den"

        assertNotEquals(
            streamCacheKey("video123", "video", video),
            streamCacheKey("video123", "audio", audio),
        )
        assertNotEquals(
            streamCacheKey("video123", "audio", audio),
            streamCacheKey("video123", "audio", dubbed),
        )
    }

    @Test
    fun `local and non progressive sources have no stable key`() {
        assertNull(streamCacheKey("video123", "video", "content://media/1"))
        assertNull(streamCacheKey("video123", "video", "file:///tmp/video.mp4"))
        assertNull(streamCacheKey("", "video", "https://example.com/watch?itag=137"))
        assertNull(streamCacheKey("video123", "video", "https://example.com/master.m3u8"))
    }
}
