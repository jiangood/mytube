package com.jiangood.mytube.ai

import com.jiangood.mytube.util.AppLog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AiSummaryConfig(
    val apiKey: String,
    val model: String,
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()
}

data class ChatMessage(
    val role: String,
    val content: String,
)

/**
 * Talks to the OpenAI-compatible endpoint of the user's OpenCode Go plan.
 *
 * OpenCode Go asks clients to identify themselves and send a session header so
 * requests can be routed and cached. A fresh session id is used for every
 * summary conversation.
 */
class OpenCodeGoClient(
    private val client: OkHttpClient = defaultHttpClient(),
    private val endpoint: String = OPENCODE_GO_CHAT_ENDPOINT,
    private val modelsEndpoint: String = OPENCODE_GO_MODELS_ENDPOINT,
    private val userAgent: String = defaultUserAgent(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Fetches the chat models offered by OpenCode Go. */
    suspend fun listModels(): List<OpenCodeModel> {
        val request = Request.Builder()
            .url(modelsEndpoint)
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .get()
            .build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            // Cancelling the screen/request must also abort the HTTP call
            // instead of leaving a blocked connection alive in the background.
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    continuation.resumeWithException(
                        SummaryException(
                            SummaryFailure.NETWORK,
                            "Could not reach OpenCode Go",
                            e,
                        ),
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use {
                            if (!it.isSuccessful) {
                                val body = it.body?.string().orEmpty()
                                val serverMessage = parseErrorMessage(body)
                                AppLog.w(
                                    TAG,
                                    "OpenCode Go models request failed (${it.code}): $serverMessage",
                                )
                                throw SummaryException(
                                    failureForStatus(it.code),
                                    "OpenCode Go returned HTTP ${it.code}: $serverMessage",
                                )
                            }
                            val body = it.body?.string().orEmpty()
                            parseModelsResponse(body)
                                ?: throw SummaryException(
                                    SummaryFailure.SERVICE,
                                    "OpenCode Go returned an invalid model list",
                                )
                        }
                    } catch (error: SummaryException) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                        return
                    } catch (error: IOException) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                SummaryException(
                                    SummaryFailure.NETWORK,
                                    "Lost connection to OpenCode Go",
                                    error,
                                ),
                            )
                        }
                        return
                    } catch (error: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                SummaryException(
                                    SummaryFailure.UNKNOWN,
                                    "Could not read OpenCode Go response",
                                    error,
                                ),
                            )
                        }
                        return
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            })
        }
    }

    suspend fun summarize(
        config: AiSummaryConfig,
        messages: List<ChatMessage>,
        sessionId: String = UUID.randomUUID().toString(),
        onDelta: ((partial: String) -> Unit)? = null,
    ): String {
        if (!config.isConfigured) {
            throw SummaryException(SummaryFailure.NOT_CONFIGURED, "OpenCode Go API key is missing")
        }
        val streaming = onDelta != null
        val payload = buildPayload(config.model, messages, stream = streaming)
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .header("Accept", if (streaming) "text/event-stream" else "application/json")
            .header("User-Agent", userAgent)
            .header("x-opencode-session", sessionId)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    continuation.resumeWithException(
                        SummaryException(
                            SummaryFailure.NETWORK,
                            "Could not reach OpenCode Go",
                            e,
                        ),
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use {
                            if (!it.isSuccessful) {
                                val body = it.body?.string().orEmpty()
                                val serverMessage = parseErrorMessage(body)
                                AppLog.w(
                                    TAG,
                                    "OpenCode Go request failed (${it.code}): $serverMessage",
                                )
                                throw SummaryException(
                                    failureForStatus(it.code),
                                    "OpenCode Go returned HTTP ${it.code}: $serverMessage",
                                )
                            }
                            readSummaryBody(it, onDelta)
                                ?: throw SummaryException(
                                    SummaryFailure.EMPTY,
                                    "OpenCode Go returned no summary",
                                )
                        }
                    } catch (error: SummaryException) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                        return
                    } catch (error: IOException) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                SummaryException(
                                    SummaryFailure.NETWORK,
                                    "Lost connection to OpenCode Go",
                                    error,
                                ),
                            )
                        }
                        return
                    } catch (error: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                SummaryException(
                                    SummaryFailure.UNKNOWN,
                                    "Could not read OpenCode Go response",
                                    error,
                                ),
                            )
                        }
                        return
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            })
        }
    }

    /**
     * Reads either a streamed SSE response (emitting each accumulated partial
     * text through [onDelta]) or a plain JSON response when the server does not
     * stream. Returns `null` when no summary text could be extracted.
     */
    private fun readSummaryBody(
        response: okhttp3.Response,
        onDelta: ((String) -> Unit)?,
    ): String? {
        val source = response.body?.source() ?: return null
        val raw = StringBuilder()
        val streamed = StringBuilder()
        var sse: Boolean? = null
        var completed = false
        while (true) {
            val line = source.readUtf8Line() ?: break
            if (sse == null) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                sse = trimmed.startsWith("data:")
            }
            if (sse == true) {
                val trimmed = line.trim()
                if (trimmed == "data: [DONE]" || trimmed == "data:[DONE]") {
                    completed = true
                    break
                }
                parseStreamFinishReason(line)?.let { completed = true }
                val delta = parseStreamDelta(line) ?: continue
                streamed.append(delta)
                onDelta?.invoke(streamed.toString())
            } else {
                if (raw.isNotEmpty()) raw.append('\n')
                raw.append(line)
            }
        }
        if (sse == true) {
            val text = streamed.toString().trim().takeIf { it.isNotEmpty() }
            if (text != null && !completed) {
                throw IOException("OpenCode Go stream ended before the summary was complete")
            }
            return text
        }
        val parsed = parseSummaryResponse(raw.toString()) ?: return null
        onDelta?.invoke(parsed)
        return parsed
    }

    private fun buildPayload(
        model: String,
        messages: List<ChatMessage>,
        stream: Boolean,
    ): String =
        buildJsonObject {
            put("model", model)
            put("stream", stream)
            put("temperature", 0.2)
            put("max_tokens", MAX_OUTPUT_TOKENS)
            put(
                "messages",
                buildJsonArray {
                    messages.forEach { message ->
                        add(
                            buildJsonObject {
                                put("role", message.role)
                                put("content", message.content)
                            },
                        )
                    }
                },
            )
        }.toString()

    private fun failureForStatus(code: Int): SummaryFailure = when (code) {
        401 -> SummaryFailure.UNAUTHORIZED
        402, 403 -> SummaryFailure.FORBIDDEN
        429 -> SummaryFailure.RATE_LIMITED
        in 500..599 -> SummaryFailure.SERVICE
        else -> SummaryFailure.UNKNOWN
    }

    companion object {
        private const val TAG = "AiSummary"
        private const val MAX_OUTPUT_TOKENS = 4096
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()

        private fun defaultUserAgent(): String =
            "MyTube/${com.jiangood.mytube.BuildConfig.VERSION_NAME} (Android)"

        /** Extracts chat models from the `/v1/models` response. */
        fun parseModelsResponse(body: String): List<OpenCodeModel>? {
            val parsed = runCatching {
                Json.parseToJsonElement(body).jsonObject
            }.getOrNull() ?: return null
            val data = parsed["data"] as? JsonArray ?: return null
            return data.mapNotNull { element ->
                val model = element as? JsonObject ?: return@mapNotNull null
                val id = (model["id"] as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val type = (model["type"] as? JsonPrimitive)?.contentOrNull
                if (type != null && type != "chat") return@mapNotNull null
                val name = (model["name"] as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: id
                OpenCodeModel(id = id, name = name)
            }.distinctBy { it.id }
        }

        /** Extracts `choices[0].message.content` from a chat-completions response. */
        fun parseSummaryResponse(body: String): String? {
            val parsed = runCatching {
                Json.parseToJsonElement(body).jsonObject
            }.getOrNull() ?: return null
            val choices = parsed["choices"] as? JsonArray ?: return null
            val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                ?: return null
            val content = (message["content"] as? JsonPrimitive)?.contentOrNull
                ?: return null
            return content.trim().takeIf { it.isNotEmpty() }
        }

        /**
         * Extracts a streamed `choices[0].delta.content` (or a full
         * `choices[0].message.content`) from one SSE `data:` line.
         */
        fun parseStreamDelta(line: String): String? {
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return null
            val data = trimmed.removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") return null
            val parsed = runCatching {
                Json.parseToJsonElement(data).jsonObject
            }.getOrNull() ?: return null
            val choices = parsed["choices"] as? JsonArray ?: return null
            val choice = choices.firstOrNull()?.jsonObject ?: return null
            val delta = choice["delta"] as? JsonObject
            val content = (delta?.get("content") as? JsonPrimitive)?.contentOrNull
                ?: (choice["message"] as? JsonObject)
                    ?.get("content")
                    ?.let { it as? JsonPrimitive }
                    ?.contentOrNull
            return content?.takeIf { it.isNotEmpty() }
        }

        /**
         * Extracts `choices[0].finish_reason` from one SSE `data:` line so a
         * stream that stops early can be distinguished from a complete reply.
         */
        fun parseStreamFinishReason(line: String): String? {
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return null
            val data = trimmed.removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") return null
            val parsed = runCatching {
                Json.parseToJsonElement(data).jsonObject
            }.getOrNull() ?: return null
            val choices = parsed["choices"] as? JsonArray ?: return null
            val choice = choices.firstOrNull()?.jsonObject ?: return null
            return (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }

        /** Reads both OpenAI-style `{error: {message}}` and plain `{message}` errors. */
        fun parseErrorMessage(body: String): String {
            val parsed = runCatching {
                Json.parseToJsonElement(body).jsonObject
            }.getOrNull() ?: return body.trim().take(300)
            val error = parsed["error"]
            val nested = runCatching {
                error?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            val flat = runCatching {
                parsed["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            return nested ?: flat ?: body.trim().take(300)
        }
    }
}
