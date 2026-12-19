/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify.matching

import re.muwmix.yuma.spotify.models.SpotifyTrack
import kotlin.math.abs

data class TrackQuery(
    val artist: String,
    val title: String,
    val album: String? = null,
    val isrc: String? = null,
    val durationMs: Long? = null,
    val explicit: Boolean? = null,
    val spotifyUri: String? = null,
    val trackId: Long? = null,
)

/**
 * Pure, bulletproof scorer for the Spotify-URI resolver.
 * Philosophy: NEVER accept a wrong recording (live/cover/sped-up/karaoke/alt-mix).
 */
class SpotifySearchScorer(private val matcher: TrackMatcher) {

    data class Decision(val accepted: SpotifyTrack?, val reason: String)

    data class CandidateDecision<T>(
        val accepted: T?,
        val score: Double,
        val reason: String,
    )

    data class CandidateRejectInfo(
        val id: String,
        val title: String,
        val artists: List<String>,
        val durationSec: Long,
        val pass: String,
        val reason: String,
        val titleSim: Double,
        val durDeltaSec: Long?,
        val score: Double?,
    )

    fun <T> pickGeneric(
        track: TrackQuery,
        candidates: List<T>,
        titleOf: (T) -> String,
        artistsOf: (T) -> List<String>,
        durationMsOf: (T) -> Long,
        explicitOf: (T) -> Boolean = { false },
        idOf: (T) -> String = { "" },
        onCandidateRejected: ((CandidateRejectInfo) -> Unit)? = null,
    ): CandidateDecision<T> {
        val passers = mutableListOf<T>()
        for (cand in candidates) {
            val candTitle = titleOf(cand)
            val candArtists = artistsOf(cand)
            val candDurationMs = durationMsOf(cand)
            val reject = evaluateGeneric(track, candTitle, candArtists, candDurationMs)
            if (reject == null) {
                passers.add(cand)
            } else {
                onCandidateRejected?.invoke(
                    CandidateRejectInfo(
                        id = idOf(cand),
                        title = candTitle,
                        artists = candArtists,
                        durationSec = candDurationMs / 1000L,
                        pass = "strict",
                        reason = reject.reason,
                        titleSim = reject.titleSim,
                        durDeltaSec = reject.durDeltaSec,
                        score = null,
                    ),
                )
            }
        }
        val targetDurationMs = track.durationMs
        val best = passers.minWithOrNull(
            compareBy<T> { !isCreditedTo(track.artist, artistsOf(it)) }
                .thenBy { !explicitOf(it) }
                .thenBy { targetDurationMs?.let { target -> abs(target - durationMsOf(it)) / 1000 } ?: 0L }
                .thenByDescending { effectiveTitleSim(track.title, titleOf(it)) },
        ) ?: return CandidateDecision(null, 0.0, "no candidate passed gates")
        val bestCredited = isCreditedTo(track.artist, artistsOf(best))

        val bestDur = targetDurationMs?.let { abs(it - durationMsOf(best)) / 1000 } ?: 0L
        val bestSim = effectiveTitleSim(track.title, titleOf(best))

        val ambiguous = passers.any { other ->
            val otherDur = targetDurationMs?.let { abs(it - durationMsOf(other)) / 1000 } ?: 0L
            val otherSim = effectiveTitleSim(track.title, titleOf(other))
            other !== best &&
                isCreditedTo(track.artist, artistsOf(other)) == bestCredited &&
                abs(otherSim - bestSim) <= AMBIGUOUS_TITLE_SIM &&
                abs(otherDur - bestDur) <= AMBIGUOUS_DUR_SEC &&
                !sameRecordingGeneric(
                    titleOf(best), artistsOf(best), durationMsOf(best),
                    titleOf(other), artistsOf(other), durationMsOf(other),
                )
        }

        if (ambiguous && (bestSim < 0.95 || bestDur > 2)) {
            onCandidateRejected?.invoke(
                CandidateRejectInfo(
                    id = idOf(best),
                    title = titleOf(best),
                    artists = artistsOf(best),
                    durationSec = durationMsOf(best) / 1000L,
                    pass = "strict",
                    reason = "ambiguous",
                    titleSim = bestSim,
                    durDeltaSec = bestDur,
                    score = bestSim,
                ),
            )
            return CandidateDecision(null, bestSim, "ambiguous")
        }

        return CandidateDecision(best, bestSim, "accepted")
    }

