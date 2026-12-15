package com.jiangood.mytube.data.model

import kotlinx.serialization.Serializable

/** One timed caption line from a video's subtitle track. */
@Serializable
data class SubtitleCue(
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val text: String,
)
