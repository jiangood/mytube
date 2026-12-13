package com.jiangood.mytube

import com.jiangood.mytube.data.extractor.parseChannelFeedTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelFeedTest {

    @Test
    fun `parses video ids and original titles`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom"
                  xmlns:yt="http://www.youtube.com/xml/schemas/2015">
                <title>Some channel</title>
                <entry>
                    <id>yt:video:abc123</id>
                    <yt:videoId>abc123</yt:videoId>
                    <title>中文标题 &amp; more</title>
                </entry>
                <entry>
                    <yt:videoId>def456</yt:videoId>
                    <title>Second title</title>
                </entry>
            </feed>
        """.trimIndent()

        assertEquals(
            mapOf("abc123" to "中文标题 & more", "def456" to "Second title"),
            parseChannelFeedTitles(xml),
        )
    }

    @Test
    fun `ignores feed level title and entries without an id`() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom"
                  xmlns:yt="http://www.youtube.com/xml/schemas/2015">
                <title>Channel name</title>
                <entry>
                    <title>No identifier</title>
                </entry>
                <entry>
                    <yt:videoId>ghi789</yt:videoId>
                    <title>Kept</title>
                </entry>
            </feed>
        """.trimIndent()

        assertEquals(mapOf("ghi789" to "Kept"), parseChannelFeedTitles(xml))
    }

    @Test
    fun `returns no titles for malformed feed`() {
        assertTrue(parseChannelFeedTitles("not xml at all").isEmpty())
    }
}
