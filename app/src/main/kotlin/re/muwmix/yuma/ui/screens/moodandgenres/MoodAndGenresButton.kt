/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.moodandgenres

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.transform.RoundedCornersTransformation
import re.muwmix.yuma.innertube.models.BrowseEndpoint
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.glassBorder
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover

private val MoodAndGenresCoverCorner = 8.dp
private val MoodAndGenresCoverShape = RoundedCornerShape(MoodAndGenresCoverCorner)
private val MoodAndGenresCoverShadowOffset = 1.5.dp
private val MoodAndGenresCoverRimWidth = 0.75.dp

private data class FanCoverSpec(
    val size: Dp,
    val rotationZ: Float,
    val endPadding: Dp,
    val bottomPadding: Dp,
    val alpha: Float,
)

private val FanCoverSpecs =
    listOf(
        FanCoverSpec(
            size = 54.dp,
            rotationZ = 4f,
            endPadding = 8.dp,
            bottomPadding = 6.dp,
            alpha = 1f,
        ),
        FanCoverSpec(
            size = 48.dp,
            rotationZ = -10f,
            endPadding = 22.dp,
            bottomPadding = 12.dp,
            alpha = 0.96f,
        ),
        FanCoverSpec(
            size = 42.dp,
            rotationZ = -22f,
            endPadding = 32.dp,
            bottomPadding = 18.dp,
            alpha = 0.90f,
        ),
    )

