package com.jiangood.mytube.data.model

import kotlinx.serialization.Serializable

@Serializable
data class VideoItem(
    val videoId: String,
    val title: String,
    val uploader: String?,
    val uploaderId: String?,
    val uploaderAvatarUrl: String? = null,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val uploaded: String?,
    val uploadedAt: Long? = null,
    val isLive: Boolean = false,
    val requiresMembership: Boolean = false,
)

@Serializable
data class VideoQuality(
    val label: String,
    val videoUrl: String,
    val audioUrl: String?,
    val height: Int,
    val width: Int,
    val fps: Int,
    val bitrate: Int,
    val codec: String?,
    val itag: Int,
    val isVideoOnly: Boolean,
)

@Serializable
enum class AudioTrackKind { ORIGINAL, DUBBED, DESCRIPTIVE, SECONDARY, UNKNOWN }

@Serializable
data class AudioTrack(
    val label: String,
    val url: String,
    val bitrate: Int,
    val codec: String?,
    val language: String?,
    val trackId: String?,
    val kind: AudioTrackKind,
)

@Serializable
data class VideoDetails(
    val videoId: String,
    val title: String,
    val description: String,
    val uploader: String?,
    val uploaderId: String?,
    val uploaderAvatarUrl: String?,
    val uploaderSubscriberCount: Long,
    val viewCount: Long,
    val likeCount: Long,
    val uploadDate: String?,
    val uploadedAt: Long? = null,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val qualities: List<VideoQuality>,
    val audioTracks: List<AudioTrack>,
    val related: List<VideoItem>,
    val hlsUrl: String?,
    val dashUrl: String?,
    val isLive: Boolean,
)

@Serializable
data class ChannelDetails(
    val channelId: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long,
    val description: String,
)

@Serializable
data class ChannelItem(
    val channelId: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = 0,
    val description: String = "",
)

@Serializable
data class CommentItem(
    val commentId: String,
    val author: String,
    val authorAvatarUrl: String?,
    val text: String,
    val publishedTime: String?,
    val isPinned: Boolean,
    val publishedAt: Long? = null,
)

data class PagedVideos(
    val items: List<VideoItem>,
    val nextPage: Any?,
    val channels: List<ChannelItem> = emptyList(),
)

@Serializable
data class PlaylistDetails(
    val playlistId: String,
    val name: String,
    val uploader: String?,
    val uploaderId: String?,
    val thumbnailUrl: String?,
    val streamCount: Long,
    val description: String,
)

data class PlaylistPage(
    val details: PlaylistDetails? = null,
    val items: List<VideoItem>,
    val nextPage: Any?,
)

data class PagedComments(
    val items: List<CommentItem>,
    val nextPage: Any?,
    val commentsDisabled: Boolean = false,
    val commentsCount: Int? = null,
)

data class ChannelPage(
    val details: ChannelDetails,
    val videos: List<VideoItem>,
    val nextPage: Any?,
)
