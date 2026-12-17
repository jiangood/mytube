package com.jiangood.mytube.data.local

import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.util.ChineseText

fun StoredVideo.toVideoItem() = VideoItem(
    videoId = videoId,
    title = ChineseText.toSimplified(title),
    uploader = uploader,
    uploaderId = uploaderId,
    uploaderAvatarUrl = uploaderAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploaded = uploaded,
    uploadedAt = uploadedAt,
    isLive = isLive,
)

fun WatchHistoryEntry.toVideoItem() = VideoItem(
    videoId = videoId,
    title = ChineseText.toSimplified(title.ifBlank { videoId }),
    uploader = uploader,
    uploaderId = uploaderId,
    uploaderAvatarUrl = uploaderAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploaded = uploaded,
    uploadedAt = uploadedAt,
    isLive = isLive,
)