@Composable
fun MoodAndGenresButton(
    title: String,
    stripeColor: Long,
    endpoint: BrowseEndpoint? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val pixelCardRadiusDp = (tokens.cornerRadiusDp * (SettingsDimensions.GlassCornerRadius.value / 16f)).coerceAtMost(24f)
    val pixelCardShape = rememberYumaCardShape(tokens, radiusOverrideDp = pixelCardRadiusDp)
    val base = remember(stripeColor) { Color(stripeColor) }
    val darkSurface = yumaColors.cardBackgroundOpaque
    val cardStart = remember(base, darkSurface) { lerp(darkSurface, base, 0.58f) }
    val cardMid = remember(base, darkSurface) { lerp(darkSurface, base, 0.34f) }
    val cardEnd = remember(base, darkSurface) { lerp(darkSurface, base, 0.18f) }
    val coverStart = remember(base, darkSurface) { lerp(base, darkSurface, 0.25f) }
    val coverEnd = remember(base) { lerp(base, Color.Black, 0.3f) }
    val cardBrush =
        remember(cardStart, cardMid, cardEnd) {
            Brush.horizontalGradient(colors = listOf(cardStart, cardMid, cardEnd))
        }
    val coverBrush =
        remember(coverStart, coverEnd) {
            Brush.linearGradient(
                colors = listOf(coverStart, coverEnd),
                start = Offset.Zero,
                end = Offset(140f, 140f),
            )
        }
    val artworkUrls = rememberMoodAndGenresArtworks(endpoint)
    val firstArtworkUrl = artworkUrls.firstOrNull()
    val transformKey =
        remember(endpoint) {
            endpoint
                ?.browseId
                ?.takeIf { it.isNotBlank() }
                ?.let { browseId ->
                    val params = endpoint.params?.takeIf { it.isNotBlank() }
                    if (params != null) {
                        "youtube_browse-$browseId-$params"
                    } else {
                        "youtube_browse-$browseId"
                    }
                }
        }

    Box(
        modifier =
            modifier
                .height(MoodAndGenresButtonHeight)
                .containerTransformSource(
                    key = transformKey,
                    coverUrl = firstArtworkUrl,
                )
                .yumaClickable(
                    pressedScale = 0.985f,
                    onClick = onClick,
                )
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier
                            .yumaHardShadow(
                                shape = pixelCardShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaPixelClippedCover(
                                cornerRadiusDp = pixelCardRadiusDp,
                                tokens = tokens,
                            )
                            .background(cardBrush)
                    } else {
                        Modifier
                            .clip(MoodAndGenresButtonShape)
                            .background(cardBrush, MoodAndGenresButtonShape)
                            .glassBorder(shape = MoodAndGenresButtonShape)
                    },
                ),
    ) {
        for (index in artworkUrls.take(FanCoverSpecs.size).indices.reversed()) {
            val spec = FanCoverSpecs[index]
            val artworkModel =
                rememberMoodAndGenresArtworkModel(
                    endpoint = endpoint,
                    artworkUrl = artworkUrls[index],
                    index = index,
                    pixelCorners = tokens.pixelCornersEnabled,
                )

            if (artworkModel != null) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = spec.endPadding, bottom = spec.bottomPadding)
                            .size(spec.size)
                            .graphicsLayer {
                                rotationZ = spec.rotationZ
                                alpha = spec.alpha
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier
                                        .yumaPixelClippedCover(
                                            cornerRadiusDp = 6f,
                                            borderColor = Color.White.copy(alpha = 0.25f),
                                            tokens = tokens,
                                        )
                                        .background(coverBrush)
                                } else {
                                    Modifier
                                        .drawBehind {
                                            val radius = MoodAndGenresCoverCorner.toPx()
                                            val rimWidth = MoodAndGenresCoverRimWidth.toPx()
                                            drawRoundRect(
                                                color = Color.Black.copy(alpha = 0.28f),
                                                topLeft = Offset(0f, MoodAndGenresCoverShadowOffset.toPx()),
                                                size = size,
                                                cornerRadius = CornerRadius(radius, radius),
                                            )
                                            drawRoundRect(
                                                color = Color.Black.copy(alpha = 0.28f),
                                                topLeft = Offset(-rimWidth, -rimWidth),
                                                size = Size(size.width + rimWidth * 2f, size.height + rimWidth * 2f),
                                                cornerRadius = CornerRadius(radius + rimWidth, radius + rimWidth),
                                            )
                                            drawRoundRect(
                                                color = Color.White.copy(alpha = 0.20f),
                                                topLeft = Offset(-rimWidth, -rimWidth),
                                                size = Size(size.width + rimWidth * 2f, size.height + rimWidth * 2f),
                                                cornerRadius = CornerRadius(radius + rimWidth, radius + rimWidth),
                                                style = Stroke(width = rimWidth),
                                            )
                                        }
                                        .background(coverBrush, MoodAndGenresCoverShape)
                                },
                            ),
                ) {
                    AsyncImage(
                        model = artworkModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val brush =
                            Brush.horizontalGradient(
                                colorStops =
                                    arrayOf(
                                        0f to cardStart,
                                        0.42f to cardStart,
                                        0.66f to Color.Transparent,
                                    ),
                            )
                        onDrawBehind {
                            drawRect(brush = brush)
                        }
                    },
        )

        Text(
            text = title,
            style =
                MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    shadow =
                        Shadow(
                            color = Color.Black.copy(alpha = 0.45f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 4f,
                        ),
                ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp, end = 82.dp, top = 10.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun rememberMoodAndGenresArtworkModel(
    endpoint: BrowseEndpoint?,
    artworkUrl: String,
    index: Int,
    pixelCorners: Boolean,
): ImageRequest? {
    if (artworkUrl.isBlank()) return null

    val context = LocalContext.current
    val density = LocalDensity.current
    val requestSizePx = with(density) { MoodAndGenresArtworkRequestSize.roundToPx() }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val cacheKey =
        remember(endpoint, artworkUrl, index, pixelCorners) {
            val endpointKey = endpoint?.let(::buildMoodAndGenresArtworkCacheKey) ?: artworkUrl
            val suffix = if (pixelCorners) ":px" else ""
            "mood_and_genres:$endpointKey:$index$suffix"
        }

    return remember(context, artworkUrl, cacheKey, requestSizePx, cornerRadiusPx, pixelCorners) {
        ImageRequest
            .Builder(context)
            .data(artworkUrl)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(requestSizePx)
            .apply {
                if (!pixelCorners) {
                    transformations(RoundedCornersTransformation(cornerRadiusPx))
                }
            }
            .build()
    }
}
