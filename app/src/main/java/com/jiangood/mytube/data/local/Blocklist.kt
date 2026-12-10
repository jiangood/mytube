package com.jiangood.mytube.data.local

import com.jiangood.mytube.data.model.VideoItem

/**
 * Local blocklist matching. A video is hidden when its id is blocked, when its
 * channel is blocked, or when its title or uploader contains a blocked keyword.
 */
fun LibraryData.isBlocked(video: VideoItem): Boolean {
    if (blockedVideos.any { it.videoId == video.videoId }) return true
    if (blockedChannels.any { channel -> matchesChannel(channel, video) }) return true
    return blockedKeywords.any { keyword -> matchesKeyword(keyword, video) }
}

fun LibraryData.filterBlocked(videos: List<VideoItem>): List<VideoItem> =
    videos.filterNot { isBlocked(it) }

fun LibraryData.blocklistSize(): Int =
    blockedChannels.size + blockedVideos.size + blockedKeywords.size

private fun matchesChannel(channel: StoredChannel, video: VideoItem): Boolean {
    if (video.uploaderId?.isNotBlank() == true && channel.channelId == video.uploaderId) {
        return true
    }
    return channel.name.isNotBlank() &&
        video.uploader?.equals(channel.name, ignoreCase = true) == true
}

private fun matchesKeyword(keyword: String, video: VideoItem): Boolean {
    val needle = keyword.trim()
    if (needle.isEmpty()) return false
    return video.title.contains(needle, ignoreCase = true) ||
        video.uploader?.contains(needle, ignoreCase = true) == true
}
