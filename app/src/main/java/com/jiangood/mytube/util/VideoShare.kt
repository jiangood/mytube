package com.jiangood.mytube.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jiangood.mytube.R

/** Shares a YouTube link using the system share sheet. */
fun shareVideoLink(context: Context, videoId: String): Boolean = runCatching {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, YouTubeUrl.watchUrl(videoId))
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share)))
}.isSuccess

/**
 * Shares a downloaded video file through its MediaStore URI. The read grant
 * and clip data are required so the receiving app can open the local file.
 */
fun shareLocalVideo(
    context: Context,
    uri: Uri,
    title: String,
    container: String? = null,
): Boolean = runCatching {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri)
        ?.takeIf { it.startsWith("video/") }
        ?: localVideoMimeType(container)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TITLE, title)
        clipData = ClipData.newUri(resolver, title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.share)).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(chooser)
}.isSuccess

/** Fallback MIME type for a downloaded file when MediaStore has none. */
internal fun localVideoMimeType(container: String?): String =
    if (container.equals("webm", ignoreCase = true)) "video/webm" else "video/mp4"
