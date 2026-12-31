/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.ResourceFont
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PoppinsFamily: FontFamily = runCatching {
    FontFamily(
        ResourceFont("fonts/poppins.ttf", FontWeight.Normal, FontStyle.Normal),
        ResourceFont("fonts/google_sans_bold.ttf", FontWeight.Bold, FontStyle.Normal),
        ResourceFont("fonts/google_sans_regular.ttf", FontWeight.Medium, FontStyle.Normal),
    )
}.getOrElse { FontFamily.SansSerif }

val GoogleSansFamily: FontFamily = runCatching {
    FontFamily(
        ResourceFont("fonts/google_sans_regular.ttf", FontWeight.Normal, FontStyle.Normal),
        ResourceFont("fonts/google_sans_bold.ttf", FontWeight.Bold, FontStyle.Normal),
        ResourceFont("fonts/google_sans_bold.ttf", FontWeight.SemiBold, FontStyle.Normal),
        ResourceFont("fonts/google_sans_bold.ttf", FontWeight.Medium, FontStyle.Normal),
    )
}.getOrElse { FontFamily.SansSerif }

val LyricsFamily: FontFamily = runCatching {
    FontFamily(
        ResourceFont("fonts/sfprodisplaybold.ttf", FontWeight.Normal, FontStyle.Normal),
        ResourceFont("fonts/sfprodisplaybold.ttf", FontWeight.Bold, FontStyle.Normal),
    )
}.getOrElse { FontFamily.SansSerif }

val DefaultThemeColor = Color(0xFFED5564)

@Immutable
data class YumaPalette(
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHigher: Color,
    val glass: Color,
    val glassBorder: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val tertiary: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val success: Color,
    val error: Color,
    val divider: Color,
    val gradientPrimary: Brush,
    val gradientHero: Brush,
    val isDark: Boolean,
)

private fun rgbToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val lightness = (max + min) / 2f
    if (max == min) return floatArrayOf(0f, 0f, lightness)
    val delta = max - min
    val saturation = if (lightness > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue = when (max) {
        r -> ((g - b) / delta + if (g < b) 6f else 0f) / 6f
        g -> ((b - r) / delta + 2f) / 6f
        else -> ((r - g) / delta + 4f) / 6f
    }
    return floatArrayOf(hue, saturation, lightness)
}

private fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 1f) + 1f) % 1f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    if (s == 0f) return Color(l, l, l)
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    fun channel(offset: Float): Float {
        var t = h + offset
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return Color(channel(1f / 3f), channel(0f), channel(-1f / 3f))
}

private fun mixColors(a: Color, b: Color, t: Float): Color = Color(
    red = a.red * (1f - t) + b.red * t,
    green = a.green * (1f - t) + b.green * t,
    blue = a.blue * (1f - t) + b.blue * t,
    alpha = a.alpha * (1f - t) + b.alpha * t,
)

private fun sanitizeAccent(seed: Color?): Color {
    if (seed == null || seed.alpha < 0.5f) return DefaultThemeColor
    val hsl = rgbToHsl(seed)
    if (hsl[1] < 0.16f || hsl[2] < 0.08f || hsl[2] > 0.95f) return DefaultThemeColor
    return seed
}

private fun buildPalette(dark: Boolean, seed: Color?): YumaPalette {
    val accent = sanitizeAccent(seed)
    val hsl = rgbToHsl(accent)
    val hue = hsl[0]
    val rawSat = hsl[1]

    if (dark) {
        val primary = hslToColor(hue, rawSat.coerceIn(0.52f, 0.78f), 0.62f)
        val primaryBright = hslToColor(hue, rawSat.coerceIn(0.5f, 0.76f), 0.69f)
        val secondary = hslToColor(hue - 0.04f, rawSat.coerceIn(0.38f, 0.65f), 0.76f)
        val tertiary = hslToColor(hue + 0.08f, rawSat.coerceIn(0.32f, 0.6f), 0.72f)
        val background = Color(0xFF0A0A0B)
        val backgroundElevated = Color(0xFF111113)
        val surface = Color(0xFF161618)
        val surfaceHigh = Color(0xFF1F1F22)
        val surfaceHigher = Color(0xFF2A2A2E)
        val textPrimary = Color(0xFFF5F4F3)
        return YumaPalette(
            background = background,
            backgroundElevated = backgroundElevated,
            surface = surface,
            surfaceHigh = surfaceHigh,
            surfaceHigher = surfaceHigher,
            glass = Color(0xCC18181B),
            glassBorder = Color(0x1FFFFFFF),
            primary = primary,
            onPrimary = Color.White,
            secondary = secondary,
            tertiary = tertiary,
            accent = primaryBright,
            textPrimary = textPrimary,
            textSecondary = textPrimary.copy(alpha = 0.72f),
            textTertiary = textPrimary.copy(alpha = 0.5f),
            success = Color(0xFF6EE7A8),
            error = Color(0xFFFF7A86),
            divider = Color(0x1AFFFFFF),
            gradientPrimary = Brush.linearGradient(listOf(primary, primaryBright)),
            gradientHero = Brush.linearGradient(
                listOf(mixColors(backgroundElevated, primary, 0.14f), backgroundElevated, background),
            ),
            isDark = true,
        )
    }

    val primary = hslToColor(hue, rawSat.coerceIn(0.55f, 0.82f) * 0.88f, 0.44f)
    val primaryBright = hslToColor(hue, rawSat.coerceIn(0.55f, 0.8f) * 0.85f, 0.5f)
    val secondary = hslToColor(hue - 0.04f, rawSat.coerceIn(0.4f, 0.65f) * 0.8f, 0.38f)
    val tertiary = hslToColor(hue + 0.08f, rawSat.coerceIn(0.35f, 0.6f) * 0.8f, 0.4f)
    val background = Color(0xFFF5F4F2)
    val backgroundElevated = Color(0xFFFFFFFF)
    val surface = Color(0xFFFFFFFF)
    val surfaceHigh = Color(0xFFF0EFED)
    val surfaceHigher = Color(0xFFE5E3E0)
    val textPrimary = Color(0xFF1A1817)
    return YumaPalette(
        background = background,
        backgroundElevated = backgroundElevated,
        surface = surface,
        surfaceHigh = surfaceHigh,
        surfaceHigher = surfaceHigher,
        glass = Color(0xE6FFFFFF),
        glassBorder = Color(0x1F1A1817),
        primary = primary,
        onPrimary = Color.White,
        secondary = secondary,
        tertiary = tertiary,
        accent = primaryBright,
        textPrimary = textPrimary,
        textSecondary = textPrimary.copy(alpha = 0.7f),
        textTertiary = textPrimary.copy(alpha = 0.5f),
        success = Color(0xFF1B8A57),
        error = Color(0xFFBA1A1A),
        divider = Color(0x1A1A1817),
        gradientPrimary = Brush.linearGradient(listOf(primary, primaryBright)),
        gradientHero = Brush.linearGradient(
            listOf(mixColors(backgroundElevated, primary, 0.09f), background, background),
        ),
        isDark = false,
    )
}

