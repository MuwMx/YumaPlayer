// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.search

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.PixelCornerShape

private const val PillMorphRadiusBuckets = 16
private val PillMorphMaxRadius = 24.dp
private val PillMorphSlideDistance = 18.dp

private val PillMorphRoundedShapes: Array<Shape> =
    Array(PillMorphRadiusBuckets + 1) { bucket ->
        val radius = PillMorphMaxRadius * (bucket.toFloat() / PillMorphRadiusBuckets)
        RoundedCornerShape(radius)
    }

internal val SearchMorphSpring: SpringSpec<Float> =
    spring(
        dampingRatio = 0.88f,
        stiffness = 300f,
        visibilityThreshold = 0.0005f,
    )

@Stable
internal class RevealSeenState {
    companion object {
        const val BurstWindowMs = 120L
        const val BurstStepMs = 60
        const val BurstMaxSteps = 6
    }

    private val seenKeys = HashSet<String>()
    private var lastBurstAtMs = Long.MIN_VALUE
    private var burstStep = 0

    fun hasSeen(key: String): Boolean = key in seenKeys

    fun markSeen(key: String) {
        seenKeys.add(key)
    }

    fun nextBurstDelay(): Int {
        val now = SystemClock.uptimeMillis()
        if (burstStep == 0 || now - lastBurstAtMs > BurstWindowMs) {
            burstStep = 0
        }
        val step = burstStep.coerceAtMost(BurstMaxSteps)
        if (burstStep < BurstMaxSteps) {
            burstStep++
        }
        lastBurstAtMs = now
        return step * BurstStepMs
    }

    fun reset() {
        seenKeys.clear()
        lastBurstAtMs = Long.MIN_VALUE
        burstStep = 0
    }
}

@Composable
internal fun rememberRevealSeenState(vararg keys: Any?): RevealSeenState =
    remember(*keys) { RevealSeenState() }

@Composable
internal fun Modifier.yumaPillMorphIn(
    key: String,
    seenState: RevealSeenState,
    cascade: Boolean = true,
    delayMillis: Int = 0,
): Modifier {
    val animationsDisabled = LocalAnimationsDisabled.current
    if (animationsDisabled) {
        SideEffect { seenState.markSeen(key) }
        return this
    }

    val alreadySeen = remember(key, seenState) { seenState.hasSeen(key) }
    if (alreadySeen) {
        return this
    }

    val progress = remember(key, seenState) { Animatable(0f) }
    LaunchedEffect(key, seenState) {
        seenState.markSeen(key)
        val staggerDelay = delayMillis + if (cascade) seenState.nextBurstDelay() else 0
        if (staggerDelay > 0) {
            delay(staggerDelay.toLong())
        }
        progress.animateTo(1f, SearchMorphSpring)
    }

    val density = LocalDensity.current
    val pixelCorners = LocalYumaDesignTokens.current.pixelCornersEnabled
    val slidePx = remember(density) { with(density) { PillMorphSlideDistance.toPx() } }
    val shapes =
        remember(density, pixelCorners) {
            if (pixelCorners) {
                Array<Shape>(PillMorphRadiusBuckets + 1) { bucket ->
                    val radius = PillMorphMaxRadius * (bucket.toFloat() / PillMorphRadiusBuckets)
                    PixelCornerShape(corner = radius, step = 3.dp, density = density)
                }
            } else {
                PillMorphRoundedShapes
            }
        }

    return this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        alpha = (p * 1.35f).coerceIn(0f, 1f)
        scaleX = 0.91f + 0.09f * p
        scaleY = 0.85f + 0.15f * p
        translationY = -(1f - p) * slidePx
        transformOrigin = TransformOrigin(0.5f, 0f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        if (p < 0.98f) {
            val bucket = ((1f - p) * PillMorphRadiusBuckets).roundToInt().coerceIn(0, PillMorphRadiusBuckets)
            shape = shapes[bucket]
            clip = true
        } else {
            clip = false
        }
    }
}
