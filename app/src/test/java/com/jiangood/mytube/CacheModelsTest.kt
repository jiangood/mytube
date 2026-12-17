package com.jiangood.mytube

import com.jiangood.mytube.data.cache.CachedChannelPage
import com.jiangood.mytube.data.cache.CachedPagedComments
import com.jiangood.mytube.data.cache.CachedPagedVideos
import com.jiangood.mytube.data.cache.CachedPlaylistPage
import com.jiangood.mytube.data.cache.toCached
import com.jiangood.mytube.data.cache.toModel
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelItem
import com.jiangood.mytube.data.model.ChannelPage
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PagedComments
import com.jiangood.mytube.data.model.PagedVideos
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.PlaylistPage
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.model.VideoQuality
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.Page

class CacheModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val page = Page(
        "https://www.youtube.com/next",
        "token",
        listOf("first", "second"),
        mapOf("cookie" to "value"),
        byteArrayOf(1, 2, 3),
    )

    private val item = VideoItem(
        videoId = "abc",
        title = "Title",
        uploader = "Uploader",
        uploaderId = "channel",
        uploaderAvatarUrl = "https://img/avatar",
        thumbnailUrl = "https://img/thumb",
        durationSeconds = 90,
        viewCount = 12,
        uploaded = "2 days ago",
        uploadedAt = 1_700_000_000_000,
        isLive = false,
    )

    @Test
    fun `paged videos round trip keeps the pagination token`() {
        val original = PagedVideos(listOf(item), page)

        val restored = json.decodeFromString<CachedPagedVideos>(
            json.encodeToString(original.toCached()),
        ).toModel()

        assertEquals(original.items, restored.items)
        val restoredPage = restored.nextPage as Page
        assertEquals(page.url, restoredPage.url)
        assertEquals(page.id, restoredPage.id)
        assertEquals(page.ids, restoredPage.ids)
        assertEquals(page.cookies, restoredPage.cookies)
        assertEquals(page.body!!.toList(), restoredPage.body!!.toList())
    }

    @Test
    fun `paged search results keep channel items and tokens`() {
        val channel = ChannelItem(
            channelId = "UC123",
            name = "频道",
            avatarUrl = "https://img/avatar",
            subscriberCount = 1_000,
            description = "About",
        )
        val original = PagedVideos(listOf(item), page, listOf(channel))

        val restored = json.decodeFromString<CachedPagedVideos>(
            json.encodeToString(original.toCached()),
        ).toModel()

        assertEquals(original.items, restored.items)
        assertEquals(listOf(channel), restored.channels)
        assertEquals("token", (restored.nextPage as Page).id)
    }

    @Test
    fun `older cached search results without channels still decode`() {
        val legacy = """
            {
              "items": [{
                "videoId": "abc",
                "title": "Title",
                "uploader": "Uploader",
                "uploaderId": "channel",
                "thumbnailUrl": "https://img/thumb",
                "durationSeconds": 90,
                "viewCount": 12,
                "uploaded": "2 days ago"
              }]
            }
        """.trimIndent()

        val restored = json.decodeFromString<CachedPagedVideos>(legacy).toModel()

        assertEquals(1, restored.items.size)
        assertEquals(emptyList<ChannelItem>(), restored.channels)
        assertNull(restored.nextPage)
    }

    @Test
    fun `channel page round trips`() {
        val original = ChannelPage(
            details = ChannelDetails("id", "Name", null, "banner", 5, "About"),
            videos = listOf(item),
            nextPage = page,
        )

        val restored = json.decodeFromString<CachedChannelPage>(
            json.encodeToString(original.toCached()),
        ).toModel()

        assertEquals(original.details, restored.details)
        assertEquals(original.videos, restored.videos)
        assertEquals("token", (restored.nextPage as Page).id)
    }

    @Test
    fun `playlist page round trips`() {
        val original = PlaylistPage(
            details = PlaylistDetails("list", "Mix", "Owner", "channel", null, 30, "desc"),
            items = listOf(item),
            nextPage = null,
        )

        val restored = json.decodeFromString<CachedPlaylistPage>(
            json.encodeToString(original.toCached()),
        ).toModel()

        assertEquals(original.details, restored.details)
        assertEquals(original.items, restored.items)
        assertNull(restored.nextPage)
    }

    @Test
    fun `comments round trip keeps disabled flag`() {
        val original = PagedComments(
            items = listOf(
                CommentItem("c1", "Author", null, "Text", "now", true, 1_700_000_000_000),
            ),
            nextPage = page,
            commentsDisabled = true,
            commentsCount = 42,
        )

        val restored = json.decodeFromString<CachedPagedComments>(
            json.encodeToString(original.toCached()),
        ).toModel()

        assertEquals(original.items, restored.items)
        assertEquals(true, restored.commentsDisabled)
        assertEquals(42, restored.commentsCount)
        assertEquals("token", (restored.nextPage as Page).id)
    }

    @Test
    fun `video details round trip keeps streams and related videos`() {
        val original = VideoDetails(
            videoId = "abc",
            title = "Title",
            description = "Description",
            uploader = "Uploader",
            uploaderId = "channel",
            uploaderAvatarUrl = "https://img/avatar",
            uploaderSubscriberCount = 100,
            viewCount = 200,
            likeCount = 30,
            uploadDate = "1 day ago",
            uploadedAt = 1_700_000_000_000,
            thumbnailUrl = "https://img/thumb",
            durationSeconds = 90,
            qualities = listOf(
                VideoQuality("720p", "https://v", "https://a", 720, 1280, 30, 1, "avc", 22, true),
            ),
            audioTracks = listOf(
                AudioTrack("English", "https://a", 128, "mp4a", "en", "0", AudioTrackKind.ORIGINAL),
            ),
            related = listOf(item),
            hlsUrl = "https://hls",
            dashUrl = null,
            isLive = false,
        )

        val restored = json.decodeFromString<VideoDetails>(json.encodeToString(original))

        assertEquals(original, restored)
    }
}
