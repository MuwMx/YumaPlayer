/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.runtime.Immutable
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.LibraryFilter
import re.muwmix.yuma.constants.PlayerBackgroundStyle
import re.muwmix.yuma.constants.PlayerDesignStyle
import re.muwmix.yuma.constants.QuickPicksDisplayMode
import re.muwmix.yuma.constants.ScreenOrientation
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.ThumbnailCornerRadius
import re.muwmix.yuma.ui.component.SongSwipeAction
import re.muwmix.yuma.ui.settings.SettingsDimensions

internal object AppearanceContract {
    const val HIGH_REFRESH_RATE_THRESHOLD_FPS = 60.5f
    const val DEFAULT_STANDARD_REFRESH_RATE_FPS = 60f
    const val DEFAULT_REFRESH_RATE_REQUEST = 0f

    val HOME_BACKGROUND_PARALLAX_RANGE = 0.1f..1.5f
    val HOME_BACKGROUND_BRIGHTNESS_RANGE = 0.1f..1.5f

    const val PALETTE_PICKER_ROUTE = "settings/appearance/palette_picker"
    const val THEME_CREATOR_ROUTE = "settings/appearance/theme_creator"
    const val CANVAS_ROUTE = "settings/appearance/canvas"
    const val GRAPHICS_ROUTE = "settings/graphics"
}

enum class DarkMode {
    ON,
    OFF,
    AUTO,
}

enum class NavigationTab {
    HOME,
    SEARCH,
    MOODANDGENRES,
    LIBRARY,
}

@Immutable
data class AppearanceSettingsUiState(
    val dynamicTheme: Boolean = true,
    val randomThemeOnStartup: Boolean = false,
    val darkMode: DarkMode = DarkMode.AUTO,
    val useDarkTheme: Boolean = false,
    val pureBlack: Boolean = false,
    val splashOverlayEnabled: Boolean = true,
    val splashShapePreference: SplashShapePreference = SplashShapePreference.LOGO,
    val fontPreference: AppFontPreference = AppFontPreference.DEFAULT,
    val customFontUri: String = "",
    val customFontName: String = "",
    val dotMatrixAccents: Boolean = true,
    val sliderStyle: SliderStyle = SliderStyle.Stardust,
    val quickPicksDisplayMode: QuickPicksDisplayMode = QuickPicksDisplayMode.HERO,
    val heroCarouselRichCards: Boolean = true,
    val defaultOpenTab: NavigationTab = NavigationTab.HOME,
    val defaultChip: LibraryFilter = LibraryFilter.LIBRARY,
    val showHomeCategoryChips: Boolean = true,
    val showTagsInLibrary: Boolean = true,
    val swipeToSong: Boolean = false,
    val swipeRightAction: SongSwipeAction = SongSwipeAction.DefaultRight,
    val swipeLeftAction: SongSwipeAction = SongSwipeAction.DefaultLeft,
    val marqueeEnabled: Boolean = true,
    val scrollCurveEnabled: Boolean = true,
    val screenOrientation: ScreenOrientation = ScreenOrientation.AUTO,
    val thumbnailCornerRadius: Float = ThumbnailCornerRadius.value,
    val playerBackgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT,
    val playerDesignStyle: PlayerDesignStyle = PlayerDesignStyle.V4,
    val blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    val disableBlur: Boolean = false,
    val homeBackgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.PARTICLES,
)

typealias AppearanceUiState = AppearanceSettingsUiState

@Immutable
data class AppearanceSettingsUiActions(
    val onNavigateUp: () -> Unit = {},
    val onNavigateHome: () -> Unit = {},
    val onNavigatePalettePicker: () -> Unit = {},
    val onNavigateThemeCreator: () -> Unit = {},
    val onNavigateGraphics: () -> Unit = {},
    val onNavigateCanvas: () -> Unit = {},
    val onDynamicThemeChange: (Boolean) -> Unit = {},
    val onRandomThemeOnStartupChange: (Boolean) -> Unit = {},
    val onDarkModeChange: (DarkMode) -> Unit = {},
    val onPureBlackChange: (Boolean) -> Unit = {},
    val onSplashOverlayEnabledChange: (Boolean) -> Unit = {},
    val onSplashShapePreferenceChange: (SplashShapePreference) -> Unit = {},
    val onFontPreferenceChange: (AppFontPreference) -> Unit = {},
    val onPickCustomFont: () -> Unit = {},
    val onDotMatrixAccentsChange: (Boolean) -> Unit = {},
    val onSliderStyleChange: (SliderStyle) -> Unit = {},
    val onQuickPicksDisplayModeChange: (QuickPicksDisplayMode) -> Unit = {},
    val onHeroCarouselRichCardsChange: (Boolean) -> Unit = {},
    val onDefaultOpenTabChange: (NavigationTab) -> Unit = {},
    val onDefaultChipChange: (LibraryFilter) -> Unit = {},
    val onShowHomeCategoryChipsChange: (Boolean) -> Unit = {},
    val onShowTagsInLibraryChange: (Boolean) -> Unit = {},
    val onSwipeToSongChange: (Boolean) -> Unit = {},
    val onSwipeRightActionChange: (SongSwipeAction) -> Unit = {},
    val onSwipeLeftActionChange: (SongSwipeAction) -> Unit = {},
    val onMarqueeEnabledChange: (Boolean) -> Unit = {},
    val onScrollCurveEnabledChange: (Boolean) -> Unit = {},
    val onScreenOrientationChange: (ScreenOrientation) -> Unit = {},
)

typealias AppearanceUiActions = AppearanceSettingsUiActions
