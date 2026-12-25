/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.theme

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import re.muwmix.yuma.constants.AppFontPreference
import androidx.core.graphics.toColorInt

val DefaultThemeColor = Color(0xFFED5564)
val LocalArchiveTuneFontPreference = staticCompositionLocalOf { AppFontPreference.DEFAULT }
val LocalArchiveTuneFontFamily = staticCompositionLocalOf<FontFamily> { AppFontFamily }
val LocalAccentFontFamily = staticCompositionLocalOf<FontFamily> { AppFontFamily }
val LocalDisableAnimations = staticCompositionLocalOf { false }

@Composable
fun rememberArchiveTuneLyricsFontFamily(): FontFamily {
    val fontPreference = LocalArchiveTuneFontPreference.current
    val fontFamily = LocalArchiveTuneFontFamily.current
    return remember(fontPreference, fontFamily) {
        if (fontPreference == AppFontPreference.DEFAULT) LyricsFontFamily else fontFamily
    }
}

data class ThemeSeedPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val neutral: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArchiveTuneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    seedPalette: ThemeSeedPalette? = null,
    useSystemDynamicColor: Boolean = true,
    disableAnimations: Boolean = false,
    fontPreference: AppFontPreference = AppFontPreference.DEFAULT,
    customFontUri: String = "",
    dotMatrixAccents: Boolean = false,
    designTokens: YumaDesignTokens = YumaDesignTokens(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isSystemDynamicColor =
        useSystemDynamicColor && seedPalette == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val customFontFamily =
        produceState<FontFamily?>(
            initialValue = null,
            context,
            fontPreference,
            customFontUri,
        ) {
            value =
                if (fontPreference == AppFontPreference.CUSTOM && customFontUri.isNotBlank()) {
                    CustomFontLoader.loadFontFamily(context.applicationContext, customFontUri)
                } else {
                    null
                }
        }.value

    val resolvedFontFamily =
        remember(fontPreference, customFontFamily) {
            when (fontPreference) {
                AppFontPreference.DEFAULT -> AppFontFamily
                AppFontPreference.SYSTEM -> FontFamily.Default
                AppFontPreference.CUSTOM -> customFontFamily ?: AppFontFamily
            }
        }

    val accentFontFamily =
        remember(dotMatrixAccents, resolvedFontFamily) {
            if (dotMatrixAccents) DotMatrixFontFamily else resolvedFontFamily
        }

    val baseTypography =
        remember(resolvedFontFamily) {
            when (resolvedFontFamily) {
                AppFontFamily -> AppTypography
                FontFamily.Default -> SystemTypography
                else -> typographyFor(resolvedFontFamily)
            }
        }

    val typography =
        remember(baseTypography, dotMatrixAccents, accentFontFamily) {
            if (dotMatrixAccents) {
                baseTypography.copy(
                    headlineMedium = baseTypography.headlineMedium.copy(fontFamily = accentFontFamily),
                    titleLarge = baseTypography.titleLarge.copy(fontFamily = accentFontFamily),
                    titleSmall = baseTypography.titleSmall.copy(fontFamily = accentFontFamily),
                )
            } else {
                baseTypography
            }
        }

    val motionScheme =
        remember(disableAnimations) {
            if (disableAnimations) DisabledMotionScheme else MotionScheme.expressive()
        }

    val appColorScheme =
        remember(seedPalette, themeColor, darkTheme) {
            if (seedPalette != null) {
                if (darkTheme) {
                    darkColorScheme(
                        primary = seedPalette.primary,
                        secondary = seedPalette.secondary,
                        tertiary = seedPalette.tertiary,
                        surface = seedPalette.neutral,
                        background = seedPalette.neutral
                    )
                } else {
                    lightColorScheme(
                        primary = seedPalette.primary,
                        secondary = seedPalette.secondary,
                        tertiary = seedPalette.tertiary,
                        surface = seedPalette.neutral,
                        background = seedPalette.neutral
                    )
                }
            } else {
                if (darkTheme) {
                    generateDarkColorSchemeFromSeed(themeColor)
                } else {
                    generateLightColorSchemeFromSeed(themeColor)
                }
            }
        }



    val baseColorScheme =
        if (isSystemDynamicColor) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            appColorScheme
        }

    val colorScheme =
        remember(baseColorScheme, pureBlack, darkTheme) {
            if (darkTheme) {
                if (pureBlack) baseColorScheme.pureBlack(true) else baseColorScheme
            } else {
                val matteSurface = lerp(Color(0xFFF1F1EF), baseColorScheme.primary, 0.09f)
                baseColorScheme.copy(
                    surface = matteSurface,
                    background = matteSurface,
                )
            }
        }

    val density = LocalDensity.current
    val expressiveShapes =
        remember(
            designTokens.cornerRadiusDp,
            designTokens.pixelCornersEnabled,
            designTokens.pixelStepDp,
            density,
        ) {
            val scale = (designTokens.cornerRadiusDp / 16f).coerceIn(0f, 2f)
            fun shapeFor(baseDp: Float) =
                if (designTokens.pixelCornersEnabled) {
                    PixelCornerShape(
                        corner = (baseDp * scale).dp,
                        step = designTokens.pixelStepDp.dp,
                        density = density,
                    )
                } else {
                    RoundedCornerShape((baseDp * scale).dp)
                }
            Shapes(
                extraSmall = shapeFor(8f),
                small = shapeFor(12f),
                medium = shapeFor(16f),
                large = shapeFor(24f),
                extraLarge = shapeFor(32f),
            )
        }

    CompositionLocalProvider(
        LocalArchiveTuneFontPreference provides fontPreference,
        LocalArchiveTuneFontFamily provides resolvedFontFamily,
        LocalAccentFontFamily provides accentFontFamily,
        LocalDisableAnimations provides disableAnimations,
        LocalYumaDesignTokens provides designTokens,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            typography = typography,
            shapes = expressiveShapes,
        ) {
            YumaTheme(
                darkTheme = darkTheme,
                pureBlack = pureBlack,
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object DisabledMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

private fun Int.toComposeColor(): Color = Color(this.toLong() and 0xFFFFFFFFL)

fun Bitmap.extractThemeColor(): Color {
    val palette = Palette.from(this).maximumColorCount(16).generate()
    val swatch = palette.vibrantSwatch
        ?: palette.dominantSwatch
        ?: palette.mutedSwatch
        ?: palette.lightVibrantSwatch
        ?: palette.darkVibrantSwatch
        ?: palette.lightMutedSwatch
        ?: palette.darkMutedSwatch

    return swatch?.rgb?.toComposeColor() ?: DefaultThemeColor
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) {
        copy(
            surface = Color.Black,
            background = Color.Black,
        )
    } else {
        this
    }

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = value.toComposeColor()
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}

@Serializable
data class ThemeExportV1(
    val version: Int = 1,
    val name: String? = null,
    val primary: String,
    val secondary: String,
    val tertiary: String,
    val neutral: String,
)

object ThemeSeedPaletteCodec {
    private const val PreferencePrefix = "seedPalette:"
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encodeForPreference(palette: ThemeSeedPalette, name: String? = null): String {
        val payload = json.encodeToString(
            ThemeExportV1(
                name = name,
                primary = palette.primary.toHexArgbString(),
                secondary = palette.secondary.toHexArgbString(),
                tertiary = palette.tertiary.toHexArgbString(),
                neutral = palette.neutral.toHexArgbString(),
            ),
        )
        val b64 = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
        return PreferencePrefix + b64
    }

    fun decodeFromPreference(value: String): ThemeSeedPalette? {
        if (!value.startsWith(PreferencePrefix)) return null
        val b64 = value.removePrefix(PreferencePrefix)
        val decoded = runCatching {
            val bytes = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP)
            bytes.toString(Charsets.UTF_8)
        }.getOrNull() ?: return null
        return decodeFromJson(decoded)
    }

    fun decodeFromJson(text: String): ThemeSeedPalette? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val element = json.parseToJsonElement(trimmed)
            val obj = element.jsonObject

            val version = obj["version"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1
            if (version != 1) return@runCatching null

            fun getColor(key: String): Color? = obj[key]?.jsonPrimitive?.content?.toColorOrNull()

            val primary = getColor("primary") ?: return@runCatching null
            val secondary = getColor("secondary") ?: primary
            val tertiary = getColor("tertiary") ?: primary
            val neutral = getColor("neutral") ?: primary

            ThemeSeedPalette(primary, secondary, tertiary, neutral)
        }.getOrNull() ?: decodeFromLegacyObject(trimmed)
    }

    private fun decodeFromLegacyObject(text: String): ThemeSeedPalette? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val element = json.parseToJsonElement(trimmed)
            val obj = element.jsonObject

            fun getHex(key: String): String? = obj[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }

            val primary = getHex("primary")?.toColorOrNull() ?: return@runCatching null
            val secondary = getHex("secondary")?.toColorOrNull() ?: primary
            val tertiary = getHex("tertiary")?.toColorOrNull() ?: primary
            val neutral = getHex("neutral")?.toColorOrNull() ?: primary

            ThemeSeedPalette(primary, secondary, tertiary, neutral)
        }.getOrNull()
    }

    private fun Color.toHexArgbString(): String = String.format("#%08X", this.toArgb())

    private fun String.toColorOrNull(): Color? {
        val normalized = trim()
        if (normalized.isEmpty()) return null
        return runCatching {
            val withHash = if (normalized.startsWith("#")) normalized else "#$normalized"
            Color(withHash.toColorInt())
        }.getOrNull()
    }
    object ThemePalettes {
        fun generateRandomPalette(): ThemeSeedPalette {
            val random = java.util.Random()
            val primaryHue = random.nextFloat() * 360f
            val primarySaturation = 0.5f + random.nextFloat() * 0.4f
            val primaryLightness = 0.4f + random.nextFloat() * 0.25f

            val primary = hctToColor(primaryHue, primarySaturation, primaryLightness)
            val secondaryHue = (primaryHue + 30f + random.nextFloat() * 60f) % 360f
            val secondary = hctToColor(secondaryHue, primarySaturation * 0.9f, primaryLightness * 1.1f)
            val tertiaryHue = (primaryHue - 30f - random.nextFloat() * 60f + 360f) % 360f
            val tertiary = hctToColor(tertiaryHue, primarySaturation * 0.8f, primaryLightness * 0.95f)
            val neutralHue = (primaryHue + random.nextFloat() * 20f - 10f) % 360f
            val neutral = hctToColor(neutralHue, 0.1f, primaryLightness * 0.8f)

            return ThemeSeedPalette(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                neutral = neutral
            )
        }

        private fun hctToColor(hue: Float, saturation: Float, lightness: Float): Color {
            val hsv = floatArrayOf(hue, saturation, lightness)
            val argb = android.graphics.Color.HSVToColor(hsv)
            return Color(argb)
        }
    }

}
