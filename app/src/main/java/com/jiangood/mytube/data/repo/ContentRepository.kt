package com.jiangood.mytube.data.repo

import android.content.Context
import com.jiangood.mytube.data.cache.CachedChannelPage
import com.jiangood.mytube.data.cache.CachedPagedComments
import com.jiangood.mytube.data.cache.CachedPagedVideos
import com.jiangood.mytube.ai.TranscriptParser
import com.jiangood.mytube.data.cache.CacheStats
import com.jiangood.mytube.data.cache.CachedPlaylistPage
import com.jiangood.mytube.data.cache.ContentCache
import com.jiangood.mytube.data.cache.toCached
import com.jiangood.mytube.data.cache.toModel
import com.jiangood.mytube.data.extractor.CaptionTrack
import com.jiangood.mytube.data.extractor.Extractor
import com.jiangood.mytube.data.extractor.YouTubeCaptions
import com.jiangood.mytube.data.extractor.channelFeedUrl
import com.jiangood.mytube.data.extractor.parseChannelFeedTitles
import com.jiangood.mytube.data.local.ContentStore
import com.jiangood.mytube.data.local.MyTubeDatabase
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelPage
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PagedComments
import com.jiangood.mytube.data.model.PagedVideos
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.PlaylistPage
import com.jiangood.mytube.data.model.SubtitleCue
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.ChineseText
import com.jiangood.mytube.util.SubtitleLanguage
import com.jiangood.mytube.util.withSimplifiedTitle
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class VideoUploadTime(
    val uploadedAt: Long? = null,
    val uploadDate: String? = null,
)

class ContentRepository(context: Context) {

    private val appContext = context.applicationContext

    private val cache = ContentCache(
        database = MyTubeDatabase.get(appContext),
        legacyDirectory = File(appContext.cacheDir, "content-cache"),
    )

    private val local = ContentStore(MyTubeDatabase.get(appContext))

    /** Refreshes stale pages without blocking the screen that is reading them. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshingKeys = ConcurrentHashMap.newKeySet<String>()
    private val lastRefreshAt = ConcurrentHashMap<String, Long>()

    private val cacheJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    init {
        Extractor.ensureInitialized(appContext)
    }

    suspend fun trending(forceRefresh: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val key = cacheKey("trending")
            if (forceRefresh) {
                return@withContext try {
                    fetchTrending(key)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    local.feedVideos("trending")
                        .map { it.withSimplifiedTitle() }
                        .takeIf { it.isNotEmpty() }
                        ?: readTrendingCache(key)
                        ?: throw error
                }
            }
            val localItems = local.feedVideos("trending").map { it.withSimplifiedTitle() }
            if (localItems.isNotEmpty()) {
                refreshIfStale(key) { fetchTrending(key) }
                return@withContext localItems
            }
            // Entries written before the relational tables existed are still read
            // from the payload cache and promoted on first access.
            readTrendingCache(key)?.let { items ->
                runCatching { local.replaceFeed("trending", items) }
                refreshIfStale(key) { fetchTrending(key) }
                return@withContext items
            }
            fetchTrending(key)
        }

    private suspend fun readTrendingCache(key: String): List<VideoItem>? =
        readCache(key, allowStale = true)?.let { raw ->
            runCatching {
                cacheJson.decodeFromString<List<VideoItem>>(raw)
            }.getOrNull()
        }?.takeIf { it.isNotEmpty() }?.map { it.withSimplifiedTitle() }

    private suspend fun fetchTrending(key: String): List<VideoItem> {
        val extractor = Extractor.service.kioskList.defaultKioskExtractor
        val info = KioskInfo.getInfo(extractor)
        val items = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map(::toVideoItem)
            .map { it.withSimplifiedTitle() }
        writeCache(key, cacheJson.encodeToString(items), TTL_TRENDING, "trending")
        runCatching { local.replaceFeed("trending", items) }
        return items
    }

    /**
     * Builds a candidate pool for random discovery from everything already
     * known locally, the YouTube trending feed, and an older page from a few
     * randomly picked subscribed channels. The caller shuffles and pages
     * through the pool, so repeated shuffles stay instant and offline-safe.
     */
    suspend fun discoverVideos(
        subscriptions: List<StoredChannel>,
        forceRefresh: Boolean = false,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val candidates = linkedMapOf<String, VideoItem>()
        local.recentVideos(LOCAL_DISCOVERY_LIMIT)
            .forEach { addDiscoverCandidate(candidates, it) }
        var lastFailure: Throwable? = null
        supervisorScope {
            val trendingJob = async {
                runDiscoverySource("trending") { trending(forceRefresh) }
            }
            val backlogJob = async {
                runDiscoverySource("subscription backlog") {
                    subscriptionBacklog(subscriptions)
                }
            }
            val trendingResult = trendingJob.await()
            val backlogResult = backlogJob.await()
            lastFailure = trendingResult.exceptionOrNull()
                ?: backlogResult.exceptionOrNull()
            trendingResult.getOrDefault(emptyList()).forEach {
                addDiscoverCandidate(candidates, it)
            }
            backlogResult.getOrDefault(emptyList()).forEach {
                addDiscoverCandidate(candidates, it)
            }
        }
        if (candidates.isEmpty() && lastFailure != null) throw lastFailure
        candidates.values.toList()
    }

