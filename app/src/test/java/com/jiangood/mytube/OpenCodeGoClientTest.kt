package com.jiangood.mytube

import com.jiangood.mytube.ai.OpenCodeGoClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenCodeGoClientTest {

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
