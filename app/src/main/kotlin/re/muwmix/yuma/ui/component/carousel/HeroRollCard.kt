/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MAX_VISIBLE_SLOT_DELTA = 2
private const val REEL_ALPHA_FALLOFF_ORIGIN = 2.7f
private const val REEL_OPAQUE_ALPHA_THRESHOLD = 0.999f
private const val REEL_CAMERA_DISTANCE = 14f
private const val REEL_ROTATION_FACTOR = -18f
private const val REEL_MAX_ROTATION = 50f
private const val BLANK_COVER_ALPHA = 0.2f
private const val TOP_SCRIM_TOP_ALPHA = 0.70f
private const val TOP_SCRIM_MID_STOP = 0.16f
private const val TOP_SCRIM_MID_ALPHA = 0.35f
private const val TOP_SCRIM_END_STOP = 0.36f
private val PointerKickOffset = 7.dp
private const val PointerKickRotation = -9f
private const val PointerBurstScale = 0.18f
private val RollOverlayHorizontalPadding = 20.dp
private val RollOverlayBottomPadding = 64.dp
private val RollTitleVerticalPadding = 1.dp
private val RollArtistBottomPadding = 8.dp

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
                .heroPageMediaDrift(pageOffset),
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

            val blankCover = remember { ColorPainter(Color.White.copy(alpha = BLANK_COVER_ALPHA)) }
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
                                y = (unit * HeroCarouselTokens.GachaCenterY).dp - focus / 2,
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
                                rotationX = (d * REEL_ROTATION_FACTOR).coerceIn(-REEL_MAX_ROTATION, REEL_MAX_ROTATION)
                                cameraDistance = REEL_CAMERA_DISTANCE * density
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
                            ),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topScrim = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = TOP_SCRIM_TOP_ALPHA),
                                TOP_SCRIM_MID_STOP to Color.Black.copy(alpha = TOP_SCRIM_MID_ALPHA),
                                TOP_SCRIM_END_STOP to Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                        onDrawBehind { drawRect(topScrim) }
                    },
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
                        height = (unit * HeroCarouselTokens.GachaPointerHeight).dp,
                    )
                    .graphicsLayer {
                        val kick = state.pointerKick.value
                        translationX = -kick * PointerKickOffset.toPx()
                        rotationZ = kick * PointerKickRotation
                        val win = state.burst.value
                        val pop = if (win > 0f) 1f + PointerBurstScale * sin(win * PI.toFloat()) else 1f
                        scaleX = pop
                        scaleY = pop
                    },
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(
                        x = (unit * HeroCarouselTokens.GachaOverhang).dp,
                        y = (unit * HeroCarouselTokens.GachaCenterY).dp - focus / 2,
                    )
                    .size(focus)
                    .yumaClickable(
                        enabled = !rolling,
                        onClick = onRoll,
                    ),
            )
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
                        start = RollOverlayHorizontalPadding,
                        end = RollOverlayHorizontalPadding,
                        bottom = RollOverlayBottomPadding,
                    ),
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
                    modifier = Modifier.padding(vertical = RollTitleVerticalPadding),
                )

                if (result != null && !rolling && result.artist.isNotBlank()) {
                    Text(
                        text = result.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroCarouselTokens.ArtOverlayTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = RollArtistBottomPadding),
                    )
                } else {
                    Spacer(modifier = Modifier.height(RollArtistBottomPadding))
                }

                HeroRollActionPills(
                    rolling = rolling,
                    resultId = result?.id,
                    isResultPlaying = isResultPlaying,
                    animationsDisabled = animationsDisabled,
                    onRoll = onRoll,
                    onPlayResult = onPlayResult,
                )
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