    private fun addDiscoverCandidate(
        candidates: MutableMap<String, VideoItem>,
        item: VideoItem,
    ) {
        if (item.videoId.isBlank() || item.requiresMembership) return
        candidates.putIfAbsent(item.videoId, item.withSimplifiedTitle())
    }

    private suspend fun <T> runDiscoverySource(
        name: String,
        block: suspend () -> T,
    ): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AppLog.w(TAG, "Discovery source $name failed", error)
        Result.failure(error)
    }

    private suspend fun subscriptionBacklog(
        subscriptions: List<StoredChannel>,
    ): List<VideoItem> {
        if (subscriptions.isEmpty()) return emptyList()
        val picks = subscriptions.shuffled().take(DISCOVERY_CHANNELS)
        val semaphore = Semaphore(DISCOVERY_CONCURRENCY)
        return supervisorScope {
            picks.map { channel ->
                async {
                    semaphore.withPermit {
                        runCatching {
                            val first = channelVideos(channel.channelId)
                            val next = first.nextPage as? Page
                                ?: return@runCatching first.items
                            first.items + channelVideos(channel.channelId, page = next).items
                        }.getOrElse { error ->
                            if (error is CancellationException) throw error
                            AppLog.w(
                                TAG,
                                "Discovery backlog failed for ${channel.channelId}",
                                error,
                            )
                            emptyList()
                        }
                    }
                }
            }.awaitAll().flatten()
        }
    }

    suspend fun search(query: String, filter: String? = null, page: Any? = null): PagedVideos =
        withContext(Dispatchers.IO) {
            val service = Extractor.service
            val filters = listOfNotNull(filter?.takeIf { it.isNotBlank() && it != "all" })
            val handler = service.searchQHFactory.fromQuery(query, filters, null)
            if (page is Page) {
                val more = SearchInfo.getMoreItems(service, handler, page)
                val items = more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem)
                runCatching { local.appendSearchResults(query.trim(), filter, items) }
                PagedVideos(items = items, nextPage = more.nextPage)
            } else {
                val key = cacheKey("search", query.trim(), filter ?: "all")
                val cachedPage = readCache(key, allowStale = true)?.let { raw ->
                    runCatching {
                        cacheJson.decodeFromString<CachedPagedVideos>(raw)
                    }.getOrNull()
                }
                val localItems = local.searchVideos(query.trim(), filter)
                    .map { it.withSimplifiedTitle() }
                if (localItems.isNotEmpty()) {
                    refreshIfStale(key) { fetchSearch(key, query, filter) }
                    return@withContext PagedVideos(
                        items = localItems,
                        nextPage = cachedPage?.nextPage?.toPage(),
                    )
                }
                if (cachedPage != null && cachedPage.items.isNotEmpty()) {
                    val model = cachedPage.toModel()
                    runCatching { local.replaceSearchResults(query.trim(), filter, model.items) }
                    refreshIfStale(key) { fetchSearch(key, query, filter) }
                    return@withContext model
                }
                fetchSearch(key, query, filter)
            }
        }

    private suspend fun fetchSearch(key: String, query: String, filter: String?): PagedVideos {
        val service = Extractor.service
        val filters = listOfNotNull(filter?.takeIf { it.isNotBlank() && it != "all" })
        val handler = service.searchQHFactory.fromQuery(query, filters, null)
        val info = SearchInfo.getInfo(service, handler)
        val page = PagedVideos(
            items = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map(::toVideoItem),
            nextPage = info.nextPage,
        )
        writeCache(key, cacheJson.encodeToString(page.toCached()), TTL_SEARCH, "search")
        runCatching { local.replaceSearchResults(query.trim(), filter, page.items) }
        return page
    }

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) {
            emptyList()
        } else {
            cached(
                key = cacheKey("suggestions", query.trim()),
                ttlMillis = TTL_SUGGESTIONS,
                kind = "suggestions",
                decode = { cacheJson.decodeFromString<List<String>>(it) },
                encode = { cacheJson.encodeToString(it) },
            ) {
                Extractor.service.suggestionExtractor.suggestionList(query)
            }
        }
    }

    suspend fun video(videoId: String): VideoDetails = withContext(Dispatchers.IO) {
        val details = cached(
            key = cacheKey("video", videoId),
            ttlMillis = TTL_VIDEO,
            kind = "video",
            entityId = videoId,
            // Stream URLs are signed and expire, so a cached copy is only
            // reused while every URL it contains still has time left.
            allowStale = false,
            isUsable = ::hasPlayableUrls,
            decode = { cacheJson.decodeFromString<VideoDetails>(it).withSimplifiedTitle() },
            encode = { cacheJson.encodeToString(it) },
        ) {
            loadVideo(videoId)
        }
        // Mirror the metadata and related videos into the relational tables so
        // search history, related lists and downloads all share one local copy.
        runCatching { local.saveVideoDetails(details) }
        details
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
        val details = try {
            video(videoId)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // Searching a pasted link still works offline when the video was
            // seen in a feed, channel or search result before.
            return local.video(videoId) ?: throw error
        }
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
            val key = cacheKey("channel-v2", channelId)
            if (forceRefresh) {
                return@withContext try {
                    fetchChannel(key, channelId, forceRefresh = true)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    // A failed refresh should not replace a usable offline copy
                    // with an error screen.
                    localChannelPage(channelId, key) ?: throw error
                }
            }
            localChannelPage(channelId, key)?.let { page ->
                refreshIfStale(key) { fetchChannel(key, channelId, forceRefresh = false) }
                return@withContext page
            }
            readCachedChannelPage(key)?.let { cached ->
                val page = cached.toModel()
                storeChannelPage(channelId, page)
                refreshIfStale(key) { fetchChannel(key, channelId, forceRefresh = false) }
                return@withContext page
            }
            fetchChannel(key, channelId, forceRefresh = true)
        }

    private suspend fun localChannelPage(channelId: String, key: String): ChannelPage? {
        val details = local.channel(channelId)
        val videos = local.channelVideos(channelId).map { it.withSimplifiedTitle() }
        val cached = readCachedChannelPage(key)
        // A channel row may only contain the uploader summary stored with a
        // video. That is not a full channel page yet, so fall through to the
        // network instead of showing an empty video list.
        if (details == null && videos.isEmpty()) return null
        if (videos.isEmpty() && cached == null) return null
        return ChannelPage(
            details = details ?: ChannelDetails(
                channelId = channelId,
                name = "",
                avatarUrl = null,
                bannerUrl = null,
                subscriberCount = 0,
                description = "",
            ),
            videos = videos,
            nextPage = cached?.nextPage?.toPage(),
        )
    }

    private suspend fun fetchChannel(
        key: String,
        channelId: String,
        forceRefresh: Boolean,
    ): ChannelPage {
        val page = loadChannel(channelId, forceRefresh)
        writeCache(
            key = key,
            payload = cacheJson.encodeToString(page.toCached()),
            ttlMillis = TTL_CHANNEL,
            kind = "channel",
            entityId = channelId,
        )
        storeChannelPage(channelId, page)
        return page
    }

    private fun storeChannelPage(channelId: String, page: ChannelPage) {
        runCatching {
            local.saveChannel(page.details)
            local.replaceChannelVideos(channelId, page.videos)
        }
    }

    private suspend fun readCachedChannelPage(key: String): CachedChannelPage? =
        readCache(key, allowStale = true)?.let { raw ->
            runCatching { cacheJson.decodeFromString<CachedChannelPage>(raw) }.getOrNull()
        }

    private suspend fun loadChannel(channelId: String, forceRefresh: Boolean): ChannelPage {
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
            videos = withOriginalTitles(
                videos.relatedItems.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                channelId,
                forceRefresh,
            ),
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
                val items = withOriginalTitles(
                    more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem),
                    channelId,
                    forceRefresh,
                )
                runCatching { local.appendChannelVideos(channelId, items) }
                PagedVideos(
                    items = items,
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

    /**
     * Channel listings are auto-translated into English because the extractor
     * pins InnerTube requests to `en-GB`. The channel feed keeps the original
     * title, which is what the player shows, so prefer it whenever the feed
     * covers a listed video.
     */
    private suspend fun withOriginalTitles(
        videos: List<VideoItem>,
        channelId: String,
        forceRefresh: Boolean,
    ): List<VideoItem> {
        if (videos.isEmpty()) return videos
        val titles = runCatching { channelFeedTitles(channelId, forceRefresh) }
            .onFailure { AppLog.w(TAG, "Channel feed failed for $channelId", it) }
            .getOrDefault(emptyMap())
        if (titles.isEmpty()) return videos
        return videos.map { video ->
            val original = titles[video.videoId]?.takeIf { it.isNotBlank() }
            if (original == null) {
                video
            } else {
                video.copy(title = ChineseText.toSimplified(original))
            }
        }
    }

    private suspend fun channelFeedTitles(
        channelId: String,
        forceRefresh: Boolean,
    ): Map<String, String> = cached(
        key = cacheKey("channel-feed", channelId),
        ttlMillis = TTL_CHANNEL_FEED,
        kind = "channel-feed",
        entityId = channelId,
        forceRefresh = forceRefresh,
        decode = { cacheJson.decodeFromString<Map<String, String>>(it) },
        encode = { cacheJson.encodeToString(it) },
    ) {
        val response = NewPipe.getDownloader().get(channelFeedUrl(channelId))
        if (response.responseCode() == 200) {
            parseChannelFeedTitles(response.responseBody())
        } else {
            emptyMap()
        }
    }

    suspend fun playlist(playlistId: String, page: Any? = null): PlaylistPage =
        withContext(Dispatchers.IO) {
            val key = cacheKey("playlist", playlistId)
            val url = "https://www.youtube.com/playlist?list=$playlistId"
            if (page is Page) {
                val more = PlaylistInfo.getMoreItems(Extractor.service, url, page)
                val items = more.items.filterIsInstance<StreamInfoItem>().map(::toVideoItem)
                runCatching { local.appendPlaylistVideos(playlistId, items) }
                PlaylistPage(
                    items = items,
                    nextPage = more.nextPage,
                )
            } else {
                localPlaylistPage(playlistId, key)?.let { localPage ->
                    refreshIfStale(key) { fetchPlaylist(key, playlistId, url) }
                    return@withContext localPage
                }
                readCachedPlaylistPage(key)?.let { cached ->
                    val model = cached.toModel()
                    storePlaylistPage(playlistId, model)
                    refreshIfStale(key) { fetchPlaylist(key, playlistId, url) }
                    return@withContext model
                }
                fetchPlaylist(key, playlistId, url)
            }
        }

    private suspend fun localPlaylistPage(playlistId: String, key: String): PlaylistPage? {
        val details = local.playlist(playlistId)
        val items = local.playlistVideos(playlistId).map { it.withSimplifiedTitle() }
        if (details == null && items.isEmpty()) return null
        return PlaylistPage(
            details = details,
            items = items,
            nextPage = readCachedPlaylistPage(key)?.nextPage?.toPage(),
        )
    }

    private suspend fun fetchPlaylist(
        key: String,
        playlistId: String,
        url: String,
    ): PlaylistPage {
        val info = PlaylistInfo.getInfo(Extractor.service, url)
        val page = PlaylistPage(
            details = PlaylistDetails(
                playlistId = playlistId,
                name = info.name.orEmpty(),
                uploader = info.uploaderName,
                uploaderId = YouTubeUrl.channelId(info.uploaderUrl),
                thumbnailUrl = info.thumbnails.bestUrl(),
                streamCount = info.streamCount,
                description = info.description.content.orEmpty(),
            ),
            items = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map(::toVideoItem),
            nextPage = info.nextPage,
        )
        writeCache(
            key = key,
            payload = cacheJson.encodeToString(page.toCached()),
            ttlMillis = TTL_PLAYLIST,
            kind = "playlist",
            entityId = playlistId,
        )
        storePlaylistPage(playlistId, page)
        return page
    }

    private fun storePlaylistPage(playlistId: String, page: PlaylistPage) {
        runCatching {
            page.details?.let(local::savePlaylist)
            local.replacePlaylistVideos(playlistId, page.items)
        }
    }

    private suspend fun readCachedPlaylistPage(key: String): CachedPlaylistPage? =
        readCache(key, allowStale = true)?.let { raw ->
            runCatching { cacheJson.decodeFromString<CachedPlaylistPage>(raw) }.getOrNull()
        }

    suspend fun comments(videoId: String, page: Any? = null): PagedComments =
        withContext(Dispatchers.IO) {
            val url = YouTubeUrl.watchUrl(videoId)
            val key = cacheKey("comments", videoId)
            if (page is Page) {
                val more = CommentsInfo.getMoreItems(Extractor.service, url, page)
                val items = more.items
                    .filterIsInstance<CommentsInfoItem>()
                    .map(::toCommentItem)
                runCatching { local.appendComments(videoId, items) }
                PagedComments(
                    items = items,
                    nextPage = more.nextPage,
                    commentsCount = local.commentsCount(videoId)?.takeIf { it > 0 },
                )
            } else {
                val commentsDisabled = local.commentsState(videoId)
                if (commentsDisabled != null) {
                    refreshIfStale(key) { fetchComments(key, videoId, url) }
                    return@withContext PagedComments(
                        items = local.comments(videoId),
                        nextPage = readCachedComments(key)?.nextPage?.toPage(),
                        commentsDisabled = commentsDisabled,
                        commentsCount = local.commentsCount(videoId)?.takeIf { it > 0 }
                            ?: readCachedComments(key)?.commentsCount?.takeIf { it > 0 },
                    )
                }
                readCachedComments(key)?.let { cached ->
                    val model = cached.toModel()
                    runCatching {
                        local.replaceComments(
                            videoId,
                            model.items,
                            model.commentsDisabled,
                            model.commentsCount ?: 0,
                        )
                    }
                    refreshIfStale(key) { fetchComments(key, videoId, url) }
                    return@withContext model
                }
                fetchComments(key, videoId, url)
            }
        }

    private suspend fun fetchComments(
        key: String,
        videoId: String,
        url: String,
    ): PagedComments {
        val info = CommentsInfo.getInfo(Extractor.service, url)
        val page = PagedComments(
            items = info.relatedItems
                .filterIsInstance<CommentsInfoItem>()
                .map(::toCommentItem),
            nextPage = info.nextPage,
            commentsDisabled = info.isCommentsDisabled,
            commentsCount = info.commentsCount.takeIf { it > 0 },
        )
        writeCache(
            key = key,
            payload = cacheJson.encodeToString(page.toCached()),
            ttlMillis = TTL_COMMENTS,
            kind = "comments",
            entityId = videoId,
        )
        runCatching {
            local.replaceComments(
                videoId,
                page.items,
                page.commentsDisabled,
                page.commentsCount ?: 0,
            )
        }
        return page
    }

    private suspend fun readCachedComments(key: String): CachedPagedComments? =
        readCache(key, allowStale = true)?.let { raw ->
            runCatching { cacheJson.decodeFromString<CachedPagedComments>(raw) }.getOrNull()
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
            requiresMembership = item.requiresMembership(),
        )
    }

    private fun StreamInfoItem.requiresMembership(): Boolean = when (contentAvailability) {
        ContentAvailability.MEMBERSHIP, ContentAvailability.PAID -> true
        else -> false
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
     * Keys are scoped by extractor schema and the fixed Chinese locale so they
     * match the payload YouTube returns.
     */
    private fun cacheKey(vararg parts: String): String = buildString {
        append(CACHE_VERSION)
        append('|')
        append("zh-CN")
        parts.forEach { part ->
            append('|')
            append(part)
        }
    }

    private suspend fun <T> cached(
        key: String,
        ttlMillis: Long,
        kind: String,
        entityId: String? = null,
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
            writeCache(key, encode(fresh), ttlMillis, kind, entityId)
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

    /**
     * When a local page is already on screen, a stale copy is refreshed in the
     * background so the next visit (or the next app start) sees newer data
     * without ever making the current screen wait for the network.
     */
    private suspend fun refreshIfStale(key: String, refresh: suspend () -> Unit) {
        if (readCache(key) != null) return
        val now = System.currentTimeMillis()
        val last = lastRefreshAt[key] ?: 0L
        if (now - last < REFRESH_COOLDOWN_MS) return
        if (!refreshingKeys.add(key)) return
        lastRefreshAt[key] = now
        background.launch {
            try {
                refresh()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w(TAG, "Background refresh failed for $key", error)
            } finally {
                refreshingKeys.remove(key)
            }
        }
    }

    private suspend fun writeCache(
        key: String,
        payload: String,
        ttlMillis: Long,
        kind: String = "",
        entityId: String? = null,
        pinned: Boolean = false,
    ) {
        try {
            cache.write(key, payload, ttlMillis, kind, entityId, pinned)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Cache write failed for $key", error)
        }
    }

    /**
     * Keeps everything needed to watch [details] offline: the metadata
     * (description, related videos, stream info) and the first page of
     * comments. These rows are pinned, so clearing normal cached pages keeps
     * them for downloaded videos.
     */
    suspend fun cacheForOffline(details: VideoDetails) = withContext(Dispatchers.IO) {
        val normalized = details.withSimplifiedTitle()
        val videoKey = cacheKey("video", details.videoId)
        writeCache(
            key = videoKey,
            payload = cacheJson.encodeToString(normalized),
            ttlMillis = TTL_VIDEO,
            kind = "video",
            entityId = details.videoId,
            pinned = true,
        )
        runCatching { local.saveVideoDetails(normalized) }
        pinKey(videoKey)
        prefetchCommentsForOffline(details.videoId)
        prefetchSubtitlesForOffline(details.videoId)
    }

    /**
     * Makes sure a downloaded video still has pinned metadata and comments,
     * for example after the queue was restored or the first prefetch failed.
     */
    suspend fun ensureOfflineData(videoId: String) = withContext(Dispatchers.IO) {
        val videoKey = cacheKey("video", videoId)
        if (readCache(videoKey, allowStale = true) == null) {
            runCatching { video(videoId) }
        }
        pinKey(videoKey)
        prefetchCommentsForOffline(videoId)
        prefetchSubtitlesForOffline(videoId)
    }

    /**
     * Pins whatever offline rows already exist for a downloaded video without
     * asking the network. Used when the download queue is restored after an
     * upgrade so migrated cache entries are protected from a manual clear.
     */
    suspend fun pinExistingOfflineData(videoId: String) = withContext(Dispatchers.IO) {
        pinKey(cacheKey("video", videoId))
        pinKey(cacheKey("comments", videoId))
        pinKey(subtitleKey(videoId))
    }

    private suspend fun prefetchCommentsForOffline(videoId: String) {
        val commentsKey = cacheKey("comments", videoId)
        runCatching { comments(videoId) }
            .onFailure { error -> AppLog.w(TAG, "Could not cache comments for $videoId", error) }
        pinKey(commentsKey)
    }

    private suspend fun prefetchSubtitlesForOffline(videoId: String) {
        runCatching { subtitles(videoId) }
            .onFailure { error -> AppLog.w(TAG, "Could not cache subtitles for $videoId", error) }
        pinKey(subtitleKey(videoId))
    }

    private fun subtitleKey(
        videoId: String,
        language: String = SubtitleLanguage.SIMPLIFIED_CHINESE,
    ): String = cacheKey("subtitles-v2", videoId, language)

    private suspend fun pinKey(key: String, pinned: Boolean = true) {
        runCatching {
            if (pinned) cache.pin(key) else cache.unpin(key)
        }.onFailure { error -> AppLog.w(TAG, "Could not update cache pin for $key", error) }
    }

    /**
     * Returns cached video metadata even when its signed stream URLs expired.
     * A downloaded file is played from local storage, so the stale stream URLs
     * are harmless while the title, description, related videos and comments
     * are still valuable offline.
     */
    suspend fun cachedVideo(videoId: String): VideoDetails? = withContext(Dispatchers.IO) {
        val raw = readCache(cacheKey("video", videoId), allowStale = true)
            ?: return@withContext null
        runCatching { cacheJson.decodeFromString<VideoDetails>(raw).withSimplifiedTitle() }
            .getOrNull()
    }

    /**
     * Downloads and caches the timed caption cues for [videoId], falling back
     * to a plain transcript when only untimed text is available. Returns an
     * empty list when the video has no captions or YouTube cannot serve them.
     */
    suspend fun subtitles(videoId: String): List<SubtitleCue> = withContext(Dispatchers.IO) {
        val targetLanguage = SubtitleLanguage.SIMPLIFIED_CHINESE
        val key = subtitleKey(videoId, targetLanguage)
        readCache(key, allowStale = true)?.let { cached ->
            runCatching { cacheJson.decodeFromString<List<SubtitleCue>>(cached) }
                .getOrNull()
                ?.let { return@withContext it }
        }
        try {
            val service = Extractor.service
            // Read caption tracks from a lightweight mobile player response
            // instead of extracting the watch page a second time. The full
            // extractor also fetches the web client and next page, and its
            // timed-text URLs are tied to a client that can demand a PO token.
            val tracks = YouTubeCaptions.tracks(
                videoId = videoId,
                localization = service.localization,
                contentCountry = service.contentCountry,
            )
            val cues = loadSubtitleCues(tracks, targetLanguage)
            if (cues.isNotEmpty()) {
                writeCache(
                    key = key,
                    payload = cacheJson.encodeToString(cues),
                    ttlMillis = TTL_TRANSCRIPT,
                    kind = "subtitle",
                    entityId = videoId,
                )
            }
            cues
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Could not load subtitles for $videoId", error)
            emptyList()
        }
    }

    /**
     * Plain caption text for [videoId]. Returns `null` when the video has no
     * captions or YouTube cannot serve them; summaries still work from the
     * title and description in that case.
     */
    suspend fun transcript(videoId: String): String? =
        subtitles(videoId)
            .joinToString(" ") { it.text }
            .trim()
            .takeIf { it.isNotEmpty() }

    private fun loadSubtitleCues(
        tracks: List<CaptionTrack>,
        targetLanguage: String,
    ): List<SubtitleCue> {
        if (tracks.isEmpty()) return emptyList()
        val direct = tracks
            .filter { SubtitleLanguage.matches(it.languageTag, targetLanguage) }
            .maxByOrNull { if (it.isAutoGenerated) 0 else 1 }
        if (direct != null) {
            return downloadSubtitles(direct, direct.url)
        }
        // No track in the target language: pick the best source track and ask
        // YouTube to translate it via the timedtext `tlang` parameter.
        val source = selectTranscriptTrack(
            tracks,
            SubtitleLanguage.preferredBase(targetLanguage),
        ) ?: return emptyList()
        val translated = downloadSubtitles(
            source,
            SubtitleLanguage.translatedUrl(source.url, targetLanguage),
        )
        if (translated.isNotEmpty()) return translated
        // If translation fails, keep the original captions so summaries still
        // work from the source-language transcript.
        return downloadSubtitles(source, source.url)
    }

    private fun selectTranscriptTrack(
        tracks: List<CaptionTrack>,
        language: String,
    ): CaptionTrack? {
        if (tracks.isEmpty()) return null
        val preferred = language.substringBefore('-').lowercase(Locale.ROOT)
        fun score(track: CaptionTrack): Int {
            val code = track.languageTag.substringBefore('-').lowercase(Locale.ROOT)
            var score = 0
            if (preferred.isNotBlank() && code == preferred) score += 6
            if (!track.isAutoGenerated) score += 3
            if (code == "en") score += 1
            return score
        }
        return tracks.maxByOrNull(::score)
    }

    private fun downloadSubtitles(track: CaptionTrack, url: String): List<SubtitleCue> {
        val body = YouTubeCaptions.download(track, url) ?: return emptyList()
        return TranscriptParser.parseCues(body)
    }

    suspend fun cachedSummary(videoId: String, model: String): String? =
        withContext(Dispatchers.IO) {
            readCache(cacheKey("summary-v1", model, videoId), allowStale = true)
                ?.takeIf { it.isNotBlank() }
        }

    suspend fun saveSummary(videoId: String, model: String, summary: String) =
        withContext(Dispatchers.IO) {
            writeCache(
                key = cacheKey("summary-v1", model, videoId),
                payload = summary,
                ttlMillis = TTL_SUMMARY,
                kind = "summary",
                entityId = videoId,
            )
        }

    /**
     * Publish time for a video that is already on disk, without touching the
     * network. Tries the cached video payload first and then the normalized
     * `videos` row, so downloaded tasks restored from older app versions can
     * recover the date stored by the local database.
     */
    suspend fun localUploadTime(videoId: String): VideoUploadTime? = withContext(Dispatchers.IO) {
        cachedVideo(videoId)?.let { video ->
            if (video.uploadedAt != null || !video.uploadDate.isNullOrBlank()) {
                return@withContext VideoUploadTime(
                    uploadedAt = video.uploadedAt,
                    uploadDate = video.uploadDate?.takeIf { it.isNotBlank() },
                )
            }
        }
        local.video(videoId)?.let { video ->
            if (video.uploadedAt != null || !video.uploaded.isNullOrBlank()) {
                return@withContext VideoUploadTime(
                    uploadedAt = video.uploadedAt,
                    uploadDate = video.uploaded?.takeIf { it.isNotBlank() },
                )
            }
        }
        null
    }

    /**
     * Called when the last download of a video is removed. The data is kept on
     * disk; it simply becomes eligible for a later manual cache clear.
     */
    suspend fun releaseOfflineData(videoId: String) = withContext(Dispatchers.IO) {
        pinKey(cacheKey("video", videoId), pinned = false)
        pinKey(cacheKey("comments", videoId), pinned = false)
        pinKey(subtitleKey(videoId), pinned = false)
    }

    suspend fun clearCache(includePinned: Boolean = false): Int = withContext(Dispatchers.IO) {
        try {
            val keep = if (includePinned) emptySet() else cache.pinnedEntityIds()
            val deleted = cache.clear(includePinned)
            // The relational copy is local data too; clear it with the pages,
            // but keep what downloaded videos need for offline playback.
            local.clear(keep)
            deleted
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Cache clear failed", error)
            0
        }
    }

    suspend fun cacheStats(): CacheStats = withContext(Dispatchers.IO) {
        try {
            cache.stats()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Cache stats failed", error)
            CacheStats()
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
        const val TTL_CHANNEL_FEED = 30 * 60_000L
        const val TTL_PLAYLIST = 30 * 60_000L
        const val TTL_COMMENTS = 10 * 60_000L
        const val TTL_SUMMARY = 30 * 24 * 60 * 60_000L
        const val TTL_TRANSCRIPT = 30 * 24 * 60 * 60_000L

        const val URL_EXPIRY_MARGIN_MS = 60_000L
        const val REFRESH_COOLDOWN_MS = 60_000L

        const val LOCAL_DISCOVERY_LIMIT = 600
        const val DISCOVERY_CHANNELS = 4
        const val DISCOVERY_CONCURRENCY = 3
    }
}
