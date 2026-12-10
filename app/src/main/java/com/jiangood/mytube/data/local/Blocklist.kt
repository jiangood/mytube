package com.jiangood.mytube.data.local

import com.jiangood.mytube.data.model.VideoItem

/**
 * Local blocklist matching. A video is hidden when its channel is blocked.
 */
fun LibraryData.isBlocked(video: VideoItem): Boolean =
    blockedChannels.any { channel -> matchesChannel(channel, video) }

fun LibraryData.filterBlocked(videos: List<VideoItem>): List<VideoItem> =
    videos.filterNot { isBlocked(it) }

fun LibraryData.blocklistSize(): Int = blockedChannels.size

private fun matchesChannel(channel: StoredChannel, video: VideoItem): Boolean {
    if (video.uploaderId?.isNotBlank() == true && channel.channelId == video.uploaderId) {
        return true
    }
    return channel.name.isNotBlank() &&
        video.uploader?.equals(channel.name, ignoreCase = true) == true
}
