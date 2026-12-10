package com.jiangood.mytube.data.ai

import com.jiangood.mytube.data.model.VideoArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AiSummaryConfig(
    val baseUrl: String,
    val model: String,
    val apiKey: String,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}

/**
 * OpenAI-compatible chat-completions client for AI article summaries.
 *
 * Long transcripts are summarized in chunks first and then combined, so even
 * long videos stay within the model's context window and keep their middle
 * sections. Every request is sequential to be gentle with provider rate
 * limits.
 */
class AiSummaryClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun summarize(
        config: AiSummaryConfig,
        article: VideoArticle,
        appLanguage: String,
    ): String = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "AI summary is not configured" }
        val language = languageName(appLanguage)
        val source = sourceText(article).take(MAX_SOURCE_CHARS)
        require(source.isNotBlank()) { "This article has no text to summarize" }

        if (source.length <= CHUNK_CHARS) {
            return@withContext request(
                config = config,
                system = summarySystem(language),
                user = buildString {
                    append("Title: ").append(article.title).append('\n')
                    article.uploader?.takeIf { it.isNotBlank() }?.let {
                        append("Channel: ").append(it).append('\n')
                    }
                    append("\nTranscript:\n").append(source)
                },
            )
        }

        val chunks = chunkText(source, CHUNK_CHARS)
        val partials = chunks.mapIndexed { index, chunk ->
            request(
                config = config,
                system = chunkSystem(language),
                user = buildString {
                    append("Title: ").append(article.title).append('\n')
                    append("Part ").append(index + 1).append(" of ")
                    append(chunks.size).append(":\n\n").append(chunk)
                },
            )
        }

        request(
            config = config,
            system = finalSystem(language),
            user = buildString {
                append("Title: ").append(article.title).append('\n')
                article.uploader?.takeIf { it.isNotBlank() }?.let {
                    append("Channel: ").append(it).append('\n')
                }
                append("\nPartial summaries of the transcript:\n\n")
                partials.forEachIndexed { index, partial ->
                    append("Part ").append(index + 1).append(":\n")
                    append(partial).append("\n\n")
                }
            },
        )
    }

    private fun request(config: AiSummaryConfig, system: String, user: String): String {
        val payload = buildJsonObject {
            put("model", config.model)
            put("temperature", 0.2)
            put("max_tokens", 900)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", system)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", user)
                }
            }
        }
        val request = Request.Builder()
            .url(endpoint(config.baseUrl))
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMessage = runCatching {
                    Json.parseToJsonElement(raw).jsonObject["error"]
                        ?.jsonObject
                        ?.get("message")
                        ?.jsonPrimitive
                        ?.contentOrNull
                }.getOrNull()
                val suffix = apiMessage?.take(300)?.let { ": $it" }.orEmpty()
                error("AI request failed with HTTP ${response.code}$suffix")
            }
            val root = runCatching { Json.parseToJsonElement(raw).jsonObject }
                .getOrElse { error("AI returned an unreadable response") }
            root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
                ?.get("content")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: error("AI returned an empty summary")
        }
    }

    private fun sourceText(article: VideoArticle): String = buildString {
        if (article.intro.isNotBlank()) {
            append(article.intro).append("\n\n")
        }
        article.sections.forEach { section ->
            section.paragraphs.forEach { paragraph ->
                append(paragraph.text).append('\n')
            }
            append('\n')
        }
    }.trim()

    private fun chunkText(text: String, maxChars: Int): List<String> {
        val chunks = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            var end = (index + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val newline = text.lastIndexOf('\n', end)
                if (newline > index + maxChars / 2) end = newline
            }
            val chunk = text.substring(index, end).trim()
            if (chunk.isNotEmpty()) chunks += chunk
            index = end
        }
        return chunks
    }

    private fun endpoint(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) {
            "AI endpoint must start with http:// or https://"
        }
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    private fun languageName(appLanguage: String): String = when (appLanguage) {
        "en" -> "English"
        "zh" -> "Simplified Chinese"
        else -> Locale.getDefault().displayLanguage.ifBlank { "English" }
    }

    private fun summarySystem(language: String) = """
        You are a careful editor. Summarize only the supplied video transcript.
        Do not add facts that are not in the transcript. Ignore sponsorships,
        subscribe requests and unrelated chatter. Write in $language.
        Use plain text only, without markdown. Start with a 2-3 sentence
        overview, then a blank line and 4-8 short bullet points, each starting
        with "- ".
    """.trimIndent()

    private fun chunkSystem(language: String) = """
        You are a careful editor. Summarize this part of a video transcript in
        $language. Keep only substantive points, names and numbers from this
        part. Use plain text without markdown and at most 120 words.
    """.trimIndent()

    private fun finalSystem(language: String) = """
        You are a careful editor. Combine the supplied partial summaries into
        one coherent summary in $language. Do not add facts that are not in the
        partial summaries. Use plain text only, without markdown. Start with a
        2-3 sentence overview, then a blank line and 4-8 short bullet points,
        each starting with "- ".
    """.trimIndent()

    private companion object {
        const val CHUNK_CHARS = 16_000
        const val MAX_SOURCE_CHARS = 96_000
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
