package com.jiangood.mytube.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.ui.theme.MyTubeLive
import com.jiangood.mytube.ui.viewCountLabel
import com.jiangood.mytube.util.Formats
import com.jiangood.mytube.util.shareLocalVideo
import com.jiangood.mytube.util.shareVideoLink
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

private data class LocalVideoShare(
    val outputUri: String,
    val title: String,
    val container: String?,
)

/** Width of the thumbnail in a compact horizontal card for the given row width. */
internal fun compactThumbnailWidth(availableWidth: Dp): Dp =
    (availableWidth * 0.38f).coerceIn(112.dp, 176.dp)

/** Watched fraction for a video, or null when unknown/not started. */
internal fun watchedFractionOf(progressMs: Long?, durationSeconds: Long): Float? {
    val durationMs = durationSeconds * 1000L
    return progressMs
        ?.takeIf { durationMs > 0 }
        ?.let { (it.toFloat() / durationMs).coerceIn(0f, 1f) }
}

/** Number of grid columns for a feed of the given width. */
internal fun responsiveColumns(width: Dp): Int = when {
    width >= 1000.dp -> 3
    width >= 600.dp -> 2
    else -> 1
}

@Composable
fun VideoCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: ((String) -> Unit)? = null,
    watchedFraction: Float? = null,
    isFavorite: Boolean = false,
    badgeText: String? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val thumbnailWidth = compactThumbnailWidth(maxWidth)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = stringResource(R.string.play),
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Thumbnail(
                url = item.thumbnailUrl,
                durationSeconds = item.durationSeconds,
                isLive = item.isLive,
                watchedFraction = watchedFraction,
                badgeText = badgeText,
                modifier = Modifier
                    .width(thumbnailWidth)
                    .aspectRatio(16f / 9f),
            )
            Column(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                UploaderRow(item)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        VideoMeta(item)
                    }
                    VideoMenu(
                        item = item,
                        onChannelClick = onChannelClick,
                        isFavorite = isFavorite,
                    )
                }
            }
        }
    }
}

@Composable
fun VideoFeed(
    videos: List<VideoItem>,
    onVideoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: ((String) -> Unit)? = null,
    progress: Map<String, Long> = emptyMap(),
    favorites: Set<String> = emptySet(),
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(vertical = 4.dp),
    headerContent: (LazyListScope.() -> Unit)? = null,
    extraContent: (LazyListScope.() -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = responsiveColumns(maxWidth)
        if (columns == 1) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                headerContent?.invoke(this)
                items(videos, key = { it.videoId }) { item ->
                    VideoCard(
                        item = item,
                        onClick = { onVideoClick(item.videoId) },
                        onChannelClick = onChannelClick,
                        watchedFraction = watchedFractionOf(
                            progress[item.videoId],
                            item.durationSeconds,
                        ),
                        isFavorite = item.videoId in favorites,
                    )
                }
                extraContent?.invoke(this)
            }
        } else {
            val rows = videos.chunked(columns)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                headerContent?.invoke(this)
                items(rows, key = { row -> row.first().videoId }) { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { item ->
                            Box(modifier = Modifier.weight(1f)) {
                                VideoGridCard(
                                    item = item,
                                    onClick = { onVideoClick(item.videoId) },
                                    onChannelClick = onChannelClick,
                                    watchedFraction = watchedFractionOf(
                                        progress[item.videoId],
                                        item.durationSeconds,
                                    ),
                                    isFavorite = item.videoId in favorites,
                                )
                            }
                        }
                        repeat(columns - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                extraContent?.invoke(this)
            }
        }
    }
}

@Composable
internal fun VideoGridCard(
    item: VideoItem,
    onClick: () -> Unit,
    onChannelClick: ((String) -> Unit)?,
    watchedFraction: Float?,
    isFavorite: Boolean,
    badgeText: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.play),
                onClick = onClick,
            )
            .padding(8.dp),
    ) {
        Thumbnail(
            url = item.thumbnailUrl,
            durationSeconds = item.durationSeconds,
            isLive = item.isLive,
            watchedFraction = watchedFraction,
            badgeText = badgeText,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        Text(
            text = item.title,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                UploaderRow(item)
            }
            VideoMenu(
                item = item,
                onChannelClick = onChannelClick,
                isFavorite = isFavorite,
            )
        }
        VideoMeta(item)
    }
}

