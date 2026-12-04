// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.AsyncImage
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import moe.rukamori.archivetune.ui.player.canvas.ui.CanvasArtworkPlayer
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize

// ---------------------------------------------------------------------------------------------
// Artists: the slot machine, then the reveal

@Composable
internal fun ArtistSequence(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
    bottomInsetDp: Dp = 0.dp,
) {
    val geo = s.geo
    val spinAnim = s.pages[P_ARTISTS]
    val reveal = s.pages[P_ARTIST]
    val artists = data.artists
    val hero = data.heroArtist ?: return
    val n = artists.size.coerceAtLeast(1)
    val heroIndex = 3 * n
    val d = geo.dp(229f)
    val pitch = geo.dp(254f)
    val colCx = geo.width / 2f + d / 2f
    val heroEndD = (geo.width * 0.36f).coerceIn(geo.dp(116f), geo.dp(156f))
    val heroEndCx = geo.dp(40f) + heroEndD / 2f
    val heroEndCy = geo.fy(381f) + heroEndD / 2f
    val density = LocalDensity.current
    val discDp = with(density) { d.toDp() }

    fun heroCenter(): FloatArray {
        val m = s.heroArtist.value
        val startCy = geo.height / 2f + (heroIndex - s.spin.value) * pitch
        return floatArrayOf(lerpF(colCx, heroEndCx, m), lerpF(startCy, heroEndCy, m), lerpF(d, heroEndD, m))
    }

    // the artist page leaves sliding left, every piece of it; the covers come in from the right
    Box(modifier = Modifier
        .fillMaxSize()
        .slideAway { reveal.exit.value }) {
        if (visible(spinAnim)) {
            Text(
                stringResource(R.string.rc_story_again),
                style = recapBold(48f, lineHeight = 46f),
                modifier = Modifier
                    .at(geo.inset, geo.top + geo.dp(118f))
                    .lineMotion(spinAnim, 0, 2, exitToDp = -140f),
            )
            Text(
                stringResource(R.string.rc_story_this_artist),
                style = recapBold(62f, lineHeight = 58f),
                modifier = Modifier
                    .at(geo.inset, geo.fy(578f))
                    .lineMotion(spinAnim, 1, 2, exitToDp = -140f),
            )
            // the column, endlessly climbing; the hero slot is drawn on its own below
            val first by remember { derivedStateOf { floor(s.spin.value).toInt() - 3 } }
            for (j in first..first + 6) {
                if (j == heroIndex) continue
                key(j) {
                    val artist = artists[Math.floorMod(j, n)]
                    Picture(
                        url = artist.thumbnailUrl,
                        size = 544,
                        shape = CircleShape,
                        modifier =
                            Modifier
                                .requiredSize(discDp)
                                .at(0f, 0f)
                                .graphicsLayer {
                                    val e = easeOutCubic(spinAnim.enter.value)
                                    val x = easeInCubic(spinAnim.exit.value)
                                    translationX =
                                        colCx - d / 2f + (1f - e) * geo.dp(120f) + x * geo.width * 0.6f
                                    translationY =
                                        geo.height / 2f + (j - s.spin.value) * pitch - d / 2f
                                    alpha = e * (1f - x)
                                },
                    )
                }
            }
        }

        // the highlight: rings breaking out of the chosen circle
        Spacer(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val g = s.spinGlow.value
                        if (g <= 0f || g >= 1f || s.heroArtist.value > 0.6f) return@drawBehind
                        val c = heroCenter()
                        for (k in 0 until 3) {
                            val t = ((g - k * 0.16f) / 0.68f).coerceIn(0f, 1f)
                            if (t <= 0f || t >= 1f) continue
                            drawCircle(
                                Color.White,
                                radius = c[2] / 2f * (1f + 0.9f * easeOutCubic(t)),
                                center = Offset(c[0], c[1]),
                                style = Stroke(width = geo.dp(5f) * (1f - t) + 1f),
                                alpha = 0.7f * (1f - t),
                            )
                        }
                    },
        )

        if (visible(reveal)) {
            ArtistReveal(
                s = s,
                data = data,
                hero = hero,
                anim = reveal,
                cx = heroEndCx,
                cy = heroEndCy,
                d = heroEndD,
                time = time,
                isYear = data.stats.range.kind == StatsRange.Kind.Year,
                bottomInsetDp = bottomInsetDp,
            )
        }

        // the hero itself
        Picture(
            url = hero.thumbnailUrl,
            size = 544,
            shape = CircleShape,
            modifier =
                Modifier
                    .requiredSize(discDp)
                    .at(0f, 0f)
                    .graphicsLayer {
                        val c = heroCenter()
                        val pulse = 1f + 0.07f * sin(
                            PI.toFloat() * s.spinGlow.value.coerceIn(
                                0f,
                                0.5f
                            ) * 2f
                        )
                        val k = c[2] / d * pulse
                        translationX =
                            c[0] - d / 2f + (1f - easeOutCubic(spinAnim.enter.value)) * geo.dp(120f)
                        translationY = c[1] - d / 2f
                        scaleX = k
                        scaleY = k
                        alpha = easeOutCubic(spinAnim.enter.value)
                    },
        )
    }
}

