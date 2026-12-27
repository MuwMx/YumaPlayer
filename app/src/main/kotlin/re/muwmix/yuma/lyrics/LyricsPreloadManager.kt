/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.lyrics

import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import re.muwmix.yuma.constants.LowDataModeKey
import re.muwmix.yuma.constants.PreloadQueueLyricsEnabledKey
import re.muwmix.yuma.constants.QueueLyricsPreloadCountKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.LyricsEntity
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.utils.NetworkConnectivityObserver
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.isLowDataModeActive
import re.muwmix.yuma.utils.reportException
import javax.inject.Inject

/**
 * Manages pre-loading of lyrics for upcoming songs in the queue.
 * This improves user experience by having lyrics ready when songs change.
 */
class LyricsPreloadManager
    @Inject
    constructor(
        @ApplicationContext private val context: android.content.Context,
        private val database: MusicDatabase,
        private val networkConnectivity: NetworkConnectivityObserver,
        private val lyricsHelper: LyricsHelper,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var preloadJob: Job? = null

        /**
         * Called when the current song changes in the player.
         * Triggers pre-loading of lyrics for the next N songs in the queue.
         *
         * @param currentIndex The index of the currently playing song in the queue
         * @param queue List of MediaMetadata for songs in the queue
         */
        fun onSongChanged(
            currentIndex: Int,
            queue: List<MediaMetadata>,
        ) {
            preloadJob?.cancel()

            preloadJob =
                scope.launch {
                    try {
                        val preferences = context.dataStore.data.first()
                        val isEnabled = preferences[PreloadQueueLyricsEnabledKey] ?: true

                        if (!isEnabled) {
                            Log.d(TAG, "Queue lyrics pre-load is disabled")
                            return@launch
                        }

                        // Check network connectivity
                        val isNetworkAvailable =
                            try {
                                networkConnectivity.isCurrentlyConnected()
                            } catch (e: Exception) {
                                true
                            }

                        if (!isNetworkAvailable) {
                            Log.w(TAG, "Network unavailable, skipping lyrics pre-load")
                            return@launch
                        }

                        if (context.isLowDataModeActive(preferences[LowDataModeKey] ?: true)) {
                            Log.d(TAG, "Low Data Mode active, skipping lyrics pre-load")
                            return@launch
                        }

                        val preloadCount = preferences[QueueLyricsPreloadCountKey] ?: DEFAULT_PRELOAD_COUNT

                        // Get next N songs after current index
                        val nextSongs = getNextSongs(queue, currentIndex, preloadCount)

                        if (nextSongs.isEmpty()) {
                            Log.d(TAG, "No songs to pre-load")
                            return@launch
                        }

                        Log.d(TAG, "Starting pre-load for ${nextSongs.size} songs")
                        preloadLyrics(nextSongs)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
        }

        /**
         * Get the next N songs from the queue after the current index.
         */
        private fun getNextSongs(
            queue: List<MediaMetadata>,
            currentIndex: Int,
            count: Int,
        ): List<MediaMetadata> {
            if (queue.isEmpty() || currentIndex < 0) {
                return emptyList()
            }

            val startIndex = currentIndex + 1
            val endIndex = minOf(startIndex + count, queue.size)

            if (startIndex >= queue.size) {
                return emptyList()
            }

            return queue.subList(startIndex, endIndex)
        }

        /**
         * Pre-load lyrics for the given songs.
         * Uses parallel fetching with limited concurrency.
         */
        private suspend fun preloadLyrics(songs: List<MediaMetadata>) {
            songs.forEach { song ->
                val existingLyrics = database.lyrics(song.id).first()
                val isRecentNegativeCache =
                    existingLyrics != null &&
                        existingLyrics.lyrics == LyricsEntity.LYRICS_NOT_FOUND &&
                        System.currentTimeMillis() - existingLyrics.updatedAt < LyricsHelper.NEGATIVE_CACHE_TTL_MS
                if (existingLyrics != null && (existingLyrics.lyrics != LyricsEntity.LYRICS_NOT_FOUND || isRecentNegativeCache)) {
                    Log.d(TAG, "Lyrics already cached for: ${song.title}")
                    return@forEach
                }

                try {
                    val lyrics = fetchLyricsForSong(song)
                    if (lyrics != null && lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
                        database.query {
                            insertLyricsIfAbsent(
                                id = song.id,
                                lyrics = lyrics,
                            )
                        }
                        Log.d(TAG, "Pre-loaded lyrics for: ${song.title}")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to pre-load lyrics for ${song.title}: ${e.message}")
                }
            }
        }

        /**
         * Fetch lyrics for a single song using the LyricsHelper.
         * This is a simplified version that gets lyrics from enabled providers.
         */
        private suspend fun fetchLyricsForSong(song: MediaMetadata): String? =
            try {
                lyricsHelper.getLyrics(song)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Error fetching lyrics for ${song.title}: ${e.message}")
                null
            }

        /**
         * Cancel any ongoing preload operations.
         */
        fun cancel() {
            preloadJob?.cancel()
            preloadJob = null
        }

        /**
         * Clean up resources when no longer needed.
         */
        fun destroy() {
            cancel()
            scope.cancel()
        }

        companion object {
            private const val TAG = "LyricsPreloadManager"
            private const val DEFAULT_PRELOAD_COUNT = 3
        }
    }
