/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.resolvers

import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.FlacStreamingQualityKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.extensions.findNextMediaItemById
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import timber.log.Timber

internal fun MusicService.resolveFlacPlaybackDataSpec(
    dataSpec: DataSpec,
    mediaId: String,
    shouldBypassFlac: Boolean,
    currentSource: PlaybackSource,
    lowDataEnabled: Boolean,
    isMeteredConnection: Boolean,
    qualityOverride: FlacQuality? = null,
): DataSpec? {
    val losslessResult = if (!shouldBypassFlac && currentSource == PlaybackSource.FLAC) {
        val isOffline = connectivityManager.activeNetwork == null

        if (isOffline) {
            Timber.tag("FLAC_PLAYBACK").d("Bypassed FLAC due to offline")
            null
        } else {
            try {
                runBlocking(Dispatchers.IO) {
                    val quality = qualityOverride ?: dataStore.get(FlacStreamingQualityKey, FlacQuality.CD.name).toEnum(FlacQuality.CD)
                    var song = database.song(mediaId).firstOrNull()

                    if (song == null) {
                        Timber.tag("FLAC_PLAYBACK").w("Song $mediaId not found in DB for FLAC resolving, attempting to create transient song")
                        val metadata = (dataSpec.customData as? MediaMetadata)
                            ?: withContext(Dispatchers.Main) {
                                player.currentMediaItem?.takeIf { it.mediaId == mediaId }?.metadata
                                    ?: player.findNextMediaItemById(mediaId)?.metadata
                            }

                        if (metadata != null) {
                            song = createTransientSongFromMedia(metadata)
                        }
                    }

                    val result = song?.let {
                        Timber.tag("FLAC_PLAYBACK").d("Resolving FLAC for: ${it.song.title} (ISRC: ${it.song.isrc ?: "none"}, mediaId: $mediaId)")
                        losslessStreamResolver.get().resolve(it, quality)
                    }

                    val formatKey = formatIdForSource(mediaId, PlaybackSource.FLAC)

                    if (result != null) {
                        Timber.tag("FLAC_PLAYBACK").i("FLAC resolved successfully: origin=${result.origin}, url=${result.url}")
                        if (configCollector.enableMemoryCache) {
                            playerEngineHolder.losslessUrlCache.put(formatKey, result)
                        }
                    } else {
                        Timber.tag("FLAC_PLAYBACK").w("FLAC resolver returned NULL for $mediaId")
                        playerEngineHolder.losslessUrlCache.remove(formatKey)
                    }
                    result
                }
            } catch (e: InterruptedException) {
                Timber.tag("FLAC_PLAYBACK").d("FLAC resolving interrupted by player skip")
                playerEngineHolder.losslessUrlCache.remove(formatIdForSource(mediaId, PlaybackSource.FLAC))
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Timber.tag("FLAC_PLAYBACK").e(e, "FLAC resolve failed")
                playerEngineHolder.losslessUrlCache.remove(formatIdForSource(mediaId, PlaybackSource.FLAC))
                null
            }
        }
    } else {
        Timber.tag("FLAC_PLAYBACK").d("Bypassed FLAC due to shouldBypassFlac=$shouldBypassFlac (lowDataEnabled=$lowDataEnabled, isMetered=$isMeteredConnection)")
        null
    }

    if (losslessResult != null && losslessResult.url.isNotBlank()) {
        return buildResolvedFlacDataSpec(
            dataSpec = dataSpec,
            mediaId = mediaId,
            streamUrl = losslessResult,
        )
    }

    return null
}
