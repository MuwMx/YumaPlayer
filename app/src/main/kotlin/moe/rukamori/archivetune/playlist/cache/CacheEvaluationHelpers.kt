/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.cache

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import moe.rukamori.archivetune.core.utils.flacCacheKey
import moe.rukamori.archivetune.core.utils.flacStreamCacheKey
import moe.rukamori.archivetune.core.utils.formatFileSize
import moe.rukamori.archivetune.core.utils.saturatingAdd
import moe.rukamori.archivetune.core.utils.ytStreamCacheKey
import moe.rukamori.archivetune.db.entities.Song

internal data class CacheRange(val start: Long, val end: Long)

internal data class KeyCacheResult(
    val cachedBytes: Long,
    val isFullyCached: Boolean,
)

internal data class SongCacheEvaluation(
    val hasYt: Boolean,
    val hasFlac: Boolean,
    val isYtFullyCached: Boolean,
    val isFlacFullyCached: Boolean,
    val ytCachedBytes: Long,
    val flacCachedBytes: Long,
    val totalCachedBytes: Long,
    val source: String,
    val formattedSize: String,
    val isFullyCached: Boolean,
)

internal fun mergeSpans(spans: Collection<CacheSpan>): List<CacheRange> {
    if (spans.isEmpty()) return emptyList()
    val sorted =
        spans
            .map { span ->
                val start = span.position
                val end = span.position.saturatingAdd(span.length)
                CacheRange(start, end)
            }.filter { it.end > it.start }
            .sortedBy { it.start }

    if (sorted.isEmpty()) return emptyList()
    val merged = ArrayList<CacheRange>(sorted.size)
    var current = sorted[0]
    for (i in 1 until sorted.size) {
        val next = sorted[i]
        if (next.start <= current.end) {
            current = CacheRange(current.start, maxOf(current.end, next.end))
        } else {
            merged.add(current)
            current = next
        }
    }
    merged.add(current)
    return merged
}

internal fun isContinuousRangeComplete(
    mergedRanges: List<CacheRange>,
    contentLength: Long,
): Boolean {
    if (contentLength <= 0L || mergedRanges.isEmpty()) return false
    val first = mergedRanges[0]
    return first.start == 0L && first.end >= contentLength
}

internal fun resolveKeyContentLength(
    key: String,
    playerCache: Cache,
    downloadCache: Cache,
): Long {
    val len1 = playerCache.getContentMetadata(key).get(ContentMetadata.KEY_CONTENT_LENGTH, -1L)
    if (len1 > 0L) return len1
    val len2 = downloadCache.getContentMetadata(key).get(ContentMetadata.KEY_CONTENT_LENGTH, -1L)
    if (len2 > 0L) return len2
    return -1L
}

internal fun evaluateKeyCache(
    key: String,
    playerCache: Cache,
    downloadCache: Cache,
    contentLength: Long,
): KeyCacheResult {
    val spans = playerCache.getCachedSpans(key).toList() + downloadCache.getCachedSpans(key).toList()
    val merged = mergeSpans(spans)
    val cachedBytes = merged.sumOf { it.end - it.start }

    val isFull =
        if (contentLength > 0L) {
            playerCache.isCached(key, 0L, contentLength) ||
                downloadCache.isCached(key, 0L, contentLength) ||
                isContinuousRangeComplete(merged, contentLength)
        } else {
            false
        }
    return KeyCacheResult(cachedBytes, isFull)
}

internal fun evaluateSongCache(
    mediaId: String,
    playerCache: Cache,
    downloadCache: Cache,
    storedYtLength: Long = -1L,
    storedFlacLength: Long = -1L,
    completedDownloadKeys: Set<String> = emptySet(),
): SongCacheEvaluation {
    val v2YtKey = ytStreamCacheKey(mediaId)
    val legacyYtKey = mediaId
    val isYtEligible = !listOf(v2YtKey, legacyYtKey).any { it in completedDownloadKeys }
    val (ytCachedBytes, isYtFullyCached) =
        evaluateSourceKeys(isYtEligible, v2YtKey, legacyYtKey, playerCache, downloadCache, storedYtLength)

    val v2FlacKey = flacStreamCacheKey(mediaId)
    val legacyFlacKey = flacCacheKey(mediaId)
    val isFlacEligible = !listOf(v2FlacKey, legacyFlacKey).any { it in completedDownloadKeys }
    val (flacCachedBytes, isFlacFullyCached) =
        evaluateSourceKeys(isFlacEligible, v2FlacKey, legacyFlacKey, playerCache, downloadCache, storedFlacLength)

    val hasYt = isYtEligible && (ytCachedBytes > 0L || isYtFullyCached)
    val hasFlac = isFlacEligible && (flacCachedBytes > 0L || isFlacFullyCached)

    val source =
        when {
            isFlacFullyCached && isYtFullyCached -> "FLAC + Opus"
            isFlacFullyCached -> "FLAC"
            isYtFullyCached -> "Opus"
            else -> ""
        }

    val totalCachedBytes = ytCachedBytes + flacCachedBytes
    return SongCacheEvaluation(
        hasYt = hasYt,
        hasFlac = hasFlac,
        isYtFullyCached = isYtFullyCached,
        isFlacFullyCached = isFlacFullyCached,
        ytCachedBytes = ytCachedBytes,
        flacCachedBytes = flacCachedBytes,
        totalCachedBytes = totalCachedBytes,
        source = source,
        formattedSize = formatFileSize(totalCachedBytes),
        isFullyCached = isFlacFullyCached || isYtFullyCached,
    )
}

private fun evaluateSourceKeys(
    eligible: Boolean,
    v2Key: String,
    legacyKey: String,
    playerCache: Cache,
    downloadCache: Cache,
    storedLength: Long,
): Pair<Long, Boolean> {
    if (!eligible) return 0L to false
    val v2Len = resolveKeyContentLength(v2Key, playerCache, downloadCache).takeIf { it > 0L } ?: storedLength
    val legacyLen = resolveKeyContentLength(legacyKey, playerCache, downloadCache).takeIf { it > 0L } ?: storedLength
    val v2Result = evaluateKeyCache(v2Key, playerCache, downloadCache, v2Len)
    val legacyResult = evaluateKeyCache(legacyKey, playerCache, downloadCache, legacyLen)
    return (v2Result.cachedBytes + legacyResult.cachedBytes) to (v2Result.isFullyCached || legacyResult.isFullyCached)
}

fun evaluateEligibleCachedSong(
    song: Song,
    playerCache: Cache,
    downloadCache: Cache,
    storedYtLength: Long = -1L,
    storedFlacLength: Long = -1L,
    completedDownloadKeys: Set<String> = emptySet(),
): CachedSong? {
    val evaluation =
        evaluateSongCache(
            mediaId = song.id,
            playerCache = playerCache,
            downloadCache = downloadCache,
            storedYtLength = storedYtLength,
            storedFlacLength = storedFlacLength,
            completedDownloadKeys = completedDownloadKeys,
        )
    return if (evaluation.isFullyCached) {
        CachedSong(
            song = song,
            source = evaluation.source,
            cachedBytes = evaluation.totalCachedBytes,
            formattedSize = evaluation.formattedSize,
            isFullyCached = evaluation.isFullyCached,
        )
    } else {
        null
    }
}
