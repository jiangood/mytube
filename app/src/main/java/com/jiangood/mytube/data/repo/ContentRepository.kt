package com.jiangood.mytube.data.repo

import android.content.Context
import com.jiangood.mytube.data.extractor.Extractor
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelPage
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PagedComments
import com.jiangood.mytube.data.model.PagedVideos
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.PlaylistPage
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

class ContentRepository(context: Context) {

    private val appContext = context.applicationContext

    init {
        Extractor.ensureInitialized(appContext)
    }

    suspend fun trending(): List<VideoItem> = withContext(Dispatchers.IO) {
        val extractor = Extractor.service.kioskList.defaultKioskExtractor
        val info = KioskInfo.getInfo(extractor)
        info.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem)
    }

    suspend fun search(query: String, filter: String? = null, page: Any? = null): PagedVideos =
        withContext(Dispatchers.IO) {
            val service = Extractor.service
            val filters = listOfNotNull(filter?.takeIf { it.isNotBlank() && it != "all" })
            val handler = service.searchQHFactory.fromQuery(query, filters, null)
            if (page is Page) {
                val more = SearchInfo.getMoreItems(service, handler, page)
                PagedVideos(
                    items = more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    nextPage = more.nextPage,
                )
            } else {
                val info = SearchInfo.getInfo(service, handler)
                PagedVideos(
                    items = info.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    nextPage = info.nextPage,
                )
            }
        }

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) emptyList()
        else Extractor.service.suggestionExtractor.suggestionList(query)
    }

    suspend fun video(videoId: String): VideoDetails = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(Extractor.service, YouTubeUrl.watchUrl(videoId))
        val audioTracks = info.audioStreams.map(::toAudioTrack)
        val qualities = buildQualities(info.videoStreams, info.videoOnlyStreams, audioTracks)
        VideoDetails(
            videoId = videoId,
            title = info.name.orEmpty(),
            description = info.description?.content.orEmpty(),
            uploader = info.uploaderName,
            uploaderId = YouTubeUrl.channelId(info.uploaderUrl),
            uploaderAvatarUrl = info.uploaderAvatars.bestUrl(),
            uploaderSubscriberCount = info.uploaderSubscriberCount,
            viewCount = info.viewCount,
            likeCount = info.likeCount,
            uploadDate = info.textualUploadDate,
            uploadedAt = info.uploadDate?.instant?.toEpochMilli(),
            thumbnailUrl = info.thumbnails.bestUrl(),
            durationSeconds = info.duration,
            qualities = qualities,
            audioTracks = audioTracks,
            related = info.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
            hlsUrl = info.hlsUrl,
            dashUrl = info.dashMpdUrl,
            isLive = info.streamType == StreamType.LIVE_STREAM ||
                info.streamType == StreamType.AUDIO_LIVE_STREAM,
        )
    }

    suspend fun videoItem(videoId: String): VideoItem {
        val details = video(videoId)
        return VideoItem(
            videoId = details.videoId,
            title = details.title,
            uploader = details.uploader,
            uploaderId = details.uploaderId,
            uploaderAvatarUrl = details.uploaderAvatarUrl,
            thumbnailUrl = details.thumbnailUrl,
            durationSeconds = details.durationSeconds,
            viewCount = details.viewCount,
            uploaded = details.uploadDate,
            uploadedAt = details.uploadedAt,
            isLive = details.isLive,
        )
    }

    suspend fun channel(channelId: String): ChannelPage = withContext(Dispatchers.IO) {
        val service = Extractor.service
        val url = YouTubeUrl.channelUrl(channelId)
        val info = ChannelInfo.getInfo(service, url)
        val details = ChannelDetails(
            channelId = channelId,
            name = info.name.orEmpty(),
            avatarUrl = info.avatars.bestUrl(),
            bannerUrl = info.banners.bestUrl(),
            subscriberCount = info.subscriberCount,
            description = info.description.orEmpty(),
        )
        val tab = info.tabs.firstOrNull { handler ->
            handler.contentFilters.contains("videos") || handler.url.endsWith("/videos")
        } ?: ListLinkHandler(
            "$url/videos",
            "$url/videos",
            channelId,
            listOf("videos"),
            "",
        )
        val videos = ChannelTabInfo.getInfo(service, tab)
        ChannelPage(
            details = details,
            videos = videos.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
            nextPage = videos.nextPage,
        )
    }

    suspend fun channelVideos(channelId: String, page: Any? = null): PagedVideos =
        withContext(Dispatchers.IO) {
            if (page is Page) {
                val service = Extractor.service
                val url = YouTubeUrl.channelUrl(channelId)
                val handler = ListLinkHandler(
                    "$url/videos",
                    "$url/videos",
                    channelId,
                    listOf("videos"),
                    "",
                )
                val more = ChannelTabInfo.getMoreItems(service, handler, page)
                PagedVideos(
                    items = more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    nextPage = more.nextPage,
                )
            } else {
                // Use the same path as the channel screen: resolve the channel and its real
                // videos tab before loading the first page.
                val channelPage = channel(channelId)
                PagedVideos(
                    items = channelPage.videos,
                    nextPage = channelPage.nextPage,
                )
            }
        }

    suspend fun playlist(playlistId: String, page: Any? = null): PlaylistPage =
        withContext(Dispatchers.IO) {
            val url = "https://www.youtube.com/playlist?list=$playlistId"
            if (page is Page) {
                val more = PlaylistInfo.getMoreItems(Extractor.service, url, page)
                PlaylistPage(
                    items = more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    nextPage = more.nextPage,
                )
            } else {
                val info = PlaylistInfo.getInfo(Extractor.service, url)
                PlaylistPage(
                    details = PlaylistDetails(
                        playlistId = playlistId,
                        name = info.name.orEmpty(),
                        uploader = info.uploaderName,
                        uploaderId = YouTubeUrl.channelId(info.uploaderUrl),
                        thumbnailUrl = info.thumbnails.bestUrl(),
                        streamCount = info.streamCount,
                        description = info.description.content.orEmpty(),
                    ),
                    items = info.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    nextPage = info.nextPage,
                )
            }
        }

    suspend fun comments(videoId: String, page: Any? = null): PagedComments =
        withContext(Dispatchers.IO) {
            val url = YouTubeUrl.watchUrl(videoId)
            if (page is Page) {
                val more = CommentsInfo.getMoreItems(Extractor.service, url, page)
                PagedComments(
                    items = more.items.filterIsInstance<CommentsInfoItem>().map(::toCommentItem),
                    nextPage = more.nextPage,
                )
            } else {
                val info = CommentsInfo.getInfo(Extractor.service, url)
                PagedComments(
                    items = info.relatedItems.filterIsInstance<CommentsInfoItem>().map(::toCommentItem),
                    nextPage = info.nextPage,
                    commentsDisabled = info.isCommentsDisabled,
                )
            }
        }

    private fun toVideoItem(item: StreamInfoItem): VideoItem {
        val id = YouTubeUrl.videoId(item.url).orEmpty()
        return VideoItem(
            videoId = id,
            title = item.name.orEmpty(),
            uploader = item.uploaderName,
            uploaderId = YouTubeUrl.channelId(item.uploaderUrl),
            uploaderAvatarUrl = item.uploaderAvatars.bestUrl(),
            thumbnailUrl = item.thumbnails.bestUrl(),
            durationSeconds = item.duration,
            viewCount = item.viewCount,
            uploaded = item.textualUploadDate,
            uploadedAt = item.uploadDate?.instant?.toEpochMilli(),
            isLive = item.streamType == StreamType.LIVE_STREAM ||
                item.streamType == StreamType.AUDIO_LIVE_STREAM,
        )
    }

    private fun toAudioTrack(stream: AudioStream): AudioTrack {
        val language = stream.audioLocale?.toLanguageTag()
        val kind = when (stream.audioTrackType) {
            org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL -> AudioTrackKind.ORIGINAL
            org.schabi.newpipe.extractor.stream.AudioTrackType.DUBBED -> AudioTrackKind.DUBBED
            org.schabi.newpipe.extractor.stream.AudioTrackType.DESCRIPTIVE -> AudioTrackKind.DESCRIPTIVE
            org.schabi.newpipe.extractor.stream.AudioTrackType.SECONDARY -> AudioTrackKind.SECONDARY
            else -> AudioTrackKind.UNKNOWN
        }
        val label = stream.audioTrackName?.takeIf { it.isNotBlank() }
            ?: language
            ?: "Audio"
        return AudioTrack(
            label = label,
            url = stream.content,
            bitrate = stream.averageBitrate,
            codec = stream.codec,
            language = language,
            trackId = stream.audioTrackId,
            kind = kind,
        )
    }

    private fun buildQualities(
        muxed: List<VideoStream>,
        videoOnly: List<VideoStream>,
        audioTracks: List<AudioTrack>,
    ): List<VideoQuality> {
        val byHeight = linkedMapOf<Int, VideoQuality>()
        muxed.sortedByDescending { it.height }.forEach { stream ->
            val height = stream.height.takeIf { it > 0 } ?: return@forEach
            if (byHeight[height] == null) {
                byHeight[height] = VideoQuality(
                    label = resolutionLabel(stream),
                    videoUrl = stream.content,
                    audioUrl = null,
                    height = height,
                    width = stream.width,
                    fps = stream.fps,
                    bitrate = stream.bitrate,
                    codec = stream.codec,
                    itag = stream.itag,
                    isVideoOnly = false,
                )
            }
        }
        videoOnly.sortedByDescending { it.height }.forEach { stream ->
            val height = stream.height.takeIf { it > 0 } ?: return@forEach
            val existing = byHeight[height]
            if (existing != null && existing.isVideoOnly) return@forEach
            val audio = bestAudioFor(stream, audioTracks) ?: return@forEach
            byHeight[height] = VideoQuality(
                label = resolutionLabel(stream),
                videoUrl = stream.content,
                audioUrl = audio.url,
                height = height,
                width = stream.width,
                fps = stream.fps,
                bitrate = stream.bitrate,
                codec = stream.codec,
                itag = stream.itag,
                isVideoOnly = true,
            )
        }
        return byHeight.values.sortedByDescending { it.height }
    }

    private fun bestAudioFor(video: VideoStream, audioTracks: List<AudioTrack>): AudioTrack? {
        if (audioTracks.isEmpty()) return null
        val original = audioTracks.filter {
            it.kind == AudioTrackKind.ORIGINAL || it.kind == AudioTrackKind.UNKNOWN
        }.ifEmpty { audioTracks }
        val container = video.format?.suffix
        val matching = original.filter { track ->
            when (container) {
                MediaFormat.MPEG_4.suffix -> track.codec?.contains("mp4a", true) == true ||
                    track.url.contains("mime=audio%2Fmp4", true) ||
                    track.url.contains("mime=audio/mp4", true)
                MediaFormat.WEBM.suffix -> track.codec?.contains("opus", true) == true ||
                    track.url.contains("mime=audio%2Fwebm", true) ||
                    track.url.contains("mime=audio/webm", true)
                else -> false
            }
        }
        return (matching.ifEmpty { original }).maxByOrNull { it.bitrate }
    }

    private fun resolutionLabel(stream: VideoStream): String {
        val height = stream.height.takeIf { it > 0 }
        return when {
            height != null && stream.fps > 30 -> "${height}p${stream.fps}"
            height != null -> "${height}p"
            stream.resolution.isNullOrBlank().not() -> stream.resolution
            else -> "Video"
        }
    }

    private fun toCommentItem(item: CommentsInfoItem) = CommentItem(
        commentId = item.commentId.orEmpty(),
        author = item.uploaderName.orEmpty(),
        authorAvatarUrl = item.uploaderAvatars.bestUrl(),
        text = item.commentText.content.orEmpty(),
        likeCount = item.likeCount,
        publishedTime = item.textualUploadDate,
        isPinned = item.isPinned,
    )

    private fun List<Image>.bestUrl(): String? =
        maxByOrNull { it.height }?.url

    private fun org.schabi.newpipe.extractor.stream.Description?.contentOrEmpty(): String =
        this?.content.orEmpty()
}
