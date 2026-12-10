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
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.ui.components.DownloadOptionsSheet
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.rememberDownloadRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onOpen: (DownloadTask) -> Unit = {},
) {
    val repository = rememberDownloadRepository()
    val tasks by repository.tasks.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    var redownloadTask by remember { mutableStateOf<DownloadTask?>(null) }

    LaunchedEffect(Unit) { repository.resume() }

    val activeTasks = tasks.filter { it.status != DownloadStatus.COMPLETED }
    val completedTasks = tasks.filter { it.status == DownloadStatus.COMPLETED }
    val visibleTasks = if (tab == 0) activeTasks else completedTasks
    val activeLabel = stringResource(R.string.downloads_tab_active)
    val completedLabel = stringResource(R.string.downloads_tab_completed)

    val hasFinished = tasks.any {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.CANCELED ||
            it.status == DownloadStatus.ERROR
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_downloads)) },
                actions = {
                    if (hasFinished) {
                        IconButton(onClick = { repository.clearFinished() }) {
                            Icon(
                                Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.clear_completed),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text("$activeLabel (${activeTasks.size})") },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("$completedLabel (${completedTasks.size})") },
                )
            }
            if (visibleTasks.isEmpty()) {
                EmptyView(
                    text = stringResource(
                        if (tab == 0) {
                            R.string.downloads_empty_active
                        } else {
                            R.string.downloads_empty_completed
                        },
                    ),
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
                            onRemove = { repository.remove(task.id) },
                        )
                    }
                }
            }
        }
    }

    val target = redownloadTask
    if (target != null) {
        DownloadOptionsSheet(
            videoId = target.videoId,
            onDownload = { details, quality ->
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
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val canOpen = task.status == DownloadStatus.COMPLETED && task.outputUri != null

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
                Text(
                    text = listOfNotNull(
                        task.qualityLabel.takeIf { it.isNotBlank() },
                        task.uploader,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                LinearProgressIndicator(
                    progress = {
                        if (task.status == DownloadStatus.COMPLETED) 1f else task.progress
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Text(
                    text = progressText(task, context),
                    modifier = Modifier.padding(top = 4.dp),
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
                    DownloadStatus.COMPLETED -> Unit

                    DownloadStatus.ERROR, DownloadStatus.CANCELED -> {
                        TextButton(onClick = onContinue) {
                            Text(stringResource(R.string.download_resume))
                        }
                    }

                    else -> {
                        TextButton(onClick = onCancel) {
                            Text(stringResource(R.string.download_pause))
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
        DownloadStatus.DOWNLOADING -> buildString {
            if (task.bytesPerSecond > 0) {
                append(
                    stringResource(
                        R.string.download_speed,
                        Formatter.formatShortFileSize(context, task.bytesPerSecond),
                    ),
                )
                append(" · ")
            }
            append(
                stringResource(
                    R.string.download_progress,
                    (task.progress * 100).toInt().coerceIn(0, 100),
                ),
            )
            if (task.totalBytes > 0) {
                append(" · ")
                append(
                    stringResource(
                        R.string.download_downloaded_of_total,
                        Formatter.formatShortFileSize(context, task.bytesDownloaded),
                        Formatter.formatShortFileSize(context, task.totalBytes),
                    ),
                )
            }
        }

        DownloadStatus.MUXING -> stringResource(R.string.download_muxing)
        DownloadStatus.SAVING -> stringResource(R.string.download_saving)
        DownloadStatus.COMPLETED ->
            if (task.totalBytes > 0) {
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
