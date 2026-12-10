package com.jiangood.mytube.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.jiangood.mytube.data.local.StoredVideo
import com.jiangood.mytube.data.local.blocklistSize
import com.jiangood.mytube.ui.rememberLibraryRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlacklistScreen(onBack: () -> Unit) {
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf("") }

    fun addKeyword() {
        val value = keyword.trim()
        if (value.isEmpty()) return
        scope.launch {
            library.addBlockedKeyword(value)
            keyword = ""
        }
    }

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

            item { SectionTitle(stringResource(R.string.blacklist_keywords)) }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.blacklist_keyword_hint)) },
                        singleLine = true,
                    )
                    Button(
                        onClick = ::addKeyword,
                        enabled = keyword.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.blacklist_add))
                    }
                }
            }
            items(libraryData.blockedKeywords, key = { "keyword:$it" }) { item ->
                ListItem(
                    headlineContent = { Text(item) },
                    trailingContent = {
                        IconButton(
                            onClick = { scope.launch { library.removeBlockedKeyword(item) } },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.remove),
                            )
                        }
                    },
                )
            }

            if (libraryData.blockedChannels.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.blacklist_channels)) }
                items(libraryData.blockedChannels, key = { "channel:${it.channelId}" }) { channel ->
                    BlockedChannelRow(
                        channel = channel,
                        onRemove = { scope.launch { library.unblockChannel(channel.channelId) } },
                    )
                }
            }

            if (libraryData.blockedVideos.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.blacklist_videos)) }
                items(libraryData.blockedVideos, key = { "video:${it.videoId}" }) { video ->
                    BlockedVideoRow(
                        video = video,
                        onRemove = { scope.launch { library.unblockVideo(video.videoId) } },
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
private fun BlockedVideoRow(video: StoredVideo, onRemove: () -> Unit) {
    ListItem(
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (video.thumbnailUrl.isNullOrBlank()) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                } else {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        },
        headlineContent = { Text(video.title.ifBlank { video.videoId }) },
        supportingContent = video.uploader?.takeIf { it.isNotBlank() }?.let {
            { Text(it) }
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
