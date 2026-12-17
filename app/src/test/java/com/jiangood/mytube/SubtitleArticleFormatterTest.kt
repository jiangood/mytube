package com.jiangood.mytube

import com.jiangood.mytube.data.model.SubtitleCue
import com.jiangood.mytube.ui.player.SubtitleArticleFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleArticleFormatterTest {

    @Test
    fun joinsChineseCuesIntoNaturalParagraphsWithoutTimestamps() {
        val cues = listOf(
            SubtitleCue(startMs = 0, endMs = 1_500, text = "今天我们来聊"),
            SubtitleCue(startMs = 1_500, endMs = 3_000, text = "如何提高专注力。"),
            SubtitleCue(startMs = 3_000, endMs = 4_500, text = "第一个方法是"),
            SubtitleCue(startMs = 4_500, endMs = 6_000, text = "减少手机干扰！"),
            SubtitleCue(startMs = 10_000, endMs = 12_000, text = "接下来看看"),
            SubtitleCue(startMs = 12_000, endMs = 14_000, text = "环境的影响。"),
        )
        val paragraphs = SubtitleArticleFormatter.paragraphs(cues)
        assertEquals(
            listOf(
                "今天我们来聊如何提高专注力。第一个方法是减少手机干扰！",
                "接下来看看环境的影响。",
            ),
            paragraphs,
        )
        val article = SubtitleArticleFormatter.format(cues)
        assertTrue(article.contains("\n\n"))
        assertFalse(article.contains("00:0"))
        assertFalse(article.contains("：0"))
    }

    @Test
    fun skipsDuplicateCuesAndAddsSpacesForLatinText() {
        val cues = listOf(
            SubtitleCue(startMs = 0, endMs = 1_000, text = "Hello  world"),
            SubtitleCue(startMs = 1_000, endMs = 2_000, text = "Hello  world"),
            SubtitleCue(startMs = 2_000, endMs = 3_000, text = "this is"),
            SubtitleCue(startMs = 3_000, endMs = 4_000, text = "a test."),
        )
        assertEquals(
            listOf("Hello world this is a test."),
            SubtitleArticleFormatter.paragraphs(cues),
        )
    }

    @Test
    fun breaksLongTextIntoSeveralParagraphs() {
        val cues = (1..40).map { index ->
            SubtitleCue(
                startMs = index * 1_000L,
                endMs = index * 1_000L + 900L,
                text = "第${index}句用来测试段落长度控制。",
            )
        }
        val paragraphs = SubtitleArticleFormatter.paragraphs(cues)
        assertTrue(paragraphs.size > 1)
        assertTrue(paragraphs.all { it.length <= 400 })
    }
}
