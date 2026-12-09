package com.jiangood.mytube.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jiangood.mytube.R
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(
    details: VideoDetails,
    selectedAudioIndex: Int,
    onDownload: (VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.download_quality),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(details.qualities, key = { it.label }) { quality ->
                val audioUrl = when {
                    quality.isVideoOnly ->
                        details.audioTracks.getOrNull(selectedAudioIndex)?.url
                            ?: quality.audioUrl
                    else -> quality.audioUrl
                }
                ListItem(
                    headlineContent = { Text(quality.label) },
                    supportingContent = {
                        val kind = stringResource(
                            if (quality.isVideoOnly) {
                                R.string.quality_video_only
                            } else {
                                R.string.quality_muxed
                            },
                        )
                        Text(
                            buildString {
                                append(kind)
                                quality.codec?.let { append(" · $it") }
                            },
                        )
                    },
                    modifier = Modifier.clickable {
                        val selected = if (audioUrl != quality.audioUrl) {
                            quality.copy(audioUrl = audioUrl)
                        } else {
                            quality
                        }
                        onDownload(selected)
                    },
                )
            }
        }
    }
}
