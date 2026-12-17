package com.jiangood.mytube.data.cache

import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.ChannelItem
import com.jiangood.mytube.data.model.ChannelPage
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.PagedComments
import com.jiangood.mytube.data.model.PagedVideos
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.PlaylistPage
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.util.withSimplifiedTitle
import kotlinx.serialization.Serializable
import org.schabi.newpipe.extractor.Page
import java.util.Base64

/**
 * Serialized form of an extractor pagination [Page]. The token is needed to
 * keep loading more items after a list was restored from disk.
 */
@Serializable
data class CachedPage(
    val url: String? = null,
    val id: String? = null,
    val ids: List<String>? = null,
    val cookies: Map<String, String>? = null,
    val body: String? = null,
) {
    fun toPage(): Page? {
        if (url == null && id == null && ids == null && cookies == null && body == null) {
            return null
        }
        return Page(url, id, ids, cookies, body?.let { Base64.getDecoder().decode(it) })
    }
}

/**
 * A [Page] is not Kotlin-serializable, so cached first pages store this DTO
 * instead. Anything else (a page token of an unexpected type) is dropped.
 */
fun Any?.toCachedPage(): CachedPage? {
    val page = this as? Page ?: return null
    return CachedPage(
        url = page.url,
        id = page.id,
        ids = page.ids,
        cookies = page.cookies,
        body = page.body?.let { Base64.getEncoder().encodeToString(it) },
    )
}

@Serializable
data class CachedPagedVideos(
    val items: List<VideoItem> = emptyList(),
    val nextPage: CachedPage? = null,
    val channels: List<ChannelItem> = emptyList(),
)

fun PagedVideos.toCached() = CachedPagedVideos(items, nextPage.toCachedPage(), channels)

fun CachedPagedVideos.toModel() =
    PagedVideos(
        items = items.map { it.withSimplifiedTitle() },
        nextPage = nextPage?.toPage(),
        channels = channels,
    )

@Serializable
data class CachedChannelPage(
    val details: ChannelDetails,
    val videos: List<VideoItem> = emptyList(),
    val nextPage: CachedPage? = null,
)

fun ChannelPage.toCached() = CachedChannelPage(details, videos, nextPage.toCachedPage())

fun CachedChannelPage.toModel() = ChannelPage(
    details,
    videos.map { it.withSimplifiedTitle() },
    nextPage?.toPage(),
)

@Serializable
data class CachedPlaylistPage(
    val details: PlaylistDetails? = null,
    val items: List<VideoItem> = emptyList(),
    val nextPage: CachedPage? = null,
)

fun PlaylistPage.toCached() = CachedPlaylistPage(details, items, nextPage.toCachedPage())

fun CachedPlaylistPage.toModel() = PlaylistPage(
    details,
    items.map { it.withSimplifiedTitle() },
    nextPage?.toPage(),
)

@Serializable
data class CachedPagedComments(
    val items: List<CommentItem> = emptyList(),
    val nextPage: CachedPage? = null,
    val commentsDisabled: Boolean = false,
    val commentsCount: Int? = null,
)

fun PagedComments.toCached() = CachedPagedComments(
    items = items,
    nextPage = nextPage.toCachedPage(),
    commentsDisabled = commentsDisabled,
    commentsCount = commentsCount,
)

fun CachedPagedComments.toModel() = PagedComments(
    items = items,
    nextPage = nextPage?.toPage(),
    commentsDisabled = commentsDisabled,
    commentsCount = commentsCount,
)
