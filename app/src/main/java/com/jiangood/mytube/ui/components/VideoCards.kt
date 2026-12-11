package com.jiangood.mytube.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.ui.theme.MyTubeLive
import com.jiangood.mytube.ui.viewCountLabel
import com.jiangood.mytube.util.YouTubeUrl

@Composable
fun VideoCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: ((String) -> Unit)? = null,
    watchedFraction: Float? = null,
    isFavorite: Boolean = false,
) {
    Row(
        modifier = modifier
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
            modifier = Modifier
                .width(164.dp)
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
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

@Composable
fun VideoGridCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: ((String) -> Unit)? = null,
    watchedFraction: Float? = null,
    isFavorite: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.play),
                onClick = onClick,
            )
            .padding(6.dp),
    ) {
        Thumbnail(
            url = item.thumbnailUrl,
            durationSeconds = item.durationSeconds,
            isLive = item.isLive,
            watchedFraction = watchedFraction,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = item.title,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            VideoMenu(
                item = item,
                onChannelClick = onChannelClick,
                isFavorite = isFavorite,
            )
        }
        UploaderRow(item)
        VideoMeta(item)
    }
}

@Composable
fun VideoGridFeed(
    videos: List<VideoItem>,
    onVideoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: ((String) -> Unit)? = null,
    progress: Map<String, Long> = emptyMap(),
    favorites: Set<String> = emptySet(),
    contentPadding: PaddingValues = PaddingValues(6.dp),
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(videos, key = { it.videoId }) { item ->
            val durationMs = item.durationSeconds * 1000L
            val watched = progress[item.videoId]
                ?.takeIf { durationMs > 0 }
                ?.let { (it.toFloat() / durationMs).coerceIn(0f, 1f) }
            VideoGridCard(
                item = item,
                onClick = { onVideoClick(item.videoId) },
                onChannelClick = onChannelClick,
                watchedFraction = watched,
                isFavorite = item.videoId in favorites,
            )
        }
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
    val shareTitle = stringResource(R.string.share)
    val downloadStarted = stringResource(R.string.download_started)
    val blocked = stringResource(R.string.blocked)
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
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, YouTubeUrl.watchUrl(item.videoId))
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(send, shareTitle),
                        )
                    }
                },
            )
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
            // Blocking is rare, so it stays at the bottom of the overflow menu.
            if (!channelId.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.block_channel)) },
                    onClick = {
                        expanded = false
                        val id = channelId
                        Feedback.run {
                            library.blockChannel(item)
                            Feedback.show(blocked, undoLabel) {
                                library.unblockChannel(id)
                            }
                        }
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
                Toast.makeText(context, downloadStarted, Toast.LENGTH_SHORT).show()
                downloadVideoId = null
            },
            onDismiss = { downloadVideoId = null },
        )
    }
}

@Composable
private fun VideoMeta(item: VideoItem) {
    val parts = buildList {
        if (item.viewCount > 0) add(viewCountLabel(item.viewCount))
        item.uploaded?.takeIf { it.isNotBlank() }?.let(::add)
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
) {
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
                text = com.jiangood.mytube.util.Formats.duration(durationSeconds),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        val fraction = watchedFraction?.coerceIn(0f, 1f)
        if (fraction != null && fraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.55f)),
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
