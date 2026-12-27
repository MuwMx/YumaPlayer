/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Composable
fun rememberYumaCardShape(
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    radiusOverrideDp: Float? = null,
): Shape {
    val radius = radiusOverrideDp ?: tokens.cornerRadiusDp
    val pixelCorners = tokens.pixelCornersEnabled
    return remember(radius, pixelCorners) {
        if (pixelCorners) {
            YumaPixelRectShape(radius, radius, radius, radius)
        } else {
            RoundedCornerShape(radius.dp)
        }
    }
}

@Composable
fun rememberYumaArtistShape(
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Shape {
    val radius = tokens.artistCornerRadiusDp
    val pixelCorners = tokens.pixelCornersEnabled
    return remember(radius, pixelCorners) {
        when {
            !pixelCorners && radius >= YumaDesignTokens.ARTIST_CIRCLE_THRESHOLD_DP -> CircleShape
            pixelCorners -> YumaPixelRectShape(radius, radius, radius, radius)
            else -> RoundedCornerShape(radius.dp)
        }
    }
}

@Composable
fun rememberYumaGroupedShape(
    position: YumaSegmentPosition,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    radiusOverrideDp: Float? = null,
    horizontal: Boolean = false,
    alwaysSegmented: Boolean = false,
): Shape {
    val outer = radiusOverrideDp ?: tokens.cornerRadiusDp
    val cornerRadiusDp = tokens.cornerRadiusDp
    val grouped = alwaysSegmented || tokens.cardSpacingDp <= 0.01f
    val pixelCorners = tokens.pixelCornersEnabled
    return remember(position, outer, cornerRadiusDp, grouped, alwaysSegmented, pixelCorners, horizontal) {
        val inner = if (!grouped) {
            outer
        } else {
            (6f * (cornerRadiusDp / 16f)).coerceIn(0f, outer)
        }

        val topStart: Float
        val topEnd: Float
        val bottomEnd: Float
        val bottomStart: Float

        if (!grouped || position == YumaSegmentPosition.Single) {
            topStart = outer
            topEnd = outer
            bottomEnd = outer
            bottomStart = outer
        } else if (horizontal) {
            when (position) {
                YumaSegmentPosition.First -> {
                    topStart = outer
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = outer
                }
                YumaSegmentPosition.Middle -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Last -> {
                    topStart = inner
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = inner
                }
                YumaSegmentPosition.Single -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = outer
                }
            }
        } else {
            when (position) {
                YumaSegmentPosition.First -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Middle -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Last -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = outer
                    bottomStart = outer
                }
                YumaSegmentPosition.Single -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = outer
                }
            }
        }

        if (pixelCorners) {
            YumaPixelRectShape(
                topStartDp = topStart,
                topEndDp = topEnd,
                bottomEndDp = bottomEnd,
                bottomStartDp = bottomStart,
            )
        } else {
            RoundedCornerShape(
                topStart = topStart.dp,
                topEnd = topEnd.dp,
                bottomEnd = bottomEnd.dp,
                bottomStart = bottomStart.dp,
            )
        }
    }
}
