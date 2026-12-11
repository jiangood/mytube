package com.jiangood.mytube.data.repo

import android.content.Context
import com.jiangood.mytube.data.extractor.Extractor
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelPage
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PagedComments
import com.jiangood.mytube.data.model.PagedVideos
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.PlaylistPage
import com.jiangood.mytube.data.model.SubtitleTrack
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.data.subtitle.SubtitleCue
import com.jiangood.mytube.data.subtitle.SubtitleParser
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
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
import java.io.IOException
import java.util.concurrent.TimeUnit

class ContentRepository(context: Context) {

    private val appContext = context.applicationContext

    private val captionClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()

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
        val subtitles = runCatching { info.subtitles }
            .onFailure { AppLog.w(TAG, "Could not read subtitle tracks for $videoId", it) }
            .getOrDefault(emptyList())
            .mapNotNull { subtitle ->
                val url = subtitle.content.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SubtitleTrack(
                    label = subtitle.displayLanguageName.ifBlank {
                        subtitle.languageTag ?: "Subtitles"
                    },
                    url = url,
                    language = subtitle.languageTag,
                    mimeType = subtitle.format?.mimeType ?: "text/vtt",
                    autoGenerated = subtitle.isAutoGenerated,
                )
            }
            .distinctBy { it.url }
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
            subtitles = subtitles,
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

    /**
     * Downloads and parses a subtitle track for the transcript popup.
     *
     * YouTube's timed-text endpoint is picky: the URL handed out by the
     * extractor only answers with usable cues for some combinations of client
     * and video. Try the URL as-is and the common `fmt` variants, and keep the
     * first response that parses into text.
     */
    suspend fun captions(track: SubtitleTrack): List<SubtitleCue> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null

        for (url in captionCandidates(track.url)) {
            val body = try {
                downloadCaption(url, track.language)
            } catch (error: CaptionHttpException) {
                lastError = error
                AppLog.w(TAG, "Caption request failed (${describeCaptionUrl(url)})", error)
                if (error.code == 429) break
                continue
            } catch (error: IOException) {
                lastError = error
                AppLog.w(TAG, "Caption request failed (${describeCaptionUrl(url)})", error)
                break
            } catch (error: Exception) {
                lastError = error
                AppLog.w(TAG, "Caption request failed (${describeCaptionUrl(url)})", error)
                continue
            }
            val cues = runCatching { SubtitleParser.parse(body) }
                .onFailure { AppLog.w(TAG, "Caption parse failed (${describeCaptionUrl(url)})", it) }
                .getOrDefault(emptyList())
            if (cues.isNotEmpty()) return@withContext cues
            AppLog.w(
                TAG,
                "Caption response had no cues: ${body.length} chars, " +
                    "starts with \"${body.trimStart().take(60)}\" " +
                    "(${describeCaptionUrl(url)})",
            )
        }

        // Last resort: the extractor's downloader carries the same cookies
        // and User-Agent as the request that produced the URL.
        val fallback = runCatching { NewPipe.getDownloader().get(track.url).responseBody() }
            .onFailure { AppLog.w(TAG, "Caption fallback via extractor failed", it) }
            .getOrNull()
        if (!fallback.isNullOrBlank()) {
            val cues = runCatching { SubtitleParser.parse(fallback) }.getOrDefault(emptyList())
            if (cues.isNotEmpty()) return@withContext cues
        }

        throw lastError ?: IllegalStateException(
            "No caption data for ${describeCaptionUrl(track.url)}",
        )
    }

    private fun downloadCaption(url: String, language: String?): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MyTubeDownloader.USER_AGENT)
            .header("Accept", "text/vtt,text/plain,application/xml,application/json,*/*")
            .header("Accept-Language", language?.replace('-', '_') ?: "en")
            .header("Referer", "https://www.youtube.com/")
            // Without the consent cookie YouTube may answer with a redirect to
            // its cookie-consent page, which parses to zero cues.
            .header("Cookie", "SOCS=CAI")
            .build()
        captionClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CaptionHttpException(response.code)
            }
            return body
        }
    }

    /**
     * The extractor appends its own `fmt` parameter; changing it is usually
     * enough to make YouTube answer, but some clients only reply to one of the
     * formats below. `null` keeps the URL exactly as extracted.
     */
    private fun captionCandidates(raw: String): List<String> {
        val url = normalizeCaptionUrl(raw)
        val parsed = url.toHttpUrlOrNull() ?: return listOf(url)
        if (!parsed.host.contains("youtube", ignoreCase = true)) return listOf(url)
        return listOf<String?>(null, "vtt", "json3", "srv3")
            .mapNotNull { format ->
                if (format == null) url
                else parsed.newBuilder().setQueryParameter("fmt", format).build().toString()
            }
            .distinct()
    }

    /** NewPipe occasionally hands out protocol-relative timed-text URLs. */
    private fun normalizeCaptionUrl(raw: String): String {
        val url = raw.trim()
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "https://www.youtube.com$url"
            else -> url
        }
    }

    private fun describeCaptionUrl(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return url.take(120)
        return buildString {
            append(parsed.host).append(parsed.encodedPath)
            append(" fmt=").append(parsed.queryParameter("fmt") ?: "-")
            parsed.queryParameter("lang")?.let { append(" lang=").append(it) }
            if (parsed.queryParameter("kind") != null) append(" kind=asr")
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

    private companion object {
        const val TAG = "Subtitles"
    }

    private class CaptionHttpException(val code: Int) : IOException("HTTP $code")
}
