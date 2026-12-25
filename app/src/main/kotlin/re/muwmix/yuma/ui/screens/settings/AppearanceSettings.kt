/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.BlurRadiusKey
import re.muwmix.yuma.constants.ChipSortTypeKey
import re.muwmix.yuma.constants.CustomFontNameKey
import re.muwmix.yuma.constants.CustomFontUriKey
import re.muwmix.yuma.constants.DarkModeKey
import re.muwmix.yuma.constants.DefaultOpenTabKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.DotMatrixAccentsKey
import re.muwmix.yuma.constants.DynamicThemeKey
import re.muwmix.yuma.constants.FontPreferenceKey
import re.muwmix.yuma.constants.HeroCarouselRichCardsKey
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.HomeBackgroundStyleKey
import re.muwmix.yuma.constants.LibraryFilter
import re.muwmix.yuma.constants.MarqueeEnabledKey
import re.muwmix.yuma.constants.PlayerBackgroundStyle
import re.muwmix.yuma.constants.PlayerBackgroundStyleKey
import re.muwmix.yuma.constants.PlayerDesignStyle
import re.muwmix.yuma.constants.PlayerDesignStyleKey
import re.muwmix.yuma.constants.PureBlackKey
import re.muwmix.yuma.constants.QuickPicksDisplayMode
import re.muwmix.yuma.constants.QuickPicksDisplayModeKey
import re.muwmix.yuma.constants.RandomThemeOnStartupKey
import re.muwmix.yuma.constants.ScreenOrientation
import re.muwmix.yuma.constants.ScreenOrientationKey
import re.muwmix.yuma.constants.ScrollCurveEnabledKey
import re.muwmix.yuma.constants.ShowHomeCategoryChipsKey
import re.muwmix.yuma.constants.ShowTagsInLibraryKey
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SliderStyleKey
import re.muwmix.yuma.constants.SplashOverlayEnabledKey
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.SplashShapePreferenceKey
import re.muwmix.yuma.constants.SwipeLeftActionKey
import re.muwmix.yuma.constants.SwipeRightActionKey
import re.muwmix.yuma.constants.SwipeToSongKey
import re.muwmix.yuma.constants.ThumbnailCornerRadius
import re.muwmix.yuma.constants.ThumbnailCornerRadiusKey
import re.muwmix.yuma.ui.component.SongSwipeAction
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.CustomFontLoader
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun AppearanceSettings(navController: NavController) {
    val context = LocalContext.current
    val (dynamicTheme, onDynamicThemeChange) =
        rememberPreference(
            DynamicThemeKey,
            defaultValue = true,
        )
    val (randomThemeOnStartup, onRandomThemeOnStartupChange) =
        rememberPreference(
            RandomThemeOnStartupKey,
            defaultValue = false,
        )
    val (darkMode, onDarkModeChange) =
        rememberEnumPreference(
            DarkModeKey,
            defaultValue = DarkMode.AUTO,
        )
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, defaultValue = false)
    val (splashOverlayEnabled, onSplashOverlayEnabledChange) =
        rememberPreference(
            SplashOverlayEnabledKey,
            defaultValue = true,
        )
    val (splashShapePreference, onSplashShapePreferenceChange) =
        rememberEnumPreference(
            SplashShapePreferenceKey,
            defaultValue = SplashShapePreference.LOGO,
        )
    val (fontPreference, onFontPreferenceChange) =
        rememberEnumPreference(
            FontPreferenceKey,
            defaultValue = AppFontPreference.DEFAULT,
        )
    val (customFontUri, onCustomFontUriChange) = rememberPreference(CustomFontUriKey, defaultValue = "")
    val (customFontName, onCustomFontNameChange) = rememberPreference(CustomFontNameKey, defaultValue = "")
    val (dotMatrixAccents, onDotMatrixAccentsChange) = rememberPreference(DotMatrixAccentsKey, defaultValue = true)
    val (sliderStyle, onSliderStyleChange) =
        rememberEnumPreference(
            SliderStyleKey,
            defaultValue = SliderStyle.Stardust,
        )
    val (defaultOpenTab, onDefaultOpenTabChange) =
        rememberEnumPreference(
            DefaultOpenTabKey,
            defaultValue = NavigationTab.HOME,
        )

    val (defaultChip, onDefaultChipChange) =
        rememberEnumPreference(
            key = ChipSortTypeKey,
            defaultValue = LibraryFilter.LIBRARY,
        )
    val (swipeToSong, onSwipeToSongChange) =
        rememberPreference(
            SwipeToSongKey,
            defaultValue = false,
        )
    val (swipeRightActionRaw, onSwipeRightActionRawChange) =
        rememberPreference(
            SwipeRightActionKey,
            defaultValue = SongSwipeAction.DefaultRight.name,
        )
    val (swipeLeftActionRaw, onSwipeLeftActionRawChange) =
        rememberPreference(
            SwipeLeftActionKey,
            defaultValue = SongSwipeAction.DefaultLeft.name,
        )
    val swipeRightAction = SongSwipeAction.parseOrDefault(swipeRightActionRaw, SongSwipeAction.DefaultRight)
    val swipeLeftAction = SongSwipeAction.parseOrDefault(swipeLeftActionRaw, SongSwipeAction.DefaultLeft)
    val (showTagsInLibrary, onShowTagsInLibraryChange) =
        rememberPreference(
            ShowTagsInLibraryKey,
            defaultValue = true,
        )
    val (showHomeCategoryChips, onShowHomeCategoryChipsChange) =
        rememberPreference(
            ShowHomeCategoryChipsKey,
            defaultValue = true,
        )
    val (quickPicksDisplayMode, onQuickPicksDisplayModeChange) =
        rememberEnumPreference(
            QuickPicksDisplayModeKey,
            defaultValue = QuickPicksDisplayMode.HERO,
        )
    val (heroCarouselRichCards, onHeroCarouselRichCardsChange) =
        rememberPreference(
            HeroCarouselRichCardsKey,
            defaultValue = true,
        )
    val (marqueeEnabled, onMarqueeEnabledChange) =
        rememberPreference(
            MarqueeEnabledKey,
            defaultValue = true,
        )
    val (scrollCurveEnabled, onScrollCurveEnabledChange) =
        rememberPreference(
            ScrollCurveEnabledKey,
            defaultValue = true,
        )
    val (screenOrientation, onScreenOrientationChange) =
        rememberEnumPreference(
            ScreenOrientationKey,
            defaultValue = ScreenOrientation.AUTO,
        )
    val (thumbnailCornerRadius) =
        rememberPreference(
            ThumbnailCornerRadiusKey,
            defaultValue = ThumbnailCornerRadius.value,
        )
    val (playerBackgroundStyle) =
        rememberEnumPreference(
            PlayerBackgroundStyleKey,
            defaultValue = PlayerBackgroundStyle.DEFAULT,
        )
    val (playerDesignStyle) =
        rememberEnumPreference(
            PlayerDesignStyleKey,
            defaultValue = PlayerDesignStyle.V4,
        )
    val (blurRadius) =
        rememberPreference(
            BlurRadiusKey,
            defaultValue = SettingsDimensions.BlurRadiusDefault,
        )
    val (disableBlur) =
        rememberPreference(
            DisableBlurKey,
            defaultValue = false,
        )
    val (homeBackgroundStyle) =
        rememberEnumPreference(
            HomeBackgroundStyleKey,
            defaultValue = HomeBackgroundStyle.PARTICLES,
        )

    val coroutineScope = rememberCoroutineScope()
    val fontPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri != null) {
                val fontName = CustomFontLoader.displayName(context, uri)
                coroutineScope.launch {
                    val importedFile = CustomFontLoader.importFontToPrivateDir(context, uri)
                    if (importedFile != null) {
                        onCustomFontUriChange(importedFile.absolutePath)
                        onCustomFontNameChange(fontName)
                        onFontPreferenceChange(AppFontPreference.CUSTOM)
                    }
                }
            }
        }

    val pickCustomFont = {
        try {
            fontPickerLauncher.launch(
                arrayOf(
                    "font/ttf",
                    "font/otf",
                    "font/opentype",
                    "application/x-font-ttf",
                    "application/x-font-otf",
                    "application/font-sfnt",
                    "application/octet-stream",
                ),
            )
        } catch (_: Exception) {
        }
    }

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val useDarkTheme =
        remember(darkMode, isSystemInDarkTheme) {
            if (darkMode == DarkMode.AUTO) isSystemInDarkTheme else darkMode == DarkMode.ON
        }

    val state =
        AppearanceUiState(
            dynamicTheme = dynamicTheme,
            randomThemeOnStartup = randomThemeOnStartup,
            darkMode = darkMode,
            useDarkTheme = useDarkTheme,
            pureBlack = pureBlack,
            splashOverlayEnabled = splashOverlayEnabled,
            splashShapePreference = splashShapePreference,
            fontPreference = fontPreference,
            customFontUri = customFontUri,
            customFontName = customFontName,
            dotMatrixAccents = dotMatrixAccents,
            sliderStyle = sliderStyle,
            quickPicksDisplayMode = quickPicksDisplayMode,
            heroCarouselRichCards = heroCarouselRichCards,
            defaultOpenTab = defaultOpenTab,
            defaultChip = defaultChip,
            showHomeCategoryChips = showHomeCategoryChips,
            showTagsInLibrary = showTagsInLibrary,
            swipeToSong = swipeToSong,
            swipeRightAction = swipeRightAction,
            swipeLeftAction = swipeLeftAction,
            marqueeEnabled = marqueeEnabled,
            scrollCurveEnabled = scrollCurveEnabled,
            screenOrientation = screenOrientation,
            thumbnailCornerRadius = thumbnailCornerRadius,
            playerBackgroundStyle = playerBackgroundStyle,
            playerDesignStyle = playerDesignStyle,
            blurRadius = blurRadius,
            disableBlur = disableBlur,
            homeBackgroundStyle = homeBackgroundStyle,
        )

    val actions =
        remember(navController) {
            AppearanceUiActions(
                onNavigateUp = navController::navigateUp,
                onNavigateHome = navController::backToMain,
                onNavigatePalettePicker = { navController.navigate(AppearanceContract.PALETTE_PICKER_ROUTE) },
                onNavigateThemeCreator = { navController.navigate(AppearanceContract.THEME_CREATOR_ROUTE) },
                onNavigateGraphics = { navController.navigate(AppearanceContract.GRAPHICS_ROUTE) },
                onDynamicThemeChange = onDynamicThemeChange,
                onRandomThemeOnStartupChange = onRandomThemeOnStartupChange,
                onDarkModeChange = onDarkModeChange,
                onPureBlackChange = onPureBlackChange,
                onSplashOverlayEnabledChange = onSplashOverlayEnabledChange,
                onSplashShapePreferenceChange = onSplashShapePreferenceChange,
                onNavigateCanvas = { navController.navigate(AppearanceContract.CANVAS_ROUTE) },
                onFontPreferenceChange = onFontPreferenceChange,
                onPickCustomFont = pickCustomFont,
                onDotMatrixAccentsChange = onDotMatrixAccentsChange,
                onSliderStyleChange = onSliderStyleChange,
                onQuickPicksDisplayModeChange = onQuickPicksDisplayModeChange,
                onHeroCarouselRichCardsChange = onHeroCarouselRichCardsChange,
                onDefaultOpenTabChange = onDefaultOpenTabChange,
                onDefaultChipChange = onDefaultChipChange,
                onShowHomeCategoryChipsChange = onShowHomeCategoryChipsChange,
                onShowTagsInLibraryChange = onShowTagsInLibraryChange,
                onSwipeToSongChange = onSwipeToSongChange,
                onSwipeRightActionChange = { onSwipeRightActionRawChange(it.name) },
                onSwipeLeftActionChange = { onSwipeLeftActionRawChange(it.name) },
                onMarqueeEnabledChange = onMarqueeEnabledChange,
                onScrollCurveEnabledChange = onScrollCurveEnabledChange,
                onScreenOrientationChange = onScreenOrientationChange,
            )
        }

    AppearanceSettingsScreen(
        state = state,
        actions = actions,
    )
}

@Composable
internal fun AppearanceSettingsScreen(
    state: AppearanceSettingsUiState,
    actions: AppearanceSettingsUiActions,
    modifier: Modifier = Modifier,
) {
    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.appearance)) },
        onBackClick = actions.onNavigateUp,
        onBackLongClick = actions.onNavigateHome,
        modifier = modifier,
        scrollable = true,
    ) {
        AppearanceSettingsContent(
            state = state,
            actions = actions,
        )
    }
}

@ThemePreviews
@Composable
private fun AppearanceSettingsPreview() {
    TestThemeWrapper {
        AppearanceSettings(navController = rememberNavController())
    }
}
