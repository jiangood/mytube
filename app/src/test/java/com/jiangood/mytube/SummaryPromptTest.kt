package com.jiangood.mytube

import com.jiangood.mytube.ai.SummaryPrompt
import com.jiangood.mytube.data.model.VideoDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryPromptTest {

    private val details = VideoDetails(
        videoId = "abc",
        title = "Test video",
        description = "A short description",
        uploader = "Channel",
        uploaderId = "channel",
        uploaderAvatarUrl = null,
        uploaderSubscriberCount = 0,
        viewCount = 0,
        likeCount = 0,
        uploadDate = null,
        thumbnailUrl = null,
        durationSeconds = 125,
        qualities = emptyList(),
        audioTracks = emptyList(),
        related = emptyList(),
        hlsUrl = null,
        dashUrl = null,
        isLive = false,
    )

    @Test
    fun alwaysUsesChinesePrompt() {
        val messages = SummaryPrompt.build(details, "你好世界")
        assertEquals("system", messages.first().role)
        assertTrue(messages.first().content.contains("Simplified Chinese"))
        assertTrue(messages.last().content.contains("Title: Test video"))
        assertTrue(messages.last().content.contains("Duration: 2:05"))
        assertTrue(messages.last().content.contains("Transcript:\n你好世界"))
    }

    @Test
    fun keepsFullTranscriptInPrompt() {
        val long = "a".repeat(SummaryPrompt.MAX_TRANSCRIPT_CHARS + 100)
        val messages = SummaryPrompt.build(details, long)
        val user = messages.last().content
        assertTrue(user.contains(long))

        val noDescription = details.copy(description = "")
        val transcriptOnly = SummaryPrompt.build(noDescription, "only captions").last().content
        assertFalse(transcriptOnly.contains("Description:"))
        assertTrue(transcriptOnly.contains("Transcript:\nonly captions"))
    }

    @Test
    fun splitsLongTranscriptsIntoBoundedChunks() {
        val lines = (1..400).joinToString("\n") { "第 $it 句字幕内容" }
        val chunks = SummaryPrompt.chunkTranscript(lines, maxChars = 200)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 200 })
        assertEquals(lines.replace(Regex("\\s+"), " "), chunks.joinToString(" ").replace(Regex("\\s+"), " "))
    }

    @Test
    fun buildsChunkAndCombinePrompts() {
        val chunk = SummaryPrompt.buildChunk(details, "第一段字幕", index = 1, total = 3)
        assertTrue(chunk.last().content.contains("Transcript part 1 of 3:"))
        assertTrue(chunk.first().content.contains("Write in Simplified Chinese"))

        val combine = SummaryPrompt.buildCombine(details, listOf("要点一", "要点二"))
        assertTrue(combine.last().content.contains("Part 1:\n要点一"))
        assertTrue(combine.last().content.contains("Part 2:\n要点二"))
        assertTrue(combine.last().content.contains("Description:\nA short description"))
    }
}
