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
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.util.parseContentRangeTotal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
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
)

private val Context.downloadDataStore by preferencesDataStore(name = "mytube_downloads")

class DownloadStore(private val context: Context) {
    private val key = stringPreferencesKey("tasks")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun load(): List<DownloadTask> {
        val raw = context.downloadDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<DownloadTask>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun save(tasks: List<DownloadTask>) {
        context.downloadDataStore.edit { preferences ->
            preferences[key] = json.encodeToString(tasks)
        }
    }
}

class DownloadRepository(private val context: Context) {

    private val store = DownloadStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    @Volatile
    private var processing = false

    @Volatile
    private var maxConcurrent: Int = 3

    /** Ids of tasks whose worker coroutine is currently running. */
    private val runningTasks = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        scope.launch {
            val saved = store.load().map { task ->
                if (task.status in setOf(
                        DownloadStatus.DOWNLOADING,
                        DownloadStatus.MUXING,
                        DownloadStatus.SAVING,
                    )
                ) {
                    task.copy(
                        status = DownloadStatus.QUEUED,
                        progress = 0f,
                        bytesPerSecond = 0L,
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                    )
                } else {
                    task
                }
            }
            _tasks.value = saved
        }
    }

    fun enqueue(details: VideoDetails, quality: VideoQuality) {
        val task = DownloadTask(
            id = buildId(details.videoId, quality.label),
            videoId = details.videoId,
            title = details.title,
            uploader = details.uploader,
            thumbnailUrl = details.thumbnailUrl,
            qualityLabel = quality.label,
            videoUrl = quality.videoUrl,
            audioUrl = quality.audioUrl,
            container = if (quality.videoUrl.contains("webm", true)) "webm" else "mp4",
        )
        _tasks.update { current ->
            if (current.any { it.videoId == task.videoId && it.qualityLabel == task.qualityLabel && it.status == DownloadStatus.COMPLETED }) {
                current
            } else {
                listOf(task) + current.filterNot { it.id == task.id }
            }
        }
        persist()
        start()
    }

    fun resume() {
        if (_tasks.value.any { it.status == DownloadStatus.QUEUED }) {
            start()
        }
    }

    fun cancel(id: String) {
        _tasks.update { tasks ->
            tasks.map { if (it.id == id) it.copy(status = DownloadStatus.CANCELED) else it }
        }
        persist()
    }

