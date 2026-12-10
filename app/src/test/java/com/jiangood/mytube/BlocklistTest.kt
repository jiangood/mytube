package com.jiangood.mytube

import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.StoredVideo
import com.jiangood.mytube.data.local.filterBlocked
import com.jiangood.mytube.data.local.isBlocked
import com.jiangood.mytube.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocklistTest {

    private fun video(
        id: String = "video",
        title: String = "A video",
        uploader: String? = "Channel",
        uploaderId: String? = "UC123",
    ) = VideoItem(
        videoId = id,
        title = title,
        uploader = uploader,
        uploaderId = uploaderId,
        thumbnailUrl = null,
        durationSeconds = 60,
        viewCount = 10,
        uploaded = "today",
    )

    @Test
    fun blockedVideoIsHidden() {
        val data = LibraryData(
            blockedVideos = listOf(StoredVideo(videoId = "video", title = "A video")),
        )

        assertTrue(data.isBlocked(video()))
        assertFalse(data.isBlocked(video(id = "other")))
    }

    @Test
    fun blockedChannelMatchesIdOrName() {
        val data = LibraryData(
            blockedChannels = listOf(StoredChannel(channelId = "UC123", name = "Channel")),
        )

        assertTrue(data.isBlocked(video()))
        assertTrue(data.isBlocked(video(uploaderId = null)))
        assertFalse(data.isBlocked(video(uploaderId = "UC999", uploader = "Other")))
    }

    @Test
    fun keywordMatchesTitleAndUploaderIgnoringCase() {
        val data = LibraryData(blockedKeywords = listOf("spoiler", "news"))

        assertTrue(data.isBlocked(video(title = "Big SPOILER inside")))
        assertTrue(data.isBlocked(video(title = "Something", uploader = "Daily News")))
        assertFalse(data.isBlocked(video(title = "Something else", uploader = "Other")))
    }

    @Test
    fun filterBlockedKeepsAllowedOrderAndIgnoresBlankKeywords() {
        val videos = listOf(video(id = "one"), video(id = "two"), video(id = "three"))
        val data = LibraryData(
            blockedVideos = listOf(StoredVideo(videoId = "two", title = "Two")),
            blockedKeywords = listOf(" ", ""),
        )

        assertEquals(
            listOf("one", "three"),
            data.filterBlocked(videos).map { it.videoId },
        )
    }
}
