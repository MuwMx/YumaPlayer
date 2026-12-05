// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.player.canvas.ui.CanvasArtworkPlayer
import java.time.Month
import java.time.format.TextStyle
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Songs: the tilted grid, then "Hear the melody..", then the #1 song

private const val GridTilt = -30f

private const val GridCols = 2
private const val GridRows = 4

@Composable
internal fun SongSequence(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val grid = s.pages[P_SONGS]
    val melody = s.pages[P_MELODY]
    val songPage = s.pages[P_SONG]
    val songs = data.songs
    val hero = data.heroSong ?: return
    val canvasUrl = data.canvasUrls[hero.id]
    val hasCanvas = !canvasUrl.isNullOrBlank()
    val n = songs.size.coerceAtLeast(1)
    val density = LocalDensity.current
    val cover = geo.dp(163f)
    val colPitch = geo.dp(184f)
    val rowPitch = geo.dp(184f)
    val coverDp = with(density) { cover.toDp() }
    val driftPx = geo.dp(150f)
    val cx = geo.width / 2f
    val cy = geo.height / 2f
    val rad = Math.toRadians(GridTilt.toDouble())
    val cosT = cos(rad).toFloat()
    val sinT = sin(rad).toFloat()

    // grid space -> screen, about the screen centre
    fun columnEnter(c: Int): Float = easeOutCubic(stagger(grid.enter.value, c + GridCols, 2 * GridCols + 1, length = 0.7f))

    fun column(c: Int): Float {
        val dir = if (c % 2 == 0) -1f else 1f
        return dir * driftPx * (s.gridDrift.value - 1f) + (1f - columnEnter(c)) * dir * geo.height * 1.3f
    }

    // and the whole grid slides in from the right while the artist page slides off to the left
    fun enterX(c: Int): Float = (1f - columnEnter(c)) * geo.width * 1.1f
    val enterAlpha = easeOutCubic((grid.enter.value / 0.28f).coerceIn(0f, 1f))

    val centerSize = (geo.width * 0.66f).coerceIn(geo.dp(236f), geo.dp(288f))
    val songTargetSize = if (hasCanvas) geo.dp(144f) else geo.dp(212f)
    val melodyCx = geo.width - geo.dp(42f) - songTargetSize / 2f
    val melodyCy = geo.fy(246f) + centerSize / 2f
    val songCy = geo.fy(151f) + songTargetSize / 2f

    Box(modifier = Modifier
        .fillMaxSize()
        .zoomBlurOut { songPage.exit.value }) {
        if (hasCanvas) {
            val canvasBackdropAlpha = {
                easeOutCubic(s.heroCover.value) * (1f - easeInCubic(songPage.exit.value))
            }
            CanvasArtworkPlayer(
                primaryUrl = canvasUrl,
                fallbackUrl = null,
                isPlaying = !s.isPaused && !s.sheetOpen,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = canvasBackdropAlpha()
                    },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = canvasBackdropAlpha()
                    }
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.42f),
                            0.5f to Color.Black.copy(alpha = 0.22f),
                            1.0f to Color.Black.copy(alpha = 0.82f),
                        ),
                    ),
            )
        }
        if (visible(grid)) {
            for (c in -GridCols..GridCols) {
                for (r in -GridRows..GridRows) {
                    if (c == 0 && r == 0) continue
                    val slot = (c + GridCols) * (2 * GridRows + 1) + (r + GridRows)
                    val song = songs[Math.floorMod(slot - (GridCols * (2 * GridRows + 1) + GridRows), n)]
                    key(c, r) {
                        Picture(
                            url = song.thumbnailUrl,
                            size = 360,
                            shape = RoundedCornerShape(26.dp),
                            modifier =
                                Modifier
                                    .requiredSize(coverDp)
                                    .at(0f, 0f)
                                    .graphicsLayer {
                                        val pickEase = easeInOutCubic(s.gridPick.value)
                                        val zoomSpread = 1f + 0.18f * pickEase
                                        val gx = c * colPitch * zoomSpread
                                        val gy =
                                            ((r + if (c % 2 != 0) 0.5f else 0f) * rowPitch + column(
                                                c
                                            )) * zoomSpread
                                        translationX =
                                            cx + gx * cosT - gy * sinT - cover / 2f + enterX(c)
                                        translationY = cy + gx * sinT + gy * cosT - cover / 2f
                                        rotationZ = GridTilt
                                        // magnifying zoom: surrounding tiles dim and recede as #1 zooms in
                                        val dist = hypot(c.toFloat(), r.toFloat()) / 5f
                                        val p =
                                            ((s.gridPick.value - (1f - dist) * 0.35f) / 0.65f).coerceIn(
                                                0f,
                                                1f
                                            )
                                        val k = 1f - 0.25f * easeInCubic(p)
                                        scaleX = k
                                        scaleY = k
                                        alpha = enterAlpha * (1f - p) * (1f - 0.55f * pickEase)
                                    },
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(with(density) { (geo.height - geo.fy(490f)).toDp() })
                    .graphicsLayer {
                        alpha = easeOutCubic(grid.enter.value) * (1f - easeInCubic(grid.exit.value))
                    }
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.38f to Color.Black.copy(alpha = 0.62f),
                            1.0f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .at(geo.inset, geo.fy(628f))
                    .padding(end = 36.dp),
            ) {
                Text(
                    stringResource(R.string.rc_story_might_recognize),
                    style = recapBold(40f, lineHeight = 42f),
                    modifier = Modifier.lineMotion(grid, 0, 2, enterFromDp = 120f),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.rc_story_which_one),
                    style = recapBold(24f),
                    modifier = Modifier.lineMotion(grid, 1, 2, enterFromDp = 120f),
                )
            }
        }

        if (visible(melody)) {
            Text(
                stringResource(R.string.rc_story_hear_melody),
                style = recapBold(34f, lineHeight = 37f),
                textAlign = TextAlign.End,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .at(0f, geo.top + geo.dp(80f))
                        .padding(end = 42.dp)
                        .lineMotion(melody, 0, 2, enterFromDp = 90f, exitToDp = 60f),
            )
            Text(
                stringResource(R.string.rc_story_title_by, hero.title, hero.artistName),
                style = recapBold(30f, lineHeight = 34f),
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .at(0f, melodyCy + centerSize / 2f + geo.dp(22f))
                        .padding(horizontal = 36.dp)
                        .lineMotion(melody, 1, 2, enterFromDp = 90f, exitToDp = 60f),
            )
        }

        if (visible(songPage)) SongReveal(s, hero, songPage, melodyCx, songCy, songTargetSize, hasCanvas = hasCanvas, isYear = data.stats.range.kind == StatsRange.Kind.Year)

        // the hero cover: picked from the grid, then the melody cover, then up to the song page
        Picture(
            url = hero.thumbnailUrl,
            size = 544,
            shape = RoundedCornerShape(30.dp),
            modifier =
                Modifier
                    .requiredSize(with(density) { songTargetSize.toDp() })
                    .at(0f, 0f)
                    .graphicsLayer {
                        val m = s.heroCover.value
                        val u = s.heroCoverUp.value
                        val gy = column(0)
                        val gridCx = cx - gy * sinT
                        val gridCy = cy + gy * cosT
                        val pickZoom = 1f + 0.28f * easeOutCubic(s.gridPick.value)
                        val melodyTargetSize = lerpF(centerSize, songTargetSize, u)
                        val size = lerpF(cover * pickZoom, melodyTargetSize, m)
                        val x = lerpF(gridCx, lerpF(cx, melodyCx, u), m)
                        val y = lerpF(lerpF(gridCy, melodyCy, m), songCy, u)
                        translationX = x - songTargetSize / 2f + enterX(0) * (1f - m)
                        translationY = y - songTargetSize / 2f
                        scaleX = size / songTargetSize
                        scaleY = size / songTargetSize
                        rotationZ = GridTilt * (1f - m)
                        alpha = maxOf(
                            m,
                            easeOutCubic(
                                stagger(
                                    grid.enter.value,
                                    GridCols,
                                    2 * GridCols + 1,
                                    length = 0.7f
                                )
                            )
                        )
                    },
        )
    }
}

