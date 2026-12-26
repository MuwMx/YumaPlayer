/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.PixelMascotOverlayEnabledKey
import re.muwmix.yuma.constants.PlayerBackgroundStyle
import re.muwmix.yuma.constants.PlayerDesignStyle
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.ThumbnailCornerRadius
import re.muwmix.yuma.constants.UiDesignTokensKey
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.ListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.mascot.YumaMascotDismissStore
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.utils.rememberPreference
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun AppearanceThemeSection(
    state: AppearanceUiState,
    actions: AppearanceUiActions,
    modifier: Modifier = Modifier,
) {
    AppearanceThemeSection(
        dynamicTheme = state.dynamicTheme,
        onDynamicThemeChange = actions.onDynamicThemeChange,
        randomThemeOnStartup = state.randomThemeOnStartup,
        onRandomThemeOnStartupChange = actions.onRandomThemeOnStartupChange,
        onNavigatePalettePicker = actions.onNavigatePalettePicker,
        onNavigateThemeCreator = actions.onNavigateThemeCreator,
        onNavigateGraphics = actions.onNavigateGraphics,
        darkMode = state.darkMode,
        onDarkModeChange = actions.onDarkModeChange,
        useDarkTheme = state.useDarkTheme,
        pureBlack = state.pureBlack,
        onPureBlackChange = actions.onPureBlackChange,
        splashOverlayEnabled = state.splashOverlayEnabled,
        onSplashOverlayEnabledChange = actions.onSplashOverlayEnabledChange,
        splashShapePreference = state.splashShapePreference,
        onSplashShapePreferenceChange = actions.onSplashShapePreferenceChange,
        onNavigateCanvas = actions.onNavigateCanvas,
        fontPreference = state.fontPreference,
        onFontPreferenceChange = actions.onFontPreferenceChange,
        customFontUri = state.customFontUri,
        customFontName = state.customFontName,
        onPickCustomFont = actions.onPickCustomFont,
        dotMatrixAccents = state.dotMatrixAccents,
        onDotMatrixAccentsChange = actions.onDotMatrixAccentsChange,
        sliderStyle = state.sliderStyle,
        onSliderStyleChange = actions.onSliderStyleChange,
        thumbnailCornerRadius = state.thumbnailCornerRadius,
        playerBackgroundStyle = state.playerBackgroundStyle,
        playerDesignStyle = state.playerDesignStyle,
        blurRadius = state.blurRadius,
        disableBlur = state.disableBlur,
        homeBackgroundStyle = state.homeBackgroundStyle,
        modifier = modifier,
    )
}