    fun pick(track: TrackQuery, candidates: List<SpotifyTrack>): Decision {
        val res = pickGeneric(
            track = track,
            candidates = candidates,
            titleOf = { it.name },
            artistsOf = { it.artists.map { a -> a.name } },
            durationMsOf = { it.durationMs.toLong() },
        )
        return Decision(res.accepted, res.reason)
    }

    fun <T> pickByTokenOverlap(
        track: TrackQuery,
        candidates: List<T>,
        titleOf: (T) -> String,
        artistsOf: (T) -> List<String>,
        durationMsOf: (T) -> Long,
        explicitOf: (T) -> Boolean = { false },
        idOf: (T) -> String = { "" },
        onCandidateRejected: ((CandidateRejectInfo) -> Unit)? = null,
    ): CandidateDecision<T>? {
        val wantsVersion = VERSION_UPLOAD_WORDS.containsMatchIn(track.title)
        val trackDurationSec = (track.durationMs ?: 0L) / 1000.0
        val trackArtists = listOf(track.artist)
        var best: T? = null
        var bestScore = 0.0
        var bestTitleSim = 0.0

        for (candidate in candidates) {
            val candidateTitle = titleOf(candidate)
            val candArtistsList = artistsOf(candidate)
            val candidateDurationMs = durationMsOf(candidate)
            val candidateDurationSec = candidateDurationMs / 1000.0
            val durDeltaSec =
                if (trackDurationSec > 0.0 && candidateDurationSec > 0.0) {
                    abs(trackDurationSec - candidateDurationSec).toLong()
                } else {
                    null
                }
            fun reportReject(reason: String, titleSim: Double, score: Double? = null) {
                onCandidateRejected?.invoke(
                    CandidateRejectInfo(
                        id = idOf(candidate),
                        title = candidateTitle,
                        artists = candArtistsList,
                        durationSec = candidateDurationMs / 1000L,
                        pass = "tokenOverlap",
                        reason = reason,
                        titleSim = titleSim,
                        durDeltaSec = durDeltaSec,
                        score = score,
                    ),
                )
            }
            if (!wantsVersion && VERSION_UPLOAD_WORDS.containsMatchIn(candidateTitle)) {
                if (onCandidateRejected != null) reportReject("uploadWords", effectiveTitleSim(track.title, candidateTitle))
                continue
            }
            if (versionConflict(track.title, candidateTitle)) {
                if (onCandidateRejected != null) reportReject("versionConflict", effectiveTitleSim(track.title, candidateTitle))
                continue
            }
            val effTitleSim = effectiveTitleSim(track.title, candidateTitle)
            if (!hasArtistEvidence(trackArtists, candidateTitle, candArtistsList, effTitleSim, durDeltaSec ?: Long.MAX_VALUE)) {
                if (onCandidateRejected != null) reportReject("artist", effTitleSim)
                continue
            }

            val candidateArtists = candArtistsList.joinToString(" ")
            val textSim =
                matcher.tokenSimilarity(
                    "${track.title} ${track.artist}",
                    "$candidateTitle $candidateArtists",
                )
            val titleSim =
                maxOf(
                    matcher.tokenSimilarity(track.title, candidateTitle),
                    matcher.tokenSimilarity(track.title, stripArtists(candidateTitle, track.artist)),
                )
            val durationOk =
                trackDurationSec > 0.0 &&
                    candidateDurationSec > 0.0 &&
                    abs(trackDurationSec - candidateDurationSec) <= TOKEN_OVERLAP_DURATION_TOLERANCE_SEC
            val credited = isCreditedTo(track.artist, candArtistsList)
            val explicitBonus = if (explicitOf(candidate)) 0.2 else 0.0
            val score = textSim + (if (durationOk) 0.6 else 0.0) + (if (credited) 0.5 else 0.0) + explicitBonus + titleSim * 0.3
            val accepted = titleSim >= 0.5 && (durationOk || titleSim >= 0.6 || textSim >= 0.55)
            if (accepted && score > bestScore) {
                best = candidate
                bestScore = score
                bestTitleSim = titleSim
            } else if (!accepted && onCandidateRejected != null) {
                val rejectReason = if (titleSim < 0.5) "titleSim" else "duration"
                reportReject(rejectReason, titleSim, score)
            }
        }

        val accepted = best ?: return null
        return CandidateDecision(
            accepted = accepted,
            score = bestScore,
            reason = "token overlap titleSimilarity=$bestTitleSim",
        )
    }

