/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.utils

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf

val LocalGlobalVisibility = compositionLocalOf { true }
val LocalPlayerIsExpanded = compositionLocalOf { false }
val LocalAppContentObscured = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }
