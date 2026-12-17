// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaGlassCard

@Composable
internal fun SpotlightTutorialOverlay(
    targetBounds: Rect?,
    title: String,
    description: String,
    onTargetClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp? = null,
    skipLabel: String? = null,
    onSkip: (() -> Unit)? = null,
) {
    val bounds = targetBounds ?: return

    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val currentOnTargetClick by rememberUpdatedState(onTargetClick)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val fadeAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fadeAlpha.animateTo(1f, tween(260))
    }

    val pulseTransition = rememberInfiniteTransition(label = "SpotlightPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "SpotlightPulseValue",
    )

    val highlightPaddingPx = with(density) { (if (cornerRadius != null) 6.dp else 12.dp).toPx() }
    val paddedBounds = Rect(
        offset = Offset(bounds.left - highlightPaddingPx, bounds.top - highlightPaddingPx),
        size = Size(
            width = bounds.width + highlightPaddingPx * 2f,
            height = bounds.height + highlightPaddingPx * 2f,
        ),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeAlpha.value }
            .pointerInput(bounds) {
                detectTapGestures { offset ->
                    if (paddedBounds.contains(offset)) {
                        currentOnTargetClick()
                    } else {
                        currentOnDismiss()
                    }
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))

            val cutoutCornerRadiusPx = if (cornerRadius != null) {
                with(density) { (cornerRadius + 6.dp).toPx() }
            } else {
                minOf(paddedBounds.width, paddedBounds.height) / 2f
            }
            val corner = CornerRadius(cutoutCornerRadiusPx, cutoutCornerRadiusPx)

            drawRoundRect(
                color = Color.Transparent,
                topLeft = paddedBounds.topLeft,
                size = paddedBounds.size,
                cornerRadius = corner,
                style = Fill,
                blendMode = BlendMode.Clear,
            )

            val glowInsetPx = 5.dp.toPx()
            drawRoundRect(
                color = primary.copy(alpha = 0.28f),
                topLeft = Offset(paddedBounds.left - glowInsetPx, paddedBounds.top - glowInsetPx),
                size = Size(
                    width = paddedBounds.width + glowInsetPx * 2f,
                    height = paddedBounds.height + glowInsetPx * 2f,
                ),
                cornerRadius = CornerRadius(cutoutCornerRadiusPx + glowInsetPx, cutoutCornerRadiusPx + glowInsetPx),
                style = Stroke(width = 6.dp.toPx()),
            )
            drawRoundRect(
                color = primary.copy(alpha = 0.75f),
                topLeft = paddedBounds.topLeft,
                size = paddedBounds.size,
                cornerRadius = corner,
                style = Stroke(width = 2.dp.toPx()),
            )

            val expandPx = pulse * 14.dp.toPx()
            drawRoundRect(
                color = primary.copy(alpha = (1f - pulse) * 0.65f),
                topLeft = Offset(paddedBounds.left - expandPx, paddedBounds.top - expandPx),
                size = Size(
                    width = paddedBounds.width + expandPx * 2f,
                    height = paddedBounds.height + expandPx * 2f,
                ),
                cornerRadius = CornerRadius(cutoutCornerRadiusPx + expandPx, cutoutCornerRadiusPx + expandPx),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        val targetTopDp = with(density) { bounds.top.toDp() }
        val targetBottomDp = with(density) { bounds.bottom.toDp() }
        val spaceBelow = maxHeight - targetBottomDp
        val spaceAbove = targetTopDp
        val placeBelow = spaceBelow >= spaceAbove

        val cardShape = remember { RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge) }
        val colors = LocalYumaColors.current

        Column(
            modifier = Modifier
                .align(if (placeBelow) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .then(
                    if (placeBelow) {
                        Modifier.padding(top = targetBottomDp + 20.dp)
                    } else {
                        Modifier.padding(bottom = maxHeight - targetTopDp + 20.dp)
                    }
                )
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .yumaGlassCard(
                    shape = cardShape,
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = colors.glassBorder,
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(cardShape)
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onSkip != null && !skipLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(text = skipLabel)
                }
            }
        }
    }
}
