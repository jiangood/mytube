package com.jiangood.mytube.ai

import com.jiangood.mytube.util.AppLog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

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
    private val userAgent: String = defaultUserAgent(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun summarize(
        config: AiSummaryConfig,
        messages: List<ChatMessage>,
        sessionId: String = UUID.randomUUID().toString(),
    ): String {
        if (!config.isConfigured) {
            throw SummaryException(SummaryFailure.NOT_CONFIGURED, "OpenCode Go API key is missing")
        }
        val payload = buildPayload(config.model, messages)
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .header("x-opencode-session", sessionId)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (error: IOException) {
            throw SummaryException(
                SummaryFailure.NETWORK,
                "Could not reach OpenCode Go",
                error,
            )
        }
        response.use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val serverMessage = parseErrorMessage(body)
                AppLog.w(TAG, "OpenCode Go request failed (${it.code}): $serverMessage")
                throw SummaryException(
                    failureForStatus(it.code),
                    "OpenCode Go returned HTTP ${it.code}: $serverMessage",
                )
            }
            return parseSummaryResponse(body)
                ?: throw SummaryException(SummaryFailure.EMPTY, "OpenCode Go returned no summary")
        }
    }

    private fun buildPayload(model: String, messages: List<ChatMessage>): String =
        buildJsonObject {
            put("model", model)
            put("stream", false)
            put("temperature", 0.2)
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
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()

        private fun defaultUserAgent(): String =
            "MyTube/${com.jiangood.mytube.BuildConfig.VERSION_NAME} (Android)"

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
