/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.player.lyrics_0

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ShowLyricsPlayerControlsKey
import re.muwmix.yuma.ui.component.lyrics.LyricsEnhanced
import re.muwmix.yuma.ui.player.player_0.PlayerSeekBar
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.darkYumaColorScheme
import re.muwmix.yuma.ui.theme.glassBorder
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.transparentIconShadow
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsContentCard(
    state: PlayerUiState,
    animateProgressProvider: () -> Float,
    playbackProgress: StateFlow<Long>,
    modifier: Modifier = Modifier,
    onAction: (PlayerAction) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    onSearchClick: () -> Unit = {},
    lazyListState: LazyListState = rememberLazyListState(),
    onLineClick: (Long) -> Unit = {},
    isReadyToParse: Boolean = true,
    isVisible: Boolean = true,
) {
    val (showPlayerControls) = rememberPreference(ShowLyricsPlayerControlsKey, defaultValue = true)
    var controlsOverlayHeightPx by remember { mutableIntStateOf(0) }
    val bottomOverlayPadding = if (showPlayerControls) {
        with(LocalDensity.current) { controlsOverlayHeightPx.toDp() }
    } else {
        0.dp
    }

    Box(modifier = modifier.fillMaxSize()) {
        LyricsEnhanced(
            sliderPositionProvider = { null },
            lyricsSyncOffset = state.lyricsSyncOffset,
            textColorOverride = Color.White,
            isReadyToParse = isReadyToParse,
            isLyricsVisible = isVisible,
            lazyListState = lazyListState,
            bottomOverlayPadding = bottomOverlayPadding,
            modifier = Modifier.fillMaxSize(),
        )

        if (showPlayerControls) {
            val tokens = LocalYumaDesignTokens.current
            val animatedAccentColor by animateColorAsState(
                targetValue = Color(state.vibrantColor),
                animationSpec = tween(500),
                label = "LyricsTransportAccent",
            )
            val pixelIslandShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = tokens.cornerRadiusDp)
            val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 2.dp else 0.dp
            val baseSurface = if (state.darkMutedColor != 0) Color(state.darkMutedColor) else MaterialTheme.colorScheme.surfaceContainerLow
            val pixelIslandBg = lerp(baseSurface, animatedAccentColor, 0.22f).copy(alpha = 1f)
            val pixelIslandBorder = lerp(pixelIslandBg, animatedAccentColor, 0.58f).copy(alpha = 1f)

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { controlsOverlayHeightPx = it.height }
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        if (animateProgressProvider() >= 0.05f) {
                            layout(placeable.width, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        } else {
                            layout(0, 0) {}
                        }
                    }
                    .graphicsLayer {
                        val progress = animateProgressProvider()
                        alpha = progress
                        scaleX = 0.88f + (0.12f * progress)
                        scaleY = 0.88f + (0.12f * progress)
                        translationY = 40f * (1f - progress)
                    }
                    .padding(end = shadowPad, bottom = shadowPad)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier
                                .yumaHardShadow(
                                    shape = pixelIslandShape,
                                    enabled = tokens.hardShadowEnabled,
                                    offsetX = 2.dp,
                                    offsetY = 2.dp,
                                )
                                .yumaPixelSurface(
                                    backgroundColor = pixelIslandBg,
                                    borderColor = pixelIslandBorder,
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = tokens.cornerRadiusDp,
                                    tokens = tokens,
                                )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(32.dp))
                                .background(animatedAccentColor.copy(alpha = 0.12f))
                                .glassBorder(
                                    shape = RoundedCornerShape(32.dp),
                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                    topAlpha = 0.18f,
                                    bottomAlpha = 0.08f,
                                    baseColor = animatedAccentColor,
                                )
                        },
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                val darkScheme = darkColorScheme()
                MaterialTheme(colorScheme = darkScheme) {
                    CompositionLocalProvider(
                        LocalContentColor provides Color.White,
                        LocalYumaColors provides darkYumaColorScheme(darkScheme),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlayerSeekBar(
                                state = state,
                                playbackProgress = playbackProgress,
                                durationMs = state.durationMs,
                                vibrantColor = Color(state.vibrantColor),
                                slideOffset = { 1f },
                                onSeek = onSeek,
                                onSeekStarted = onSeekStarted,
                                isVisible = isVisible,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                        val playPauseIcon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow

                        Box(
                            modifier = Modifier
                                .yumaClickable(pressedScale = 0.90f) {
                                    onAction(PlayerAction.Previous())
                                }
                                .size(48.dp)
                                .transparentIconShadow(alpha = 0.1f, shadowRadius = 15.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = rememberVectorPainter(Icons.Rounded.SkipPrevious),
                                contentDescription = stringResource(R.string.previous_track),
                                modifier = Modifier.size(36.dp),
                                colorFilter = ColorFilter.tint(Color.White),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .yumaClickable(pressedScale = 0.92f) {
                                    if (!state.isLoading) onAction(PlayerAction.PlayPause)
                                }
                                .size(68.dp)
                                .clip(CircleShape)
                                .drawBehind {
                                    drawCircle(animatedAccentColor)
                                }
                                .padding(0.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isLoading) {
                                CircularWavyProgressIndicator(
                                    modifier = Modifier.size(42.dp),
                                    color = Color(0xFF121212),
                                )
                            } else {
                                Image(
                                    painter = rememberVectorPainter(playPauseIcon),
                                    contentDescription = stringResource(R.string.play_pause),
                                    modifier = Modifier.size(48.dp),
                                    colorFilter = ColorFilter.tint(Color(0xFF121212)),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .yumaClickable(pressedScale = 0.90f) {
                                    onAction(PlayerAction.Next)
                                }
                                .size(48.dp)
                                .transparentIconShadow(alpha = 0.1f, shadowRadius = 15.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = rememberVectorPainter(Icons.Rounded.SkipNext),
                                contentDescription = stringResource(R.string.next_track),
                                modifier = Modifier.size(36.dp),
                                colorFilter = ColorFilter.tint(Color.White),
                            )
                        }
                            }
                        }
                    }
                }
            }
        }
    }
}