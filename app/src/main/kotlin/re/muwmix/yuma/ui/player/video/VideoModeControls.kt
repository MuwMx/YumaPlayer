/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.utils.resize

private val TopRow = 32.dp
private val TopButtonSize = 40.dp
private val TopButtonGap = 10.dp
private val ArtSize = 48.dp
private const val WATERMARK_SCALE = 28f / 48f
private const val WATERMARK_ALPHA = 0.6f

private val PlaySize = 64.dp
private val SkipSize = 44.dp
private val TransportGap = 52.dp
private val GlyphSize = 29.dp

@Composable
internal fun BoxScope.VideoTopBar(
    title: String,
    artist: String,
    thumbnailUrl: String,
    frame: VideoFrame,
    state: VideoModeState,
    controls: () -> Float,
    onClose: () -> Unit,
    onExitFullScreen: () -> Unit,
) {
    val visible by remember(controls) { derivedStateOf { controls() > 0.01f } }
    val buttonsWidth = TopButtonSize * 2 + TopButtonGap
    AsyncImage(
        model = thumbnailUrl.takeIf { it.isNotBlank() }?.resize(240, 240),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = frame.edgeStart, top = TopRow)
            .size(ArtSize)
            .graphicsLayer {
                val c = controls()
                val scale = WATERMARK_SCALE + (1f - WATERMARK_SCALE) * c
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = WATERMARK_ALPHA + (1f - WATERMARK_ALPHA) * c
            }
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.12f)),
    )
    Column(
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = frame.edgeStart + ArtSize + 14.dp, top = TopRow + 3.dp)
            .widthIn(max = (frame.width - frame.edgeStart - ArtSize - frame.edgeEnd - buttonsWidth - 40.dp).coerceAtLeast(80.dp))
            .graphicsLayer {
                val c = controls()
                alpha = c
                translationX = -(1f - c) * 12.dp.toPx()
            },
    ) {
        Text(
            text = title,
            color = Color.White,
            fontFamily = LocalArchiveTuneFontFamily.current,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = artist,
            color = Color.White.copy(alpha = 0.72f),
            fontFamily = LocalArchiveTuneFontFamily.current,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (visible) {
        fun guarded(action: () -> Unit): () -> Unit = { if (state.controlsShown) action() else state.toggleControls() }
        Row(
            horizontalArrangement = Arrangement.spacedBy(TopButtonGap),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = frame.edgeEnd, top = TopRow + 4.dp)
                .graphicsLayer { alpha = controls() },
        ) {
            TopButton(R.drawable.fullscreen_exit, stringResource(R.string.video_mode_exit_full_screen), guarded(onExitFullScreen))
            TopButton(R.drawable.close, stringResource(R.string.video_mode_close_player), guarded(onClose))
        }
    }
}

@Composable
private fun TopButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TopButtonSize)
            .semantics { contentDescription = label }
            .yumaClickable(pressedScale = 0.92f, onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50)),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun BoxScope.VideoTransport(
    state: VideoModeState,
    controls: () -> Float,
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val visible by remember(controls) { derivedStateOf { controls() > 0.01f } }
    if (!visible) return
    val haptics = LocalYumaHaptics.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(TransportGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                val c = controls()
                alpha = c
                val scale = 0.92f + 0.08f * c
                scaleX = scale
                scaleY = scale
            },
    ) {
        TransportButton(
            icon = R.drawable.skip_previous,
            label = stringResource(R.string.previous_track),
            size = SkipSize,
            background = null,
            onClick = {
                haptics.click()
                state.touched()
                onPrevious()
            },
        )
        TransportButton(
            icon = if (isPlaying) R.drawable.pause else R.drawable.play,
            label = stringResource(R.string.play_pause),
            size = PlaySize,
            background = Color.Black.copy(alpha = 0.36f),
            borderColor = Color.White.copy(alpha = 0.14f),
            pressedScale = 0.92f,
            onClick = {
                haptics.confirm()
                state.touched()
                onPlayPause()
            },
        )
        TransportButton(
            icon = R.drawable.skip_next,
            label = stringResource(R.string.next),
            size = SkipSize,
            background = null,
            onClick = {
                haptics.click()
                state.touched()
                onNext()
            },
        )
    }
}

@Composable
private fun TransportButton(
    icon: Int,
    label: String,
    size: Dp,
    background: Color?,
    borderColor: Color? = null,
    pressedScale: Float = 0.88f,
    onClick: () -> Unit,
) {
    val surface = if (background != null) {
        Modifier
            .clip(CircleShape)
            .background(background)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape) else Modifier)
    } else {
        Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = label }
            .yumaClickable(pressedScale = pressedScale, onClick = onClick)
            .then(surface),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(GlyphSize),
        )
    }
}
