/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.theme.ArtworkPaletteRepository
import re.muwmix.yuma.ui.theme.LocalYumaArtworkAccentColor
import re.muwmix.yuma.ui.theme.LocalYumaArtworkSurfaceColor

val LocalArtworkSurfaceColor = compositionLocalOf<State<Color>?> { null }
val LocalArtworkAccentColor = compositionLocalOf<State<Color>?> { null }

@Immutable
data class ArtworkBackgroundState(
    val targetSurface: Color,
    val animatedColor: State<Color>,
    val targetAccent: Color = Color.Unspecified,
    val animatedAccentColor: State<Color>? = null,
    val isActive: Boolean = true,
) {
    val backgroundColor: Color get() = animatedColor.value
    val surfaceColor: Color get() = targetSurface
}

private fun deriveMutedBackgroundColor(seedColor: Color, isDarkTheme: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedColor.toArgb(), hsl)
    return if (isDarkTheme) {
        hsl[1] = (hsl[1] * 0.9f).coerceAtMost(0.62f)
        hsl[2] = (hsl[2] * 0.5f).coerceIn(0.09f, 0.30f)
        Color(ColorUtils.HSLToColor(hsl))
    } else {
        hsl[1] = (hsl[1] * 0.45f).coerceAtMost(0.35f)
        hsl[2] = (0.90f + hsl[2] * 0.08f).coerceIn(0.90f, 0.96f)
        Color(ColorUtils.HSLToColor(hsl))
    }
}

@Composable
fun rememberArtworkBackground(
    artworkModel: Any?,
    enabled: Boolean = true,
): ArtworkBackgroundState {
    val defaultSurface = MaterialTheme.colorScheme.surface
    val isDarkTheme = defaultSurface.luminance() < 0.5f
    val animationsDisabled = LocalAnimationsDisabled.current
    val context = LocalContext.current

    val artworkKey = remember(artworkModel) {
        when (artworkModel) {
            is String -> artworkModel.trim().takeIf(String::isNotBlank)
            is Uri -> artworkModel.toString().trim().takeIf(String::isNotBlank)
            else -> null
        }
    }

    val defaultPrimary = MaterialTheme.colorScheme.primary
    val initialSeed = remember(artworkKey, enabled) {
        if (enabled && artworkKey != null) {
            ArtworkPaletteRepository.getCached(artworkKey)?.let { Color(it.seedColor) }
        } else {
            null
        }
    }
    val initialSurface = remember(initialSeed, isDarkTheme, defaultSurface) {
        initialSeed?.let { deriveMutedBackgroundColor(it, isDarkTheme) } ?: defaultSurface
    }

    var targetSurface by remember(artworkKey, enabled, isDarkTheme, defaultSurface) {
        mutableStateOf(initialSurface)
    }
    var targetAccent by remember(artworkKey, enabled, isDarkTheme, defaultSurface) {
        mutableStateOf(initialSeed ?: Color.Unspecified)
    }

    LaunchedEffect(artworkKey, enabled, isDarkTheme, defaultSurface, context) {
        if (!enabled || artworkKey == null) {
            return@LaunchedEffect
        }
        val bundle = ArtworkPaletteRepository.getCached(artworkKey)
            ?: ArtworkPaletteRepository.getOrLoad(context, artworkKey)
        if (bundle != null) {
            val seedColor = Color(bundle.seedColor)
            targetSurface = deriveMutedBackgroundColor(seedColor, isDarkTheme)
            targetAccent = seedColor
        } else {
            targetSurface = defaultSurface
            targetAccent = Color.Unspecified
        }
    }

    val animatedColor = animateColorAsState(
        targetValue = if (enabled) targetSurface else defaultSurface,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            tween(durationMillis = 400, easing = FastOutSlowInEasing)
        },
        label = "artworkBackground",
    )
    val animatedAccentColor = animateColorAsState(
        targetValue = if (enabled && targetAccent != Color.Unspecified) targetAccent else defaultPrimary,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            tween(durationMillis = 400, easing = FastOutSlowInEasing)
        },
        label = "artworkAccent",
    )

    return remember(targetSurface, animatedColor, targetAccent, animatedAccentColor, enabled) {
        ArtworkBackgroundState(
            targetSurface = targetSurface,
            animatedColor = animatedColor,
            targetAccent = targetAccent,
            animatedAccentColor = animatedAccentColor,
            isActive = enabled,
        )
    }
}

fun Modifier.artworkBackground(artworkBackground: ArtworkBackgroundState): Modifier =
    if (artworkBackground.isActive) {
        this.drawBehind {
            drawRect(artworkBackground.animatedColor.value)
        }
    } else {
        this
    }

@Composable
fun ProvideArtworkSurface(
    artworkBackground: ArtworkBackgroundState,
    content: @Composable () -> Unit,
) {
    if (artworkBackground.isActive && artworkBackground.targetSurface != Color.Unspecified) {
        val accentState = artworkBackground.animatedAccentColor?.takeIf {
            artworkBackground.targetAccent != Color.Unspecified
        }
        CompositionLocalProvider(
            LocalArtworkSurfaceColor provides artworkBackground.animatedColor,
            LocalArtworkAccentColor provides accentState,
            LocalYumaArtworkSurfaceColor provides artworkBackground.animatedColor.value,
            LocalYumaArtworkAccentColor provides (accentState?.value ?: Color.Unspecified),
        ) {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(surface = artworkBackground.targetSurface),
                content = content,
            )
        }
    } else {
        content()
    }
}

@Composable
fun rememberArtworkPlayButtonColors(
    enabled: Boolean = true,
): Pair<Color, Color> {
    val artworkAccent = LocalArtworkAccentColor.current?.value
    val baseBg = artworkAccent ?: MaterialTheme.colorScheme.primary
    val baseFg =
        if (artworkAccent != null) {
            if (artworkAccent.luminance() > 0.5f) Color.Black else Color.White
        } else {
            MaterialTheme.colorScheme.onPrimary
        }
    return if (enabled) {
        baseBg to baseFg
    } else {
        baseBg.copy(alpha = 0.38f) to baseFg.copy(alpha = 0.38f)
    }
}