@Composable
private fun ArtistReveal(
    s: StoryState,
    data: RecapStoryData,
    hero: RecapArtist,
    anim: PageAnim,
    cx: Float,
    cy: Float,
    d: Float,
    time: RecapTime,
    isYear: Boolean,
    bottomInsetDp: Dp = 0.dp,
) {
    val geo = s.geo
    val drag = { s.dragX }
    val n = 6
    val density = LocalDensity.current
    val song = hero.topSong

    Column(modifier = Modifier
        .at(geo.inset, geo.top + geo.dp(92f))
        .padding(end = 36.dp)) {
        Text(
            stringResource(R.string.rc_story_recognize_artist),
            style = recapBold(34f, lineHeight = 37f),
            modifier = Modifier.lineMotion(anim, 0, n, enterFromDp = 90f, drag = drag),
        )
        Text(
            stringResource(if (isYear) R.string.rc_story_favorite_artist_year else R.string.rc_story_favorite_artist),
            style = recapBold(26f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.72f)),
            modifier = Modifier
                .padding(top = 4.dp)
                .lineMotion(anim, 1, n, enterFromDp = 90f, drag = drag),
        )
    }

    // the most played song slides out from behind the photo, tilted, with its label
    if (song != null) {
        val coverD = d * 0.62f
        val endCx = cx + coverD
        val endCy = cy - coverD * 0.75f
        Picture(
            url = song.thumbnailUrl,
            size = 240,
            shape = RoundedCornerShape(16.dp),
            modifier =
                Modifier
                    .requiredSize(with(density) { coverD.toDp() })
                    .at(0f, 0f)
                    .graphicsLayer {
                        val t = stagger(anim.enter.value, 2, n)
                        val e = easeOutCubic(t)
                        translationX = lerpF(cx, endCx, e) - coverD / 2f + drag()
                        translationY = lerpF(cy, endCy, e) - coverD / 2f
                        rotationZ = CoverTilt * e
                        val k = 0.85f + 0.15f * e
                        scaleX = k
                        scaleY = k
                        alpha = (t * 2.5f).coerceAtMost(1f)
                    },
        )
        // the label sits off the cover's right edge, turned with it: the cover's own corner,
        // rotated the same way, is where it starts
        val turn = Math.toRadians(CoverTilt.toDouble())
        val ax = coverD / 2f + geo.dp(10f)
        val ay = -coverD / 2f + geo.dp(2f)
        val labelX = endCx + ax * cos(turn).toFloat() - ay * sin(turn).toFloat()
        val labelY = endCy + ax * sin(turn).toFloat() + ay * cos(turn).toFloat()
        Column(
            modifier =
                Modifier
                    .at(labelX, labelY)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        rotationZ = CoverTilt
                        val e = easeOutCubic(stagger(anim.enter.value, 3, n))
                        alpha = e
                        // slides out along its own line, from the cover
                        val back = (1f - e) * geo.dp(24f)
                        translationX = -back * cos(turn).toFloat() + drag()
                        translationY = -back * sin(turn).toFloat()
                    },
        ) {
            Text(song.title, style = recapBold(12f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp))
            Text(pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays), style = recapBold(12f))
        }
    }

    val palette = remember(s.paletteTo) { s.paletteTo.textColors() }
    val topOffsetDp = with(density) { (cy + d / 2f + geo.dp(10f)).toDp() }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 12.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 36.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                BasicText(
                    text = hero.name,
                    style = recapBold(64f, lineHeight = 66f, tracking = -2.6f),
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 64.sp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .lineMotion(anim, 4, n, enterFromDp = 90f, drag = drag)
                            .gradientToWhite(
                                colors = { palette },
                                whiteness = {
                                    ((anim.enter.value - 0.62f) / 0.38f).coerceIn(
                                        0f,
                                        1f
                                    )
                                },
                                time = time,
                            ),
                )
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 5, n, enterFromDp = 90f, drag = drag)) {
                OdometerText("${hero.plays}", recapBold(26f), progress = { stagger(anim.enter.value, 5, n) })
                Text(" " + stringResource(R.string.rc_story_x_plays), style = recapBold(26f))
            }
        }
        ArtistDeckSection(
            s = s,
            data = data,
            anim = anim,
            drag = drag,
            heroCx = cx,
            heroCy = cy,
            heroD = d,
        )
    }
}

