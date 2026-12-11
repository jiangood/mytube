package com.jiangood.mytube

import com.jiangood.mytube.cast.DlnaHttp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class DlnaHttpTest {

    @Test
    fun readsFixedLengthBody() {
        val body = "<root><device/></root>"
        val (server, thread) = respond(
            "HTTP/1.1 200 OK\r\n" +
                "Content-Length: ${body.toByteArray().size}\r\n" +
                "Connection: close\r\n\r\n" +
                body,
        )
        try {
            val response = DlnaHttp.get("http://127.0.0.1:${server.localPort}/description.xml")
            assertEquals(200, response.status)
            assertEquals(body, String(response.body))
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun readsChunkedBody() {
        val (server, thread) = respond(
            "HTTP/1.1 200 OK\r\n" +
                "Transfer-Encoding: chunked\r\n" +
                "Connection: close\r\n\r\n" +
                "5\r\nhello\r\n6\r\n world\r\n0\r\n\r\n",
        )
        try {
            val response = DlnaHttp.get("http://127.0.0.1:${server.localPort}/chunked")
            assertEquals("hello world", String(response.body))
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun followsRedirect() {
        ServerSocket(0).use { target ->
            val targetThread = respondWith(target, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok")
            ServerSocket(0).use { redirect ->
                val redirectThread = thread {
                    redirect.accept().use { socket ->
                        socket.getInputStream().read(ByteArray(1024))
                        val response = "HTTP/1.1 302 Found\r\n" +
                            "Location: http://127.0.0.1:${target.localPort}/final\r\n" +
                            "Content-Length: 0\r\n\r\n"
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
                try {
                    val response = DlnaHttp.get(
                        "http://127.0.0.1:${redirect.localPort}/start",
                    )
                    assertEquals("ok", String(response.body))
                } finally {
                    redirect.close()
                    target.close()
                    redirectThread.join(2_000)
                    targetThread.join(2_000)
                }
            }
        }
    }

    private fun respond(raw: String): Pair<ServerSocket, Thread> {
        val server = ServerSocket(0)
        return server to respondWith(server, raw)
    }

    private fun respondWith(server: ServerSocket, raw: String): Thread = thread {
        runCatching {
            server.accept().use { socket ->
                socket.getInputStream().read(ByteArray(1024))
                socket.getOutputStream().write(raw.toByteArray())
                socket.getOutputStream().flush()
            }
        }
    }
}
