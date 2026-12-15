package com.jiangood.mytube.ui.settings

import android.app.LocaleManager
import android.content.Intent
import androidx.core.net.toUri
import android.os.LocaleList
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.R
import com.jiangood.mytube.data.cache.CacheStats
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.AppThemeMode
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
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
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val scope = rememberCoroutineScope()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var cacheStats by remember { mutableStateOf(CacheStats()) }
    var maxDownloads by remember(settings.maxConcurrentDownloads) {
        mutableFloatStateOf(settings.maxConcurrentDownloads.toFloat())
    }

    LaunchedEffect(Unit) {
        cacheStats = contentRepository.cacheStats()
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
            item {
                SettingsClick(
                    title = stringResource(R.string.language),
                    value = languageLabel(settings.language),
                    onClick = { showLanguageDialog = true },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.max_simultaneous_downloads))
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
                    )
                }
            }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.in_app_updates),
                    checked = settings.inAppUpdates,
                    onCheckedChange = {
                        scope.launch { settingsRepository.setInAppUpdates(it) }
                    },
                )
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
                    value = if (cacheStats.entries == 0) {
                        stringResource(R.string.cached_data_empty)
                    } else {
                        stringResource(
                            R.string.cached_data_summary,
                            Formatter.formatShortFileSize(
                                context,
                                cacheStats.databaseBytes.takeIf { it > 0 } ?: cacheStats.bytes,
                            ),
                            cacheStats.entries,
                        )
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
                    headlineContent = { Text(stringResource(R.string.version)) },
                    supportingContent = { Text(BuildConfig.VERSION_NAME) },
                )
            }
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
                    title = if (UpdatePromptState.checking) {
                        stringResource(R.string.loading)
                    } else {
                        stringResource(R.string.check_for_updates)
                    },
                    value = BuildConfig.VERSION_NAME,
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
                            cacheStats = contentRepository.cacheStats()
                            Toast.makeText(
                                context,
                                R.string.cache_cleared,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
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

    if (showLanguageDialog) {
        ChoiceDialog(
            title = stringResource(R.string.language),
            options = listOf(
                "system" to stringResource(R.string.language_system),
                "en" to "English",
                "zh" to "简体中文",
            ),
            selected = settings.language,
            onSelect = {
                scope.launch {
                    settingsRepository.setLanguage(it)
                    applyLanguage(context, it)
                }
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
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
        TextInputDialog(
            title = stringResource(R.string.ai_model_dialog_title),
            initialValue = settings.openCodeGoModel,
            placeholder = "deepseek-v4.1-flash",
            helper = stringResource(R.string.ai_model_help),
            secret = false,
            onSave = { value ->
                scope.launch { settingsRepository.setOpenCodeGoModel(value) }
                showModelDialog = false
            },
            onDismiss = { showModelDialog = false },
        )
    }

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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(placeholder) },
                    visualTransformation = if (secret) {
                        PasswordVisualTransformation()
                    } else {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    },
                )
                Text(
                    text = helper,
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

@Composable
private fun languageLabel(language: String): String = when (language) {
    "en" -> "English"
    "zh" -> "简体中文"
    else -> stringResource(R.string.language_system)
}

private fun applyLanguage(context: android.content.Context, language: String) {
    runCatching {
        val manager = context.getSystemService(LocaleManager::class.java)
        manager.applicationLocales = if (language == "system") {
            LocaleList.getEmptyLocaleList()
        } else {
            LocaleList.forLanguageTags(language)
        }
    }
}
