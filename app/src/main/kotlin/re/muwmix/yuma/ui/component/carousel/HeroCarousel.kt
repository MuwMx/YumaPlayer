/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Scale
import kotlinx.coroutines.delay
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.BlurNavBarKey
import re.muwmix.yuma.constants.BlurRadiusKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.ui.component.glass.damageBoundary
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.utils.LocalAppContentObscured
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.rememberPreference
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun HeroCarousel(
    displayItems: List<HeroDisplayItem>,
    rollState: HeroRollState,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    isCarouselActive: Boolean,
    onTrackClick: (String) -> Unit,
    onTrackLongClick: (String) -> Unit,
    onLocalItemClick: (LocalItem) -> Unit,
    onLocalItemLongClick: (LocalItem) -> Unit,
    onYtItemClick: (YTItem) -> Unit,
    onYtItemLongClick: (YTItem) -> Unit,
    onPlaylistClick: (PlaylistItem) -> Unit,
    onPlaylistLongClick: (PlaylistItem) -> Unit,
    onOpenRecap: (Int) -> Unit,
    onRoll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (displayItems.isEmpty()) return

    val isSingleItem = displayItems.size == 1
    val pagerState = rememberPagerState(
        initialPage = if (isSingleItem) 0 else (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % displayItems.size),
        pageCount = { if (isSingleItem) 1 else Int.MAX_VALUE },
    )
    LaunchedEffect(isSingleItem) {
        if (!isSingleItem && pagerState.currentPage == 0 && displayItems.isNotEmpty()) {
            val centeredPage = (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % displayItems.size)
            pagerState.scrollToPage(centeredPage)
        }
    }

    val context = LocalContext.current
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val (blurNavBar) = rememberPreference(BlurNavBarKey, true)
    val (blurRadius) = rememberPreference(BlurRadiusKey, SettingsDimensions.BlurRadiusDefault)
    val animationsDisabled = LocalAnimationsDisabled.current
    val isAppObscured by LocalAppContentObscured.current
    val effectiveCarouselActive = isCarouselActive && !isAppObscured
    val edgeBlur = blurNavBar && !disableBlur && !animationsDisabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurFactor = (blurRadius / SettingsDimensions.BlurRadiusDefault).coerceIn(0.1f, 3.0f)

    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var userSwipe by remember { mutableStateOf(false) }
    LaunchedEffect(isDragged) { if (isDragged) userSwipe = true }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { inProgress ->
            if (!inProgress) userSwipe = false
        }
    }

    val wipeCurveState = animateFloatAsState(
        targetValue = if (userSwipe && !animationsDisabled) 1f else 0f,
        animationSpec = if (animationsDisabled) snap() else tween(260),
        label = "heroWipeCurve",
    )
    val wipeCurveProvider = remember(wipeCurveState) { { wipeCurveState.value } }

    if (!isSingleItem && !animationsDisabled) {
        LaunchedEffect(pagerState, displayItems.size, isDragged, rollState.phase, effectiveCarouselActive) {
            if (isDragged || !effectiveCarouselActive) return@LaunchedEffect
            while (true) {
                val currentItem = displayItems[pagerState.currentPage.mod(displayItems.size)]
                val onRoll = currentItem is HeroDisplayItem.RollCard
                if (onRoll && rollState.phase != HeroRollPhase.Idle) return@LaunchedEffect
                delay((if (onRoll) HeroCarouselTokens.HeroRollIdleAdvanceMillis else HeroCarouselTokens.HeroAdvanceMillis).milliseconds)
                pagerState.animateScrollToPage(
                    page = pagerState.currentPage + 1,
                    animationSpec = tween(
                        HeroCarouselTokens.HeroSlideMillis,
                        easing = HeroCarouselTokens.HeroSlideEasing,
                    ),
                )
            }
        }

        val (wPx, hPx) = rememberHeroImageSizePx()
        LaunchedEffect(pagerState.currentPage, displayItems, wPx, hPx) {
            val nextItem = displayItems[(pagerState.currentPage + 1).mod(displayItems.size)]
            nextItem.preloadImageUrls().forEach { url ->
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url.resize(wPx, hPx))
                        .size(wPx, hPx)
                        .scale(Scale.FILL)
                        .build()
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth().damageBoundary()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isSingleItem && rollState.phase != HeroRollPhase.Rolling,
            key = { page ->
                val item = displayItems[page.mod(displayItems.size)]
                "${item.key}_$page"
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val transitioning = pagerState.isScrollInProgress ||
                        abs(pagerState.currentPageOffsetFraction) > HeroCarouselTokens.PageWipeSettled
                    compositingStrategy = if (transitioning) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawWithCache {
                    val fadeStart = HeroCarouselTokens.BottomShadeStart
                    val fadeMid = fadeStart + (1f - fadeStart) * 0.55f
                    val dstInMask = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black,
                            fadeStart to Color.Black,
                            fadeMid to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height,
                    )
                    onDrawWithContent {
                        drawContent()
                        val transitioning = pagerState.isScrollInProgress ||
                            abs(pagerState.currentPageOffsetFraction) > HeroCarouselTokens.PageWipeSettled
                        if (transitioning) {
                            drawRect(
                                brush = dstInMask,
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                },
        ) { page ->
            val currentMetadata = mediaMetadata()
            val playingNow = isPlaying()
            when (val displayItem = displayItems[page.mod(displayItems.size)]) {
                is HeroDisplayItem.RollCard -> {
                    HeroRollCard(
                        state = rollState,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isResultPlaying = playingNow && rollState.result != null && currentMetadata?.id == rollState.result?.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        isCarouselActive = effectiveCarouselActive,
                        animationsDisabled = animationsDisabled,
                        onRoll = onRoll,
                        onPlayResult = onTrackClick,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.Track -> {
                    HeroMediaCard(
                        item = displayItem.item,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = playingNow && currentMetadata?.id == displayItem.item.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = { onTrackClick(displayItem.item.id) },
                        onLongClick = { onTrackLongClick(displayItem.item.id) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.Continue -> {
                    val opensPage = displayItem.localItem != null && displayItem.localItem !is Song
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_continue)),
                        actionLabel = if (opensPage) stringResource(R.string.hero_action_view) else null,
                        trailingIconRes = if (opensPage) R.drawable.arrow_forward else null,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = !opensPage && playingNow && isLocalItemPlaying(displayItem.localItem, displayItem.item.id, currentMetadata),
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.localItem?.let(onLocalItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.localItem?.let(onLocalItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.OnRepeat -> {
                    val opensPage = displayItem.localItem != null && displayItem.localItem !is Song
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_on_repeat)),
                        actionLabel = if (opensPage) stringResource(R.string.hero_action_view) else null,
                        trailingIconRes = if (opensPage) R.drawable.arrow_forward else null,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = !opensPage && playingNow && isLocalItemPlaying(displayItem.localItem, displayItem.item.id, currentMetadata),
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.localItem?.let(onLocalItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.localItem?.let(onLocalItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.BackInRotation -> {
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_back_in_rotation)),
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = playingNow && currentMetadata?.id == displayItem.item.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.song?.let(onLocalItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.song?.let(onLocalItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.Discover -> {
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_discover)),
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = playingNow && currentMetadata?.id == displayItem.item.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.song?.let(onLocalItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.song?.let(onLocalItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.BecauseYouListenToArtist -> {
                    val opensPage = displayItem.ytItem != null && displayItem.ytItem !is SongItem
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(
                            prefix = stringResource(R.string.hero_label_because_artist, "").trim(),
                        ),
                        actionLabel = if (opensPage) stringResource(R.string.hero_action_view) else null,
                        trailingIconRes = if (opensPage) R.drawable.arrow_forward else null,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = playingNow && displayItem.ytItem is SongItem && currentMetadata?.id == displayItem.item.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.ytItem?.let(onYtItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.ytItem?.let(onYtItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.BecauseYouPlayedAlbum -> {
                    val opensPage = displayItem.ytItem != null && displayItem.ytItem !is SongItem
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(
                            prefix = stringResource(R.string.hero_label_because_album, "").trim(),
                        ),
                        actionLabel = if (opensPage) stringResource(R.string.hero_action_view) else null,
                        trailingIconRes = if (opensPage) R.drawable.arrow_forward else null,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = playingNow && displayItem.ytItem is SongItem && currentMetadata?.id == displayItem.item.id,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = {
                            displayItem.ytItem?.let(onYtItemClick) ?: onTrackClick(displayItem.item.id)
                        },
                        onLongClick = {
                            displayItem.ytItem?.let(onYtItemLongClick) ?: onTrackLongClick(displayItem.item.id)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.FromYourPlaylists -> {
                    val opensPage = displayItem.playlist.playEndpoint == null
                    HeroMediaCard(
                        item = displayItem.item,
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_from_playlists)),
                        actionLabel = if (opensPage) stringResource(R.string.hero_action_view) else null,
                        trailingIconRes = if (opensPage) R.drawable.arrow_forward else null,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = false,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = { onPlaylistClick(displayItem.playlist) },
                        onLongClick = { onPlaylistLongClick(displayItem.playlist) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is HeroDisplayItem.YearlyRewrap -> {
                    HeroMediaCard(
                        item = HeroItem(
                            id = displayItem.key,
                            title = stringResource(R.string.rc_home_entry_title, displayItem.year),
                            artist = stringResource(R.string.rc_home_entry_subtitle, formatHeroRecapDuration(displayItem.totalMs)),
                            thumbnailUrl = displayItem.thumbnailUrl,
                        ),
                        label = displayItem.label.copy(text = stringResource(R.string.hero_label_yearly_rewrap)),
                        actionLabel = stringResource(R.string.hero_action_view),
                        trailingIconRes = R.drawable.arrow_forward,
                        pageOffset = { pagerState.offsetOf(page) },
                        wipeCurve = wipeCurveProvider,
                        isThisPlaying = false,
                        edgeBlur = edgeBlur,
                        blurFactor = blurFactor,
                        onPrimaryClick = { onOpenRecap(displayItem.year) },
                        onLongClick = { onOpenRecap(displayItem.year) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private fun isLocalItemPlaying(
    localItem: LocalItem?,
    fallbackId: String,
    currentMetadata: MediaMetadata?,
): Boolean =
    when (localItem) {
        is Song, null -> currentMetadata?.id == fallbackId
        is Album -> currentMetadata?.album?.id == localItem.id
        else -> false
    }

private fun HeroDisplayItem.preloadImageUrls(): List<String> =
    when (this) {
        is HeroDisplayItem.Track -> listOfNotNull(item.thumbnailUrl)
        is HeroDisplayItem.Continue -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.OnRepeat -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.BackInRotation -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.BecauseYouListenToArtist -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.BecauseYouPlayedAlbum -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.FromYourPlaylists -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.Discover -> listOfNotNull(item.thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.YearlyRewrap -> listOfNotNull(thumbnailUrl, label.seedCoverUrl)
        is HeroDisplayItem.RollCard -> emptyList()
    }

private fun formatHeroRecapDuration(totalMs: Long): String {
    val totalMinutes = (totalMs / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

private fun PagerState.offsetOf(page: Int): Float =
    (page - currentPage) - currentPageOffsetFraction
