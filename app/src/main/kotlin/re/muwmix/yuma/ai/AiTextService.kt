/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ai

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import re.muwmix.yuma.BuildConfig
import re.muwmix.yuma.constants.AiProvider
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiServiceException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

object AiTextService {
    private const val OpenAiEndpoint = "https://api.openai.com/v1/chat/completions"
    private const val OpenAiModelsEndpoint = "https://api.openai.com/v1/models"
    private const val GeminiBaseEndpoint = "https://generativelanguage.googleapis.com/v1beta"
    private const val ClaudeEndpoint = "https://api.anthropic.com/v1/messages"
    private const val ClaudeModelsEndpoint = "https://api.anthropic.com/v1/models"
    private const val OpenRouterEndpoint = "https://openrouter.ai/api/v1/chat/completions"
    private const val OpenRouterModelsEndpoint = "https://openrouter.ai/api/v1/models?output_modalities=text"
    private const val OpenRouterReferer = "https://github.com/MuwMx/YumaPlayer"
    private const val OpenRouterTitle = "YumaPlayer"

    private val ReasoningModelPrefixRegex = Regex("^o[134]([.\\-_: ]|$)")

    private val client =
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(30, TimeUnit.SECONDS)
                    readTimeout(120, TimeUnit.SECONDS)
                    writeTimeout(60, TimeUnit.SECONDS)
                    retryOnConnectionFailure(true)
                }
            }
        }

    internal fun normalizeChatCompletionsEndpoint(raw: String): String {
        val base = raw.trim().trimEnd('/')
        if (base.isEmpty()) return ""
        return when {
            base.endsWith("/chat/completions", ignoreCase = true) -> base
            base.endsWith("/v1", ignoreCase = true) -> "$base/chat/completions"
            else -> "$base/v1/chat/completions"
        }
    }

    internal fun normalizeModelsEndpoint(raw: String): String {
        val base = raw.trim().trimEnd('/')
        if (base.isEmpty()) return ""
        return when {
            base.endsWith("/models", ignoreCase = true) -> base
            base.endsWith("/chat/completions", ignoreCase = true) ->
                base.dropLast("/chat/completions".length) + "/models"
            base.endsWith("/v1", ignoreCase = true) -> "$base/models"
            else -> "$base/v1/models"
        }
    }

    internal fun isReasoningModel(model: String): Boolean {
        val normalized = model.trim().substringAfterLast('/').lowercase()
        return ReasoningModelPrefixRegex.containsMatchIn(normalized) ||
            normalized.startsWith("gpt-5") ||
            normalized.contains("deepseek-r1")
    }

    suspend fun test(config: AiServiceConfig) {
        val response =
            complete(
                config = config.copy(model = config.model.trim().ifBlank { defaultModelFor(config.provider) }),
                systemPrompt = "You are a health check endpoint. Reply with OK only.",
                userPrompt = "Reply exactly OK.",
                temperature = null,
                maxTokens = null,
            ).trim()
        if (response.isBlank()) {
            throw AiServiceException("AI API returned an empty test response")
        }
    }

    suspend fun translateLines(
        config: AiServiceConfig,
        targetLanguage: String,
        lines: List<String>,
        formatName: String,
    ): List<String> {
        if (lines.isEmpty()) return emptyList()
        val payload = JSONArray()
        lines.forEach { payload.put(it) }
        val response =
            complete(
                config = config,
                systemPrompt =
                    """
                    You are an expert song lyrics translator.
                    Translate each input string into $targetLanguage with natural, accurate lyric phrasing.
                    Preserve meaning, tone, profanity level, names, repeated hooks, and line-level intent.
                    Do not add timestamps, IDs, XML, markdown, explanations, or extra lines.
                    Return only a JSON array of strings with exactly ${lines.size} items in the same order.
                    The caller will reconstruct the $formatName lyrics container separately.
                    """.trimIndent(),
                userPrompt = payload.toString(),
                temperature = 0.15,
                maxTokens = 8192,
            )
        val array = extractJsonArray(response)
        require(array.length() == lines.size) { "AI response changed the lyric segment count" }
        return List(array.length()) { index -> array.optString(index) }
    }

    suspend fun complete(
        config: AiServiceConfig,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double? = 0.2,
        maxTokens: Int? = 4096,
    ): String {
        if (!config.canCallApi) throw AiServiceException("AI provider is not configured")
        val model = config.model.trim().ifBlank { defaultModelFor(config.provider) }
        return when (config.provider) {
            AiProvider.CHATGPT -> {
                completeOpenAiCompatible(
                    endpoint = OpenAiEndpoint,
                    apiKey = config.apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens,
                )
            }

            AiProvider.CUSTOM -> {
                completeOpenAiCompatible(
                    endpoint = normalizeChatCompletionsEndpoint(config.customEndpoint),
                    apiKey = config.apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens,
                )
            }

            AiProvider.GEMINI -> {
                completeGemini(
                    apiKey = config.apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens,
                )
            }

            AiProvider.CLAUDE -> {
                completeClaude(
                    apiKey = config.apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens,
                )
            }

            AiProvider.OPENROUTER -> {
                completeOpenAiCompatible(
                    endpoint = OpenRouterEndpoint,
                    apiKey = config.apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    extraHeaders = openRouterHeaders(),
                )
            }

            AiProvider.NONE -> {
                throw AiServiceException("AI provider is disabled")
            }
        }
    }

    suspend fun fetchModels(config: AiServiceConfig): List<AiModelOption> {
        if (!config.canCallApi) throw AiServiceException("AI provider is not configured")
        return when (config.provider) {
            AiProvider.CHATGPT -> fetchOpenAiCompatibleModels(OpenAiModelsEndpoint, config.apiKey)
            AiProvider.GEMINI -> fetchGeminiModels(config.apiKey)
            AiProvider.CLAUDE -> fetchClaudeModels(config.apiKey)
            AiProvider.OPENROUTER -> fetchOpenRouterModels(config.apiKey)
            AiProvider.CUSTOM ->
                runCatching {
                    fetchOpenAiCompatibleModels(normalizeModelsEndpoint(config.customEndpoint), config.apiKey)
                }.getOrDefault(emptyList())
            AiProvider.NONE -> emptyList()
        }
    }

    private suspend fun completeOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double?,
        maxTokens: Int?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val messages =
            JSONArray()
                .put(JSONObject().put("role", "system").put("content", systemPrompt))
                .put(JSONObject().put("role", "user").put("content", userPrompt))
        val isReasoning = isReasoningModel(model)
        val payload =
            JSONObject()
                .put("model", model)
                .put("messages", messages)
        if (!isReasoning && temperature != null) {
            payload.put("temperature", temperature)
        }
        if (!isReasoning && maxTokens != null) {
            payload.put("max_tokens", maxTokens)
        }
        val response =
            client.post(endpoint.trim()) {
                if (apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${apiKey.trim()}")
                }
                extraHeaders.forEach { (key, value) -> header(key, value) }
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val json = parseJsonObject(raw)
        val message =
            json
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
        val content =
            if (message != null && !message.isNull("content")) {
                message.optString("content").takeIf { it.isNotBlank() }
            } else {
                null
            }
        return content ?: throw AiServiceException("AI API returned an empty response")
    }

    private suspend fun completeGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double?,
        maxTokens: Int?,
    ): String {
        val endpoint = "$GeminiBaseEndpoint/models/${model.trim()}:generateContent"
        val payload =
            JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "$systemPrompt\n\n$userPrompt"),
                            ),
                        ),
                    ),
                )
        if (temperature != null || maxTokens != null) {
            val generationConfig = JSONObject()
            if (temperature != null) generationConfig.put("temperature", temperature)
            if (maxTokens != null) generationConfig.put("maxOutputTokens", maxTokens)
            payload.put("generationConfig", generationConfig)
        }
        val response =
            client.post(endpoint) {
                header("x-goog-api-key", apiKey.trim())
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val content =
            parseJsonObject(raw)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.takeIf { it.isNotBlank() }
        return content ?: throw AiServiceException("AI API returned an empty response")
    }

    private suspend fun completeClaude(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double?,
        maxTokens: Int?,
    ): String {
        val payload =
            JSONObject()
                .put("model", model)
                .put("max_tokens", maxTokens ?: 4096)
                .put("system", systemPrompt)
                .put(
                    "messages",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", userPrompt),
                    ),
                )
        if (temperature != null) {
            payload.put("temperature", temperature)
        }
        val response =
            client.post(ClaudeEndpoint) {
                header("x-api-key", apiKey.trim())
                header("anthropic-version", "2023-06-01")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val content =
            parseJsonObject(raw)
                .optJSONArray("content")
                ?.let { array ->
                    buildString {
                        for (index in 0 until array.length()) {
                            val part = array.optJSONObject(index) ?: continue
                            if (part.optString("type") == "text") append(part.optString("text"))
                        }
                    }
                }?.takeIf { it.isNotBlank() }
        return content ?: throw AiServiceException("AI API returned an empty response")
    }

    private fun defaultModelFor(provider: AiProvider): String =
        when (provider) {
            AiProvider.CHATGPT -> "gpt-4o"
            AiProvider.GEMINI -> "gemini-2.5-flash"
            AiProvider.CLAUDE -> "claude-3-haiku-20240307"
            AiProvider.OPENROUTER -> "openrouter/auto"
            AiProvider.CUSTOM -> throw AiServiceException("No AI model configured")
            AiProvider.NONE -> throw AiServiceException("AI provider is disabled")
        }

    private suspend fun fetchOpenAiCompatibleModels(
        endpoint: String,
        apiKey: String,
    ): List<AiModelOption> {
        val response =
            client.get(endpoint) {
                if (apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val data = parseJsonObject(raw).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                add(AiModelOption(id = id, displayName = id))
            }
        }.sortedBy { it.id }
    }

    private suspend fun fetchGeminiModels(apiKey: String): List<AiModelOption> {
        val response =
            client.get("$GeminiBaseEndpoint/models") {
                header("x-goog-api-key", apiKey.trim())
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val models = parseJsonObject(raw).optJSONArray("models") ?: return emptyList()
        return buildList {
            for (i in 0 until models.length()) {
                val obj = models.optJSONObject(i) ?: continue
                val methods = obj.optJSONArray("supportedGenerationMethods")
                val supportsGenerate =
                    (0 until (methods?.length() ?: 0)).any {
                        methods?.optString(it) == "generateContent"
                    }
                if (!supportsGenerate) continue
                val id = obj.optString("name").removePrefix("models/").takeIf { it.isNotBlank() } ?: continue
                val displayName = obj.optString("displayName").ifBlank { id }
                add(AiModelOption(id = id, displayName = displayName))
            }
        }
    }

    private suspend fun fetchClaudeModels(apiKey: String): List<AiModelOption> {
        val response =
            client.get(ClaudeModelsEndpoint) {
                header("x-api-key", apiKey.trim())
                header("anthropic-version", "2023-06-01")
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val data = parseJsonObject(raw).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val displayName = obj.optString("display_name").ifBlank { id }
                add(AiModelOption(id = id, displayName = displayName))
            }
        }
    }

    private suspend fun fetchOpenRouterModels(apiKey: String): List<AiModelOption> {
        val response =
            client.get(OpenRouterModelsEndpoint) {
                header("Authorization", "Bearer ${apiKey.trim()}")
                openRouterHeaders().forEach { (key, value) -> header(key, value) }
            }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) throw apiException(response.status.value, raw)
        val data = parseJsonObject(raw).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val displayName = obj.optString("name").ifBlank { id }
                add(AiModelOption(id = id, displayName = displayName))
            }
        }.sortedWith(
            compareBy<AiModelOption, String>(String.CASE_INSENSITIVE_ORDER) { it.displayName },
        )
    }

    private fun parseJsonObject(raw: String): JSONObject =
        runCatching { JSONObject(raw) }
            .getOrElse { cause ->
                val preview = raw.trim().take(120).ifBlank { "<empty>" }
                throw AiServiceException("AI API returned invalid JSON: $preview", cause)
            }

    private fun openRouterHeaders(): Map<String, String> =
        mapOf(
            "HTTP-Referer" to OpenRouterReferer,
            "X-OpenRouter-Title" to "$OpenRouterTitle ${BuildConfig.VERSION_NAME}",
        )

    private fun apiException(
        status: Int,
        raw: String,
    ): AiServiceException {
        val message =
            runCatching { JSONObject(raw).readErrorMessage() }.getOrNull()
                ?: raw.take(240).ifBlank { "HTTP $status" }
        return AiServiceException("AI API failed ($status): $message")
    }
}
