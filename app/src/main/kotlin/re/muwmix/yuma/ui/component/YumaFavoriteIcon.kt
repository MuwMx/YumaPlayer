/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens

@Composable
fun yumaFavoriteIconRes(
    isLiked: Boolean,
    usePlayerStyle: Boolean = false,
): Int {
    val tokens = LocalYumaDesignTokens.current
    return when {
        tokens.pixelCornersEnabled -> if (isLiked) {
            R.drawable.ic_favorite_pixel
        } else {
            R.drawable.ic_favorite_border_pixel
        }

        usePlayerStyle -> if (isLiked) {
            R.drawable.ic_heart_filled
        } else {
            R.drawable.ic_heart_outline
        }

        else -> if (isLiked) {
            R.drawable.favorite
        } else {
            R.drawable.favorite_border
        }
    }
}

@Composable
fun yumaFavoritePainter(
    isLiked: Boolean,
    usePlayerStyle: Boolean = false,
): Painter = painterResource(id = yumaFavoriteIconRes(isLiked = isLiked, usePlayerStyle = usePlayerStyle))