@Composable
private fun UploaderRow(item: VideoItem) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!item.uploaderAvatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = item.uploaderAvatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            text = item.uploader ?: stringResource(R.string.unknown_uploader),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VideoMenu(
    item: VideoItem,
    onChannelClick: ((String) -> Unit)?,
    isFavorite: Boolean,
) {
    val context = LocalContext.current
    val library = rememberLibraryRepository()
    val downloadRepository = rememberDownloadRepository()
    val localShare by remember(downloadRepository, item.videoId) {
        downloadRepository.tasks
            .map { tasks ->
                tasks
                    .filter {
                        it.videoId == item.videoId &&
                            it.status == DownloadStatus.COMPLETED &&
                            !it.outputUri.isNullOrBlank()
                    }
                    .maxByOrNull { it.createdAt }
                    ?.let { task ->
                        task.outputUri?.let { uri ->
                            LocalVideoShare(uri, task.title, task.container)
                        }
                    }
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val shareFailed = stringResource(R.string.share_failed)
    val downloadStarted = stringResource(R.string.download_started)
    val undoLabel = stringResource(R.string.undo)
    val savedToFavorites = stringResource(R.string.saved_to_favorites)
    val removedFromFavorites = stringResource(R.string.removed_from_favorites)
    var expanded by remember { mutableStateOf(false) }
    var downloadVideoId by remember { mutableStateOf<String?>(null) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.share)) },
                onClick = {
                    expanded = false
                    if (!shareVideoLink(context, item.videoId)) {
                        Feedback.show(shareFailed)
                    }
                },
            )
            localShare?.let { local ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.share_local_video)) },
                    onClick = {
                        expanded = false
                        if (
                            !shareLocalVideo(
                                context,
                                local.outputUri.toUri(),
                                local.title,
                                local.container,
                            )
                        ) {
                            Feedback.show(shareFailed)
                        }
                    },
                )
            }
            if (!item.isLive) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.download)) },
                    onClick = {
                        expanded = false
                        downloadVideoId = item.videoId
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (isFavorite) R.string.remove_from_favorites else R.string.save,
                        ),
                    )
                },
                leadingIcon = if (isFavorite) {
                    {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                        )
                    }
                } else {
                    null
                },
                onClick = {
                    expanded = false
                    val willBeFavorite = !isFavorite
                    Feedback.run {
                        library.toggleFavorite(item)
                        if (willBeFavorite) {
                            Feedback.show(savedToFavorites)
                        } else {
                            Feedback.show(removedFromFavorites, undoLabel) {
                                library.toggleFavorite(item)
                            }
                        }
                    }
                },
            )
            val channelId = item.uploaderId
            if (onChannelClick != null && !channelId.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.open_channel)) },
                    onClick = {
                        expanded = false
                        onChannelClick(channelId)
                    },
                )
            }
        }
    }

    val downloadId = downloadVideoId
    if (downloadId != null) {
        DownloadOptionsSheet(
            videoId = downloadId,
            onDownload = { details, quality ->
                requestNotificationPermission(context)
                downloadRepository.enqueue(details, quality)
                Feedback.show(downloadStarted)
                downloadVideoId = null
            },
            onDismiss = { downloadVideoId = null },
        )
    }
}

@Composable
private fun VideoMeta(item: VideoItem) {
    val uploadDate = Formats.uploadDate(
        epochMillis = item.uploadedAt,
        fallback = item.uploaded,
    )
    val parts = buildList {
        if (item.viewCount > 0) add(viewCountLabel(item.viewCount))
        uploadDate?.takeIf { it.isNotBlank() }?.let(::add)
    }
    if (parts.isNotEmpty()) {
        Text(
            text = parts.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Thumbnail(
    url: String?,
    durationSeconds: Long,
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
    watchedFraction: Float? = null,
    badgeText: String? = null,
) {
    val fraction = watchedFraction?.coerceIn(0f, 1f)
    val watchedLabel = fraction
        ?.takeIf { it > 0f }
        ?.let { stringResource(R.string.watched_progress, (it * 100).roundToInt()) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
        if (isLive) {
            Text(
                text = stringResource(R.string.live),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(MyTubeLive, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        } else if (durationSeconds > 0) {
            Text(
                text = Formats.duration(durationSeconds),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (fraction != null && fraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .semantics {
                        if (watchedLabel != null) stateDescription = watchedLabel
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
