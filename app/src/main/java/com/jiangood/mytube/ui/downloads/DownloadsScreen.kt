package com.jiangood.mytube.ui.downloads

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.rememberDownloadRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen() {
    val repository = rememberDownloadRepository()
    val tasks by repository.tasks.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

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
                            onCancel = { repository.cancel(task.id) },
                            onContinue = { repository.continueDownload(task.id) },
                            onRedownload = { repository.redownload(task.id) },
                            onRemove = { repository.remove(task.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    task: DownloadTask,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    onRedownload: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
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
                Text(
                    text = statusText(task, context),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (task.status == DownloadStatus.ERROR) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                downloadSizeText(task, context)?.let { sizeText ->
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            when (task.status) {
                DownloadStatus.COMPLETED -> {
                    TextButton(onClick = {
                        val uri = task.outputUri?.let(Uri::parse) ?: return@TextButton
                        val mime = if (task.container == "webm") "video/webm" else "video/mp4"
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW)
                                    .setDataAndType(uri, mime)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            )
                        }.onFailure { if (it is ActivityNotFoundException) Unit }
                    }) {
                        Text(stringResource(R.string.open))
                    }
                    TextButton(onClick = onRedownload) {
                        Text(stringResource(R.string.download_redownload))
                    }
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.delete))
                    }
                }

                DownloadStatus.ERROR, DownloadStatus.CANCELED -> {
                    TextButton(onClick = onContinue) {
                        Text(stringResource(R.string.download_resume))
                    }
                    TextButton(onClick = onRedownload) {
                        Text(stringResource(R.string.download_redownload))
                    }
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.delete))
                    }
                }

                else -> {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = onRedownload) {
                        Text(stringResource(R.string.download_redownload))
                    }
                }
            }
        }
    }
}

@Composable
private fun statusText(task: DownloadTask, context: android.content.Context): String {
    val status = when (task.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.download_queued)
        DownloadStatus.DOWNLOADING -> stringResource(R.string.download_downloading)
        DownloadStatus.MUXING -> stringResource(R.string.download_muxing)
        DownloadStatus.SAVING -> stringResource(R.string.download_saving)
        DownloadStatus.COMPLETED -> stringResource(R.string.download_completed)
        DownloadStatus.CANCELED -> stringResource(R.string.download_canceled)
        DownloadStatus.ERROR -> stringResource(R.string.download_error)
    }
    return if (task.status == DownloadStatus.DOWNLOADING && task.bytesPerSecond > 0) {
        val speed = Formatter.formatShortFileSize(context, task.bytesPerSecond)
        status + " · " + stringResource(R.string.download_speed, speed)
    } else {
        status
    }
}

@Composable
private fun downloadSizeText(task: DownloadTask, context: android.content.Context): String? {
    val total = task.totalBytes
    val downloaded = task.bytesDownloaded
    return when {
        total <= 0L && downloaded <= 0L -> null
        task.status == DownloadStatus.COMPLETED && total > 0L -> stringResource(
            R.string.download_total_size,
            Formatter.formatShortFileSize(context, total),
        )
        total > 0L -> stringResource(
            R.string.download_downloaded_of_total,
            Formatter.formatShortFileSize(context, downloaded),
            Formatter.formatShortFileSize(context, total),
        )
        else -> stringResource(
            R.string.download_downloaded,
            Formatter.formatShortFileSize(context, downloaded),
        )
    }
}
