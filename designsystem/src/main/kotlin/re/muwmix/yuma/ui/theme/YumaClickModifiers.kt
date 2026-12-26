/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.modifier.modifierLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.settings.SettingsAnimations

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.yumaClickable(
    enabled: Boolean = true,
    pressedScale: Float = SettingsAnimations.PressScale,
    onLongClick: (() -> Unit)? = null,
    immediatePress: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentEnabled by rememberUpdatedState(enabled)
    val hapticOnClick = remember(haptics) {
        {
            if (currentEnabled) {
                haptics.click()
                currentOnClick()
            }
        }
    }
    val resolvedOnLongClick = remember {
        {
            if (currentEnabled) {
                currentOnLongClick?.invoke()
            }
        }
    }

    if (disableAnimations) {
        return if (onLongClick != null) {
            this.combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                hapticFeedbackEnabled = false,
                onClick = hapticOnClick,
                onLongClick = resolvedOnLongClick,
            )
        } else {
            this.clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = hapticOnClick
            )
        }
    }

    val scaled = this.yumaPressScale(
        interactionSource = interactionSource,
        pressedScale = pressedScale,
        immediatePress = immediatePress,
        enabled = enabled,
    )

    return if (onLongClick != null) {
        scaled.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            hapticFeedbackEnabled = false,
            onClick = hapticOnClick,
            onLongClick = resolvedOnLongClick,
        )
    } else {
        scaled.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = hapticOnClick
        )
    }
}

@Composable
fun Modifier.yumaToggleable(
    value: Boolean,
    enabled: Boolean = true,
    role: Role? = Role.Switch,
    pressedScale: Float = SettingsAnimations.PressScale,
    immediatePress: Boolean = true,
    onValueChange: (Boolean) -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val hapticOnValueChange = remember(haptics) {
        { next: Boolean ->
            if (currentEnabled) {
                if (next) haptics.toggleOn() else haptics.toggleOff()
                currentOnValueChange(next)
            }
        }
    }

    val scaled = if (disableAnimations || !enabled) {
        this
    } else {
        this.yumaPressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            immediatePress = immediatePress,
        )
    }

    return scaled.toggleable(
        value = value,
        enabled = enabled,
        role = role,
        interactionSource = interactionSource,
        indication = null,
        onValueChange = hapticOnValueChange,
    )
}

@Composable
private fun Modifier.yumaPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float,
    immediatePress: Boolean,
    enabled: Boolean = true,
): Modifier {
    var isImmediatePressed by remember { mutableStateOf(false) }
    val interactionPressed by interactionSource.collectIsPressedAsState()
    val isPressed = enabled && if (immediatePress) isImmediatePressed else interactionPressed
    val hardShadowEnabled = LocalYumaDesignTokens.current.hardShadowEnabled

    val pressModifier = if (immediatePress) {
        this.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                isImmediatePressed = true
                try {
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed || change.isConsumed) {
                            break
                        }
                        if ((change.position - down.position).getDistance() > slop) {
                            break
                        }
                    }
                } finally {
                    isImmediatePressed = false
                }
            }
        }
    } else {
        this
    }

    return if (hardShadowEnabled) {
        val density = LocalDensity.current
        val pressProgressState = animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = if (isPressed) {
                tween(durationMillis = 50, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaClickShift",
        )
        val maxShiftPx = with(density) { 2.dp.toPx() }
        val pressOffsetProvider: () -> Offset = remember(pressProgressState, maxShiftPx) {
            {
                val shift = (maxShiftPx * pressProgressState.value).roundToInt().toFloat()
                Offset(shift, shift)
            }
        }
        pressModifier
            .graphicsLayer {
                val offset = pressOffsetProvider()
                scaleX = 1f
                scaleY = 1f
                translationX = offset.x.roundToInt().toFloat()
                translationY = offset.y.roundToInt().toFloat()
            }
            .modifierLocalProvider(ModifierLocalYumaPressOffset) { pressOffsetProvider }
    } else {
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) pressedScale else 1f,
            animationSpec = if (isPressed) {
                tween(durationMillis = 60, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaClickScale",
        )
        pressModifier.graphicsLayer {
            val scale = scaleState.value
            scaleX = scale
            scaleY = scale
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.yumaCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = SettingsAnimations.PressScale,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current

    val hapticOnClick = remember(onClick, haptics) {
        {
            haptics.click()
            onClick()
        }
    }

    val hapticOnLongClick = remember(onLongClick, haptics) {
        onLongClick?.let {
            {
                haptics.longPress()
                it()
            }
        }
    }

    if (disableAnimations || !enabled) {
        return this.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onLongClick = if (onLongClick != null) hapticOnLongClick else null,
            onDoubleClick = onDoubleClick,
            onClick = hapticOnClick
        )
    }

    val isPressedState = interactionSource.collectIsPressedAsState()
    val hardShadowEnabled = LocalYumaDesignTokens.current.hardShadowEnabled
    val feedbackModifier = if (hardShadowEnabled) {
        val density = LocalDensity.current
        val pressProgressState = animateFloatAsState(
            targetValue = if (isPressedState.value) 1f else 0f,
            animationSpec = if (isPressedState.value) {
                tween(durationMillis = 50, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaCombinedClickShift",
        )
        val maxShiftPx = with(density) { 2.dp.toPx() }
        val pressOffsetProvider: () -> Offset = remember(pressProgressState, maxShiftPx) {
            {
                val shift = (maxShiftPx * pressProgressState.value).roundToInt().toFloat()
                Offset(shift, shift)
            }
        }
        this
            .graphicsLayer {
                val offset = pressOffsetProvider()
                scaleX = 1f
                scaleY = 1f
                translationX = offset.x.roundToInt().toFloat()
                translationY = offset.y.roundToInt().toFloat()
            }
            .modifierLocalProvider(ModifierLocalYumaPressOffset) { pressOffsetProvider }
    } else {
        val scaleState = animateFloatAsState(
            targetValue = if (isPressedState.value) pressedScale else 1f,
            animationSpec = if (isPressedState.value) {
                tween(durationMillis = 60, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaCombinedClickScale",
        )
        this.graphicsLayer {
            val scale = scaleState.value
            scaleX = scale
            scaleY = scale
        }
    }

    return feedbackModifier.combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onLongClick = if (onLongClick != null) hapticOnLongClick else null,
        onDoubleClick = onDoubleClick,
        onClick = hapticOnClick
    )
}
