/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.utils.resize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MAX_VISIBLE_SLOT_DELTA = 2
private const val REEL_ALPHA_FALLOFF_ORIGIN = 2.7f
private const val REEL_OPAQUE_ALPHA_THRESHOLD = 0.999f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HeroRollCard(
    state: HeroRollState,
    pageOffset: () -> Float,
    wipeCurve: () -> Float,
    isResultPlaying: Boolean,
    edgeBlur: Boolean,
    blurFactor: Float = 1f,
    isCarouselActive: Boolean,
    animationsDisabled: Boolean,
    onRoll: () -> Unit,
    onPlayResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rolling = state.phase == HeroRollPhase.Rolling
    val result = state.result
    val candidates = state.candidates
    val count = candidates.size

    HeroPageWipe(
        pageOffset = pageOffset,
        curve = wipeCurve,
        blur = edgeBlur,
        blurFactor = blurFactor,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .heroPageMediaDrift(pageOffset)
        ) {
            val unit = maxHeight.value / HeroCarouselTokens.GachaDesignHeight
            val focus = (unit * HeroCarouselTokens.GachaFocusSize).dp
            val tokens = LocalYumaDesignTokens.current
            val coverCornerRadiusDp = unit * HeroCarouselTokens.GachaCornerRadius
            val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = coverCornerRadiusDp)
            val context = LocalContext.current
            val focusPx = with(LocalDensity.current) { focus.toPx() }
            val coverSizePx = focusPx.roundToInt().coerceAtLeast(1)

            HeroRollWashBackground(
                state = state,
                unit = unit,
                focusPx = focusPx,
                pageOffset = pageOffset,
                isCarouselActive = isCarouselActive,
                animationsDisabled = animationsDisabled,
                modifier = Modifier.fillMaxSize(),
            )

            val blankCover = remember { ColorPainter(Color.White.copy(alpha = 0.2f)) }
            val centerIndex by remember(count) {
                derivedStateOf {
                    if (count == 0) 0 else ((state.reel.value.roundToInt() % count) + count) % count
                }
            }
            val visibleIndices = remember(count, centerIndex) {
                if (count == 0) {
                    emptyList()
                } else {
                    (-MAX_VISIBLE_SLOT_DELTA..MAX_VISIBLE_SLOT_DELTA)
                        .map { delta -> (((centerIndex + delta) % count) + count) % count }
                        .distinct()
                }
            }
            visibleIndices.forEach { index ->
                val song = candidates[index]
                key(song.id) {
                    val imageRequest = remember(song.thumbnailUrl, coverSizePx, context) {
                        ImageRequest.Builder(context)
                            .data(song.thumbnailUrl?.resize(coverSizePx, coverSizePx))
                            .size(coverSizePx, coverSizePx)
                            .scale(Scale.FILL)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        placeholder = blankCover,
                        error = blankCover,
                        fallback = blankCover,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(
                                x = (unit * HeroCarouselTokens.GachaOverhang).dp,
                                y = (unit * HeroCarouselTokens.GachaCenterY).dp - focus / 2
                            )
                            .size(focus)
                            .graphicsLayer {
                                val d = reelDistance(index, state.reel.value, count)
                                val near = (1f - abs(d)).coerceIn(0f, 1f)
                                val landed = if (near > 0.5f) state.landPop.value else 1f
                                val scale = (HeroCarouselTokens.GachaItemSize + (HeroCarouselTokens.GachaFocusSize - HeroCarouselTokens.GachaItemSize) * near) / HeroCarouselTokens.GachaFocusSize * landed
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                val slots = d * HeroCarouselTokens.GachaPitch + HeroCarouselTokens.GachaFocusGap * d.coerceIn(-1f, 1f)
                                translationY = slots * unit * density
                                rotationX = (-d * 18f).coerceIn(-50f, 50f)
                                cameraDistance = 14f * density
                                val slotAlpha = (REEL_ALPHA_FALLOFF_ORIGIN - abs(d)).coerceIn(0f, 1f)
                                alpha = slotAlpha
                                compositingStrategy = if (!rolling || slotAlpha >= REEL_OPAQUE_ALPHA_THRESHOLD) {
                                    CompositingStrategy.Auto
                                } else {
                                    CompositingStrategy.ModulateAlpha
                                }
                                if (!tokens.pixelCornersEnabled) {
                                    shape = coverShape
                                    clip = slotAlpha > 0f
                                }
                            }
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.yumaPixelClippedCover(
                                        cornerRadiusDp = coverCornerRadiusDp,
                                        tokens = tokens,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topScrim = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.70f),
                                0.16f to Color.Black.copy(alpha = 0.35f),
                                0.36f to Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                        onDrawBehind { drawRect(topScrim) }
                    }
            )

            Icon(
                painter = painterResource(R.drawable.play),
                contentDescription = null,
                tint = HeroCarouselTokens.GachaPointerColor,
                modifier = Modifier
                    .offset(
                        x = (unit * (HeroCarouselTokens.GachaPointerX - HeroCarouselTokens.GachaPointerWidth / 2f)).dp,
                        y = (unit * (HeroCarouselTokens.GachaPointerY - HeroCarouselTokens.GachaPointerHeight / 2f)).dp,
                    )
                    .size(
                        width = (unit * HeroCarouselTokens.GachaPointerWidth).dp,
                        height = (unit * HeroCarouselTokens.GachaPointerHeight).dp
                    )
                    .graphicsLayer {
                        val kick = state.pointerKick.value
                        translationX = -kick * 7.dp.toPx()
                        rotationZ = -kick * 9f
                        val win = state.burst.value
                        val pop = if (win > 0f) 1f + 0.18f * sin(win * PI.toFloat()) else 1f
                        scaleX = pop
                        scaleY = pop
                    }
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(
                        x = (unit * HeroCarouselTokens.GachaOverhang).dp,
                        y = (unit * HeroCarouselTokens.GachaCenterY).dp - focus / 2
                    )
                    .size(focus)
                    .yumaClickable(
                        enabled = !rolling,
                        onClick = onRoll,
                    )
            )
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
                Text(
                    text = when {
                        result == null || rolling -> stringResource(R.string.quick_picks_hero_roll_eyebrow)
                        isResultPlaying -> stringResource(R.string.now_playing)
                        else -> stringResource(R.string.quick_picks_hero_roll_result)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = HeroCarouselTokens.ArtOverlayTextSecondary,
                )

                Text(
                    text = if (result != null && !rolling) {
                        result.title
                    } else {
                        stringResource(R.string.quick_picks_hero_roll_title)
                    },
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    fontWeight = FontWeight.Bold,
                    color = HeroCarouselTokens.ArtOverlayTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp, bottom = 1.dp),
                )

                if (result != null && !rolling && result.artist.isNotBlank()) {
                    Text(
                        text = result.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroCarouselTokens.ArtOverlayTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                val tokens = LocalYumaDesignTokens.current
                val actionPillShape = rememberYumaCardShape(tokens, radiusOverrideDp = 18f)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .height(36.dp)
                            .yumaClickable(
                                enabled = !rolling,
                                onClick = {
                                    if (result != null && !isResultPlaying) {
                                        onPlayResult(result.id)
                                    } else {
                                        onRoll()
                                    }
                                }
                            )
                            .yumaHardShadow(shape = actionPillShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.yumaPixelSurface(
                                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                        ),
                                        borderWidth = tokens.borderWidthDp.dp,
                                        cornerRadiusDp = 18f,
                                        tokens = tokens,
                                    )
                                } else {
                                    Modifier
                                        .clip(actionPillShape)
                                        .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                                        .background(HeroCarouselTokens.ArtOverlayButtonSurface)
                                },
                            )
                            .padding(horizontal = 16.dp)
                    ) {
                        if (rolling || result == null || isResultPlaying) {
                            HeroRollDie(spinning = rolling && !animationsDisabled, animationsDisabled = animationsDisabled)
                            Spacer(modifier = Modifier.width(6.dp))
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.play),
                                contentDescription = null,
                                tint = primaryButtonContentColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        Text(
                            text = when {
                                rolling -> stringResource(R.string.quick_picks_hero_rolling)
                                result != null && !isResultPlaying -> stringResource(R.string.play)
                                result != null && isResultPlaying -> stringResource(R.string.quick_picks_hero_roll_again)
                                else -> stringResource(R.string.quick_picks_hero_roll_action)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryButtonContentColor,
                        )
                    }

                    if (result != null && !rolling && !isResultPlaying) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(36.dp)
                                .yumaClickable(onClick = onRoll)
                                .yumaHardShadow(shape = actionPillShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                                .then(
                                    if (tokens.pixelCornersEnabled) {
                                        Modifier.yumaPixelSurface(
                                            backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                            ),
                                            borderWidth = tokens.borderWidthDp.dp,
                                            cornerRadiusDp = 18f,
                                            tokens = tokens,
                                        )
                                    } else {
                                        Modifier
                                            .clip(actionPillShape)
                                            .yumaCoverBorder(shape = actionPillShape, tokens = tokens)
                                            .background(HeroCarouselTokens.ArtOverlayButtonSecondarySurface)
                                    },
                                )
                                .padding(horizontal = 16.dp)
                        ) {
                            HeroRollDie(spinning = false, animationsDisabled = animationsDisabled)
                            Spacer(modifier = Modifier.width(6.dp))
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
        }
    }
}

private fun reelDistance(index: Int, reel: Float, count: Int): Float {
    if (count == 0) return 0f
    var d = (reel - index) % count
    if (d < -count / 2f) d += count
    if (d >= count / 2f) d -= count
    return d
}
