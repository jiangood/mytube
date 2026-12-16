package com.jiangood.mytube

import com.jiangood.mytube.ai.OpenCodeGoClient
import com.jiangood.mytube.ai.OpenCodeModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
