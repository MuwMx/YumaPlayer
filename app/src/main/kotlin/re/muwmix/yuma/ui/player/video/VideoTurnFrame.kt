/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalBlurDisabled
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal fun sin01(t: Float): Float = sin(Math.PI.toFloat() * t.coerceIn(0f, 1f))

internal fun smooth(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

internal fun turnFit(w: Float, h: Float, restAngle: Float, angle: Float): Float {
    if (w <= 0f || h <= 0f) return 1f
    val screenW = if (restAngle == 0f) w else h
    val screenH = if (restAngle == 0f) h else w
    val radians = Math.toRadians((restAngle + angle).toDouble())
    val c = abs(cos(radians)).toFloat()
    val s = abs(sin(radians)).toFloat()
    val extentW = w * c + h * s
    val extentH = w * s + h * c
    return minOf(screenW / extentW, screenH / extentH, 1f)
}

fun Modifier.quarterTurn(enabled: Boolean): Modifier = layout { measurable, constraints ->
    if (!enabled || !constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val placeable = measurable.measure(Constraints.fixed(h, w))
        layout(w, h) {
            placeable.placeWithLayer((w - h) / 2, (h - w) / 2) { rotationZ = 90f }
        }
    }
}

@Composable
internal fun VideoTurnFrame(
    turned: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val blurDisabled = LocalBlurDisabled.current
    val animationsDisabled = LocalAnimationsDisabled.current
    var shown by remember { mutableStateOf(turned) }
    val turn = remember { Animatable(if (turned) 0f else 1f) }
    var arriving by remember { mutableStateOf(turned) }

    LaunchedEffect(turned, animationsDisabled) {
        if (animationsDisabled) {
            arriving = false
            shown = turned
            turn.snapTo(1f)
            return@LaunchedEffect
        }
        if (turned != shown) {
            arriving = false
            shown = turned
            if (!turned) {
                turn.snapTo(1f)
                return@LaunchedEffect
            }
            turn.snapTo(0f)
        } else if (turn.value < 1f) {
            repeat(2) { withFrameNanos { } }
        } else {
            return@LaunchedEffect
        }
        turn.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 150f))
        arriving = false
    }

    Box(
        modifier = modifier
            .quarterTurn(shown)
            .graphicsLayer {
                val t = turn.value
                if (t == 1f) return@graphicsLayer
                val angle = (if (shown) -90f else 90f) * (1f - t)
                rotationZ = angle
                val scale = turnFit(size.width, size.height, if (shown) 90f else 0f, angle) * (1f - 0.04f * sin01(t))
                scaleX = scale
                scaleY = scale
                cameraDistance = 14f * density
                rotationX = 9f * sin01(t)
                alpha = if (arriving) smooth(t / 0.45f) else 1f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !blurDisabled) {
                    val blur = 14.dp.toPx() * sin01(t)
                    renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Clamp) else null
                }
            },
    ) {
        content()
    }
}

@Composable
internal fun TurnedFlingFix(active: Boolean = true) {
    // Kept as a lifecycle hook for sideways gesture containers.
    if (!active) return
}

@Composable
internal fun isLandscapeWindow(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > configuration.screenHeightDp
}

@Composable
internal fun HoldOrientation(orientation: Int, active: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity, orientation, active) {
        if (!active) return@DisposableEffect onDispose {}
        val previous = activity.requestedOrientation
        if (previous != orientation) {
            activity.requestedOrientation = orientation
        }
        onDispose {
            if (activity.requestedOrientation == orientation) {
                activity.requestedOrientation = previous
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
