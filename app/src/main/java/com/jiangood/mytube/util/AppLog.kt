package com.jiangood.mytube.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small in-app log buffer.
 *
 * Android logs are not always reachable over adb, so the app keeps a bounded
 * text log in its files directory. The Settings screen exposes it through a
 * copyable viewer, which makes user reports actionable without a debug build.
 */
object AppLog {

    private const val MAX_CHARS = 200_000
    private const val FILE_NAME = "app.log"

    private val lock = Any()
    private val buffer = StringBuilder()
    private val _content = MutableStateFlow("")
    private var file: File? = null
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    val content: StateFlow<String> = _content.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            val dir = File(context.filesDir, "logs")
            file = File(dir, FILE_NAME)
            buffer.setLength(0)
            runCatching {
                if (file?.exists() == true) {
                    val existing = file!!.readText()
                    buffer.append(existing.takeLast(MAX_CHARS))
                }
            }
            _content.value = buffer.toString()
        }
    }

    fun d(tag: String, message: String) = log("D", tag, message, null)

    fun i(tag: String, message: String) = log("I", tag, message, null)

    fun w(tag: String, message: String, error: Throwable? = null) =
        log("W", tag, message, error)

    fun e(tag: String, message: String, error: Throwable? = null) =
        log("E", tag, message, error)

    fun clear() {
        synchronized(lock) {
            buffer.setLength(0)
            runCatching { file?.delete() }
            _content.value = ""
        }
    }

    private fun log(level: String, tag: String, message: String, error: Throwable?) {
        synchronized(lock) {
            val entry = buildString {
                append(timeFormat.format(Date()))
                append(' ').append(level).append('/').append(tag).append(": ").append(message)
                if (error != null) {
                    append('\n').append(error.stackTraceToString())
                }
                append("\n\n")
            }
            buffer.append(entry)
            trimLocked()
            runCatching {
                file?.parentFile?.mkdirs()
                file?.writeText(buffer.toString())
            }
            _content.value = buffer.toString()
        }
    }

    private fun trimLocked() {
        if (buffer.length <= MAX_CHARS) return
        val start = buffer.length - MAX_CHARS
        val lineStart = buffer.indexOf("\n", start)
        buffer.delete(0, if (lineStart >= 0) lineStart + 1 else start)
    }
}
