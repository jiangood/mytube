package com.jiangood.mytube.data.download

import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.util.parseContentRange
import com.jiangood.mytube.util.parseRetryAfterMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/** Bytes downloaded so far and the total size when it is known. */
internal data class DownloadProgress(
    val downloaded: Long,
    val total: Long,
)

/** A single byte range of the remote file. */
@Serializable
internal data class RangePart(
    val start: Long,
    val length: Long,
)

@Serializable
internal data class RangeMeta(
    val version: Int = 1,
    val total: Long,
    val etag: String? = null,
    val lastModified: String? = null,
    val parts: List<RangePart> = emptyList(),
    val completed: Boolean = false,
)

/** The server answered a range request with the complete body. */
internal class RangeUnsupportedException(message: String) : Exception(message)

/** The remote file changed while it was being downloaded. */
private class RestartDownloadException(message: String) : IOException(message)

/** A transport error, used to pause a download until connectivity returns. */
internal class NetworkUnavailableException(message: String) : IOException(message)

/** The system asked the foreground service to stop, so the transfer pauses. */
internal class DownloadPausedException : Exception("Download paused by the system")

/** A non-successful HTTP response, with enough detail to decide on a retry. */
internal class DownloadHttpException(
    val code: Int,
    message: String,
    val retryAfterMs: Long? = null,
) : IOException(message) {
    val retryable: Boolean
        get() = code == 408 || code == 429 || code in 500..599
}

/**
 * Serializes progress updates coming from the parallel range workers so the
 * UI sees at most a few state changes per second.
 */
private class ProgressReporter(
    private val total: Long,
    initial: Long,
    private val onProgress: (Long, Long) -> Unit,
) {
    private val downloaded = AtomicLong(initial)
    private val lock = Any()
    private var lastEmit = 0L

    fun add(bytes: Long) {
        downloaded.addAndGet(bytes)
        emit(force = false)
    }

    fun emit(force: Boolean) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmit < 250) return
            lastEmit = now
            onProgress(downloaded.get(), total)
        }
    }
}

/**
 * Tracks in-flight HTTP calls so a paused download stops immediately instead
 * of waiting for a socket timeout. [abortCalls] is used when the network goes
 * away, while [cancel] additionally marks the download as user-canceled.
 */
internal class DownloadCancellation {
    private val canceled = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val calls = ConcurrentHashMap.newKeySet<Call>()

    val isCanceled: Boolean
        get() = canceled.get()

    fun check() {
        if (canceled.get()) throw CancellationException("Download canceled")
        if (paused.get()) throw DownloadPausedException()
    }

    fun register(call: Call) {
        calls.add(call)
        if (canceled.get() || paused.get()) call.cancel()
    }

    fun unregister(call: Call) {
        calls.remove(call)
    }

    fun cancel() {
        canceled.set(true)
        abortCalls()
    }

    /** Stops the transfer but keeps the partial data for a later resume. */
    fun pause() {
        paused.set(true)
        abortCalls()
    }

    /** Cancels sockets without marking the download as canceled. */
    fun abortCalls() {
        calls.toList().forEach { runCatching { it.cancel() } }
    }
}

/**
 * A resumable HTTP downloader.
 *
 * Large files are fetched over several connections, each writing one byte
 * range into its own part file. Part lengths are the resume state, so a
 * partially downloaded file can continue after a pause, a lost connection or
 * an app restart without any extra bookkeeping. Completed parts are merged
 * into [target] and a small sidecar file remembers the remote size and the
 * validators needed for `If-Range`.
 *
 * Servers that ignore range requests automatically fall back to a single
 * streaming connection. Content that changed between attempts fails the
 * `If-Range` check and is downloaded again from the start instead of mixing
 * bytes from two different files.
 */
