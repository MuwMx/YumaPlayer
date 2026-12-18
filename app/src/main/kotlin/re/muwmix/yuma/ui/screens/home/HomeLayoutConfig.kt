/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

object HomeLayoutConfig {
    val shelfSpacing: Dp = 15.dp
    val shelfHorizontalPadding: Dp = 16.dp

    fun cardWidth(availableWidth: Dp): Dp {
        val usableWidth = availableWidth - (shelfHorizontalPadding * 2)
        return (usableWidth / 2.35f).coerceIn(132.dp, 160.dp)
    }

    fun artistSize(availableWidth: Dp): Dp =
        (cardWidth(availableWidth) * 0.90f).coerceIn(122.dp, 146.dp)

    fun quickPicksHeroHeight(availableWidth: Dp): Dp = when {
        availableWidth >= 840.dp -> 370.dp
        availableWidth >= 600.dp -> 345.dp
        else -> 310.dp
    }

    @Composable
    fun heroCarouselHeight(availableWidth: Dp): Dp {
        val screenHeightDp = LocalConfiguration.current.screenHeightDp
        return when {
            availableWidth >= 840.dp -> 500.dp
            availableWidth >= 600.dp -> 450.dp
            else -> (screenHeightDp * 0.6f).dp
        }
    }
}
