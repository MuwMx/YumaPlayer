/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.heroScrollCoverMotion
import re.muwmix.yuma.ui.screens.home.HomeLayoutConfig
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.utils.resize

@Composable
internal fun rememberHeroImageSizePx(): Pair<Int, Int> {
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val effectiveWidthPx = if (containerWidthPx > 0) containerWidthPx else 1080
    val widthDp = with(density) { effectiveWidthPx.toDp() }
    val heightDp = HomeLayoutConfig.heroCarouselHeight(widthDp)
    return remember(density, effectiveWidthPx, heightDp) {
        val rawHeightPx = with(density) { heightDp.roundToPx() }.coerceAtLeast(1)
        val maxDim = maxOf(effectiveWidthPx, rawHeightPx)
        if (maxDim > 1080) {
            val scale = 1080f / maxDim
            (effectiveWidthPx * scale).toInt().coerceAtLeast(1) to
                (rawHeightPx * scale).toInt().coerceAtLeast(1)
        } else {
            effectiveWidthPx to rawHeightPx
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HeroMediaCard(
    item: HeroItem,
    pageOffset: () -> Float,
    wipeCurve: () -> Float,
    isThisPlaying: Boolean,
    edgeBlur: Boolean,
    blurFactor: Float = 1f,
    onPrimaryClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: HeroCardLabel? = null,
    actionLabel: String? = null,
    actionIconRes: Int? = null,
    trailingIconRes: Int? = null,
) {
    val context = LocalContext.current
    val tokens = LocalYumaDesignTokens.current
    val shapeScale = tokens.cornerRadiusDp / 16f
    val artistShape = rememberYumaArtistShape(tokens)
    val seedCoverShape = rememberYumaCardShape(tokens, radiusOverrideDp = 4f * shapeScale)
    val actionPillShape = rememberYumaCardShape(tokens, radiusOverrideDp = 18f * shapeScale)
    val (wPx, hPx) = rememberHeroImageSizePx()
    val imageRequest = remember(item.thumbnailUrl, wPx, hPx, context) {
        ImageRequest.Builder(context)
            .data(item.thumbnailUrl?.resize(wPx, hPx))
            .size(wPx, hPx)
            .scale(Scale.FILL)
            .crossfade(true)
            .build()
    }
    val mediaLayer = rememberGraphicsLayer()
    val scrollProgress = LocalHeroScrollProgress.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val topBlurRadius = if (edgeBlur) {
        HeroBlurEffectCache.effectiveRadius(HeroCarouselTokens.TopBlurRadius * blurFactor)
    } else {
        0f
    }
    val bottomBlurRadius = if (edgeBlur) {
        HeroBlurEffectCache.effectiveRadius(HeroCarouselTokens.BottomBlurRadius * blurFactor)
    } else {
        0f
    }
    val hasBlurBands = topBlurRadius > 0f || bottomBlurRadius > 0f

    HeroPageWipe(
        pageOffset = pageOffset,
        curve = wipeCurve,
        blur = edgeBlur,
        blurFactor = blurFactor,
        modifier = modifier.yumaCombinedClickable(
            onClick = onPrimaryClick,
            onLongClick = onLongClick,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .heroPageMediaDrift(pageOffset)
                .heroScrollCoverMotion(
                    scrollProgress = scrollProgress,
                    animationsDisabled = animationsDisabled,
                    edgeBlur = edgeBlur,
                    blurFactor = blurFactor,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (hasBlurBands) {
                            Modifier.drawWithContent {
                                mediaLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(mediaLayer)
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (topBlurRadius > 0f) {
                HeroBlurBand(
                    mediaLayer = mediaLayer,
                    atTop = true,
                    heightFraction = HeroCarouselTokens.TopBlurHeightFraction,
                    radius = topBlurRadius,
                )
            }
            if (bottomBlurRadius > 0f) {
                HeroBlurBand(
                    mediaLayer = mediaLayer,
                    atTop = false,
                    heightFraction = HeroCarouselTokens.BottomBlurHeightFraction,
                    radius = bottomBlurRadius,
                )
            }

            HeroScrims()
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .heroPageTextDrift(pageOffset)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 64.dp)
            ) {
                val labelText = if (isThisPlaying) {
                    stringResource(R.string.now_playing)
                } else {
                    label?.text ?: stringResource(R.string.quick_picks)
                }
                val labelPrefix = if (!isThisPlaying) label?.prefix else null
                val seedCoverUrl = if (!isThisPlaying) label?.seedCoverUrl else null
                val isRoundSeed = label?.isRoundSeed == true

                if (!seedCoverUrl.isNullOrBlank() || !labelPrefix.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!labelPrefix.isNullOrBlank()) {
                            Text(
                                text = labelPrefix,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        if (!seedCoverUrl.isNullOrBlank()) {
                            val seedSizePx = with(LocalDensity.current) { 18.dp.roundToPx().coerceAtLeast(1) }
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
                                    .size(18.dp)
                                    .then(
                                        if (tokens.pixelCornersEnabled) {
                                            Modifier.yumaPixelClippedCover(
                                                cornerRadiusDp = if (isRoundSeed) tokens.artistCornerRadiusDp else 4f * shapeScale,
                                                tokens = tokens,
                                            )
                                        } else {
                                            Modifier
                                                .clip(resolvedSeedShape)
                                                .yumaCoverBorder(shape = resolvedSeedShape, tokens = tokens)
                                        },
                                    ),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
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

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    fontWeight = FontWeight.Bold,
                    color = HeroCarouselTokens.ArtOverlayTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp, bottom = 1.dp),
                )

                if (item.artist.isNotBlank()) {
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroCarouselTokens.ArtOverlayTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                val resolvedLeadingIcon = actionIconRes ?: if (trailingIconRes == null) {
                    if (isThisPlaying) R.drawable.pause else R.drawable.play
                } else {
                    null
                }
                val resolvedActionLabel = actionLabel ?: stringResource(
                    if (isThisPlaying) R.string.widget_pause else R.string.play
                )

                val actionContentColor = if (tokens.pixelCornersEnabled) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    HeroCarouselTokens.ArtOverlayButtonContent
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(36.dp)
                        .yumaCombinedClickable(onClick = onPrimaryClick, onLongClick = onLongClick)
                        .yumaHardShadow(shape = actionPillShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                    ),
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = 18f * shapeScale,
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(actionPillShape)
                                    .background(HeroCarouselTokens.ArtOverlayButtonSurface)
                                    .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                            },
                        )
                        .padding(horizontal = 16.dp)
                ) {
                    if (resolvedLeadingIcon != null) {
                        Icon(
                            painter = painterResource(resolvedLeadingIcon),
                            contentDescription = null,
                            tint = actionContentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = resolvedActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = actionContentColor,
                    )
                    if (trailingIconRes != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            painter = painterResource(trailingIconRes),
                            contentDescription = null,
                            tint = actionContentColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.HeroBlurBand(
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
                0.35f to Color.Black.copy(alpha = 0.85f),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.55f to Color.Black.copy(alpha = 0.85f),
                1f to Color.Black,
            )
        }
    }

    HeroDownscaledBlur(
        radius = { HeroBlurEffectCache.effectiveRadius(radius) },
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
private fun BoxScope.HeroScrims() {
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
            }
    )
}

private fun heroScrimBlack(gradient: Float): Color =
    Color.Black.copy(alpha = 1f - (1f - HeroCarouselTokens.HeroDim) * (1f - gradient))
