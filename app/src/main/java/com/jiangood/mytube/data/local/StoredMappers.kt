package com.jiangood.mytube.data.local

import com.jiangood.mytube.data.model.VideoItem

fun StoredVideo.toVideoItem() = VideoItem(
    videoId = videoId,
    title = title,
    uploader = uploader,
    uploaderId = uploaderId,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploaded = uploaded,
    isLive = durationSeconds <= 0,
)
