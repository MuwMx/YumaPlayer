/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.header

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class AvatarBackdropConfig(
    val height: Dp = 260.dp,
    val renderScale: Float = 0.33f,
    val loopDurationMs: Float = 45000f,
    val loopDistance: Float = 4.0f,
    val frameIntervalMs: Long = 33L,
    val glowCenterX: Float = 0.50f,
    val glowCenterY: Float = 0.22f,
    val glowWidth: Float = 0.90f,
    val glowHeight: Float = 1.10f,
    val glowFalloff: Float = 1.45f,
    val opacity: Float = 0.65f,
    val fadeStart: Float = 0.35f,
    val fadeEnd: Float = 0.85f,
    val noiseScale: Float = 0.90f,
    val noiseDetail: Float = 1.20f,
    val noiseWarp: Float = 2.20f,
    val warpAmount: Float = 0.14f,
    val avatarSampleScale: Float = 0.85f,
    val fallbackStops: Int = 6,
    val fallbackFalloff: Float = 2.6f,
    val fallbackCenterYRatio: Float = 0.28f,
    val fallbackRadiusRatio: Float = 0.65f,
    val fallbackMaxAlpha: Float = 0.62f,
) {
    companion object {
        val Default = AvatarBackdropConfig()
    }
}