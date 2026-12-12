/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.ui.screens.settings.canvas

import android.content.Context
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import re.muwmix.yuma.canvas.AppleMusicProvider
import re.muwmix.yuma.canvas.ArchiveTuneCanvas
import re.muwmix.yuma.canvas.CanvasSource
import re.muwmix.yuma.canvas.SpotifyCanvasProvider
import re.muwmix.yuma.canvas.TidalCanvasProvider
import re.muwmix.yuma.constants.ArchiveTuneCanvasKey
import re.muwmix.yuma.constants.CanvasSourceKey
import re.muwmix.yuma.constants.MaxCanvasCacheSizeKey
import re.muwmix.yuma.ui.player.CanvasArtworkPlaybackCache
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.isInternetAvailable
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class CanvasSettingsConfiguration(
    val enabled: Boolean,
    val source: CanvasSource,
    val cacheLimitMb: Int,
)

@Singleton
class CanvasSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val configuration: Flow<CanvasSettingsConfiguration> =
        context.dataStore.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                emit(emptyPreferences())
            }.map { preferences ->
                val source = CanvasSource.fromPreference(preferences[CanvasSourceKey])
                CanvasSettingsConfiguration(
                    enabled = preferences[ArchiveTuneCanvasKey] ?: false,
                    source = source,
                    cacheLimitMb = (preferences[MaxCanvasCacheSizeKey] ?: CanvasArtworkPlaybackCache.DEFAULT_MAX_SIZE_MEGABYTES).coerceAtLeast(-1),
                )
            }.distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            context.dataStore.edit { it[ArchiveTuneCanvasKey] = enabled }
        }
    }

    suspend fun setSource(source: CanvasSource) {
        withContext(Dispatchers.IO) {
            context.dataStore.edit { it[CanvasSourceKey] = source.name }
        }
    }

    suspend fun setCacheLimit(limitMb: Int) {
        withContext(Dispatchers.IO) {
            context.dataStore.edit { it[MaxCanvasCacheSizeKey] = limitMb }
            CanvasArtworkPlaybackCache.setMaxSize(limitMb)
        }
    }

    suspend fun getCacheBytes(): Long =
        withContext(Dispatchers.IO) {
            CanvasArtworkPlaybackCache.byteSize()
        }

    suspend fun clearCache(): Boolean =
        withContext(Dispatchers.IO) {
            CanvasArtworkPlaybackCache.clearAndPersist()
        }

    fun isOnline(): Boolean = isInternetAvailable(context)

    suspend fun checkHealth(selectedSource: CanvasSource): CanvasHealthStatus =
        withContext(Dispatchers.IO) {
            if (!isOnline()) {
                return@withContext CanvasHealthStatus(
                    betterLyrics = CanvasHealth.OFFLINE,
                    appleMusic = CanvasHealth.OFFLINE,
                    tidal = CanvasHealth.OFFLINE,
                    spotify = CanvasHealth.OFFLINE,
                )
            }

            coroutineScope {
                val betterLyrics =
                    if (selectedSource.accepts(CanvasSource.BETTER_LYRICS)) {
                        async { checkProvider { ArchiveTuneCanvas.isHealthy() } }
                    } else {
                        null
                    }

                val appleMusic =
                    if (selectedSource.accepts(CanvasSource.APPLE_MUSIC)) {
                        async { checkProvider { AppleMusicProvider.isHealthy() } }
                    } else {
                        null
                    }

                val tidal =
                    if (selectedSource.accepts(CanvasSource.TIDAL)) {
                        async { checkProvider { TidalCanvasProvider.isHealthy() } }
                    } else {
                        null
                    }

                val spotify =
                    if (selectedSource.accepts(CanvasSource.SPOTIFY)) {
                        async { checkProvider { SpotifyCanvasProvider.isHealthy() } }
                    } else {
                        null
                    }

                CanvasHealthStatus(
                    betterLyrics = betterLyrics?.await() ?: CanvasHealth.NOT_SELECTED,
                    appleMusic = appleMusic?.await() ?: CanvasHealth.NOT_SELECTED,
                    tidal = tidal?.await() ?: CanvasHealth.NOT_SELECTED,
                    spotify = spotify?.await() ?: CanvasHealth.NOT_SELECTED,
                )
            }
        }

    private suspend fun checkProvider(block: suspend () -> Boolean): CanvasHealth =
        try {
            if (withTimeoutOrNull(20_000L) { block() } == true) {
                CanvasHealth.AVAILABLE
            } else {
                CanvasHealth.UNAVAILABLE
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Provider health check failed")
            CanvasHealth.UNAVAILABLE
        }
}
