package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.abs
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.TransitionMarker
import re.muwmix.yuma.ui.component.YumaRollingText
import re.muwmix.yuma.ui.player.player_0.buttons.SleepTimerTopBadge
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.TimeUtils
import kotlinx.coroutines.flow.StateFlow

internal object PlayerSeekBarDefaults {
    val TouchTargetHeight = 24.dp
    val ProgressToTimeGap = 0.dp
    val CompactProgressToTimeGap = 0.dp
    val TimeRowLift = 8.dp
    val HorizontalPadding = 16.dp
}

internal fun resolveTransitionMarkerMs(
    marker: TransitionMarker?,
    currentTrackId: String,
    durationMs: Long,
): Long? = marker?.takeIf { it.mediaId == currentTrackId && it.positionMs in 1L until durationMs }?.positionMs

@Composable
fun PlayerSeekBar(
    state: PlayerUiState,
    playbackProgress: StateFlow<Long>,
    durationMs: Long,
    vibrantColor: Color,
    slideOffset: () -> Float,
    showCodecInfo: Boolean = false,
    codecInfo: String = "",
    sleepTimerRemainingSeconds: Int? = null,
    onOpenSleepTimer: () -> Unit = {},
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    isVisible: Boolean = true,
    enabled: Boolean = true,
    codecFractionProvider: () -> Float = { 0f },
    onBadgeClick: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var progressMs by remember { mutableLongStateOf(playbackProgress.value) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var localSeekTarget by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(state.trackUrl) {
        progressMs = 0L
        sliderPosition = 0f
        localSeekTarget = null
        isDragging = false
    }

    LaunchedEffect(isVisible, playbackProgress, state.trackUrl, lifecycleOwner) {
        if (!isVisible) return@LaunchedEffect

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            playbackProgress.collect { current ->
                if (!isDragging && progressMs != current) {
                    progressMs = current
                }
            }
        }
    }

    val animatedAccentColor by animateColorAsState(
        targetValue = vibrantColor,
        animationSpec = tween(500),
        label = "AccentPaletteColor"
    )

    LaunchedEffect(progressMs) {
        localSeekTarget?.let { target ->
            if (abs(progressMs - target) < 1500f) {
                localSeekTarget = null
            }
        }
    }

    val maxRange = maxOf(1f, durationMs.toFloat())
    val baseProgress = when {
        durationMs == 0L -> 0f
        isDragging -> sliderPosition
        localSeekTarget != null -> localSeekTarget!!
        else -> progressMs.toFloat()
    }

    val markerMs = resolveTransitionMarkerMs(state.transitionMarker, state.trackUrl, durationMs)

    val shouldSnap = isDragging || baseProgress <= 500f
    val animatedProgress by animateFloatAsState(
        targetValue = baseProgress.coerceIn(0f, maxRange),
        animationSpec = if (shouldSnap) snap() else tween(durationMillis = 250, easing = LinearEasing),
        label = "SliderLineFluidAnimation"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerSeekBarDefaults.HorizontalPadding)
    ) {
        val progressFractionProvider = {
            (animatedProgress / maxRange).coerceIn(0f, 1f)
        }

        PlayerProgressSlider(
            value = baseProgress.coerceIn(0f, maxRange),
            valueRange = 0f..maxRange,
            onValueChange = {
                isDragging = true
                localSeekTarget = null
                sliderPosition = it
            },
            onValueChangeStarted = {
                isDragging = true
                localSeekTarget = null
                onSeekStarted()
            },
            onValueChangeFinished = {
                localSeekTarget = sliderPosition
                isDragging = false
                onSeek(sliderPosition)
            },
            accentColor = animatedAccentColor,
            progressFractionProvider = progressFractionProvider,
            trackKey = state.trackUrl,
            markerMs = markerMs,
            durationMs = durationMs,
            maxRange = maxRange,
            enabled = enabled,
            isPlaying = state.isPlaying,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val offset = slideOffset()
                    alpha = if (offset > 0.5f) ((offset - 0.5f) / 0.5f) else 0f
                }
        )

        val currentSecText by remember {
            derivedStateOf {
                val displayMs = if (isDragging) {
                    sliderPosition.toLong()
                } else {
                    progressMs
                }
                TimeUtils.formatMs(displayMs.coerceAtLeast(0L))
            }
        }

        val durationSecText = remember(durationMs) {
            TimeUtils.formatMs(durationMs)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = PlayerSeekBarDefaults.ProgressToTimeGap)
                .graphicsLayer {
                    val q = codecFractionProvider().coerceIn(0f, 1f)
                    val p = (q / 0.45f).coerceIn(0f, 1f)
                    val liftPx = PlayerSeekBarDefaults.TimeRowLift.toPx()
                    translationY = -p * liftPx

                    val offset = slideOffset()
                    alpha = if (offset > 0.5f) ((offset - 0.5f) / 0.5f) else 0f
                }
        ) {
            YumaRollingText(
                text = currentSecText,
                color = Color(0x80FFFFFF),
                fontFamily = LocalAccentFontFamily.current,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isBadgeVisible = state.isMixing || (showCodecInfo && codecInfo.isNotEmpty())
                        AnimatedVisibility(
                            visible = isBadgeVisible,
                            enter = fadeIn(tween(300)),
                            exit = fadeOut(tween(300))
                        ) {
                            PlayerCodecBadge(
                                isMixing = state.isMixing || !showCodecInfo || codecInfo.isEmpty(),
                                codecInfo = codecInfo,
                                accentColor = animatedAccentColor,
                                enabled = enabled,
                                onClick = onBadgeClick,
                            )
                        }

                        AnimatedVisibility(
                            visible = state.isImmersiveEnabled && sleepTimerRemainingSeconds != null,
                            enter = fadeIn(tween(300)),
                            exit = fadeOut(tween(300))
                        ) {
                            SleepTimerTopBadge(
                                state = state,
                                onClick = onOpenSleepTimer,
                                enabled = enabled
                            )
                        }
                    }
            }

            YumaRollingText(
                text = durationSecText,
                color = Color(0x80FFFFFF),
                fontFamily = LocalAccentFontFamily.current,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun PlayerCodecBadge(
    isMixing: Boolean,
    codecInfo: String,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val solidAccent = accentColor.copy(alpha = 1f)
    val pixelBg = lerp(colorScheme.surfaceContainerHigh, solidAccent, 0.22f).copy(alpha = 1f)
    val pixelMixingFg = rememberYumaPixelOnColor(pixelBg)
    val pixelBorderColor = lerp(colorScheme.outlineVariant, solidAccent, 0.35f)
        .copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f))
    Box(
        modifier = Modifier
            .yumaClickable(enabled = enabled, onClick = onClick)
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelBg,
                        borderColor = pixelBorderColor,
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(6f),
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0x1AFFFFFF), CircleShape)
                }
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isMixing,
            transitionSpec = {
                fadeIn(tween(240)) togetherWith fadeOut(tween(240))
            },
            label = "QualityBadgeContent"
        ) { mixing ->
            if (mixing) {
                val pulseTransition = rememberInfiniteTransition(label = "MixingPulse")
                val pulseAlpha by pulseTransition.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "MixingAlpha"
                )
                Text(
                    text = stringResource(R.string.mixing),
                    color = if (tokens.pixelCornersEnabled) pixelMixingFg else Color(0xCCFFFFFF),
                    fontFamily = LocalAccentFontFamily.current,
                    fontSize = 10.sp,
                    modifier = Modifier.graphicsLayer { alpha = pulseAlpha }
                )
            } else {
                Text(
                    text = codecInfo,
                    color = if (tokens.pixelCornersEnabled) colorScheme.onSurface else Color(0x80FFFFFF),
                    fontFamily = LocalAccentFontFamily.current,
                    fontSize = 10.sp
                )
            }
        }
    }
}