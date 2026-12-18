/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

enum class AnimationLevel {
    FULL,
    REDUCED,
    OFF,
}

enum class SettingsLayout {
    LIST,
    BENTO,
}

val LocalAnimationsDisabled = compositionLocalOf { false }
val LocalAnimationLevel = staticCompositionLocalOf { AnimationLevel.FULL }
val LocalSettingsLayout = staticCompositionLocalOf { SettingsLayout.BENTO }
val LocalMarqueeEnabled = compositionLocalOf { true }
val LocalBlurDisabled = compositionLocalOf { false }
val LocalTransitionBlurEnabled = compositionLocalOf { true }
