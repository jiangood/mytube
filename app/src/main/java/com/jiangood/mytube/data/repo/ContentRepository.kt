package com.jiangood.mytube.data.repo

import android.content.Context
import com.jiangood.mytube.data.cache.CachedChannelPage
import com.jiangood.mytube.data.cache.CachedPagedComments
import com.jiangood.mytube.data.cache.CachedPagedVideos
import com.jiangood.mytube.data.cache.CachedPlaylistPage
import com.jiangood.mytube.data.cache.ContentCache
import com.jiangood.mytube.data.cache.toCached
import com.jiangood.mytube.data.cache.toModel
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
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.ChineseText
import com.jiangood.mytube.util.withSimplifiedTitle
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import java.io.File
import java.util.Locale

class ContentRepository(context: Context) {

    private val appContext = context.applicationContext

    private val cache = ContentCache(File(appContext.cacheDir, "content-cache"))

    private val cacheJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    init {
        Extractor.ensureInitialized(appContext)
    }

    suspend fun trending(): List<VideoItem> = withContext(Dispatchers.IO) {
        cached(
            key = cacheKey("trending"),
            ttlMillis = TTL_TRENDING,
            decode = {
                cacheJson.decodeFromString<List<VideoItem>>(it)
                    .map { item -> item.withSimplifiedTitle() }
            },
            encode = { cacheJson.encodeToString(it) },
        ) {
            val extractor = Extractor.service.kioskList.defaultKioskExtractor
            val info = KioskInfo.getInfo(extractor)
            info.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem)
        }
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
                cached(
                    key = cacheKey("search", query.trim(), filter ?: "all"),
                    ttlMillis = TTL_SEARCH,
                    decode = { cacheJson.decodeFromString<CachedPagedVideos>(it).toModel() },
                    encode = { cacheJson.encodeToString(it.toCached()) },
                ) {
                    val info = SearchInfo.getInfo(service, handler)
                    PagedVideos(
                        items = info.relatedItems.filterIsInstance<StreamInfoItem>()
                            .map(::toVideoItem),
                        nextPage = info.nextPage,
                    )
                }
            }
        }

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) {
            emptyList()
        } else {
            cached(
                key = cacheKey("suggestions", query.trim()),
                ttlMillis = TTL_SUGGESTIONS,
                decode = { cacheJson.decodeFromString<List<String>>(it) },
                encode = { cacheJson.encodeToString(it) },
            ) {
                Extractor.service.suggestionExtractor.suggestionList(query)
            }
        }
    }

    suspend fun video(videoId: String): VideoDetails = withContext(Dispatchers.IO) {
        cached(
            key = cacheKey("video", videoId),
            ttlMillis = TTL_VIDEO,
            // Stream URLs are signed and expire, so a cached copy is only
            // reused while every URL it contains still has time left.
            allowStale = false,
            isUsable = ::hasPlayableUrls,
            decode = { cacheJson.decodeFromString<VideoDetails>(it).withSimplifiedTitle() },
            encode = { cacheJson.encodeToString(it) },
        ) {
            loadVideo(videoId)
        }
    }

    private fun loadVideo(videoId: String): VideoDetails {
        val info = StreamInfo.getInfo(Extractor.service, YouTubeUrl.watchUrl(videoId))
        val audioTracks = info.audioStreams.map(::toAudioTrack)
        val qualities = buildQualities(info.videoStreams, info.videoOnlyStreams, audioTracks)
        return VideoDetails(
            videoId = videoId,
            title = ChineseText.toSimplified(info.name.orEmpty()),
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

    suspend fun channel(channelId: String, forceRefresh: Boolean = false): ChannelPage =
        withContext(Dispatchers.IO) {
            cached(
                key = cacheKey("channel", channelId),
                ttlMillis = TTL_CHANNEL,
                forceRefresh = forceRefresh,
                decode = { cacheJson.decodeFromString<CachedChannelPage>(it).toModel() },
                encode = { cacheJson.encodeToString(it.toCached()) },
            ) {
                loadChannel(channelId)
            }
        }

    private fun loadChannel(channelId: String): ChannelPage {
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
        return ChannelPage(
            details = details,
            videos = videos.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
            nextPage = videos.nextPage,
        )
    }

    suspend fun channelVideos(
        channelId: String,
        page: Any? = null,
        forceRefresh: Boolean = false,
    ): PagedVideos =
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
                val channelPage = channel(channelId, forceRefresh)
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
                cached(
                    key = cacheKey("playlist", playlistId),
                    ttlMillis = TTL_PLAYLIST,
                    decode = { cacheJson.decodeFromString<CachedPlaylistPage>(it).toModel() },
                    encode = { cacheJson.encodeToString(it.toCached()) },
                ) {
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
                        items = info.relatedItems.filterIsInstance<StreamInfoItem>()
                            .map(::toVideoItem),
                        nextPage = info.nextPage,
                    )
                }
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
                cached(
                    key = cacheKey("comments", videoId),
                    ttlMillis = TTL_COMMENTS,
                    decode = { cacheJson.decodeFromString<CachedPagedComments>(it).toModel() },
                    encode = { cacheJson.encodeToString(it.toCached()) },
                ) {
                    val info = CommentsInfo.getInfo(Extractor.service, url)
                    PagedComments(
                        items = info.relatedItems.filterIsInstance<CommentsInfoItem>()
                            .map(::toCommentItem),
                        nextPage = info.nextPage,
                        commentsDisabled = info.isCommentsDisabled,
                    )
                }
            }
        }

    private fun toVideoItem(item: StreamInfoItem): VideoItem {
        val id = YouTubeUrl.videoId(item.url).orEmpty()
        return VideoItem(
            videoId = id,
            title = ChineseText.toSimplified(item.name.orEmpty()),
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
        publishedTime = item.textualUploadDate,
        isPinned = item.isPinned,
        publishedAt = item.uploadDate?.instant?.toEpochMilli(),
    )

    private fun List<Image>.bestUrl(): String? =
        maxByOrNull { it.height }?.url

    private fun org.schabi.newpipe.extractor.stream.Description?.contentOrEmpty(): String =
        this?.content.orEmpty()

    // ---- Caching -------------------------------------------------------

    /**
     * Keys are scoped by extractor schema and locale: a language switch changes
     * the payload YouTube returns, so it must not reuse the previous entries.
     */
    private fun cacheKey(vararg parts: String): String = buildString {
        append(CACHE_VERSION)
        append('|')
        append(Locale.getDefault().toLanguageTag())
        parts.forEach { part ->
            append('|')
            append(part)
        }
    }

    private suspend fun <T> cached(
        key: String,
        ttlMillis: Long,
        forceRefresh: Boolean = false,
        allowStale: Boolean = true,
        isUsable: (T) -> Boolean = { true },
        decode: (String) -> T,
        encode: (T) -> String,
        load: suspend () -> T,
    ): T {
        if (!forceRefresh) {
            readCache(key)?.let { raw ->
                val value = runCatching { decode(raw) }.getOrNull()
                if (value != null && isUsable(value)) return value
            }
        }

        return try {
            val fresh = load()
            writeCache(key, encode(fresh), ttlMillis)
            fresh
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // When YouTube rate-limits anonymous access, an expired list is
            // still far more useful than an error screen.
            if (allowStale) {
                readCache(key, allowStale = true)?.let { raw ->
                    val stale = runCatching { decode(raw) }.getOrNull()
                    if (stale != null && isUsable(stale)) {
                        AppLog.i(TAG, "Serving stale cache for $key (${error.javaClass.simpleName})")
                        return stale
                    }
                }
            }
            throw error
        }
    }

    private suspend fun readCache(key: String, allowStale: Boolean = false): String? =
        try {
            cache.read(key, allowStale)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Cache read failed for $key", error)
            null
        }

    private suspend fun writeCache(key: String, payload: String, ttlMillis: Long) {
        try {
            cache.write(key, payload, ttlMillis)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Cache write failed for $key", error)
        }
    }

    /**
     * Signed stream URLs carry an `expire` timestamp (epoch seconds). A cached
     * video is only reused while every URL it contains is still comfortably
     * valid; otherwise the player would open and immediately fail.
     */
    private fun hasPlayableUrls(details: VideoDetails): Boolean {
        val urls = buildList {
            details.qualities.forEach { quality ->
                add(quality.videoUrl)
                quality.audioUrl?.let(::add)
            }
            details.audioTracks.forEach { add(it.url) }
            details.hlsUrl?.let(::add)
            details.dashUrl?.let(::add)
        }.filter { it.isNotBlank() }
        if (urls.isEmpty()) return false
        val deadline = System.currentTimeMillis() + URL_EXPIRY_MARGIN_MS
        return urls.all { url ->
            val expire = url.toHttpUrlOrNull()?.queryParameter("expire")?.toLongOrNull()
            expire == null || expire * 1000L > deadline
        }
    }

    private companion object {
        const val TAG = "Content"
        const val CACHE_VERSION = "content-v1"

        const val TTL_TRENDING = 10 * 60_000L
        const val TTL_SEARCH = 15 * 60_000L
        const val TTL_SUGGESTIONS = 12 * 60 * 60_000L
        const val TTL_VIDEO = 15 * 60_000L
        const val TTL_CHANNEL = 30 * 60_000L
        const val TTL_PLAYLIST = 30 * 60_000L
        const val TTL_COMMENTS = 10 * 60_000L

        const val URL_EXPIRY_MARGIN_MS = 60_000L
    }
}
