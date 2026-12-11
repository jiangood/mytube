package com.jiangood.mytube.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A started server: the URL the renderer should fetch and the resolved MIME type. */
internal data class StartedServer(val url: String, val mimeType: String)

/**
 * Serves one downloaded video over HTTP to the DLNA renderer.
 *
 * MediaStore content URIs are not reachable by other devices, so the file is
 * streamed from the app with byte-range support. Range requests are important:
 * most TVs probe the file with `Range: bytes=0-` and seek by requesting new
 * ranges instead of downloading everything first.
 */
internal class LocalMediaServer(private val context: Context) {

    private data class Source(
        val uri: Uri,
        val mimeType: String,
        val length: Long,
        val path: String,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var server: ServerSocket? = null

    @Volatile
    private var source: Source? = null

    fun start(uri: Uri): StartedServer? {
        stop()
        val length = contentLength(uri) ?: return null
        val mimeType = context.contentResolver.getType(uri) ?: "video/mp4"
        val host = localAddress() ?: return null
        val socket = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }.getOrNull() ?: return null

        val token = UUID.randomUUID().toString().replace("-", "")
        val path = "/media/$token"
        source = Source(uri, mimeType, length, path)
        server = socket
        scope.launch { acceptLoop(socket) }
        return StartedServer("http://$host:${socket.localPort}$path", mimeType)
    }

    fun stop() {
        source = null
        server?.let { runCatching { it.close() } }
        server = null
        clients.forEach { client -> runCatching { client.close() } }
        clients.clear()
    }

    private suspend fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            clients.add(client)
            scope.launch {
                try {
                    handle(client)
                } catch (_: IOException) {
                    // The renderer may close a connection while seeking.
                } finally {
                    clients.remove(client)
                    runCatching { client.close() }
                }
            }
        }
    }

    private fun handle(client: Socket) {
        client.soTimeout = 15_000
        val input = client.getInputStream()
        val output = client.getOutputStream()
        val requestLine = readLine(input) ?: return
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2) {
            writeError(output, 400, "Bad Request")
            return
        }
        val method = parts[0].uppercase()
        val path = parts[1].substringBefore('?')
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val separator = line.indexOf(':')
            if (separator > 0) {
                headers[line.substring(0, separator).trim().lowercase()] =
                    line.substring(separator + 1).trim()
            }
        }

        val media = source
        if (media == null || path != media.path) {
            writeError(output, 404, "Not Found")
            return
        }
        if (method != "GET" && method != "HEAD") {
            writeError(output, 405, "Method Not Allowed")
            return
        }

        when (val range = parseRangeHeader(headers["range"], media.length)) {
            is RangeRequest.Unsatisfiable -> writeUnsatisfiable(output, media.length)
            is RangeRequest.Valid -> {
                val length = range.end - range.start + 1
                writeHeaders(
                    output = output,
                    status = "206 Partial Content",
                    mimeType = media.mimeType,
                    length = length,
                    contentRange = "bytes ${range.start}-${range.end}/${media.length}",
                )
                if (method == "GET") {
                    stream(output, media.uri, range.start, length)
                }
            }

            RangeRequest.None, RangeRequest.Ignore -> {
                writeHeaders(
                    output = output,
                    status = "200 OK",
                    mimeType = media.mimeType,
                    length = media.length,
                    contentRange = null,
                )
                if (method == "GET") {
                    stream(output, media.uri, 0L, media.length)
                }
            }
        }
    }

    private fun writeHeaders(
        output: OutputStream,
        status: String,
        mimeType: String,
        length: Long,
        contentRange: String?,
    ) {
        val header = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(mimeType).append("\r\n")
            append("Content-Length: ").append(length).append("\r\n")
            append("Accept-Ranges: bytes\r\n")
            contentRange?.let { append("Content-Range: ").append(it).append("\r\n") }
            // DLNA clients use these hints to allow seeking and streaming.
            append("transferMode.dlna.org: Streaming\r\n")
            append("contentFeatures.dlna.org: ").append(CONTENT_FEATURES).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }

    private fun writeUnsatisfiable(output: OutputStream, length: Long) {
        val header = buildString {
            append("HTTP/1.1 416 Range Not Satisfiable\r\n")
            append("Content-Range: bytes */").append(length).append("\r\n")
            append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }

    private fun writeError(output: OutputStream, status: Int, reason: String) {
        val body = "$status $reason".toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun stream(output: OutputStream, uri: Uri, start: Long, length: Long) {
        val resolver = context.contentResolver
        val descriptor = resolver.openFileDescriptor(uri, "r")
        if (descriptor != null) {
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { file ->
                if (!seek(file, start)) return
                copyExactly(file, output, length)
                output.flush()
            }
            return
        }
        // A few providers only expose a stream. Skipping is slower but keeps
        // seeking functional.
        resolver.openInputStream(uri)?.use { input ->
            if (!skip(input, start)) return
            copyExactly(input, output, length)
            output.flush()
        }
    }

    private fun seek(input: FileInputStream, position: Long): Boolean {
        if (runCatching { input.channel.position(position) }.isSuccess) return true
        // Pipes and some provider descriptors are not seekable.
        return runCatching { skip(input, position) }.getOrDefault(false)
    }

    private fun skip(input: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped <= 0) return false
            remaining -= skipped
        }
        return true
    }

    private fun copyExactly(input: InputStream, output: OutputStream, length: Long) {
        val buffer = ByteArray(BUFFER_BYTES)
        var remaining = length
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun contentLength(uri: Uri): Long? {
        val resolver = context.contentResolver
        resolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
            if (descriptor.length >= 0) return descriptor.length
        }
        resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            if (descriptor.statSize >= 0) return descriptor.statSize
        }
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
            }
        }
        return null
    }

    private fun localAddress(): String? {
        // Prefer a real LAN interface over a VPN's address: the television is
        // reachable through Wi-Fi/Ethernet, not through the tunnel.
        val interfaceAddress = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { interfacePriority(it.name) }
                .asSequence()
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
        }.getOrNull()
        if (interfaceAddress != null) return interfaceAddress.hostAddress

        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager
        manager?.activeNetwork?.let { network ->
            manager.getLinkProperties(network)?.linkAddresses?.forEach { link ->
                val address = link.address
                if (address is Inet4Address && !address.isLoopbackAddress) {
                    return address.hostAddress
                }
            }
        }
        return null
    }

    private fun interfacePriority(name: String): Int = when {
        name.startsWith("wlan") -> 0
        name.startsWith("eth") -> 1
        name.startsWith("ap") -> 2
        name.startsWith("tun") || name.startsWith("ppp") -> 4
        else -> 3
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (buffer.size() < MAX_LINE_BYTES) {
            val value = input.read()
            if (value < 0) {
                return if (buffer.size() == 0) {
                    null
                } else {
                    buffer.toString(Charsets.ISO_8859_1.name())
                }
            }
            if (value == '\n'.code) {
                val bytes = buffer.toByteArray()
                val length = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                    bytes.size - 1
                } else {
                    bytes.size
                }
                return String(bytes, 0, length, Charsets.ISO_8859_1)
            }
            buffer.write(value)
        }
        return null
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val MAX_LINE_BYTES = 8 * 1024
        const val CONTENT_FEATURES =
            "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
    }
}
