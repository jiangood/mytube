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
    fun parsesTimedVttCues() {
        val raw = """
            WEBVTT

            00:00:01.000 --> 00:00:03.500
            Hello &amp; welcome

            00:01:02,000 --> 00:01:04,000
            Next line
        """.trimIndent()

        val cues = TranscriptParser.parseCues(raw)
        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("Hello & welcome", cues[0].text)
        assertEquals(62_000L, cues[1].startMs)
        assertEquals(64_000L, cues[1].endMs)
        assertEquals("Next line", cues[1].text)
    }

    @Test
    fun parsesTimedTtmlAndYoutubeAttributes() {
        val raw = """
            <tt xml:lang="en">
              <body>
                <div>
                  <p begin="00:00:02.000" dur="3.5s">First<br/>line</p>
                  <p t="10000" d="2500">Second</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val cues = TranscriptParser.parseCues(raw)
        assertEquals(2, cues.size)
        assertEquals(2_000L, cues[0].startMs)
        assertEquals(5_500L, cues[0].endMs)
        assertEquals("First line", cues[0].text)
        assertEquals(10_000L, cues[1].startMs)
        assertEquals(12_500L, cues[1].endMs)
        assertEquals("Second", cues[1].text)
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
