package com.jiangood.mytube

import com.jiangood.mytube.data.article.ArticleBuilder
import com.jiangood.mytube.data.article.SubtitleCue
import com.jiangood.mytube.data.article.SubtitleParser
import com.jiangood.mytube.data.model.VideoDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBuilderTest {

    private fun cue(startSeconds: Long, endSeconds: Long, text: String) = SubtitleCue(
        startMs = startSeconds * 1000,
        endMs = endSeconds * 1000,
        text = text,
    )

    private fun details(description: String = "A short description.") = VideoDetails(
        videoId = "dQw4w9WgXcQ",
        title = "A talk about Kotlin",
        description = description,
        uploader = "MyTube",
        uploaderId = "UC123",
        uploaderAvatarUrl = null,
        uploaderSubscriberCount = 10,
        viewCount = 100,
        likeCount = 5,
        uploadDate = null,
        thumbnailUrl = null,
        durationSeconds = 300,
        qualities = emptyList(),
        audioTracks = emptyList(),
        related = emptyList(),
        hlsUrl = null,
        dashUrl = null,
        isLive = false,
    )

    @Test
    fun parsesVttAndMergesRollingCaptions() {
        val raw = """
            WEBVTT

            00:00:01.000 --> 00:00:03.000
            Hello &amp; welcome

            00:00:03.000 --> 00:00:05.000
            Hello &amp; welcome
            to MyTube
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals("Hello & welcome to MyTube", cues.first().text)
        assertEquals(1_000L, cues.first().startMs)
    }

    @Test
    fun parsesSrtAndStripsStyling() {
        val raw = """
            1
            00:00:02,500 --> 00:00:04,000
            <font color="#fff">你好</font>

            2
            00:00:04,000 --> 00:00:06,000
            [Music]
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals("你好", cues.first().text)
        assertEquals(2_500L, cues.first().startMs)
    }

    @Test
    fun parsesJson3TimedText() {
        val raw = """
            {"events":[
              {"tStartMs":0,"dDurationMs":2000,"segs":[{"utf8":"Hi "},{"utf8":"there"}]},
              {"tStartMs":2000,"dDurationMs":1000,"segs":[{"utf8":"Hi there again"}]}
            ]}
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals("Hi there again", cues.first().text)
        assertEquals(0L, cues.first().startMs)
        assertEquals(3_000L, cues.first().endMs)
    }

    @Test
    fun parsesTtmlTimedText() {
        val raw = """
            <?xml version="1.0" encoding="utf-8" ?>
            <timedtext format="3">
              <body>
                <p t="0" d="2000">Hello <span>there</span></p>
                <p t="2000" d="1500">Second line<br/>with a break</p>
              </body>
            </timedtext>
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(2, cues.size)
        assertEquals("Hello there", cues.first().text)
        assertEquals(0L, cues.first().startMs)
        assertEquals(2_000L, cues.first().endMs)
        assertEquals("Second line with a break", cues[1].text)
        assertEquals(3_500L, cues[1].endMs)
    }

    @Test
    fun parsesTtmlClockTimings() {
        val raw = """
            <?xml version="1.0" encoding="utf-8" ?>
            <tt xmlns="http://www.w3.org/ns/ttml"><body>
              <p begin="00:00:02.500" end="00:00:05.000">你好，世界</p>
            </body></tt>
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals("你好，世界", cues.single().text)
        assertEquals(2_500L, cues.single().startMs)
        assertEquals(5_000L, cues.single().endMs)
    }

    @Test
    fun parsesSrvTranscriptXmlWithSecondOffsets() {
        val raw = """
            <?xml version="1.0" encoding="utf-8" ?><transcript>
              <text start="0.5" dur="2.25">Hello &amp; welcome</text>
              <text start="2.75" dur="1.5">second line</text>
            </transcript>
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(2, cues.size)
        assertEquals("Hello & welcome", cues.first().text)
        assertEquals(500L, cues.first().startMs)
        assertEquals(2_750L, cues.first().endMs)
        assertEquals(2_750L, cues[1].startMs)
        assertEquals(4_250L, cues[1].endMs)
    }

    @Test
    fun parsesVttTimingSettingsAndTabs() {
        val raw = "WEBVTT\n\n00:00:01.000 --> 00:00:03.500\talign:start position:0%\nHello there\n"

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals("Hello there", cues.single().text)
        assertEquals(1_000L, cues.single().startMs)
        assertEquals(3_500L, cues.single().endMs)
    }

    @Test
    fun mergesCuesIntoParagraphsAndSections() {
        val cues = listOf(
            cue(0, 2, "Welcome to the show."),
            cue(2, 5, "Today we talk about Kotlin."),
            cue(200, 203, "First, a short introduction."),
            cue(203, 207, "Then we look at coroutines."),
            cue(400, 404, "Thanks for watching."),
        )

        val paragraphs = ArticleBuilder.toParagraphs(cues)
        val sections = ArticleBuilder.toSections(paragraphs)

        assertEquals(3, paragraphs.size)
        assertEquals(0L, paragraphs.first().startSeconds)
        assertEquals(200L, paragraphs[1].startSeconds)
        assertEquals(3, sections.size)
        assertEquals("Welcome to the show.", sections.first().heading)
    }

    @Test
    fun joinsChineseCuesWithoutSpaces() {
        val paragraphs = ArticleBuilder.toParagraphs(
            listOf(
                cue(0, 2, "你好"),
                cue(2, 4, "世界"),
            ),
        )

        assertEquals("你好世界", paragraphs.single().text)
    }

    @Test
    fun buildsArticleWithIntroAndTiming() {
        val article = ArticleBuilder.build(
            details = details(description = "A short description. https://example.com/sponsor"),
            cues = listOf(
                cue(0, 3, "Kotlin is a modern language."),
                cue(200, 205, "Coroutines make async code simple."),
            ),
            language = "en",
            autoGenerated = true,
        )

        assertTrue(article.fromCaptions)
        assertTrue(article.autoGenerated)
        assertEquals("en", article.language)
        assertTrue(article.sections.isNotEmpty())
        assertTrue(article.readingMinutes > 0)
        assertFalse(article.intro.contains("https://"))
    }

    @Test
    fun descriptionOnlyArticleHasNoSections() {
        val article = ArticleBuilder.fromDescription(details())

        assertFalse(article.fromCaptions)
        assertTrue(article.intro.isNotEmpty())
        assertTrue(article.sections.isEmpty())
    }

    @Test
    fun flattensArticleForCopying() {
        val article = ArticleBuilder.build(
            details = details(),
            cues = listOf(cue(0, 3, "Hello world.")),
            language = "en",
            autoGenerated = false,
        )

        val text = ArticleBuilder.plainText(article)

        assertTrue(text.contains("A talk about Kotlin"))
        assertTrue(text.contains("Hello world."))
        assertTrue(text.contains("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }
}
