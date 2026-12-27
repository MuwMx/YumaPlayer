/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.ui.component.YumaIconButton
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize

internal val CommunityCardWidth = 276.dp
internal const val CommunityTransitionMs = 220
private val CommunityCardHeight = 288.dp
private val CommunityCollageAreaHeight = 204.dp
private val CommunityScrimHeight = 148.dp
private val CommunityPlayButtonSize = 48.dp
private val CommunityPlayIconSize = 22.dp
private const val CommunityFrontBorderAlpha = 0.62f
private const val CommunitySideBorderAlphaScale = 0.6f
private const val CommunityCardRadiusScale = 1.5f
private const val CommunityCardMaxRadiusDp = 32f
private const val CommunityPlayButtonRadiusDp = 24f
private const val CommunityDefaultBgEffectAlpha = 0.12f
private const val CommunityMaxEffectScale = 1.5f
private const val CommunityCardPressedScale = 0.96f
private const val CommunityThumbRequestSizePx = 544

@Composable
internal fun CommunityPlaylistCard(
    card: HomePage.Section.FeaturedCard,
    songs: List<SongItem>,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    isFront: Boolean = true,
) {
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * CommunityCardRadiusScale).coerceAtMost(CommunityCardMaxRadiusDp)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val colorScheme = MaterialTheme.colorScheme
    val borderWidth by animateDpAsState(
        targetValue = if (isFront) (tokens.borderWidthDp + 0.5f).dp else tokens.borderWidthDp.dp,
        animationSpec = tween(durationMillis = CommunityTransitionMs),
        label = "communityCardBorderWidth",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFront) {
            colorScheme.primary.copy(alpha = CommunityFrontBorderAlpha)
        } else {
            colorScheme.onSurface.copy(alpha = (tokens.surfaceBorderAlpha * CommunitySideBorderAlphaScale).coerceIn(0f, 1f))
        },
        animationSpec = tween(durationMillis = CommunityTransitionMs),
        label = "communityCardBorderColor",
    )
    val playButtonShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = CommunityPlayButtonRadiusDp)
    val effectScale = if (tokens.bgEffectAlpha != CommunityDefaultBgEffectAlpha) {
        (tokens.bgEffectAlpha / CommunityDefaultBgEffectAlpha).coerceIn(0f, CommunityMaxEffectScale)
    } else {
        1f
    }
    val surfaceBrush = remember(
        colorScheme.primaryContainer,
        colorScheme.secondaryContainer,
        colorScheme.surfaceContainerHigh,
        effectScale,
    ) {
        Brush.linearGradient(
            colors = listOf(
                colorScheme.primaryContainer.copy(alpha = (0.85f * effectScale).coerceIn(0f, 0.95f)),
                colorScheme.secondaryContainer.copy(alpha = (0.68f * effectScale).coerceIn(0f, 0.95f)),
                colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            ),
        )
    }
    val scrimBrush = remember(colorScheme.surfaceContainerHigh) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.42f to colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
            1.0f to colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        )
    }

    val collageThumbnails = remember(card.thumbnail, songs) {
        val songThumbs = songs.mapNotNull { it.thumbnail.takeIf(String::isNotBlank) }.distinct().take(3)
        val fallback = card.thumbnail?.takeIf(String::isNotBlank)
        val raw = when {
            songThumbs.size >= 3 -> songThumbs
            songThumbs.isNotEmpty() -> {
                val fill = fallback ?: songThumbs.first()
                List(3) { index -> songThumbs.getOrElse(index) { fill } }
            }
            fallback != null -> List(3) { fallback }
            else -> emptyList()
        }
        raw.map { it.resize(CommunityThumbRequestSizePx, CommunityThumbRequestSizePx) }
    }

    Box(
        modifier = modifier
            .size(width = CommunityCardWidth, height = CommunityCardHeight)
            .yumaClickable(
                pressedScale = CommunityCardPressedScale,
                onLongClick = onMore,
                onClick = onOpen,
            )
            .yumaHardShadow(
                shape = cardShape,
                enabled = tokens.hardShadowEnabled,
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier
                        .yumaPixelClippedCover(
                            cornerRadiusDp = cardRadius,
                            borderColor = borderColor,
                            borderWidth = borderWidth,
                            tokens = tokens,
                        )
                        .background(colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                        .clip(cardShape)
                        .background(brush = surfaceBrush, shape = cardShape)
                        .then(
                            if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                Modifier.border(
                                    width = borderWidth,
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
        CommunityCoverCollage(
            thumbnails = collageThumbnails,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(CommunityCollageAreaHeight)
                .containerTransformSource(
                    key = "playlist-${card.id}",
                    cornerRadius = cardRadius.dp,
                    coverUrl = card.thumbnail,
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(CommunityScrimHeight)
                .background(brush = scrimBrush),
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(SettingsDimensions.SpaceL),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceXS),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                card.subtitle?.takeIf(String::isNotBlank)?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(SettingsDimensions.SpaceM))

            YumaIconButton(
                onClick = onPlay,
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                size = CommunityPlayButtonSize,
                shape = playButtonShape,
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = stringResource(R.string.play),
                    modifier = Modifier.size(CommunityPlayIconSize),
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CommunityPlaylistCardPreview() {
    TestThemeWrapper {
        val sampleCard = HomePage.Section.FeaturedCard(
            id = "sample_playlist",
            title = "Late Night Lo-Fi Beats",
            subtitle = "Chillhop Music • 48 songs",
            thumbnail = null,
            endpoint = null,
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
            itemIds = listOf("s1", "s2", "s3"),
        )
        val sampleSongs = listOf(
            SongItem(id = "s1", title = "Midnight Coffee", artists = emptyList(), thumbnail = "thumb1"),
            SongItem(id = "s2", title = "Rainy Window", artists = emptyList(), thumbnail = "thumb2"),
            SongItem(id = "s3", title = "City Lights", artists = emptyList(), thumbnail = "thumb3"),
        )
        Box(modifier = Modifier.padding(SettingsDimensions.SpaceL)) {
            CommunityPlaylistCard(
                card = sampleCard,
                songs = sampleSongs,
                onOpen = {},
                onPlay = {},
                onMore = {},
            )
        }
    }
}
