package com.jiangood.mytube

import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.blocklistSize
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
    fun blockedChannelMatchesIdOrName() {
        val data = LibraryData(
            blockedChannels = listOf(StoredChannel(channelId = "UC123", name = "Channel")),
        )

        assertTrue(data.isBlocked(video()))
        assertTrue(data.isBlocked(video(uploaderId = null)))
        assertFalse(data.isBlocked(video(uploaderId = "UC999", uploader = "Other")))
    }

    @Test
    fun videosFromAllowedChannelsAreKeptInOrder() {
        val videos = listOf(
            video(id = "one", uploaderId = "UC1", uploader = "One"),
            video(id = "two", uploaderId = "UC2", uploader = "Two"),
            video(id = "three", uploaderId = "UC3", uploader = "Three"),
        )
        val data = LibraryData(
            blockedChannels = listOf(StoredChannel(channelId = "UC2", name = "Two")),
        )

        assertEquals(
            listOf("one", "three"),
            data.filterBlocked(videos).map { it.videoId },
        )
    }

    @Test
    fun blocklistSizeCountsChannelsOnly() {
        val data = LibraryData(
            blockedChannels = listOf(
                StoredChannel(channelId = "UC1", name = "One"),
                StoredChannel(channelId = "UC2", name = "Two"),
            ),
        )

        assertEquals(2, data.blocklistSize())
    }
}
