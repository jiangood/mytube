package com.jiangood.mytube.data.ai

import com.jiangood.mytube.data.model.VideoArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

enum class AiProvider {
    /** Built-in, free, no API key: Pollinations' OpenAI-compatible endpoint. */
    FREE,

    /** Any user-configured OpenAI-compatible service. */
    CUSTOM,
    ;

    companion object {
        fun fromName(name: String?): AiProvider =
            entries.firstOrNull { it.name == name } ?: FREE
    }
}

data class AiSummaryConfig(
    val provider: AiProvider,
    val baseUrl: String,
    val model: String,
    val apiKey: String,
) {
    val isConfigured: Boolean
        get() = when (provider) {
            AiProvider.FREE -> true
            AiProvider.CUSTOM -> baseUrl.isNotBlank() && model.isNotBlank()
        }

    /** Short label shown on the summary card. */
    val displayName: String
        get() = when (provider) {
            AiProvider.FREE -> FREE_DISPLAY_NAME
            AiProvider.CUSTOM -> model
        }

    companion object {
        const val FREE_BASE_URL = "https://text.pollinations.ai/openai"
        const val FREE_MODEL = "openai-fast"
        const val FREE_DISPLAY_NAME = "Pollinations"
    }
}

/**
 * OpenAI-compatible chat-completions client for AI article summaries.
 *
 * The built-in free provider needs no API key, so it sends one request per
 * summary and truncates very long transcripts. Custom providers are
 * summarized in chunks first and then combined, so even long videos stay
 * within the model's context window and keep their middle sections. Every
 * request is sequential to be gentle with provider rate limits.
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
        val isFree = config.provider == AiProvider.FREE
        val source = sourceText(article).take(if (isFree) FREE_MAX_SOURCE_CHARS else MAX_SOURCE_CHARS)
        require(source.isNotBlank()) { "This article has no text to summarize" }

        // The free service allows one request every ~45 seconds, so a single
        // truncated request is much better than a long chain of chunk calls.
        if (isFree || source.length <= CHUNK_CHARS) {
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
        val partials = mutableListOf<String>()
        for (index in chunks.indices) {
            partials += request(
                config = config,
                system = chunkSystem(language),
                user = buildString {
                    append("Title: ").append(article.title).append('\n')
                    append("Part ").append(index + 1).append(" of ")
                    append(chunks.size).append(":\n\n").append(chunks[index])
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

    private suspend fun request(config: AiSummaryConfig, system: String, user: String): String {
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
        val builder = Request.Builder()
            .url(endpoint(config.baseUrl))
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (config.apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${config.apiKey}")
        }
        val request = builder.build()

        var attempt = 0
        while (true) {
            val (code, raw) = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    response.code to response.body?.string().orEmpty()
                }
            }
            if (code in 200..299) {
                return parseSummary(raw)
            }

            val apiMessage = apiErrorMessage(raw)
            val retryAfter = if (code == 402 || code == 429) {
                retryAfterSeconds(raw, apiMessage)
            } else {
                null
            }
            if (retryAfter != null && attempt == 0 && retryAfter <= MAX_RETRY_WAIT_SECONDS) {
                // The free tier is rate-limited per IP; wait once instead of
                // failing immediately on the first summary.
                attempt++
                delay((retryAfter + 5) * 1000L)
                continue
            }
            val suffix = apiMessage?.take(300)?.let { ": $it" }.orEmpty()
            error("AI request failed with HTTP $code$suffix")
        }
    }

    private fun parseSummary(raw: String): String {
        val root = runCatching { Json.parseToJsonElement(raw).jsonObject }
            .getOrElse { error("AI returned an unreadable response") }
        return root["choices"]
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

    private fun apiErrorMessage(raw: String): String? = runCatching {
        val element = Json.parseToJsonElement(raw).jsonObject
        element["error"]?.let { error ->
            when (error) {
                is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                else -> error.jsonPrimitive.contentOrNull
            }
        } ?: element["message"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun retryAfterSeconds(raw: String, message: String?): Int? {
        val text = listOfNotNull(message, raw).joinToString(" ")
        val match = Regex("(?i)retry after\\s+(\\d+)\\s*s").find(text) ?: return null
        return match.groupValues[1].toIntOrNull()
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
        return when {
            base.endsWith("/chat/completions") -> base
            // Pollinations exposes the OpenAI-compatible endpoint at /openai.
            base.endsWith("/openai") -> base
            else -> "$base/chat/completions"
        }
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
        const val FREE_MAX_SOURCE_CHARS = 20_000
        const val MAX_RETRY_WAIT_SECONDS = 70
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
