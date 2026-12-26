/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize

private val CollageSideCoverSize = 112.dp
private val CollageCenterCoverSize = 128.dp
private val CollagePlaceholderIconSize = 32.dp
private val CollageLeftOffsetX = (-52).dp
private val CollageLeftOffsetY = 18.dp
private val CollageRightOffsetX = 52.dp
private val CollageRightOffsetY = 22.dp
private val CollageCenterOffsetY = 8.dp
private const val CollageSideRotationDegrees = 18f
private const val CollageCenterRotationDegrees = -4f
private val CollagePixelShadowOffsetX = 3.dp
private val CollagePixelShadowOffsetY = 3.dp
private const val CollagePixelShadowAlpha = 0.28f
private val CollageDropShadowOffsetY = 4.dp
private val CollageDropShadowSpread = 2.dp
private const val CollageDropShadowCoreAlpha = 0.18f
private const val CollageDropShadowHaloAlpha = 0.08f
private const val CollageBorderAlphaScale = 0.64f

@Composable
internal fun CommunityCoverCollage(
    thumbnails: List<String>,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(1),
            tileSize = CollageSideCoverSize,
            rotationDegrees = -CollageSideRotationDegrees,
            offsetX = CollageLeftOffsetX,
            offsetY = CollageLeftOffsetY,
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(2),
            tileSize = CollageSideCoverSize,
            rotationDegrees = CollageSideRotationDegrees,
            offsetX = CollageRightOffsetX,
            offsetY = CollageRightOffsetY,
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(0),
            tileSize = CollageCenterCoverSize,
            rotationDegrees = CollageCenterRotationDegrees,
            offsetX = 0.dp,
            offsetY = CollageCenterOffsetY,
        )
    }
}

@Composable
private fun CollageCoverTile(
    imageUrl: String?,
    tileSize: Dp,
    rotationDegrees: Float,
    offsetX: Dp,
    offsetY: Dp,
) {
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(tokens)
    val shadowColor = MaterialTheme.colorScheme.scrim
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = (tokens.surfaceBorderAlpha * CollageBorderAlphaScale).coerceIn(0f, 1f),
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileSize)
            .graphicsLayer {
                rotationZ = rotationDegrees
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
            }
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaHardShadow(
                        shape = cardShape,
                        enabled = true,
                        offsetX = CollagePixelShadowOffsetX,
                        offsetY = CollagePixelShadowOffsetY,
                        color = shadowColor.copy(alpha = CollagePixelShadowAlpha),
                    )
                } else {
                    Modifier.drawWithCache {
                        val cornerRadiusPx = tokens.cornerRadiusDp.dp.toPx()
                        val offsetYPx = CollageDropShadowOffsetY.toPx()
                        val spreadPx = CollageDropShadowSpread.toPx()
                        val haloTopLeft = Offset(x = -spreadPx, y = offsetYPx - spreadPx * 0.5f)
                        val haloSize = Size(
                            width = size.width + spreadPx * 2f,
                            height = size.height + spreadPx * 2f,
                        )
                        val haloCornerRadius = CornerRadius(cornerRadiusPx + spreadPx)
                        val haloColor = shadowColor.copy(alpha = CollageDropShadowHaloAlpha)
                        val coreTopLeft = Offset(x = 0f, y = offsetYPx)
                        val coreCornerRadius = CornerRadius(cornerRadiusPx)
                        val coreColor = shadowColor.copy(alpha = CollageDropShadowCoreAlpha)
                        onDrawBehind {
                            drawRoundRect(
                                color = haloColor,
                                topLeft = haloTopLeft,
                                size = haloSize,
                                cornerRadius = haloCornerRadius,
                            )
                            drawRoundRect(
                                color = coreColor,
                                topLeft = coreTopLeft,
                                size = size,
                                cornerRadius = coreCornerRadius,
                            )
                        }
                    }
                },
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier
                        .yumaPixelClippedCover(
                            cornerRadiusDp = tokens.cornerRadiusDp,
                            borderColor = borderColor,
                            borderWidth = tokens.borderWidthDp.dp,
                            tokens = tokens,
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                } else {
                    Modifier
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .then(
                            if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                Modifier.border(
                                    width = tokens.borderWidthDp.dp,
                                    color = borderColor,
                                    shape = cardShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                },
            ),
    ) {
        if (imageUrl != null) {
            val context = LocalContext.current
            val tileSizePx = with(LocalDensity.current) { tileSize.roundToPx().coerceAtLeast(1) }
            val imageRequest = remember(imageUrl, tileSizePx, context) {
                ImageRequest.Builder(context)
                    .data(imageUrl.resize(tileSizePx, tileSizePx))
                    .size(tileSizePx, tileSizePx)
                    .scale(Scale.FILL)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.queue_music),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(CollagePlaceholderIconSize),
            )
        }
    }
}
