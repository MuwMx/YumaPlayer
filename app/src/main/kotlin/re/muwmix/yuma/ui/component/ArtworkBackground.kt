/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import android.util.LruCache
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
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.theme.LocalYumaArtworkAccentColor
import re.muwmix.yuma.ui.theme.LocalYumaArtworkSurfaceColor
import re.muwmix.yuma.ui.theme.extractSeedColor
import re.muwmix.yuma.utils.reportException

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

private data class CachedArtworkColors(
    val surface: Color,
    val accent: Color,
)

private val artworkSurfaceCache = LruCache<String, CachedArtworkColors>(64)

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

    val cacheKey = remember(artworkModel, isDarkTheme) {
        if (artworkModel != null) {
            "muted_v1_${if (isDarkTheme) "d" else "l"}:$artworkModel"
        } else {
            null
        }
    }

    val defaultPrimary = MaterialTheme.colorScheme.primary
    val initialColors = remember(cacheKey, enabled, defaultSurface) {
        if (enabled && cacheKey != null) {
            artworkSurfaceCache.get(cacheKey)
        } else {
            null
        }
    }

    var targetSurface by remember(artworkModel, enabled, isDarkTheme, defaultSurface) {
        mutableStateOf(initialColors?.surface ?: defaultSurface)
    }
    var targetAccent by remember(artworkModel, enabled, isDarkTheme, defaultSurface) {
        mutableStateOf(initialColors?.accent ?: Color.Unspecified)
    }

    LaunchedEffect(artworkModel, enabled, isDarkTheme, defaultSurface, context) {
        if (!enabled || artworkModel == null) {
            return@LaunchedEffect
        }
        val cached = cacheKey?.let(artworkSurfaceCache::get)
        if (cached != null) {
            targetSurface = cached.surface
            targetAccent = cached.accent
            return@LaunchedEffect
        }
        try {
            val result = withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(artworkModel)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                context.imageLoader.execute(request)
            }
            when (result) {
                is SuccessResult -> {
                    val seedColor = withContext(Dispatchers.Default) {
                        extractSeedColor(result.image.toBitmap())
                    }
                    val mutedColor = withContext(Dispatchers.Default) {
                        deriveMutedBackgroundColor(seedColor, isDarkTheme)
                    }
                    if (cacheKey != null) {
                        artworkSurfaceCache.put(
                            cacheKey,
                            CachedArtworkColors(surface = mutedColor, accent = seedColor),
                        )
                    }
                    targetSurface = mutedColor
                    targetAccent = seedColor
                }
                is ErrorResult -> {
                    reportException(result.throwable)
                    targetSurface = defaultSurface
                    targetAccent = Color.Unspecified
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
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