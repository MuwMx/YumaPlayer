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
import timber.log.Timber

data class ResolvedMusicVideoCounterpart(
    val targetVideoId: String,
    val positionMap: CounterpartPositionMap? = null,
    val isAuthoritative: Boolean = false,
)

object MusicVideoResolver {
    private const val TAG = "MusicVideoResolver"
    private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000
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
                cache[songId]?.takeIf { now - it.cachedAtMs < CACHE_TTL_MS }?.let { return@withContext it.resolved }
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
        // 1. Authoritative YouTube Music /next counterpart (playlistPanelVideoWrapperRenderer + segmentMap)
        // Strictly accept Official Music Videos (MUSIC_VIDEO_TYPE_OMV) only — never UGC/fan/anime uploads.
        val counterpart = YouTube.getMusicVideoCounterpart(songId).getOrNull()
        if (counterpart != null) {
            val targetType = counterpart.targetMusicVideoType
            if (counterpart.targetVideoId != songId && targetType.equals("MUSIC_VIDEO_TYPE_OMV", ignoreCase = true)) {
                Timber.tag(TAG).i(
                    "Authoritative OMV counterpart for %s -> %s (type=%s, segments=%d)",
                    songId,
                    counterpart.targetVideoId,
                    targetType,
                    counterpart.positionMap?.segments?.size ?: 0,
                )
                return ResolvedMusicVideoCounterpart(
                    targetVideoId = counterpart.targetVideoId,
                    positionMap = counterpart.positionMap,
                    isAuthoritative = true,
                )
            }
            if (counterpart.sourceMusicVideoType.equals("MUSIC_VIDEO_TYPE_OMV", ignoreCase = true)) {
                Timber.tag(TAG).i("Track %s is already an authoritative OMV", songId)
                return ResolvedMusicVideoCounterpart(
                    targetVideoId = songId,
                    positionMap = null,
                    isAuthoritative = true,
                )
            }
            Timber.tag(TAG).d(
                "Skipping non-OMV counterpart for %s (target=%s, targetType=%s, sourceType=%s)",
                songId,
                counterpart.targetVideoId,
                targetType,
                counterpart.sourceMusicVideoType,
            )
        }

        // 2. Strict official music video search fallback: YouTube Music VIDEO search requiring MUSIC_VIDEO_TYPE_OMV + artist match
        if (title.isNotBlank()) {
            val artistPart = artists.map { it.trim() }.filter { it.isNotBlank() }.take(2).joinToString(" ")
            val baseQuery = if (artistPart.isBlank()) title.trim() else "${title.trim()} $artistPart"

            val officialMatch =
                YouTube.search("$baseQuery official music video", SearchFilter.FILTER_VIDEO)
                    .getOrNull()
                    ?.items
                    ?.let {
                        MusicVideoMatcher.findBestMatch(
                            trackTitle = title,
                            trackArtists = artists,
                            trackDurationSec = durationSec,
                            candidates = it,
                            requireOfficialMusicVideo = true,
                        )
                    }

            if (officialMatch != null && officialMatch.id != songId) {
                Timber.tag(TAG).i("Verified OMV search match for %s -> %s (%s)", songId, officialMatch.id, officialMatch.title)
                return ResolvedMusicVideoCounterpart(targetVideoId = officialMatch.id, isAuthoritative = false)
            }
        }

        // 3. Metrolist-style audio fallback: no official music video exists -> return null so audio continues uninterrupted
        Timber.tag(TAG).i("No official music video (OMV) found for %s (%s); falling back to audio", songId, title)
        return null
    }

    suspend fun clearCache() {
        mutex.withLock { cache.clear() }
    }
}
