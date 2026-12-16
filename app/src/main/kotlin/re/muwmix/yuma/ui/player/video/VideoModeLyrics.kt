/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import re.muwmix.yuma.lyrics.model.LyricsEntry
import re.muwmix.yuma.ui.ParsedLyricsState
import re.muwmix.yuma.ui.component.lyrics.LocalParsedLyrics
import re.muwmix.yuma.ui.component.lyrics.LyricsEnhanced
import re.muwmix.yuma.ui.component.lyrics.YumaKaraokeSingleLine
import re.muwmix.yuma.ui.component.lyrics.YumaLyricsAlignment
import re.muwmix.yuma.ui.component.lyrics.YumaLyricsLine
import re.muwmix.yuma.ui.component.lyrics.YumaLyricsStyle
import re.muwmix.yuma.ui.component.lyrics.YumaLyricsTokens
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.yumaClickable

private val RegularBottom = 8.dp
private val ControlsLift = 54.dp
private const val CONTROLS_DIM = 0.55f
private const val SHADE_WIDTH = 0.62f
private const val SHADE_HEIGHT = 0.5f
private const val SHADE_ALPHA = 0.38f
private const val SHADE_MOVE_MS = 700
private const val LINE_CHANGE_MS = 520

internal val PaneListTop = 40.dp
private const val PANE_REST_FRACTION = 0.2f
private val PaneRestMin = 56.dp

internal fun paneRestingOffset(frame: VideoFrame): Dp =
    ((frame.height - PaneListTop) * PANE_REST_FRACTION).coerceAtLeast(PaneRestMin)

