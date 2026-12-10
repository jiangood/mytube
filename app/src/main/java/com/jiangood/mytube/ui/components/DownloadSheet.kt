package com.jiangood.mytube.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.util.MediaSelection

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
    val context = LocalContext.current
    val optionsFailed = stringResource(R.string.download_options_failed)
    var loadedDetails by remember(videoId, details) { mutableStateOf(details) }
    var loading by remember(videoId, details) {
        mutableStateOf(details == null && videoId != null)
    }

    LaunchedEffect(videoId, details) {
        if (details != null) {
            loadedDetails = details
            loading = false
            return@LaunchedEffect
        }
        if (videoId == null) return@LaunchedEffect
        loading = true
        try {
            loadedDetails = repository.video(videoId)
        } catch (error: Exception) {
            Toast.makeText(context, optionsFailed, Toast.LENGTH_SHORT).show()
            onDismiss()
        } finally {
            loading = false
        }
    }

    if (loading) {
        DownloadOptionsLoading()
    }

    loadedDetails?.let { data ->
        DownloadOptionsContent(
            details = data,
            initialAudioIndex = initialAudioIndex,
            onDownload = onDownload,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun DownloadOptionsLoading() {
    Dialog(onDismissRequest = {}) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Row(
                modifier = Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
                Text(stringResource(R.string.loading))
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
            MediaSelection.bestQualityIndex(details.qualities, qualityIndices)
                .takeIf { it >= 0 }
                ?: qualityIndices.firstOrNull()
                ?: 0,
        )
    }
    val settingsRepository = rememberSettingsRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val audioIndices = remember(details.audioTracks, settings.audioLanguage) {
        MediaSelection.visibleAudioIndices(
            details.audioTracks,
            settings.audioLanguage,
        )
    }
    var audioIndex by remember(
        details.videoId,
        initialAudioIndex,
        settings.audioLanguage,
        audioIndices,
    ) {
        mutableIntStateOf(
            if (initialAudioIndex in audioIndices) {
                initialAudioIndex
            } else {
                MediaSelection.defaultAudioIndex(
                    details.audioTracks,
                    settings.audioLanguage,
                )
            },
        )
    }
    val selectedQuality = details.qualities.getOrNull(qualityIndex)
    val showAudioTracks = audioIndices.size > 1 && selectedQuality?.isVideoOnly == true

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                item { SectionHeader(R.string.download_quality) }
                items(qualityIndices, key = { "quality-$it" }) { index ->
                    val quality = details.qualities[index]
                    ListItem(
                        headlineContent = { Text(quality.label) },
                        supportingContent = { Text(qualityDescription(quality)) },
                        trailingContent = {
                            if (index == qualityIndex) {
                                Icon(Icons.Outlined.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable { qualityIndex = index },
                    )
                }
                if (showAudioTracks) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SectionHeader(R.string.audio_track)
                    }
                    items(audioIndices, key = { "audio-$it" }) { index ->
                        val track = details.audioTracks[index]
                        ListItem(
                            headlineContent = { Text(track.label) },
                            supportingContent = { Text(audioTrackDescription(track)) },
                            trailingContent = {
                                if (index == audioIndex) {
                                    Icon(Icons.Outlined.Check, contentDescription = null)
                                }
                            },
                            modifier = Modifier.clickable { audioIndex = index },
                        )
                    }
                }
            }
            Button(
                onClick = {
                    val quality = selectedQuality ?: return@Button
                    val audioUrl = if (quality.isVideoOnly) {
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.download))
            }
        }
    }
}

@Composable
private fun SectionHeader(titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun qualityDescription(quality: VideoQuality): String {
    val kind = stringResource(
        if (quality.isVideoOnly) R.string.quality_video_only else R.string.quality_muxed,
    )
    return buildString {
        append(kind)
        quality.codec?.let { append(" · $it") }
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