@Composable
internal fun ArtistDeckSection(
    s: StoryState,
    data: RecapStoryData,
    anim: PageAnim,
    drag: () -> Float,
    heroCx: Float = 0f,
    heroCy: Float = 0f,
    heroD: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val topFive = remember(data.stats.topArtists) { data.stats.topArtists.take(5) }
    if (topFive.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { topFive.size })
    val deviceTilt = rememberDeviceTilt(maxDegrees = 10f)

    LaunchedEffect(pagerState.isScrollInProgress) {
        s.isInteracting = pagerState.isScrollInProgress
    }
    DisposableEffect(Unit) {
        onDispose { s.isInteracting = false }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = drag() },
    ) {
        Text(
            text = stringResource(R.string.rc_story_artist_deck_label),
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            modifier = Modifier
                .padding(horizontal = 36.dp)
                .lineMotion(anim, 5, 6, enterFromDp = 90f),
        )
        Spacer(Modifier.height(8.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 36.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { idx ->
            val artist = topFive[idx]
            val shape = RoundedCornerShape(18.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val handOff = s.artistListHandOff.value
                        if (idx == 0) {
                            alpha = easeOutCubic((handOff * 1.4f).coerceIn(0f, 1f))
                        } else {
                            val itemProgress = ((handOff - idx * 0.12f) / 0.65f).coerceIn(0f, 1f)
                            val e = easeOutCubic(itemProgress)
                            translationX = (1f - e) * 180.dp.toPx()
                            alpha = e
                        }
                        rotationX = deviceTilt.rotationX
                        rotationY = deviceTilt.rotationY
                        cameraDistance = 14f * density
                    }
                    .background(Color.Black.copy(alpha = 0.36f), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (idx == 0) {
                    var avatarCx by remember { mutableFloatStateOf(0f) }
                    var avatarCy by remember { mutableFloatStateOf(0f) }
                    var avatarSizePx by remember { mutableFloatStateOf(0f) }
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                avatarSizePx = coords.size.width.toFloat()
                                avatarCx = pos.x + avatarSizePx / 2f
                                avatarCy = pos.y + coords.size.height / 2f
                            },
                    ) {
                        Picture(
                            url = artist.thumbnailUrl,
                            size = 160,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val handOff = s.artistListHandOff.value
                                    val t = easeOutCubic(handOff)
                                    if (heroD > 0f && avatarSizePx > 0f && t < 1f) {
                                        val scale = lerpF(heroD / avatarSizePx, 1f, t)
                                        translationX = (heroCx - avatarCx) * (1f - t)
                                        translationY = (heroCy - avatarCy) * (1f - t)
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (handOff * 3f).coerceIn(0f, 1f)
                                    }
                                },
                        )
                    }
                } else {
                    Picture(
                        url = artist.thumbnailUrl,
                        size = 160,
                        shape = CircleShape,
                        modifier = Modifier.size(46.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${idx + 1} · ${artist.name}",
                        style = recapBold(15f, lineHeight = 18f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val topTrack = artist.topSong?.title
                    if (!topTrack.isNullOrBlank()) {
                        Text(
                            text = topTrack,
                            style = recapBold(12f, lineHeight = 15f).copy(color = Color.White.copy(alpha = 0.68f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = formatHoursMinutes(artist.playTimeMs),
                    style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
                )
            }
        }
    }
}
