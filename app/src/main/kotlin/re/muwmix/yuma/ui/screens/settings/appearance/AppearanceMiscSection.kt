/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.LibraryFilter
import re.muwmix.yuma.constants.QuickPicksDisplayMode
import re.muwmix.yuma.constants.ScreenOrientation
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.ListPreference
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SongSwipeAction
import re.muwmix.yuma.ui.component.SwitchPreference

@Composable
fun AppearanceMiscSection(
    state: AppearanceUiState,
    actions: AppearanceUiActions,
    modifier: Modifier = Modifier,
) {
    AppearanceMiscSection(
        quickPicksDisplayMode = state.quickPicksDisplayMode,
        onQuickPicksDisplayModeChange = actions.onQuickPicksDisplayModeChange,
        heroCarouselRichCards = state.heroCarouselRichCards,
        onHeroCarouselRichCardsChange = actions.onHeroCarouselRichCardsChange,
        defaultOpenTab = state.defaultOpenTab,
        onDefaultOpenTabChange = actions.onDefaultOpenTabChange,
        defaultChip = state.defaultChip,
        onDefaultChipChange = actions.onDefaultChipChange,
        showHomeCategoryChips = state.showHomeCategoryChips,
        onShowHomeCategoryChipsChange = actions.onShowHomeCategoryChipsChange,
        showTagsInLibrary = state.showTagsInLibrary,
        onShowTagsInLibraryChange = actions.onShowTagsInLibraryChange,
        swipeToSong = state.swipeToSong,
        onSwipeToSongChange = actions.onSwipeToSongChange,
        swipeRightAction = state.swipeRightAction,
        onSwipeRightActionChange = actions.onSwipeRightActionChange,
        swipeLeftAction = state.swipeLeftAction,
        onSwipeLeftActionChange = actions.onSwipeLeftActionChange,
        marqueeEnabled = state.marqueeEnabled,
        onMarqueeEnabledChange = actions.onMarqueeEnabledChange,
        scrollCurveEnabled = state.scrollCurveEnabled,
        onScrollCurveEnabledChange = actions.onScrollCurveEnabledChange,
        screenOrientation = state.screenOrientation,
        onScreenOrientationChange = actions.onScreenOrientationChange,
        modifier = modifier,
    )
}

