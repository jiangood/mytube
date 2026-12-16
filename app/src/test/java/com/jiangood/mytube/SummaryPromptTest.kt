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
    fun truncatesLongTranscripts() {
        val long = "a".repeat(SummaryPrompt.MAX_TRANSCRIPT_CHARS + 100)
        val messages = SummaryPrompt.build(details, long)
        val user = messages.last().content
        assertTrue(user.length < long.length + 300)
        assertTrue(user.endsWith("…"))

        val noDescription = details.copy(description = "")
        val transcriptOnly = SummaryPrompt.build(noDescription, "only captions").last().content
        assertFalse(transcriptOnly.contains("Description:"))
        assertTrue(transcriptOnly.contains("Transcript:\nonly captions"))
    }
}
