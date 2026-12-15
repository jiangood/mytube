package com.jiangood.mytube

import com.jiangood.mytube.ai.TranscriptParser
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptParserTest {

    @Test
    fun parsesVttAndSkipsHeaders() {
        val raw = """
            WEBVTT
            Kind: captions
            Language: en

            00:00:01.000 --> 00:00:03.000
            Hello &amp; welcome

            00:00:03.500 --> 00:00:05.000
            <v Speaker>This is a test</v>
        """.trimIndent()

        assertEquals(
            "Hello & welcome This is a test",
            TranscriptParser.parse(raw),
        )
    }

    @Test
    fun parsesTtmlCaptions() {
        val raw = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xml:lang="en">
              <body>
                <div>
                  <p begin="00:00:01.000" end="00:00:03.000">First line<br/>second line</p>
                  <p begin="00:00:03.000" end="00:00:05.000">Next &#39;idea&#39;</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        assertEquals(
            "First line second line Next 'idea'",
            TranscriptParser.parse(raw),
        )
    }

    @Test
    fun parsesSrtWithoutNumbering() {
        val raw = """
            1
            00:00:01,000 --> 00:00:02,000
            One

            2
            00:00:02,000 --> 00:00:03,000
            Two
        """.trimIndent()

        assertEquals("One Two", TranscriptParser.parse(raw))
    }
}
