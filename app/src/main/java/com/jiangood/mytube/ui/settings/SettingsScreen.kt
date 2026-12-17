package com.jiangood.mytube.ui.settings

import android.content.Intent
import androidx.core.net.toUri
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.R
import com.jiangood.mytube.ai.OpenCodeModel
import com.jiangood.mytube.data.cache.CacheStats
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.AppThemeMode
import com.jiangood.mytube.playback.VideoCache
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.rememberSummaryRepository
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.ui.update.UpdatePromptState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogsClick: () -> Unit,
) {
    val context = LocalContext.current
    val settingsRepository = rememberSettingsRepository()
    val downloadRepository = rememberDownloadRepository()
    val contentRepository = rememberContentRepository()
    val summaryRepository = rememberSummaryRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val scope = rememberCoroutineScope()
    val cacheClearedMessage = stringResource(R.string.cache_cleared)

    var showThemeDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var cacheStats by remember { mutableStateOf(CacheStats()) }
    var videoCacheBytes by remember { mutableLongStateOf(0L) }
    var maxDownloads by remember(settings.maxConcurrentDownloads) {
        mutableFloatStateOf(settings.maxConcurrentDownloads.toFloat())
    }

    LaunchedEffect(Unit) {
        cacheStats = contentRepository.cacheStats()
        videoCacheBytes = VideoCache.sizeBytes(context)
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
                title = { Text(stringResource(R.string.settings)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
        ) {
            item { SectionTitle(stringResource(R.string.appearance)) }
            item {
                SettingsClick(
                    title = stringResource(R.string.theme),
                    value = when (settings.themeMode) {
                        AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        AppThemeMode.DARK -> stringResource(R.string.theme_dark)
                    },
                    onClick = { showThemeDialog = true },
                )
            }
            item { SectionTitle(stringResource(R.string.playback)) }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.background_playback),
                    subtitle = stringResource(R.string.background_playback_description),
                    checked = settings.backgroundPlayback,
                    onCheckedChange = {
                        if (it) requestNotificationPermission(context)
                        scope.launch { settingsRepository.setBackgroundPlayback(it) }
                    },
                )
            }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.auto_picture_in_picture),
                    checked = settings.autoPictureInPicture,
                    onCheckedChange = {
                        scope.launch { settingsRepository.setAutoPictureInPicture(it) }
                    },
                )
            }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.autoplay_next),
                    subtitle = stringResource(R.string.autoplay_next_description),
                    checked = settings.autoPlayNext,
                    onCheckedChange = {
                        scope.launch { settingsRepository.setAutoPlayNext(it) }
                    },
                )
            }

            item { SectionTitle(stringResource(R.string.download_settings)) }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val maxDownloadsLabel = stringResource(R.string.max_simultaneous_downloads)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(maxDownloadsLabel)
                        Text("${maxDownloads.toInt()}")
                    }
                    Slider(
                        value = maxDownloads,
                        onValueChange = { maxDownloads = it },
                        onValueChangeFinished = {
                            val value = maxDownloads.toInt()
                            scope.launch {
                                settingsRepository.setMaxConcurrentDownloads(value)
                            }
                            downloadRepository.setMaxConcurrent(value)
                        },
                        valueRange = 1f..6f,
                        steps = 4,
                        modifier = Modifier.semantics {
                            contentDescription = maxDownloadsLabel
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(R.string.ai_summary_settings)) }
            item {
                SettingsClick(
                    title = stringResource(R.string.ai_api_key),
                    value = maskedApiKey(settings.openCodeGoApiKey).ifBlank {
                        stringResource(R.string.ai_api_key_not_set)
                    },
                    onClick = { showApiKeyDialog = true },
                )
            }
            item {
                SettingsClick(
                    title = stringResource(R.string.ai_model),
                    value = settings.openCodeGoModel,
                    onClick = { showModelDialog = true },
                )
            }
            item {
                Text(
                    text = stringResource(R.string.ai_summary_settings_description),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item { SectionTitle(stringResource(R.string.storage)) }
            item {
                SettingsClick(
                    title = stringResource(R.string.cached_data),
                    value = run {
                        val metadataBytes = cacheStats.databaseBytes
                            .takeIf { it > 0 } ?: cacheStats.bytes
                        val totalBytes = metadataBytes + videoCacheBytes
                        when {
                            cacheStats.entries == 0 && videoCacheBytes == 0L ->
                                stringResource(R.string.cached_data_empty)
                            cacheStats.entries == 0 ->
                                Formatter.formatShortFileSize(context, totalBytes)
                            else -> stringResource(
                                R.string.cached_data_summary,
                                Formatter.formatShortFileSize(context, totalBytes),
                                cacheStats.entries,
                            )
                        }
                    },
                    onClick = { showClearCacheDialog = true },
                )
            }

            item { SectionTitle(stringResource(R.string.diagnostics)) }
            item {
                SettingsClick(
                    title = stringResource(R.string.logs_title),
                    value = stringResource(R.string.logs_subtitle),
                    onClick = onLogsClick,
                )
            }

            item { SectionTitle(stringResource(R.string.about)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.github)) },
                    supportingContent = { Text("github.com/jiangood/mytube") },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    "https://github.com/jiangood/mytube".toUri(),
                                ),
                            )
                        }
                    },
                )
            }
            item {
                SettingsClick(
                    title = stringResource(R.string.version),
                    value = if (UpdatePromptState.checking) {
                        stringResource(R.string.loading)
                    } else {
                        "${BuildConfig.VERSION_NAME} · ${stringResource(R.string.check_for_updates)}"
                    },
                    onClick = {
                        if (UpdatePromptState.checking) return@SettingsClick
                        UpdatePromptState.check(context, manual = true)
                    },
                )
            }
        }
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = { Text(stringResource(R.string.clear_cache_title)) },
            text = { Text(stringResource(R.string.clear_cache_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCacheDialog = false
                        scope.launch {
                            contentRepository.clearCache(includePinned = false)
                            VideoCache.clear(context)
                            cacheStats = contentRepository.cacheStats()
                            videoCacheBytes = VideoCache.sizeBytes(context)
                            Feedback.show(cacheClearedMessage)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.clear_cache))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showThemeDialog) {
        ChoiceDialog(
            title = stringResource(R.string.theme),
            options = listOf(
                AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                AppThemeMode.DARK to stringResource(R.string.theme_dark),
            ),
            selected = settings.themeMode,
            onSelect = {
                scope.launch { settingsRepository.setThemeMode(it) }
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showApiKeyDialog) {
        TextInputDialog(
            title = stringResource(R.string.ai_api_key_dialog_title),
            initialValue = settings.openCodeGoApiKey,
            placeholder = stringResource(R.string.ai_api_key_hint),
            helper = stringResource(R.string.ai_api_key_help),
            secret = true,
            onSave = { value ->
                scope.launch { settingsRepository.setOpenCodeGoApiKey(value) }
                showApiKeyDialog = false
            },
            onDismiss = { showApiKeyDialog = false },
        )
    }

    if (showModelDialog) {
        ModelChoiceDialog(
            selectedId = settings.openCodeGoModel,
            loadModels = summaryRepository::listModels,
            onSelect = { model ->
                scope.launch { settingsRepository.setOpenCodeGoModel(model.id) }
                showModelDialog = false
            },
            onDismiss = { showModelDialog = false },
        )
    }

}

@Composable
private fun ModelChoiceDialog(
    selectedId: String,
    loadModels: suspend () -> List<OpenCodeModel>,
    onSelect: (OpenCodeModel) -> Unit,
    onDismiss: () -> Unit,
) {
    var models by remember { mutableStateOf<List<OpenCodeModel>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        failed = false
        runCatching { loadModels() }
            .onSuccess {
                models = it
                loading = false
            }
            .onFailure {
                failed = true
                loading = false
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_model_dialog_title)) },
        text = {
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = stringResource(R.string.ai_model_loading),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                failed -> Column {
                    Text(stringResource(R.string.ai_model_load_failed))
                    TextButton(onClick = { reloadKey++ }) {
                        Text(stringResource(R.string.ai_model_retry))
                    }
                }
                else -> {
                    val options = remember(models, selectedId) {
                        val loaded = models.orEmpty()
                        if (selectedId.isBlank() || loaded.any { it.id == selectedId }) {
                            loaded
                        } else {
                            listOf(OpenCodeModel(selectedId, selectedId)) + loaded
                        }
                    }
                    if (options.isEmpty()) {
                        Text(stringResource(R.string.ai_model_empty))
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                            items(options, key = { it.id }) { model ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = model.id == selectedId,
                                            onClick = { onSelect(model) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = model.id == selectedId,
                                        onClick = null,
                                    )
                                    Column(modifier = Modifier.padding(start = 8.dp)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        if (model.name.isNotBlank() && model.name != model.id) {
                                            Text(
                                                text = model.id,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private fun maskedApiKey(key: String): String = key.takeIf { it.isNotBlank() }?.let {
    "••••" + it.takeLast(4)
}.orEmpty()

@Composable
private fun TextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    helper: String,
    secret: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(title) },
                placeholder = { Text(placeholder) },
                supportingText = {
                    Text(
                        text = helper,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                visualTransformation = if (secret && !visible) {
                    PasswordVisualTransformation()
                } else {
                    androidx.compose.ui.text.input.VisualTransformation.None
                },
                trailingIcon = if (secret) {
                    {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(
                                    if (visible) R.string.hide_secret else R.string.show_secret,
                                ),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }) {
                Text(stringResource(R.string.save))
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
private fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun SettingsSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = null)
        },
        modifier = Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    )
}

@Composable
private fun SettingsClick(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = value.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = value == selected,
                                onClick = { onSelect(value) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(
                            text = label,
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

