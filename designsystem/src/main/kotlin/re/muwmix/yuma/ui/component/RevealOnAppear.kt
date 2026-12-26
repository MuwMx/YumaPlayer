// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalDisableAnimations

private val RevealEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val RevealTranslationOffset = 20.dp
private const val REVEAL_DURATION_MS = 520
private const val REVEAL_COMPLETE_THRESHOLD = 1f

@Stable
class RevealSeenState {
    private val seenKeys = mutableSetOf<Any>()
    var isFirstPass: Boolean = true
        private set

    fun hasSeen(key: Any): Boolean = key in seenKeys

    fun markSeen(key: Any) {
        seenKeys.add(key)
    }

    fun completeFirstPass() {
        isFirstPass = false
    }
}

@Composable
fun rememberRevealSeenState(
    autoCompleteFirstPass: Boolean = true,
): RevealSeenState {
    val state = remember { RevealSeenState() }
    if (autoCompleteFirstPass) {
        LaunchedEffect(state) {
            state.completeFirstPass()
        }
    }
    return state
}

@Composable
fun Modifier.revealOnAppear(
    key: Any,
    seenState: RevealSeenState,
    enabled: Boolean = true,
    delayMillis: Int = 0,
): Modifier {
    val disableAnimations = LocalDisableAnimations.current
    val shouldAnimate = remember(key, seenState, enabled, disableAnimations) {
        if (disableAnimations || !enabled || seenState.hasSeen(key)) {
            false
        } else if (seenState.isFirstPass) {
            seenState.markSeen(key)
            false
        } else {
            true
        }
    }
    if (!shouldAnimate) {
        return this
    }

    val progress = remember(key) { Animatable(0f) }
    val isSettled by remember(key) { derivedStateOf { progress.value >= REVEAL_COMPLETE_THRESHOLD } }
    LaunchedEffect(key) {
        seenState.markSeen(key)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = REVEAL_DURATION_MS,
                delayMillis = delayMillis,
                easing = RevealEasing,
            ),
        )
    }

    if (isSettled) {
        return this
    }

    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * RevealTranslationOffset.toPx()
        compositingStrategy = if (p >= REVEAL_COMPLETE_THRESHOLD) {
            CompositingStrategy.Auto
        } else {
            CompositingStrategy.ModulateAlpha
        }
    }
}
