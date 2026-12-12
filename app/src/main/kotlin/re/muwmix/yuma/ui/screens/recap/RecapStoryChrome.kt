// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.theme.AppFontFamily

@Composable
private fun storyTopSafeInset(): Dp {
    val density = LocalDensity.current
    val topInsetPx = maxOf(
        WindowInsets.statusBars.getTop(density),
        WindowInsets.displayCutout.getTop(density),
    )
    return if (topInsetPx > 0) {
        with(density) { topInsetPx.toDp() }
    } else {
        12.dp
    }
}

@Composable
internal fun StoryProgressBars(s: StoryState, data: RecapStoryData) {
    val total = data.activeSteps.size
    if (total <= 0) return
    val currentStep = data.stepIndexForPage(s.page)
    val barAlpha = remember { Animatable(0f) }
    LaunchedEffect(s.page) {
        barAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
        delay(1500L)
        barAlpha.animateTo(0f, animationSpec = tween(durationMillis = 450))
    }
    val topInsetDp = storyTopSafeInset()
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = topInsetDp + 6.dp, bottom = 10.dp)
            .graphicsLayer { alpha = barAlpha.value * (1f - s.collapse.value).coerceIn(0f, 1f) },
    ) {
        for (i in 0 until total) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawRect(Color.White.copy(alpha = 0.25f))
                        val fill = when {
                            i < currentStep -> 1f
                            i == currentStep -> s.stepProgress.coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (fill > 0f) {
                            drawRect(Color.White, size = Size(size.width * fill, size.height))
                        }
                    },
            )
        }
    }
}

@Composable
internal fun StoryTopControls(
    s: StoryState,
    snippet: RecapSnippetPlayer,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val topInsetDp = storyTopSafeInset()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(top = topInsetDp + 22.dp, end = 16.dp)
            .graphicsLayer { alpha = (1f - s.collapse.value).coerceIn(0f, 1f) },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable { snippet.setMuted(!snippet.isMuted) },
        ) {
            Icon(
                painter = painterResource(if (snippet.isMuted) R.drawable.volume_off else R.drawable.volume_up),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onClose),
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun StoryNowPlayingPill(
    s: StoryState,
    data: RecapStoryData,
    snippet: RecapSnippetPlayer,
    modifier: Modifier = Modifier,
) {
    val songId = snippet.currentSongId
    val resolvedSong = remember(data, songId) { resolveRecapSong(data, songId) }
    val isVisible by remember(s) { derivedStateOf { s.collapse.value <= 0.1f } }
    val activeSong = if (isVisible) resolvedSong else null
    val topInsetDp = storyTopSafeInset()

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topInsetDp + 22.dp, start = 70.dp, end = 104.dp)
            .height(34.dp)
            .graphicsLayer { alpha = (1f - s.collapse.value).coerceIn(0f, 1f) },
    ) {
        AnimatedContent(
            targetState = activeSong,
            transitionSpec = {
                (fadeIn(tween(durationMillis = 240)) + slideInVertically(tween(durationMillis = 240)) { it / 3 })
                    .togetherWith(fadeOut(tween(durationMillis = 180)) + slideOutVertically(tween(durationMillis = 180)) { -it / 3 })
            },
            contentKey = { it?.id },
            contentAlignment = Alignment.Center,
            label = "recapNowPlayingPill",
        ) { song ->
            if (song != null) {
                val label = if (song.artistName.isNotBlank()) "${song.title} · ${song.artistName}" else song.title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = label,
                        style = recapBold(12f, lineHeight = 14f, tracking = 0f, weight = FontWeight.Medium)
                            .copy(color = Color.White.copy(alpha = 0.92f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                }
            }
        }
    }
}

private fun resolveRecapSong(data: RecapStoryData, songId: String?): RecapSong? {
    if (songId.isNullOrBlank()) return null
    return data.stats.topSongs.firstOrNull { it.id == songId }
        ?: data.songs.firstOrNull { it.id == songId }
        ?: data.stats.firstSong?.song?.takeIf { it.id == songId }
        ?: data.stats.repeat?.song?.takeIf { it.id == songId }
        ?: data.stats.topAlbums.firstNotNullOfOrNull { album -> album.previewSong?.takeIf { it.id == songId } }
        ?: data.stats.topArtists.firstNotNullOfOrNull { artist -> artist.topSong?.takeIf { it.id == songId } }
}

internal fun top20AnchorSpec(page: Int, data: RecapStoryData): Pair<Int, RecapTop20Kind>? = when (page) {
    P_ARTISTS, P_ARTIST -> if (data.stats.topArtists.isNotEmpty()) {
        R.string.rc_story_top20_artists_cta to RecapTop20Kind.Artists
    } else {
        null
    }
    P_SONGS, P_SONG, P_SONG_3, P_SONG_2 -> if (data.stats.topSongs.isNotEmpty()) {
        R.string.rc_story_top20_songs_cta to RecapTop20Kind.Songs
    } else {
        null
    }
    P_ALBUMS -> if (data.stats.topAlbums.isNotEmpty()) {
        R.string.rc_story_top20_albums_cta to RecapTop20Kind.Albums
    } else {
        null
    }
    else -> null
}

internal fun isKeySharePage(page: Int): Boolean = when (page) {
    P_FIRST_SONG,
    P_ARTIST,
    P_SONG,
    P_ALBUMS,
    P_GENRES,
    P_REPEAT -> true
    else -> false
}

