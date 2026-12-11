// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.aicontentfilter

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import timber.log.Timber

internal data class ParsedBlocklist(
    val ids: Set<String> = emptySet(),
    val names: Set<String> = emptySet(),
    val entryCount: Int = 0,
) {
    fun isNotEmpty(): Boolean = ids.isNotEmpty() || names.isNotEmpty()
}

private val blocklistJson = Json { ignoreUnknownKeys = true }

private val JSON_ID_KEYS = listOf("channelId", "channel_id", "id", "ucId", "uc_id")
private val JSON_NAME_KEYS =
    listOf(
        "name",
        "channel",
        "channelName",
        "channel_name",
        "artist",
        "artistName",
        "artist_name",
        "title",
        "channelTitle",
        "channel_title",
        "handle",
    )
private val JSON_WRAPPER_KEYS =
    listOf("channels", "artists", "blocklist", "suspects", "items", "data", "list", "entries")
private val CSV_HEADER_TOKENS = setOf("id", "artist_id", "spotify_id", "artist", "artist_name", "name")
private val CSV_HEADER_EXACT_TOKENS = setOf("artist_id", "spotify_id", "artist_name")
private val SPOTIFY_ID_REGEX = Regex("^[A-Za-z0-9]{22}$")

internal fun parseYouTubeBlocklistJson(raw: String): ParsedBlocklist {
    val root =
        try {
            blocklistJson.parseToJsonElement(raw)
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse YouTube AI blocklist JSON")
            return ParsedBlocklist()
        }
    val ids = HashSet<String>()
    val names = HashSet<String>()
    var count = 0

    fun extractFromObject(obj: JsonObject) {
        var added = false
        for (key in JSON_ID_KEYS) {
            val value = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!value.isNullOrEmpty()) {
                ids.add(value)
                normalizeChannelKey(value)?.let(names::add)
                added = true
            }
        }
        for (key in JSON_NAME_KEYS) {
            val value = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!value.isNullOrEmpty()) {
                normalizeChannelKey(value)?.let(names::add)
                added = true
            }
        }
        if (added) count++
    }

    fun extractFromArray(array: JsonArray) {
        for (element in array) {
            when (element) {
                is JsonPrimitive -> {
                    val value = element.contentOrNull?.trim()
                    if (!value.isNullOrEmpty()) {
                        if (isYouTubeChannelId(value)) {
                            ids.add(value)
                        }
                        normalizeChannelKey(value)?.let(names::add)
                        count++
                    }
                }

                is JsonObject -> {
                    extractFromObject(element)
                }

                else -> Unit
            }
        }
    }

    fun extractFromElement(element: JsonElement) {
        when (element) {
            is JsonArray -> extractFromArray(element)
            is JsonObject -> {
                var foundWrapperArray = false
                for (wrapperKey in JSON_WRAPPER_KEYS) {
                    val nested = element[wrapperKey] as? JsonArray
                    if (nested != null) {
                        extractFromArray(nested)
                        foundWrapperArray = true
                    }
                }
                if (!foundWrapperArray) {
                    extractFromObject(element)
                    for ((key, value) in element) {
                        val trimmedKey = key.trim()
                        val keyIsId = isYouTubeChannelId(trimmedKey)
                        if (keyIsId) {
                            ids.add(trimmedKey)
                            normalizeChannelKey(trimmedKey)?.let(names::add)
                        }
                        when (value) {
                            is JsonPrimitive -> {
                                if (keyIsId) {
                                    val str = value.contentOrNull?.trim()
                                    if (!str.isNullOrEmpty()) {
                                        normalizeChannelKey(str)?.let(names::add)
                                    }
                                    count++
                                }
                            }

                            is JsonObject -> {
                                extractFromObject(value)
                            }

                            is JsonArray -> {
                                extractFromArray(value)
                            }
                        }
                    }
                }
            }

            else -> Unit
        }
    }

    extractFromElement(root)
    return ParsedBlocklist(
        ids = ids,
        names = names,
        entryCount = count.coerceAtLeast(maxOf(ids.size, names.size)),
    )
}

internal fun parseSpotifyCsv(raw: String): ParsedBlocklist {
    val ids = HashSet<String>()
    val names = HashSet<String>()
    var count = 0

    raw.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEach
        val fields = parseCsvLine(line)
        if (fields.isEmpty()) return@forEach
        if (isCsvHeader(fields)) return@forEach

        var rowAdded = false
        for (field in fields) {
            val trimmed = field.trim()
            if (trimmed.isEmpty()) continue
            val spotifyId = extractSpotifyArtistId(trimmed)
            if (spotifyId != null) {
                ids.add(spotifyId)
                rowAdded = true
            } else {
                normalizeChannelKey(trimmed)?.let { normalized ->
                    names.add(normalized)
                    rowAdded = true
                }
            }
        }
        if (rowAdded) count++
    }

    return ParsedBlocklist(
        ids = ids,
        names = names,
        entryCount = count.coerceAtLeast(maxOf(ids.size, names.size)),
    )
}

private fun parseCsvLine(line: String): List<String> {
    val fields = ArrayList<String>(4)
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }

            c == ',' && !inQuotes -> {
                fields.add(current.toString())
                current.setLength(0)
            }

            else -> current.append(c)
        }
        i++
    }
    fields.add(current.toString())
    return fields
}

private fun isCsvHeader(fields: List<String>): Boolean {
    val first = fields.firstOrNull()?.trim()?.lowercase().orEmpty()
    return first in CSV_HEADER_TOKENS ||
        fields.any { it.trim().lowercase() in CSV_HEADER_EXACT_TOKENS }
}

private fun extractSpotifyArtistId(value: String): String? {
    val clean = value.removePrefix("spotify:artist:").trim()
    return clean.takeIf { SPOTIFY_ID_REGEX.matches(it) }
}

private fun isYouTubeChannelId(value: String): Boolean =
    value.startsWith("UC") && value.length >= 20 && !value.contains(' ')
