/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.lyrics.language

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import re.muwmix.yuma.ai.AiLyricsDocumentParser
import re.muwmix.yuma.ai.AiLyricsSegment
import re.muwmix.yuma.network.SharedHttpClients
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object LyricsTranslator {
    private const val UNISON_URL = "https://unison.betterlyrics.org/translate"
    private const val GOOGLE_PRIMARY_URL = "https://translate.googleapis.com/translate_a/single"
    private const val GOOGLE_FALLBACK_URL = "https://clients5.google.com/translate_a/single"

    private const val MAX_BATCH_ITEMS = 50
    private const val MAX_BATCH_CHARS = 4000
    private const val BATCH_SEPARATOR = "\n\n;\n\n"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val SAFE_CACHE_KEY_REGEX = Regex("[^a-zA-Z0-9._-]")

    private val client: OkHttpClient by lazy {
        SharedHttpClients.newOkHttpClient {
            connectTimeout(15, TimeUnit.SECONDS)
            readTimeout(15, TimeUnit.SECONDS)
            writeTimeout(15, TimeUnit.SECONDS)
        }
    }

    private val LEGACY_LANGUAGE_MAP: Map<String, String> = mapOf(
        "AFRIKAANS" to "af",
        "ALBANIAN" to "sq",
        "AMHARIC" to "am",
        "ARABIC" to "ar",
        "ARMENIAN" to "hy",
        "ASSAMESE" to "as",
        "AZERBAIJANI" to "az",
        "BASQUE" to "eu",
        "BELARUSIAN" to "be",
        "BENGALI" to "bn",
        "BOSNIAN" to "bs",
        "BULGARIAN" to "bg",
        "BURMESE" to "my",
        "MYANMAR" to "my",
        "CATALAN" to "ca",
        "CEBUANO" to "ceb",
        "CHINESE" to "zh-CN",
        "CHINESE_SIMPLIFIED" to "zh-CN",
        "CHINESE_TRADITIONAL" to "zh-TW",
        "CORSICAN" to "co",
        "CROATIAN" to "hr",
        "CZECH" to "cs",
        "DANISH" to "da",
        "DUTCH" to "nl",
        "ENGLISH" to "en",
        "ESPERANTO" to "eo",
        "ESTONIAN" to "et",
        "FILIPINO" to "tl",
        "TAGALOG" to "tl",
        "FINNISH" to "fi",
        "FRENCH" to "fr",
        "FRISIAN" to "fy",
        "GALICIAN" to "gl",
        "GEORGIAN" to "ka",
        "GERMAN" to "de",
        "GREEK" to "el",
        "GUJARATI" to "gu",
        "HAITIAN_CREOLE" to "ht",
        "HAUSA" to "ha",
        "HAWAIIAN" to "haw",
        "HEBREW" to "he",
        "HINDI" to "hi",
        "HMONG" to "hmn",
        "HUNGARIAN" to "hu",
        "ICELANDIC" to "is",
        "IGBO" to "ig",
        "INDONESIAN" to "id",
        "IRISH" to "ga",
        "ITALIAN" to "it",
        "JAPANESE" to "ja",
        "JAVANESE" to "jv",
        "KANNADA" to "kn",
        "KAZAKH" to "kk",
        "KHMER" to "km",
        "KINYARWANDA" to "rw",
        "KOREAN" to "ko",
        "KURDISH" to "ku",
        "KURDISH_KURMANJI" to "ku",
        "KYRGYZ" to "ky",
        "LAO" to "lo",
        "LATIN" to "la",
        "LATVIAN" to "lv",
        "LITHUANIAN" to "lt",
        "LUXEMBOURGISH" to "lb",
        "MACEDONIAN" to "mk",
        "MALAGASY" to "mg",
        "MALAY" to "ms",
        "MALAYALAM" to "ml",
        "MALTESE" to "mt",
        "MAORI" to "mi",
        "MARATHI" to "mr",
        "MONGOLIAN" to "mn",
        "NEPALI" to "ne",
        "NORWEGIAN" to "no",
        "NYANJA" to "ny",
        "NYANJA_CHICHEWA" to "ny",
        "ODIA" to "or",
        "ODIA_ORIYA" to "or",
        "PASHTO" to "ps",
        "PERSIAN" to "fa",
        "POLISH" to "pl",
        "PORTUGUESE" to "pt",
        "PUNJABI" to "pa",
        "ROMANIAN" to "ro",
        "RUSSIAN" to "ru",
        "SAMOAN" to "sm",
        "SCOTS_GAELIC" to "gd",
        "SERBIAN" to "sr",
        "SESOTHO" to "st",
        "SHONA" to "sn",
        "SINDHI" to "sd",
        "SINHALA" to "si",
        "SLOVAK" to "sk",
        "SLOVENIAN" to "sl",
        "SOMALI" to "so",
        "SPANISH" to "es",
        "SUNDANESE" to "su",
        "SWAHILI" to "sw",
        "SWEDISH" to "sv",
        "TAJIK" to "tg",
        "TAMIL" to "ta",
        "TATAR" to "tt",
        "TELUGU" to "te",
        "THAI" to "th",
        "TURKISH" to "tr",
        "TURKMEN" to "tk",
        "UKRAINIAN" to "uk",
        "URDU" to "ur",
        "UIGHUR" to "ug",
        "UYGHUR" to "ug",
        "UZBEK" to "uz",
        "VIETNAMESE" to "vi",
        "WELSH" to "cy",
        "XHOSA" to "xh",
        "YIDDISH" to "yi",
        "YORUBA" to "yo",
        "ZULU" to "zu",
    )

    fun resolveTargetLanguageCode(targetLanguage: String): String {
        val trimmed = targetLanguage.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Unsupported language code: $targetLanguage")
        }

        val normalizedKey = trimmed.uppercase(Locale.ROOT).replace(' ', '_').replace('-', '_')
        LEGACY_LANGUAGE_MAP[normalizedKey]?.let { return it }

        val parts = trimmed.replace('_', '-').split('-').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.size > 2) {
            throw IllegalArgumentException("Unsupported language code: $targetLanguage")
        }

        val lang = parts[0].lowercase(Locale.ROOT)
        if (!lang.all { it in 'a'..'z' } || lang.length !in 2..3) {
            throw IllegalArgumentException("Unsupported language code: $targetLanguage")
        }

        return if (parts.size == 2) {
            val region = parts[1].uppercase(Locale.ROOT)
            "$lang-$region"
        } else {
            lang
        }
    }

    suspend fun translateText(
        text: String,
        targetLanguage: String,
    ): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext text
        val targetIso = resolveTargetLanguageCode(targetLanguage)
        translateViaGoogle(text, targetIso)
    }

    suspend fun translate(
        lyrics: String,
        targetLanguage: String,
        cacheDir: File? = null,
        cacheKey: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val document = AiLyricsDocumentParser.parse(lyrics)
        if (document.segments.isEmpty()) return@withContext lyrics

        val targetIso = resolveTargetLanguageCode(targetLanguage)
        val cacheFile = resolveCacheFile(cacheDir, cacheKey, targetIso)
        if (cacheFile != null) {
            readCachedTranslations(cacheFile, document.segments)?.let { cached ->
                return@withContext document.rebuild(cached)
            }
        }

        val translatedSegments = mutableMapOf<Int, String>()
        val unisonResult = runCatching {
            translateBatchViaUnison(document.segments, targetIso)
        }.getOrNull()

        if (unisonResult != null) {
            translatedSegments.putAll(unisonResult)
        }

        val missingSegments = document.segments.filter { !translatedSegments.containsKey(it.id) }
        if (missingSegments.isNotEmpty()) {
            missingSegments.chunkedForTranslator().forEach { batch ->
                translateBatchViaGoogle(batch, targetIso, translatedSegments)
            }
        }

        if (cacheFile != null && translatedSegments.size == document.segments.size) {
            writeCachedTranslations(cacheFile, document.segments, translatedSegments)
        }

        document.rebuild(translatedSegments)
    }

    private fun translateBatchViaUnison(
        segments: List<AiLyricsSegment>,
        targetIso: String,
    ): Map<Int, String> {
        val linesArray = JSONArray()
        segments.forEach { linesArray.put(it.text) }

        val payload = JSONObject()
            .put("lines", linesArray)
            .put("to", targetIso)
            .toString()

        val request = Request.Builder()
            .url(UNISON_URL)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unison HTTP ${response.code}")
            }
            val body = response.body.string()
            val json = JSONObject(body)
            val lines = json.optJSONArray("lines") ?: throw IOException("Unison missing lines array")

            val result = mutableMapOf<Int, String>()
            val count = minOf(segments.size, lines.length())
            for (i in 0 until count) {
                val item = lines.optJSONObject(i) ?: continue
                val needsTranslation = item.optBoolean("needsTranslation", true)
                if (!needsTranslation) {
                    result[segments[i].id] = segments[i].text
                } else {
                    val translation = item.optString("translation", "").trim()
                    if (translation.isNotEmpty()) {
                        result[segments[i].id] = translation
                    }
                }
            }
            return result
        }
    }

    private fun translateBatchViaGoogle(
        batch: List<AiLyricsSegment>,
        targetIso: String,
        out: MutableMap<Int, String>,
    ) {
        if (batch.size == 1) {
            val segment = batch[0]
            out[segment.id] = translateViaGoogle(segment.text, targetIso).trim()
            return
        }

        val joined = batch.joinToString(separator = BATCH_SEPARATOR) { it.text }
        val translatedJoined = translateViaGoogle(joined, targetIso)
        val parts = splitTranslatedBatch(translatedJoined, batch.size)

        if (parts != null) {
            batch.forEachIndexed { index, segment ->
                out[segment.id] = parts[index].trim()
            }
        } else {
            batch.forEach { segment ->
                out[segment.id] = translateViaGoogle(segment.text, targetIso).trim()
            }
        }
    }

    private fun splitTranslatedBatch(
        translated: String,
        expectedSize: Int,
    ): List<String>? {
        val exact = translated.split(BATCH_SEPARATOR)
        if (exact.size == expectedSize) return exact

        val newlineSplit = translated.lines().filter { it.isNotBlank() }
        if (newlineSplit.size == expectedSize) return newlineSplit

        return null
    }

    private fun translateViaGoogle(
        text: String,
        targetIso: String,
    ): String {
        val primaryResult = runCatching {
            executeGoogleTranslateRequest(
                baseUrl = GOOGLE_PRIMARY_URL,
                clientParam = "gtx",
                text = text,
                targetIso = targetIso,
            )
        }
        if (primaryResult.isSuccess) {
            return primaryResult.getOrThrow()
        }

        return executeGoogleTranslateRequest(
            baseUrl = GOOGLE_FALLBACK_URL,
            clientParam = "dict-chrome-ex",
            text = text,
            targetIso = targetIso,
        )
    }

    private fun executeGoogleTranslateRequest(
        baseUrl: String,
        clientParam: String,
        text: String,
        targetIso: String,
    ): String {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("client", clientParam)
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetIso)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 429 || !response.isSuccessful) {
                throw IOException("Google Translate HTTP ${response.code}")
            }
            val body = response.body.string()
            val root = JSONArray(body)
            val sentences = root.optJSONArray(0) ?: throw IOException("Malformed Google Translate response")
            val builder = StringBuilder()
            for (i in 0 until sentences.length()) {
                val part = sentences.optJSONArray(i)?.optString(0).orEmpty()
                builder.append(part)
            }
            return builder.toString()
        }
    }

    private fun resolveCacheFile(
        cacheDir: File?,
        cacheKey: String?,
        targetIso: String,
    ): File? {
        if (cacheDir == null || cacheKey.isNullOrBlank()) return null
        val safeKey = cacheKey.replace(SAFE_CACHE_KEY_REGEX, "_")
        val dir = File(cacheDir, "lyrics_translations")
        return File(dir, "${safeKey}_$targetIso.json")
    }

    private fun readCachedTranslations(
        cacheFile: File,
        segments: List<AiLyricsSegment>,
    ): Map<Int, String>? {
        if (!cacheFile.exists()) return null
        return runCatching {
            val json = JSONObject(cacheFile.readText())
            val lines = json.optJSONArray("lines") ?: return null
            if (lines.length() != segments.size) return null
            val out = mutableMapOf<Int, String>()
            for (i in segments.indices) {
                val translated = lines.optString(i, "")
                if (translated.isBlank()) return null
                out[segments[i].id] = translated
            }
            out
        }.getOrElse {
            runCatching { cacheFile.delete() }
            null
        }
    }

    private fun writeCachedTranslations(
        cacheFile: File,
        segments: List<AiLyricsSegment>,
        translations: Map<Int, String>,
    ) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val lines = JSONArray()
            segments.forEach { segment ->
                lines.put(translations[segment.id] ?: segment.text)
            }
            val json = JSONObject().put("lines", lines)
            cacheFile.writeText(json.toString())
        }
    }

    private fun List<AiLyricsSegment>.chunkedForTranslator(): List<List<AiLyricsSegment>> {
        val chunks = ArrayList<List<AiLyricsSegment>>()
        val current = ArrayList<AiLyricsSegment>()
        var currentChars = 0

        forEach { segment ->
            val nextSize = currentChars + segment.text.length
            if (current.isNotEmpty() && (current.size >= MAX_BATCH_ITEMS || nextSize > MAX_BATCH_CHARS)) {
                chunks.add(current.toList())
                current.clear()
                currentChars = 0
            }
            current.add(segment)
            currentChars += segment.text.length
        }

        if (current.isNotEmpty()) chunks.add(current.toList())
        return chunks
    }

    fun formatLyricsSyncOffset(offsetMs: Int): String {
        val sign = if (offsetMs >= 0) "+" else "-"
        val absOffset = abs(offsetMs)
        val seconds = absOffset / 1000
        val millis = (absOffset % 1000) / 10
        return "%s%d.%02d s".format(sign, seconds, millis)
    }
}