@Composable
internal fun StoryNavCue(
    s: StoryState,
    hasTop20Anchor: Boolean,
    showShareButton: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val show by remember(s, hasTop20Anchor, showShareButton) {
        derivedStateOf { s.swipeOpen && s.page != P_END && s.collapse.value < 0.1f && !hasTop20Anchor && !showShareButton }
    }
    val alpha by animateFloatAsState(
        targetValue = if (show) 0.55f else 0f,
        animationSpec = tween(250),
        label = "recapNavCue",
    )
    if (alpha > 0.01f) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = modifier
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
                .graphicsLayer { this.alpha = alpha },
        ) {
            Text(
                text = stringResource(R.string.rc_story_nav_cue),
                style = recapBold(12f, tracking = 0.2f).copy(color = Color.White),
            )
            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Persistent elements

@Composable
internal fun StoryLogo(s: StoryState, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.small_icon),
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.45f),
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 24.dp, bottom = 14.dp)
            .size(22.dp, 24.dp)
            .graphicsLayer {
                alpha = (1f - s.collapse.value).coerceIn(0f, 1f)
            },
    )
}

/** Puts a fixed-size child at the parent's top-left so graphicsLayer translations are absolute. */
private fun Modifier.layoutAtOrigin(): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(p.width, p.height) { p.place(0, 0) }
    },
)

private const val AvatarBaseDp = 160

@Composable
internal fun StoryAvatar(s: StoryState, data: RecapStoryData) {
    val topInsetDp = storyTopSafeInset()
    val isRestingTopBar by remember(s) {
        derivedStateOf {
            s.page != -1 &&
                s.page != P_HEY &&
                s.page != P_JOURNEY &&
                s.page != P_MINUTES_CASCADE &&
                s.page != P_FIRST_SONG &&
                s.page != P_MONTH &&
                s.page != P_WEEKDAY &&
                s.page != P_RHYTHM &&
                s.page != P_HABITS
        }
    }
    val restBlend = animateFloatAsState(
        targetValue = if (isRestingTopBar) 1f else 0f,
        animationSpec = tween(durationMillis = 850, easing = Emphasized),
        label = "recapAvatarRest",
    )
    Box(
        modifier = Modifier
            .requiredSize(AvatarBaseDp.dp)
            .layoutAtOrigin()
            .graphicsLayer {
                val base = AvatarBaseDp.dp.toPx()
                val restD = 38.dp.toPx()
                val restX = 20.dp.toPx() + restD / 2f
                val restY = (topInsetDp + 39.dp).toPx()
                val w = (restBlend.value * (1f - s.collapse.value)).coerceIn(0f, 1f)
                val x = lerpF(s.avX.value, restX, w)
                val y = lerpF(s.avY.value, restY, w)
                val d = lerpF(s.avD.value, restD, w)
                translationX = x - base / 2f
                translationY = y - base / 2f
                val k = d / base * s.avPop.value
                scaleX = k
                scaleY = k
                alpha = s.avAlpha.value
            }
            .drawBehind {
                val ring = lerp(Color.White, Color(0xFF626262), s.avRing.value)
                drawCircle(ring, alpha = s.avRingAlpha.value)
            }
            .padding((AvatarBaseDp * 0.075f).dp)
            .clip(CircleShape)
            .background(Color(0xFFE8E8E8)),
        contentAlignment = Alignment.Center,
    ) {
        if (data.photo != null) {
            AsyncImage(
                model = data.photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = data.name.first().uppercase(),
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 64.sp,
                color = Color(0xFF2C2C2E),
            )
        }
    }
}

@Composable
internal fun StoryBottomBar(
    s: StoryState,
    data: RecapStoryData,
    showShareButton: Boolean,
    anchorSpec: Pair<Int, RecapTop20Kind>?,
    visibleAnchorSpec: Pair<Int, RecapTop20Kind>?,
    onShareClick: () -> Unit,
    onSelectTop20: (RecapTop20Kind) -> Unit,
    onLogoHeightChanged: (Int) -> Unit,
    onShareHeightChanged: (Int) -> Unit,
    onTop20HeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        StoryLogo(
            s = s,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .onSizeChanged { onLogoHeightChanged(it.height) },
        )
        if (showShareButton && visibleAnchorSpec != null) {
            val count = top20Count(visibleAnchorSpec.second, data)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(start = 56.dp),
            ) {
                SharePillButton(
                    onClick = onShareClick,
                    compact = true,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                        .onSizeChanged { onShareHeightChanged(it.height) },
                )
                RecapTop20Anchor(
                    label = stringResource(visibleAnchorSpec.first, count),
                    onClick = { onSelectTop20(visibleAnchorSpec.second) },
                    modifier = Modifier.onSizeChanged { onTop20HeightChanged(it.height) },
                )
            }
        } else {
            if (showShareButton) {
                SharePillButton(
                    onClick = onShareClick,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                        .onSizeChanged { onShareHeightChanged(it.height) },
                )
            } else {
                StoryNavCue(
                    s = s,
                    hasTop20Anchor = anchorSpec != null,
                    showShareButton = false,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            if (visibleAnchorSpec != null) {
                val count = top20Count(visibleAnchorSpec.second, data)
                RecapTop20Anchor(
                    label = stringResource(visibleAnchorSpec.first, count),
                    onClick = { onSelectTop20(visibleAnchorSpec.second) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .onSizeChanged { onTop20HeightChanged(it.height) },
                )
            }
        }
    }
}
