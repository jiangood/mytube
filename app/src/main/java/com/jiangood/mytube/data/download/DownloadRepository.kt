package com.jiangood.mytube.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.muxer.MediaMuxerCompat
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.SettingsRepository
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.ChineseText
import com.jiangood.mytube.util.MediaSelection
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

@Serializable
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    MUXING,
    SAVING,
    COMPLETED,
    CANCELED,
    ERROR,
}

@Serializable
data class DownloadTask(
    val id: String,
    val videoId: String,
    val title: String,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    /** Publish time of the video, so a download keeps it for offline playback. */
    val uploadedAt: Long? = null,
    /** Textual upload date from YouTube, used when [uploadedAt] is missing. */
    val uploadDate: String? = null,
    val qualityLabel: String = "",
    val videoUrl: String,
    val audioUrl: String? = null,
    val container: String = "mp4",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val bytesPerSecond: Long = 0L,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val outputUri: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** NewPipe itag of the selected video stream, used to refresh signed URLs. */
    val itag: Int = 0,
    /** Label of the selected audio track, so a dubbed track survives a URL refresh. */
    val audioTrackLabel: String? = null,
    /** When [videoUrl]/[audioUrl] were last resolved from the extractor. */
    val urlsRefreshedAt: Long? = null,
    /** True while an interrupted download waits for connectivity to return. */
    val waitingForNetwork: Boolean = false,
)

/** An IOException raised while transferring bytes, as opposed to muxing or saving. */
private class DownloadTransportException(message: String?, cause: Throwable) :
    IOException(message, cause)

/** Not a transport problem, so it must not trigger the network retry policy. */
private class InsufficientStorageException(message: String) : Exception(message)

/** Minimal common surface of the framework muxer and Media3's MP4 muxer. */
private interface TrackMuxer {
    fun addTrack(format: MediaFormat): Int
    fun start()
    fun writeSampleData(track: Int, buffer: ByteBuffer, info: MediaCodec.BufferInfo)
    fun stop()
    fun release()
}

private class FrameworkTrackMuxer(path: String, outputFormat: Int) : TrackMuxer {
    private val muxer = MediaMuxer(path, outputFormat)

    override fun addTrack(format: MediaFormat): Int = muxer.addTrack(format)
    override fun start() = muxer.start()
    override fun writeSampleData(track: Int, buffer: ByteBuffer, info: MediaCodec.BufferInfo) =
        muxer.writeSampleData(track, buffer, info)

    override fun stop() = muxer.stop()
    override fun release() = muxer.release()
}

/**
 * Media3's muxer supports more codecs in MP4 than the framework muxer on some
 * devices (for example Opus audio or AV1 video) and is actively maintained.
 */
private class Media3Mp4Muxer(path: String) : TrackMuxer {
    private val muxer = MediaMuxerCompat(path, MediaMuxerCompat.OUTPUT_FORMAT_MP4)

    override fun addTrack(format: MediaFormat): Int = muxer.addTrack(format)
    override fun start() = muxer.start()
    override fun writeSampleData(track: Int, buffer: ByteBuffer, info: MediaCodec.BufferInfo) =
        muxer.writeSampleData(track, buffer, info)

    override fun stop() = muxer.stop()
    override fun release() = muxer.release()
}

private val Context.downloadDataStore by preferencesDataStore(name = "mytube_downloads")

class DownloadStore(private val context: Context) {
    private val key = stringPreferencesKey("tasks")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun load(): List<DownloadTask> {
        val raw = context.downloadDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<DownloadTask>>(raw) }
            .getOrDefault(emptyList())
            .map { it.copy(title = ChineseText.toSimplified(it.title)) }
    }

    suspend fun save(tasks: List<DownloadTask>) {
        context.downloadDataStore.edit { preferences ->
            preferences[key] = json.encodeToString(tasks)
        }
    }
}

