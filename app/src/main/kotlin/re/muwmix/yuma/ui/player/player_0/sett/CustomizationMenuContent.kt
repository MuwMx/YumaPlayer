/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sett

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ShowInlineLyricsKey
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SliderStyleKey
import re.muwmix.yuma.ui.component.YumaSegmentedControl
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun CustomizationMenuContent(
    state: PlayerUiState,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    onImmersiveChanged: (Boolean) -> Unit,
    onAction: (PlayerAction) -> Unit
) {
    val (showInlineLyrics, setShowInlineLyrics) = rememberPreference(ShowInlineLyricsKey, defaultValue = true)
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(
        SliderStyleKey,
        defaultValue = SliderStyle.Stardust,
    )
    val sliderStyles = remember {
        listOf(SliderStyle.Standard, SliderStyle.Stardust, SliderStyle.Pixel)
    }
    val colors = LocalYumaColors.current
    val vibrantColor = Color(state.vibrantColor)
    val enabledLabel = stringResource(R.string.enabled)
    val disabledLabel = stringResource(R.string.disabled)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.customization),
            color = colors.textPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = LocalAccentFontFamily.current,
            modifier = Modifier.padding(start = 4.dp, bottom = 16.dp)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                MiniBentoTile(
                    iconResId = if (state.isBlurBackgroundEnabled) R.drawable.blur_on else R.drawable.ic_palette,
                    title = stringResource(R.string.theme),
                    statusLabel = stringResource(
                        if (state.isBlurBackgroundEnabled) R.string.blur else R.string.gradient
                    ),
                    onClick = { onBackgroundStyleChanged(!state.isBlurBackgroundEnabled) },
                    isActive = state.isBlurBackgroundEnabled,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
                MiniBentoTile(
                    iconResId = R.drawable.animation,
                    title = stringResource(R.string.live_background),
                    statusLabel = if (state.isLiveBackgroundEnabled) enabledLabel else disabledLabel,
                    onClick = { onAction(PlayerAction.ToggleLiveBackground) },
                    isActive = state.isLiveBackgroundEnabled,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                MiniBentoTile(
                    iconResId = if (state.isImmersiveEnabled) R.drawable.ic_fullscreen else R.drawable.fullscreen_exit,
                    title = stringResource(id = R.string.immersive_mode),
                    statusLabel = stringResource(
                        if (state.isImmersiveEnabled) R.string.player_design_v7 else R.string.slider_style_standard
                    ),
                    onClick = { onImmersiveChanged(!state.isImmersiveEnabled) },
                    isActive = state.isImmersiveEnabled,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
                MiniBentoTile(
                    iconResId = R.drawable.graphic_eq,
                    title = stringResource(R.string.codec_info),
                    statusLabel = if (state.showCodecInfo) enabledLabel else disabledLabel,
                    onClick = { onAction(PlayerAction.ToggleCodecInfo) },
                    isActive = state.showCodecInfo,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                MiniBentoTile(
                    iconResId = R.drawable.auto_awesome,
                    title = stringResource(R.string.ambient_glow),
                    statusLabel = if (state.isAlbumCoverGlowEnabled) enabledLabel else disabledLabel,
                    onClick = { onAction(PlayerAction.ToggleAlbumCoverGlow) },
                    isActive = state.isAlbumCoverGlowEnabled,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
                MiniBentoTile(
                    iconResId = R.drawable.ic_lyrics,
                    title = stringResource(R.string.show_inline_lyrics),
                    statusLabel = if (showInlineLyrics) enabledLabel else disabledLabel,
                    onClick = { setShowInlineLyrics(!showInlineLyrics) },
                    isActive = showInlineLyrics,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(SettingsDimensions.SpaceM))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            Text(
                text = stringResource(R.string.player_slider_style),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = LocalAccentFontFamily.current,
                modifier = Modifier.padding(start = 4.dp),
            )

            YumaSegmentedControl(
                items = sliderStyles,
                selectedItem = sliderStyle,
                onSelect = onSliderStyleChange,
                label = { style ->
                    when (style) {
                        SliderStyle.Stardust -> stringResource(R.string.slider_style_stardust)
                        SliderStyle.Pixel -> stringResource(R.string.slider_style_pixel)
                        else -> stringResource(R.string.slider_style_standard)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
