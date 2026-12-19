/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.constants.AiProvider

class AiTextServiceTest {
    @Test
    fun normalizeChatCompletionsEndpoint_handlesCommonVariants() {
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("http://localhost:11434"),
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("  http://localhost:11434/  "),
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("http://localhost:11434/v1"),
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("http://localhost:11434/v1/"),
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/v1/chat/completions"),
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/v1/chat/completions/"),
        )
        assertEquals(
            "https://example.com/custom/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/custom/chat/completions"),
        )
        assertEquals(
            "https://example.com/proxy/api/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/proxy/api/v1/"),
        )
        assertEquals(
            "https://example.com/proxy/api/v1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/proxy/api"),
        )
        assertEquals(
            "https://example.com/V1/chat/completions",
            AiTextService.normalizeChatCompletionsEndpoint("https://example.com/V1/"),
        )
        assertEquals("", AiTextService.normalizeChatCompletionsEndpoint("   "))
    }

    @Test
    fun normalizeModelsEndpoint_handlesCommonVariants() {
        assertEquals(
            "http://localhost:11434/v1/models",
            AiTextService.normalizeModelsEndpoint("http://localhost:11434"),
        )
        assertEquals(
            "http://localhost:11434/v1/models",
            AiTextService.normalizeModelsEndpoint("  http://localhost:11434/  "),
        )
        assertEquals(
            "http://localhost:11434/v1/models",
            AiTextService.normalizeModelsEndpoint("http://localhost:11434/v1"),
        )
        assertEquals(
            "http://localhost:11434/v1/models",
            AiTextService.normalizeModelsEndpoint("http://localhost:11434/v1/"),
        )
        assertEquals(
            "https://example.com/v1/models",
            AiTextService.normalizeModelsEndpoint("https://example.com/v1/chat/completions"),
        )
        assertEquals(
            "https://example.com/v1/models",
            AiTextService.normalizeModelsEndpoint("https://example.com/v1/chat/completions/"),
        )
        assertEquals(
            "https://example.com/custom/models",
            AiTextService.normalizeModelsEndpoint("https://example.com/custom/chat/completions"),
        )
        assertEquals(
            "https://example.com/proxy/api/v1/models",
            AiTextService.normalizeModelsEndpoint("https://example.com/proxy/api"),
        )
        assertEquals(
            "https://example.com/v1/models",
            AiTextService.normalizeModelsEndpoint("https://example.com/v1/models/"),
        )
        assertEquals("", AiTextService.normalizeModelsEndpoint("   "))
    }

    @Test
    fun isReasoningModel_detectsExpectedModels() {
        assertTrue(AiTextService.isReasoningModel("o1"))
        assertTrue(AiTextService.isReasoningModel("o1-mini"))
        assertTrue(AiTextService.isReasoningModel("o3-mini"))
        assertTrue(AiTextService.isReasoningModel("o4-mini"))
        assertTrue(AiTextService.isReasoningModel("openai/o3-mini"))
        assertTrue(AiTextService.isReasoningModel("gpt-5"))
        assertTrue(AiTextService.isReasoningModel("gpt-5-mini"))
        assertTrue(AiTextService.isReasoningModel("deepseek/deepseek-r1"))

        assertFalse(AiTextService.isReasoningModel("gpt-4o"))
        assertFalse(AiTextService.isReasoningModel("gemini-2.5-flash"))
        assertFalse(AiTextService.isReasoningModel("openrouter/auto"))
    }

    @Test
    fun canCallApi_allowsBlankKeyForCustomProviderOnly() {
        assertTrue(
            AiServiceConfig(
                provider = AiProvider.CUSTOM,
                apiKey = "",
                customEndpoint = "http://localhost:11434",
                model = "llama3",
            ).canCallApi,
        )
        assertFalse(
            AiServiceConfig(
                provider = AiProvider.CUSTOM,
                apiKey = "secret",
                customEndpoint = "   ",
                model = "llama3",
            ).canCallApi,
        )
        assertFalse(
            AiServiceConfig(
                provider = AiProvider.CHATGPT,
                apiKey = "",
                customEndpoint = "",
                model = "gpt-4o",
            ).canCallApi,
        )
        assertFalse(
            AiServiceConfig(
                provider = AiProvider.NONE,
                apiKey = "secret",
                customEndpoint = "http://localhost:11434",
                model = "gpt-4o",
            ).canCallApi,
        )
    }

    @Test
    fun extractJsonArray_parsesPlainFencedAndNoisyResponses() {
        val plain = extractJsonArray("""["Hello", "World"]""")
        assertEquals(2, plain.length())
        assertEquals("Hello", plain.getString(0))
        assertEquals("World", plain.getString(1))

        val lowerFence = extractJsonArray("```json\n[\"Line 1\", \"Line 2\"]\n```")
        assertEquals(2, lowerFence.length())
        assertEquals("Line 1", lowerFence.getString(0))

        val upperFence = extractJsonArray("```JSON\n[\"Привет\", \"Мир\"]\n```")
        assertEquals(2, upperFence.length())
        assertEquals("Привет", upperFence.getString(0))

        val preambleAndTrailing =
            extractJsonArray(
                """
                Sure! Here is the translation:
                ```JSON
                ["One [a]", "Two \"quoted\""]
                ```
                Note: [1] kept original phrasing.
                """.trimIndent(),
            )
        assertEquals(2, preambleAndTrailing.length())
        assertEquals("One [a]", preambleAndTrailing.getString(0))
        assertEquals("""Two "quoted"""", preambleAndTrailing.getString(1))

        val bracketedPreamble = extractJsonArray("[note] Here you go: [\"Alpha\", \"Beta\"] trailing [end]")
        assertEquals(2, bracketedPreamble.length())
        assertEquals("Alpha", bracketedPreamble.getString(0))
        assertEquals("Beta", bracketedPreamble.getString(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun extractJsonArray_throwsWhenNoArrayPresent() {
        extractJsonArray("OK, no array here.")
    }

    @Test
    fun readErrorMessage_extractsSupportedFormats() {
        assertEquals(
            "Invalid API key",
            JSONObject("""{"error":{"message":"Invalid API key","type":"auth"}}""").readErrorMessage(),
        )
        assertEquals(
            "Rate limited",
            JSONObject("""{"error":"Rate limited"}""").readErrorMessage(),
        )
        assertEquals(
            "Bad request",
            JSONObject("""{"message":"Bad request"}""").readErrorMessage(),
        )
        assertEquals(
            "Not found",
            JSONObject("""{"detail":"Not found"}""").readErrorMessage(),
        )
        assertEquals(
            "Quota exceeded",
            JSONObject("""{"errors":[{"message":"Quota exceeded"}]}""").readErrorMessage(),
        )
        assertEquals(
            "Fallback message",
            JSONObject("""{"error":{},"message":"Fallback message"}""").readErrorMessage(),
        )
        assertNull(JSONObject("""{"error":null,"message":"   "}""").readErrorMessage())
        assertNull(runCatching { JSONObject("<html>502 Bad Gateway</html>").readErrorMessage() }.getOrNull())
    }
}
