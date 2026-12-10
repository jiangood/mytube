package com.jiangood.mytube

import com.jiangood.mytube.data.download.DownloadCancellation
import com.jiangood.mytube.data.download.RangeDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class RangeDownloaderTest {

    private val mb = 1024 * 1024

    @Test
    fun downloadsInParallelAndResumesLegacyPartial() = runBlocking {
        val content = content(10 * mb)
        RangeServer(content, supportsRanges = true).use { server ->
            val dir = Files.createTempDirectory("range-parallel").toFile()
            val target = File(dir, "video.mp4")
            // A partial file from the old single-connection downloader.
            FileOutputStream(target).use { it.write(content, 0, 3 * mb) }

            val result = RangeDownloader(OkHttpClient()).download(
                url = server.url(),
                target = target,
                cancellation = DownloadCancellation(),
                isOnline = { true },
                onProgress = { _, _ -> },
            )

            assertEquals(content.size.toLong(), result)
            assertArrayEquals(content, target.readBytes())
            assertFalse(File(dir, "video.mp4.parts").exists())
            // The completion marker is kept so a restart can tell that the
            // stream is already complete without re-probing the server.
            assertTrue(File(dir, "video.mp4.meta.json").isFile)
            assertTrue(server.maxActive.get() >= 2)
            // Only the probe may ask for the first byte; the downloaded prefix
            // must be reused instead of fetched again.
            assertTrue(
                server.requests.none {
                    it.start == 0L && it.range != "bytes=0-0"
                },
            )
        }
    }

    @Test
    fun fallsBackToSingleStreamWhenRangesAreIgnored() = runBlocking {
        val content = content(6 * mb)
        RangeServer(content, supportsRanges = false).use { server ->
            val dir = Files.createTempDirectory("range-fallback").toFile()
            val target = File(dir, "audio.m4a")

            val result = RangeDownloader(OkHttpClient()).download(
                url = server.url(),
                target = target,
                cancellation = DownloadCancellation(),
                isOnline = { true },
                onProgress = { _, _ -> },
            )

            assertEquals(content.size.toLong(), result)
            assertArrayEquals(content, target.readBytes())
        }
    }

    @Test
    fun resumesAfterCancellation() = runBlocking {
        val content = content(12 * mb)
        RangeServer(content, supportsRanges = true).use { server ->
            val dir = Files.createTempDirectory("range-resume").toFile()
            val target = File(dir, "video.mp4")
            val downloader = RangeDownloader(OkHttpClient())

            val firstCancellation = DownloadCancellation()
            // Pause once part data is on disk; the server streams in small
            // chunks so several part files are partially written.
            val stopper = Thread {
                val deadline = System.currentTimeMillis() + 5_000
                while (System.currentTimeMillis() < deadline &&
                    downloader.inspect(target).downloaded <= 0
                ) {
                    Thread.sleep(10)
                }
                firstCancellation.cancel()
            }.apply {
                isDaemon = true
                start()
            }
            try {
                downloader.download(
                    url = server.url(),
                    target = target,
                    cancellation = firstCancellation,
                    isOnline = { true },
                    onProgress = { _, _ -> },
                )
                fail("Download should have been canceled")
            } catch (_: CancellationException) {
                // Expected;
            } finally {
                stopper.interrupt()
            }

            val partial = downloader.inspect(target)
            assertTrue(partial.downloaded > 0)
            assertEquals(content.size.toLong(), partial.total)
            val requestsBeforeResume = server.requests.size

            val result = downloader.download(
                url = server.url(),
                target = target,
                cancellation = DownloadCancellation(),
                isOnline = { true },
                onProgress = { _, _ -> },
            )

            assertEquals(content.size.toLong(), result)
            assertArrayEquals(content, target.readBytes())
            assertTrue(
                server.requests.drop(requestsBeforeResume).any { it.start != null && it.start > 0 },
            )
        }
    }

    private fun content(size: Int): ByteArray =
        ByteArray(size) { index -> (index % 251).toByte() }

    private class Request(val range: String?, val start: Long?)

    /**
     * Minimal HTTP/1.1 server that serves [content] with optional range
     * support. It writes bodies in small chunks so cancellation can be tested
     * while data is still in flight.
     */
    private class RangeServer(
        private val content: ByteArray,
        private val supportsRanges: Boolean,
        private val chunkSize: Int = 16 * 1024,
        private val chunkDelayMs: Long = 1,
    ) : AutoCloseable {

        private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        private val executor = Executors.newCachedThreadPool()
        private val running = AtomicBoolean(true)
        private val active = AtomicInteger()
        private val port = socket.localPort

        val maxActive = AtomicInteger()
        val requests = CopyOnWriteArrayList<Request>()

        init {
            Thread {
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: IOException) {
                        break
                    }
                    executor.execute { serve(client) }
                }
            }.apply { isDaemon = true }.start()
        }

        fun url(): String = "http://127.0.0.1:$port/video"

        private fun serve(client: Socket) {
            client.use { connection ->
                val current = active.incrementAndGet()
                maxActive.accumulateAndGet(current) { left, right -> maxOf(left, right) }
                try {
                    val input = connection.getInputStream().buffered()
                    readLine(input) ?: return
                    val headers = mutableMapOf<String, String>()
                    while (true) {
                        val line = readLine(input) ?: break
                        if (line.isEmpty()) break
                        val colon = line.indexOf(':')
                        if (colon > 0) {
                            headers[line.substring(0, colon).trim().lowercase()] =
                                line.substring(colon + 1).trim()
                        }
                    }
                    val range = headers["range"]
                    val start = range?.substringAfter("bytes=")
                        ?.substringBefore('-')
                        ?.toLongOrNull()
                    requests += Request(range, start)
                    val output = connection.getOutputStream()

                    if (supportsRanges && start != null && start >= content.size) {
                        respond(
                            output,
                            "416 Range Not Satisfiable",
                            mapOf("Content-Range" to "bytes */${content.size}"),
                            ByteArray(0),
                        )
                        return
                    }
                    if (supportsRanges && start != null) {
                        val requestedEnd = range.substringAfter('-')
                            .substringBefore('/')
                            .toLongOrNull()
                            ?: (content.size - 1L)
                        val end = minOf(requestedEnd, content.size - 1L)
                        val length = (end - start + 1).toInt()
                        respond(
                            output,
                            "206 Partial Content",
                            mapOf(
                                "Content-Length" to length.toString(),
                                "Content-Range" to "bytes $start-$end/${content.size}",
                                "Accept-Ranges" to "bytes",
                            ),
                            content,
                            start.toInt(),
                            length,
                        )
                        return
                    }
                    respond(
                        output,
                        "200 OK",
                        mapOf(
                            "Content-Length" to content.size.toString(),
                            "Accept-Ranges" to if (supportsRanges) "bytes" else "none",
                        ),
                        content,
                    )
                } catch (_: IOException) {
                    // The client canceled or closed the connection.
                } finally {
                    active.decrementAndGet()
                }
            }
        }

        private fun respond(
            output: OutputStream,
            status: String,
            headers: Map<String, String>,
            body: ByteArray,
            offset: Int = 0,
            length: Int = body.size,
        ) {
            val head = buildString {
                append("HTTP/1.1 ").append(status).append("\r\n")
                headers.forEach { (name, value) ->
                    append(name).append(": ").append(value).append("\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            output.write(head.toByteArray())
            var sent = 0
            while (sent < length) {
                val count = minOf(chunkSize, length - sent)
                output.write(body, offset + sent, count)
                output.flush()
                sent += count
                if (chunkDelayMs > 0) Thread.sleep(chunkDelayMs)
            }
            output.flush()
        }

        private fun readLine(input: InputStream): String? {
            val builder = StringBuilder()
            while (true) {
                val byte = input.read()
                if (byte < 0) return if (builder.isEmpty()) null else builder.toString()
                if (byte == '\n'.code) return builder.toString().removeSuffix("\r")
                builder.append(byte.toChar())
            }
        }

        override fun close() {
            running.set(false)
            runCatching { socket.close() }
            executor.shutdownNow()
        }
    }
}
