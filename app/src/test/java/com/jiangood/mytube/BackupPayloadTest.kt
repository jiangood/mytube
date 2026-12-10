package com.jiangood.mytube

import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.data.local.BackupPayload
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.StoredArticle
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.StoredVideo
import com.jiangood.mytube.data.model.ArticleParagraph
import com.jiangood.mytube.data.model.ArticleSection
import com.jiangood.mytube.data.model.VideoArticle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPayloadTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun roundTripsLibraryAndDownloads() {
        val payload = BackupPayload(
            library = LibraryData(
                favorites = listOf(
                    StoredVideo(
                        videoId = "dQw4w9WgXcQ",
                        title = "Never Gonna Give You Up",
                        uploader = "Rick Astley",
                        durationSeconds = 213,
                        addedAt = 123L,
                    ),
                ),
                history = listOf(
                    StoredVideo(videoId = "abc", title = "History", addedAt = 124L),
                ),
                subscriptions = listOf(
                    StoredChannel(channelId = "UC123", name = "Channel", subscribedAt = 125L),
                ),
                progress = mapOf("dQw4w9WgXcQ" to 42_000L),
                savedArticles = listOf(
                    StoredArticle(
                        article = VideoArticle(
                            videoId = "dQw4w9WgXcQ",
                            title = "Saved article",
                            uploader = "Rick Astley",
                            fromCaptions = true,
                            sections = listOf(
                                ArticleSection(
                                    heading = "Intro",
                                    startSeconds = 0,
                                    paragraphs = listOf(
                                        ArticleParagraph(0, "Never gonna give you up."),
                                    ),
                                ),
                            ),
                        ),
                        savedAt = 126L,
                    ),
                ),
            ),
            downloads = listOf(
                DownloadTask(
                    id = "task",
                    videoId = "dQw4w9WgXcQ",
                    title = "Download",
                    videoUrl = "https://example.com/video.mp4",
                    audioUrl = "https://example.com/audio.m4a",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    outputUri = "content://media/external/video/media/1",
                ),
            ),
        )

        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<BackupPayload>(encoded)

        assertEquals(payload.library.favorites, decoded.library.favorites)
        assertEquals(payload.library.history, decoded.library.history)
        assertEquals(payload.library.subscriptions, decoded.library.subscriptions)
        assertEquals(payload.library.progress, decoded.library.progress)
        assertEquals(payload.library.savedArticles, decoded.library.savedArticles)
        assertEquals(payload.downloads, decoded.downloads)
    }
}
