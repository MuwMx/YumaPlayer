/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.home.effects

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.ui.component.YumaAmbientCanvas
import re.muwmix.yuma.ui.component.YumaCanvasPreset

data class HomeBackgroundSettings(
    val style: HomeBackgroundStyle = HomeBackgroundStyle.PIXEL_SNOW,
    val parallaxEnabled: Boolean = true,
    val parallaxSensitivity: Float = 0.6f,
    val brightness: Float = 0.5f,
    val dotGridWave: Boolean = false,
)

val LocalHomeBackgroundStyle = compositionLocalOf { HomeBackgroundSettings() }

@Composable
fun ScreenBackground(modifier: Modifier = Modifier, isVisible: Boolean = true) {
    val homeBackground = LocalHomeBackgroundStyle.current

    if (homeBackground.style == HomeBackgroundStyle.OFF || !isVisible) {
        return
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .drawWithContent {
                    drawContent()
            }
    ) {
        when (homeBackground.style) {
            HomeBackgroundStyle.TONAL -> {
                HomePremiumBackground(
                    blobColor = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp)
                        .align(Alignment.TopCenter)
                )
            }
            HomeBackgroundStyle.CIRCLES -> {
                CirclesBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.RINGS -> {
                RingsBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.MESH -> {
                MeshBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.GRID -> {
                GridBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.PARTICLES -> {
                ParticlesBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.SNOW -> {
                SnowBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.SPACE -> {
                SpaceBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.LAVA -> {
                LavaBackground(
                    parallaxEnabled = homeBackground.parallaxEnabled,
                    parallaxSensitivity = homeBackground.parallaxSensitivity,
                    brightness = homeBackground.brightness,
                    isVisible = true,
                )
            }
            HomeBackgroundStyle.AURORA_FIELD,
            HomeBackgroundStyle.PIXEL_SNOW,
            HomeBackgroundStyle.AURORA_SNOW,
            HomeBackgroundStyle.DOT_GRID -> {
                val preset = when (homeBackground.style) {
                    HomeBackgroundStyle.AURORA_FIELD -> YumaCanvasPreset.AuroraField
                    HomeBackgroundStyle.PIXEL_SNOW -> YumaCanvasPreset.PixelSnow
                    HomeBackgroundStyle.AURORA_SNOW -> YumaCanvasPreset.AuroraSnow
                    else -> YumaCanvasPreset.DotGrid
                }
                YumaAmbientCanvas(
                    preset = preset,
                    isPlaying = true,
                    pureBlack = MaterialTheme.colorScheme.background == Color.Black,
                    isObscured = !isVisible,
                    modifier = Modifier.fillMaxSize(),
                    brightness = homeBackground.brightness,
                    dotGridWave = homeBackground.dotGridWave,
                )
            }
        }
    }
}