@Composable
fun AppearanceMiscSection(
    quickPicksDisplayMode: QuickPicksDisplayMode,
    onQuickPicksDisplayModeChange: (QuickPicksDisplayMode) -> Unit,
    heroCarouselRichCards: Boolean = true,
    onHeroCarouselRichCardsChange: (Boolean) -> Unit = {},
    defaultOpenTab: NavigationTab,
    onDefaultOpenTabChange: (NavigationTab) -> Unit,
    defaultChip: LibraryFilter,
    onDefaultChipChange: (LibraryFilter) -> Unit,
    showHomeCategoryChips: Boolean,
    onShowHomeCategoryChipsChange: (Boolean) -> Unit,
    showTagsInLibrary: Boolean,
    onShowTagsInLibraryChange: (Boolean) -> Unit,
    swipeToSong: Boolean,
    onSwipeToSongChange: (Boolean) -> Unit,
    swipeRightAction: SongSwipeAction = SongSwipeAction.DefaultRight,
    onSwipeRightActionChange: (SongSwipeAction) -> Unit = {},
    swipeLeftAction: SongSwipeAction = SongSwipeAction.DefaultLeft,
    onSwipeLeftActionChange: (SongSwipeAction) -> Unit = {},
    marqueeEnabled: Boolean,
    onMarqueeEnabledChange: (Boolean) -> Unit,
    scrollCurveEnabled: Boolean = true,
    onScrollCurveEnabledChange: (Boolean) -> Unit = {},
    screenOrientation: ScreenOrientation = ScreenOrientation.AUTO,
    onScreenOrientationChange: (ScreenOrientation) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.misc),
        modifier = modifier,
    ) {
        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.quick_picks_display_mode)) },
                icon = { Icon(painterResource(R.drawable.grid_view), null, modifier = Modifier.size(24.dp)) },
                selectedValue = quickPicksDisplayMode,
                onValueSelected = onQuickPicksDisplayModeChange,
                valueText = {
                    when (it) {
                        QuickPicksDisplayMode.HERO -> stringResource(R.string.quick_picks_display_mode_hero)
                        QuickPicksDisplayMode.CARD -> stringResource(R.string.quick_picks_display_mode_card)
                        QuickPicksDisplayMode.LIST -> stringResource(R.string.quick_picks_display_mode_list)
                    }
                },
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.hero_carousel_rich_cards)) },
                description = stringResource(R.string.hero_carousel_rich_cards_desc),
                icon = { Icon(Icons.Rounded.ViewCarousel, null, modifier = Modifier.size(24.dp)) },
                checked = heroCarouselRichCards,
                onCheckedChange = onHeroCarouselRichCardsChange,
                isEnabled = quickPicksDisplayMode == QuickPicksDisplayMode.HERO,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.default_open_tab)) },
                icon = { Icon(painterResource(R.drawable.nav_bar), null, modifier = Modifier.size(24.dp)) },
                selectedValue = defaultOpenTab,
                onValueSelected = onDefaultOpenTabChange,
                valueText = {
                    when (it) {
                        NavigationTab.HOME -> stringResource(R.string.home)
                        NavigationTab.SEARCH -> stringResource(R.string.search)
                        NavigationTab.MOODANDGENRES -> stringResource(R.string.mood_and_genres)
                        NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                    }
                },
            )
        }

        item {
            ListPreference(
                title = { Text(stringResource(R.string.default_lib_chips)) },
                icon = { Icon(painterResource(R.drawable.tab), null, modifier = Modifier.size(24.dp)) },
                selectedValue = defaultChip,
                values =
                    listOf(
                        LibraryFilter.LIBRARY,
                        LibraryFilter.PLAYLISTS,
                        LibraryFilter.ALBUMS,
                        LibraryFilter.ARTISTS,
                    ),
                valueText = {
                    when (it) {
                        LibraryFilter.SONGS -> stringResource(R.string.songs)
                        LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                        LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                        LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                        LibraryFilter.SPOTIFY -> stringResource(R.string.spotify_playlists)
                        LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                    }
                },
                onValueSelected = onDefaultChipChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.show_home_category_chips)) },
                description = stringResource(R.string.show_home_category_chips_desc),
                icon = { Icon(painterResource(R.drawable.ic_home_outline), null, modifier = Modifier.size(24.dp)) },
                checked = showHomeCategoryChips,
                onCheckedChange = onShowHomeCategoryChipsChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.show_tags_in_library)) },
                description = stringResource(R.string.show_tags_in_library_desc),
                icon = { Icon(painterResource(R.drawable.filter_alt), null, modifier = Modifier.size(24.dp)) },
                checked = showTagsInLibrary,
                onCheckedChange = onShowTagsInLibraryChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.swipe_song_to_add)) },
                icon = { Icon(painterResource(R.drawable.swipe), null, modifier = Modifier.size(24.dp)) },
                checked = swipeToSong,
                onCheckedChange = onSwipeToSongChange,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.swipe_right_action)) },
                icon = {
                    val accent = swipeRightAction.accentColor(MaterialTheme.colorScheme)
                    Icon(
                        painter = painterResource(swipeRightAction.iconRes),
                        contentDescription = null,
                        tint = if (swipeToSong) accent else accent.copy(alpha = 0.38f),
                        modifier = Modifier.size(24.dp),
                    )
                },
                selectedValue = swipeRightAction,
                onValueSelected = onSwipeRightActionChange,
                valueText = { stringResource(it.labelRes) },
                isEnabled = swipeToSong,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.swipe_left_action)) },
                icon = {
                    val accent = swipeLeftAction.accentColor(MaterialTheme.colorScheme)
                    Icon(
                        painter = painterResource(swipeLeftAction.iconRes),
                        contentDescription = null,
                        tint = if (swipeToSong) accent else accent.copy(alpha = 0.38f),
                        modifier = Modifier.size(24.dp),
                    )
                },
                selectedValue = swipeLeftAction,
                onValueSelected = onSwipeLeftActionChange,
                valueText = { stringResource(it.labelRes) },
                isEnabled = swipeToSong,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.marquee_enabled)) },
                description = stringResource(R.string.marquee_enabled_desc),
                icon = { Icon(painterResource(R.drawable.text_fields), null, modifier = Modifier.size(24.dp)) },
                checked = marqueeEnabled,
                onCheckedChange = onMarqueeEnabledChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.scroll_curve)) },
                description = stringResource(R.string.scroll_curve_desc),
                icon = { Icon(Icons.Rounded.ViewCarousel, null, modifier = Modifier.size(24.dp)) },
                checked = scrollCurveEnabled,
                onCheckedChange = onScrollCurveEnabledChange,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.screen_orientation)) },
                icon = { Icon(Icons.Rounded.ScreenRotation, null, modifier = Modifier.size(24.dp)) },
                selectedValue = screenOrientation,
                onValueSelected = onScreenOrientationChange,
                valueText = {
                    when (it) {
                        ScreenOrientation.AUTO -> stringResource(R.string.screen_orientation_auto)
                        ScreenOrientation.PORTRAIT -> stringResource(R.string.screen_orientation_portrait)
                        ScreenOrientation.LANDSCAPE -> stringResource(R.string.screen_orientation_landscape)
                    }
                },
            )
        }
    }
}
