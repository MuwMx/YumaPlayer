// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

@Immutable
@Serializable
data class YumaDesignTokens(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    // Spacing & density
    val cardSpacingDp: Float = 12f,
    val cardPaddingDp: Float = 12f,
    val sectionSpacingDp: Float = 16f,
    // Geometry
    val cornerRadiusDp: Float = 16f,
    val artistCornerRadiusDp: Float = ARTIST_CIRCLE_THRESHOLD_DP,
    val borderWidthDp: Float = 1f,
    // Pixel mode & shadow
    val pixelCornersEnabled: Boolean = false,
    val pixelStepDp: Float = 3f,
    val hardShadowEnabled: Boolean = false,
    // Surface & effects
    val surfaceBorderAlpha: Float = 0.22f,
    val bgEffectAlpha: Float = 0.12f,
    // Accent & font
    val customAccentHex: String? = null,
    val dotMatrixAccentsEnabled: Boolean = true,
    val fontId: String? = null,
) {
    fun sanitized(): YumaDesignTokens = copy(
        schemaVersion = CURRENT_SCHEMA_VERSION,
        cardSpacingDp = sanitizeRange(cardSpacingDp, 0f, 24f, 12f),
        cardPaddingDp = sanitizeRange(cardPaddingDp, 4f, 28f, 12f),
        sectionSpacingDp = sanitizeRange(sectionSpacingDp, 4f, 32f, 16f),
        cornerRadiusDp = sanitizeRange(cornerRadiusDp, 0f, 32f, 16f),
        artistCornerRadiusDp = sanitizeRange(artistCornerRadiusDp, 0f, ARTIST_CIRCLE_THRESHOLD_DP, ARTIST_CIRCLE_THRESHOLD_DP),
        borderWidthDp = sanitizeRange(borderWidthDp, 0f, 4f, 1f),
        pixelStepDp = snapPixelStep(pixelStepDp),
        surfaceBorderAlpha = sanitizeRange(surfaceBorderAlpha, 0f, 1f, 0.22f),
        bgEffectAlpha = sanitizeRange(bgEffectAlpha, 0f, 0.25f, 0.12f),
        customAccentHex = YumaDesignTokensCodec.normalizeHexOrNull(customAccentHex),
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val ARTIST_CIRCLE_THRESHOLD_DP = 64f
        val ALLOWED_PIXEL_STEPS = listOf(2f, 3f, 4f)

        private fun sanitizeRange(value: Float, min: Float, max: Float, fallback: Float): Float =
            if (value.isFinite()) value.coerceIn(min, max) else fallback

        private fun snapPixelStep(value: Float): Float {
            if (!value.isFinite()) return 3f
            return ALLOWED_PIXEL_STEPS.minByOrNull { abs(it - value) } ?: 3f
        }
    }
}

enum class YumaDesignPreset(
    val id: String,
    val tokens: YumaDesignTokens,
) {
    DEFAULT(
        id = "default",
        tokens = YumaDesignTokens(),
    ),
    STRICT_MONOCHROME(
        id = "strict_monochrome",
        tokens = YumaDesignTokens(
            cardSpacingDp = 4f,
            cardPaddingDp = 12f,
            sectionSpacingDp = 14f,
            cornerRadiusDp = 8f,
            artistCornerRadiusDp = 12f,
            borderWidthDp = 1f,
            pixelCornersEnabled = false,
            pixelStepDp = 3f,
            hardShadowEnabled = false,
            surfaceBorderAlpha = 0.35f,
            bgEffectAlpha = 0f,
            customAccentHex = "E0E0E0",
            dotMatrixAccentsEnabled = false,
            fontId = "system",
        ),
    ),
    PASTEL_PIXEL(
        id = "pastel_pixel",
        tokens = YumaDesignTokens(
            cardSpacingDp = 10f,
            cardPaddingDp = 12f,
            sectionSpacingDp = 16f,
            cornerRadiusDp = 12f,
            artistCornerRadiusDp = 12f,
            borderWidthDp = 1.5f,
            pixelCornersEnabled = true,
            pixelStepDp = 3f,
            hardShadowEnabled = true,
            surfaceBorderAlpha = 0.45f,
            bgEffectAlpha = 0.08f,
            customAccentHex = "F4B8D4",
            dotMatrixAccentsEnabled = false,
            fontId = "default",
        ),
    ),
}

object YumaDesignTokensCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val STRICT_HEX_REGEX = Regex("^[0-9A-Fa-f]{6}$")

    fun encode(tokens: YumaDesignTokens): String =
        json.encodeToString(tokens.sanitized())

    fun decodeResult(raw: String): Result<YumaDesignTokens> =
        runCatching {
            json.decodeFromString<YumaDesignTokens>(raw).sanitized()
        }

    fun decodeOrDefault(raw: String?): YumaDesignTokens {
        if (raw.isNullOrBlank()) return YumaDesignTokens()
        return decodeResult(raw).getOrDefault(YumaDesignTokens())
    }

    fun normalizeHexOrNull(raw: String?): String? {
        if (raw == null) return null
        val cleaned = raw.trim().removePrefix("#")
        if (!STRICT_HEX_REGEX.matches(cleaned)) return null
        return cleaned.uppercase()
    }

    fun hexToColorOrNull(hex: String?): Color? {
        val normalized = normalizeHexOrNull(hex) ?: return null
        val rgb = normalized.toLongOrNull(16) ?: return null
        return Color(0xFF000000L or rgb)
    }
}

val LocalYumaDesignTokens = staticCompositionLocalOf { YumaDesignTokens() }
