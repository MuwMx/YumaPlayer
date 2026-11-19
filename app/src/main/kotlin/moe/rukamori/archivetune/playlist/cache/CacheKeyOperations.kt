/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.cache

import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.offline.Download
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import moe.rukamori.archivetune.core.utils.extractMediaIdFromCacheKey
import moe.rukamori.archivetune.core.utils.flacCacheKey
import moe.rukamori.archivetune.core.utils.flacStreamCacheKey
import moe.rukamori.archivetune.core.utils.ytStreamCacheKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import timber.log.Timber

fun extractCompletedDownloadKeys(downloads: Collection<Download>): Set<String> =
    downloads
        .filter { it.state == Download.STATE_COMPLETED }
        .mapNotNull { download ->
            download.request.customCacheKey?.takeIf(String::isNotBlank)
                ?: download.request.id.takeIf(String::isNotBlank)
        }.toSet()

fun findPureCacheIds(
    allCachedKeys: Set<String>,
    completedDownloadKeys: Set<String>,
): Set<String> {
    val allMediaIds = allCachedKeys.map(::extractMediaIdFromCacheKey).filter(String::isNotBlank).toSet()
    return allMediaIds
        .filter { mediaId -> hasUncachedPlayerSource(mediaId, allCachedKeys, completedDownloadKeys) }
        .toSet()
}

fun hasUncachedPlayerSource(
    mediaId: String,
    cachedKeys: Set<String>,
    downloadKeys: Set<String>,
): Boolean {
    val ytKeys = listOf(ytStreamCacheKey(mediaId), mediaId)
    val flacKeys = listOf(flacStreamCacheKey(mediaId), flacCacheKey(mediaId))

    val hasYtCached = ytKeys.any { it in cachedKeys }
    val hasYtDownload = ytKeys.any { it in downloadKeys }
    val hasFlacCached = flacKeys.any { it in cachedKeys }
    val hasFlacDownload = flacKeys.any { it in downloadKeys }

    return (hasYtCached && !hasYtDownload) || (hasFlacCached && !hasFlacDownload)
}

fun removeSongResources(
    songId: String,
    playerCache: Cache,
) {
    val keys =
        listOf(
            ytStreamCacheKey(songId),
            flacStreamCacheKey(songId),
            songId,
            flacCacheKey(songId),
        )
    keys.forEach { key ->
        runCatching { playerCache.removeResource(key) }
    }
}

suspend fun fetchSongsInBatches(
    database: MusicDatabase,
    ids: Collection<String>,
    batchSize: Int = 400,
): List<Song> {
    if (ids.isEmpty()) return emptyList()
    return ids.chunked(batchSize).flatMap { batch ->
        database.getSongsByIds(batch)
    }
}

suspend fun runPollingLoop(
    delayMs: Long = 1000L,
    delayProvider: suspend (Long) -> Unit = { delay(it) },
    step: suspend () -> Unit,
) {
    while (currentCoroutineContext().isActive) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("CachePlaylist").e(e, "Error updating cached songs")
        }
        delayProvider(delayMs)
    }
}
