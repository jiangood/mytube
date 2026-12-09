package com.jiangood.mytube.ui.settings

import android.app.LocaleManager
import android.content.Intent
import android.net.Uri
import android.os.LocaleList
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.AppThemeMode
import com.jiangood.mytube.data.local.BackupPayload
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.update.UpdateChecker
import com.jiangood.mytube.update.UpdateInfo
import com.jiangood.mytube.update.formatReleaseNotes
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onLogsClick: () -> Unit) {
    val context = LocalContext.current
    val settingsRepository = rememberSettingsRepository()
    val libraryRepository = rememberLibraryRepository()
    val downloadRepository = rememberDownloadRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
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
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloaded by remember { mutableLongStateOf(0L) }
    var updateTotal by remember { mutableLongStateOf(-1L) }
    var updateSpeed by remember { mutableLongStateOf(0L) }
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
                    title = if (checkingUpdate) {
                        stringResource(R.string.loading)
                    } else {
                        stringResource(R.string.check_for_updates)
                    },
                    value = BuildConfig.VERSION_NAME,
                    onClick = {
                        if (checkingUpdate) return@SettingsClick
                        checkingUpdate = true
                        scope.launch {
                            val info = UpdateChecker.latest()
                            checkingUpdate = false
                            if (info == null) {
                                Toast.makeText(
                                    context,
                                    R.string.update_check_failed,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                AppLog.i(
                                    "Update",
                                    "Installed ${BuildConfig.VERSION_NAME} " +
                                        "(${BuildConfig.VERSION_CODE}); latest " +
                                        info.versionName +
                                        info.versionCode?.let { " ($it)" }.orEmpty(),
                                )
                                val newer = info.versionCode?.let {
                                    it > BuildConfig.VERSION_CODE
                                } ?: UpdateChecker.isNewer(
                                    info.versionName,
                                    BuildConfig.VERSION_NAME,
                                )
                                if (newer) {
                                    updateInfo = info
                                } else {
                                    Toast.makeText(
                                        context,
                                        R.string.up_to_date,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    },
                )
            }
        }
    }

    updateInfo?.let { info ->
        val notes = remember(info.notes) { formatReleaseNotes(info.notes) }
        val uriHandler = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { if (!downloadingUpdate) updateInfo = null },
            title = { Text(stringResource(R.string.update_available)) },
            text = {
                Column {
                    Text("${BuildConfig.VERSION_NAME} → ${info.versionName}")
                    if (notes.isNotBlank()) {
                        Text(
                            text = notes,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (downloadingUpdate) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            if (updateTotal > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        (updateDownloaded.toFloat() / updateTotal)
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            val details = buildList {
                                if (updateTotal > 0) {
                                    val percent =
                                        (updateDownloaded * 100 / updateTotal).coerceIn(0, 100)
                                    add("$percent%")
                                }
                                if (updateSpeed > 0) {
                                    add(
                                        stringResource(
                                            R.string.download_speed,
                                            Formatter.formatShortFileSize(context, updateSpeed),
                                        ),
                                    )
                                }
                            }
                            Text(
                                text = details.joinToString(" · ")
                                    .ifBlank { stringResource(R.string.download_downloading) },
                                modifier = Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (updateTotal > 0) {
                                Text(
                                    text = Formatter.formatShortFileSize(context, updateDownloaded) +
                                        " / " +
                                        Formatter.formatShortFileSize(context, updateTotal),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !downloadingUpdate && info.downloadUrl != null,
                    onClick = {
                        if (info.downloadUrl == null) return@TextButton
                        downloadingUpdate = true
                        updateDownloaded = 0L
                        updateTotal = -1L
                        updateSpeed = 0L
                        scope.launch {
                            runCatching {
                                val file = UpdateChecker.download(context, info) { downloaded, total, speed ->
                                    updateDownloaded = downloaded
                                    updateTotal = total
                                    updateSpeed = speed
                                }
                                UpdateChecker.install(context, file)
                            }.onSuccess {
                                updateInfo = null
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    R.string.update_failed,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            downloadingUpdate = false
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (downloadingUpdate) R.string.download_downloading
                            else R.string.update_download,
                        ),
                    )
                }
            },
            dismissButton = {
                Row {
                    if (info.releaseUrl.isNotBlank()) {
                        TextButton(onClick = { uriHandler.openUri(info.releaseUrl) }) {
                            Text(stringResource(R.string.update_view_release))
                        }
                    }
                    TextButton(onClick = { updateInfo = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            },
        )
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
