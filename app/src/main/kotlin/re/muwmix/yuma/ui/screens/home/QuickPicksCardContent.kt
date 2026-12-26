/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.YumaPixelPlayButton
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.resize

private val QuickPickHorizontalMargin = 48.dp
private val QuickPickMinCardWidth = 232.dp
private val QuickPickMaxCardWidth = 440.dp
private val QuickPickBadgePadding = 14.dp
private val QuickPickBadgeSize = 36.dp
private val QuickPickBadgeIconSize = 19.dp
private val QuickPickContentPadding = 20.dp
private val QuickPickTextSpacing = 2.dp
private val QuickPickBadgeElevation = 2.dp
private const val QuickPickCardRadiusScale = 1.75f
private const val QuickPickCardMaxRadiusDp = 32f
private const val QuickPickBadgeRadiusDp = 18f
private const val QuickPickPressedScale = 0.96f
private const val QuickPickBorderAlphaScale = 0.72f
private const val QuickPickReferenceBorderAlpha = 0.22f
private const val QuickPickScrimMidStop = 0.48f
private const val QuickPickScrimMidAlpha = 0.08f
private const val QuickPickScrimBottomAlpha = 0.84f
private const val QuickPickSubtitleAlpha = 0.78f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickPicksCardContent(
    distinctQuickPicks: List<Song>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
) {
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * QuickPickCardRadiusScale).coerceAtMost(QuickPickCardMaxRadiusDp),
    )
    val badgeShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = QuickPickBadgeRadiusDp)
    val scrimBrush = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            QuickPickScrimMidStop to Color.Black.copy(alpha = QuickPickScrimMidAlpha),
            1f to Color.Black.copy(alpha = QuickPickScrimBottomAlpha),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val heroHeight = HomeLayoutConfig.quickPicksHeroHeight(maxWidth)
        val cardWidth =
            (maxWidth - QuickPickHorizontalMargin)
                .coerceAtLeast(QuickPickMinCardWidth)
                .coerceAtMost(QuickPickMaxCardWidth)
        val horizontalPadding = ((maxWidth - cardWidth) / 2f).coerceAtLeast(0.dp)
        val pagerState = rememberPagerState(pageCount = { distinctQuickPicks.size })
        val density = LocalDensity.current
        val requestWidthPx = with(density) { cardWidth.roundToPx().coerceAtLeast(1) }
        val requestHeightPx = with(density) { heroHeight.roundToPx().coerceAtLeast(1) }

        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardWidth),
            pageSpacing = tokens.cardSpacingDp.dp,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            flingBehavior =
                PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1),
                ),
            key = { index -> distinctQuickPicks[index].id },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(heroHeight),
        ) { index ->
            val song = distinctQuickPicks[index]
            val context = LocalContext.current
            val imageRequest =
                remember(context, song.song.thumbnailUrl, requestWidthPx, requestHeightPx) {
                    ImageRequest
                        .Builder(context)
                        .data(song.song.thumbnailUrl?.resize(requestWidthPx, requestHeightPx))
                        .size(Size(requestWidthPx, requestHeightPx))
                        .crossfade(true)
                        .build()
                }

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .focusable()
                        .yumaClickable(
                            pressedScale = QuickPickPressedScale,
                            onLongClick = {
                                haptics.longPress()
                                menuState.show {
                                    SongMenu(
                                        originalSong = song,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                            onClick = {
                                if (song.id == mediaMetadata()?.id) {
                                    playerConnection.player.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        if (song.song.isLocal) {
                                            ListQueue(items = listOf(song.toMediaItem()))
                                        } else {
                                            YouTubeQueue.radio(song.toMediaMetadata())
                                        },
                                    )
                                }
                            },
                        )
                        .yumaHardShadow(
                            shape = cardShape,
                            enabled = tokens.hardShadowEnabled,
                        )
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaCoverBorder(shape = cardShape, tokens = tokens)
                            } else {
                                Modifier
                                    .clip(cardShape)
                                    .then(
                                        if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                            Modifier.border(
                                                BorderStroke(
                                                    tokens.borderWidthDp.dp,
                                                    MaterialTheme.colorScheme.outlineVariant.copy(
                                                        alpha = (QuickPickBorderAlphaScale * (tokens.surfaceBorderAlpha / QuickPickReferenceBorderAlpha)).coerceIn(0f, 1f),
                                                    ),
                                                ),
                                                cardShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                            },
                        ),
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(scrimBrush),
                )

                QuickPickPlayingBadge(
                    songId = song.id,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    badgeShape = badgeShape,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(QuickPickBadgePadding),
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(QuickPickTextSpacing),
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(QuickPickContentPadding),
                ) {
                    Text(
                        text = song.song.title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artists.joinToString { it.name },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = QuickPickSubtitleAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPickPlayingBadge(
    songId: String,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    badgeShape: Shape,
    modifier: Modifier = Modifier,
) {
    if (songId != mediaMetadata()?.id || !isPlaying()) return

    val tokens = LocalYumaDesignTokens.current
    if (tokens.pixelCornersEnabled) {
        YumaPixelPlayButton(
            iconPainter = painterResource(R.drawable.volume_up),
            contentDescription = null,
            size = QuickPickBadgeSize,
            iconSize = QuickPickBadgeIconSize,
            containerColor = MaterialTheme.colorScheme.primary,
            modifier = modifier,
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = badgeShape,
            tonalElevation = QuickPickBadgeElevation,
            modifier = modifier.size(QuickPickBadgeSize),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.volume_up),
                    contentDescription = null,
                    modifier = Modifier.size(QuickPickBadgeIconSize),
                )
            }
        }
    }
}
