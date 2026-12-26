/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import kotlin.math.abs
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.innertube.pages.toPlaylistItem
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable

private val CommunityPageSpacing = 14.dp
private val CommunityShadowHeight = 22.dp
private const val CommunityShadowWidthFraction = 0.9f
private const val CommunityShadowCoreAlpha = 0.45f
private const val CommunityShadowMidStop = 0.6f
private const val CommunityShadowMidAlpha = 0.16f
private val CommunityPagerBottomPadding = 10.dp
private val CommunityDotSpacing = 6.dp
private val CommunityDotTopPadding = 12.dp
private val CommunityDotHeight = 6.dp
private val CommunityDotSelectedWidth = 20.dp
private val CommunityDotUnselectedWidth = 7.dp
private const val CommunityDotRadiusDp = 3f
private const val CommunityDotUnselectedAlpha = 0.22f
private const val CommunityPagerCameraDistance = 14f
private const val CommunityPagerMaxRotation = 28f
private const val CommunityPagerRotationFactor = -22f
private const val CommunityPagerMinScale = 0.88f
private const val CommunityPagerMinAlpha = 0.62f
private const val CommunityPagerZeroRotationEpsilon = 0.01f

@Composable
internal fun CommunityPlaylistSection(
    section: HomePage.Section,
    mediaContext: HomeFeedMediaContext,
    modifier: Modifier = Modifier,
) {
    if (section.featuredCards.isEmpty()) return

    val songsById = remember(section.items) {
        section.items.filterIsInstance<SongItem>().associateBy(SongItem::id)
    }
    val cards = remember(section) { section.featuredCards }
    val cardIds = remember(cards) { cards.map { it.id } }
    val coroutineScope = rememberCoroutineScope()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        key(cardIds) {
            val pagerState = rememberPagerState(pageCount = { cards.size })

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val horizontalPadding = ((maxWidth - CommunityCardWidth) / 2f).coerceAtLeast(0.dp)

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(CommunityCardWidth * CommunityShadowWidthFraction)
                        .height(CommunityShadowHeight)
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.width / 2f
                            val scaleY = if (size.width > 0f) size.height / size.width else 1f
                            val shadowBrush = Brush.radialGradient(
                                0.0f to Color.Black.copy(alpha = CommunityShadowCoreAlpha),
                                CommunityShadowMidStop to Color.Black.copy(alpha = CommunityShadowMidAlpha),
                                1.0f to Color.Transparent,
                                center = center,
                                radius = radius,
                            )
                            onDrawBehind {
                                scale(scaleX = 1f, scaleY = scaleY, pivot = center) {
                                    drawCircle(
                                        brush = shadowBrush,
                                        radius = radius,
                                        center = center,
                                    )
                                }
                            }
                        },
                )

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(CommunityCardWidth),
                    pageSpacing = CommunityPageSpacing,
                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                    ),
                    key = { index -> cards.getOrNull(index)?.id ?: "community_fallback_$index" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = CommunityPagerBottomPadding),
                ) { page ->
                    val card = cards.getOrNull(page) ?: return@HorizontalPager
                    val songs = remember(card.itemIds, songsById) {
                        card.itemIds.mapNotNull(songsById::get).take(3)
                    }
                    val playlist = remember(card) { card.toPlaylistItem() }
                    val openPlaylist = remember(playlist.id, mediaContext.navController) {
                        { mediaContext.navController.navigate("online_playlist/${playlist.id}") }
                    }
                    val sequentialEndpoint = remember(card.playEndpoint, card.id) {
                        card.playEndpoint ?: WatchEndpoint(playlistId = card.id)
                    }
                    val playPlaylist = remember(sequentialEndpoint, mediaContext.playerConnection) {
                        { mediaContext.playerConnection.playQueue(YouTubeQueue.playlist(sequentialEndpoint)) }
                    }
                    val showPlaylistMenu = remember(playlist, songs, mediaContext.menuState, mediaContext.scope) {
                        {
                            mediaContext.menuState.show {
                                YouTubePlaylistMenu(
                                    playlist = playlist,
                                    songs = songs,
                                    coroutineScope = mediaContext.scope,
                                    onDismiss = mediaContext.menuState::dismiss,
                                )
                            }
                        }
                    }
                    val isFront by remember(page, pagerState) {
                        derivedStateOf { page == pagerState.currentPage }
                    }

                    Box(
                        modifier = Modifier.graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                            cameraDistance = CommunityPagerCameraDistance * density
                            rotationY = if (absOffset < CommunityPagerZeroRotationEpsilon) {
                                0f
                            } else {
                                (pageOffset * CommunityPagerRotationFactor)
                                    .coerceIn(-CommunityPagerMaxRotation, CommunityPagerMaxRotation)
                            }
                            val scale = lerp(CommunityPagerMinScale, 1f, 1f - absOffset)
                            scaleX = scale
                            scaleY = scale
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = lerp(CommunityPagerMinAlpha, 1f, 1f - absOffset)
                        },
                    ) {
                        CommunityPlaylistCard(
                            card = card,
                            songs = songs,
                            isFront = isFront,
                            onOpen = openPlaylist,
                            onPlay = playPlaylist,
                            onMore = showPlaylistMenu,
                        )
                    }
                }
            }

            val dotTokens = LocalYumaDesignTokens.current
            val dotShape = rememberYumaCardShape(tokens = dotTokens, radiusOverrideDp = CommunityDotRadiusDp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(CommunityDotSpacing),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = CommunityDotTopPadding),
            ) {
                repeat(cards.size) { index ->
                    val isSelected by remember(index, pagerState) {
                        derivedStateOf { index == pagerState.currentPage }
                    }
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) CommunityDotSelectedWidth else CommunityDotUnselectedWidth,
                        animationSpec = tween(durationMillis = CommunityTransitionMs),
                        label = "communityDotWidth",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = CommunityDotUnselectedAlpha)
                        },
                        animationSpec = tween(durationMillis = CommunityTransitionMs),
                        label = "communityDotColor",
                    )
                    Box(
                        modifier = Modifier
                            .height(CommunityDotHeight)
                            .width(dotWidth)
                            .yumaClickable(
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                            )
                            .clip(dotShape)
                            .background(dotColor, dotShape),
                    )
                }
            }
        }
    }
}
