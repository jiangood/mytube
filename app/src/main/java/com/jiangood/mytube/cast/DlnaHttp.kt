package com.jiangood.mytube.cast

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.zip.GZIPInputStream

internal data class HttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
)

/**
 * Minimal HTTP/1.1 client for UPnP traffic.
 *
 * Device descriptions and control endpoints are served over plain HTTP on the
 * local network. The app deliberately disallows cleartext traffic for its
 * normal internet requests, so a raw socket client keeps that policy intact
 * instead of opening cleartext for every host.
 */
internal object DlnaHttp {

    fun get(
        url: String,
        connectTimeoutMs: Int = 4_000,
        readTimeoutMs: Int = 8_000,
    ): HttpResponse = request(
        url = url,
        method = "GET",
        headers = mapOf(
            "Accept" to "text/xml, application/xml, */*",
            "User-Agent" to "MyTube",
        ),
        body = null,
        connectTimeoutMs = connectTimeoutMs,
        readTimeoutMs = readTimeoutMs,
    )

    fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        connectTimeoutMs: Int = 4_000,
        readTimeoutMs: Int = 8_000,
    ): HttpResponse = request(
        url = url,
        method = "POST",
        headers = headers,
        body = body.toByteArray(Charsets.UTF_8),
        connectTimeoutMs = connectTimeoutMs,
        readTimeoutMs = readTimeoutMs,
    )

    private fun request(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: ByteArray?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpResponse {
        var current = url
        repeat(4) {
            val response = execute(current, method, headers, body, connectTimeoutMs, readTimeoutMs)
            if (response.status in 300..399) {
                val location = response.headers["location"] ?: return response
                current = runCatching { URI(current).resolve(location).toString() }
                    .getOrElse { return response }
            } else {
                return response
            }
        }
        throw IOException("Too many redirects")
    }

    private fun execute(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: ByteArray?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpResponse {
        val uri = URI(url)
        val host = uri.host ?: throw IOException("Missing host in $url")
        val port = if (uri.port > 0) uri.port else 80
        val path = buildString {
            append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
            uri.rawQuery?.let { append('?').append(it) }
        }

        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
            socket.soTimeout = readTimeoutMs

            val requestHead = buildString {
                append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
                append("Host: ").append(host)
                if (port != 80) append(':').append(port)
                append("\r\n")
                append("Connection: close\r\n")
                for ((key, value) in headers) {
                    append(key).append(": ").append(value).append("\r\n")
                }
                if (body != null) {
                    append("Content-Length: ").append(body.size).append("\r\n")
                }
                append("\r\n")
            }
            val output = socket.getOutputStream()
            output.write(requestHead.toByteArray(Charsets.ISO_8859_1))
            body?.let(output::write)
            output.flush()

            val input = socket.getInputStream()
            val statusLine = readLine(input) ?: throw IOException("Empty response from $host")
            val status = statusLine.split(' ', limit = 3)
                .getOrNull(1)
                ?.toIntOrNull()
                ?: throw IOException("Malformed status line: $statusLine")

            val responseHeaders = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val separator = line.indexOf(':')
                if (separator <= 0) continue
                responseHeaders[line.substring(0, separator).trim().lowercase()] =
                    line.substring(separator + 1).trim()
            }

            val raw = readBody(input, responseHeaders)
            val decoded = if (
                responseHeaders["content-encoding"]?.contains("gzip", ignoreCase = true) == true
            ) {
                runCatching {
                    GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
                }.getOrDefault(raw)
            } else {
                raw
            }
            return HttpResponse(status, responseHeaders, decoded)
        }
    }

    private fun readBody(input: InputStream, headers: Map<String, String>): ByteArray {
        val transferEncoding = headers["transfer-encoding"]
        if (transferEncoding?.contains("chunked", ignoreCase = true) == true) {
            return readChunked(input)
        }
        val length = headers["content-length"]?.toLongOrNull()
        return if (length != null) {
            readFully(input, length.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        } else {
            input.readBytes()
        }
    }

    private fun readChunked(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        while (true) {
            val line = readLine(input) ?: break
            val size = line.substringBefore(';').trim().toLongOrNull(16) ?: break
            if (size == 0L) {
                // Consume optional trailer headers.
                while (true) {
                    val trailer = readLine(input) ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            output.write(readFully(input, size.toInt()))
            readLine(input)
        }
        return output.toByteArray()
    }

    private fun readFully(input: InputStream, size: Int): ByteArray {
        val data = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(data, offset, size - offset)
            if (read < 0) break
            offset += read
        }
        return if (offset == size) data else data.copyOf(offset)
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) {
                return if (buffer.size() == 0) null
                else buffer.toString(Charsets.ISO_8859_1.name())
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
    }
}
