// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

// RecapStory.kt
//
// The monthly recap: everything after the barcode is scratched. It runs in a full-screen dialog
// window so it can cover the nav bar and mini player, and it starts and ends on exactly what the
// Recap page is showing - the same card, the same giant column, the same dots - so the window
// never shows as a seam: it fades in over an identical picture, and on the way out it shrinks back
// into the page header before it goes.
//
// One script (StoryDirector.run) drives every beat. Anything that lives across pages - the backdrop,
// the giant words, the avatar, the logo, the card - is a set of Animatables in StoryState; each page
// gets an enter and exit 0..1 and lays itself out from those. All of it is read in draw/layer
// lambdas, so a running story redraws without recomposing.

package moe.rukamori.archivetune.ui.screens.recap

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.system.setStatusBarsHidden
import moe.rukamori.archivetune.ui.utils.resize
import kotlin.math.abs
import kotlin.math.max
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// The window

/**
 * Shows the recap over everything. [onCovered]: the story now hides the page completely, so the
 * page may reset itself underneath. [onReturned]: the story is drawing exactly the collapsed header,
 * so the page should show its own card again. [onClosed]: the window is going away.
 */
@Composable
internal fun RecapStoryHost(
    data: RecapStoryData,
    anchors: RecapAnchors,
    payload: String,
    caption: String,
    snippet: RecapSnippetPlayer,
    onCovered: () -> Unit,
    onReturned: () -> Unit,
    onClosed: () -> Unit,
) {
    val exitRequests = remember { Channel<Unit>(Channel.CONFLATED) }
    Dialog(
        onDismissRequest = { exitRequests.trySend(Unit) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.run {
                setWindowAnimations(0)
                setDimAmount(0f)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                // without this flag the system paints both bars solid black behind a dialog, whatever
                // their colour is set to; with it (and the translucent flags off) they show the story
                @Suppress("DEPRECATION")
                clearFlags(
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                        WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION,
                )
                addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                @Suppress("DEPRECATION")
                statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) {
                    attributes = attributes.also {
                        it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                if (Build.VERSION.SDK_INT >= 29) isNavigationBarContrastEnforced = false
                // a dialog's window is laid out between the status and navigation bars by default,
                // which left both bars black over the story; this takes it to the screen's edges
                if (Build.VERSION.SDK_INT >= 30) {
                    attributes = attributes.also { it.fitInsetsTypes = 0 }
                } else {
                    addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                }
                WindowCompat.setDecorFitsSystemWindows(this, false)
                WindowCompat.getInsetsController(this, decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                setStatusBarsHidden(this, true)
            }
        }

        // the real queue stops while the recap plays its own snippets, and picks up after
        val playerConnection = LocalPlayerConnection.current
        DisposableEffect(playerConnection) {
            val player = playerConnection?.player
            val wasPlaying = player?.isPlaying == true
            player?.pause()
            onDispose { if (wasPlaying) player?.play() }
        }

        RecapStory(data, anchors, payload, caption, snippet, exitRequests, onCovered, onReturned, onClosed)
    }
}

@Composable
private fun RecapStory(
    data: RecapStoryData,
    anchors: RecapAnchors,
    payload: String,
    caption: String,
    snippet: RecapSnippetPlayer,
    exitRequests: Channel<Unit>,
    onCovered: () -> Unit,
    onReturned: () -> Unit,
    onClosed: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val time = rememberRecapTime()
    val measurer = rememberTextMeasurer()
    val currentOnCovered by rememberUpdatedState(onCovered)
    val currentOnReturned by rememberUpdatedState(onReturned)
    val currentOnClosed by rememberUpdatedState(onClosed)
    val gestures = remember { Channel<StoryGesture>(Channel.CONFLATED) }

    var origin by remember { mutableStateOf<Offset?>(null) }
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    var settled by remember { mutableStateOf(false) }
    // the window reaches the screen's edges a frame or two after it opens (see RecapStoryHost);
    // the story is laid out against where it ends up, once it has stopped moving
    LaunchedEffect(Unit) {
        var steady = 0
        var frames = 0
        var lastOrigin: Offset? = null
        var lastSize = IntSize.Zero
        while (steady < 2 && frames < 12) {
            withFrameNanos { }
            frames++
            if (origin != null && origin == lastOrigin && windowSize == lastSize) steady++ else steady = 0
            lastOrigin = origin
            lastSize = windowSize
        }
        settled = true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                if (!settled) {
                    origin = it.positionOnScreen()
                    windowSize = it.size
                }
            },
    ) {
        val o = origin?.takeIf { settled } ?: return@BoxWithConstraints
        val geo = remember(constraints.maxWidth, constraints.maxHeight) {
            StoryGeometry(
                width = constraints.maxWidth.toFloat(),
                height = constraints.maxHeight.toFloat(),
                top = anchors.topInset - o.y,
                density = density.density,
            )
        }
        // the page's screen positions, in this window's coordinates
        val local = remember(o) { { r: Rect -> r.translate(-o.x, -o.y) } }
        val hasCardOrigin = anchors.expandedCard != Rect.Zero
        val startCard = remember(o, hasCardOrigin) {
            if (hasCardOrigin) local(anchors.expandedCard) else Rect.Zero
        }
        val hasAvatarOrigin = anchors.avatarBounds != Rect.Zero
        val startAvatar = remember(o, hasAvatarOrigin) {
            if (hasAvatarOrigin) local(anchors.avatarBounds) else Rect.Zero
        }
        val initialPalette = remember(data) {
            data.songPalette.takeIf { it != RecapPalette.Fallback } ?: data.artistPalette
        }
        val s = remember(geo) { StoryState(geo, startCard, startAvatar, initialPalette = initialPalette) }
        val currentData by rememberUpdatedState(data)
        val director = remember(s) {
            StoryDirector(
                s = s,
                dataProvider = { currentData },
                gestures = gestures,
                snippet = snippet,
                haptic = haptics::performHapticFeedback,
                startCard = startCard,
                onBackdropProgress = { RecapTransitionState.backdropProgress = it },
            )
        }

        // palettes and pictures, fetched before they're needed
        LaunchedEffect(data) {
            val urls = data.artists.map { it.thumbnailUrl } + data.songs.map { it.thumbnailUrl } + data.heroSong?.artistThumbnailUrl
            urls.filterNotNull().distinct().forEach { url ->
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url.resize(544, 544)).build())
            }
            director.artistPalette = RecapPalettes.extract(context, data.heroArtist?.thumbnailUrl ?: data.heroSong?.thumbnailUrl)
            director.songPalette = RecapPalettes.extract(context, data.heroSong?.thumbnailUrl)
            if (s.paletteFrom == RecapPalette.Fallback && s.paletteTo == RecapPalette.Fallback) {
                val entryPalette = director.songPalette.takeIf { it != RecapPalette.Fallback } ?: director.artistPalette
                if (entryPalette != RecapPalette.Fallback) {
                    s.crossfadePalette(entryPalette, 600)
                }
            }
        }

        LaunchedEffect(director) {
            val normalSpeed = object : MotionDurationScale {
                override val scaleFactor: Float = 1f
            }
            withContext(normalSpeed) {
                var aborted = false
                val script = launch { aborted = director.run(onCovered = { currentOnCovered() }) }
                val exit = launch {
                    // back only counts once the page underneath has been put away
                    while (true) {
                        exitRequests.receive()
                        if (director.covered) break
                    }
                    script.cancel()
                }
                script.join()
                exit.cancel()
                if (script.isCancelled || aborted) director.abortToPage() else director.returnToPage()
                currentOnReturned()
                withFrameNanos { }
                currentOnClosed()
            }
        }

        val swipeThreshold = with(density) { 56.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = s.reveal.value
                    val c = s.collapse.value
                    val fade = if (hasCardOrigin) r else r * (1f - c)
                    alpha = fade
                    val entryScale = lerpF(0.94f, 1f, easeOutCubic(fade))
                    scaleX = entryScale
                    scaleY = entryScale
                }
                .drawBehind { drawRect(Color.Black, alpha = s.backdrop.value) }
                .pointerInput(s) {
                    var total = Offset.Zero
                    detectDragGestures(
                        onDragStart = { total = Offset.Zero },
                        onDragEnd = {
                            val horizontal = abs(total.x) > abs(total.y)
                            when {
                                horizontal && total.x < -swipeThreshold -> gestures.trySend(StoryGesture.SwipeLeft)
                                horizontal && total.x > swipeThreshold -> gestures.trySend(StoryGesture.SwipeRight)
                                !horizontal && total.y > swipeThreshold && s.page != P_END -> gestures.trySend(StoryGesture.SwipeDown)
                            }
                            scope.launch { animateDragBack(s) }
                        },
                        onDragCancel = { scope.launch { animateDragBack(s) } },
                    ) { change, amount ->
                        change.consume()
                        total += amount
                        if (s.swipeOpen && abs(total.x) > abs(total.y)) {
                            s.dragX = (total.x * 0.28f).coerceIn(-geo.dp(70f), geo.dp(70f))
                        }
                    }
                }
                .pointerInput(s) {
                    var wasLongPress = false
                    detectTapGestures(
                        onPress = {
                            wasLongPress = false
                            val holdJob = scope.launch {
                                delay(220L)
                                wasLongPress = true
                                s.isPaused = true
                            }
                            try {
                                tryAwaitRelease()
                            } finally {
                                holdJob.cancel()
                                if (s.isPaused) s.isPaused = false
                            }
                        },
                        onTap = { offset ->
                            if (wasLongPress) return@detectTapGestures
                            val isLeft = offset.x < size.width * 0.30f
                            gestures.trySend(if (isLeft) StoryGesture.TapLeft else StoryGesture.TapRight)
                        },
                    )
                },
        ) {
            // the scene, clipped to the band on the way in and collapsed into the origin card on the way out
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val path = Path()
                        val corner = 20.dp.toPx()
                        onDrawWithContent {
                            val c = s.collapse.value
                            val b = s.band.value
                            when {
                                c > 0f && hasCardOrigin -> {
                                    val left = lerpF(0f, startCard.left, c)
                                    val top = lerpF(0f, startCard.top, c)
                                    val right = lerpF(size.width, startCard.right, c)
                                    val bottom = lerpF(size.height, startCard.bottom, c)
                                    val r = corner * c
                                    path.reset()
                                    path.addRoundRect(
                                        RoundRect(
                                            rect = Rect(left, top, right, bottom),
                                            cornerRadius = CornerRadius(r),
                                        ),
                                    )
                                    clipPath(path) { this@onDrawWithContent.drawContent() }
                                }
                                b < 1f -> {
                                    val cy = size.height * 0.6f
                                    val half = lerpF(geo.dp(54f), max(cy, size.height - cy), b)
                                    clipRect(0f, cy - half, size.width, cy + half) { this@onDrawWithContent.drawContent() }
                                }
                                else -> drawContent()
                            }
                        }
                    }
                    .graphicsLayer {
                        if (hasCardOrigin && s.collapse.value > 0f) {
                            alpha = 1f - ((s.collapse.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        }
                    },
            ) {
                val slideLayer = rememberGraphicsLayer()
                val anchorSpec = top20AnchorSpec(s.page, data)
                var logoBarHeightPx by remember { mutableIntStateOf(0) }
                var top20BarHeightPx by remember { mutableIntStateOf(0) }
                var shareBarHeightPx by remember { mutableIntStateOf(0) }
                val visibleAnchorSpec = if (s.collapse.value < 0.1f) anchorSpec else null
                val hasTop20 = visibleAnchorSpec != null
                val showShareButton = s.collapse.value < 0.1f && s.swipeOpen && isKeySharePage(s.page)
                val bottomInsetPx = maxOf(
                    logoBarHeightPx,
                    if (hasTop20) top20BarHeightPx else 0,
                    if (showShareButton) shareBarHeightPx else 0,
                )
                val bottomInsetDp = with(LocalDensity.current) { bottomInsetPx.toDp() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            slideLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(slideLayer)
                        },
                ) {
                    // backdrop colour, accent vertical gradient on intro slides, mesh palette, giant words
                    val accentColor = MaterialTheme.colorScheme.primary
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawRect(s.backgroundColor())
                                val introBackdropAlpha = (1f - s.mesh.value) * (1f - s.collapse.value)
                                if (introBackdropAlpha > 0.01f) {
                                    drawRect(
                                        Brush.verticalGradient(
                                            0.0f to lerp(StoryDark, accentColor, 0.28f),
                                            0.45f to lerp(StoryDark, accentColor, 0.12f),
                                            1.0f to StoryDark,
                                        ),
                                        alpha = introBackdropAlpha,
                                    )
                                }
                            },
                    )
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val vignette = (1f - s.mesh.value) * (1f - s.collapse.value)
                                if (vignette > 0.01f) {
                                    drawRect(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                                            startY = size.height * 0.7f,
                                            endY = size.height,
                                        ),
                                        topLeft = Offset(0f, size.height * 0.7f),
                                        size = Size(size.width, size.height * 0.3f),
                                        alpha = vignette,
                                    )
                                }
                            },
                    )
                    MeshGradient(palette = { s.palette() }, time = time, alpha = { s.mesh.value }, modifier = Modifier.fillMaxSize())
                    Spacer(modifier = Modifier.fillMaxSize().giantText(s.text, time, measurer))

                    StoryPages(
                        s = s,
                        data = data,
                        time = time,
                        bottomInsetDp = bottomInsetDp,
                        onPreviewSong = { songId ->
                            if (songId != null) snippet.play(songId, fadeInMs = 700L)
                        },
                        onPrebufferSongs = { songIds ->
                            snippet.prebuffer(songIds)
                        },
                        onSelectPalette = { palette ->
                            scope.launch { s.crossfadePalette(palette ?: director.songPalette, 600) }
                        },
                    )

                    StoryAvatar(s, data)
                    val cardWidth = if (startCard.width > 0f) startCard.width else (geo.width - 2f * geo.inset)
                    StoryCard(s, data, payload, caption, time, cardWidth = cardWidth)
                }

                StoryProgressBars(s, data)
                StoryNowPlayingPill(
                    s = s,
                    data = data,
                    snippet = snippet,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                StoryTopControls(
                    s = s,
                    snippet = snippet,
                    onClose = { exitRequests.trySend(Unit) },
                    modifier = Modifier.align(Alignment.TopEnd),
                )

                var activeTop20Kind by remember { mutableStateOf<RecapTop20Kind?>(null) }
                LaunchedEffect(activeTop20Kind) {
                    s.sheetOpen = activeTop20Kind != null
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    StoryLogo(
                        s = s,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .onSizeChanged { logoBarHeightPx = it.height },
                    )
                    val onShareClick: () -> Unit = {
                        scope.launch {
                            s.isInteracting = true
                            try {
                                shareRecapGraphicsLayer(context, slideLayer, data.stats.range.year)
                            } finally {
                                s.isInteracting = false
                            }
                        }
                    }
                    if (showShareButton && visibleAnchorSpec != null) {
                        val count = top20Count(visibleAnchorSpec.second, data)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(start = 56.dp),
                        ) {
                            SharePillButton(
                                onClick = onShareClick,
                                compact = true,
                                modifier = Modifier
                                    .navigationBarsPadding()
                                    .padding(bottom = 12.dp)
                                    .onSizeChanged { shareBarHeightPx = it.height },
                            )
                            RecapTop20Anchor(
                                label = stringResource(visibleAnchorSpec.first, count),
                                onClick = { activeTop20Kind = visibleAnchorSpec.second },
                                modifier = Modifier.onSizeChanged { top20BarHeightPx = it.height },
                            )
                        }
                    } else {
                        if (showShareButton) {
                            SharePillButton(
                                onClick = onShareClick,
                                compact = true,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 12.dp)
                                    .onSizeChanged { shareBarHeightPx = it.height },
                            )
                        } else {
                            StoryNavCue(
                                s = s,
                                hasTop20Anchor = anchorSpec != null,
                                showShareButton = false,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                        if (visibleAnchorSpec != null) {
                            val count = top20Count(visibleAnchorSpec.second, data)
                            RecapTop20Anchor(
                                label = stringResource(visibleAnchorSpec.first, count),
                                onClick = { activeTop20Kind = visibleAnchorSpec.second },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .onSizeChanged { top20BarHeightPx = it.height },
                            )
                        }
                    }
                }
                activeTop20Kind?.let { kind ->
                    RecapTop20Sheet(
                        kind = kind,
                        data = data,
                        onDismiss = { activeTop20Kind = null },
                    )
                }
            }
        }
    }
}

private suspend fun animateDragBack(s: StoryState) {
    val a = Animatable(s.dragX)
    a.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) { s.dragX = value }
}
