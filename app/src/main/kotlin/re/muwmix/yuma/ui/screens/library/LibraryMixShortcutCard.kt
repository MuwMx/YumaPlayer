/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.component.YumaRollingText
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun ShortcutCard(
    title: String,
    count: Int,
    iconRes: Int,
    containerColor: Color,
    iconColor: Color,
    modifier: Modifier = Modifier,
    transformKey: String? = null,
    onClick: () -> Unit,
) {
    val isDark =
        MaterialTheme.colorScheme.surface.let {
            ColorUtils.calculateLuminance(it.toArgb()) < 0.5
        }

    val tokens = LocalYumaDesignTokens.current
    val tileRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val tileShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = tileRadius)
    val iconRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibrarySmallRadius.value / 16f)).coerceAtMost(32f)
    val iconShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = iconRadius)
    val effectScale = if (tokens.bgEffectAlpha != 0.12f) (tokens.bgEffectAlpha / 0.12f).coerceIn(0f, 1.5f) else 1f
    val iconBgColor =
        remember(containerColor, iconColor, isDark, effectScale) {
            val base = if (isDark) 0.16f else 0.10f
            iconColor.copy(alpha = (base * effectScale).coerceIn(0f, 0.95f))
        }
    val cardSurfaceOpaque = MaterialTheme.colorScheme.surfaceContainerLow

    Box(
        modifier =
            modifier
                .heightIn(min = 108.dp)
                .containerTransformSource(
                    key = transformKey,
                    cornerRadius = tileRadius.dp,
                )
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onClick,
                )
                .yumaHardShadow(shape = tileShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = tileShape,
                    position = YumaSegmentPosition.Single,
                )
                .clip(tileShape),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = iconColor.copy(alpha = if (isDark) 0.22f else 0.15f),
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 14.dp)
                    .size(72.dp)
                    .graphicsLayer { rotationZ = -12f },
        )

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(34.dp)
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.yumaPixelSurface(
                                        backgroundColor = iconBgColor.compositeOver(cardSurfaceOpaque),
                                        cornerRadiusDp = iconRadius,
                                        tokens = tokens,
                                    )
                                } else {
                                    Modifier
                                        .clip(iconShape)
                                        .background(iconBgColor)
                                },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedDotMatrixCount(
                count = count,
                style =
                    MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                color = iconColor,
            )
        }
    }
}

@Composable
internal fun AnimatedDotMatrixCount(
    count: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animationLevel = LocalAnimationLevel.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val isFullAnimation = !animationsDisabled && animationLevel == AnimationLevel.FULL
    val animatedCount = remember { Animatable(if (isFullAnimation) 0f else count.toFloat()) }

    LaunchedEffect(count, isFullAnimation) {
        if (!isFullAnimation) {
            animatedCount.snapTo(count.toFloat())
        } else {
            animatedCount.animateTo(
                targetValue = count.toFloat(),
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
            )
        }
    }

    YumaRollingText(
        text = animatedCount.value.roundToInt().toString(),
        fontFamily = LocalAccentFontFamily.current,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