class DownloadRepository(
    private val context: Context,
    private val settingsRepository: SettingsRepository? = null,
    private val contentRepository: ContentRepository? = null,
) {

    private val store = DownloadStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val downloader = RangeDownloader(client)
    private val networkMonitor = NetworkMonitor(context)

    // Partial downloads can be several gigabytes. The cache directory may be
    // cleared by the system or by "Clear cache", so use app-private storage
    // that is never evicted and not included in backups.
    private val tempDir = File(context.noBackupFilesDir, "downloads").apply { mkdirs() }
    private val persistMutex = Mutex()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _ready = MutableStateFlow(false)

    /** True once the persisted queue has been loaded after a process start. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    @Volatile
    private var processing = false

    @Volatile
    private var maxConcurrent: Int = 3

    /**
     * Set when Android stops the dataSync foreground service after its
     * time limit. New work stays queued until the user resumes from the app,
     * because restarting the service immediately would only time out again.
     */
    @Volatile
    private var timeoutPaused = false

    /** Ids of tasks whose worker coroutine is currently running. */
    private val runningTasks = ConcurrentHashMap.newKeySet<String>()

    /** Cancellation handles for running workers, so pause stops sockets at once. */
    private val cancellations = ConcurrentHashMap<String, DownloadCancellation>()

    init {
        // Older versions kept partial downloads in the cache directory. Those
        // files cannot be resumed from the new location, so reclaim the space.
        runCatching { File(context.cacheDir, "downloads").deleteRecursively() }
        settingsRepository?.let { settings ->
            scope.launch {
                settings.settings.collect { appSettings ->
                    setMaxConcurrent(appSettings.maxConcurrentDownloads)
                }
            }
        }
        runCatching {
            networkMonitor.observe(
                onAvailable = { scope.launch { handleNetworkAvailable() } },
                onLost = { scope.launch { handleNetworkLost() } },
            )
        }
        scope.launch { loadSavedTasks() }
    }

    fun enqueue(details: VideoDetails, quality: VideoQuality) {
        val task = DownloadTask(
            id = buildId(details.videoId, quality.label),
            videoId = details.videoId,
            title = details.title,
            uploader = details.uploader,
            thumbnailUrl = details.thumbnailUrl,
            uploadedAt = details.uploadedAt,
            uploadDate = details.uploadDate,
            qualityLabel = quality.label,
            videoUrl = quality.videoUrl,
            audioUrl = quality.audioUrl,
            container = MediaSelection.containerFor(quality.videoUrl),
            itag = quality.itag,
            audioTrackLabel = details.audioTracks
                .firstOrNull { it.url == quality.audioUrl }
                ?.label,
            urlsRefreshedAt = System.currentTimeMillis(),
            waitingForNetwork = !networkMonitor.isOnline(),
        )
        var skipped = false
        _tasks.update { current ->
            val alreadyCompleted = current.any {
                it.videoId == task.videoId &&
                    it.qualityLabel == task.qualityLabel &&
                    it.status == DownloadStatus.COMPLETED
            }
            // Replacing a task whose worker is still writing its part files
            // would make two workers download into the same files.
            val busy = current.firstOrNull { it.id == task.id }
                ?.let { it.status in WORKING || it.isWaitingForNetwork() }
                ?: false
            skipped = alreadyCompleted || busy
            if (skipped) current else listOf(task) + current.filterNot { it.id == task.id }
        }
        if (skipped) return
        timeoutPaused = false
        contentRepository?.let { content ->
            scope.launch { runCatching { content.cacheForOffline(details) } }
        }
        persist()
        start()
    }

    fun resume() {
        timeoutPaused = false
        if (_tasks.value.any { it.status == DownloadStatus.QUEUED }) {
            start()
        }
    }

    /**
     * Stops every queued or running transfer in one go. Partial streams are
     * kept for a later resume. Tasks that are already merging or saving are
     * allowed to finish, so their merged file is not thrown away.
     */
    fun pauseAll() {
        val pausable = _tasks.value.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                (it.status == DownloadStatus.ERROR && it.waitingForNetwork)
        }.mapTo(HashSet()) { it.id }
        pausable.forEach { id -> cancellations[id]?.cancel() }
        _tasks.update { tasks ->
            tasks.map {
                if (it.id in pausable) {
                    it.copy(
                        status = DownloadStatus.CANCELED,
                        bytesPerSecond = 0L,
                        waitingForNetwork = false,
                        error = null,
                    )
                } else {
                    it
                }
            }
        }
        persist()
    }

    /** Queues every paused or failed task and starts the queue again. */
    fun resumeAll() {
        timeoutPaused = false
        var changed = false
        _tasks.update { tasks ->
            tasks.map {
                if (it.status == DownloadStatus.CANCELED || it.status == DownloadStatus.ERROR) {
                    changed = true
                    it.copy(
                        status = DownloadStatus.QUEUED,
                        bytesPerSecond = 0L,
                        error = null,
                        waitingForNetwork = !networkMonitor.isOnline(),
                    )
                } else {
                    it
                }
            }
        }
        if (changed) persist()
        start()
    }

    fun cancel(id: String) {
        cancellations[id]?.cancel()
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id && (it.status in WORKING || it.isWaitingForNetwork())) {
                    it.copy(
                        status = DownloadStatus.CANCELED,
                        bytesPerSecond = 0L,
                        waitingForNetwork = false,
                        error = null,
                    )
                } else {
                    it
                }
            }
        }
        persist()
    }

    /**
     * Queues a paused or failed task again. Partial data is kept, so the
     * download continues from the bytes that are already on disk.
     */
    fun continueDownload(id: String) {
        timeoutPaused = false
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id && it.status in setOf(DownloadStatus.CANCELED, DownloadStatus.ERROR)) {
                    it.copy(
                        status = DownloadStatus.QUEUED,
                        bytesPerSecond = 0L,
                        error = null,
                        waitingForNetwork = !networkMonitor.isOnline(),
                    )
                } else {
                    it
                }
            }
        }
        persist()
        start()
    }

    /**
     * Restarts a task with a newly chosen quality: updates everything tied to
     * the stream, then deletes the old file and partial data before queueing
     * it again.
     */
    fun redownload(id: String, details: VideoDetails, quality: VideoQuality) {
        if (_tasks.value.none { it.id == id }) return
        timeoutPaused = false
        val container = MediaSelection.containerFor(quality.videoUrl)
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id) {
                    it.copy(
                        title = details.title,
                        uploader = details.uploader,
                        thumbnailUrl = details.thumbnailUrl,
                        uploadedAt = details.uploadedAt,
                        uploadDate = details.uploadDate,
                        qualityLabel = quality.label,
                        videoUrl = quality.videoUrl,
                        audioUrl = quality.audioUrl,
                        container = container,
                        itag = quality.itag,
                        audioTrackLabel = details.audioTracks
                            .firstOrNull { track -> track.url == quality.audioUrl }
                            ?.label,
                        urlsRefreshedAt = System.currentTimeMillis(),
                    )
                } else {
                    it
                }
            }
        }
        persist()
        redownload(id)
    }

    /**
     * Starts the task over from scratch: deletes the published file and any
     * partial download data, then queues it again.
     */
    fun redownload(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        timeoutPaused = false
        if (task.status == DownloadStatus.CANCELED || task.status == DownloadStatus.ERROR) {
            prepareRedownload(id)
            return
        }
        // Stop a running or queued task first so it cannot keep writing to the
        // files that are about to be deleted.
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id) {
                    it.copy(status = DownloadStatus.CANCELED, bytesPerSecond = 0L)
                } else {
                    it
                }
            }
        }
        cancellations[id]?.cancel()
        persist()
        scope.launch {
            while (runningTasks.contains(id)) delay(50)
            prepareRedownload(id)
        }
    }

    private fun prepareRedownload(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        deleteOutput(task)
        clearTempFiles(id)
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id) {
                    it.copy(
                        status = DownloadStatus.QUEUED,
                        progress = 0f,
                        bytesPerSecond = 0L,
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                        outputUri = null,
                        error = null,
                        waitingForNetwork = !networkMonitor.isOnline(),
                    )
                } else {
                    it
                }
            }
        }
        persist()
        start()
    }

    fun remove(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.status in WORKING) cancel(id)
        deleteOutput(task)
        _tasks.update { tasks -> tasks.filterNot { it.id == id } }
        persist()
        // Let the worker notice the cancellation before its files disappear.
        scope.launch {
            while (runningTasks.contains(id)) delay(50)
            clearTempFiles(id)
            releaseOfflineDataIfUnused(task.videoId)
        }
    }

    fun clearFinished() {
        val finished = _tasks.value.filter {
            it.status == DownloadStatus.COMPLETED ||
                it.status == DownloadStatus.CANCELED ||
                it.status == DownloadStatus.ERROR
        }
        _tasks.update { tasks ->
            tasks.filterNot {
                it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.CANCELED ||
                    it.status == DownloadStatus.ERROR
            }
        }
        finished.forEach { clearTempFiles(it.id) }
        persist()
        finished.map { it.videoId }.distinct().forEach(::releaseOfflineDataIfUnused)
    }

    /**
     * Offline metadata is pinned while any copy of the video is downloaded.
     * Removing the last copy only unpins it, so the user can still clear the
     * cache explicitly later.
     */
    private fun releaseOfflineDataIfUnused(videoId: String) {
        val content = contentRepository ?: return
        if (_tasks.value.any { it.videoId == videoId && it.status == DownloadStatus.COMPLETED }) {
            return
        }
        scope.launch { runCatching { content.releaseOfflineData(videoId) } }
    }

    fun start() {
        if (timeoutPaused) return
        if (_tasks.value.none { it.status in WORKING || it.isWaitingForNetwork() }) return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java),
            )
        }
        processQueue()
    }

    fun setMaxConcurrent(count: Int) {
        maxConcurrent = count.coerceIn(1, 6)
        processQueue()
    }

    /**
     * Called from [DownloadService.onTimeout]. The platform only allows
     * `dataSync` services to run for a limited time, so pause instead of
     * letting the system kill the process.
     */
    fun pauseForTimeout() {
        timeoutPaused = true
        cancellations.values.forEach { it.pause() }
    }

    fun processQueue() {
        if (timeoutPaused) return
        if (processing) return
        if (_tasks.value.none { it.status == DownloadStatus.QUEUED }) return
        if (!networkMonitor.isOnline()) {
            markQueuedWaiting()
            return
        }
        processing = true
        scope.launch {
            try {
                while (true) {
                    if (timeoutPaused) break
                    val online = networkMonitor.isOnline()
                    if (online) {
                        val active = _tasks.value.count { it.status in ACTIVE }
                        val slots = (maxConcurrent - active).coerceAtLeast(0)
                        if (slots > 0) {
                            _tasks.value
                                .filter { it.status == DownloadStatus.QUEUED }
                                .take(slots)
                                .forEach { task ->
                                    update(task.id) {
                                        if (it.status == DownloadStatus.QUEUED) {
                                            it.copy(
                                                status = DownloadStatus.DOWNLOADING,
                                                bytesPerSecond = 0L,
                                                waitingForNetwork = false,
                                            )
                                        } else {
                                            it
                                        }
                                    }
                                    // Only start when the task was still queued;
                                    // a pause may have won the race above.
                                    val started = _tasks.value.firstOrNull { it.id == task.id }
                                    if (started?.status == DownloadStatus.DOWNLOADING) {
                                        launch { runTask(started) }
                                    }
                                }
                        }
                    }
                    val hasWork = _tasks.value.any { it.status in WORKING }
                    if (!hasWork) break
                    if (!online && _tasks.value.none { it.status in ACTIVE }) break
                    delay(300)
                }
            } finally {
                processing = false
                // A task may have been queued while the loop was exiting.
                if (_tasks.value.any { it.status == DownloadStatus.QUEUED } &&
                    networkMonitor.isOnline()
                ) {
                    processQueue()
                }
            }
        }
    }

    private suspend fun loadSavedTasks() {
        try {
            val saved = runCatching { store.load() }.getOrDefault(emptyList())
            cleanupOrphanFiles(saved)
            // A completed task's media is already in MediaStore; its temporary
            // files are leftovers from a process death right after publishing.
            saved.filter { it.status == DownloadStatus.COMPLETED }
                .forEach { clearTempFiles(it.id) }
            val restored = saved.map(::restoreTask).map { hydrateUploadTime(it) }
            _tasks.update { current ->
                val currentIds = current.mapTo(HashSet()) { it.id }
                current + restored.filter { it.id !in currentIds }
            }
            contentRepository?.let { content ->
                restored
                    .filter { it.status == DownloadStatus.COMPLETED }
                    .map { it.videoId }
                    .distinct()
                    .forEach { videoId ->
                        scope.launch {
                            runCatching { content.pinExistingOfflineData(videoId) }
                        }
                    }
            }
            _ready.value = true
            persist()
            if (_tasks.value.any { it.status == DownloadStatus.QUEUED }) {
                start()
            }
        } finally {
            // Never leave the foreground service waiting for a load that will
            // not complete.
            _ready.value = true
        }
    }

    /**
     * Tasks saved by older versions did not include the publish time. Fill it
     * from the cached video metadata or the local database row when possible,
     * so downloaded videos still show their date offline.
     */
    private suspend fun hydrateUploadTime(task: DownloadTask): DownloadTask {
        if (task.uploadedAt != null && !task.uploadDate.isNullOrBlank()) return task
        val content = contentRepository ?: return task
        val time = runCatching { content.localUploadTime(task.videoId) }.getOrNull() ?: return task
        val uploadedAt = task.uploadedAt ?: time.uploadedAt
        val uploadDate = task.uploadDate?.takeIf { it.isNotBlank() } ?: time.uploadDate
        if (uploadedAt == task.uploadedAt && uploadDate == task.uploadDate) return task
        return task.copy(uploadedAt = uploadedAt, uploadDate = uploadDate)
    }

    /**
     * Repairs tasks that were interrupted by a process death: their status is
     * reset to queued and the progress is taken from the part files that the
     * downloader left behind, so a restart continues instead of starting over.
     */
    private fun restoreTask(task: DownloadTask): DownloadTask {
        // A transport error is retried automatically once a network is back.
        if (task.status == DownloadStatus.ERROR && task.waitingForNetwork) {
            return if (networkMonitor.isOnline()) {
                task.copy(status = DownloadStatus.QUEUED, waitingForNetwork = false, error = null)
            } else {
                task
            }
        }
        // Publishing succeeded right before the process died. The MediaStore
        // entry is already valid, so do not download or publish it again.
        if (task.status == DownloadStatus.SAVING && task.outputUri != null) {
            return task.copy(
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                bytesPerSecond = 0L,
                error = null,
                waitingForNetwork = false,
            )
        }
        if (task.status !in INTERRUPTED) {
            return if (task.status == DownloadStatus.QUEUED) {
                task.copy(waitingForNetwork = !networkMonitor.isOnline())
            } else {
                task
            }
        }
        val video = downloader.inspect(videoFile(task))
        val audio = if (task.audioUrl != null) {
            downloader.inspect(audioFile(task))
        } else {
            DownloadProgress(0, 0)
        }
        val total = video.total + audio.total
        val videoFraction = if (video.total > 0) {
            video.downloaded.toFloat() / video.total.toFloat()
        } else {
            0f
        }
        val audioFraction = if (audio.total > 0) {
            audio.downloaded.toFloat() / audio.total.toFloat()
        } else {
            0f
        }
        val progress = if (video.total > 0 && (task.audioUrl == null || audio.total > 0)) {
            (((video.downloaded + audio.downloaded).toFloat() / total.toFloat()) * 0.9f)
                .coerceIn(0f, 0.9f)
        } else if (task.audioUrl != null) {
            (videoFraction * 0.45f + audioFraction * 0.45f).coerceIn(0f, 0.9f)
        } else {
            (videoFraction * 0.9f).coerceIn(0f, 0.9f)
        }
        return task.copy(
            status = DownloadStatus.QUEUED,
            progress = progress,
            bytesPerSecond = 0L,
            bytesDownloaded = video.downloaded + audio.downloaded,
            totalBytes = total,
            waitingForNetwork = !networkMonitor.isOnline(),
        )
    }

    private suspend fun runTask(task: DownloadTask) {
        runningTasks.add(task.id)
        val cancellation = DownloadCancellation()
        cancellations[task.id] = cancellation
        try {
            runTaskInternal(task, cancellation)
        } finally {
            cancellations.remove(task.id)
            runningTasks.remove(task.id)
        }
    }

    private suspend fun runTaskInternal(snapshot: DownloadTask, cancellation: DownloadCancellation) {
        if (cancellation.isCanceled || taskCanceled(snapshot.id)) return
        if (_tasks.value.none { it.id == snapshot.id }) return

        var task = snapshot
        var completed = false
        try {
            // Signed stream URLs expire. Refresh them before resuming an old
            // task instead of failing with HTTP 403.
            if (shouldRefreshUrls(task)) {
                refreshUrls(task)?.let { refreshed ->
                    task = refreshed
                    applyRefreshedUrls(refreshed)
                }
            }
            cancellation.check()

            try {
                runPipeline(task, cancellation)
                completed = true
            } catch (http: DownloadHttpException) {
                if (http.code != 403 && http.code != 410) throw http
                val refreshed = refreshUrls(task) ?: throw http
                task = refreshed
                applyRefreshedUrls(refreshed)
                runPipeline(task, cancellation)
                completed = true
            }
        } catch (canceled: CancellationException) {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.CANCELED,
                    bytesPerSecond = 0L,
                    waitingForNetwork = false,
                )
            }
        } catch (network: NetworkUnavailableException) {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.QUEUED,
                    bytesPerSecond = 0L,
                    error = null,
                    waitingForNetwork = true,
                )
            }
            scheduleNetworkRecheck()
        } catch (paused: DownloadPausedException) {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.ERROR,
                    bytesPerSecond = 0L,
                    error = context.getString(R.string.download_system_paused),
                    waitingForNetwork = false,
                )
            }
        } catch (error: Exception) {
            // Transport failures often mean the connection changed under us.
            // Keep such tasks eligible for an automatic retry when the next
            // network becomes available instead of stopping for good.
            val networkFailure = error is DownloadTransportException
            update(task.id) {
                it.copy(
                    status = DownloadStatus.ERROR,
                    bytesPerSecond = 0L,
                    error = error.message ?: error.javaClass.simpleName,
                    waitingForNetwork = networkFailure,
                )
            }
        } finally {
            if (completed || _tasks.value.none { it.id == task.id }) {
                clearTempFiles(task.id)
            } else {
                // Keep partial streams and their part files after a pause or a
                // failure so a retry can continue with range requests. The
                // merged intermediate file is never reusable.
                runCatching {
                    File(tempDir, "${task.id}-merged.${extensionFor(task)}").delete()
                }
            }
            persist()
            if (_tasks.value.none { it.status in WORKING || it.isWaitingForNetwork() }) {
                runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
            }
        }
    }

    private suspend fun runPipeline(task: DownloadTask, cancellation: DownloadCancellation) {        cancellation.check()
        val extension = extensionFor(task)
        val videoFile = videoFile(task)
        val audioFile = audioFile(task)
        val outputFile = File(tempDir, "${task.id}-merged.$extension")

        var videoDownloaded = 0L
        var videoTotal = 0L
        var audioDownloaded = 0L
        var audioTotal = 0L
        var lastSampleBytes = 0L
        var lastSampleTime = 0L
        var smoothedRate = 0.0

        fun report() {
            val downloaded = videoDownloaded + audioDownloaded
            val total = videoTotal + audioTotal
            val now = System.currentTimeMillis()
            if (lastSampleTime > 0L) {
                val elapsed = now - lastSampleTime
                if (elapsed >= 300L) {
                    val instant = (downloaded - lastSampleBytes) * 1000.0 / elapsed
                    smoothedRate = if (smoothedRate <= 0.0) {
                        instant
                    } else {
                        smoothedRate * 0.7 + instant * 0.3
                    }
                    lastSampleBytes = downloaded
                    lastSampleTime = now
                }
            } else {
                lastSampleBytes = downloaded
                lastSampleTime = now
            }
            val videoFraction = if (videoTotal > 0) {
                videoDownloaded.toFloat() / videoTotal.toFloat()
            } else {
                0f
            }
            val audioFraction = if (audioTotal > 0) {
                audioDownloaded.toFloat() / audioTotal.toFloat()
            } else {
                0f
            }
            val progress = if (videoTotal > 0 && (task.audioUrl == null || audioTotal > 0)) {
                // Both sizes are known: weigh the streams by their real bytes.
                ((videoDownloaded + audioDownloaded).toFloat() / total.toFloat()) * 0.9f
            } else if (task.audioUrl != null) {
                0.45f * videoFraction + 0.45f * audioFraction
            } else {
                0.9f * videoFraction
            }
            update(task.id) {
                it.copy(
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    progress = progress.coerceIn(0f, 0.9f),
                    bytesPerSecond = smoothedRate.toLong().coerceAtLeast(0L),
                    waitingForNetwork = false,
                )
            }
        }

        val initialVideo = downloader.inspect(videoFile)
        videoDownloaded = initialVideo.downloaded
        videoTotal = initialVideo.total
        if (task.audioUrl != null) {
            val initialAudio = downloader.inspect(audioFile)
            audioDownloaded = initialAudio.downloaded
            audioTotal = initialAudio.total
        }

        update(task.id) {
            it.copy(
                status = DownloadStatus.DOWNLOADING,
                bytesPerSecond = 0L,
                bytesDownloaded = videoDownloaded + audioDownloaded,
                totalBytes = videoTotal + audioTotal,
                waitingForNetwork = false,
                error = null,
            )
        }
        report()

        downloadStream(task.videoUrl, videoFile, cancellation) { downloaded, total ->
            videoDownloaded = downloaded
            videoTotal = total
            report()
        }

        if (task.audioUrl != null) {
            downloadStream(task.audioUrl, audioFile, cancellation) { downloaded, total ->
                audioDownloaded = downloaded
                audioTotal = total
                report()
            }
        }

        cancellation.check()
        val source = if (task.audioUrl != null) {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.MUXING,
                    progress = 0.92f,
                    bytesPerSecond = 0L,
                )
            }
            mux(videoFile, audioFile, outputFile, task.container)
            // The streams are no longer needed once the merged file exists.
            // Deleting them now keeps the peak disk use at about two copies
            // (merged file plus the MediaStore copy) instead of three.
            runCatching { videoFile.delete() }
            runCatching { audioFile.delete() }
            outputFile
        } else {
            videoFile
        }

        cancellation.check()
        update(task.id) {
            it.copy(status = DownloadStatus.SAVING, progress = 0.96f, bytesPerSecond = 0L)
        }
        val finalSize = source.length()
        val uri = publish(source, task, extension)
        update(task.id) { it.copy(outputUri = uri.toString()) }
        persistNow()
        update(task.id) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                bytesPerSecond = 0L,
                bytesDownloaded = finalSize,
                totalBytes = finalSize,
                outputUri = uri.toString(),
                error = null,
                waitingForNetwork = false,
            )
        }
        // A finished download is the best moment to store comments and other
        // related data for offline playback, even if the first prefetch at
        // enqueue time hit a rate limit.
        contentRepository?.let { content ->
            scope.launch { runCatching { content.ensureOfflineData(task.videoId) } }
        }
    }

    private suspend fun downloadStream(
        url: String,
        target: File,
        cancellation: DownloadCancellation,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ) {
        try {
            downloader.download(
                url = url,
                target = target,
                cancellation = cancellation,
                isOnline = networkMonitor::isOnline,
                onProgress = onProgress,
                onTotalKnown = { total -> ensureStorage(target, total) },
            )
        } catch (http: DownloadHttpException) {
            throw http
        } catch (network: NetworkUnavailableException) {
            throw network
        } catch (error: IOException) {
            // Wrap transfer errors so the retry policy can distinguish them
            // from muxing or MediaStore failures, which are not network related.
            throw DownloadTransportException(error.message, error)
        }
    }

    /**
     * The pipeline needs room for the finished stream, the merged file and the
     * MediaStore copy, so require roughly twice the remaining bytes plus a
     * small reserve. Existing part files already count towards the total.
     */
    private fun ensureStorage(target: File, total: Long) {
        if (total <= 0L) return
        val existing = downloader.inspect(target).downloaded
        val needed = (total * 2L - existing).coerceAtLeast(0L)
        val stat = runCatching { StatFs(tempDir.absolutePath) }.getOrNull() ?: return
        val required = needed + STORAGE_RESERVE_BYTES
        if (stat.availableBytes < required) {
            throw InsufficientStorageException(
                context.getString(
                    R.string.download_not_enough_space,
                    Formatter.formatShortFileSize(context, required),
                ),
            )
        }
    }

    private fun mux(video: File, audio: File, output: File, container: String) {
        val videoExtractor = MediaExtractor().apply { setDataSource(video.absolutePath) }
        val audioExtractor = MediaExtractor().apply { setDataSource(audio.absolutePath) }
        var muxer: TrackMuxer? = null
        try {
            val videoTrack = findTrack(videoExtractor, "video/")
                ?: error("No video track in downloaded file")
            val audioTrack = findTrack(audioExtractor, "audio/")
                ?: error("No audio track in downloaded file")

            muxer = if (container == "webm") {
                FrameworkTrackMuxer(
                    output.absolutePath,
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM,
                )
            } else {
                Media3Mp4Muxer(output.absolutePath)
            }
            val videoOut = muxer.addTrack(videoExtractor.getTrackFormat(videoTrack))
            val audioOut = muxer.addTrack(audioExtractor.getTrackFormat(audioTrack))
            muxer.start()
            copyTrack(videoExtractor, videoTrack, muxer, videoOut)
            copyTrack(audioExtractor, audioTrack, muxer, audioOut)
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int? {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith(prefix) == true) return index
        }
        return null
    }

    private fun copyTrack(
        extractor: MediaExtractor,
        track: Int,
        muxer: TrackMuxer,
        outputTrack: Int,
    ) {
        extractor.selectTrack(track)
        var buffer = ByteBuffer.allocateDirect(SAMPLE_BUFFER_BYTES)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val sampleSize = extractor.sampleSize
            if (sampleSize < 0) break
            val needed = sampleSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            if (needed > buffer.capacity()) {
                // 4K key frames can exceed 1 MiB; a truncated sample would
                // corrupt the merged file.
                buffer = ByteBuffer.allocateDirect(needed)
            }
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            if (size == 0) {
                if (!extractor.advance()) break
                continue
            }
            buffer.position(0)
            buffer.limit(size)
            info.offset = 0
            info.size = size
            info.presentationTimeUs = extractor.sampleTime
            info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            muxer.writeSampleData(outputTrack, buffer, info)
            if (!extractor.advance()) break
        }
    }

    private fun publish(source: File, task: DownloadTask, extension: String): Uri {
        val resolver = context.contentResolver
        val mime = if (extension == "webm") "video/webm" else "video/mp4"
        val displayName = sanitize(task.title) + "." + extension
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, mime)
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/MyTube",
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create media entry")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output, 128 * 1024) }
            } ?: error("Could not open media output")
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }

    private suspend fun handleNetworkAvailable() {
        if (timeoutPaused || !networkMonitor.isOnline()) return
        // Wake tasks that were waiting for the network, and give downloads that
        // failed with a transport error another chance on the new connection.
        var changed = false
        _tasks.update { tasks ->
            tasks.map {
                when {
                    it.status == DownloadStatus.ERROR && it.waitingForNetwork -> {
                        changed = true
                        it.copy(
                            status = DownloadStatus.QUEUED,
                            bytesPerSecond = 0L,
                            waitingForNetwork = false,
                            error = null,
                        )
                    }

                    it.waitingForNetwork -> {
                        changed = true
                        it.copy(waitingForNetwork = false)
                    }

                    else -> it
                }
            }
        }
        if (changed) persist()
        if (_tasks.value.any { it.status == DownloadStatus.QUEUED }) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, DownloadService::class.java),
                )
            }
            processQueue()
        }
    }

    private fun handleNetworkLost() {
        // Unblock reads immediately instead of waiting for a socket timeout.
        // This also makes a Wi-Fi to mobile handover resume quickly on the new
        // network; the retry loop checks the live connectivity state.
        cancellations.values.forEach { it.abortCalls() }
        if (networkMonitor.isOnline()) return
        if (_tasks.value.any { it.status == DownloadStatus.DOWNLOADING }) {
            _tasks.update { tasks ->
                tasks.map {
                    if (it.status == DownloadStatus.DOWNLOADING) {
                        it.copy(bytesPerSecond = 0L)
                    } else {
                        it
                    }
                }
            }
        }
    }

    /**
     * Connectivity callbacks can be missed while the app is in the background.
     * If that happens, check again shortly instead of staying paused forever.
     */
    private fun scheduleNetworkRecheck() {
        scope.launch {
            delay(20_000)
            if (networkMonitor.isOnline() && _tasks.value.any { it.status == DownloadStatus.QUEUED }) {
                handleNetworkAvailable()
            }
        }
    }

    private fun markQueuedWaiting() {
        if (_tasks.value.none { it.status == DownloadStatus.QUEUED && !it.waitingForNetwork }) return
        _tasks.update { tasks ->
            tasks.map {
                if (it.status == DownloadStatus.QUEUED) it.copy(waitingForNetwork = true) else it
            }
        }
        persist()
    }

    private fun shouldRefreshUrls(task: DownloadTask): Boolean {
        if (contentRepository == null) return false
        val expiry = YouTubeUrl.mediaUrlExpiry(task.videoUrl)
            ?: YouTubeUrl.mediaUrlExpiry(task.audioUrl)
        if (expiry != null) {
            return System.currentTimeMillis() >= expiry - URL_REFRESH_MARGIN_MS
        }
        val fetchedAt = task.urlsRefreshedAt ?: task.createdAt
        return System.currentTimeMillis() - fetchedAt > URL_REFRESH_INTERVAL_MS
    }

    private suspend fun refreshUrls(task: DownloadTask): DownloadTask? {
        val content = contentRepository ?: return null
        val details = runCatching { content.video(task.videoId) }.getOrNull() ?: return null
        val videoOnly = task.audioUrl != null
        val candidates = details.qualities.filter { it.isVideoOnly == videoOnly }
        val quality = candidates.firstOrNull { task.itag != 0 && it.itag == task.itag }
            ?: candidates.firstOrNull { it.label == task.qualityLabel }
            ?: return null
        val audioUrl = if (task.audioUrl != null) {
            val label = task.audioTrackLabel
            if (label != null) {
                details.audioTracks.firstOrNull { it.label == label }?.url ?: return null
            } else {
                quality.audioUrl
                    ?: details.audioTracks.firstOrNull()?.url
                    ?: return null
            }
        } else {
            null
        }
        return task.copy(
            videoUrl = quality.videoUrl,
            audioUrl = audioUrl,
            qualityLabel = quality.label,
            itag = quality.itag,
            uploadedAt = details.uploadedAt ?: task.uploadedAt,
            uploadDate = details.uploadDate ?: task.uploadDate,
            urlsRefreshedAt = System.currentTimeMillis(),
        )
    }

    private fun applyRefreshedUrls(task: DownloadTask) {
        update(task.id) {
            it.copy(
                videoUrl = task.videoUrl,
                audioUrl = task.audioUrl,
                qualityLabel = task.qualityLabel,
                itag = task.itag,
                audioTrackLabel = task.audioTrackLabel,
                uploadedAt = task.uploadedAt,
                uploadDate = task.uploadDate,
                urlsRefreshedAt = task.urlsRefreshedAt,
            )
        }
        persist()
    }

    private fun cleanupOrphanFiles(tasks: List<DownloadTask>) {
        if (!tempDir.isDirectory) return
        val prefixes = (tasks.map { it.id } + _tasks.value.map { it.id }).map { "$it-" }
        tempDir.listFiles()?.forEach { file ->
            if (prefixes.none { file.name.startsWith(it) }) {
                runCatching { file.deleteRecursively() }
            }
        }
    }

    private fun taskCanceled(taskId: String): Boolean =
        _tasks.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED

    private fun update(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { tasks ->
            tasks.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun persist() {
        scope.launch {
            persistMutex.withLock {
                runCatching { store.save(_tasks.value) }
            }
        }
    }

    private suspend fun persistNow() {
        persistMutex.withLock {
            runCatching { store.save(_tasks.value) }
        }
    }

    private fun clearTempFiles(taskId: String) {
        if (!tempDir.isDirectory) return
        tempDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("$taskId-")) runCatching { file.deleteRecursively() }
        }
    }

    private fun deleteOutput(task: DownloadTask) {
        val uri = task.outputUri ?: return
        runCatching { context.contentResolver.delete(uri.toUri(), null, null) }
    }

    private fun videoFile(task: DownloadTask): File =
        File(tempDir, "${task.id}-video.${extensionFor(task)}")

    private fun audioFile(task: DownloadTask): File =
        File(tempDir, "${task.id}-audio.m4a")

    private fun extensionFor(task: DownloadTask): String =
        if (task.container == "webm") "webm" else "mp4"

    private fun buildId(videoId: String, quality: String): String {
        val crc = CRC32().apply { update("$videoId-$quality".toByteArray()) }
        return "$videoId-${crc.value}"
    }

    /** True for failed tasks that only need a network connection to retry. */
    private fun DownloadTask.isWaitingForNetwork(): Boolean =
        status == DownloadStatus.ERROR && waitingForNetwork

    private fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim()
        return cleaned.take(120).ifBlank { "video" }
    }

    companion object {
        private val ACTIVE = setOf(
            DownloadStatus.DOWNLOADING,
            DownloadStatus.MUXING,
            DownloadStatus.SAVING,
        )
        private val WORKING = ACTIVE + DownloadStatus.QUEUED
        private val INTERRUPTED = ACTIVE
        private const val URL_REFRESH_INTERVAL_MS = 30 * 60 * 1000L
        private const val URL_REFRESH_MARGIN_MS = 10 * 60 * 1000L
        private const val SAMPLE_BUFFER_BYTES = 1 shl 20
        private const val STORAGE_RESERVE_BYTES = 256L * 1024 * 1024
    }
}
