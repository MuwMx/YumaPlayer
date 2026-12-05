package com.yuma.tidal.matching

import com.yuma.domain.model.*
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.TidalTrack
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * TIDAL Track Matcher - Ported from Zero Music mediaEngine.cjs matchTrackOnTidal()
 * Implements multi-query search with ISRC exact match + fuzzy scoring
 */
class TidalTrackMatcher(
    private val tidalApi: TidalApi,
    private val dispatcher: CoroutineDispatcher,
) {

    companion object {
        private const val VARIANT_WORDS = setOf(
            "remix", "karaoke", "cover", "tribute", "instrumental",
            "acapella", "acoustic", "live", "sped", "slowed", "nightcore",
            "demo", "edit", "mix", "version", "unplugged", "orchestral", "piano",
        )

        private const val TITLE_EXACT_BONUS = 65
        private const val TITLE_PARTIAL_BONUS = 35
        private const val ARTIST_EXACT_BONUS = 45
        private const val ARTIST_PARTIAL_BONUS = 25
        private const val DURATION_EXACT_BONUS = 22
        private const val DURATION_CLOSE_BONUS = 8
        private const val HIRES_BONUS = 12
        private const val LOSSLESS_BONUS = 6
        private const val VARIANT_PENALTY = 45
    }

    /**
     * Match a track against TIDAL catalog
     * Returns the best matching TidalTrack or null if not found
     */
    suspend fun matchTrack(
        track: Track,
        countryCode: String = "BR",
        excludeTidalId: String? = null
    ): Result<TidalTrack> = withContext(dispatcher) {
        try {
            val primaryArtist = track.artist.split(Regex("""[,;&/]|\s+(?:and|&)\s+""")).firstOrNull { it.isNotBlank() }?.trim() ?: track.artist
            val baseTitle = stripTitleSuffixes(track.title)

            // Build search queries (multi-query strategy from Zero Music)
            val queries = buildSearchQueries(primaryArtist, baseTitle)

            var bestMatch: TidalTrack? = null
            var bestScore = -1

            for (query in queries) {
                val searchResult = tidalApi.searchTracks(query, 15, countryCode)
                if (searchResult.isFailure) continue

                val candidates = searchResult.getOrNull()!!
                    .filter { it.tidalId != excludeTidalId }
                    .filter { it.duration > 0 }

                if (candidates.isEmpty()) continue

                // 1. Exact ISRC match (highest priority)
                if (track.isrc != null) {
                    val isrcMatches = candidates.filter { it.isrc?.uppercase() == track.isrc!!.uppercase() }
                    if (isrcMatches.isNotEmpty()) {
                        // Prefer Hi-Res > Lossless
                        isrcMatches.sortByDescending { it.quality }
                        return Result.success(isrcMatches.first())
                    }
                }

                // 2. Fuzzy scoring
                for (candidate in candidates) {
                    if (hasVariantMismatch(track.title, candidate.title) ||
                        hasVariantMismatch(track.title, candidate.album?.title ?: "")) {
                        continue
                    }

                    val score = calculateScore(track, candidate, primaryArtist, baseTitle)
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = candidate
                    }
                }

                if (bestMatch != null) break // Use first query that yields results
            }

            return if (bestMatch != null) Result.success(bestMatch!!) else Result.failure(Exception("No match found in TIDAL catalog"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildSearchQueries(primaryArtist: String, baseTitle: String): List<String> {
        val cleanNormalized = "${normalizeCompare(primaryArtist)} ${normalizeCompare(baseTitle)}".trim()
        return listOf(
            "$primaryArtist $baseTitle",
            cleanNormalized,
            baseTitle,
        ).distinct().filter { it.length >= 2 }
    }

    private fun calculateScore(
        track: Track,
        candidate: TidalTrack,
        primaryArtist: String,
        baseTitle: String
    ): Int {
        val targetTitle = normalizeCompare(stripTitleSuffixes(baseTitle))
        val targetArtist = normalizeCompare(primaryArtist)
        val candidateTitle = normalizeCompare(stripTitleSuffixes(candidate.title))
        val candidateArtist = normalizeCompare(candidate.displayArtist)

        var score = 0

        // Title matching
        if (candidateTitle == targetTitle) score += TITLE_EXACT_BONUS
        else if (candidateTitle.contains(targetTitle) || targetTitle.contains(candidateTitle)) score += TITLE_PARTIAL_BONUS

        // Artist matching
        if (candidateArtist == targetArtist) score += ARTIST_EXACT_BONUS
        else if (candidateArtist.contains(targetArtist) || targetArtist.contains(candidateArtist)) score += ARTIST_PARTIAL_BONUS

        // Duration matching
        if (track.durationSec > 0 && candidate.duration > 0) {
            val diff = abs(track.durationSec - candidate.duration)
            if (diff <= 4) score += DURATION_EXACT_BONUS
            else if (diff <= 10) score += DURATION_CLOSE_BONUS
            else score -= minOf(35, diff)
        }

        // Quality bonuses
        val tags = candidate.mediaMetadata?.tags ?: emptyList()
        if (tags.contains("HIRES_LOSSLESS") || candidate.audioQuality == "HI_RES_LOSSLESS") score += HIRES_BONUS
        else if (tags.contains("LOSSLESS") || candidate.audioQuality == "LOSSLESS") score += LOSSLESS_BONUS

        return score
    }

    // Text normalization (ported from Zero Music)
    private fun normalizeCompare(str: String): String {
        return str.lowercase()
            .replace(Regex("""[̀-ͯ]"""), "") // Remove diacritics
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun stripTitleSuffixes(title: String): String {
        var cur = title.trim()
        for (i in 0..3) {
            val next = cur.replace(
                Regex("""\s*(?:-\s*(?:remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|album version|original version|radio edit|single version|explicit|clean|from\s+"[^"]*")|\((?:feat\.|ft\.|with|remaster(?:ed)?|\d{4}\s+remaster|from\s+"[^"]*")[^)]*\)|\[[^\]]*(?:remaster|version|edit|from)[^\]]*\])\s*$""", RegexOption.IGNORE_CASE),
                ""
            ).trim()
            if (next == cur) break
            cur = next
        }
        return cur
    }

    private fun hasVariantMismatch(originalTitle: String, candidateTitle: String): Boolean {
        val originalWords = normalizeCompare(originalTitle).split(" ").filter { it.isNotBlank() }.toSet()
        val candidateWords = normalizeCompare(candidateTitle).split(" ").filter { it.isNotBlank() }
        return candidateWords.any { word -> word in VARIANT_WORDS && word !in originalWords }
    }
}