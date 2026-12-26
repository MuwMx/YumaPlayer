/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.carousel

import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.utils.resize

private val HeroSeedCoverSize = 18.dp
private val HeroSeedSpacing = 6.dp
private const val HeroSeedCornerBaseDp = 4f
private const val HeroLabelPrefixAlpha = 0.78f
private val HeroActionPillHeight = 36.dp
private val HeroActionPillHorizontalPadding = 16.dp
private val HeroActionPillShadowOffset = 2.dp
private val HeroActionLeadingIconSize = 20.dp
private val HeroActionTrailingIconSize = 16.dp
private val HeroActionIconSpacing = 6.dp
private const val HeroActionPillBaseRadiusDp = 18f
private const val HeroTopBlurMidStop = 0.35f
private const val HeroBottomBlurMidStop = 0.55f
private const val HeroBlurMidAlpha = 0.85f

@Composable
internal fun HeroCardLabelRow(
    labelText: String,
    labelPrefix: String?,
    seedCoverUrl: String?,
    isRoundSeed: Boolean,
    artistShape: Shape,
    seedCoverShape: Shape,
    shapeScale: Float,
) {
    val context = LocalContext.current
    val tokens = LocalYumaDesignTokens.current
    if (!seedCoverUrl.isNullOrBlank() || !labelPrefix.isNullOrBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!labelPrefix.isNullOrBlank()) {
                Text(
                    text = labelPrefix,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = HeroLabelPrefixAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(HeroSeedSpacing))
            }
            if (!seedCoverUrl.isNullOrBlank()) {
                val seedSizePx = with(LocalDensity.current) { HeroSeedCoverSize.roundToPx().coerceAtLeast(1) }
                val seedRequest = remember(seedCoverUrl, seedSizePx, context) {
                    ImageRequest.Builder(context)
                        .data(seedCoverUrl.resize(seedSizePx, seedSizePx))
                        .size(seedSizePx, seedSizePx)
                        .scale(Scale.FILL)
                        .build()
                }
                val resolvedSeedShape = if (isRoundSeed) artistShape else seedCoverShape
                AsyncImage(
                    model = seedRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(HeroSeedCoverSize)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelClippedCover(
                                    cornerRadiusDp = if (isRoundSeed) tokens.artistCornerRadiusDp else HeroSeedCornerBaseDp * shapeScale,
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(resolvedSeedShape)
                                    .yumaCoverBorder(shape = resolvedSeedShape, tokens = tokens)
                            },
                        ),
                )
                Spacer(modifier = Modifier.width(HeroSeedSpacing))
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (!labelPrefix.isNullOrBlank()) Color.White else HeroCarouselTokens.ArtOverlayTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    } else {
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = HeroCarouselTokens.ArtOverlayTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun HeroActionPill(
    label: String,
    leadingIconRes: Int?,
    trailingIconRes: Int?,
    actionPillShape: Shape,
    shapeScale: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val actionContentColor = if (tokens.pixelCornersEnabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        HeroCarouselTokens.ArtOverlayButtonContent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(HeroActionPillHeight)
            .yumaCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .yumaHardShadow(
                shape = actionPillShape,
                enabled = tokens.hardShadowEnabled,
                offsetX = HeroActionPillShadowOffset,
                offsetY = HeroActionPillShadowOffset,
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = HeroActionPillBaseRadiusDp * shapeScale,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(actionPillShape)
                        .background(HeroCarouselTokens.ArtOverlayButtonSurface)
                        .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                },
            )
            .padding(horizontal = HeroActionPillHorizontalPadding),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = actionContentColor,
                modifier = Modifier.size(HeroActionLeadingIconSize),
            )
            Spacer(modifier = Modifier.width(HeroActionIconSpacing))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = actionContentColor,
        )
        if (trailingIconRes != null) {
            Spacer(modifier = Modifier.width(HeroActionIconSpacing))
            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = null,
                tint = actionContentColor,
                modifier = Modifier.size(HeroActionTrailingIconSize),
            )
        }
    }
}

@Composable
internal fun BoxScope.HeroBlurBand(
    mediaLayer: GraphicsLayer,
    atTop: Boolean,
    heightFraction: Float,
    radius: Float,
) {
    val effectiveRadius = HeroBlurEffectCache.effectiveRadius(radius)
    if (effectiveRadius <= 0f) return

    val mask = remember(atTop) {
        if (atTop) {
            Brush.verticalGradient(
                0f to Color.Black,
                HeroTopBlurMidStop to Color.Black.copy(alpha = HeroBlurMidAlpha),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to Color.Transparent,
                HeroBottomBlurMidStop to Color.Black.copy(alpha = HeroBlurMidAlpha),
                1f to Color.Black,
            )
        }
    }

    HeroDownscaledBlur(
        radius = { effectiveRadius },
        tileMode = Shader.TileMode.CLAMP,
        mask = mask,
        modifier = Modifier
            .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
            .fillMaxWidth()
            .fillMaxHeight(heightFraction),
    ) { fullSize ->
        val dy = if (atTop) 0f else fullSize.height - mediaLayer.size.height.toFloat()
        translate(top = dy) { drawLayer(mediaLayer) }
    }
}

@Composable
internal fun BoxScope.HeroScrims() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val topEnd = HeroCarouselTokens.ScrimTopEnd
                val bottomStart = HeroCarouselTokens.ScrimBottomStart
                val bottomEnd = HeroCarouselTokens.ScrimBottomEnd
                val scrim = Brush.verticalGradient(
                    0f to heroScrimBlack(HeroCarouselTokens.ScrimTopStartAlpha),
                    HeroCarouselTokens.ScrimTopMidRatio * topEnd to heroScrimBlack(HeroCarouselTokens.ScrimTopMidAlpha),
                    topEnd to heroScrimBlack(0f),
                    bottomStart to heroScrimBlack(0f),
                    bottomStart + HeroCarouselTokens.ScrimBottomMidRatio * (bottomEnd - bottomStart) to heroScrimBlack(HeroCarouselTokens.ScrimBottomMidAlpha),
                    bottomEnd to heroScrimBlack(HeroCarouselTokens.ScrimBottomEndAlpha),
                    1f to heroScrimBlack(HeroCarouselTokens.ScrimBottomEndAlpha),
                    startY = 0f,
                    endY = size.height,
                )
                onDrawBehind { drawRect(scrim) }
            },
    )
}

private fun heroScrimBlack(gradient: Float): Color =
    Color.Black.copy(alpha = 1f - (1f - HeroCarouselTokens.HeroDim) * (1f - gradient))