    fun hasArtistEvidence(
        trackArtists: List<String>,
        candidateTitle: String,
        candidateArtists: List<String>,
        titleSim: Double = 0.0,
        durDelta: Long = Long.MAX_VALUE,
    ): Boolean {
        val parts = trackArtists.flatMap { ArtistMatching.artistParts(it) }.distinct()
        if (parts.isEmpty()) return true
        val compactArtists =
            candidateArtists
                .flatMap { ArtistMatching.artistParts(it) + compact(it) }
                .filter { it.length >= 2 }
        val compactTitle = compact(candidateTitle)
        return parts.any { part ->
            compactTitle.contains(part) ||
                compactArtists.any { artist ->
                    artist == part ||
                        artist.contains(part) ||
                        (artist.length >= 3 && part.contains(artist)) ||
                        matcher.jaroWinklerSimilarity(part, artist) >= ARTIST_SIM_THRESHOLD
                } ||
                (titleSim >= TITLE_SIM_THRESHOLD && durDelta <= 2L && candidateArtists.any { isCrossScript(part, it) })
        }
    }

    private fun isCreditedTo(
        trackArtist: String,
        candidateArtists: List<String>,
    ): Boolean {
        val wanted = ArtistMatching.artistParts(trackArtist).map(matcher::canonicalArtist).filter { it.isNotEmpty() }
        return candidateArtists.map(::cleanArtist).any { credited ->
            wanted.any { credited == it || matcher.jaroWinklerSimilarity(credited, it) >= CREDITED_ARTIST_SIM }
        }
    }

    fun isPlausibleMatch(
        trackTitle: String,
        trackArtists: List<String>,
        trackDurationSec: Long?,
        candidateTitle: String,
        candidateArtists: List<String>,
        candidateDurationSec: Long?,
        trackExplicit: Boolean = false,
        candidateExplicit: Boolean? = null,
    ): Boolean {
        if (trackExplicit && candidateExplicit == false) return false
        val artistKnown = candidateArtists.any { it.isNotBlank() }
        val durDelta =
            if (trackDurationSec != null && candidateDurationSec != null && trackDurationSec > 0 && candidateDurationSec > 0) {
                abs(trackDurationSec - candidateDurationSec)
            } else {
                Long.MAX_VALUE
            }
        val titleSim = effectiveTitleSim(trackTitle, candidateTitle)
        if (artistKnown && !hasArtistEvidence(trackArtists, candidateTitle, candidateArtists, titleSim, durDelta)) return false
        if (versionConflict(trackTitle, candidateTitle)) return false
        if (!VERSION_UPLOAD_WORDS.containsMatchIn(trackTitle) && VERSION_UPLOAD_WORDS.containsMatchIn(candidateTitle)) return false
        val sameLength = durDelta <= DUR_TOLERANCE_SEC
        return sameLength || titlesResemble(trackTitle, candidateTitle)
    }

    private fun titlesResemble(
        trackTitle: String,
        candidateTitle: String,
    ): Boolean {
        val left = compact(matcher.canonicalTitle(trackTitle))
        val right = compact(matcher.canonicalTitle(candidateTitle))
        if (left.isEmpty() || right.isEmpty()) return false
        if (left == right) return true
        return matcher.tokenSimilarity(trackTitle, candidateTitle) >= STORED_TITLE_TOKEN_SIM ||
            effectiveTitleSim(trackTitle, candidateTitle) >= TITLE_SIM_THRESHOLD
    }

