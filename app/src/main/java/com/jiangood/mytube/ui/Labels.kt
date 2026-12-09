package com.jiangood.mytube.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import com.jiangood.mytube.R
import com.jiangood.mytube.util.Formats

@Composable
fun viewCountLabel(count: Long): String {
    val quantity = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return pluralStringResource(R.plurals.view_count, quantity, Formats.compactCount(count))
}

@Composable
fun subscriberLabel(count: Long): String {
    val quantity = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return pluralStringResource(R.plurals.subscriber_count, quantity, Formats.compactCount(count))
}

@Composable
fun playlistCountLabel(count: Long): String {
    val quantity = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return pluralStringResource(
        R.plurals.playlist_video_count,
        quantity,
        Formats.compactCount(count),
    )
}
