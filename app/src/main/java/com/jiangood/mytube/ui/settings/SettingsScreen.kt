package com.jiangood.mytube.ui.settings

import android.app.LocaleManager
import android.content.Intent
import android.net.Uri
import android.os.LocaleList
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.R
import com.jiangood.mytube.data.ai.AiProvider
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.AppThemeMode
import com.jiangood.mytube.data.local.BackupPayload
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.blocklistSize
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.update.UpdatePromptState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogsClick: () -> Unit,
    onBlacklistClick: () -> Unit,
) {
    val context = LocalContext.current
    val settingsRepository = rememberSettingsRepository()
    val libraryRepository = rememberLibraryRepository()
    val downloadRepository = rememberDownloadRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val libraryData by libraryRepository.data.collectAsStateWithLifecycle(
        initialValue = LibraryData(),
    )
    val scope = rememberCoroutineScope()
    val json = remember {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showAiProviderDialog by remember { mutableStateOf(false) }
    var showAiEndpointDialog by remember { mutableStateOf(false) }
    var showAiModelDialog by remember { mutableStateOf(false) }
    var showAiKeyDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var maxDownloads by remember(settings.maxConcurrentDownloads) {
        mutableFloatStateOf(settings.maxConcurrentDownloads.toFloat())
    }

    fun restoreFrom(uri: Uri) {
        scope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not open backup file")
                }
                val payload = json.decodeFromString<BackupPayload>(raw)
                libraryRepository.replaceAll(payload.library)
                downloadRepository.replaceAll(payload.downloads)
            }.onSuccess {
                Toast.makeText(context, R.string.restore_success, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, R.string.restore_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val payload = BackupPayload(
                        library = libraryRepository.data.first(),
                        downloads = downloadRepository.tasks.value,
                    )
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(json.encodeToString(payload).toByteArray())
                        } ?: error("Could not open backup file")
                    }
                }.onSuccess {
                    Toast.makeText(context, R.string.backup_success, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, R.string.backup_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingRestore = uri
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
                SettingsSwitch(
                    title = stringResource(R.string.dynamic_color),
                    checked = settings.dynamicColor,
                    onCheckedChange = {
                        scope.launch { settingsRepository.setDynamicColor(it) }
                    },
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
            item {
                SettingsClick(
                    title = stringResource(R.string.audio_language),
                    value = audioLanguageLabel(settings.audioLanguage),
                    onClick = { showAudioDialog = true },
                )
            }

            item { SectionTitle(stringResource(R.string.nav_library)) }
            item {
                SettingsSwitch(
                    title = stringResource(R.string.watch_history),
                    checked = settings.watchHistory,
                    onCheckedChange = {
                        scope.launch { settingsRepository.setWatchHistory(it) }
                    },
                )
            }
            item {
                SettingsClick(
                    title = stringResource(R.string.blacklist),
                    value = libraryData.blocklistSize().let { count ->
                        if (count == 0) {
                            stringResource(R.string.blacklist_summary_empty)
                        } else {
                            stringResource(R.string.blacklist_count, count)
                        }
                    },
                    onClick = onBlacklistClick,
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

            item { SectionTitle(stringResource(R.string.ai_summary)) }
            item {
                Text(
                    text = stringResource(R.string.ai_summary_description),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                SettingsClick(
                    title = stringResource(R.string.ai_provider),
                    value = when (settings.aiProvider) {
                        AiProvider.FREE -> stringResource(R.string.ai_provider_free)
                        AiProvider.CUSTOM -> stringResource(R.string.ai_provider_custom)
                    },
                    onClick = { showAiProviderDialog = true },
                )
            }
            if (settings.aiProvider == AiProvider.FREE) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.ai_free_title)) },
                        supportingContent = { Text(stringResource(R.string.ai_free_description)) },
                    )
                }
            } else {
                item {
                    SettingsClick(
                        title = stringResource(R.string.ai_endpoint),
                        value = settings.aiBaseUrl,
                        onClick = { showAiEndpointDialog = true },
                    )
                }
                item {
                    SettingsClick(
                        title = stringResource(R.string.ai_model),
                        value = settings.aiModel,
                        onClick = { showAiModelDialog = true },
                    )
                }
                item {
                    SettingsClick(
                        title = stringResource(R.string.ai_api_key),
                        value = if (settings.aiApiKey.isBlank()) {
                            stringResource(R.string.ai_api_key_not_set)
                        } else {
                            "••••" + settings.aiApiKey.takeLast(4)
                        },
                        onClick = { showAiKeyDialog = true },
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.backup_restore)) }
            item {
                SettingsClick(
                    title = stringResource(R.string.backup),
                    value = "",
                    onClick = { backupLauncher.launch("mytube-backup.json") },
                )
            }
            item {
                SettingsClick(
                    title = stringResource(R.string.restore),
                    value = "",
                    onClick = { restoreLauncher.launch(arrayOf("application/json")) },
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
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/jiangood/mytube"),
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

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.confirm_restore_title)) },
            text = { Text(stringResource(R.string.confirm_restore_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestore = null
                        restoreFrom(uri)
                    },
                ) {
                    Text(stringResource(R.string.restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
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

    if (showAudioDialog) {
        ChoiceDialog(
            title = stringResource(R.string.audio_language),
            options = listOf(
                "auto" to stringResource(R.string.audio_language_auto),
                "original" to stringResource(R.string.audio_language_original),
                "en" to "English",
                "zh" to "简体中文",
            ),
            selected = settings.audioLanguage,
            onSelect = {
                scope.launch { settingsRepository.setAudioLanguage(it) }
                showAudioDialog = false
            },
            onDismiss = { showAudioDialog = false },
        )
    }

    if (showAiProviderDialog) {
        ChoiceDialog(
            title = stringResource(R.string.ai_provider),
            options = listOf(
                AiProvider.FREE to stringResource(R.string.ai_provider_free),
                AiProvider.CUSTOM to stringResource(R.string.ai_provider_custom),
            ),
            selected = settings.aiProvider,
            onSelect = {
                scope.launch { settingsRepository.setAiProvider(it) }
                showAiProviderDialog = false
            },
            onDismiss = { showAiProviderDialog = false },
        )
    }

    if (showAiEndpointDialog) {
        TextInputDialog(
            title = stringResource(R.string.ai_endpoint),
            initial = settings.aiBaseUrl,
            label = stringResource(R.string.ai_endpoint_hint),
            onSave = {
                scope.launch { settingsRepository.setAiBaseUrl(it) }
                showAiEndpointDialog = false
            },
            onDismiss = { showAiEndpointDialog = false },
        )
    }

    if (showAiModelDialog) {
        TextInputDialog(
            title = stringResource(R.string.ai_model),
            initial = settings.aiModel,
            label = stringResource(R.string.ai_model_hint),
            onSave = {
                scope.launch { settingsRepository.setAiModel(it) }
                showAiModelDialog = false
            },
            onDismiss = { showAiModelDialog = false },
        )
    }

    if (showAiKeyDialog) {
        TextInputDialog(
            title = stringResource(R.string.ai_api_key),
            initial = settings.aiApiKey,
            label = stringResource(R.string.ai_api_key_hint),
            password = true,
            onSave = {
                scope.launch { settingsRepository.setAiApiKey(it) }
                showAiKeyDialog = false
            },
            onDismiss = { showAiKeyDialog = false },
        )
    }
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
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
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
private fun TextInputDialog(
    title: String,
    initial: String,
    label: String,
    password: Boolean = false,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(label) },
                singleLine = true,
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value.trim()) }) {
                Text(stringResource(R.string.save_changes))
            }
        },
        dismissButton = {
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

@Composable
private fun audioLanguageLabel(language: String): String = when (language) {
    "original" -> stringResource(R.string.audio_language_original)
    "en" -> "English"
    "zh" -> "简体中文"
    else -> stringResource(R.string.audio_language_auto)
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
