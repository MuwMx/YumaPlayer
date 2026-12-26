/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import re.muwmix.yuma.ui.utils.resize

private const val HERO_IMAGE_MAX_DIM_PX = 1080
private const val HERO_BASE_CORNER_RADIUS_DP = 16f
private const val HERO_SEED_CORNER_RADIUS_DP = 4f
private const val HERO_ACTION_PILL_RADIUS_DP = 18f
private val HeroOverlayHorizontalPadding = 20.dp
private val HeroOverlayBottomPadding = 64.dp
private val HeroTitleVerticalPadding = 1.dp
private val HeroArtistBottomPadding = 8.dp

@Composable
internal fun rememberHeroImageSizePx(): Pair<Int, Int> {
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val effectiveWidthPx = if (containerWidthPx > 0) containerWidthPx else HERO_IMAGE_MAX_DIM_PX
    val widthDp = with(density) { effectiveWidthPx.toDp() }
    val heightDp = HomeLayoutConfig.heroCarouselHeight(widthDp)
    return remember(density, effectiveWidthPx, heightDp) {
        val rawHeightPx = with(density) { heightDp.roundToPx() }.coerceAtLeast(1)
        val maxDim = maxOf(effectiveWidthPx, rawHeightPx)
        if (maxDim > HERO_IMAGE_MAX_DIM_PX) {
            val scale = HERO_IMAGE_MAX_DIM_PX.toFloat() / maxDim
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
    val shapeScale = tokens.cornerRadiusDp / HERO_BASE_CORNER_RADIUS_DP
    val artistShape = rememberYumaArtistShape(tokens)
    val seedCoverShape = rememberYumaCardShape(tokens, radiusOverrideDp = HERO_SEED_CORNER_RADIUS_DP * shapeScale)
    val actionPillShape = rememberYumaCardShape(tokens, radiusOverrideDp = HERO_ACTION_PILL_RADIUS_DP * shapeScale)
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
                        },
                    ),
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
                .heroPageTextDrift(pageOffset),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = HeroOverlayHorizontalPadding,
                        end = HeroOverlayHorizontalPadding,
                        bottom = HeroOverlayBottomPadding,
                    ),
            ) {
                val labelText = if (isThisPlaying) {
                    stringResource(R.string.now_playing)
                } else {
                    label?.text ?: stringResource(R.string.quick_picks)
                }
                val labelPrefix = if (!isThisPlaying) label?.prefix else null
                val seedCoverUrl = if (!isThisPlaying) label?.seedCoverUrl else null

                HeroCardLabelRow(
                    labelText = labelText,
                    labelPrefix = labelPrefix,
                    seedCoverUrl = seedCoverUrl,
                    isRoundSeed = label?.isRoundSeed == true,
                    artistShape = artistShape,
                    seedCoverShape = seedCoverShape,
                    shapeScale = shapeScale,
                )

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    fontWeight = FontWeight.Bold,
                    color = HeroCarouselTokens.ArtOverlayTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = HeroTitleVerticalPadding),
                )

                if (item.artist.isNotBlank()) {
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroCarouselTokens.ArtOverlayTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = HeroArtistBottomPadding),
                    )
                } else {
                    Spacer(modifier = Modifier.height(HeroArtistBottomPadding))
                }

                val resolvedLeadingIcon = actionIconRes ?: if (trailingIconRes == null) {
                    if (isThisPlaying) R.drawable.pause else R.drawable.play
                } else {
                    null
                }
                val resolvedActionLabel = actionLabel ?: stringResource(
                    if (isThisPlaying) R.string.widget_pause else R.string.play,
                )

                HeroActionPill(
                    label = resolvedActionLabel,
                    leadingIconRes = resolvedLeadingIcon,
                    trailingIconRes = trailingIconRes,
                    actionPillShape = actionPillShape,
                    shapeScale = shapeScale,
                    onClick = onPrimaryClick,
                    onLongClick = onLongClick,
                )
            }
        }
    }
}
