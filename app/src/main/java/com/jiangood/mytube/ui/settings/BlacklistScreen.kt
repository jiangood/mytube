package com.jiangood.mytube.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.blocklistSize
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.rememberLibraryRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlacklistScreen(onBack: () -> Unit) {
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val unblockedMessage = stringResource(R.string.unblocked)
    val undoLabel = stringResource(R.string.undo)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.blacklist)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
        ) {
            item {
                Text(
                    text = stringResource(R.string.blacklist_description),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (libraryData.blockedChannels.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.blacklist_channels)) }
                items(libraryData.blockedChannels, key = { "channel:${it.channelId}" }) { channel ->
                    BlockedChannelRow(
                        channel = channel,
                        onRemove = {
                            Feedback.run {
                                library.unblockChannel(channel.channelId)
                                Feedback.show(unblockedMessage, undoLabel) {
                                    library.blockChannel(
                                        channel.channelId,
                                        channel.name,
                                        channel.avatarUrl,
                                    )
                                }
                            }
                        },
                    )
                }
            }

            if (libraryData.blocklistSize() == 0) {
                item {
                    Text(
                        text = stringResource(R.string.blacklist_empty),
                        modifier = Modifier.padding(32.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockedChannelRow(channel: StoredChannel, onRemove: () -> Unit) {
    ListItem(
        leadingContent = {
            if (!channel.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                )
            }
        },
        headlineContent = {
            Text(channel.name.ifBlank { channel.channelId })
        },
        trailingContent = {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.remove),
                )
            }
        },
    )
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}
