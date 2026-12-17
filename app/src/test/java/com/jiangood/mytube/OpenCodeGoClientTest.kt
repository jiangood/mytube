package com.jiangood.mytube

import com.jiangood.mytube.ai.AiSummaryConfig
import com.jiangood.mytube.ai.ChatMessage
import com.jiangood.mytube.ai.OpenCodeGoClient
import com.jiangood.mytube.ai.OpenCodeModel
import com.jiangood.mytube.ai.SummaryException
import com.jiangood.mytube.ai.SummaryFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class OpenCodeGoClientTest {

    @Test
    fun parsesChatModelsFromModelList() {
        val body = """
            {
              "object": "list",
              "data": [
                { "id": "deepseek-v4.1-flash", "type": "chat", "name": "DeepSeek V4.1 Flash 1214" },
                { "id": "jev-1.14", "type": "decision", "name": "Jev 1.14" },
                { "id": "text-embedding-3-small", "type": "embedding", "name": "Embedding" },
                { "id": "hy4" }
              ]
            }
        """.trimIndent()
        assertEquals(
            listOf(
                OpenCodeModel("deepseek-v4.1-flash", "DeepSeek V4.1 Flash 1214"),
                OpenCodeModel("hy4", "hy4"),
            ),
            OpenCodeGoClient.parseModelsResponse(body),
        )
    }

    @Test
    fun rejectsMalformedModelLists() {
        assertNull(OpenCodeGoClient.parseModelsResponse("not json"))
        assertNull(OpenCodeGoClient.parseModelsResponse("""{"object":"list"}"""))
        assertEquals(
            emptyList<OpenCodeModel>(),
            OpenCodeGoClient.parseModelsResponse("""{"data":[]}"""),
        )
    }

    @Test
    fun extractsSummaryContent() {
        val body = """
            {
              "choices": [
                { "message": { "role": "assistant", "content": "  Overview\n- Point one  " } }
              ]
            }
        """.trimIndent()
        assertEquals("Overview\n- Point one", OpenCodeGoClient.parseSummaryResponse(body))
    }

    @Test
    fun returnsNullForEmptyOrMalformedResponses() {
        assertNull(OpenCodeGoClient.parseSummaryResponse("""{"choices":[]}"""))
        assertNull(
            OpenCodeGoClient.parseSummaryResponse(
                """{"choices":[{"message":{"content":"  "}}]}""",
            ),
        )
        assertNull(OpenCodeGoClient.parseSummaryResponse("not json"))
    }

    @Test
    fun extractsFinishReasonFromStream() {
        assertEquals(
            "stop",
            OpenCodeGoClient.parseStreamFinishReason(
                """data: {"choices":[{"delta":{},"finish_reason":"stop"}]}""",
            ),
        )
        assertNull(
            OpenCodeGoClient.parseStreamFinishReason(
                """data: {"choices":[{"delta":{"content":"Hi"},"finish_reason":null}]}""",
            ),
        )
        assertNull(OpenCodeGoClient.parseStreamFinishReason("data: [DONE]"))
    }

    @Test
    fun streamsAllDeltasUntilDone() = runBlocking {
        val body = listOf(
            """data: {"choices":[{"delta":{"content":"第一"}}]}""",
            "",
            """data: {"choices":[{"delta":{"content":"部分"}}]}""",
            """data: {"choices":[{"delta":{},"finish_reason":"stop"}]}""",
            "data: [DONE]",
        ).joinToString("\n")
        val client = OpenCodeGoClient(
            client = fakeClient(code = 200, body = body),
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val partials = mutableListOf<String>()
        val result = client.summarize(
            AiSummaryConfig(apiKey = "key", model = "model"),
            listOf(ChatMessage("user", "hi")),
        ) { partials.add(it) }
        assertEquals("第一部分", result)
        assertEquals(listOf("第一", "第一部分"), partials)
    }

    @Test
    fun rejectsStreamThatEndsBeforeCompletion() = runBlocking {
        val body = """data: {"choices":[{"delta":{"content":"只写了一半"}}]}"""
        val client = OpenCodeGoClient(
            client = fakeClient(code = 200, body = body),
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val error = runCatching {
            client.summarize(
                AiSummaryConfig(apiKey = "key", model = "model"),
                listOf(ChatMessage("user", "hi")),
            )
        }.exceptionOrNull()
        assertTrue(error is SummaryException)
        assertEquals(SummaryFailure.NETWORK, (error as SummaryException).failure)
    }

    @Test
    fun extractsStreamingDeltas() {
        assertEquals(
            "Hello",
            OpenCodeGoClient.parseStreamDelta(
                """data: {"choices":[{"delta":{"content":"Hello"}}]}""",
            ),
        )
        assertEquals(
            " world",
            OpenCodeGoClient.parseStreamDelta(
                """data: {"choices":[{"delta":{"content":" world"},"finish_reason":null}]}""",
            ),
        )
        assertEquals(
            "Full text",
            OpenCodeGoClient.parseStreamDelta(
                """data: {"choices":[{"message":{"content":"Full text"}}]}""",
            ),
        )
    }

    @Test
    fun ignoresNonContentStreamLines() {
        assertNull(OpenCodeGoClient.parseStreamDelta("data: [DONE]"))
        assertNull(OpenCodeGoClient.parseStreamDelta(""))
        assertNull(OpenCodeGoClient.parseStreamDelta(": keep-alive"))
        assertNull(OpenCodeGoClient.parseStreamDelta("""data: {"choices":[{"delta":{}}]}"""))
        assertNull(OpenCodeGoClient.parseStreamDelta("""data: {"choices":[]}"""))
        assertNull(OpenCodeGoClient.parseStreamDelta("data: not json"))
    }

    @Test
    fun summarizeReturnsContentOnSuccess() = runBlocking {
        val client = OpenCodeGoClient(
            client = fakeClient(
                code = 200,
                body = """{"choices":[{"message":{"content":"  Hello  "}}]}""",
            ),
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val config = AiSummaryConfig(apiKey = "key", model = "model")
        val result = client.summarize(config, listOf(ChatMessage("user", "hi")))
        assertEquals("Hello", result)
    }

    @Test
    fun summarizeMapsHttpFailuresToSummaryException() = runBlocking {
        val client = OpenCodeGoClient(
            client = fakeClient(
                code = 401,
                body = """{"error":{"message":"bad key"}}""",
            ),
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val config = AiSummaryConfig(apiKey = "key", model = "model")
        val error = runCatching {
            client.summarize(config, listOf(ChatMessage("user", "hi")))
        }.exceptionOrNull()
        assertTrue(error is SummaryException)
        assertEquals(SummaryFailure.UNAUTHORIZED, (error as SummaryException).failure)
    }

    @Test
    fun summarizeRejectsMissingApiKeyBeforeNetwork() = runBlocking {
        var requested = false
        val client = OpenCodeGoClient(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requested = true
                    chain.proceed(chain.request())
                }
                .build(),
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val error = runCatching {
            client.summarize(
                AiSummaryConfig(apiKey = "", model = "model"),
                listOf(ChatMessage("user", "hi")),
            )
        }.exceptionOrNull()
        assertEquals(
            SummaryFailure.NOT_CONFIGURED,
            (error as SummaryException).failure,
        )
        assertFalse(requested)
    }

    @Test
    fun cancellingSummaryCancelsUnderlyingHttpCall() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val httpClient = OkHttpClient.Builder()
            .eventListener(object : EventListener() {
                override fun canceled(call: Call) {
                    release.countDown()
                }
            })
            .addInterceptor { chain ->
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                throw IOException("cancelled")
            }
            .build()
        val client = OpenCodeGoClient(
            client = httpClient,
            endpoint = "https://example.test/chat",
            modelsEndpoint = "https://example.test/models",
            userAgent = "test",
        )
        val job = launch(Dispatchers.Default) {
            runCatching {
                client.summarize(
                    AiSummaryConfig(apiKey = "key", model = "model"),
                    listOf(ChatMessage("user", "hi")),
                )
            }
        }
        assertTrue(started.await(2, TimeUnit.SECONDS))
        job.cancelAndJoin()
        assertTrue(release.await(2, TimeUnit.SECONDS))
    }

    private fun fakeClient(code: Int, body: String): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("test")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    @Test
    fun readsBothErrorFormats() {
        assertEquals(
            "OpenCode Go requires an API key",
            OpenCodeGoClient.parseErrorMessage(
                """{"error":{"message":"OpenCode Go requires an API key"}}""",
            ),
        )
        assertEquals(
            "Rate limit",
            OpenCodeGoClient.parseErrorMessage("""{"message":"Rate limit"}"""),
        )
    }
}
