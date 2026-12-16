package com.jiangood.mytube

import com.jiangood.mytube.data.extractor.localizeYouTubeBody
import com.jiangood.mytube.data.extractor.localizeYouTubeUrl
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.StandardCharsets

class YouTubeLocalizationTest {

    @Test
    fun `rewrites locale query parameters`() {
        assertEquals(
            "https://www.youtube.com/youtubei/v1/search?hl=zh-CN",
            localizeYouTubeUrl("https://www.youtube.com/youtubei/v1/search?hl=en-GB"),
        )
        assertEquals(
            "zh-CN,zh;q=0.9",
            localizeYouTubeUrl("en-GB,en;q=0.9"),
        )
    }

    @Test
    fun `rewrites locale fields in request bodies`() {
        val body = """{"context":{"client":{"hl":"en-GB","gl":"CN"}}}"""
            .toByteArray(StandardCharsets.UTF_8)
        assertEquals(
            """{"context":{"client":{"hl":"zh-CN","gl":"CN"}}}""",
            String(localizeYouTubeBody(body), StandardCharsets.UTF_8),
        )
    }

    @Test
    fun `leaves unrelated bodies untouched`() {
        val body = """{"query":"hello"}""".toByteArray(StandardCharsets.UTF_8)
        assertEquals(body, localizeYouTubeBody(body))
    }
}