@Composable
internal fun VideoRegularLyrics(
    trackId: String,
    lyricsSyncOffset: Int,
    isPlaying: Boolean,
    frame: VideoFrame,
    state: VideoModeState,
    controls: () -> Float,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
) {
    val parsedLyricsFlow = LocalParsedLyrics.current
    val fallback = remember { MutableStateFlow(ParsedLyricsState()) }
    val parsed by (parsedLyricsFlow ?: fallback).collectAsStateWithLifecycle()

    val valid = trackId.isNotEmpty() && parsed.trackId == trackId && !parsed.isParsing && parsed.isSynced && parsed.entries.isNotEmpty()
    val lines = remember(valid, parsed.entries) { if (valid) parsed.entries.toVideoYumaLines() else emptyList() }
    var smoothMs by remember(trackId) { mutableLongStateOf(positionProvider()) }
    var frameNanos by remember(trackId) { mutableLongStateOf(0L) }

    LaunchedEffect(trackId, isPlaying, valid) {
        if (!valid) return@LaunchedEffect
        while (true) {
            withFrameNanos { nanos ->
                frameNanos = nanos
                smoothMs = positionProvider()
            }
        }
    }

    val adjustedMs = (smoothMs + lyricsSyncOffset).coerceAtLeast(0L)
    val activeIndex = remember(lines, adjustedMs) { findVideoLyricIndex(lines, adjustedMs) }
    val activeLine = lines.getOrNull(activeIndex)
    val nextStartSec = (lines.getOrNull(activeIndex + 1)?.timeMs ?: Long.MAX_VALUE) / 1000.0

    val flying = if (valid && state.paneContent == VideoPane.LYRICS && activeLine != null) activeIndex else -1
    SideEffect { state.flyingLine = flying }
    if (!valid) return

    val density = LocalDensity.current
    val paneTopPx = with(density) { (PaneListTop + paneRestingOffset(frame)).toPx() }
    val frameHeightPx = with(density) { frame.height.toPx() }
    val bottomPx = with(density) { RegularBottom.toPx() }
    val liftPx = with(density) { ControlsLift.toPx() }
    val paneLeftPx = with(density) { (frame.width - frame.paneWidth).toPx() }
    val startPadPx = with(density) { frame.edgeStart.toPx() }

    val shadeOn by animateFloatAsState(if (activeLine != null) 1f else 0f, tween(SHADE_MOVE_MS, easing = FastOutSlowInEasing), label = "videoLyricShade")
    val fontFamily = LocalArchiveTuneFontFamily.current
    val style = remember(fontFamily) {
        YumaLyricsStyle(18f / YumaLyricsTokens.Default.visual.baseFontSizeSp, YumaLyricsAlignment.Start, blurEnabled = false, showTranslation = true, showRomanization = true, textColor = Color.White, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val strength = shadeOn * (1f - smooth(state.pane.value * 1.6f))
                    if (strength < 0.01f || size.width <= 0f || size.height <= 0f) return@drawBehind
                    val radius = size.width * SHADE_WIDTH
                    if (radius <= 0f) return@drawBehind
                    val center = Offset(0f, size.height)
                    scale(scaleX = 1f, scaleY = size.height * SHADE_HEIGHT / radius, pivot = center) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color.Black.copy(alpha = SHADE_ALPHA * strength),
                                0.45f to Color.Black.copy(alpha = SHADE_ALPHA * 0.55f * strength),
                                1f to Color.Transparent,
                                center = center,
                                radius = radius,
                            ),
                            radius = radius,
                            center = center,
                        )
                    }
                },
        )
        if (activeLine != null) {
            AnimatedContent(
                targetState = activeLine,
                contentKey = { "${it.timeMs}:${it.text}" },
                transitionSpec = { videoLineChange() },
                contentAlignment = Alignment.BottomStart,
                label = "videoLyricLine",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(bottom = RegularBottom)
                    .graphicsLayer {
                        val p = state.pane.value
                        val c = controls()
                        val resting = 1f - (1f - CONTROLS_DIM) * c
                        if (state.flyingLine >= 0) {
                            val restTop = frameHeightPx - bottomPx - state.regularRowHeightPx
                            translationX = (paneLeftPx - startPadPx) * p
                            translationY = -liftPx * c * (1f - p) + (paneTopPx - restTop) * p
                            alpha = if (p >= 0.999f) 0f else resting + (1f - resting) * p
                        } else {
                            translationY = -liftPx * c
                            alpha = resting * (1f - smooth(p * 1.6f))
                        }
                    },
            ) { line ->
                Box(
                    modifier = Modifier
                        .padding(start = frame.edgeStart)
                        .width(frame.lineWidth)
                        .yumaClickable(pressedScale = 0.98f) { state.openPane(VideoPane.LYRICS) }
                        .clip(RoundedCornerShape(10.dp))
                        .onSizeChanged { state.regularRowHeightPx = it.height },
                ) {
                    YumaKaraokeSingleLine(
                        line = line,
                        nextLineStartSec = nextStartSec,
                        positionMsProvider = { adjustedMs },
                        style = style,
                        animFrameProvider = { frameNanos },
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

private fun videoLineChange(): ContentTransform {
    val slide = spring<IntOffset>(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow)
    val fade = tween<Float>(LINE_CHANGE_MS, easing = FastOutSlowInEasing)
    return ContentTransform(
        targetContentEnter = slideInVertically(slide) { it / 2 } + fadeIn(fade),
        initialContentExit = slideOutVertically(slide) { -it / 2 } + fadeOut(fade),
        sizeTransform = SizeTransform(clip = false),
    )
}

@Composable
internal fun VideoPaneLyrics(
    lyricsSyncOffset: Int,
    state: VideoModeState,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
) {
    LyricsEnhanced(
        sliderPositionProvider = { null },
        lyricsSyncOffset = lyricsSyncOffset,
        textColorOverride = Color.White,
        isReadyToParse = true,
        isLyricsVisible = state.paneMounted,
        modifier = modifier
            .fillMaxSize()
            .padding(top = PaneListTop, start = horizontalPadding, end = horizontalPadding)
            .graphicsLayer {
                val p = state.pane.value
                alpha = smooth(p)
                translationY = (1f - p) * 56.dp.toPx()
            },
    )
}

private fun List<LyricsEntry>.toVideoYumaLines(): List<YumaLyricsLine> = mapIndexed { index, entry ->
    val nextTime = getOrNull(index + 1)?.time ?: (entry.time + 5_000L)
    YumaLyricsLine(entry.time, nextTime.coerceAtLeast(entry.time + 200L), entry.text, romanizedText = entry.providerRomanizedText, translationText = entry.providerTranslationText)
}

private fun findVideoLyricIndex(lines: List<YumaLyricsLine>, positionMs: Long): Int {
    var found = -1
    for (i in lines.indices) if (lines[i].timeMs <= positionMs) found = i else break
    return found
}
