package com.jiangood.mytube.link

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

data class LinkRequest(val url: String, val download: Boolean)

/**
 * The local endpoint used by the MyTube browser extension. It mirrors the
 * Flutter app's port and routes:
 *   GET  /ping      -> pong
 *   GET  /connect   -> {"name": <device model>}
 *   POST /sendLink  -> {"type":"view"|"download","url":"..."}
 */
object LinkServer {

    private const val PORT = 1458
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _requests = MutableSharedFlow<LinkRequest>(extraBufferCapacity = 8)
    val requests: SharedFlow<LinkRequest> = _requests

    @Volatile
    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        scope.launch {
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress("0.0.0.0", PORT))
                }
            }.onSuccess { server ->
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    scope.launch { handle(socket) }
                }
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            val reader = client.getInputStream().bufferedReader()
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                val separator = line.indexOf(':')
                if (separator > 0) {
                    headers[line.substring(0, separator).lowercase()] =
                        line.substring(separator + 1).trim()
                }
            }

            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = if (length > 0) {
                val chars = CharArray(length)
                var read = 0
                while (read < chars.size) {
                    val count = reader.read(chars, read, chars.size - read)
                    if (count < 0) break
                    read += count
                }
                String(chars, 0, read)
            } else {
                ""
            }

            val response = when {
                method == "GET" && path == "/ping" -> "pong"
                method == "GET" && path == "/connect" ->
                    JSONObject().put("name", Build.MODEL).toString()
                method == "POST" && path == "/sendLink" -> {
                    runCatching {
                        val json = JSONObject(body)
                        val url = json.optString("url")
                        val download = json.optString("type") == "download"
                        if (url.isNotBlank()) {
                            _requests.tryEmit(LinkRequest(url, download))
                        }
                    }
                    "success"
                }
                else -> "undefined"
            }

            val headersText = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/plain; charset=utf-8\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: POST,GET,DELETE,PUT,OPTIONS\r\n")
                append("Content-Length: ${response.toByteArray().size}\r\n")
                append("Connection: close\r\n\r\n")
                append(response)
            }
            runCatching {
                client.getOutputStream().use { it.write(headersText.toByteArray()) }
            }
        }
    }
}

object IntentRouter {
    private val _texts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val texts: SharedFlow<String> = _texts

    fun handle(intent: android.content.Intent?) {
        if (intent == null) return
        val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
            ?: intent.dataString
        if (!text.isNullOrBlank()) {
            _texts.tryEmit(text)
        }
    }
}
