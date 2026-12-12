/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.AppBarHeight

@Composable
fun YumaHeroHeaderContainer(
    systemBarsTopPadding: Dp,
    headerProgress: () -> Float,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
    disableBlur: Boolean = false,
    artwork: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hasArtwork = !thumbnailUrl.isNullOrBlank() || artwork != null

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (hasArtwork) {
                        Modifier.heightIn(min = ImmersiveArtworkTokens.HeaderMinHeight)
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (hasArtwork) {
            YumaImmersiveArtworkHeader(
                progress = headerProgress,
                thumbnailUrl = thumbnailUrl,
                surfaceColor = surfaceColor,
                disableBlur = disableBlur,
                artwork = artwork,
                modifier = Modifier.matchParentSize(),
            )
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        top =
                            if (hasArtwork) {
                                systemBarsTopPadding + AppBarHeight + 140.dp
                            } else {
                                systemBarsTopPadding + AppBarHeight + 16.dp
                            },
                        start = 20.dp,
                        end = 20.dp,
                        bottom = 16.dp,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
            content = content,
        )
    }
}

@Composable
fun YumaImmersiveArtworkHeader(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
    disableBlur: Boolean = false,
    artwork: (@Composable () -> Unit)? = null,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val isBlurActive = !disableBlur && !animationsDisabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val animatedSurfaceColor = LocalArtworkSurfaceColor.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .heroScrollCoverMotion(
                    scrollProgress = progress,
                    animationsDisabled = animationsDisabled,
                    edgeBlur = isBlurActive,
                ),
        ) {
            if (artwork != null) {
                artwork()
            } else if (thumbnailUrl != null) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val color = animatedSurfaceColor?.value ?: surfaceColor
                    val bottomScrim = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.70f to color.copy(alpha = 0.55f),
                        0.88f to color.copy(alpha = 0.90f),
                        1.0f to color,
                        startY = 0f,
                        endY = size.height,
                    )
                    onDrawBehind {
                        drawRect(bottomScrim)
                    }
                },
        )
    }
}