@Composable
private fun SongReveal(
    s: StoryState,
    hero: RecapSong,
    anim: PageAnim,
    coverCx: Float,
    coverCy: Float,
    coverSize: Float,
    hasCanvas: Boolean,
    isYear: Boolean,
) {
    val geo = s.geo
    val density = LocalDensity.current
    val drag = { s.dragX }
    val n = 4
    val discD = if (hasCanvas) geo.dp(112f) else geo.dp(160f)
    val discEndCx = geo.dp(47f) + discD / 2f
    val discEndCy = geo.fy(176f) + discD / 2f
    // the artist slides out from behind the cover (it's composed first, so it sits underneath)
    Picture(
        url = hero.artistThumbnailUrl ?: hero.thumbnailUrl,
        size = 400,
        shape = CircleShape,
        modifier =
            Modifier
                .requiredSize(with(density) { discD.toDp() })
                .at(0f, 0f)
                .graphicsLayer {
                    val e = easeOutCubic(stagger(anim.enter.value, 0, n, length = 0.6f))
                    translationX = lerpF(coverCx, discEndCx, e) - discD / 2f + drag()
                    translationY = lerpF(coverCy, discEndCy, e) - discD / 2f
                    val k = 0.75f + 0.25f * e
                    scaleX = k
                    scaleY = k
                    alpha = (e * 3f).coerceAtMost(1f) * 0.9f
                },
    )
    Text(
        stringResource(R.string.rc_story_title_by, hero.title, hero.artistName),
        style = recapBold(22f, lineHeight = 26f),
        textAlign = TextAlign.End,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, coverCy + coverSize / 2f + geo.dp(14f))
                .padding(start = 80.dp, end = 42.dp)
                .lineMotion(anim, 1, n, enterFromDp = -60f, drag = drag),
    )
    Column(modifier = Modifier
        .at(geo.dp(33f), geo.fy(456f))
        .padding(end = 36.dp)) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 2, n, drag = drag)) {
            OdometerText("${hero.plays}", recapBold(46f), progress = { stagger(anim.enter.value, 2, n) })
            Text(" " + stringResource(R.string.rc_story_plays_bang), style = recapBold(46f))
        }
        Text(
            stringResource(if (isYear) R.string.rc_story_favourite_song_year else R.string.rc_story_favourite_song),
            style = recapBold(26f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.72f)),
            modifier = Modifier
                .padding(top = 2.dp)
                .lineMotion(anim, 3, n, drag = drag),
        )
    }
}

