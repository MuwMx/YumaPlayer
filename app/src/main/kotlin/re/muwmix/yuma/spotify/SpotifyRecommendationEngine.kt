// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify

import kotlin.random.Random
import re.muwmix.yuma.spotify.models.SpotifyTrack

const val MIX_CACHE_TTL_MS = 4L * 60L * 60L * 1000L

private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L
private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
private const val MIN_PLAY_MS_FALLBACK = 60_000L

enum class TimeOfDayBucket { MORNING, DAY, EVENING, NIGHT }

fun timeOfDayBucketForHour(hour: Int): TimeOfDayBucket =
    when (hour) {
        in 5..11 -> TimeOfDayBucket.MORNING
        in 12..16 -> TimeOfDayBucket.DAY
        in 17..22 -> TimeOfDayBucket.EVENING
        else -> TimeOfDayBucket.NIGHT
    }

data class LocalListenRecord(
    val songId: String,
    val spotifyTrackId: String,
    val timestampMs: Long,
    val playTimeMs: Long,
    val durationSec: Int,
    val hourOfDay: Int,
)

data class SelectedSpotifySeeds(
    val freshSeedIds: List<String>,
    val weeklyTopSeedId: String?,
    val forgottenSeedId: String?,
    val timeOfDaySeedId: String?,
    val timeOfDayBucket: TimeOfDayBucket,
)

fun isCompletedListen(playTimeMs: Long, durationSec: Int): Boolean =
    if (durationSec > 0) {
        playTimeMs >= durationSec * 600L
    } else {
        playTimeMs >= MIN_PLAY_MS_FALLBACK
    }

private class TrackStats(val trackId: String) {
    var totalPlayTimeMs: Long = 0L
    var listenCount: Int = 0
}

private fun completedStats(records: List<LocalListenRecord>): List<TrackStats> {
    val stats = LinkedHashMap<String, TrackStats>()
    records.forEach { record ->
        if (!isCompletedListen(record.playTimeMs, record.durationSec)) return@forEach
        val id = record.spotifyTrackId.trim()
        if (id.isEmpty()) return@forEach
        val entry = stats.getOrPut(id) { TrackStats(id) }
        entry.totalPlayTimeMs += record.playTimeMs
        entry.listenCount += 1
    }
    return stats.values.toList()
}

private fun pickTopByPlayTime(stats: List<TrackStats>, excludedIds: Set<String>): String? {
    val ordered =
        stats.sortedWith(
            compareByDescending<TrackStats> { it.totalPlayTimeMs }
                .thenByDescending { it.listenCount }
                .thenBy { it.trackId },
        )
    return ordered.firstOrNull { it.trackId !in excludedIds }?.trackId
        ?: ordered.firstOrNull()?.trackId
}

fun selectRecommendationSeeds(
    records: List<LocalListenRecord>,
    likedSpotifyIds: List<String>,
    nowMs: Long,
    currentHour: Int,
    randomSeed: Long = nowMs / MIX_CACHE_TTL_MS,
): SelectedSpotifySeeds {
    val freshSeedIds =
        records.filter { isCompletedListen(it.playTimeMs, it.durationSec) }
            .sortedByDescending { it.timestampMs }
            .map { it.spotifyTrackId.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(3)

    val freshSet = freshSeedIds.toSet()
    val weeklyTopSeedId =
        pickTopByPlayTime(
            stats = completedStats(records.filter { it.timestampMs >= nowMs - WEEK_MS }),
            excludedIds = freshSet,
        )

    val selectedAfterWeekly = freshSet + listOfNotNull(weeklyTopSeedId)

    val recentlyPlayedIds =
        records
            .filter { it.timestampMs >= nowMs - THIRTY_DAYS_MS }
            .map { it.spotifyTrackId.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    val oldHistoryIds =
        records
            .filter {
                it.timestampMs < nowMs - THIRTY_DAYS_MS &&
                    isCompletedListen(it.playTimeMs, it.durationSec)
            }
            .map { it.spotifyTrackId.trim() }
            .filter { it.isNotEmpty() }

    val forgottenCandidates =
        (likedSpotifyIds.map { it.trim() } + oldHistoryIds)
            .filter { it.isNotEmpty() && it !in recentlyPlayedIds && it !in selectedAfterWeekly }
            .distinct()
            .sorted()
    val forgottenSeedId =
        if (forgottenCandidates.isEmpty()) {
            null
        } else {
            forgottenCandidates[Random(randomSeed).nextInt(forgottenCandidates.size)]
        }

    val bucket = timeOfDayBucketForHour(currentHour)
    val bucketStats =
        completedStats(records.filter { timeOfDayBucketForHour(it.hourOfDay) == bucket })
    val timeOfDaySeedId =
        pickTopByPlayTime(
            stats = bucketStats,
            excludedIds = selectedAfterWeekly + listOfNotNull(forgottenSeedId),
        )

    return SelectedSpotifySeeds(
        freshSeedIds = freshSeedIds,
        weeklyTopSeedId = weeklyTopSeedId,
        forgottenSeedId = forgottenSeedId,
        timeOfDaySeedId = timeOfDaySeedId,
        timeOfDayBucket = bucket,
    )
}

private fun normalizedKey(track: SpotifyTrack): String? {
    val title = normalizeKeyPart(track.name)
    val artist = normalizeKeyPart(track.artists.firstOrNull()?.name.orEmpty())
    if (title.isBlank() || artist.isBlank()) return null
    return "$title|$artist"
}

fun deduplicateRecommendationTracks(
    candidates: List<SpotifyTrack>,
    excludedIds: Set<String>,
    excludedNormalizedKeys: Set<String>,
    limit: Int = 20,
): List<SpotifyTrack> {
    if (limit <= 0) return emptyList()
    val seenIds = HashSet<String>()
    val seenKeys = HashSet<String>()
    val result = ArrayList<SpotifyTrack>(limit)
    for (track in candidates) {
        if (result.size >= limit) break
        val id = track.id.trim()
        if (id.isNotEmpty() && id in excludedIds) continue
        val key = normalizedKey(track)
        if (key != null && key in excludedNormalizedKeys) continue
        if (id.isNotEmpty() && !seenIds.add(id)) continue
        if (key != null && !seenKeys.add(key)) continue
        result += track
    }
    return result
}

fun shouldRefreshInspiredMix(
    cachedAtMs: Long,
    nowMs: Long,
    completedCountSinceCache: Int,
    ttlMs: Long = MIX_CACHE_TTL_MS,
    minNewListens: Int = 3,
): Boolean =
    cachedAtMs <= 0L ||
        (nowMs - cachedAtMs) >= ttlMs ||
        completedCountSinceCache >= minNewListens
