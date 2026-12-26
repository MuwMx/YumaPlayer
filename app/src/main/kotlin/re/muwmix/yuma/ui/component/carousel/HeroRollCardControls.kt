/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.carousel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private const val RollActionPillRadiusDp = 18f
private val RollActionPillHeight = 36.dp
private val RollActionPillHorizontalPadding = 16.dp
private val RollActionPillShadowOffset = 2.dp
private val RollActionIconSize = 20.dp
private val RollActionIconSpacing = 6.dp
private val RollActionGroupSpacing = 10.dp

@Composable
internal fun HeroRollActionPills(
    rolling: Boolean,
    resultId: String?,
    isResultPlaying: Boolean,
    animationsDisabled: Boolean,
    onRoll: () -> Unit,
    onPlayResult: (String) -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val actionPillShape = rememberYumaCardShape(tokens, radiusOverrideDp = RollActionPillRadiusDp)
    val primaryButtonContentColor = if (tokens.pixelCornersEnabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        HeroCarouselTokens.ArtOverlayButtonContent
    }
    val secondaryButtonContentColor = if (tokens.pixelCornersEnabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        HeroCarouselTokens.ArtOverlayTextPrimary
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(RollActionPillHeight)
                .yumaClickable(
                    enabled = !rolling,
                    onClick = {
                        if (resultId != null && !isResultPlaying) {
                            onPlayResult(resultId)
                        } else {
                            onRoll()
                        }
                    },
                )
                .yumaHardShadow(
                    shape = actionPillShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = RollActionPillShadowOffset,
                    offsetY = RollActionPillShadowOffset,
                )
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = RollActionPillRadiusDp,
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(actionPillShape)
                            .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                            .background(HeroCarouselTokens.ArtOverlayButtonSurface)
                    },
                )
                .padding(horizontal = RollActionPillHorizontalPadding),
        ) {
            if (rolling || resultId == null || isResultPlaying) {
                HeroRollDie(spinning = rolling && !animationsDisabled, animationsDisabled = animationsDisabled)
                Spacer(modifier = Modifier.width(RollActionIconSpacing))
            } else {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = primaryButtonContentColor,
                    modifier = Modifier.size(RollActionIconSize),
                )
                Spacer(modifier = Modifier.width(RollActionIconSpacing))
            }

            Text(
                text = when {
                    rolling -> stringResource(R.string.quick_picks_hero_rolling)
                    resultId != null && !isResultPlaying -> stringResource(R.string.play)
                    resultId != null && isResultPlaying -> stringResource(R.string.quick_picks_hero_roll_again)
                    else -> stringResource(R.string.quick_picks_hero_roll_action)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = primaryButtonContentColor,
            )
        }

        if (resultId != null && !rolling && !isResultPlaying) {
            Spacer(modifier = Modifier.width(RollActionGroupSpacing))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(RollActionPillHeight)
                    .yumaClickable(onClick = onRoll)
                    .yumaHardShadow(
                        shape = actionPillShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = RollActionPillShadowOffset,
                        offsetY = RollActionPillShadowOffset,
                    )
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                    alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                ),
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = RollActionPillRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(actionPillShape)
                                .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                                .background(HeroCarouselTokens.ArtOverlayButtonSecondarySurface)
                        },
                    )
                    .padding(horizontal = RollActionPillHorizontalPadding),
            ) {
                HeroRollDie(spinning = false, animationsDisabled = animationsDisabled)
                Spacer(modifier = Modifier.width(RollActionIconSpacing))
                Text(
                    text = stringResource(R.string.quick_picks_hero_roll_again),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = secondaryButtonContentColor,
                )
            }
        }
    }
}
