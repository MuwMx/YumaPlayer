/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.constants.BlurNavBarKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.PureBlackKey
import re.muwmix.yuma.ui.component.LocalArtworkSurfaceColor
import re.muwmix.yuma.ui.component.glass.GlassFadeDirection
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.ProgressiveGlassBackground
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YdsInsets
import re.muwmix.yuma.ui.utils.LocalPlayerBackdropAlpha
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun HeaderGlassBackdrop(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    hasCollapsibleHeader: Boolean = false,
    glassState: GlassState?,
    pureBlack: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") blurRadius: Float? = null,
    height: Dp? = null,
    alwaysShowFallback: Boolean = false,
    opaqueBackdrop: Boolean = false,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
) {
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val (blurNavBar) = rememberPreference(BlurNavBarKey, true)
    val animationsDisabled = LocalAnimationsDisabled.current
    val (pureBlackPref) = rememberPreference(PureBlackKey, false)

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val effectivePureBlack = (pureBlack ?: pureBlackPref) && isDarkTheme

    val pixelMode = LocalYumaDesignTokens.current.pixelCornersEnabled
    val isBlurActive = blurNavBar && !disableBlur &&
        !animationsDisabled &&
        !pixelMode &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        glassState != null

    val statusBarTop = with(LocalDensity.current) { YdsInsets.stableSystemBars.getTop(this).toDp() }
    val effectiveHeight = (height ?: (AppBarHeight + statusBarTop)) + SettingsDimensions.HeaderFadeFeather

    val hasArtworkSurface = LocalArtworkSurfaceColor.current != null
    val effectiveSurfaceColor = if (effectivePureBlack && !hasArtworkSurface) Color.Black else surfaceColor
    val backdropAlphaProvider = LocalPlayerBackdropAlpha.current
    val effectiveAlpha: () -> Float = if (opaqueBackdrop) {
        { 1f }
    } else {
        {
            val p = progress()
            val baseAlpha = if (hasCollapsibleHeader) {
                smoothstep(0.70f, 0.95f, p)
            } else {
                if (isBlurActive || !alwaysShowFallback) p else 1f
            }
            baseAlpha * backdropAlphaProvider()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(effectiveHeight)
            .graphicsLayer {
                alpha = effectiveAlpha()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) {
        if (opaqueBackdrop) {
            val barHeight = height ?: (AppBarHeight + statusBarTop)
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .background(effectiveSurfaceColor),
                )
                if (!pixelMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        effectiveSurfaceColor,
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                }
            }
        } else if (isBlurActive) {
            ProgressiveGlassBackground(
                state = glassState,
                maxBlurRadius = { SettingsDimensions.BlurRadiusDefault },
                tint = Color.Transparent,
                foundationColor = effectiveSurfaceColor,
                direction = GlassFadeDirection.BottomToTop,
                steps = 3,
                obscured = { effectiveAlpha() <= 0.001f },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to effectiveSurfaceColor.copy(alpha = 0.90f),
                            0.3f to effectiveSurfaceColor.copy(alpha = 0.60f),
                            0.6f to effectiveSurfaceColor.copy(alpha = 0.30f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                effectiveSurfaceColor.copy(alpha = 0.95f),
                                effectiveSurfaceColor.copy(alpha = 0.85f),
                                effectiveSurfaceColor.copy(alpha = 0.6f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
    }
}

internal fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
