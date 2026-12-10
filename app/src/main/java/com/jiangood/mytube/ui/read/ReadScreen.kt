package com.jiangood.mytube.ui.read

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.article.ArticleBuilder
import com.jiangood.mytube.data.model.ArticleSection
import com.jiangood.mytube.data.model.VideoArticle
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.rememberAiSummaryClient
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.viewCountLabel
import com.jiangood.mytube.util.Formats
import com.jiangood.mytube.util.YouTubeUrl

private val textSizes = listOf(15f, 17f, 19f, 21f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadScreen(
    videoId: String,
    onBack: () -> Unit,
    onPlayFrom: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val contentRepository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val settingsRepository = rememberSettingsRepository()
    val aiSummaryClient = rememberAiSummaryClient()
    val viewModel: ReadViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ReadViewModel(
                    contentRepository,
                    libraryRepository,
                    settingsRepository,
                    aiSummaryClient,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(videoId) { viewModel.load(videoId) }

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
                title = { Text(stringResource(R.string.read_video)) },
            )
        },
    ) { padding ->
        val article = state.article
        when {
            article == null && state.loading -> {
                LoadingView(modifier = Modifier.padding(padding))
            }

            article == null && state.error -> {
                ErrorView(
                    message = stringResource(R.string.article_failed),
                    onRetry = { viewModel.load(videoId) },
                    modifier = Modifier.padding(padding),
                )
            }

            article == null -> {
                EmptyView(
                    text = stringResource(R.string.article_empty),
                    modifier = Modifier.padding(padding),
                )
            }

            else -> {
                ArticleContent(
                    article = article,
                    state = state,
                    modifier = Modifier.padding(padding),
                    onPlayFrom = onPlayFrom,
                    onToggleSaved = viewModel::toggleSaved,
                    onSelectTrack = viewModel::selectTrack,
                    onRetryCaptions = viewModel::retryCaptions,
                    onRequestSummary = viewModel::requestSummary,
                    onRetrySummary = viewModel::retrySummary,
                )
            }
        }
    }

    if (state.showAiSetup) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAiSetup,
            title = { Text(stringResource(R.string.ai_summary)) },
            text = { Text(stringResource(R.string.ai_summary_setup_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissAiSetup()
                        onOpenSettings()
                    },
                ) {
                    Text(stringResource(R.string.open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiSetup) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (state.showAiConsent) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAiConsent,
            title = { Text(stringResource(R.string.ai_summary)) },
            text = { Text(stringResource(R.string.ai_summary_consent_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmAiConsent) {
                    Text(stringResource(R.string.ai_summary_generate))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiConsent) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ArticleContent(
    article: VideoArticle,
    state: ReadUiState,
    modifier: Modifier = Modifier,
    onPlayFrom: (Long) -> Unit,
    onToggleSaved: () -> Unit,
    onSelectTrack: (com.jiangood.mytube.data.model.SubtitleTrack) -> Unit,
    onRetryCaptions: () -> Unit,
    onRequestSummary: () -> Unit,
    onRetrySummary: () -> Unit,
) {
    val context = LocalContext.current
    var textSizeIndex by rememberSaveable { mutableIntStateOf(1) }
    val textSize = textSizes[textSizeIndex.coerceIn(textSizes.indices)]
    var showTrackPicker by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        if (state.loading) {
            item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            ArticleHeader(
                article = article,
                state = state,
                onPlayFrom = onPlayFrom,
            )
        }
        item {
            QuickActions(
                saved = state.saved,
                textSize = textSize,
                hasSummary = article.aiSummary.isNotBlank(),
                summarizing = state.summarizing,
                onToggleSaved = onToggleSaved,
                onRequestSummary = onRequestSummary,
                onCopy = {
                    copyArticle(context, article)
                },
                onShare = { shareArticle(context, article) },
                onTextSize = {
                    textSizeIndex = (textSizeIndex + 1) % textSizes.size
                },
            )
        }
        if (article.aiSummary.isNotBlank() || state.summarizing || state.summaryError) {
            item {
                AiSummaryCard(
                    article = article,
                    state = state,
                    onRetry = onRetrySummary,
                )
            }
        }
        if (state.captionsUnavailable || state.captionsFailed) {
            item {
                NoticeCard(
                    text = stringResource(
                        if (state.captionsUnavailable) {
                            R.string.article_no_captions
                        } else {
                            R.string.article_captions_failed
                        },
                    ),
                    onRetry = if (state.captionsFailed) onRetryCaptions else null,
                )
            }
        }
        if (state.tracks.size > 1) {
            item {
                CaptionTracks(
                    state = state,
                    expanded = showTrackPicker,
                    onToggle = { showTrackPicker = !showTrackPicker },
                    onSelectTrack = {
                        showTrackPicker = false
                        onSelectTrack(it)
                    },
                )
            }
        }
        if (article.intro.isNotBlank()) {
            item {
                IntroCard(intro = article.intro)
            }
        }
        article.sections.forEach { section ->
            item(key = "section-${section.startSeconds}-${section.heading}") {
                SectionHeader(section = section, onPlayFrom = onPlayFrom)
            }
            items(section.paragraphs) { paragraph ->
                Text(
                    text = paragraph.text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = textSize.sp,
                        lineHeight = (textSize * 1.6f).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (article.intro.isBlank() && article.sections.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.article_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArticleHeader(
    article: VideoArticle,
    state: ReadUiState,
    onPlayFrom: (Long) -> Unit,
) {
    val details = state.details
    val views = details?.viewCount?.takeIf { it > 0 }?.let { viewCountLabel(it) }
    val uploadDate = details?.let {
        Formats.uploadDate(epochMillis = it.uploadedAt, fallback = it.uploadDate)
    }
    val duration = Formats.duration(article.durationSeconds).takeIf { it.isNotEmpty() }
    val meta = listOfNotNull(views, uploadDate, duration).joinToString(" · ")

    Column(modifier = Modifier.padding(top = 16.dp)) {
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onPlayFrom(0) },
        ) {
            AsyncImage(
                model = article.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Text(
            text = article.title,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        article.uploader?.takeIf { it.isNotBlank() }?.let { uploader ->
            Text(
                text = uploader,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (article.readingMinutes > 0) {
                MetaPill(stringResource(R.string.article_read_time, article.readingMinutes))
            }
            if (article.autoGenerated) {
                MetaPill(stringResource(R.string.article_auto_captions))
            }
            if (article.language?.isNotBlank() == true) {
                MetaPill(article.language)
            }
        }
    }
}

@Composable
private fun MetaPill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickActions(
    saved: Boolean,
    textSize: Float,
    hasSummary: Boolean,
    summarizing: Boolean,
    onToggleSaved: () -> Unit,
    onRequestSummary: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onTextSize: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(
            onClick = onToggleSaved,
            label = {
                Text(stringResource(if (saved) R.string.saved else R.string.save))
            },
            leadingIcon = {
                Icon(
                    imageVector = if (saved) {
                        Icons.Filled.Bookmark
                    } else {
                        Icons.Outlined.BookmarkBorder
                    },
                    contentDescription = null,
                )
            },
        )
        AssistChip(
            onClick = onRequestSummary,
            enabled = !summarizing,
            label = {
                Text(
                    stringResource(
                        when {
                            summarizing -> R.string.ai_summary_generating
                            hasSummary -> R.string.ai_summary_regenerate
                            else -> R.string.ai_summary
                        },
                    ),
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
            },
        )
        AssistChip(
            onClick = onCopy,
            label = { Text(stringResource(R.string.article_copy)) },
            leadingIcon = {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null)
            },
        )
        AssistChip(
            onClick = onShare,
            label = { Text(stringResource(R.string.share)) },
            leadingIcon = {
                Icon(Icons.Outlined.Share, contentDescription = null)
            },
        )
        AssistChip(
            onClick = onTextSize,
            label = {
                Text(
                    text = "Aa",
                    fontSize = (textSize - 2).coerceAtLeast(12f).sp,
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.TextFields, contentDescription = null)
            },
        )
    }
}

@Composable
private fun AiSummaryCard(
    article: VideoArticle,
    state: ReadUiState,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ai_summary),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.weight(1f))
                article.aiSummaryModel?.takeIf { it.isNotBlank() }?.let { model ->
                    Text(
                        text = model,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when {
                state.summarizing -> {
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.ai_summary_generating),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                state.summaryError -> {
                    Column {
                        Text(
                            text = stringResource(R.string.ai_summary_failed),
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                else -> {
                    Text(
                        text = renderSummary(article.aiSummary),
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp,
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

private fun renderSummary(text: String): String = text
    .replace(Regex("(?m)^#{1,6}\\s*"), "")
    .replace("**", "")
    .replace("__", "")
    .replace(Regex("(?m)^[-*]\\s+"), "• ")
    .replace(Regex("(?m)^\\s*\\d+\\.\\s+"), "• ")
    .trim()

@Composable
private fun NoticeCard(text: String, onRetry: (() -> Unit)? = null) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.retry))
                }
            }
        }
    }
}

@Composable
private fun CaptionTracks(
    state: ReadUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelectTrack: (com.jiangood.mytube.data.model.SubtitleTrack) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        AssistChip(
            onClick = onToggle,
            modifier = Modifier.padding(horizontal = 16.dp),
            label = {
                Text(
                    stringResource(
                        R.string.article_caption_language,
                        state.tracks.firstOrNull { it.url == state.selectedTrackUrl }
                            ?.label
                            ?: "",
                    ),
                )
            },
        )
        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.tracks.forEach { track ->
                    FilterChip(
                        selected = track.url == state.selectedTrackUrl,
                        onClick = { onSelectTrack(track) },
                        label = {
                            Text(
                                track.label +
                                    if (track.autoGenerated) {
                                        " · " + stringResource(R.string.article_auto_short)
                                    } else {
                                        ""
                                    },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun IntroCard(intro: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.about_video),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = intro,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionHeader(
    section: ArticleSection,
    onPlayFrom: (Long) -> Unit,
) {
    Column(
        modifier = Modifier.padding(
            start = 16.dp,
            end = 16.dp,
            top = 20.dp,
            bottom = 4.dp,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AssistChip(
                onClick = { onPlayFrom(section.startSeconds) },
                label = { Text(Formats.duration(section.startSeconds)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.article_play_from),
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            section.heading?.takeIf { it.isNotBlank() }?.let { heading ->
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = heading,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

private fun copyArticle(context: Context, article: VideoArticle) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(
        ClipData.newPlainText(article.title, ArticleBuilder.plainText(article)),
    )
    Toast.makeText(context, R.string.article_copied, Toast.LENGTH_SHORT).show()
}

private fun shareArticle(context: Context, article: VideoArticle) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, article.title)
        putExtra(
            Intent.EXTRA_TEXT,
            "${article.title}\n${YouTubeUrl.watchUrl(article.videoId)}",
        )
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
}
