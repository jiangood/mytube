package com.jiangood.mytube.ui.downloads

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.cast.CastMedia
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.cast.CastSheet
import com.jiangood.mytube.ui.components.CompactTabRow
import com.jiangood.mytube.ui.components.DownloadOptionsSheet
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.util.Formats
import com.jiangood.mytube.util.shareLocalVideo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsTab(
    tasks: List<DownloadTask>,
    repository: DownloadRepository,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
    onBrowse: (() -> Unit)? = null,
) {
    val context = LocalContext.current

    var redownloadTask by remember { mutableStateOf<DownloadTask?>(null) }
    var castTask by remember { mutableStateOf<DownloadTask?>(null) }

    val activeTasks = tasks.filter { it.status != DownloadStatus.COMPLETED }
    val completedTasks = tasks.filter { it.status == DownloadStatus.COMPLETED }
    val visibleTasks = if (subTab == 0) activeTasks else completedTasks
    val activeLabel = stringResource(R.string.downloads_tab_active)
    val completedLabel = stringResource(R.string.downloads_tab_completed)

    Column(modifier = modifier.fillMaxSize()) {
        CompactTabRow(
            titles = listOf(
                "$activeLabel (${activeTasks.size})",
                "$completedLabel (${completedTasks.size})",
            ),
            selectedIndex = subTab,
            onSelected = onSubTabChange,
        )
        if (visibleTasks.isEmpty()) {
            EmptyView(
                text = stringResource(
                    if (subTab == 0) {
                        R.string.downloads_empty_active
                    } else {
                        R.string.downloads_empty_completed
                    },
                ),
                actionLabel = if (subTab == 1 && onBrowse != null) {
                    stringResource(R.string.search)
                } else {
                    null
                },
                onAction = if (subTab == 1) onBrowse else null,
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(visibleTasks, key = { it.id }) { task ->
                    DownloadRow(
                        task = task,
                        onOpen = { onOpen(task) },
                        onCancel = { repository.cancel(task.id) },
                        onContinue = { repository.continueDownload(task.id) },
                        onRedownload = { redownloadTask = task },
                        onCast = { castTask = task },
                        onRemove = { repository.remove(task.id) },
                    )
                }
            }
        }
    }

    val castSource = castTask
    val castUri = castSource?.outputUri
    if (castSource != null && castUri != null) {
        CastSheet(
            media = CastMedia(
                title = castSource.title,
                contentUri = castUri.toUri(),
            ),
            onDismiss = { castTask = null },
        )
    }

    val target = redownloadTask
    if (target != null) {
        DownloadOptionsSheet(
            videoId = target.videoId,
            onDownload = { details, quality ->
                requestNotificationPermission(context)
                repository.redownload(target.id, details, quality)
                redownloadTask = null
            },
            onDismiss = { redownloadTask = null },
        )
    }
}

@Composable
private fun DownloadRow(
    task: DownloadTask,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    onRedownload: () -> Unit,
    onCast: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val canOpen = task.status == DownloadStatus.COMPLETED && task.outputUri != null
    val shareFailed = stringResource(R.string.share_failed)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                enabled = canOpen,
                onClickLabel = stringResource(R.string.open),
                onClick = onOpen,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(
                model = task.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .width(140.dp)
                    .height(79.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val details = listOfNotNull(
                    task.qualityLabel.takeIf { it.isNotBlank() },
                    task.uploader,
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Keep the publish date on its own line so a long quality label
                // or uploader name cannot push it out of view.
                Formats.uploadDate(
                    epochMillis = task.uploadedAt,
                    fallback = task.uploadDate,
                )?.let { uploadDate ->
                    Text(
                        text = uploadDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // A dedicated full-width row for progress, speed and actions.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // A finished download has nothing left to track, so the bar is
                // only shown while a task is still in flight.
                if (task.status != DownloadStatus.COMPLETED) {
                    val barModifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                    val barColor = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    if (task.totalBytes > 0) {
                        LinearProgressIndicator(
                            progress = { task.progress },
                            modifier = barModifier,
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = barModifier,
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
                Text(
                    text = progressText(task, context),
                    modifier = Modifier.padding(
                        top = if (task.status == DownloadStatus.COMPLETED) 0.dp else 4.dp,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (task.status) {
                    DownloadStatus.COMPLETED -> if (canOpen) {
                        IconButton(onClick = onCast) {
                            Icon(
                                Icons.Outlined.Cast,
                                contentDescription = stringResource(R.string.cast),
                            )
                        }
                        IconButton(onClick = onOpen) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.open),
                            )
                        }
                    }

                    DownloadStatus.ERROR, DownloadStatus.CANCELED -> {
                        IconButton(onClick = onContinue) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.download_resume),
                            )
                        }
                    }

                    else -> {
                        IconButton(onClick = onCancel) {
                            Icon(
                                Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.download_pause),
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.more),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (canOpen) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_local_video)) },
                                onClick = {
                                    menuExpanded = false
                                    if (
                                        !shareLocalVideo(
                                            context,
                                            task.outputUri.toUri(),
                                            task.title,
                                            task.container,
                                        )
                                    ) {
                                        Feedback.show(shareFailed)
                                    }
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.download_redownload)) },
                            onClick = {
                                menuExpanded = false
                                onRedownload()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            onClick = {
                                menuExpanded = false
                                confirmDelete = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.download_delete_title)) },
            text = { Text(stringResource(R.string.download_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onRemove()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun progressText(task: DownloadTask, context: android.content.Context): String {
    return when (task.status) {
        DownloadStatus.QUEUED -> if (task.waitingForNetwork) {
            stringResource(R.string.download_waiting_network)
        } else {
            stringResource(R.string.download_queued)
        }
        DownloadStatus.DOWNLOADING -> buildList {
            if (task.bytesPerSecond > 0) {
                add(
                    stringResource(
                        R.string.download_speed,
                        Formatter.formatShortFileSize(context, task.bytesPerSecond),
                    ),
                )
            }
            if (task.totalBytes > 0) {
                add(
                    stringResource(
                        R.string.download_downloaded_of_total,
                        Formatter.formatShortFileSize(context, task.bytesDownloaded),
                        Formatter.formatShortFileSize(context, task.totalBytes),
                    ),
                )
            }
        }.joinToString(" · ")

        DownloadStatus.MUXING -> stringResource(R.string.download_muxing)
        DownloadStatus.SAVING -> stringResource(R.string.download_saving)
        DownloadStatus.COMPLETED -> if (task.totalBytes > 0) {
            stringResource(
                R.string.download_total_size,
                Formatter.formatShortFileSize(context, task.totalBytes),
            )
        } else {
            stringResource(R.string.download_completed)
        }

        DownloadStatus.CANCELED -> stringResource(R.string.download_canceled)
        DownloadStatus.ERROR -> if (task.waitingForNetwork) {
            stringResource(R.string.download_waiting_network)
        } else {
            stringResource(R.string.download_error)
        }
    }
}
