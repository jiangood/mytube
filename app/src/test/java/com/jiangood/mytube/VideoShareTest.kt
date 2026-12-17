package com.jiangood.mytube

import com.jiangood.mytube.util.localVideoMimeType
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoShareTest {

    @Test
    fun localVideoMimeTypeMatchesContainer() {
        assertEquals("video/mp4", localVideoMimeType("mp4"))
        assertEquals("video/mp4", localVideoMimeType(null))
        assertEquals("video/webm", localVideoMimeType("webm"))
        assertEquals("video/webm", localVideoMimeType("WEBM"))
    }
}