private val DarkPalette = buildPalette(dark = true, seed = null)
private val LightPalette = buildPalette(dark = false, seed = null)

val LocalYumaPalette = staticCompositionLocalOf { DarkPalette }
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

object YumaThemeColors {
    val palette: YumaPalette
        @Composable get() = LocalYumaPalette.current
}

private fun buildTypography(): Typography {
    fun style(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = (size * 1.35f).toInt(), spacing: Double = 0.0) =
        TextStyle(
            fontFamily = GoogleSansFamily,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = spacing.sp,
        )

    return Typography(
        displayLarge = style(57, FontWeight.Bold, 64, -0.5),
        displayMedium = style(45, FontWeight.Bold, 52, -0.3),
        displaySmall = style(36, FontWeight.Bold, 44),
        headlineLarge = style(32, FontWeight.Bold, 40),
        headlineMedium = style(28, FontWeight.Bold, 36),
        headlineSmall = style(24, FontWeight.SemiBold, 32),
        titleLarge = style(22, FontWeight.SemiBold, 28),
        titleMedium = style(16, FontWeight.SemiBold, 24, 0.1),
        titleSmall = style(14, FontWeight.SemiBold, 20, 0.1),
        bodyLarge = style(16, FontWeight.Normal, 24, 0.15),
        bodyMedium = style(14, FontWeight.Normal, 20, 0.15),
        bodySmall = style(12, FontWeight.Normal, 16, 0.2),
        labelLarge = style(14, FontWeight.SemiBold, 20, 0.1),
        labelMedium = style(12, FontWeight.Medium, 16, 0.3),
        labelSmall = style(11, FontWeight.Medium, 16, 0.3),
    )
}

private val AppTypography = buildTypography()

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun YumaDesktopTheme(
    darkTheme: Boolean = true,
    accentSeed: Color? = null,
    animationsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = remember(darkTheme, accentSeed) { buildPalette(darkTheme, accentSeed) }
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = mixColors(palette.surface, palette.primary, 0.3f),
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondary,
            onSecondary = Color(0xFF1F1218),
            secondaryContainer = mixColors(palette.surface, palette.secondary, 0.24f),
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.tertiary,
            onTertiary = Color(0xFF1D1508),
            tertiaryContainer = mixColors(palette.surface, palette.tertiary, 0.22f),
            onTertiaryContainer = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.background,
            surfaceContainerLow = palette.backgroundElevated,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceHigh,
            surfaceContainerHighest = palette.surfaceHigher,
            outline = palette.textTertiary,
            outlineVariant = palette.divider,
            error = palette.error,
            onError = Color(0xFF3B0006),
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = mixColors(palette.surface, palette.primary, 0.16f),
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondary,
            onSecondary = palette.onPrimary,
            secondaryContainer = mixColors(palette.surface, palette.secondary, 0.14f),
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.tertiary,
            onTertiary = Color.White,
            tertiaryContainer = mixColors(palette.surface, palette.tertiary, 0.14f),
            onTertiaryContainer = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.backgroundElevated,
            surfaceContainerLow = palette.background,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceHigh,
            surfaceContainerHighest = palette.surfaceHigher,
            outline = palette.textTertiary,
            outlineVariant = palette.divider,
            error = palette.error,
            onError = Color.White,
        )
    }

    CompositionLocalProvider(
        LocalYumaPalette provides palette,
        LocalAnimationsEnabled provides animationsEnabled,
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