@Composable
internal fun SongCountdownPage(
    s: StoryState,
    data: RecapStoryData,
    rank: Int,
    bottomInsetDp: Dp = 0.dp,
) {
    val song = data.songs.getOrNull(rank - 1) ?: return
    val pageId = when (rank) {
        3 -> P_SONG_3
        else -> P_SONG_2
    }
    val geo = s.geo
    val anim = s.pages[pageId]
    val drag = { s.dragX }
    val canvasUrl = data.canvasUrls[song.id]
    val hasCanvas = !canvasUrl.isNullOrBlank()
    val n = 4

    Box(
        modifier = Modifier
            .fillMaxSize()
            .slideAway { anim.exit.value },
    ) {
        if (hasCanvas) {
            CanvasArtworkPlayer(
                primaryUrl = canvasUrl,
                fallbackUrl = null,
                isPlaying = !s.isPaused && !s.sheetOpen,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = easeOutCubic(anim.enter.value) * (1f - easeInCubic(anim.exit.value))
                    },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.42f),
                            0.22f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.72f to Color.Black.copy(alpha = 0.68f),
                            1.0f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
        }

        val playsLabel = pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays)
            .replace(song.plays.toString(), "")
            .trim()
        val locale = LocalConfiguration.current.locales[0] ?: LocalLocale.current.platformLocale
        val highlightText = when {
            song.peakDayPlays > 1 -> stringResource(R.string.rc_story_countdown_peak_day, song.peakDayPlays)
            song.peakMonth != null -> {
                val monthName = Month.of(song.peakMonth.coerceIn(1, 12))
                    .getDisplayName(TextStyle.FULL, locale)
                stringResource(R.string.rc_story_countdown_peak_month, monthName)
            }
            else -> null
        }

        val topInsetDp = with(LocalDensity.current) { (geo.top + geo.dp(74f)).toDp() }
        if (hasCanvas) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 32.dp, end = 32.dp),
            ) {
                val isCompact = maxHeight < 520.dp
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .lineMotion(anim, 0, n, drag = drag),
                ) {
                    Text(
                        text = stringResource(R.string.rc_story_songs_label),
                        style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.rc_story_countdown_rank, rank),
                        style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.78f)),
                        textAlign = TextAlign.Center,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(top = 32.dp),
                ) {
                    val titleMaxSp = if (isCompact) 32f else 38f
                    BasicText(
                        text = song.title,
                        style = recapBold(
                            titleMaxSp,
                            lineHeight = if (isCompact) 36f else 42f,
                            tracking = -1.4f,
                        ).copy(textAlign = TextAlign.Center),
                        maxLines = 2,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = titleMaxSp.sp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .lineMotion(anim, 2, n, drag = drag),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = song.artistName,
                        style = recapBold(if (isCompact) 17f else 20f).copy(color = Color.White.copy(alpha = 0.78f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
                    )
                    Spacer(Modifier.height(if (isCompact) 14.dp else 20.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
                    ) {
                        OdometerText(
                            text = "${song.plays}",
                            style = recapBold(if (isCompact) 44f else 52f),
                            progress = { stagger(anim.enter.value, 3, n) },
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "$playsLabel!",
                            style = recapBold(if (isCompact) 20f else 24f),
                            modifier = Modifier.padding(bottom = if (isCompact) 6.dp else 8.dp),
                        )
                    }
                    if (highlightText != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = highlightText,
                            style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.74f)),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
                        )
                    }
                }
            }
        } else {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp),
            ) {
                val coverCap = (maxHeight * 0.42f).coerceIn(180.dp, 280.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                    ) {
                        Text(
                            text = stringResource(R.string.rc_story_songs_label),
                            style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.rc_story_countdown_rank, rank),
                            style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.78f)),
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    RecapSpotlightCard(
                        coverUrl = song.thumbnailUrl,
                        title = song.title,
                        subtitle = song.artistName,
                        maxCoverHeight = coverCap,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationX = drag() },
                        coverModifier = Modifier.lineMotion(anim, 1, n),
                        titleModifier = Modifier.lineMotion(anim, 2, n),
                        subtitleModifier = Modifier.lineMotion(anim, 2, n),
                        titleAlignment = TextAlign.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        footer = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.lineMotion(anim, 3, n),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    OdometerText(
                                        text = "${song.plays}",
                                        style = recapBold(44f),
                                        progress = { stagger(anim.enter.value, 3, n) },
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "$playsLabel!",
                                        style = recapBold(20f),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                                if (highlightText != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = highlightText,
                                        style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.74f)),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
