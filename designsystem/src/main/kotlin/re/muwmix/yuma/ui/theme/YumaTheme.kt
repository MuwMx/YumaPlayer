/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

@Immutable
data class YumaColorScheme(
    val glassBackground: Color,
    val glassBorder: Color,
    val cardBackgroundOpaque: Color,
    val sheetBackground: Color,
    val sheetSurfaceElevated: Color,
    val buttonSecondary: Color,
    val buttonDestructiveBg: Color,
    val buttonDestructiveContent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val rippleColor: Color,
    val chipSelectedBackground: Color,
    val chipSelectedContent: Color,
    val chipUnselectedBackground: Color,
    val chipUnselectedBorder: Color,
    val chipUnselectedContent: Color,
    val artworkGlassBackground: Color,
    val artworkGlassBorder: Color,
)

fun lightYumaColorScheme(
    colorScheme: ColorScheme
): YumaColorScheme {
    val matteFill = lerp(Color(0xFFE6E6E4), colorScheme.primary, 0.10f)
    val matteBorder = lerp(Color(0xFFC8CDD4), colorScheme.primary, 0.35f)
    val sheetBg = lerp(colorScheme.surfaceContainerLow, colorScheme.primary, 0.05f)
    val sheetElevated = lerp(colorScheme.surfaceContainerHigh, colorScheme.primary, 0.08f)
    val secondaryBtn = lerp(colorScheme.surfaceContainerHighest, colorScheme.primary, 0.08f)
    return YumaColorScheme(
        glassBackground = matteFill.copy(alpha = 0.80f),
        glassBorder = matteBorder,
        cardBackgroundOpaque = matteFill,
        sheetBackground = sheetBg,
        sheetSurfaceElevated = sheetElevated,
        buttonSecondary = secondaryBtn,
        buttonDestructiveBg = colorScheme.error.copy(alpha = 0.14f),
        buttonDestructiveContent = colorScheme.error,
        textPrimary = colorScheme.onSurface,
        textSecondary = colorScheme.onSurface.copy(alpha = 0.65f),
        rippleColor = colorScheme.onSurface.copy(alpha = 0.12f),
        chipSelectedBackground = colorScheme.primary,
        chipSelectedContent = colorScheme.onPrimary,
        chipUnselectedBackground = matteFill,
        chipUnselectedBorder = matteBorder,
        chipUnselectedContent = colorScheme.onSurfaceVariant,
        artworkGlassBackground = Color.Black.copy(alpha = 0.28f),
        artworkGlassBorder = Color.White.copy(alpha = 0.14f),
    )
}

fun darkYumaColorScheme(
    colorScheme: ColorScheme,
    pureBlack: Boolean = false,
): YumaColorScheme {
    val baseFill = if (pureBlack) Color(0xFF050505) else colorScheme.surfaceContainerLow
    val baseBorder = if (pureBlack) Color(0xFF191919) else colorScheme.outlineVariant
    val matteFill = lerp(baseFill, colorScheme.primary, if (pureBlack) 0.10f else 0.08f)
    val matteBorder = lerp(baseBorder, colorScheme.primary, 0.35f)
    val sheetBg = if (pureBlack) {
        lerp(Color(0xFF101012), colorScheme.primary, 0.11f)
    } else {
        lerp(colorScheme.surfaceContainerLow, colorScheme.primary, 0.11f)
    }
    val sheetElevated = if (pureBlack) {
        lerp(Color(0xFF1A1A1E), colorScheme.primary, 0.15f)
    } else {
        lerp(colorScheme.surfaceContainerHigh, colorScheme.primary, 0.15f)
    }
    val secondaryBtn = if (pureBlack) {
        lerp(Color(0xFF1C1C20), colorScheme.primary, 0.08f)
    } else {
        lerp(colorScheme.surfaceContainerHighest, colorScheme.primary, 0.08f)
    }
    return YumaColorScheme(
        glassBackground = matteFill.copy(alpha = if (pureBlack) 0.72f else 0.68f),
        glassBorder = matteBorder.copy(alpha = if (pureBlack) 0.18f else 0.22f),
        cardBackgroundOpaque = matteFill,
        sheetBackground = sheetBg,
        sheetSurfaceElevated = sheetElevated,
        buttonSecondary = secondaryBtn,
        buttonDestructiveBg = colorScheme.error.copy(alpha = 0.14f),
        buttonDestructiveContent = colorScheme.error,
        textPrimary = colorScheme.onSurface,
        textSecondary = colorScheme.onSurface.copy(alpha = 0.65f),
        rippleColor = colorScheme.onSurface.copy(alpha = 0.16f),
        chipSelectedBackground = colorScheme.primary,
        chipSelectedContent = colorScheme.onPrimary,
        chipUnselectedBackground = matteFill,
        chipUnselectedBorder = matteBorder,
        chipUnselectedContent = colorScheme.onSurfaceVariant,
        artworkGlassBackground = Color.Black.copy(alpha = 0.28f),
        artworkGlassBorder = Color.White.copy(alpha = 0.14f),
    )
}
val LocalYumaColors = staticCompositionLocalOf<YumaColorScheme> {
    error("No YumaColorScheme provided. Make sure to wrap content in YumaTheme.")
}

@Composable
fun YumaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    val yumaColors = remember(darkTheme, pureBlack, colorScheme) {
        if (darkTheme) {
            darkYumaColorScheme(colorScheme, pureBlack = pureBlack)
        } else {
            lightYumaColorScheme(colorScheme)
        }
    }

    CompositionLocalProvider(
        LocalYumaColors provides yumaColors,
        content = content
    )
}