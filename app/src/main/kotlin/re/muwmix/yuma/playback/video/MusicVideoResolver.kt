/*
 * YumaPlayer (2026) | Adapted from Metrolist (GPL-3.0)
 * https://github.com/MetrolistGroup/Metrolist
 */

package re.muwmix.yuma.playback.video

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.innertube.SearchFilter
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.musicvideo.CounterpartPositionMap
import re.muwmix.yuma.innertube.musicvideo.isDirectVideoMusicType
import timber.log.Timber

data class ResolvedMusicVideoCounterpart(
    val targetVideoId: String,
    val positionMap: CounterpartPositionMap? = null,
    val isAuthoritative: Boolean = false,
)

object MusicVideoResolver {
    private const val TAG = "MusicVideoResolver"
    private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000
    private const val MISS_CACHE_TTL_MS = 5L * 60 * 1000
    private const val CACHE_MAX_ENTRIES = 200

    private data class CacheEntry(
        val resolved: ResolvedMusicVideoCounterpart?,
        val cachedAtMs: Long,
    )

    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, CacheEntry>()
    private val inFlight = mutableMapOf<String, CompletableDeferred<ResolvedMusicVideoCounterpart?>>()

    suspend fun resolveMusicVideo(
        songId: String,
        title: String,
        artists: List<String>,
        durationSec: Int?,
    ): ResolvedMusicVideoCounterpart? =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val deferred: CompletableDeferred<ResolvedMusicVideoCounterpart?>
            val isOwner: Boolean
            mutex.withLock {
                cache[songId]
                    ?.takeIf { entry ->
                        val ttl = if (entry.resolved != null) CACHE_TTL_MS else MISS_CACHE_TTL_MS
                        now - entry.cachedAtMs < ttl
                    }?.let { return@withContext it.resolved }
                val existing = inFlight[songId]
                if (existing != null) {
                    deferred = existing
                    isOwner = false
                } else {
                    deferred = CompletableDeferred()
                    inFlight[songId] = deferred
                    isOwner = true
                }
            }
            if (!isOwner) return@withContext deferred.await()

            try {
                val resolved = resolveUncoalesced(songId, title, artists, durationSec)
                mutex.withLock {
                    cache[songId] = CacheEntry(resolved, System.currentTimeMillis())
                    while (cache.size > CACHE_MAX_ENTRIES) {
                        cache.remove(cache.keys.first())
                    }
                }
                deferred.complete(resolved)
                resolved
            } catch (e: CancellationException) {
                deferred.cancel(e)
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Counterpart resolution failed for %s; falling back to audio", songId)
                deferred.complete(null)
                null
            } finally {
                withContext(NonCancellable) {
                    mutex.withLock { if (inFlight[songId] === deferred) inFlight.remove(songId) }
                }
            }
        }

    private suspend fun resolveUncoalesced(
        songId: String,
        title: String,
        artists: List<String>,
        durationSec: Int?,
    ): ResolvedMusicVideoCounterpart? {
        val isVariantTrack = MusicVideoMatcher.isNonOriginalVariantTitle(title)

        // 1. Authoritative YouTube Music /next counterpart (playlistPanelVideoWrapperRenderer + segmentMap)
        val counterpart = YouTube.getMusicVideoCounterpart(songId).getOrNull()
        if (counterpart != null) {
            val sourceType = counterpart.sourceMusicVideoType
            val targetType = counterpart.targetMusicVideoType

            // Case 1: User directly played a video item (OMV or UGC) — always play its own video directly.
            if (sourceType.isDirectVideoMusicType()) {
                Timber.tag(TAG).i("Track %s is already a direct video (%s); playing directly", songId, sourceType)
                return ResolvedMusicVideoCounterpart(
                    targetVideoId = songId,
                    positionMap = null,
                    isAuthoritative = true,
                )
            }

            // Case 3 (Original studio ATV): strictly require Official Music Video (OMV) counterpart.
            // Case 2 (Remix / non-original ATV variant): also allow its linked UGC counterpart on YT Music.
            val acceptTarget =
                counterpart.targetVideoId != songId &&
                    (targetType.equals("MUSIC_VIDEO_TYPE_OMV", ignoreCase = true) ||
                        (isVariantTrack && targetType.equals("MUSIC_VIDEO_TYPE_UGC", ignoreCase = true)))
            if (acceptTarget) {
                Timber.tag(TAG).i(
                    "Authoritative counterpart for %s -> %s (type=%s, variant=%s, segments=%d)",
                    songId,
                    counterpart.targetVideoId,
                    targetType,
                    isVariantTrack,
                    counterpart.positionMap?.segments?.size ?: 0,
                )
                return ResolvedMusicVideoCounterpart(
                    targetVideoId = counterpart.targetVideoId,
                    positionMap = counterpart.positionMap,
                    isAuthoritative = true,
                )
            }
            Timber.tag(TAG).d(
                "Skipping non-qualifying counterpart for %s (target=%s, targetType=%s, sourceType=%s, variant=%s)",
                songId,
                counterpart.targetVideoId,
                targetType,
                sourceType,
                isVariantTrack,
            )
        }

        // 2. Video search fallback:
        // - Original songs: strictly require MUSIC_VIDEO_TYPE_OMV + artist match.
        // - Remix / non-original variants: allow matching the variant's own video (OMV or UGC, never ATV).
        if (title.isNotBlank()) {
            val artistPart = artists.map { it.trim() }.filter { it.isNotBlank() }.take(2).joinToString(" ")
            val baseQuery = if (artistPart.isBlank()) title.trim() else "${title.trim()} $artistPart"
            val searchQuery = if (isVariantTrack) baseQuery else "$baseQuery official music video"

            val match =
                YouTube.search(searchQuery, SearchFilter.FILTER_VIDEO)
                    .getOrNull()
                    ?.items
                    ?.let {
                        MusicVideoMatcher.findBestMatch(
                            trackTitle = title,
                            trackArtists = artists,
                            trackDurationSec = durationSec,
                            candidates = it,
                            requireOfficialMusicVideo = !isVariantTrack,
                        )
                    }

            if (match != null && match.id != songId) {
                Timber.tag(TAG).i("Verified video search match for %s -> %s (%s, variant=%s)", songId, match.id, match.title, isVariantTrack)
                return ResolvedMusicVideoCounterpart(targetVideoId = match.id, isAuthoritative = false)
            }
        }

        // 3. Metrolist-style audio fallback: no qualifying video exists -> return null so audio continues uninterrupted
        Timber.tag(TAG).i("No qualifying video found for %s (%s, variant=%s); falling back to audio", songId, title, isVariantTrack)
        return null
    }

    suspend fun clearCache() {
        mutex.withLock { cache.clear() }
    }
}
