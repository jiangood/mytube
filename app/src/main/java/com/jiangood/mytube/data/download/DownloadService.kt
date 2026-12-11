package com.jiangood.mytube.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.jiangood.mytube.MainActivity
import com.jiangood.mytube.MyTubeApp
import com.jiangood.mytube.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val repository by lazy {
        (application as MyTubeApp).container.downloadRepository
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(emptyList()),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        scope.launch {
            combine(repository.tasks, repository.ready) { tasks, ready -> tasks to ready }
                .collectLatest { (tasks, ready) ->
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, buildNotification(tasks))
                    val hasWork = tasks.any {
                        it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.MUXING ||
                            it.status == DownloadStatus.SAVING ||
                            (it.status == DownloadStatus.ERROR && it.waitingForNetwork)
                    }
                    if (ready && !hasWork) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            intent.getStringExtra(EXTRA_ID)?.let(repository::cancel)
        }
        repository.processQueue()
        return START_STICKY
    }

    /**
     * Android 15 limits `dataSync` foreground services to six hours per day.
     * Pause the workers and stop before the system kills the process; the
     * partial files stay on disk for a later resume.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        repository.pauseForTimeout()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.download_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun buildNotification(tasks: List<DownloadTask>): Notification {
        val active = tasks.firstOrNull {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MUXING ||
                it.status == DownloadStatus.SAVING
        } ?: tasks.firstOrNull { it.status == DownloadStatus.QUEUED }
            ?: tasks.firstOrNull {
                it.status == DownloadStatus.ERROR && it.waitingForNetwork
            }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(active?.title ?: getString(R.string.app_name))
            .setContentText(
                when (active?.status) {
                    DownloadStatus.DOWNLOADING -> getString(R.string.download_downloading)
                    DownloadStatus.MUXING -> getString(R.string.download_muxing)
                    DownloadStatus.SAVING -> getString(R.string.download_saving)
                    DownloadStatus.QUEUED -> if (active.waitingForNetwork) {
                        getString(R.string.download_waiting_network)
                    } else {
                        getString(R.string.download_queued)
                    }
                    DownloadStatus.ERROR -> if (active.waitingForNetwork) {
                        getString(R.string.download_waiting_network)
                    } else {
                        getString(R.string.download_error)
                    }
                    else -> getString(R.string.nav_downloads)
                },
            )
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(active != null)

        if (active != null) {
            builder.setProgress(1000, (active.progress * 1000).toInt().coerceIn(0, 1000), false)
            val cancelIntent = PendingIntent.getService(
                this,
                active.id.hashCode(),
                Intent(this, DownloadService::class.java)
                    .setAction(ACTION_CANCEL)
                    .putExtra(EXTRA_ID, active.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.download_pause),
                cancelIntent,
            )
        }
        return builder.build()
    }

    companion object {
        const val ACTION_CANCEL = "com.jiangood.mytube.download.CANCEL"
        const val EXTRA_ID = "download_id"
        private const val CHANNEL_ID = "mytube_downloads"
        private const val NOTIFICATION_ID = 43
    }
}
