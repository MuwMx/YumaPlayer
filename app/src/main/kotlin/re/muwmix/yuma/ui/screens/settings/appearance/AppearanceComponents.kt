/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.YumaElasticSlider
import re.muwmix.yuma.ui.settings.SettingsDimensions

@Composable
fun DarkModeSelector(
    darkMode: DarkMode,
    onDarkModeChange: (DarkMode) -> Unit,
) {
    EnumListPreference(
        title = { Text(stringResource(R.string.dark_theme)) },
        icon = { Icon(painterResource(R.drawable.dark_mode), null, modifier = Modifier.size(24.dp)) },
        selectedValue = darkMode,
        onValueSelected = onDarkModeChange,
        valueText = {
            when (it) {
                DarkMode.ON -> stringResource(R.string.dark_theme_on)
                DarkMode.OFF -> stringResource(R.string.dark_theme_off)
                DarkMode.AUTO -> stringResource(R.string.dark_theme_follow_system)
            }
        },
    )
}

@Composable
fun HomeBackgroundSelector(
    homeBackgroundStyle: HomeBackgroundStyle,
    onHomeBackgroundStyleChange: (HomeBackgroundStyle) -> Unit,
) {
    EnumListPreference(
        title = { Text(stringResource(R.string.home_background)) },
        icon = { Icon(painterResource(R.drawable.image), null, modifier = Modifier.size(24.dp)) },
        selectedValue = homeBackgroundStyle,
        onValueSelected = onHomeBackgroundStyleChange,
        valueText = {
            when (it) {
                HomeBackgroundStyle.OFF -> stringResource(R.string.home_background_none)
                HomeBackgroundStyle.TONAL -> stringResource(R.string.home_background_tonal)
                HomeBackgroundStyle.CIRCLES -> stringResource(R.string.home_background_circles)
                HomeBackgroundStyle.RINGS -> stringResource(R.string.home_background_rings)
                HomeBackgroundStyle.MESH -> stringResource(R.string.home_background_mesh)
                HomeBackgroundStyle.GRID -> stringResource(R.string.home_background_grid)
                HomeBackgroundStyle.PARTICLES -> stringResource(R.string.home_background_particles)
                HomeBackgroundStyle.SNOW -> stringResource(R.string.home_background_snow)
                HomeBackgroundStyle.SPACE -> stringResource(R.string.home_background_space)
                HomeBackgroundStyle.LAVA -> stringResource(R.string.home_background_lava)
                HomeBackgroundStyle.AURORA_FIELD -> stringResource(R.string.ambient_canvas_aurora)
                HomeBackgroundStyle.PIXEL_SNOW -> stringResource(R.string.ambient_canvas_pixel_snow)
                HomeBackgroundStyle.AURORA_SNOW -> stringResource(R.string.ambient_canvas_aurora_snow)
                HomeBackgroundStyle.DOT_GRID -> stringResource(R.string.ambient_canvas_dot_grid)
            }
        },
    )
}

@Composable
internal fun BlurRadiusSliderItem(
    value: Float,
    onValueChangeFinished: (Float) -> Unit,
) {
    var localValue by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { localValue = value }

    val steps = (SettingsDimensions.BlurRadiusMax - SettingsDimensions.BlurRadiusMin).roundToInt() - 1

    PreferenceEntry(
        title = { Text("${stringResource(R.string.blur_radius)} — ${localValue.roundToInt()} dp") },
        description = stringResource(R.string.blur_radius_desc),
        content = {
            Spacer(Modifier.height(4.dp))
            YumaElasticSlider(
                value = localValue,
                onValueChange = { localValue = it.roundToInt().toFloat() },
                valueRange = SettingsDimensions.BlurRadiusMin..SettingsDimensions.BlurRadiusMax,
                steps = steps,
                onValueChangeFinished = { onValueChangeFinished(localValue.roundToInt().toFloat()) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
internal fun HomeBackgroundSliderItem(
    title: String,
    value: Float,
    onValueChangeFinished: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: (Float) -> String,
) {
    var localValue by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { localValue = value }

    PreferenceEntry(
        title = { Text(title) },
        description = valueText(localValue),
        content = {
            Spacer(Modifier.height(4.dp))
            YumaElasticSlider(
                value = localValue,
                onValueChange = { localValue = it },
                valueRange = valueRange,
                steps = 19,
                onValueChangeFinished = { onValueChangeFinished(localValue) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}
