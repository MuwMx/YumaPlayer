/*
 * YumaPlayer (2026) | Adapted from Metrolist (GPL-3.0)
 * https://github.com/MetrolistGroup/Metrolist
 */

package re.muwmix.yuma.playback.video

import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import kotlin.math.abs

object MusicVideoMatcher {
    private const val MIN_TITLE_COMPARE_LENGTH = 3
    private const val MIN_ARTIST_NAME_LENGTH = 3
    private const val LEVENSHTEIN_TITLE_THRESHOLD = 0.75
    private const val LEVENSHTEIN_ARTIST_THRESHOLD = 0.80
    private const val DURATION_TOLERANCE_SECONDS = 30
    private const val MAX_VIDEO_DURATION_RATIO = 2
    private const val MAX_VIDEO_DURATION_DELTA_SECONDS = 90

    private val NON_WORD_PATTERN = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val BRACKETED_CONTENT_PATTERN = Regex("""[\(\[\{][^()\[\]{}]*[\)\]\}]""")
    private val TITLE_SUFFIX_PATTERN = Regex("""^(?:19|20)\d{2}|pt\s*\d+|part\s*\d+|vol\s*\d+$""", RegexOption.IGNORE_CASE)
    private val ARTIST_SEPARATOR_PATTERN = Regex("""^(?:\s*:\s*|\s+[-–—~|/•]\s*|\s*[/|•]\s*)""")
    private val DELIMITER_REGEX = Regex("""\s+[-–—~]\s+|\s*[:|/•]\s*|\s*//\s*""")

