// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.recap

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.hypot
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.utils.LocalAppContentObscured

@Composable
internal fun RecapHomeEntryCard(
    summary: RecapHomeEntrySummary,
    avatarUrl: String?,
    onOpen: (cardBounds: Rect, avatarBounds: Rect) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    var avatarBounds by remember { mutableStateOf(Rect.Zero) }
    val shape = RoundedCornerShape(20.dp)
    val animationsDisabled = LocalAnimationsDisabled.current
    val isAppObscured by LocalAppContentObscured.current
    val animateBorder = !animationsDisabled && !isAppObscured
    val animatedAngleState = if (animateBorder) {
        val infiniteTransition = rememberInfiniteTransition(label = "recapEntryBorder")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "recapEntryBorderAngle",
        )
    } else {
        null
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val borderColors = remember(primaryColor, tertiaryColor, outlineColor) {
        listOf(
            primaryColor.copy(alpha = 0.78f),
            tertiaryColor.copy(alpha = 0.45f),
            outlineColor.copy(alpha = 0.22f),
            primaryColor.copy(alpha = 0.78f),
        )
    }
    val imageModel = avatarUrl?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .scrollCurveItem()
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInRoot()
                    cardBounds = bounds
                    RecapTransitionState.updateBounds(bounds, avatarBounds)
                }
                .yumaClickable(onClick = { onOpen(cardBounds, avatarBounds) })
                .clip(shape)
                .drawWithCache {
                    val strokePx = 1.dp.toPx()
                    val outerRadius = 20.dp.toPx()
                    val innerRadius = (outerRadius - strokePx).coerceAtLeast(0f)
                    val borderPath = Path().apply {
                        op(
                            Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = 0f,
                                        top = 0f,
                                        right = size.width,
                                        bottom = size.height,
                                        cornerRadius = CornerRadius(outerRadius),
                                    ),
                                )
                            },
                            Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = strokePx,
                                        top = strokePx,
                                        right = size.width - strokePx,
                                        bottom = size.height - strokePx,
                                        cornerRadius = CornerRadius(innerRadius),
                                    ),
                                )
                            },
                            PathOperation.Difference,
                        )
                    }
                    val centerOffset = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val sweepBrush = Brush.sweepGradient(colors = borderColors, center = centerOffset)
                    val radius = hypot(size.width, size.height) / 2f
                    onDrawWithContent {
                        drawContent()
                        val angle = animatedAngleState?.value ?: 0f
                        clipPath(borderPath) {
                            rotate(degrees = angle, pivot = centerOffset) {
                                drawCircle(
                                    brush = sweepBrush,
                                    radius = radius,
                                    center = centerOffset,
                                )
                            }
                        }
                    }
                },
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            ) {
                val tokens = LocalYumaDesignTokens.current
                val pixelAvatarRadiusDp = (tokens.cornerRadiusDp * 0.7f).coerceAtMost(10f)
                val pixelAvatarShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = pixelAvatarRadiusDp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .onGloballyPositioned { coords ->
                            val bounds = coords.boundsInRoot()
                            avatarBounds = bounds
                            RecapTransitionState.updateBounds(cardBounds, bounds)
                        }
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .yumaCoverBorder(
                                        shape = pixelAvatarShape,
                                        tokens = tokens,
                                        maskColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        cornerRadiusDp = pixelAvatarRadiusDp,
                                    )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            },
                        ),
                ) {
                    if (imageModel != null) {
                        AsyncImage(
                            model = imageModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            error = painterResource(re.muwmix.yuma.designsystem.R.drawable.yuma_chill),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Image(
                            painter = painterResource(re.muwmix.yuma.designsystem.R.drawable.yuma_chill),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rc_home_entry_title, summary.year),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.rc_home_entry_subtitle, formatRecapDuration(summary.totalMs)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.rc_home_entry_dismiss),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun formatRecapDuration(totalMs: Long): String {
    val totalMinutes = (totalMs / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}
