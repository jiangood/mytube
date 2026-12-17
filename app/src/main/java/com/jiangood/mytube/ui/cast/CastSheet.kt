package com.jiangood.mytube.ui.cast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.R
import com.jiangood.mytube.cast.CastDevice
import com.jiangood.mytube.cast.CastFailure
import com.jiangood.mytube.cast.CastMedia
import com.jiangood.mytube.cast.CastSession
import com.jiangood.mytube.ui.rememberCastRepository
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.util.Formats

/**
 * Lists discovered DLNA renderers, starts a cast for [media] and exposes the
 * basic transport controls while a session is active.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastSheet(
    media: CastMedia,
    onDismiss: () -> Unit,
) {
    val repository = rememberCastRepository()
    val context = LocalContext.current
    val state by repository.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        repository.discover()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cast_to),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { repository.discover() },
                    enabled = !state.discovering,
                ) {
                    if (state.discovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cast_refresh),
                        )
                    }
                }
            }

            state.session?.let { session ->
                CastNowPlaying(
                    session = session,
                    onTogglePlayPause = { repository.togglePlayPause() },
                    onSeekBack = { repository.seekTo(session.positionSeconds - 30) },
                    onSeekForward = { repository.seekTo(session.positionSeconds + 30) },
                    onStop = { repository.stop() },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }

            state.error?.let { error ->
                Text(
                    text = castErrorMessage(error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            when {
                state.devices.isEmpty() && state.discovering -> ScanningRow()
                state.devices.isEmpty() -> Text(
                    text = stringResource(R.string.cast_no_devices),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )

                else -> {
                    Text(
                        text = stringResource(R.string.cast_choose_device),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    state.devices.forEach { device ->
                        CastDeviceRow(
                            device = device,
                            selected = state.session?.device?.id == device.id,
                            onClick = {
                                requestNotificationPermission(context)
                                repository.cast(device, media)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CastNowPlaying(
    session: CastSession,
    onTogglePlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onStop: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Tv,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(
                    text = stringResource(R.string.cast_casting_to, session.device.name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (session.durationSeconds > 0L) {
            LinearProgressIndicator(
                progress = {
                    (session.positionSeconds.toFloat() / session.durationSeconds.toFloat())
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = Formats.duration(session.positionSeconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = Formats.duration(session.durationSeconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onSeekBack) {
                Icon(
                    Icons.Outlined.FastRewind,
                    contentDescription = stringResource(R.string.cast_seek_back),
                )
            }
            IconButton(onClick = onTogglePlayPause, enabled = !session.busy) {
                if (session.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (session.playing) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = stringResource(
                            if (session.playing) R.string.pause else R.string.play,
                        ),
                    )
                }
            }
            IconButton(onClick = onSeekForward) {
                Icon(
                    Icons.Outlined.FastForward,
                    contentDescription = stringResource(R.string.cast_seek_forward),
                )
            }
            IconButton(onClick = onStop) {
                Icon(
                    Icons.Outlined.Stop,
                    contentDescription = stringResource(R.string.cast_stop),
                )
            }
        }
    }
}

@Composable
private fun CastDeviceRow(
    device: CastDevice,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val model = device.model?.takeIf { it.isNotBlank() && it != device.name }
    ListItem(
        modifier = Modifier.selectable(
            selected = selected,
            onClick = onClick,
            role = Role.RadioButton,
        ),
        headlineContent = { Text(device.name) },
        supportingContent = if (model != null) {
            { Text(model) }
        } else {
            null
        },
        leadingContent = {
            Icon(Icons.Outlined.Tv, contentDescription = null)
        },
        trailingContent = if (selected) {
            {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun ScanningRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = stringResource(R.string.cast_scanning),
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun castErrorMessage(error: CastFailure): String = when (error) {
    CastFailure.Connect -> stringResource(R.string.cast_connect_failed)
    CastFailure.ConnectionLost -> stringResource(R.string.cast_connection_lost)
    CastFailure.Control -> stringResource(R.string.cast_control_failed)
}
