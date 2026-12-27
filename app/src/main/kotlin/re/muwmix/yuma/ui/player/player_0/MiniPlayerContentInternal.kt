/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.MiniPlayerHeight
import re.muwmix.yuma.ui.component.MarqueeText
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.player.player_0.buttons.MiniPlayerButtons
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.SoftTextShadow
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MiniPlayerContentInternal(
    state: PlayerUiState,
    expansionFractionProvider: () -> Float,
    playbackProgress: StateFlow<Long>,
    onAction: (PlayerAction) -> Unit,
    modifier: Modifier = Modifier,
    onMediaAreaClick: () -> Unit,
    isVisible: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberYumaHaptics()
    var progressMs by remember { mutableLongStateOf(playbackProgress.value) }

    LaunchedEffect(isVisible, playbackProgress, lifecycleOwner) {
        if (!isVisible) return@LaunchedEffect

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            playbackProgress.collect { progressMs = it }
        }
    }

    val coverMorphState = LocalCoverMorphState.current
    val isAudible = state.isPlaying && state.isReady
    val tokens = LocalYumaDesignTokens.current
    val miniCoverRadiusDp = (tokens.cornerRadiusDp * 0.7f).coerceAtMost(10f)
    val miniCoverShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = miniCoverRadiusDp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.click()
                    onMediaAreaClick()
                }
            )
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.miniPlayerPixelSnake(
                            progressProvider = {
                                val duration = state.durationMs
                                if (duration > 0L) {
                                    (progressMs.toFloat() / duration).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            },
                            isPlaying = state.isPlaying,
                            isVisible = isVisible,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!tokens.pixelCornersEnabled) {
                CircularWavyProgressIndicator(
                    progress = {
                        val duration = state.durationMs
                        if (duration > 0L) {
                            (progressMs.toFloat() / duration).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    waveSpeed = if (isAudible && isVisible) WavyProgressIndicatorDefaults.CircularWavelength else 0.dp,
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        rotationZ = if (tokens.pixelCornersEnabled) 0f else (coverMorphState?.vinylRotationDeg?.invoke() ?: 0f)
                        alpha = if (coverMorphState?.isMorphActive() == true) 0f else 1f
                    }
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaCoverBorder(
                                shape = miniCoverShape,
                                tokens = tokens,
                                cornerRadiusDp = miniCoverRadiusDp,
                                useTrueClip = true,
                            )
                        } else {
                            Modifier.clip(CircleShape)
                        },
                    )
            ) {
                val targetUrl = state.coverUrl.takeIf { it.isNotBlank() }
                Crossfade(
                    targetState = targetUrl,
                    animationSpec = tween(350),
                    label = "MiniCoverCrossfade"
                ) { url ->
                    if (url == null) {
                        Image(
                            painter = painterResource(id = state.placeholderResId),
                            contentDescription = stringResource(R.string.mini_album_art),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        val request = remember(url) {
                            ImageRequest.Builder(context)
                                .data(url)
                                .size(96)
                                .allowHardware(true)
                                .memoryCacheKey("mini:$url")
                                .diskCacheKey("mini:$url")
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = stringResource(R.string.mini_album_art),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            error = painterResource(id = state.placeholderResId)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    val t = (expansionFractionProvider() / 0.35f).coerceIn(0f, 1f)
                    translationX = -24.dp.toPx() * t
                }
                .padding(start = 16.dp, end = 12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            val colorScheme = MaterialTheme.colorScheme
            val pixelRealBg = if (tokens.pixelCornersEnabled) {
                val baseContainer = colorScheme.surfaceContainer
                val raw = if (state.gradientColor != 0) Color(state.gradientColor) else baseContainer
                if (raw.alpha < 1f) raw.compositeOver(baseContainer) else raw
            } else {
                Color.Unspecified
            }
            val isPixelLightBg = tokens.pixelCornersEnabled && pixelRealBg.luminance() > 0.45f
            val titleColor = if (tokens.pixelCornersEnabled) {
                if (isPixelLightBg) {
                    if (colorScheme.onSurface.luminance() < 0.45f) colorScheme.onSurface else colorScheme.scrim
                } else {
                    Color.White
                }
            } else {
                Color.White
            }
            val artistColor = if (tokens.pixelCornersEnabled) {
                if (isPixelLightBg) {
                    if (colorScheme.onSurfaceVariant.luminance() < 0.45f) colorScheme.onSurfaceVariant else colorScheme.scrim.copy(alpha = 0.72f)
                } else {
                    Color.White.copy(alpha = 0.9f)
                }
            } else {
                Color(0xE6FFFFFF)
            }
            val textShadow = if (isPixelLightBg) null else SoftTextShadow

            MarqueeText(
                text = state.title,
                style = TextStyle(
                    color = titleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = textShadow
                ),
                maxLines = 1,
                isVisible = isVisible
            )

            MarqueeText(
                text = state.artist,
                style = TextStyle(
                    color = artistColor,
                    fontSize = 12.sp,
                    shadow = textShadow
                ),
                maxLines = 1,
                isVisible = isVisible
            )
        }

        MiniPlayerButtons(
            state = state,
            onAction = onAction,
            modifier = Modifier.graphicsLayer {
                val t = (expansionFractionProvider() / 0.35f).coerceIn(0f, 1f)
                translationX = 24.dp.toPx() * t
            }
        )
    }
}