    fun continueDownload(id: String) {
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id && it.status in setOf(DownloadStatus.CANCELED, DownloadStatus.ERROR)) {
                    it.copy(
                        status = DownloadStatus.QUEUED,
                        progress = 0f,
                        bytesPerSecond = 0L,
                        error = null,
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
        val container = if (quality.videoUrl.contains("webm", true)) "webm" else "mp4"
        _tasks.update { tasks ->
            tasks.map {
                if (it.id == id) {
                    it.copy(
                        title = details.title,
                        uploader = details.uploader,
                        thumbnailUrl = details.thumbnailUrl,
                        qualityLabel = quality.label,
                        videoUrl = quality.videoUrl,
                        audioUrl = quality.audioUrl,
                        container = container,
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
        val task = _tasks.value.firstOrNull { it.id == id }
        if (task != null && task.status in setOf(
                DownloadStatus.QUEUED,
                DownloadStatus.DOWNLOADING,
                DownloadStatus.MUXING,
                DownloadStatus.SAVING,
            )
        ) {
            cancel(id)
        }
        task?.let { deleteOutput(it) }
        _tasks.update { tasks -> tasks.filterNot { it.id == id } }
        clearTempFiles(id)
        persist()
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
    }

    fun start() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java),
            )
        }
        processQueue()
    }

    fun replaceAll(tasks: List<DownloadTask>) {
        _tasks.value = tasks
        persist()
        resume()
    }

    fun setMaxConcurrent(count: Int) {
        maxConcurrent = count.coerceIn(1, 6)
        processQueue()
    }

    fun processQueue() {
        if (processing) return
        if (_tasks.value.none { it.status == DownloadStatus.QUEUED }) return
        processing = true
        scope.launch {
            try {
                val activeStatuses = setOf(
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.MUXING,
                    DownloadStatus.SAVING,
                )
                while (true) {
                    val active = _tasks.value.count { it.status in activeStatuses }
                    val slots = (maxConcurrent - active).coerceAtLeast(0)
                    if (slots > 0) {
                        _tasks.value
                            .filter { it.status == DownloadStatus.QUEUED }
                            .take(slots)
                            .forEach { task ->
                                update(task.id) {
                                    it.copy(
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = 0f,
                                        bytesPerSecond = 0L,
                                    )
                                }
                                launch { runTask(task) }
                            }
                    }
                    val hasWork = _tasks.value.any {
                        it.status == DownloadStatus.QUEUED || it.status in activeStatuses
                    }
                    if (!hasWork) break
                    kotlinx.coroutines.delay(300)
                }
            } finally {
                processing = false
            }
        }
    }

    private suspend fun runTask(task: DownloadTask) {
        runningTasks.add(task.id)
        try {
            runTaskInternal(task)
        } finally {
            runningTasks.remove(task.id)
        }
    }

    private suspend fun runTaskInternal(task: DownloadTask) {
        val tempDir = File(context.cacheDir, "downloads").apply { mkdirs() }
        val extension = if (task.container == "webm") "webm" else "mp4"
        val videoFile = File(tempDir, "${task.id}-video.$extension")
        val audioFile = File(tempDir, "${task.id}-audio.m4a")
        val outputFile = File(tempDir, "${task.id}-merged.$extension")
        var videoTotal = 0L
        var videoDownloaded = if (videoFile.isFile) videoFile.length() else 0L
        var audioTotal = 0L
        var audioDownloaded = if (audioFile.isFile) audioFile.length() else 0L
        fun reportBytes() {
            val total = videoTotal + audioTotal
            val downloaded = videoDownloaded + audioDownloaded
            update(task.id) {
                it.copy(
                    bytesDownloaded = if (total > 0L) downloaded.coerceAtMost(total) else downloaded,
                    totalBytes = total,
                )
            }
        }
        var completed = false
        try {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING,
                    progress = 0f,
                    bytesPerSecond = 0L,
                    bytesDownloaded = videoDownloaded + audioDownloaded,
                    totalBytes = 0L,
                )
            }

            download(
                task.videoUrl,
                videoFile,
                task.id,
                0f,
                if (task.audioUrl != null) 0.45f else 0.9f,
            ) { downloaded, total ->
                videoDownloaded = downloaded
                videoTotal = total
                reportBytes()
            }
            if (task.audioUrl != null) {
                download(task.audioUrl, audioFile, task.id, 0.45f, 0.9f) { downloaded, total ->
                    audioDownloaded = downloaded
                    audioTotal = total
                    reportBytes()
                }
            }

            if (taskCanceled(task.id)) throw CancellationException("Canceled")
            val source = if (task.audioUrl != null) {
                update(task.id) {
                    it.copy(
                        status = DownloadStatus.MUXING,
                        progress = 0.92f,
                        bytesPerSecond = 0L,
                    )
                }
                mux(videoFile, audioFile, outputFile, task.container)
                outputFile
            } else {
                videoFile
            }

            if (taskCanceled(task.id)) throw CancellationException("Canceled")
            update(task.id) {
                it.copy(status = DownloadStatus.SAVING, progress = 0.96f, bytesPerSecond = 0L)
            }
            val finalSize = source.length()
            val uri = publish(source, task, extension)
            completed = true
            update(task.id) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesPerSecond = 0L,
                    bytesDownloaded = finalSize,
                    totalBytes = finalSize,
                    outputUri = uri.toString(),
                    error = null,
                )
            }
        } catch (canceled: CancellationException) {
            update(task.id) { it.copy(status = DownloadStatus.CANCELED, bytesPerSecond = 0L) }
        } catch (error: Exception) {
            update(task.id) {
                it.copy(
                    status = DownloadStatus.ERROR,
                    bytesPerSecond = 0L,
                    error = error.message ?: error.javaClass.simpleName,
                )
            }
        } finally {
            runCatching { outputFile.delete() }
            // Keep partial video/audio files after a cancel or error so that a
            // retry can continue with an HTTP range request instead of starting
            // over. They are removed once the task completes or is deleted.
            if (completed || _tasks.value.none { it.id == task.id }) {
                runCatching { videoFile.delete() }
                runCatching { audioFile.delete() }
            }
            persist()
            if (_tasks.value.none {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.MUXING ||
                        it.status == DownloadStatus.SAVING
                }
            ) {
                runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
            }
        }
    }

    private fun download(
        url: String,
        target: File,
        taskId: String,
        progressStart: Float,
        progressEnd: Float,
        onBytes: (downloaded: Long, total: Long) -> Unit,
    ) {
        // Try twice: the first attempt may resume, and the second starts over
        // without a range if the server reports the partial file as invalid.
        repeat(2) {
            val existing = if (target.isFile) target.length() else 0L
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", MyTubeDownloader.USER_AGENT)
            if (existing > 0) builder.header("Range", "bytes=$existing-")
            client.newCall(builder.build()).execute().use { response ->
                if (response.code == 416 && existing > 0) {
                    val knownTotal = parseContentRangeTotal(response.header("Content-Range"))
                    if (knownTotal != null && existing == knownTotal) {
                        // The partial file is already the full download.
                        onBytes(existing, knownTotal)
                        update(taskId) {
                            it.copy(progress = progressEnd, bytesPerSecond = 0L)
                        }
                        return
                    }
                    runCatching { target.delete() }
                    return@repeat
                }
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty response")
                val resuming = response.code == 206 && existing > 0
                val resumeOffset = if (resuming) existing else 0L
                val length = body.contentLength()
                val total = if (resuming) {
                    parseContentRangeTotal(response.header("Content-Range"))
                        ?: length.takeIf { it > 0 }?.plus(resumeOffset)
                        ?: 0L
                } else {
                    length.takeIf { it > 0 } ?: 0L
                }
                var downloaded = resumeOffset
                var sampleBytes = resumeOffset
                var sampleTime = System.currentTimeMillis()
                var smoothedRate = 0.0
                onBytes(downloaded, total)
                val initialFraction = if (total > 0) {
                    (resumeOffset.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                update(taskId) {
                    it.copy(
                        progress = progressStart + (progressEnd - progressStart) * initialFraction,
                        bytesPerSecond = 0L,
                    )
                }
                body.byteStream().use { input ->
                    FileOutputStream(target, resuming).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var lastUpdate = 0L
                        while (true) {
                            if (taskCanceled(taskId)) throw CancellationException("Canceled")
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 300) {
                                lastUpdate = now
                                val elapsed = now - sampleTime
                                if (elapsed > 0) {
                                    val instant = (downloaded - sampleBytes) * 1000.0 / elapsed
                                    smoothedRate = if (smoothedRate <= 0.0) {
                                        instant
                                    } else {
                                        smoothedRate * 0.7 + instant * 0.3
                                    }
                                    sampleBytes = downloaded
                                    sampleTime = now
                                }
                                val fraction = if (total > 0) {
                                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val progress = progressStart + (progressEnd - progressStart) * fraction
                                onBytes(downloaded, total)
                                update(taskId) {
                                    it.copy(progress = progress, bytesPerSecond = smoothedRate.toLong())
                                }
                            }
                        }
                    }
                }
                onBytes(downloaded, total)
                return
            }
        }
        error("Could not resume download")
    }

    private fun mux(video: File, audio: File, output: File, container: String) {
        val videoExtractor = MediaExtractor().apply { setDataSource(video.absolutePath) }
        val audioExtractor = MediaExtractor().apply { setDataSource(audio.absolutePath) }
        var muxer: MediaMuxer? = null
        try {
            val videoTrack = findTrack(videoExtractor, "video/")
                ?: error("No video track in downloaded file")
            val audioTrack = findTrack(audioExtractor, "audio/")
                ?: error("No audio track in downloaded file")

            val format = if (container == "webm") {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            muxer = MediaMuxer(output.absolutePath, format)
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
        muxer: MediaMuxer,
        outputTrack: Int,
    ) {
        extractor.selectTrack(track)
        val buffer = java.nio.ByteBuffer.allocateDirect(1 shl 20)
        val info = MediaCodec.BufferInfo()
        while (true) {
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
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
                source.inputStream().use { input -> input.copyTo(output) }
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

    private fun taskCanceled(taskId: String): Boolean =
        _tasks.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED

    private fun update(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { tasks ->
            tasks.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun persist() {
        val snapshot = _tasks.value
        scope.launch { runCatching { store.save(snapshot) } }
    }

    private fun clearTempFiles(taskId: String) {
        val dir = File(context.cacheDir, "downloads")
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith("$taskId-")) runCatching { file.delete() }
        }
    }

    private fun deleteOutput(task: DownloadTask) {
        val uri = task.outputUri ?: return
        runCatching { context.contentResolver.delete(Uri.parse(uri), null, null) }
    }

    private fun buildId(videoId: String, quality: String): String {
        val crc = CRC32().apply { update("$videoId-$quality".toByteArray()) }
        return "$videoId-${crc.value}"
    }

    private fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim()
        return cleaned.take(120).ifBlank { "video" }
    }
}