    private val BRACKETED_DECORATOR_PATTERN =
        Regex(
            """[\(\[\{]\s*(?:official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|audio|video|mv|m/v|hd|hq|4k|1080p)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
    private val DECORATOR_PATTERN =
        Regex(
            """\b(official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|mv|m/v|hd|hq|4k|1080p)\b""",
            RegexOption.IGNORE_CASE,
        )
    private val NON_OFFICIAL_VARIANT_PATTERN =
        Regex(
            """\b(remix|remaster|cover|karaoke|instrumental|acapella|a cappella|reverb|slowed|sped[ -_]?up|bass[ -_]?boosted|nightcore|tutorial|lyrics?|lyric[ -]?video|lyrics[ -]?video|loop|8d|8d audio|extended|extended[ -]?version|new[ -]?version|alternate[ -]?version|re[ -]?recorded|rerecorded|remake|re[ -]?mastered|\d{4}[ -]?version|deluxe[ -]?version|ai[ -]?(?:cover|version|remix)|live[ -]?(?:performance|session|version|at|in|from|on|recording)|acoustic|visuali[sz]er|audio[ -]?only|fan[ -]?made|reaction|behind[ -]?the[ -]?scenes|trailer|teaser|from[ -]?the[ -]?album|10[ -]?hours|1[ -]?hour|compilation|mashup|mega[ -]?mix|medley)\b|[\(\[-]\s*(?:ai|live)\s*(?:[\)\]]|$)""",
            RegexOption.IGNORE_CASE,
        )
    private val DISQUALIFYING_VARIANT_PATTERNS =
        listOf(
            "cover", "remix", "mashup", "medley", "karaoke", "instrumental",
            "tribute", "parody", "reaction", "tutorial", "piano tutorial",
            "guitar tutorial", "how to play", "lesson", "ai cover", "ai version",
            "ai remix", "fan made",
            "fan-made", "fanmade", "slowed", "sped up", "sped-up", "speed up",
            "nightcore", "8d audio", "8d", "gameplay", "walkthrough", "teaser",
            "trailer", "behind the scenes", "synthesia",
            "anime", "amv", "edit", "status", "whatsapp", "lofi", "lo-fi",
            "lo fi", "lyrical", "lyric video", "lyrics video", "audio only",
            "full audio", "official audio", "jukebox", "unplugged", "reprise",
            "live performance", "live session", "live version", "live at",
            "live in", "live from", "live on", "live recording",
            "concert", "visualizer", "visualiser",
        ).map { variant ->
            val word = normalizeTitle(variant)
            Regex("""(?:\b|\s|^)${Regex.escape(word)}(?:\b|\s|$)""", RegexOption.IGNORE_CASE)
        }

    fun findBestMatch(
        trackTitle: String,
        trackArtists: List<String>,
        trackDurationSec: Int?,
        candidates: List<YTItem>,
        requireOfficialMusicVideo: Boolean = true,
    ): SongItem? {
        val videos =
            candidates
                .filterIsInstance<SongItem>()
                .filter { candidate ->
                    val mvt = candidate.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
                    if (requireOfficialMusicVideo) {
                        if (!mvt.equals("MUSIC_VIDEO_TYPE_OMV", ignoreCase = true)) return@filter false
                    } else {
                        // For remix / non-original variants, allow OMV or UGC videos but never static ATV art tracks.
                        if (mvt.equals("MUSIC_VIDEO_TYPE_ATV", ignoreCase = true)) return@filter false
                    }
                    durationCompatible(trackDurationSec, candidate.duration)
                }
        if (videos.isEmpty()) return null

        val artistNames = trackArtists.map(::normalizeName).filter { it.isNotBlank() }.toSet()
        val coreTrack = cleanCoreTitle(trackTitle)

        val eligible =
            videos.filter { candidate ->
                if (isDisqualifiedVariant(trackTitle, candidate.title)) return@filter false
                val matchesTitle = titleMatches(candidate.title, trackTitle, artistNames)
                if (!matchesTitle) return@filter false

                val candidateArtistNames = candidate.artists.map { it.name }
                val artistMatches =
                    artistNames.isEmpty() ||
                        candidateMatchesTrackArtist(candidateArtistNames, artistNames)
                if (!artistMatches) return@filter false

                val coreCandidate = cleanCoreTitle(candidate.title)
                val strippedCandidate = cleanCoreTitle(stripArtistPrefix(candidate.title, artistNames))
                val closeTitle =
                    coreCandidate == coreTrack ||
                        strippedCandidate == coreTrack ||
                        normalizeTitle(candidate.title) == normalizeTitle(trackTitle) ||
                        levenshteinSimilarity(coreCandidate, coreTrack) >= LEVENSHTEIN_TITLE_THRESHOLD ||
                        levenshteinSimilarity(strippedCandidate, coreTrack) >= LEVENSHTEIN_TITLE_THRESHOLD

                closeTitle
            }

        val minScore = if (requireOfficialMusicVideo) 6 else 4
        return eligible
            .mapNotNull { candidate ->
                val score = scoreCandidate(trackTitle, trackDurationSec, candidate, artistNames)
                if (score >= minScore) candidate to score else null
            }.maxByOrNull { it.second }
            ?.first
    }

    internal fun cleanCoreTitle(title: String): String {
        val withoutBrackets = title.replace(BRACKETED_DECORATOR_PATTERN, " ").trim()
        val withoutDecorators = withoutBrackets.replace(DECORATOR_PATTERN, " ").trim()
        val cleaned = withoutDecorators.ifBlank { withoutBrackets.ifBlank { title } }
        return normalizeTitle(cleaned)
    }

    internal fun cleanBaseVariantTitle(title: String): String {
        var current = title
        while (true) {
            val next =
                BRACKETED_CONTENT_PATTERN.replace(current) { match ->
                    if (isNonOriginalVariantTitle(match.value)) " " else match.value
                }
            if (next == current) break
            current = next
        }
        val segments = current.split(DELIMITER_REGEX)
        if (segments.size > 1) {
            val kept = segments.dropLastWhile { isNonOriginalVariantTitle(it) }
            if (kept.isNotEmpty()) {
                current = kept.joinToString(" ")
            }
        }
        var core = cleanCoreTitle(current)
        for (pattern in DISQUALIFYING_VARIANT_PATTERNS) {
            core = core.replace(pattern, " ")
        }
        core = core.replace(NON_OFFICIAL_VARIANT_PATTERN, " ")
        return normalizeTitle(core)
    }

    private fun variantBaseCoresCompatible(trackTitle: String, candidateTitle: String): Boolean {
        if (!isNonOriginalVariantTitle(trackTitle) || !isNonOriginalVariantTitle(candidateTitle)) {
            return true
        }
        val baseTrack = cleanBaseVariantTitle(trackTitle)
        val baseCandidate = cleanBaseVariantTitle(candidateTitle)
        if (baseTrack.isEmpty() || baseCandidate.isEmpty()) return true
        return baseTrack == baseCandidate ||
            levenshteinSimilarity(baseTrack, baseCandidate) >= LEVENSHTEIN_TITLE_THRESHOLD
    }

    internal fun stripArtistPrefix(title: String, artistNames: Set<String>): String {
        for (artist in artistNames) {
            if (artist.isBlank()) continue
            val pattern = Regex("""^${Regex.escape(artist)}(?:\s*:\s*|\s+[-–—~|/•]\s*|\s*[/|•]\s*)""", RegexOption.IGNORE_CASE)
            pattern.find(title)?.let { return title.substring(it.range.last + 1).trim() }
            if (normalizeTitle(title).startsWith(normalizeName(artist))) {
                val after = title.drop(artist.length).trimStart()
                ARTIST_SEPARATOR_PATTERN.find(after)?.let { return after.substring(it.range.last + 1).trim() }
            }
        }
        return title
    }

    internal fun titleMatches(videoTitle: String, trackTitle: String, artistNames: Set<String> = emptySet()): Boolean {
        val normVideo = normalizeTitle(videoTitle)
        val normTrack = normalizeTitle(trackTitle)
        if (normVideo.isBlank() || normTrack.length < MIN_TITLE_COMPARE_LENGTH) return false
        if (normVideo == normTrack) return true

        val stripped = if (artistNames.isNotEmpty()) stripArtistPrefix(videoTitle, artistNames) else videoTitle
        if (!variantBaseCoresCompatible(trackTitle, stripped)) return false
        val coreTrack = cleanCoreTitle(trackTitle)
        val coreVideo = cleanCoreTitle(stripped)
        if (coreTrack.isBlank() || coreVideo.isBlank()) return false
        if (coreTrack == coreVideo || normVideo == coreTrack || normalizeTitle(stripped) == coreTrack) return true

        if (coreVideo.startsWith(coreTrack)) {
            val rem = coreVideo.removePrefix(coreTrack).trim()
            if (rem.isBlank() || rem.all { it.isDigit() || it.isWhitespace() } || rem.matches(TITLE_SUFFIX_PATTERN)) {
                return true
            }
        }
        if (levenshteinSimilarity(coreTrack, coreVideo) >= LEVENSHTEIN_TITLE_THRESHOLD) return true

        for (segment in videoTitle.split(DELIMITER_REGEX).map { it.trim() }.filter { it.isNotBlank() }) {
            val coreSeg = cleanCoreTitle(segment)
            if (coreSeg == coreTrack || levenshteinSimilarity(coreSeg, coreTrack) >= LEVENSHTEIN_TITLE_THRESHOLD) {
                return true
            }
        }
        return coreTrack.startsWith(coreVideo) &&
            coreVideo.length >= 6 &&
            coreVideo.length.toDouble() / coreTrack.length >= 0.6
    }

    internal fun isDisqualifiedVariant(trackTitle: String, candidateTitle: String): Boolean {
        val normTrack = normalizeTitle(trackTitle)
        val normCandidate = normalizeTitle(candidateTitle)
        return DISQUALIFYING_VARIANT_PATTERNS.any { !it.containsMatchIn(normTrack) && it.containsMatchIn(normCandidate) }
    }

    internal fun isNonOriginalVariantTitle(title: String): Boolean {
        val norm = normalizeTitle(title)
        return DISQUALIFYING_VARIANT_PATTERNS.any { it.containsMatchIn(norm) } ||
            NON_OFFICIAL_VARIANT_PATTERN.containsMatchIn(title)
    }

    private fun candidateMatchesTrackArtist(candidateArtists: List<String>, trackArtistNames: Set<String>): Boolean =
        candidateArtists.any { raw ->
            val norm = normalizeName(raw)
            norm.isNotBlank() &&
                trackArtistNames.any { trackName ->
                    norm == trackName ||
                        (
                            norm.length >= MIN_ARTIST_NAME_LENGTH &&
                                trackName.length >= MIN_ARTIST_NAME_LENGTH &&
                                (norm.contains(trackName) || trackName.contains(norm) || levenshteinSimilarity(norm, trackName) >= LEVENSHTEIN_ARTIST_THRESHOLD)
                        )
                }
        }

    private fun scoreCandidate(
        trackTitle: String,
        trackDurationSec: Int?,
        candidate: SongItem,
        trackArtistNames: Set<String>,
    ): Int {
        var score = 1
        val musicVideoType = candidate.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
        if (musicVideoType == "MUSIC_VIDEO_TYPE_OMV") score += 4
        else if (musicVideoType == "MUSIC_VIDEO_TYPE_ATV") score -= 5

        val coreTrack = cleanCoreTitle(trackTitle)
        val coreCand = cleanCoreTitle(candidate.title)
        val strippedCand = cleanCoreTitle(stripArtistPrefix(candidate.title, trackArtistNames))
        val sim = maxOf(levenshteinSimilarity(coreTrack, coreCand), levenshteinSimilarity(coreTrack, strippedCand))
        score += when {
            coreCand == coreTrack || strippedCand == coreTrack || sim >= 0.95 -> 3
            sim >= 0.80 -> 2
            sim >= 0.70 -> 1
            else -> 0
        }
        val candDuration = candidate.duration
        if (trackDurationSec != null && candDuration != null && trackDurationSec > 0 && candDuration > 0) {
            if (abs(trackDurationSec - candDuration) <= DURATION_TOLERANCE_SECONDS) score += 2
        }
        if (NON_OFFICIAL_VARIANT_PATTERN.containsMatchIn(candidate.title) &&
            !NON_OFFICIAL_VARIANT_PATTERN.containsMatchIn(trackTitle)
        ) {
            score -= 10
        }
        return score
    }

    private fun durationCompatible(trackSec: Int?, candSec: Int?): Boolean {
        if (trackSec == null || candSec == null || trackSec <= 0 || candSec <= 0) return true
        return candSec <= trackSec * MAX_VIDEO_DURATION_RATIO ||
            candSec - trackSec <= MAX_VIDEO_DURATION_DELTA_SECONDS
    }

    internal fun normalizeTitle(title: String): String = title.lowercase().replace(NON_WORD_PATTERN, " ").trim()

    internal fun normalizeName(name: String): String = normalizeTitle(name)

    internal fun levenshteinSimilarity(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        val maxLen = maxOf(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        val dp = IntArray(s2.length + 1) { it }
        for (i in 1..s1.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..s2.length) {
                val temp = dp[j]
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return 1.0 - (dp[s2.length].toDouble() / maxLen)
    }
}
