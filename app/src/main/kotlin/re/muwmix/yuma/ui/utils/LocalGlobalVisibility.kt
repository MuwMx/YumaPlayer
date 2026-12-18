/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.utils

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf

val LocalGlobalVisibility = compositionLocalOf { true }
val LocalPlayerIsExpanded = compositionLocalOf { false }
val LocalAppContentObscured = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }
val LocalPlayerBackdropAlpha = staticCompositionLocalOf<() -> Float> { { 1f } }

internal fun homeBackdropFadeAlpha(playerProgress: Float): Float {
    val clamped = playerProgress.coerceIn(0f, 1f)
    return if (clamped > 0.9f) ((1f - clamped) / 0.1f).coerceIn(0f, 1f) else 1f
}
