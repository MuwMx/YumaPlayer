/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ai

import org.json.JSONArray
import org.json.JSONObject

private val CodeFenceRegex =
    Regex("```[a-zA-Z]*\\s*(.*?)\\s*```", setOf(RegexOption.DOT_MATCHES_ALL))

internal fun extractJsonArray(raw: String): JSONArray {
    val fenceMatch = CodeFenceRegex.find(raw)
    val searchText = if (fenceMatch != null) fenceMatch.groupValues[1].trim() else raw.trim()
    extractBalancedJsonArray(searchText)?.let { return it }
    if (fenceMatch != null) {
        extractBalancedJsonArray(raw)?.let { return it }
    }
    throw IllegalArgumentException("AI response did not contain a JSON array")
}

private fun extractBalancedJsonArray(text: String): JSONArray? {
    var index = 0
    while (index < text.length) {
        val start = text.indexOf('[', startIndex = index)
        if (start < 0) return null
        val end = findMatchingBracket(text, start)
        if (end > start && startsWithJsonArrayElement(text, start + 1)) {
            val candidate = text.substring(start, end + 1)
            val parsed = runCatching { JSONArray(candidate) }.getOrNull()
            if (parsed != null) return parsed
        }
        index = start + 1
    }
    return null
}

private fun startsWithJsonArrayElement(
    text: String,
    startIndex: Int,
): Boolean {
    var i = startIndex
    while (i < text.length && text[i].isWhitespace()) i++
    if (i >= text.length) return false
    return when (val ch = text[i]) {
        '"', '{', '[', ']', '-' -> true
        in '0'..'9' -> true
        't' -> matchesJsonLiteral(text, i, "true")
        'f' -> matchesJsonLiteral(text, i, "false")
        'n' -> matchesJsonLiteral(text, i, "null")
        else -> false
    }
}

private fun matchesJsonLiteral(
    text: String,
    startIndex: Int,
    literal: String,
): Boolean {
    if (!text.regionMatches(startIndex, literal, 0, literal.length)) return false
    val after = text.getOrNull(startIndex + literal.length) ?: return false
    return after == ',' || after == ']' || after.isWhitespace()
}

private fun findMatchingBracket(
    text: String,
    start: Int,
): Int {
    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until text.length) {
        val ch = text[i]
        if (escaped) {
            escaped = false
            continue
        }
        if (ch == '\\' && inString) {
            escaped = true
            continue
        }
        if (ch == '"') {
            inString = !inString
            continue
        }
        if (inString) continue
        when (ch) {
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return -1
}

internal fun JSONObject.readErrorMessage(): String? {
    val errorObject = optJSONObject("error")
    errorObject?.nonBlankString("message")?.let { return it }
    if (errorObject == null) {
        nonBlankString("error")?.let { return it }
    }
    nonBlankString("message")?.let { return it }
    nonBlankString("detail")?.let { return it }
    val firstError = optJSONArray("errors")?.optJSONObject(0)
    firstError?.nonBlankString("message")?.let { return it }
    return null
}

private fun JSONObject.nonBlankString(key: String): String? =
    if (!has(key) || isNull(key)) {
        null
    } else {
        (opt(key) as? String)?.takeIf { it.isNotBlank() }
    }
