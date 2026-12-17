/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaGlassCard

enum class FullPlayerTutorialStep { NONE, LYRICS_SWIPE, QUEUE_SWIPE, MORE_BUTTON }

@Composable
fun SwipeGestureTutorialOverlay(
    isLeftSide: Boolean,
    title: String,
    description: String,
    skipLabel: String,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val colors = LocalYumaColors.current
    val cardShape = remember { RoundedCornerShape(20.dp) }

    val fadeAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fadeAlpha.animateTo(1f, tween(260))
    }

    val swipeTransition = rememberInfiniteTransition(label = "SwipeGesture")
    val progress by swipeTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "SwipeGestureProgress",
    )

    val moveProgress = when {
        progress < 0.15f -> 0f
        progress < 0.72f -> EaseInOutCubic.transform(((progress - 0.15f) / 0.57f).coerceIn(0f, 1f))
        else -> 1f
    }
    val indicatorAlpha = when {
        progress < 0.15f -> (progress / 0.15f).coerceIn(0f, 1f)
        progress < 0.72f -> 1f
        progress < 0.88f -> (1f - (progress - 0.72f) / 0.16f).coerceIn(0f, 1f)
        else -> 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeAlpha.value }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = Color.Black.copy(alpha = 0.62f))

            val x = size.width * if (isLeftSide) 0.25f else 0.75f
            val startY = size.height * 0.72f
            val endY = size.height * 0.36f
            val currentY = startY + (endY - startY) * moveProgress
            val center = Offset(x, currentY)

            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.55f * indicatorAlpha),
                        Color.Transparent,
                    ),
                    startY = currentY,
                    endY = startY,
                ),
                start = center,
                end = Offset(x, startY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            val radiusPx = 16.dp.toPx()
            drawCircle(
                color = primary.copy(alpha = 0.24f * indicatorAlpha),
                radius = 24.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = primary.copy(alpha = 0.78f * indicatorAlpha),
                radius = radiusPx,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * indicatorAlpha),
                radius = radiusPx,
                center = center,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp, start = 24.dp, end = 24.dp)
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
            if (skipLabel.isNotBlank()) {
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