    private fun compact(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    private fun stripArtists(
        candidateTitle: String,
        trackArtist: String,
    ): String =
        trackArtist
            .split(ArtistMatching.ARTIST_PART_SEPARATOR)
            .map(String::trim)
            .filter { it.length >= 2 }
            .fold(candidateTitle) { title, artist ->
                title.replace(Regex(Regex.escape(artist), RegexOption.IGNORE_CASE), " ")
            }.replace(EDGE_SEPARATORS, "")
            .trim()

    private data class GenericRejection(
        val reason: String,
        val titleSim: Double,
        val durDeltaSec: Long?,
    )

    private fun evaluateGeneric(
        track: TrackQuery,
        candTitle: String,
        candArtists: List<String>,
        candDurationMs: Long,
    ): GenericRejection? {
        val durKnown = track.durationMs != null && track.durationMs > 0 && candDurationMs > 0
        val durDelta = if (durKnown) abs(track.durationMs - candDurationMs) / 1000 else null
        if (!durKnown || durDelta == null || durDelta > DUR_TOLERANCE_SEC) {
            return GenericRejection("duration", effectiveTitleSim(track.title, candTitle), durDelta)
        }

        val titleSim = effectiveTitleSim(track.title, candTitle)
        if (titleSim < TITLE_SIM_THRESHOLD) {
            return GenericRejection("titleSim", titleSim, durDelta)
        }

        if (!artistOkGeneric(track.artist, candArtists, candTitle, titleSim, durDelta)) {
            return GenericRejection("artist", titleSim, durDelta)
        }
        if (versionConflict(track.title, candTitle)) {
            val allowSpeedTagMismatch =
                isOnlySpeedVersionConflict(track.title, candTitle) &&
                    titleSim >= 0.95 &&
                    durDelta <= 2L
            if (!allowSpeedTagMismatch) {
                return GenericRejection("versionConflict", titleSim, durDelta)
            }
        }
        return null
    }

    fun passesGeneric(
        track: TrackQuery,
        candTitle: String,
        candArtists: List<String>,
        candDurationMs: Long,
    ): Boolean = evaluateGeneric(track, candTitle, candArtists, candDurationMs) == null

    private fun effectiveTitleSim(trackTitle: String, candTitle: String): Double {
        val normTrack = matcher.canonicalTitle(trackTitle)
        val normCand = matcher.canonicalTitle(candTitle)
        val direct = matcher.jaroWinklerSimilarity(normTrack, normCand)
        if (direct >= TITLE_SIM_THRESHOLD) return direct

        val delim = Regex("""\s*[-–—/|~～]\s*""")
        val candParts = candTitle.split(delim).map { matcher.canonicalTitle(it) }.filter { it.isNotBlank() }
        val trackParts = trackTitle.split(delim).map { matcher.canonicalTitle(it) }.filter { it.isNotBlank() }

        var maxSim = direct
        for (cp in candParts) {
            val s = matcher.jaroWinklerSimilarity(normTrack, cp)
            if (s > maxSim) maxSim = s
        }
        for (tp in trackParts) {
            val s = matcher.jaroWinklerSimilarity(tp, normCand)
            if (s > maxSim) maxSim = s
            for (cp in candParts) {
                val cross = matcher.jaroWinklerSimilarity(tp, cp)
                if (cross > maxSim) maxSim = cross
            }
        }
        return maxSim
    }

    private fun artistOkGeneric(
        trackArtist: String,
        candArtists: List<String>,
        candTitle: String,
        titleSim: Double,
        durDelta: Long,
    ): Boolean {
        val parts = ArtistMatching.artistParts(trackArtist)
        if (parts.isEmpty()) return false

        val primaryPart = parts.first()
        val primaryMatches = candArtists.any { artistPartMatches(primaryPart, it, titleSim, durDelta) }

        if (primaryMatches) {
            val allCandText = (candArtists + candTitle).joinToString(" ")
            return parts.all { part ->
                candArtists.any { artistPartMatches(part, it, titleSim, durDelta) } ||
                        artistPartMatches(part, allCandText, titleSim, durDelta) ||
                        (titleSim >= TITLE_SIM_THRESHOLD && durDelta <= 2L)
            }
        }

        return parts.any { part -> candArtists.any { artistPartMatches(part, it, titleSim, durDelta) } }
    }

    private fun artistPartMatches(
        trackPart: String,
        candArtist: String,
        titleSim: Double = 0.0,
        durDelta: Long = 999L,
    ): Boolean {
        val normTrack = matcher.canonicalArtist(trackPart)
        val normCand = matcher.canonicalArtist(candArtist)
        if (normTrack.isEmpty() || normCand.isEmpty()) return false

        val jw = matcher.jaroWinklerSimilarity(normTrack, normCand)
        if (jw >= ARTIST_SIM_THRESHOLD) return true

        if (normCand.contains(normTrack) || normTrack.contains(normCand)) return true

        val candTokens = candArtist.lowercase().split(Regex("""\W+""")).filter { it.isNotEmpty() }
        val partTokens = trackPart.lowercase().split(Regex("""\W+""")).filter { it.isNotEmpty() }
        if (ArtistMatching.containsRun(candTokens, partTokens)) return true

        if (titleSim >= TITLE_SIM_THRESHOLD && durDelta <= 2L && isCrossScript(trackPart, candArtist)) {
            return true
        }
        return false
    }

    private fun sameRecordingGeneric(
        titleA: String, artistsA: List<String>, durA: Long,
        titleB: String, artistsB: List<String>, durB: Long,
    ): Boolean {
        if (effectiveTitleSim(titleA, titleB) < TITLE_SIM_THRESHOLD) return false
        if (abs(durA - durB) / 1000 > SAME_RECORDING_DUR_SEC) return false
        val aArtists = artistsA.map { cleanArtist(it) }.filter { it.isNotBlank() }.toSet()
        val bArtists = artistsB.map { cleanArtist(it) }.filter { it.isNotBlank() }.toSet()
        if (aArtists.isEmpty() || bArtists.isEmpty()) return true
        if (aArtists == bArtists || aArtists.any { it in bArtists } || bArtists.any { it in aArtists }) return true
        return aArtists.any { a -> bArtists.any { b -> isCrossScript(a, b) } }
    }

    private fun cleanArtist(artist: String): String {
        val withoutSuffix = artist
            .replace(Regex("""\s*-\s*topic\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*official\b""", RegexOption.IGNORE_CASE), "")
        return matcher.canonicalArtist(withoutSuffix)
    }

    private fun versionConflict(trackTitle: String, candName: String): Boolean {
        val a = normalizeVariantText(trackTitle)
        val b = normalizeVariantText(candName)
        return VERSION_TOKENS.any { token ->
            containsWord(a, token) != containsWord(b, token)
        } || KARAOKE_MARKERS.containsMatchIn(a) != KARAOKE_MARKERS.containsMatchIn(b)
    }

    private fun isOnlySpeedVersionConflict(trackTitle: String, candName: String): Boolean {
        val a = normalizeVariantText(trackTitle)
        val b = normalizeVariantText(candName)
        if (KARAOKE_MARKERS.containsMatchIn(a) != KARAOKE_MARKERS.containsMatchIn(b)) return false
        val aTokens = VERSION_TOKENS.filter { containsWord(a, it) }.toSet()
        val bTokens = VERSION_TOKENS.filter { containsWord(b, it) }.toSet()
        val mismatched = (aTokens - bTokens) + (bTokens - aTokens)
        if (mismatched.isEmpty() || mismatched.any { it !in SPEED_VERSION_TOKENS }) return false
        val aSpeed = aTokens.intersect(SPEED_VERSION_TOKENS)
        val bSpeed = bTokens.intersect(SPEED_VERSION_TOKENS)
        return aSpeed.isEmpty() || bSpeed.isEmpty()
    }

    private fun normalizeVariantText(text: String): String =
        text
            .lowercase()
            .replace(SLOWED_REVERB_REGEX, "slowed + reverb")
            .replace(SPEED_HYPHEN_REGEX, "$1 slowed")

    private fun containsWord(haystack: String, token: String): Boolean {
        val pattern = """(?<![\p{L}\p{N}])${Regex.escape(token)}(?![\p{L}\p{N}])"""
        return Regex(pattern).containsMatchIn(haystack)
    }

    /**
     * True when one name is written only in CJK or Cyrillic and the other only
     * in Latin letters (須田景凪 / Keina Suda, Кино / Kino), so a direct
     * comparison cannot work. A name that already carries Latin letters
     * ("Gateway ゲートウェイ") does not qualify; it has to match on those
     * letters.
     */
    private fun isCrossScript(a: String, b: String): Boolean =
        (isOnlyCjk(a) && isOnlyLatin(b)) ||
            (isOnlyLatin(a) && isOnlyCjk(b)) ||
            (isOnlyCyrillic(a) && isOnlyLatin(b)) ||
            (isOnlyLatin(a) && isOnlyCyrillic(b))

    private fun isOnlyCjk(s: String): Boolean = hasCjk(s) && !hasLatin(s)

    private fun isOnlyCyrillic(s: String): Boolean = hasCyrillic(s) && !hasLatin(s)

    private fun isOnlyLatin(s: String): Boolean = hasLatin(s) && !hasCjk(s) && !hasCyrillic(s)

    private fun hasLatin(s: String): Boolean = s.any { it in 'a'..'z' || it in 'A'..'Z' }

    private fun hasCjk(s: String): Boolean = s.any { ch ->
        val code = ch.code
        (code in 0x2E80..0x9FFF) || (code in 0x3040..0x30FF) || (code in 0xF900..0xFAFF)
    }

    private fun hasCyrillic(s: String): Boolean = s.any { it.code in 0x0400..0x04FF }

    private companion object {
        const val DUR_TOLERANCE_SEC = 5L
        const val TITLE_SIM_THRESHOLD = 0.92
        const val ARTIST_SIM_THRESHOLD = 0.85
        const val CREDITED_ARTIST_SIM = 0.92
        const val STORED_TITLE_TOKEN_SIM = 0.5
        const val AMBIGUOUS_TITLE_SIM = 0.02
        const val AMBIGUOUS_DUR_SEC = 2L
        const val SAME_RECORDING_DUR_SEC = 2L
        const val TOKEN_OVERLAP_DURATION_TOLERANCE_SEC = 3.0

        private val EDGE_SEPARATORS = Regex("""^[\s\-–—|:~]+|[\s\-–—|:~]+$""")
        private val SLOWED_REVERB_REGEX = Regex("""slowed\s*(?:\+|&|and)\s*reverb""")
        private val SPEED_HYPHEN_REGEX = Regex("""\b(super|ultra|mega)\s*[-–—]\s*slowed\b""")

        val VERSION_UPLOAD_WORDS =
            Regex(
                """\b(remix|sped[ -]?up|slowed|nightcore|reverb|8d|bass[ -]?boost(ed)?|cover|flip|mashup|instrumental|karaoke|loop|bootleg)\b""",
                RegexOption.IGNORE_CASE,
            )

        val KARAOKE_MARKERS =
            Regex(
                """no guide melody|guide melody|off[ -]?vocal|backing track|originally performed|in the style of|カラオケ|オフボーカル|オフ・ボーカル|インスト|原曲歌手|ガイドメロディ""",
                RegexOption.IGNORE_CASE,
            )

        private val SPEED_VERSION_TOKENS = setOf("slowed", "super slowed", "ultra slowed", "sped up", "speed up")

        val VERSION_TOKENS = listOf(
            "live", "concert", "unplugged", "session", "acoustic", "instrumental",
            "karaoke", "remaster", "remastered", "sped up", "spedup", "super sped up", "speed up", "slowed",
            "super slowed", "ultra slowed", "mega slowed", "slowed + reverb", "reverb",
            "nightcore", "cover", "remix", "rework", "edit", "radio edit",
            "extended", "demo", "mono", "re-recorded", "rerecorded",
            "taylor's version", "commentary", "mtv",
            "piano", "lofi", "lo-fi", "tribute", "orchestral", "violin", "tutorial",
            "clean", "clean version", "edited",
        )
    }
}