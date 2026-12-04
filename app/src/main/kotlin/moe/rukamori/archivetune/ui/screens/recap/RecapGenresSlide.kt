// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun GenresReelPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
) {
    val genres = data.genres
    if (genres.isEmpty()) return
    val geo = s.geo
    val anim = s.pages[P_GENRES]
    val drag = { s.dragX }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val n = 4

    val reelStyle = remember {
        recapBold(44f, lineHeight = 48f, tracking = -1.6f, weight = FontWeight.ExtraBold)
    }
    val measuredNames = remember(genres, reelStyle) {
        genres.map { measurer.measure(it.name, reelStyle, softWrap = false, maxLines = 1) }
    }
    val spins = remember(measuredNames.size) {
        (measuredNames.size * 2 + 3).coerceAtLeast(9)
    }
    val ringCovers = remember(data.artists, data.songs) {
        (data.artists.mapNotNull { it.thumbnailUrl } + data.songs.mapNotNull { it.thumbnailUrl })
            .distinct()
            .take(8)
    }
    val stackCovers = remember(ringCovers) { ringCovers.take(4) }
    val topFive = remember(genres) { genres.take(5) }
    val topOffsetDp = with(density) { (geo.top + geo.dp(82f)).toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 14.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.rc_story_genres_label),
                    style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.rc_story_genres_title),
                    style = recapBold(28f, lineHeight = 32f),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(10.dp))
                // Vertical slot-machine reel landing on the #1 genre (index 0)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .graphicsLayer {
                            val p = (anim.enter.value / 0.72f).coerceIn(0f, 1f)
                            val speed = (1f - p) * (1f - p)
                            val blurPx = (speed * 14f).coerceIn(0f, 16f)
                            renderEffect = if (blurPx > 0.6f) BlurEffectCache.get(blurPx) else null
                        }
                        .drawBehind {
                            val p = (anim.enter.value / 0.72f).coerceIn(0f, 1f)
                            val landed = ((anim.enter.value - 0.64f) / 0.24f).coerceIn(0f, 1f)
                            val u = -spins * (1f - easeOutCubic(p))
                            val gapPx = 56.dp.toPx()
                            val baselineY = size.height * 0.72f
                            val first = floor(u - (size.height - baselineY) / gapPx).toInt() - 1
                            val last = ceil(u + baselineY / gapPx).toInt() + 1
                            for (i in first..last) {
                                val alpha = if (i == 0) lerpF(0.55f, 1f, landed) else 0.45f * (1f - landed)
                                if (alpha <= 0.005f) continue
                                val layout = measuredNames[Math.floorMod(i, measuredNames.size)]
                                val y = baselineY + (u - i) * gapPx - layout.firstBaseline
                                drawText(layout, topLeft = Offset(0f, y), alpha = alpha)
                            }
                        },
                )
            }

            if (ringCovers.isNotEmpty()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationX = drag() },
                ) {
                    val cardSize = (maxWidth * 0.42f).coerceIn(104.dp, 152.dp)
                    val stageHeight = cardSize + 24.dp
                    val step = if (stackCovers.size > 1) (maxWidth - cardSize) / (stackCovers.size - 1) else 0.dp
                    val maxWidthPx = with(density) { maxWidth.toPx() }
                    val stageHeightPx = with(density) { stageHeight.toPx() }
                    val ringCenterX = maxWidthPx / 2f
                    val ringCenterY = stageHeightPx / 2f
                    val minDimPx = minOf(maxWidthPx, stageHeightPx)
                    val ringRadius = minDimPx * 0.40f
                    val ringCoverDp = with(density) { (minDimPx * 0.34f).toDp() }
                    val ringCoverPx = with(density) { ringCoverDp.toPx() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(stageHeight),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        // Orbiting ring of cover thumbnails while the reel spins, zooming outward before the stack arrives
                        val ringCount = ringCovers.size
                        ringCovers.forEachIndexed { idx, url ->
                            Picture(
                                url = url,
                                size = 320,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .size(ringCoverDp)
                                    .graphicsLayer {
                                        val progress = anim.enter.value
                                        val enter = easeOutCubic(((progress - 0.02f * idx) / 0.26f).coerceIn(0f, 1f))
                                        val zoom = easeInCubic(((progress - 0.54f) / 0.26f).coerceIn(0f, 1f))
                                        val ringAlpha = enter * (1f - ((zoom - 0.45f) / 0.55f).coerceIn(0f, 1f))
                                        if (ringAlpha <= 0.005f) {
                                            alpha = 0f
                                            return@graphicsLayer
                                        }
                                        val angle = 2f * PI.toFloat() * idx / ringCount + progress * 2.6f - PI.toFloat() / 2f
                                        val r = lerpF(ringRadius * 0.45f, ringRadius, enter) * (1f + 3.0f * zoom)
                                        val sc = lerpF(0.65f, 1f, enter) * (1f + 1.8f * zoom)
                                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                                        scaleX = sc
                                        scaleY = sc
                                        translationX = ringCenterX + r * cos(angle) - ringCoverPx / 2f
                                        translationY = ringCenterY + r * sin(angle) - ringCoverPx / 2f
                                        alpha = ringAlpha
                                        val blurPx = ((1f - enter) * 10f + zoom * 18f).coerceIn(0f, 20f)
                                        renderEffect = if (blurPx > 0.6f) BlurEffectCache.get(blurPx) else null
                                    }
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
                            )
                        }

                        // Stacked cover cards transitioning in above GENRE MIX once the orbital ring zooms out
                        stackCovers.forEachIndexed { idx, url ->
                            val tilt = when (idx % 4) {
                                0 -> -7f
                                1 -> 5f
                                2 -> -4f
                                else -> 6f
                            }
                            Picture(
                                url = url,
                                size = 360,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .padding(start = step * idx)
                                    .size(cardSize)
                                    .graphicsLayer {
                                        val cardT = easeOutCubic(((anim.enter.value - 0.68f - idx * 0.04f) / 0.24f).coerceIn(0f, 1f))
                                        alpha = cardT
                                        val slideOffset = 1f - cardT
                                        translationX = -slideOffset * maxWidthPx * 0.24f
                                        translationY = -slideOffset * stageHeightPx * 0.22f
                                        val sc = lerpF(0.84f, 1f, cardT)
                                        scaleX = sc
                                        scaleY = sc
                                        rotationZ = tilt
                                        val blurPx = (slideOffset * 14f).coerceIn(0f, 16f)
                                        renderEffect = if (blurPx > 0.6f) BlurEffectCache.get(blurPx) else null
                                    }
                                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(20.dp)),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lineMotion(anim, 2, n, enterFromDp = 50f, drag = drag)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.rc_story_genres_breakdown),
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.68f)),
                )
                val maxFraction = topFive.firstOrNull()?.fraction?.coerceAtLeast(0.01f) ?: 1f
                topFive.forEachIndexed { idx, genre ->
                    val pct = (genre.fraction * 100f).roundToInt().coerceAtLeast(1)
                    val barTarget = (genre.fraction / maxFraction).coerceIn(0.08f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${idx + 1}. ${genre.name}",
                                style = recapBold(14f, lineHeight = 16f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$pct%",
                                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .drawWithCache {
                                        onDrawBehind {
                                            val fill = easeOutCubic(((anim.enter.value - 0.35f) / 0.55f).coerceIn(0f, 1f))
                                            val w = size.width * barTarget * fill
                                            if (w > 0f) {
                                                drawRoundRect(
                                                    color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.65f),
                                                    size = Size(w, size.height),
                                                    cornerRadius = CornerRadius(size.height / 2f),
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
    }
}
