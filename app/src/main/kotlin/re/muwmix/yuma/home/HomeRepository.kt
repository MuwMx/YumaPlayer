/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.home

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.HeroCarouselRichCardsKey
import re.muwmix.yuma.constants.QuickPicksDisplayMode
import re.muwmix.yuma.constants.QuickPicksDisplayModeKey
import re.muwmix.yuma.constants.ShowHomeCategoryChipsKey
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.utils.dataStore
import javax.inject.Inject

class HomeRepository
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        val showCategoryChips: Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[ShowHomeCategoryChipsKey] ?: true }
                .distinctUntilChanged()

        val quickPicksDisplayMode: Flow<QuickPicksDisplayMode> =
            context.dataStore.data
                .map { preferences ->
                    preferences[QuickPicksDisplayModeKey].toEnum(QuickPicksDisplayMode.HERO)
                }.distinctUntilChanged()

        val showTonalBackdrop: Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[DisableBlurKey] != true }
                .distinctUntilChanged()

        val heroCarouselRichCards: Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[HeroCarouselRichCardsKey] ?: true }
                .distinctUntilChanged()

        suspend fun loadPlaylistPreview(
            playlistId: String,
            limit: Int,
        ): Result<List<SongItem>> {
            val result = YouTube.playlist(playlistId)
            result.exceptionOrNull()?.let { throwable ->
                if (throwable is CancellationException) throw throwable
            }
            return result.map { page -> page.songs.take(limit.coerceAtLeast(0)) }
        }
    }
