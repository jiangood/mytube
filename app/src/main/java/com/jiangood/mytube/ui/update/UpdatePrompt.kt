package com.jiangood.mytube.ui.update

import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.R
import com.jiangood.mytube.data.download.DownloadCancellation
import com.jiangood.mytube.update.UpdateChecker
import com.jiangood.mytube.update.UpdateInfo
import com.jiangood.mytube.update.formatReleaseNotes
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Holds the update prompt and its download state for the whole process, so a
 * download keeps running across configuration changes and the startup check
 * runs only once per app launch.
 */
object UpdatePromptState {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var checking by mutableStateOf(false)
        private set
    var info by mutableStateOf<UpdateInfo?>(null)
        private set
    var visible by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set
    var downloaded by mutableLongStateOf(0L)
        private set
    var total by mutableLongStateOf(-1L)
        private set
    var speed by mutableLongStateOf(0L)
        private set

    private var launchCheckStarted = false
    private var downloadJob: Job? = null
    private var cancellation: DownloadCancellation? = null

    /**
     * Looks for a newer release. Manual checks report their outcome with a
     * toast, while the startup check stays quiet unless an update is found.
     */
    fun check(context: Context, manual: Boolean = false) {
        if (checking) return
        val appContext = context.applicationContext
        checking = true
        scope.launch {
            val latest = UpdateChecker.latest()
            checking = false
            if (latest != null) {
                AppLog.i(
                    "Update",
                    "Installed ${BuildConfig.VERSION_NAME} " +
                        "(${BuildConfig.VERSION_CODE}); latest " +
                        latest.versionName +
                        latest.versionCode?.let { " ($it)" }.orEmpty(),
                )
            }
            when {
                latest == null -> if (manual) {
                    toast(appContext, R.string.update_check_failed)
                }
                !isNewer(latest) -> if (manual) {
                    toast(appContext, R.string.up_to_date)
                }
                else -> {
                    info = latest
                    visible = true
                }
            }
        }
    }

    /** Checks for updates at most once per process, right after launch. */
    fun checkOnLaunch(context: Context) {
        if (launchCheckStarted) return
        launchCheckStarted = true
        check(context)
    }

    fun download(context: Context) {
        val target = info ?: return
        if (downloading) return
        val appContext = context.applicationContext
        val activeCancellation = DownloadCancellation()
        cancellation = activeCancellation
        downloading = true
        downloaded = 0L
        total = -1L
        speed = 0L
        downloadJob = scope.launch {
            try {
                val file = UpdateChecker.download(
                    context = appContext,
                    info = target,
                    cancellation = activeCancellation,
                ) { bytes, bytesTotal, rate ->
                    downloaded = bytes
                    total = bytesTotal
                    speed = rate
                }
                if (!activeCancellation.isCanceled) {
                    UpdateChecker.install(appContext, file)
                    info = null
                    visible = false
                }
            } catch (error: CancellationException) {
                // User canceled the download; the partial file is kept for a
                // later resume and no error message is needed.
                AppLog.i("Update", "Update download canceled")
            } catch (error: Exception) {
                AppLog.w("Update", "Update download failed: ${error.message}")
                toast(appContext, R.string.update_failed)
            } finally {
                if (cancellation === activeCancellation) {
                    downloading = false
                    cancellation = null
                    downloadJob = null
                    downloaded = 0L
                    total = -1L
                    speed = 0L
                }
            }
        }
    }

    fun cancelDownload() {
        cancellation?.cancel()
        downloadJob?.cancel()
    }

    /** Hides the dialog; an in-flight download keeps running in the background. */
    fun dismiss() {
        visible = false
        if (!downloading) info = null
    }

    private fun isNewer(latest: UpdateInfo): Boolean =
        latest.versionCode?.let { it > BuildConfig.VERSION_CODE }
            ?: UpdateChecker.isNewer(latest.versionName, BuildConfig.VERSION_NAME)

    private fun toast(context: Context, message: Int) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun UpdatePrompt() {
    val context = LocalContext.current
    if (!UpdatePromptState.visible) return
    val info = UpdatePromptState.info ?: return
    val notes = remember(info.notes) { formatReleaseNotes(info.notes) }
    val uriHandler = LocalUriHandler.current
    val downloading = UpdatePromptState.downloading
    val downloaded = UpdatePromptState.downloaded
    val total = UpdatePromptState.total
    val speed = UpdatePromptState.speed

    AlertDialog(
        onDismissRequest = { UpdatePromptState.dismiss() },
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
                if (downloading) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (downloaded.toFloat() / total).coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        val details = buildList {
                            if (total > 0) {
                                val percent = (downloaded * 100 / total).coerceIn(0, 100)
                                add("$percent%")
                            }
                            if (speed > 0) {
                                add(
                                    stringResource(
                                        R.string.download_speed,
                                        Formatter.formatShortFileSize(context, speed),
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
                        if (total > 0) {
                            Text(
                                text = Formatter.formatShortFileSize(context, downloaded) +
                                    " / " +
                                    Formatter.formatShortFileSize(context, total),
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
                enabled = !downloading && info.downloadUrl != null,
                onClick = { UpdatePromptState.download(context) },
            ) {
                Text(
                    stringResource(
                        if (downloading) R.string.download_downloading
                        else R.string.update_download,
                    ),
                )
            }
        },
        dismissButton = {
            if (downloading) {
                Row {
                    TextButton(onClick = { UpdatePromptState.dismiss() }) {
                        Text(stringResource(R.string.update_hide))
                    }
                    TextButton(onClick = { UpdatePromptState.cancelDownload() }) {
                        Text(stringResource(R.string.update_cancel_download))
                    }
                }
            } else {
                Row {
                    if (info.releaseUrl.isNotBlank()) {
                        TextButton(onClick = { uriHandler.openUri(info.releaseUrl) }) {
                            Text(stringResource(R.string.update_view_release))
                        }
                    }
                    TextButton(onClick = { UpdatePromptState.dismiss() }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        },
    )
}