@Composable
fun AppearanceThemeSection(
    dynamicTheme: Boolean,
    onDynamicThemeChange: (Boolean) -> Unit,
    randomThemeOnStartup: Boolean,
    onRandomThemeOnStartupChange: (Boolean) -> Unit,
    onNavigatePalettePicker: () -> Unit,
    onNavigateThemeCreator: () -> Unit = {},
    onNavigateGraphics: () -> Unit,
    darkMode: DarkMode,
    onDarkModeChange: (DarkMode) -> Unit,
    useDarkTheme: Boolean,
    pureBlack: Boolean,
    onPureBlackChange: (Boolean) -> Unit,
    splashOverlayEnabled: Boolean,
    onSplashOverlayEnabledChange: (Boolean) -> Unit,
    splashShapePreference: SplashShapePreference,
    onSplashShapePreferenceChange: (SplashShapePreference) -> Unit,
    onNavigateCanvas: () -> Unit,
    fontPreference: AppFontPreference,
    onFontPreferenceChange: (AppFontPreference) -> Unit,
    customFontUri: String,
    customFontName: String,
    onPickCustomFont: () -> Unit,
    dotMatrixAccents: Boolean,
    onDotMatrixAccentsChange: (Boolean) -> Unit,
    sliderStyle: SliderStyle,
    onSliderStyleChange: (SliderStyle) -> Unit,
    modifier: Modifier = Modifier,
    thumbnailCornerRadius: Float = ThumbnailCornerRadius.value,
    playerBackgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT,
    playerDesignStyle: PlayerDesignStyle = PlayerDesignStyle.V4,
    blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    disableBlur: Boolean = false,
    homeBackgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.PARTICLES,
) {
    val context = LocalContext.current
    val (rawTokens) = rememberPreference(UiDesignTokensKey, defaultValue = "")
    val currentTokens = remember(rawTokens, dotMatrixAccents) {
        YumaDesignTokensCodec.decodeOrDefault(rawTokens).copy(dotMatrixAccentsEnabled = dotMatrixAccents)
    }
    var pixelMascotOverlayEnabled by rememberPreference(PixelMascotOverlayEnabledKey, defaultValue = true)
    val dismissedUntilMs by YumaMascotDismissStore.dismissedUntilMs.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dismissedUntilMs) {
        val current = System.currentTimeMillis()
        nowMs = current
        val remainingMs = dismissedUntilMs - current
        if (remainingMs > 0L) {
            delay(remainingMs.milliseconds)
            nowMs = System.currentTimeMillis()
        }
    }
    val isMascotDismissed = dismissedUntilMs > nowMs

    PreferenceGroup(
        title = stringResource(R.string.theme),
        modifier = modifier,
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_customizer_section_presets),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                PresetChipRow(
                    selectedTokens = currentTokens,
                    onApplyPreset = { preset -> applyYumaDesignPreset(context, preset) },
                )
            }
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.enable_dynamic_theme)) },
                icon = { Icon(painterResource(R.drawable.ic_palette), null, modifier = Modifier.size(24.dp)) },
                checked = dynamicTheme,
                onCheckedChange = onDynamicThemeChange,
            )
        }

        item(visible = !dynamicTheme || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            SwitchPreference(
                title = { Text(stringResource(R.string.random_theme_on_startup)) },
                icon = { Icon(painterResource(R.drawable.shuffle), null, modifier = Modifier.size(24.dp)) },
                checked = randomThemeOnStartup,
                onCheckedChange = onRandomThemeOnStartupChange,
            )
        }

        item(visible = !dynamicTheme || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.color_palette)) },
                description = stringResource(R.string.customize_theme_colors),
                icon = { Icon(painterResource(R.drawable.format_paint), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigatePalettePicker,
                showChevron = true,
            )
        }

        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.ui_customizer)) },
                description = stringResource(R.string.ui_customizer_desc),
                icon = { Icon(painterResource(R.drawable.tune), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigateThemeCreator,
                showChevron = true,
            )
        }

        item {
            DarkModeSelector(
                darkMode = darkMode,
                onDarkModeChange = onDarkModeChange,
            )
        }

        item(visible = useDarkTheme) {
            SwitchPreference(
                title = { Text(stringResource(R.string.pure_black)) },
                icon = { Icon(painterResource(R.drawable.contrast), null, modifier = Modifier.size(24.dp)) },
                checked = pureBlack,
                onCheckedChange = onPureBlackChange,
            )
        }

        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.settings_graphics_title)) },
                description = stringResource(R.string.settings_graphics_summary),
                icon = { Icon(painterResource(R.drawable.speed), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigateGraphics,
                showChevron = true,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.splash_overlay_enabled)) },
                icon = { Icon(painterResource(R.drawable.auto_awesome), null, modifier = Modifier.size(24.dp)) },
                checked = splashOverlayEnabled,
                onCheckedChange = onSplashOverlayEnabledChange,
            )
        }

        item(visible = splashOverlayEnabled) {
            EnumListPreference(
                title = { Text(stringResource(R.string.splash_shape_preference)) },
                description = stringResource(R.string.splash_shape_preference_desc),
                icon = { Icon(painterResource(R.drawable.bolt), null, modifier = Modifier.size(24.dp)) },
                selectedValue = splashShapePreference,
                onValueSelected = onSplashShapePreferenceChange,
                valueText = {
                    when (it) {
                        SplashShapePreference.LOGO -> stringResource(R.string.splash_shape_logo)
                        SplashShapePreference.BOLT -> stringResource(R.string.splash_shape_bolt)
                        SplashShapePreference.RING -> stringResource(R.string.splash_shape_ring)
                        SplashShapePreference.RANDOM -> stringResource(R.string.splash_shape_random)
                    }
                },
            )
        }

        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.archivetune_canvas)) },
                description = stringResource(R.string.canvas_settings_subtitle),
                icon = { Icon(painterResource(R.drawable.motion_photos_on), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigateCanvas,
                showChevron = true,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.font_preference)) },
                description = stringResource(R.string.font_preference_desc),
                icon = { Icon(painterResource(R.drawable.text_fields), null, modifier = Modifier.size(24.dp)) },
                selectedValue = fontPreference,
                onValueSelected = onFontPreferenceChange,
                valueText = {
                    when (it) {
                        AppFontPreference.DEFAULT -> stringResource(R.string.font_preference_default)
                        AppFontPreference.SYSTEM -> stringResource(R.string.font_preference_system)
                        AppFontPreference.CUSTOM -> stringResource(R.string.font_preference_custom)
                    }
                },
            )
        }

        item(visible = fontPreference == AppFontPreference.CUSTOM) {
            val customFontDescription =
                if (customFontName.isNotBlank()) {
                    customFontName
                } else if (customFontUri.isBlank()) {
                    stringResource(R.string.custom_font_desc)
                } else {
                    customFontUri
                }
            PreferenceEntry(
                title = { Text(stringResource(R.string.custom_font)) },
                description = customFontDescription,
                icon = { Icon(painterResource(R.drawable.text_fields), null, modifier = Modifier.size(24.dp)) },
                onClick = onPickCustomFont,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.dot_matrix_accents)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null, modifier = Modifier.size(24.dp)) },
                checked = dotMatrixAccents,
                onCheckedChange = onDotMatrixAccentsChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.pixel_mascot_overlay_title)) },
                description = stringResource(R.string.pixel_mascot_overlay_subtitle),
                icon = { Icon(painterResource(R.drawable.auto_awesome), null, modifier = Modifier.size(24.dp)) },
                checked = pixelMascotOverlayEnabled,
                onCheckedChange = { pixelMascotOverlayEnabled = it },
            )
        }

        item(visible = isMascotDismissed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                YumaButton(
                    onClick = { YumaMascotDismissStore.restoreNow() },
                    variant = YumaButtonVariant.Secondary,
                ) {
                    Text(stringResource(R.string.pixel_mascot_restore_now))
                }
            }
        }

        item {
            ListPreference(
                title = { Text(stringResource(R.string.player_slider_style)) },
                icon = { Icon(painterResource(R.drawable.tune), null, modifier = Modifier.size(24.dp)) },
                selectedValue = sliderStyle,
                values = listOf(SliderStyle.Standard, SliderStyle.Stardust),
                valueText = {
                    when (it) {
                        SliderStyle.Stardust -> stringResource(R.string.slider_style_stardust)
                        else -> stringResource(R.string.slider_style_standard)
                    }
                },
                onValueSelected = onSliderStyleChange,
            )
        }
    }
}
