/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.crossfade
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.player.ambient.LocalAmbientColors
import re.muwmix.yuma.ui.player.canvas.ui.CanvasArtworkPlayer
import kotlin.math.abs

@Composable
fun PlayerCoverCard(
    coverUrl: String? = null,
    modifier: Modifier = Modifier,
    placeholderResId: Int,
    vibrantColor: Color = Color.Transparent,
    gestureEnabled: Boolean = true,
    mediaId: String? = null,
    songTitle: String? = null,
    artistName: String? = null,
    isPlaying: Boolean = false,
    canvasHostEnabled: Boolean = true,
    isLiveFrameColorsEnabled: Boolean = false,
    canvasState: PlayerCanvasState = rememberPlayerCanvasState(mediaId, songTitle, artistName),
    aspectRatio: Float = 1f,
    onCoverLoaded: () -> Unit = {}, // <-- Новый колбэк
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onTap: (() -> Unit)? = null,
    onDoubleTap: ((Offset) -> Unit)? = null,
    videoOverlay: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val coverMorphState = LocalCoverMorphState.current
    val shadowColor = MaterialTheme.colorScheme.scrim
    val surfaceColor: Color = MaterialTheme.colorScheme.surface

    val haptics = LocalYumaHaptics.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val fallbackScreenWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    var cardWidthPx by remember { mutableIntStateOf(0) }
    val (targetWidthPx, targetHeightPx) = remember(cardWidthPx, fallbackScreenWidthPx, aspectRatio) {
        computeCoverTargetSize(
            widthPx = cardWidthPx,
            fallbackScreenWidthPx = fallbackScreenWidthPx,
            aspectRatio = aspectRatio,
        )
    }

    val offsetX = remember { Animatable(0f) }
    var accumulatedDragX by remember { mutableFloatStateOf(0f) }

    val maxTensionOffsetPx = with(density) { 60.dp.toPx() }
    val snapThresholdPx = with(density) { 80.dp.toPx() }

    var currentPainter by remember { mutableStateOf<Painter?>(null) }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var activeVibrantColor by remember { mutableStateOf(Color.Transparent) }

    val cleanUrl = coverUrl?.trim()?.takeIf(String::isNotBlank)
    var holdOverCleanUrl by remember { mutableStateOf(cleanUrl) }
    LaunchedEffect(cleanUrl) {
        if (cleanUrl != null) {
            holdOverCleanUrl = cleanUrl
        }
    }

    val request = remember(cleanUrl, holdOverCleanUrl, targetWidthPx, targetHeightPx) {
        buildCoverImageRequest(
            context = context,
            url = cleanUrl,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            holdOverUrl = holdOverCleanUrl,
        )
    }

    val painter = rememberAsyncImagePainter(model = request)
    val currentMediaId by rememberUpdatedState(mediaId)
    val currentOnCoverLoaded by rememberUpdatedState(onCoverLoaded)
    val currentVibrantColor by rememberUpdatedState(vibrantColor)

    var previousPainter by remember { mutableStateOf<Painter?>(null) }
    var lastLoadedMediaId by remember { mutableStateOf(mediaId) }
    val newArtAlpha = remember { Animatable(1f) }

    LaunchedEffect(cleanUrl, mediaId) {
        if (cleanUrl == null) {
            currentPainter = null
            previousPainter = null
            activeVibrantColor = Color.Transparent
            if (lastLoadedMediaId != mediaId) {
                lastLoadedMediaId = mediaId
                onCoverLoaded()
            }
        } else if (currentPainter != null && lastLoadedMediaId != mediaId) {
            previousPainter = currentPainter
            newArtAlpha.snapTo(0f)
        }
    }

    LaunchedEffect(vibrantColor) {
        if (currentPainter != null) {
            activeVibrantColor = vibrantColor
        }
    }

    LaunchedEffect(painter) {
        painter.state.collect { painterState ->
            when (painterState) {
                is AsyncImagePainter.State.Success -> {
                    currentPainter = painterState.painter
                    activeVibrantColor = currentVibrantColor
                    if (lastLoadedMediaId != currentMediaId) {
                        lastLoadedMediaId = currentMediaId
                        currentOnCoverLoaded()
                        launch {
                            newArtAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 240)
                            )
                        }
                    } else {
                        newArtAlpha.snapTo(1f)
                    }
                }
                is AsyncImagePainter.State.Error -> {
                    currentPainter = null
                    previousPainter = null
                    activeVibrantColor = Color.Transparent
                }
                else -> {}
            }
        }
    }

    val shape24 = remember { RoundedCornerShape(24.dp) }
    val carousel = LocalSongCarousel.current
    val sharedCanvasController = LocalCanvasPlaybackController.current
    val canvasGlassState = LocalCanvasGlassState.current
    val ambientColors = LocalAmbientColors.current
    val cardGapPx = 0f

    Box(
        modifier = modifier
            .aspectRatio(aspectRatio, matchHeightConstraintsFirst = true)
            .onSizeChanged { cardWidthPx = it.width }
            .graphicsLayer {
                val isDraggingCover = if (carousel != null) carousel.dragging else abs(offsetX.value) > 1f
                shadowElevation = when {
                    coverMorphState?.isMorphActive() == true -> 0f
                    isDraggingCover -> 6.dp.toPx()
                    else -> 14.dp.toPx()
                }
                shape = shape24
                clip = false
                ambientShadowColor = shadowColor.copy(alpha = 0.5f)
                spotShadowColor = shadowColor.copy(alpha = 0.4f)
            }
            .then(
                if (gestureEnabled) {
                    if (carousel != null) {
                        Modifier.carouselDragGesture(
                            carousel = carousel,
                            enabled = gestureEnabled,
                            spacingPxProvider = {
                                if (rootBounds.width > 0f) rootBounds.width else with(density) { 300.dp.toPx() }
                            },
                            flingThresholdPx = with(density) { 400.dp.toPx() },
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onCommit = { haptics.gestureThresholdActivate() },
                        )
                    } else {
                        Modifier.pointerInput(key1 = onNext, key2 = onPrevious) {
                            detectHorizontalDragGestures(
                                onDragStart = { accumulatedDragX = 0f },
                                onDragEnd = {
                                    coroutineScope.launch {
                                        if (abs(accumulatedDragX) > snapThresholdPx) {
                                            haptics.gestureThresholdActivate()
                                            if (accumulatedDragX > 0) onPrevious() else onNext()
                                        }
                                        accumulatedDragX = 0f
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                },
                                onDragCancel = {
                                    coroutineScope.launch {
                                        accumulatedDragX = 0f
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    coroutineScope.launch {
                                        accumulatedDragX += dragAmount
                                        val dragFraction = (abs(accumulatedDragX) / (size.width.toFloat() * 1.5f)).coerceIn(0f, 1f)
                                        val tensionOffset = lerp(0f, maxTensionOffsetPx, dragFraction)
                                        val finalOffset = if (accumulatedDragX > 0) tensionOffset else -tensionOffset
                                        offsetX.snapTo(finalOffset)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (gestureEnabled && (onDoubleTap != null || onTap != null)) {
                    Modifier
                        .onGloballyPositioned { rootBounds = it.boundsInRoot() }
                        .pointerInput(onDoubleTap, onTap) {
                            detectTapGestures(
                                onTap = if (onTap != null) { _ -> onTap() } else null,
                                onDoubleTap = if (onDoubleTap != null) { pos -> onDoubleTap(rootBounds.topLeft + pos) } else null,
                            )
                        }
                } else {
                    Modifier
                }
            )
            .clip(shape24)
            .drawBehind {
                if (coverMorphState?.isMorphActive() != true) {
                    drawRect(surfaceColor)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val placeholder = painterResource(id = placeholderResId)

        if (carousel != null && carousel.slots.isNotEmpty()) {
            var lastValidCarouselPainter by remember { mutableStateOf<Painter?>(null) }
            var lastValidCarouselUrl by remember { mutableStateOf<String?>(null) }

            DisposableEffect(Unit) {
                onDispose {
                    lastValidCarouselPainter = null
                    lastValidCarouselUrl = null
                }
            }

            for (slot in carousel.slots) {
                key(slot.uid) {
                    val slotUrl = slot.artworkUri?.trim()?.takeIf(String::isNotBlank)
                    val isCurrent = slot.step == carousel.step
                    val isCanvasActive = isCurrent && canvasHostEnabled && canvasState.isCanvasEnabled && canvasState.artwork != null
                    var isSlotCanvasReady by remember(mediaId, slot.uid) { mutableStateOf(false) }

                    val requestHoldOverUrl = remember(slotUrl, isCurrent, lastValidCarouselUrl) {
                        if (isCurrent) lastValidCarouselUrl?.takeIf { it != slotUrl } else null
                    }
                    val slotRequest = remember(slotUrl, requestHoldOverUrl, placeholderResId, targetWidthPx, targetHeightPx) {
                        buildCoverImageRequest(
                            context = context,
                            url = slotUrl,
                            targetWidthPx = targetWidthPx,
                            targetHeightPx = targetHeightPx,
                            holdOverUrl = requestHoldOverUrl,
                            placeholderResId = null,
                            errorResId = placeholderResId,
                        )
                    }
                    val slotPainter = rememberAsyncImagePainter(model = slotRequest)
                    val slotPainterState by slotPainter.state.collectAsState()

                    LaunchedEffect(slotPainterState, slotUrl, isCurrent, isCanvasActive, isSlotCanvasReady) {
                        if (!isCanvasActive && isSlotCanvasReady) {
                            isSlotCanvasReady = false
                        }
                        if (isCurrent && slotUrl == null) {
                            lastValidCarouselPainter = null
                            lastValidCarouselUrl = null
                            return@LaunchedEffect
                        }
                        when (val currentState = slotPainterState) {
                            is AsyncImagePainter.State.Success -> {
                                if (isCurrent && slotUrl != null) {
                                    lastValidCarouselPainter = currentState.painter
                                    lastValidCarouselUrl = slotUrl
                                }
                            }
                            is AsyncImagePainter.State.Error -> {
                                if (isCurrent) {
                                    lastValidCarouselPainter = null
                                    lastValidCarouselUrl = null
                                }
                            }
                            else -> {
                                if (isCurrent && isCanvasActive && isSlotCanvasReady && lastValidCarouselUrl != slotUrl) {
                                    lastValidCarouselPainter = null
                                    lastValidCarouselUrl = null
                                }
                            }
                        }
                    }

                    val displayPainter: Painter? = when {
                        slotUrl == null -> placeholder
                        slotPainterState is AsyncImagePainter.State.Error -> placeholder
                        slotPainterState is AsyncImagePainter.State.Success ->
                            (slotPainterState as AsyncImagePainter.State.Success).painter
                        else -> if (isCurrent) lastValidCarouselPainter else null
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val o = carousel.offsetOf(slot)
                                translationX = o * (size.width + cardGapPx)
                                alpha = (1f - abs(o) * 0.5f).coerceIn(0f, 1f)
                            }
                    ) {
                        if (displayPainter != null) {
                            Image(
                                painter = displayPainter,
                                contentDescription = if (isCurrent) stringResource(R.string.album_art_large) else null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = if (coverMorphState?.isMorphActive() == true) 0f else 1f
                                    },
                                contentScale = ContentScale.Crop,
                            )
                        }

                        if (isCanvasActive) {
                            CanvasArtworkPlayer(
                                primaryUrl = canvasState.primaryUrl,
                                fallbackUrl = canvasState.fallbackUrl,
                                isPlaying = isPlaying,
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (canvasGlassState != null) {
                                            Modifier.glassRoot(
                                                state = canvasGlassState,
                                                isActive = {
                                                    isPlaying &&
                                                        slot.step == carousel.step &&
                                                        (sharedCanvasController?.isVideoReady ?: isSlotCanvasReady)
                                                },
                                                drawOnScreen = { coverMorphState?.isMorphActive() != true },
                                            )
                                        } else {
                                            Modifier
                                        }
                                    ),
                                onReadyChange = { isSlotCanvasReady = it },
                                externalController = sharedCanvasController,
                                onFrameColors = if (isLiveFrameColorsEnabled && isPlaying && slot.step == carousel.step) {
                                    ambientColors?.let { it::live }
                                } else {
                                    null
                                },
                            )
                        }

                        if (isCurrent) {
                            videoOverlay?.invoke()
                        }
                    }
                }
            }
        } else {
            val isCanvasActive = canvasHostEnabled && canvasState.isCanvasEnabled && canvasState.artwork != null
            val bgPainter = previousPainter ?: currentPainter ?: placeholder
            Image(
                painter = bgPainter,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (coverMorphState?.isMorphActive() == true) 0f else 1f
                    },
                contentScale = ContentScale.Crop,
            )

            if (currentPainter != null && currentPainter != previousPainter) {
                Image(
                    painter = currentPainter!!,
                    contentDescription = stringResource(R.string.album_art_large),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (coverMorphState?.isMorphActive() == true) 0f else newArtAlpha.value
                        },
                    contentScale = ContentScale.Crop,
                )
            }

            if (isCanvasActive) {
                var isLocalCanvasReady by remember(mediaId) { mutableStateOf(false) }
                CanvasArtworkPlayer(
                    primaryUrl = canvasState.primaryUrl,
                    fallbackUrl = canvasState.fallbackUrl,
                    isPlaying = isPlaying,
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (canvasGlassState != null) {
                                Modifier.glassRoot(
                                    state = canvasGlassState,
                                    isActive = {
                                        isPlaying &&
                                            (sharedCanvasController?.isVideoReady ?: isLocalCanvasReady)
                                    },
                                    drawOnScreen = { coverMorphState?.isMorphActive() != true },
                                )
                            } else {
                                Modifier
                            }
                        ),
                    onReadyChange = { isLocalCanvasReady = it },
                    externalController = sharedCanvasController,
                    onFrameColors = if (isLiveFrameColorsEnabled && isPlaying) {
                        ambientColors?.let { it::live }
                    } else {
                        null
                    },
                )
            }

            videoOverlay?.invoke()
        }
    }
}
