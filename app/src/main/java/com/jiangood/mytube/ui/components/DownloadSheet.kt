package com.jiangood.mytube.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.jiangood.mytube.R
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.player.PlayerFailureReason
import com.jiangood.mytube.ui.player.failureDetail
import com.jiangood.mytube.ui.player.toPlayerFailureReason
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.MediaSelection
import kotlinx.coroutines.CancellationException

/**
 * Shared download options entry point. Callers can either pass already loaded
 * [details] (for example while playing a video) or only a [videoId], in which
 * case the details are fetched and a loading dialog is shown.
 */
@Composable
fun DownloadOptionsSheet(
    videoId: String? = null,
    details: VideoDetails? = null,
    initialAudioIndex: Int = -1,
    onDownload: (VideoDetails, VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    val repository = rememberContentRepository()
    var loadedDetails by remember(videoId, details) { mutableStateOf(details) }
    var loading by remember(videoId, details) {
        mutableStateOf(details == null && videoId != null)
    }
    var failureReason by remember(videoId, details) {
        mutableStateOf<PlayerFailureReason?>(null)
    }
    var attempt by remember(videoId, details) { mutableIntStateOf(0) }

    LaunchedEffect(videoId, details, attempt) {
        if (details != null) {
            loadedDetails = details
            loading = false
            failureReason = null
            return@LaunchedEffect
        }
        if (videoId == null) return@LaunchedEffect
        loading = true
        failureReason = null
        try {
            val video = repository.video(videoId)
            if (video.qualities.isEmpty()) {
                loadedDetails = null
                failureReason = PlayerFailureReason.NoStream
            } else {
                loadedDetails = video
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(
                "Download",
                "Could not load download options for $videoId: ${error.failureDetail()}",
                error,
            )
            loadedDetails = null
            failureReason = error.toPlayerFailureReason()
        } finally {
            loading = false
        }
    }

    if (loading) {
        DownloadOptionsLoading(onCancel = onDismiss)
    }

    failureReason?.let { reason ->
        DownloadOptionsError(
            reason = reason,
            onRetry = {
                failureReason = null
                loading = true
                attempt++
            },
            onDismiss = onDismiss,
        )
    }

    if (failureReason == null) {
        loadedDetails?.let { data ->
            DownloadOptionsContent(
                details = data,
                initialAudioIndex = initialAudioIndex,
                onDownload = onDownload,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun DownloadOptionsError(
    reason: PlayerFailureReason,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.download_options_failed)) },
        text = { Text(stringResource(reason.messageRes)) },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.retry))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun DownloadOptionsLoading(onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(stringResource(R.string.loading))
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadOptionsContent(
    details: VideoDetails,
    initialAudioIndex: Int,
    onDownload: (VideoDetails, VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    val qualityIndices = remember(details.qualities) {
        MediaSelection.visibleQualityIndices(details.qualities)
    }
    var qualityIndex by remember(details.videoId, qualityIndices) {
        mutableIntStateOf(
            MediaSelection.defaultQualityIndex(details.qualities, qualityIndices)
                .takeIf { it >= 0 }
                ?: qualityIndices.firstOrNull()
                ?: 0,
        )
    }
    val selectedQuality = details.qualities.getOrNull(qualityIndex)
    val container = selectedQuality?.let { MediaSelection.containerFor(it.videoUrl) }
    val audioIndices = remember(details.audioTracks, container) {
        MediaSelection.visibleAudioIndices(details.audioTracks, "auto", container)
    }
    var audioIndex by remember(
        details.videoId,
        qualityIndex,
        initialAudioIndex,
        audioIndices,
    ) {
        mutableIntStateOf(
            if (initialAudioIndex in audioIndices) {
                initialAudioIndex
            } else {
                MediaSelection.defaultAudioIndex(
                    tracks = details.audioTracks,
                    preference = "auto",
                    indices = audioIndices,
                    preferredUrl = selectedQuality?.audioUrl,
                )
            },
        )
    }
    val showAudioTracks = audioIndices.size > 1 && selectedQuality?.isVideoOnly == true

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            RadioOptionRow(
                titleRes = R.string.download_quality,
                selectedIndex = qualityIndex,
                indices = qualityIndices,
                label = { details.qualities[it].label },
                onSelect = { qualityIndex = it },
            )
            if (showAudioTracks) {
                RadioOptionRow(
                    titleRes = R.string.audio_track,
                    selectedIndex = audioIndex,
                    indices = audioIndices,
                    label = { details.audioTracks[it].label },
                    onSelect = { audioIndex = it },
                )
            }
            Button(
                onClick = {
                    val quality = selectedQuality ?: return@Button
                    val audioUrl = if (quality.isVideoOnly && audioIndex in audioIndices) {
                        details.audioTracks.getOrNull(audioIndex)?.url ?: quality.audioUrl
                    } else {
                        quality.audioUrl
                    }
                    onDownload(
                        details,
                        if (audioUrl != quality.audioUrl) {
                            quality.copy(audioUrl = audioUrl)
                        } else {
                            quality
                        },
                    )
                },
                enabled = selectedQuality != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
            ) {
                Text(stringResource(R.string.download))
            }
        }
    }
}

@Composable
private fun RadioOptionRow(
    titleRes: Int,
    selectedIndex: Int,
    indices: List<Int>,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Text(
        text = stringResource(titleRes),
        modifier = Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        indices.forEach { index ->
            Row(
                modifier = Modifier
                    .selectable(
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                        role = Role.RadioButton,
                    )
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = index == selectedIndex,
                    onClick = null,
                )
                Text(
                    text = label(index),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
fun audioTrackDescription(track: AudioTrack): String {
    val bitrate = if (track.bitrate > 0) {
        stringResource(R.string.audio_bitrate, track.bitrate)
    } else {
        ""
    }
    val dub = stringResource(R.string.audio_dub)
    val descriptive = stringResource(R.string.audio_description)
    val parts = buildList {
        if (bitrate.isNotEmpty()) add(bitrate)
        track.language?.let(::add)
        if (track.kind == AudioTrackKind.DUBBED) add(dub)
        if (track.kind == AudioTrackKind.DESCRIPTIVE) add(descriptive)
    }
    return parts.joinToString(" · ")
}