internal class RangeDownloader(
    private val client: OkHttpClient,
    private val userAgent: String = MyTubeDownloader.USER_AGENT,
    private val maxConnections: Int = DEFAULT_CONNECTIONS,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun inspect(target: File): DownloadProgress {
        val meta = readMeta(target)
        val directory = partsDir(target)
        val partBytes = if (directory.isDirectory) {
            directory.listFiles()
                ?.filter { it.isFile && it.name.startsWith(PART_PREFIX) }
                ?.sumOf { it.length() }
                ?: 0L
        } else {
            0L
        }
        val directBytes = if (target.isFile) target.length() else 0L
        val downloaded = maxOf(partBytes, directBytes)
        val total = meta?.total?.takeIf { it > 0 } ?: 0L
        return DownloadProgress(
            downloaded = if (total > 0) downloaded.coerceAtMost(total) else downloaded,
            total = total,
        )
    }

    /** Removes part files and metadata for [target], but not [target] itself. */
    fun clear(target: File) {
        runCatching { partsDir(target).deleteRecursively() }
        runCatching { metaFile(target).delete() }
        runCatching { mergeFile(target).delete() }
    }

    suspend fun download(
        url: String,
        target: File,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        onTotalKnown: ((total: Long) -> Unit)? = null,
    ): Long = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        try {
            run(url, target, cancellation, isOnline, onProgress, onTotalKnown)
        } catch (restart: RestartDownloadException) {
            // The bytes on disk belong to a different version of the file.
            clear(target)
            runCatching { target.delete() }
            run(url, target, cancellation, isOnline, onProgress, onTotalKnown)
        } catch (unsupported: RangeUnsupportedException) {
            clear(target)
            runCatching { target.delete() }
            singleStream(url, target, cancellation, isOnline, onProgress, onTotalKnown)
        }
    }

    private suspend fun run(
        url: String,
        target: File,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        onTotalKnown: ((total: Long) -> Unit)?,
    ): Long {
        var meta = readMeta(target)

        if (meta != null && meta.completed) {
            if (target.isFile && target.length() == meta.total) {
                onProgress(meta.total, meta.total)
                return meta.total
            }
            clear(target)
            meta = null
        }

        if (meta != null && !meta.completed && target.isFile && target.length() == meta.total) {
            // The merge finished but the completed marker was lost.
            writeMeta(target, meta.copy(completed = true))
            runCatching { partsDir(target).deleteRecursively() }
            onProgress(meta.total, meta.total)
            return meta.total
        }

        meta?.let { onTotalKnown?.invoke(it.total) }

        if (meta == null || meta.parts.isEmpty()) {
            val legacyLength = if (target.isFile) target.length() else 0L
            val probe = probeWithRetry(url, cancellation, isOnline)
            if (probe.total > 0) onTotalKnown?.invoke(probe.total)
            if (!probe.supportsRanges || probe.total <= 0) {
                clear(target)
                runCatching { target.delete() }
                return singleStream(
                    url,
                    target,
                    cancellation,
                    isOnline,
                    onProgress,
                    onTotalKnown,
                )
            }

            var resumeFrom = legacyLength
            if (resumeFrom > probe.total) {
                runCatching { target.delete() }
                resumeFrom = 0
            }
            if (resumeFrom > 0 && resumeFrom == probe.total) {
                clear(target)
                writeMeta(
                    target,
                    RangeMeta(
                        total = probe.total,
                        etag = probe.etag,
                        lastModified = probe.lastModified,
                        completed = true,
                    ),
                )
                onProgress(probe.total, probe.total)
                return probe.total
            }

            val directory = partsDir(target)
            runCatching { directory.deleteRecursively() }
            directory.mkdirs()
            if (resumeFrom > 0) {
                // Adopt a partial file from an older app version as part 0.
                val part0 = partFile(directory, 0)
                if (!target.renameTo(part0)) {
                    target.copyTo(part0, overwrite = true)
                    runCatching { target.delete() }
                }
            }
            meta = RangeMeta(
                total = probe.total,
                etag = probe.etag,
                lastModified = probe.lastModified,
                parts = planParts(probe.total, resumeFrom, maxConnections),
            )
            writeMeta(target, meta)
        }

        val plan = meta
        val directory = partsDir(target).apply { mkdirs() }
        runCatching { mergeFile(target).delete() }

        // Remove leftovers from an older plan and truncate parts that were
        // written past their expected end.
        val expectedNames = plan.parts.indices.map { "$PART_PREFIX$it" }.toSet()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in expectedNames) {
                runCatching { file.delete() }
            }
        }
        plan.parts.forEachIndexed { index, part ->
            val file = partFile(directory, index)
            if (file.isFile && file.length() > part.length) {
                RandomAccessFile(file, "rw").use { it.setLength(part.length) }
            }
        }

        var initial = 0L
        plan.parts.forEachIndexed { index, part ->
            initial += min(partFile(directory, index).length(), part.length)
        }
        val reporter = ProgressReporter(plan.total, initial, onProgress)
        reporter.emit(force = true)

        coroutineScope {
            plan.parts.forEachIndexed { index, part ->
                launch {
                    downloadPart(
                        url = url,
                        target = target,
                        meta = plan,
                        index = index,
                        part = part,
                        reporter = reporter,
                        cancellation = cancellation,
                        isOnline = isOnline,
                    )
                }
            }
        }
        // A child coroutine's CancellationException only cancels that child,
        // so check the shared flag here before treating the parts as complete.
        cancellation.check()

        var mergedSize = 0L
        plan.parts.forEachIndexed { index, part ->
            val length = partFile(directory, index).length()
            if (length != part.length) {
                throw IOException("Incomplete download: $length of ${part.length} bytes")
            }
            mergedSize += length
        }
        if (mergedSize != plan.total) {
            throw IOException("Downloaded $mergedSize of ${plan.total} bytes")
        }

        merge(target, plan, cancellation)
        writeMeta(target, plan.copy(completed = true))
        runCatching { directory.deleteRecursively() }
        onProgress(plan.total, plan.total)
        return plan.total
    }

    private suspend fun downloadPart(
        url: String,
        target: File,
        meta: RangeMeta,
        index: Int,
        part: RangePart,
        reporter: ProgressReporter,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
    ) {
        val file = partFile(partsDir(target), index)
        var attempt = 0
        while (true) {
            cancellation.check()
            if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
            val done = min(file.length(), part.length)
            if (done >= part.length) return
            attempt++
            try {
                downloadPartOnce(
                    url = url,
                    meta = meta,
                    part = part,
                    file = file,
                    done = done,
                    reporter = reporter,
                    cancellation = cancellation,
                    isOnline = isOnline,
                )
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (network: NetworkUnavailableException) {
                throw network
            } catch (restart: RestartDownloadException) {
                throw restart
            } catch (error: IOException) {
                cancellation.check()
                if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
                if (error is DownloadHttpException && !error.retryable) throw error
                if (attempt >= MAX_ATTEMPTS) throw error
                delay(retryDelay(error, attempt))
                continue
            }
            if (file.length() >= part.length) return
            if (attempt >= MAX_ATTEMPTS) {
                throw IOException("Could not finish download range after $attempt attempts")
            }
            delay(backoff(attempt))
        }
    }

    private suspend fun downloadPartOnce(
        url: String,
        meta: RangeMeta,
        part: RangePart,
        file: File,
        done: Long,
        reporter: ProgressReporter,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
    ) {
        coroutineContext.ensureActive()
        val start = part.start + done
        val end = part.start + part.length - 1
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            // Byte offsets refer to the encoded body; transparent gzip would
            // make Range offsets and file sizes disagree.
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=$start-$end")
            .apply { ifRange(meta)?.let { header("If-Range", it) } }
            .build()
        val call = client.newCall(request)
        cancellation.register(call)
        try {
            call.execute().use { response ->
                if (response.code == 200) {
                    // Part 0 starting at byte 0 means the server does not
                    // honour ranges at all; anywhere else the file changed.
                    if (part.start == 0L && done == 0L) {
                        throw RangeUnsupportedException("Server ignored the range request")
                    }
                    throw RestartDownloadException("Remote content changed")
                }
                if (response.code == 416) {
                    val range = parseContentRange(response.header("Content-Range"))
                    if (range?.total != null && range.total == meta.total &&
                        done >= part.length
                    ) {
                        return
                    }
                    throw RestartDownloadException("Range request rejected")
                }
                if (!response.isSuccessful) {
                    throw DownloadHttpException(
                        response.code,
                        "HTTP ${response.code}",
                        parseRetryAfterMillis(response.header("Retry-After")),
                    )
                }
                val body = response.body ?: throw DownloadHttpException(200, "Empty response")
                if (response.code == 206) {
                    val range = parseContentRange(response.header("Content-Range"))
                        ?: throw RestartDownloadException("Missing Content-Range")
                    if (range.start != start) {
                        throw RestartDownloadException(
                            "Unexpected range start ${range.start} (wanted $start)",
                        )
                    }
                    if (range.total != null && range.total != meta.total) {
                        throw RestartDownloadException("Remote size changed")
                    }
                }

                var remaining = part.length - done
                var nextNetworkCheck = System.currentTimeMillis() + 1_000
                body.byteStream().use { input ->
                    FileOutputStream(file, true).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (remaining > 0) {
                            cancellation.check()
                            coroutineContext.ensureActive()
                            val now = System.currentTimeMillis()
                            if (now >= nextNetworkCheck) {
                                nextNetworkCheck = now + 1_000
                                if (!isOnline()) {
                                    throw NetworkUnavailableException("Waiting for network")
                                }
                            }
                            val toRead = min(buffer.size.toLong(), remaining).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            remaining -= read
                            reporter.add(read.toLong())
                        }
                        output.flush()
                        // Make the part length durable before it becomes the
                        // resume offset for the next attempt.
                        output.fd.sync()
                    }
                }
                if (remaining > 0) {
                    throw IOException("Connection closed with $remaining bytes left")
                }
            }
        } finally {
            cancellation.unregister(call)
        }
    }

    /**
     * Single-connection fallback for servers that do not support range
     * requests. Reuses the existing partial file when the server suddenly
     * starts honouring a `Range` header.
     */
    private suspend fun singleStream(
        url: String,
        target: File,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        onTotalKnown: ((total: Long) -> Unit)?,
    ): Long {
        var attempt = 0
        while (true) {
            cancellation.check()
            if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
            val existing = if (target.isFile) target.length() else 0L
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept-Encoding", "identity")
                .apply { if (existing > 0) header("Range", "bytes=$existing-") }
                .build()
            val call = client.newCall(request)
            cancellation.register(call)
            try {
                call.execute().use { response ->
                    if (response.code == 416 && existing > 0) {
                        val total = parseContentRange(response.header("Content-Range"))?.total
                        if (total != null && total == existing) {
                            onProgress(existing, total)
                            return existing
                        }
                        attempt++
                        if (attempt >= MAX_ATTEMPTS) {
                            throw IOException("Range request rejected")
                        }
                        runCatching { target.delete() }
                        continue
                    }
                    if (!response.isSuccessful) {
                        throw DownloadHttpException(
                            response.code,
                            "HTTP ${response.code}",
                            parseRetryAfterMillis(response.header("Retry-After")),
                        )
                    }
                    val body = response.body ?: throw DownloadHttpException(200, "Empty response")
                    val resuming = response.code == 206 && existing > 0
                    val offset = if (resuming) existing else 0L
                    if (resuming) {
                        val range = parseContentRange(response.header("Content-Range"))
                        if (range?.start != offset) {
                            attempt++
                            if (attempt >= MAX_ATTEMPTS) {
                                throw IOException("Unexpected range response")
                            }
                            runCatching { target.delete() }
                            continue
                        }
                    }
                    val length = body.contentLength()
                    val total = parseContentRange(response.header("Content-Range"))?.total
                        ?: length.takeIf { it > 0 }?.plus(offset)
                        ?: 0L
                    if (total > 0) onTotalKnown?.invoke(total)
                    var downloaded = offset
                    var lastReport = 0L
                    var nextNetworkCheck = System.currentTimeMillis() + 1_000
                    onProgress(downloaded, total)
                    body.byteStream().use { input ->
                        FileOutputStream(target, resuming).use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                cancellation.check()
                                coroutineContext.ensureActive()
                                val now = System.currentTimeMillis()
                                if (now >= nextNetworkCheck) {
                                    nextNetworkCheck = now + 1_000
                                    if (!isOnline()) {
                                        throw NetworkUnavailableException("Waiting for network")
                                    }
                                }
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (now - lastReport > 250) {
                                    lastReport = now
                                    onProgress(downloaded, total)
                                }
                            }
                            output.flush()
                        }
                    }
                    if (total > 0 && downloaded < total) {
                        throw IOException("Incomplete download: $downloaded of $total bytes")
                    }
                    onProgress(downloaded, if (total > 0) total else downloaded)
                    return downloaded
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (network: NetworkUnavailableException) {
                throw network
            } catch (error: IOException) {
                cancellation.check()
                if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
                attempt++
                if (error is DownloadHttpException && !error.retryable) throw error
                if (attempt >= MAX_ATTEMPTS) throw error
                delay(retryDelay(error, attempt))
            } finally {
                cancellation.unregister(call)
            }
        }
    }

    private data class Probe(
        val total: Long,
        val etag: String?,
        val lastModified: String?,
        val supportsRanges: Boolean,
    )

    private suspend fun probeWithRetry(
        url: String,
        cancellation: DownloadCancellation,
        isOnline: () -> Boolean,
    ): Probe {
        var attempt = 0
        while (true) {
            cancellation.check()
            if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
            try {
                return probe(url, cancellation)
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: IOException) {
                cancellation.check()
                if (!isOnline()) throw NetworkUnavailableException("Waiting for network")
                attempt++
                if (error is DownloadHttpException && !error.retryable) throw error
                if (attempt >= MAX_ATTEMPTS) throw error
                delay(retryDelay(error, attempt))
            }
        }
    }

    private fun probe(url: String, cancellation: DownloadCancellation): Probe {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-0")
            .build()
        val call = client.newCall(request)
        cancellation.register(call)
        try {
            call.execute().use { response ->
                val etag = response.header("ETag")
                val lastModified = response.header("Last-Modified")
                when (response.code) {
                    206 -> {
                        val total = parseContentRange(response.header("Content-Range"))
                            ?.total
                            ?: 0L
                        return Probe(
                            total = total,
                            etag = etag,
                            lastModified = lastModified,
                            supportsRanges = total > 0,
                        )
                    }

                    416 -> {
                        val total = parseContentRange(response.header("Content-Range"))
                            ?.total
                            ?: 0L
                        return Probe(total, etag, lastModified, supportsRanges = total > 0)
                    }

                    200 -> {
                        val length = response.body?.contentLength() ?: 0L
                        return Probe(length, etag, lastModified, supportsRanges = false)
                    }

                    else -> throw DownloadHttpException(
                        response.code,
                        "HTTP ${response.code}",
                        parseRetryAfterMillis(response.header("Retry-After")),
                    )
                }
            }
        } finally {
            cancellation.unregister(call)
        }
    }

    private suspend fun merge(
        target: File,
        meta: RangeMeta,
        cancellation: DownloadCancellation,
    ) {
        val directory = partsDir(target)
        val merged = mergeFile(target)
        runCatching { merged.delete() }
        var copied = 0L
        try {
            merged.outputStream().use { output ->
                val buffer = ByteArray(MERGE_BUFFER)
                meta.parts.forEachIndexed { index, _ ->
                    val file = partFile(directory, index)
                    file.inputStream().use { input ->
                        while (true) {
                            cancellation.check()
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                        }
                    }
                    // Free each part as soon as it has been merged so a large
                    // video does not briefly need twice its size on disk.
                    runCatching { file.delete() }
                }
                output.flush()
                output.fd.sync()
            }
            if (copied != meta.total || merged.length() != meta.total) {
                throw IOException("Merged ${merged.length()} of ${meta.total} bytes")
            }
            runCatching { target.delete() }
            if (!merged.renameTo(target)) {
                merged.copyTo(target, overwrite = true)
                runCatching { merged.delete() }
            }
        } catch (error: Exception) {
            runCatching { merged.delete() }
            throw error
        }
    }

    private fun readMeta(target: File): RangeMeta? {
        val file = metaFile(target)
        if (!file.isFile) return null
        return runCatching {
            json.decodeFromString<RangeMeta>(file.readText())
        }.getOrNull()?.takeIf { it.version == 1 && it.total > 0 }
    }

    private fun writeMeta(target: File, meta: RangeMeta) {
        val file = metaFile(target)
        val temp = File(file.parentFile, "${file.name}.tmp")
        runCatching {
            temp.writeText(json.encodeToString(meta))
            if (!temp.renameTo(file)) {
                runCatching { file.delete() }
                temp.renameTo(file)
            }
        }
    }

    private fun ifRange(meta: RangeMeta): String? =
        meta.etag?.takeUnless { it.startsWith("W/", ignoreCase = true) }
            ?: meta.lastModified

    private fun partsDir(target: File): File =
        File(target.parentFile, "${target.name}.parts")

    private fun metaFile(target: File): File =
        File(target.parentFile, "${target.name}.meta.json")

    private fun mergeFile(target: File): File =
        File(target.parentFile, "${target.name}.merge")

    private fun partFile(directory: File, index: Int): File =
        File(directory, "$PART_PREFIX$index")

    private fun backoff(attempt: Int): Long =
        (500L shl (attempt - 1).coerceIn(0, 4)).coerceAtMost(8_000L)

    private fun retryDelay(error: IOException, attempt: Int): Long {
        val retryAfter = (error as? DownloadHttpException)?.retryAfterMs
        return retryAfter?.coerceIn(500L, MAX_RETRY_AFTER_MS) ?: backoff(attempt)
    }

    companion object {
        const val DEFAULT_CONNECTIONS = 4
        const val MAX_CONNECTIONS = 8
        private const val PART_PREFIX = "part-"
        private const val BUFFER_SIZE = 128 * 1024
        private const val MERGE_BUFFER = 256 * 1024
        private const val MAX_ATTEMPTS = 5
        private const val MAX_RETRY_AFTER_MS = 60_000L
        const val MIN_MULTI_CONNECTION_BYTES = 4L * 1024 * 1024
    }
}

/**
 * Splits [total] bytes into equally sized parts, keeping [resumeFrom] bytes
 * that are already on disk as the first part. The result is deterministic for
 * a given size and connection count, which is what makes the part files
 * self-describing enough to resume an interrupted download.
 */
internal fun planParts(
    total: Long,
    resumeFrom: Long,
    connections: Int,
): List<RangePart> {
    if (total <= 0) return emptyList()
    val prefix = resumeFrom.coerceIn(0, total)
    val parts = ArrayList<RangePart>()
    if (prefix > 0) parts += RangePart(0, prefix)
    val remaining = total - prefix
    if (remaining <= 0) return parts
    val desired = if (remaining < RangeDownloader.MIN_MULTI_CONNECTION_BYTES) {
        1
    } else {
        connections.coerceIn(1, RangeDownloader.MAX_CONNECTIONS)
    }
    val chunk = remaining / desired + if (remaining % desired == 0L) 0L else 1L
    var start = prefix
    while (start < total) {
        val length = min(chunk, total - start)
        parts += RangePart(start, length)
        start += length
    }
    return parts
}
