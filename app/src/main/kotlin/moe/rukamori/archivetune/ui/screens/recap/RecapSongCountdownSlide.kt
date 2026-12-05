// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
