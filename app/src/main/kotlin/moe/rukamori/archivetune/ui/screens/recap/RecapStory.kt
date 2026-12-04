// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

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

import androidx.compose.ui.unit.IntSize
import android.os.SystemClock
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.max

// ---------------------------------------------------------------------------------------------
// What the story is about, and where it grows from

@Immutable
internal class RecapStoryData(
    val stats: ListeningStats,
    val monthProgress: Int,
    val username: String,
    val photo: Any?,
    val cardNumber: String,
    val joinedText: String,
    val joinedDate: LocalDate,
    val allTimeMs: Long,
    val canvasUrls: Map<String, String> = emptyMap(),
    val genres: List<GenreShare> = emptyList(),
    val coverPalettes: Map<String, RecapPalette> = emptyMap(),
) {
    val name: String get() = username.trim().ifEmpty { "you" }
    /** "October" - or "2026" when a forced recap had to fall back to the whole year. */
    val monthName: String get() = stats.range.label
    val artists: List<RecapArtist> = stats.topArtists.take(10)
    val songs: List<RecapSong> = stats.topSongs
    val heroArtist: RecapArtist? = artists.firstOrNull()
    val heroSong: RecapSong? = songs.firstOrNull()

    /** Monday = 0. */
    val favouriteDay: Int = stats.weekdayMs.indices.maxByOrNull { stats.weekdayMs[it] } ?: 0
    val favouriteDayMs: Long = stats.weekdayMs.getOrElse(favouriteDay) { 0L }
    val runnerUpMs: Long = stats.weekdayMs.filterIndexed { i, _ -> i != favouriteDay }.maxOrNull() ?: 0L

    val activeSteps: List<Int> = buildList {
        add(P_JOURNEY)
        if (stats.totalMs > 0L) add(P_MINUTES_CASCADE)
        if (stats.firstSong != null) add(P_FIRST_SONG)
        add(P_MONTH)
        add(P_WEEKDAY)
        add(P_RHYTHM)
        if (stats.habits != null) add(P_HABITS)
        if (heroArtist != null) add(P_ARTIST)
        if (genres.isNotEmpty()) add(P_GENRES)
        if (heroSong != null) add(P_SONG)
        if (songs.size >= 3) add(P_SONG_3)
        if (songs.size >= 2) add(P_SONG_2)
        if (songs.isNotEmpty()) add(P_SONG_1)
        if (stats.topAlbums.isNotEmpty()) add(P_ALBUMS)
        if (stats.repeat != null) add(P_REPEAT)
        if (stats.newSongCount > 0) add(P_DISCOVERIES)
        add(P_RECEIPT)
        add(P_END)
    }

    fun stepIndexForPage(page: Int): Int = when (page) {
        P_ARTISTS -> activeSteps.indexOf(P_ARTIST)
        P_SONGS, P_MELODY -> activeSteps.indexOf(P_SONG)
        else -> activeSteps.indexOf(page)
    }
}

/** Screen-space (px) positions of the page the story starts from and goes back into. */
@Immutable
internal class RecapAnchors(
    /** The card on the expanded page, where the story picks it up. */
    val expandedCard: Rect,
    /** The card in the collapsed header, where the story leaves it. */
    val headerCard: Rect,
    val headerHeight: Float,
    val topInset: Float,
)

internal const val StoryPageCount = 22
internal const val P_HEY = 0
internal const val P_JOURNEY = 1
internal const val P_MONTH = 2
internal const val P_WEEKDAY = 3
internal const val P_RHYTHM = 4
internal const val P_HABITS = 5
internal const val P_ARTISTS = 6
internal const val P_ARTIST = 7
internal const val P_SONGS = 8
internal const val P_MELODY = 9
internal const val P_SONG = 10
internal const val P_REPEAT = 11
internal const val P_DISCOVERIES = 12
internal const val P_RECEIPT = 13
internal const val P_END = 14
internal const val P_MINUTES_CASCADE = 15
internal const val P_FIRST_SONG = 16
internal const val P_SONG_3 = 17
internal const val P_SONG_2 = 18
internal const val P_SONG_1 = 19
internal const val P_ALBUMS = 20
internal const val P_GENRES = 21

internal val StoryDark = Color(0xFF0C0C0C)
internal val HeaderGrey = Color(0xFF1C1C1C)
internal val StoryTextDark = Color(0xFF111111)
internal val HeaderText = Color(0xFF272727)
internal val StoryDots = Color(0xFF171717)
internal val HeaderDots = Color(0xFF262626)

internal val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

internal suspend fun Animatable<Float, AnimationVector1D>.go(target: Float, ms: Int, easing: Easing = Emphasized, delayMs: Int = 0) {
    animateTo(target, tween(ms, delayMs, easing))
}

private suspend fun together(vararg blocks: suspend CoroutineScope.() -> Unit) = coroutineScope {
    blocks.forEach { launch(block = it) }
}

@Stable
internal class PageAnim {
    val enter = Animatable(0f)
    val exit = Animatable(0f)
}

/** Sizes on the actual screen, plus a mapping from the 852dp-tall mock. */
@Immutable
internal class StoryGeometry(val width: Float, val height: Float, val top: Float, val density: Float) {
    fun dp(v: Float): Float = v * density

    /** A y from the mock (an 852dp-tall phone), proportionally on this one. */
    fun fy(mockDp: Float): Float = mockDp / 852f * height

    val inset: Float get() = dp(36f)

    /** Avatar centre x, centre y and diameter for a page. */
    fun avatar(page: Int): FloatArray = when (page) {
        P_HEY -> floatArrayOf(width / 2f, height * 0.43f, dp(127f))
        P_JOURNEY -> slot(dp(33f), top + dp(95f), dp(91f))
        P_MINUTES_CASCADE -> slot(dp(33f), top + dp(91f), dp(76f))
        P_FIRST_SONG -> slot(dp(33f), top + dp(91f), dp(76f))
        P_MONTH -> slot(dp(33f), top + dp(106f), dp(143f))
        P_WEEKDAY -> slot(dp(33f), top + dp(91f), dp(85f))
        P_RHYTHM -> slot(dp(33f), top + dp(91f), dp(76f))
        P_HABITS -> slot(dp(33f), top + dp(91f), dp(76f))
        else -> floatArrayOf(width / 2f, top + dp(44f), dp(36f))
    }

    private fun slot(left: Float, top: Float, d: Float) = floatArrayOf(left + d / 2f, top + d / 2f, d)
}

/** Every animated value that outlives a single page. */
@Stable
internal class StoryState(val geo: StoryGeometry, startCard: Rect) {
    val reveal = Animatable(0f)
    val backdrop = Animatable(1f)

    /** 1 = the whole screen; 0 = closed down to a horizontal band. */
    val band = Animatable(1f)

    /** 0 = the whole screen; 1 = clipped to the page header (the way back). */
    val headerClip = Animatable(0f)

    /** Colours: 0 = story dark, 1 = page header grey. */
    val toHeader = Animatable(0f)
    val mesh = Animatable(0f)
    val dots = Animatable(1f)
    var paletteFrom by mutableStateOf(RecapPalette.Fallback)
    var paletteTo by mutableStateOf(RecapPalette.Fallback)
    val paletteMix = Animatable(1f)

    val text = GiantTextState("YUMA", half = 4, filledRows = 0..0).also { it.color = { textColor() } }

    val cardX = Animatable(startCard.left)
    val cardY = Animatable(startCard.top)
    val cardRot = Animatable(0f)
    val cardAlpha = Animatable(1f)
    var cardBack by mutableStateOf(true)
    val scan = Animatable(0f)

    val avX = Animatable(geo.avatar(P_HEY)[0])
    val avY = Animatable(geo.avatar(P_HEY)[1])
    val avD = Animatable(geo.avatar(P_HEY)[2])
    val avRing = Animatable(0f)
    val avRingAlpha = Animatable(1f)
    val avAlpha = Animatable(0f)
    val avPop = Animatable(0f)

    val pages = List(StoryPageCount) { PageAnim() }
    var page by mutableIntStateOf(-1)
    var swipeOpen by mutableStateOf(false)
    var dragX by mutableFloatStateOf(0f)
    var isPaused by mutableStateOf(false)
    var sheetOpen by mutableStateOf(false)
    var isInteracting by mutableStateOf(false)
    var stepProgress by mutableFloatStateOf(0f)

    // artists
    val spin = Animatable(-2.6f)
    val spinGlow = Animatable(0f)
    val heroArtist = Animatable(0f)
    val artistListHandOff = Animatable(0f)

    // songs
    val gridDrift = Animatable(0f)
    val gridPick = Animatable(0f)
    val heroCover = Animatable(0f)
    val heroCoverUp = Animatable(0f)

    fun palette(): RecapPalette = lerp(paletteFrom, paletteTo, paletteMix.value)

    fun backgroundColor(): Color = lerp(StoryDark, HeaderGrey, toHeader.value)

    fun textColor(): Color {
        val dark = lerp(StoryTextDark, HeaderText, toHeader.value)
        return lerp(dark, Color.White.copy(alpha = 0.06f), mesh.value)
    }

    fun dotColor(): Color = lerp(StoryDots, HeaderDots, toHeader.value)

    suspend fun crossfadePalette(to: RecapPalette, ms: Int) {
        paletteFrom = palette()
        paletteTo = to
        paletteMix.snapTo(0f)
        paletteMix.go(1f, ms, FastOutSlowInEasing)
    }

    suspend fun avatarTo(page: Int, ms: Int = 900, delayMs: Int = 0) = together(
        { avX.go(geo.avatar(page)[0], ms, delayMs = delayMs) },
        { avY.go(geo.avatar(page)[1], ms, delayMs = delayMs) },
        { avD.go(geo.avatar(page)[2], ms, delayMs = delayMs) },
    )
}

internal enum class StoryGesture { TapRight, TapLeft, SwipeLeft, SwipeRight, SwipeDown }

// a page has been up at least this long before a tap moves the story on
private const val MinPageMillis = 350L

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
        val startCard = remember(o) { local(anchors.expandedCard) }
        val headerCard = remember(o) { local(anchors.headerCard) }
        val headerBottom = anchors.headerHeight - o.y
        val s = remember(geo) { StoryState(geo, startCard) }
        val currentData by rememberUpdatedState(data)
        val director = remember(s) {
            StoryDirector(s, { currentData }, gestures, snippet, haptics::performHapticFeedback, startCard, headerCard)
        }

        // palettes and pictures, fetched before they're needed
        LaunchedEffect(data) {
            val urls = data.artists.map { it.thumbnailUrl } + data.songs.map { it.thumbnailUrl } + data.heroSong?.artistThumbnailUrl
            urls.filterNotNull().distinct().forEach { url ->
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url.resize(544, 544)).build())
            }
            director.artistPalette = RecapPalettes.extract(context, data.heroArtist?.thumbnailUrl ?: data.heroSong?.thumbnailUrl)
            director.songPalette = RecapPalettes.extract(context, data.heroSong?.thumbnailUrl)
        }

        LaunchedEffect(director) {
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
            // the page draws its card on its next frame; leave ours over it until then
            withFrameNanos { }
            withFrameNanos { }
            s.backdrop.go(0f, 260, LinearEasing)
            currentOnClosed()
        }

        val swipeThreshold = with(density) { 56.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = s.reveal.value
                    alpha = r
                    val entryScale = lerpF(0.94f, 1f, easeOutCubic(r))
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
            // the scene, clipped to the band on the way in and to the header on the way out
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val path = Path()
                        val corner = 26.dp.toPx()
                        onDrawWithContent {
                            val hc = s.headerClip.value
                            val b = s.band.value
                            when {
                                hc > 0f -> {
                                    val bottom = lerpF(size.height, headerBottom, hc)
                                    val r = corner * hc
                                    path.reset()
                                    path.addRoundRect(
                                        RoundRect(
                                            rect = Rect(0f, 0f, size.width, bottom),
                                            bottomLeft = CornerRadius(r),
                                            bottomRight = CornerRadius(r),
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
                    },
            ) {
                // backdrop colour, the moving palette, the words, the dots
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(s.backgroundColor())
                            val vignette = (1f - s.mesh.value) * (1f - s.toHeader.value)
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
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .giantText(s.text, time, measurer)
                        .recapDots(color = { s.dotColor() }, alpha = { s.dots.value }),
                )

                val anchorSpec = top20AnchorSpec(s.page, data)
                var logoBarHeightPx by remember { mutableIntStateOf(0) }
                var top20BarHeightPx by remember { mutableIntStateOf(0) }
                val bottomInsetPx = if (s.toHeader.value < 0.1f && anchorSpec != null) {
                    maxOf(top20BarHeightPx, logoBarHeightPx)
                } else {
                    logoBarHeightPx
                }
                val bottomInsetDp = with(LocalDensity.current) { bottomInsetPx.toDp() }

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

                StoryLogo(
                    s,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .onSizeChanged { logoBarHeightPx = it.height },
                )
                StoryAvatar(s, data)
                StoryCard(s, data, payload, caption, time, cardWidth = startCard.width)
                StoryProgressBars(s, data)
                StoryTopControls(
                    s = s,
                    snippet = snippet,
                    onClose = { exitRequests.trySend(Unit) },
                    modifier = Modifier.align(Alignment.TopEnd),
                )
                StoryNavCue(
                    s = s,
                    hasTop20Anchor = anchorSpec != null,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                var activeTop20Kind by remember { mutableStateOf<RecapTop20Kind?>(null) }
                LaunchedEffect(activeTop20Kind) {
                    s.sheetOpen = activeTop20Kind != null
                }
                if (s.toHeader.value < 0.1f && anchorSpec != null) {
                    val count = top20Count(anchorSpec.second, data)
                    RecapTop20Anchor(
                        label = stringResource(anchorSpec.first, count),
                        onClick = { activeTop20Kind = anchorSpec.second },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .onSizeChanged { top20BarHeightPx = it.height },
                    )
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

@Composable
private fun StoryProgressBars(s: StoryState, data: RecapStoryData) {
    val total = data.activeSteps.size
    if (total <= 0) return
    val currentStep = data.stepIndexForPage(s.page)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .graphicsLayer { alpha = (1f - s.toHeader.value).coerceIn(0f, 1f) },
    ) {
        for (i in 0 until total) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawRect(Color.White.copy(alpha = 0.25f))
                        val fill = when {
                            i < currentStep -> 1f
                            i == currentStep -> s.stepProgress.coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (fill > 0f) {
                            drawRect(Color.White, size = Size(size.width * fill, size.height))
                        }
                    },
            )
        }
    }
}

@Composable
private fun StoryTopControls(
    s: StoryState,
    snippet: RecapSnippetPlayer,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 24.dp, end = 16.dp)
            .graphicsLayer { alpha = (1f - s.toHeader.value).coerceIn(0f, 1f) },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable { snippet.setMuted(!snippet.isMuted) },
        ) {
            Icon(
                painter = painterResource(if (snippet.isMuted) R.drawable.volume_off else R.drawable.volume_up),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onClose),
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun top20AnchorSpec(page: Int, data: RecapStoryData): Pair<Int, RecapTop20Kind>? = when (page) {
    P_ARTISTS, P_ARTIST -> if (data.stats.topArtists.isNotEmpty()) {
        R.string.rc_story_top20_artists_cta to RecapTop20Kind.Artists
    } else {
        null
    }
    P_SONGS, P_SONG, P_SONG_3, P_SONG_2, P_SONG_1 -> if (data.stats.topSongs.isNotEmpty()) {
        R.string.rc_story_top20_songs_cta to RecapTop20Kind.Songs
    } else {
        null
    }
    P_ALBUMS -> if (data.stats.topAlbums.isNotEmpty()) {
        R.string.rc_story_top20_albums_cta to RecapTop20Kind.Albums
    } else {
        null
    }
    else -> null
}

@Composable
private fun StoryNavCue(
    s: StoryState,
    hasTop20Anchor: Boolean,
    modifier: Modifier = Modifier,
) {
    val show by remember(s, hasTop20Anchor) {
        derivedStateOf { s.swipeOpen && s.page != P_END && s.toHeader.value < 0.1f && !hasTop20Anchor }
    }
    val alpha by animateFloatAsState(
        targetValue = if (show) 0.55f else 0f,
        animationSpec = tween(250),
        label = "recapNavCue",
    )
    if (alpha > 0.01f) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = modifier
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
                .graphicsLayer { this.alpha = alpha },
        ) {
            Text(
                text = stringResource(R.string.rc_story_nav_cue),
                style = recapBold(12f, tracking = 0.2f).copy(color = Color.White),
            )
            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

private suspend fun animateDragBack(s: StoryState) {
    val a = Animatable(s.dragX)
    a.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) { s.dragX = value }
}

// ---------------------------------------------------------------------------------------------
// Persistent elements

@Composable
private fun StoryLogo(s: StoryState, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.small_icon),
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.45f),
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 24.dp, bottom = 14.dp)
            .size(22.dp, 24.dp)
            .graphicsLayer {
                alpha = (1f - s.toHeader.value).coerceIn(0f, 1f)
            },
    )
}

/** Puts a fixed-size child at the parent's top-left so graphicsLayer translations are absolute. */
private fun Modifier.layoutAtOrigin(): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(p.width, p.height) { p.place(0, 0) }
    },
)

private const val AvatarBaseDp = 160

@Composable
private fun StoryAvatar(s: StoryState, data: RecapStoryData) {
    Box(
        modifier = Modifier
            .requiredSize(AvatarBaseDp.dp)
            .layoutAtOrigin()
            .graphicsLayer {
                val base = AvatarBaseDp.dp.toPx()
                translationX = s.avX.value - base / 2f
                translationY = s.avY.value - base / 2f
                val k = s.avD.value / base * s.avPop.value
                scaleX = k
                scaleY = k
                alpha = s.avAlpha.value
            }
            .drawBehind {
                val ring = lerp(Color.White, Color(0xFF626262), s.avRing.value)
                drawCircle(ring, alpha = s.avRingAlpha.value)
            }
            .padding((AvatarBaseDp * 0.075f).dp)
            .clip(CircleShape)
            .background(Color(0xFFE8E8E8)),
        contentAlignment = Alignment.Center,
    ) {
        if (data.photo != null) {
            AsyncImage(
                model = data.photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = data.name.first().uppercase(),
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 64.sp,
                color = Color(0xFF2C2C2E),
            )
        }
    }
}

@Composable
private fun StoryCard(s: StoryState, data: RecapStoryData, payload: String, caption: String, time: RecapTime, cardWidth: Float) {
    val density = LocalDensity.current
    val widthDp = with(density) { cardWidth.toDp() }
    val deviceTilt = rememberDeviceTilt()
    Box(
        modifier = Modifier
            .requiredSize(widthDp, widthDp / IdCardAspect)
            .layoutAtOrigin()
            .graphicsLayer {
                translationX = s.cardX.value
                translationY = s.cardY.value
                rotationZ = s.cardRot.value
                rotationX = deviceTilt.rotationX
                rotationY = deviceTilt.rotationY
                alpha = s.cardAlpha.value
                cameraDistance = 16f * this.density
            },
    ) {
        if (s.cardBack) {
            IdCardBack(
                username = data.username,
                payload = payload,
                caption = caption,
                scratch = null,
                time = time,
                scan = { s.scan.value },
                verdict = { ScanVerdict.Valid },
            )
        } else {
            ProfileIdCard(
                username = data.username,
                photo = data.photo,
                cardNumber = data.cardNumber,
                joinedText = data.joinedText,
                showIdCardOf = true,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The script

internal class StoryDirector(
    private val s: StoryState,
    private val dataProvider: () -> RecapStoryData,
    private val gestures: Channel<StoryGesture>,
    private val snippet: RecapSnippetPlayer,
    private val haptic: (HapticFeedbackType) -> Unit,
    private val startCard: Rect,
    private val headerCard: Rect,
) {
    private val data: RecapStoryData get() = dataProvider()
    var artistPalette: RecapPalette = RecapPalette.Fallback
    var songPalette: RecapPalette = RecapPalette.Fallback
    var returning = false
        private set
    var covered = false
        private set

    private val geo get() = s.geo

    /** The card's spot on the last page: where the header card is, a little lower. */
    private val endCardTop get() = geo.top + geo.dp(175f)

    private enum class StepAction { Next, Prev, Close }

    suspend fun run(onCovered: () -> Unit): Boolean {
        intro(onCovered)
        val initialSongId = data.heroSong?.id ?: data.stats.topSongs.firstOrNull()?.id
        initialSongId?.let { snippet.play(it, fadeInMs = 1600L) }
        hey()
        var index = 0
        var prevRenderedPage = P_HEY
        var goingBack = false
        while (index in data.activeSteps.indices) {
            val targetPage = data.activeSteps[index]
            syncAudioForPage(targetPage)
            s.stepProgress = 0f
            var action: StepAction
            coroutineScope {
                val enterJob = launch { enterStep(targetPage, prevRenderedPage, goingBack) }
                action = awaitStepAction(index, targetPage)
                enterJob.cancel()
            }
            prevRenderedPage = targetPage
            val liveSteps = data.activeSteps
            val liveIndex = liveSteps.indexOf(targetPage).takeIf { it >= 0 } ?: index
            when (action) {
                StepAction.Next -> {
                    if (liveIndex < liveSteps.lastIndex) {
                        goingBack = false
                        index = liveIndex + 1
                    } else {
                        return false
                    }
                }
                StepAction.Prev -> {
                    if (liveIndex > 0) {
                        goingBack = true
                        index = liveIndex - 1
                    }
                }
                StepAction.Close -> return true
            }
        }
        return false
    }

    private fun syncAudioForPage(page: Int) {
        val songId = when (page) {
            P_FIRST_SONG -> data.stats.firstSong?.song?.id ?: data.heroSong?.id
            P_SONG_3 -> data.songs.getOrNull(2)?.id ?: data.heroSong?.id
            P_SONG_2 -> data.songs.getOrNull(1)?.id ?: data.heroSong?.id
            P_SONG_1 -> data.songs.getOrNull(0)?.id ?: data.heroSong?.id
            P_ALBUMS -> data.stats.topAlbums.firstOrNull()?.previewSong?.id ?: data.heroSong?.id
            P_ARTISTS, P_ARTIST -> data.heroArtist?.topSong?.id ?: data.heroSong?.id
            P_REPEAT -> data.stats.repeat?.song?.id ?: data.heroSong?.id
            else -> data.heroSong?.id ?: data.stats.topSongs.firstOrNull()?.id
        }
        if (songId != null) {
            snippet.play(songId, fadeInMs = 700L)
        }
    }

    private fun stepDurationMs(page: Int): Long = when (page) {
        P_MONTH -> 3500L
        P_ARTIST -> 8500L
        P_GENRES -> 7000L
        P_SONG -> 9500L
        P_SONG_3, P_SONG_2, P_SONG_1 -> 7500L
        P_ALBUMS -> 9000L
        P_END -> 1200L
        else -> 6500L
    }

    private suspend fun awaitStepAction(stepIndex: Int, stepPage: Int): StepAction {
        while (gestures.tryReceive().isSuccess) {}
        s.swipeOpen = stepPage != P_END
        val openedAt = SystemClock.uptimeMillis()
        val durationMs = stepDurationMs(stepPage)
        val isLast = stepPage == P_END || stepIndex >= data.activeSteps.lastIndex
        var action: StepAction? = null
        try {
            coroutineScope {
                val timerJob = launch {
                    if (stepPage == P_ALBUMS) return@launch
                    var elapsed = 0L
                    var lastFrame = SystemClock.uptimeMillis()
                    while (elapsed < durationMs) {
                        delay(16L)
                        val now = SystemClock.uptimeMillis()
                        if (!s.isPaused && !s.sheetOpen && !s.isInteracting) {
                            elapsed += (now - lastFrame).coerceAtMost(100L)
                            s.stepProgress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
                        }
                        lastFrame = now
                    }
                    if (!isLast) {
                        action = StepAction.Next
                        gestures.trySend(StoryGesture.TapRight)
                    }
                }
                while (action == null) {
                    val gesture = gestures.receive()
                    if (action != null) break
                    if (SystemClock.uptimeMillis() - openedAt < MinPageMillis) continue
                    action = when (gesture) {
                        StoryGesture.TapRight, StoryGesture.SwipeLeft -> StepAction.Next
                        StoryGesture.TapLeft, StoryGesture.SwipeRight ->
                            if (stepIndex > 0) StepAction.Prev else null
                        StoryGesture.SwipeDown -> if (stepPage == P_END) null else StepAction.Close
                    }
                }
                timerJob.cancel()
            }
        } finally {
            s.swipeOpen = false
            s.isInteracting = false
        }
        haptic(HapticFeedbackType.SegmentTick)
        return action ?: StepAction.Next
    }

    private suspend fun enterStep(targetPage: Int, prevPage: Int, goingBack: Boolean) {
        for (i in 0 until StoryPageCount) {
            if (i != targetPage && i != prevPage) {
                s.pages[i].enter.snapTo(0f)
                s.pages[i].exit.snapTo(0f)
            }
        }
        s.pages[targetPage].enter.snapTo(0f)
        s.pages[targetPage].exit.snapTo(0f)
        if (!goingBack) {
            when (targetPage) {
                P_JOURNEY -> journey()
                P_MINUTES_CASCADE -> minutesCascade(prevPage)
                P_FIRST_SONG -> firstSong(prevPage)
                P_MONTH -> month()
                P_WEEKDAY -> weekday()
                P_RHYTHM -> rhythm()
                P_HABITS -> habits()
                P_ARTIST -> {
                    s.spin.snapTo(-2.6f)
                    s.spinGlow.snapTo(0f)
                    s.heroArtist.snapTo(0f)
                    s.artistListHandOff.snapTo(0f)
                    s.pages[P_ARTISTS].enter.snapTo(0f)
                    s.pages[P_ARTISTS].exit.snapTo(0f)
                    s.pages[P_ARTIST].enter.snapTo(0f)
                    s.pages[P_ARTIST].exit.snapTo(0f)
                    artists(prevPage)
                }
                P_GENRES -> genresReel(prevPage)
                P_SONG -> {
                    s.gridDrift.snapTo(0f)
                    s.gridPick.snapTo(0f)
                    s.heroCover.snapTo(0f)
                    s.heroCoverUp.snapTo(0f)
                    s.pages[P_SONGS].enter.snapTo(0f)
                    s.pages[P_SONGS].exit.snapTo(0f)
                    s.pages[P_MELODY].enter.snapTo(0f)
                    s.pages[P_MELODY].exit.snapTo(0f)
                    s.pages[P_SONG].enter.snapTo(0f)
                    s.pages[P_SONG].exit.snapTo(0f)
                    if (prevPage == P_ARTIST || prevPage == P_GENRES) {
                        songsFromArtist(prevPage)
                    } else {
                        songsFromWeekday(prevPage)
                    }
                    melody()
                }
                P_SONG_3 -> countdownSong(P_SONG_3, prevPage)
                P_SONG_2 -> countdownSong(P_SONG_2, prevPage)
                P_SONG_1 -> countdownSong(P_SONG_1, prevPage)
                P_ALBUMS -> albumsDeck(prevPage)
                P_REPEAT -> repeatPage(prevPage)
                P_DISCOVERIES -> discoveries(prevPage)
                P_RECEIPT -> receipt(prevPage)
                P_END -> end()
            }
        } else {
            enterStepBackward(targetPage, prevPage)
        }
    }

    private fun isMeshPage(page: Int): Boolean =
        page in P_ARTISTS..P_END || page in P_SONG_3..P_GENRES

    private suspend fun enterStepBackward(targetPage: Int, prevPage: Int) {
        if (prevPage == P_ARTIST) {
            s.artistListHandOff.snapTo(0f)
            s.pages[P_ARTISTS].enter.snapTo(0f)
            s.pages[P_ARTISTS].exit.snapTo(0f)
        }
        if (prevPage == P_SONG) {
            s.pages[P_SONGS].enter.snapTo(0f)
            s.pages[P_SONGS].exit.snapTo(0f)
            s.pages[P_MELODY].enter.snapTo(0f)
            s.pages[P_MELODY].exit.snapTo(0f)
        }
        val targetIsMesh = isMeshPage(targetPage)
        val prevIsMesh = isMeshPage(prevPage)
        showPage(targetPage)
        when (targetPage) {
            P_ARTIST -> {
                val n = data.artists.size.coerceAtLeast(1)
                s.spin.snapTo(3f * n)
                s.spinGlow.snapTo(1f)
                s.heroArtist.snapTo(1f)
                s.artistListHandOff.snapTo(0f)
                s.pages[P_ARTISTS].enter.snapTo(1f)
                s.pages[P_ARTISTS].exit.snapTo(1f)
                together(
                    { s.pages[prevPage].exit.go(1f, 520, FastOutSlowInEasing) },
                    { s.crossfadePalette(artistPalette, 700) },
                    { s.pages[P_ARTIST].enter.go(1f, 1200, LinearEasing, delayMs = 150) },
                    { s.artistListHandOff.go(1f, 800, FastOutSlowInEasing, delayMs = 300) },
                )
            }
            P_SONG -> {
                s.gridPick.snapTo(1f)
                s.heroCover.snapTo(1f)
                s.heroCoverUp.snapTo(1f)
                s.pages[P_SONGS].enter.snapTo(1f)
                s.pages[P_SONGS].exit.snapTo(1f)
                s.pages[P_MELODY].enter.snapTo(0f)
                s.pages[P_MELODY].exit.snapTo(1f)
                together(
                    { s.pages[prevPage].exit.go(1f, 520, FastOutSlowInEasing) },
                    { s.crossfadePalette(songPalette, 700) },
                    { s.pages[P_SONG].enter.go(1f, 1200, LinearEasing, delayMs = 150) },
                )
            }
            else -> {
                together(
                    { s.pages[prevPage].exit.go(1f, 520, FastOutSlowInEasing) },
                    {
                        if (prevIsMesh && !targetIsMesh) {
                            launch { s.mesh.go(0f, 700, FastOutSlowInEasing) }
                            launch { s.dots.go(1f, 700) }
                            launch { s.text.alpha.go(1f, 700) }
                            launch { s.avRingAlpha.go(1f, 500) }
                        }
                        if (prevPage == P_END && targetPage != P_END) {
                            launch { s.text.alpha.go(0f, 500) }
                            launch { s.avAlpha.go(1f, 500) }
                        }
                    },
                    { s.avatarTo(targetPage, 700) },
                    { restoreTextPlaneFor(targetPage) },
                    {
                        val backPalette = when (targetPage) {
                            P_SONG_3 -> data.songs.getOrNull(2)?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
                            P_SONG_2 -> data.songs.getOrNull(1)?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
                            P_SONG_1 -> data.songs.getOrNull(0)?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
                            P_ALBUMS -> data.stats.topAlbums.firstOrNull()?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
                            P_GENRES -> artistPalette
                            else -> null
                        }
                        if (backPalette != null) s.crossfadePalette(backPalette, 700)
                    },
                    { s.pages[targetPage].enter.go(1f, 1200, LinearEasing, delayMs = 150) },
                )
            }
        }
    }

    private suspend fun restoreTextPlaneFor(page: Int) {
        when (page) {
            P_JOURNEY, P_MINUTES_CASCADE, P_FIRST_SONG -> together(
                { s.text.offsetY.go(-geo.dp(46f), 700) },
                {
                    for (i in -4..-2) launch { s.text.row(i).slideIn("YUMA", 650) }
                    for (i in -1..4) launch { s.text.row(i).slideOut(500) }
                },
            )
            P_MONTH -> together(
                { s.text.offsetY.go(-geo.dp(46f), 700) },
                {
                    for (i in -4..-2) launch { s.text.row(i).slideOut(500) }
                    launch { s.text.row(4).slideOut(500) }
                    for (i in -1..3) launch { s.text.row(i).slideIn(data.monthName.uppercase(), 650) }
                },
            )
            P_WEEKDAY, P_RHYTHM, P_HABITS -> {
                val dayWord = java.time.DayOfWeek.of(data.favouriteDay + 1).displayName().uppercase()
                together(
                    { s.text.offsetY.go(0f, 700) },
                    {
                        for (i in -4..4) launch { s.text.row(i).slideIn(dayWord, 650) }
                    },
                )
            }
        }
    }

    private suspend fun showPage(page: Int) {
        s.page = page
    }

    // -- clean scale/fade entry straight into the three-column kinetic reveal --------------------
    private suspend fun intro(onCovered: () -> Unit) {
        s.cardAlpha.snapTo(0f)
        s.cardBack = false
        s.text.centerX.snapTo(0.5f)
        s.text.row(-1).fill.snapTo(1f)
        s.text.row(1).fill.snapTo(1f)
        s.reveal.go(1f, 380, Emphasized)
        covered = true
        onCovered()
    }

    // -- columns warp into rows, the avatar pops -------------------------------------------------
    private suspend fun hey() {
        showPage(P_HEY)
        together(
            { s.text.rotation.go(0f, 1200, androidx.compose.animation.core.FastOutSlowInEasing) },
            { s.text.scale.go(0.74f, 1200, androidx.compose.animation.core.FastOutSlowInEasing) },
            {
                for (i in listOf(-2, 2, -3, 3, -4, 4)) {
                    launch { s.text.row(i).slideIn("YUMA", 1000) }
                    delay(70)
                }
            },
            {
                delay(520)
                s.avAlpha.snapTo(1f)
                haptic(HapticFeedbackType.ContextClick)
                s.avPop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
            },
            { s.pages[P_HEY].enter.go(1f, 800, delayMs = 760) },
        )
        delay(1300)
    }

    // -- the words climb, leaving room for the first story ---------------------------------------
    private suspend fun journey() {
        showPage(P_JOURNEY)
        together(
            { s.pages[P_HEY].exit.go(1f, 420) },
            { s.avatarTo(P_JOURNEY, 950) },
            { s.avRing.go(1f, 950) },
            { s.text.offsetY.go(-geo.dp(46f), 1100) },
            {
                for (i in -1..4) {
                    launch { s.text.row(i).slideOut(620) }
                    delay(60)
                }
            },
            { s.pages[P_JOURNEY].enter.go(1f, 2200, LinearEasing, delayMs = 380) },
        )
    }

    private suspend fun minutesCascade(prevPage: Int) {
        showPage(P_MINUTES_CASCADE)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.avatarTo(P_MINUTES_CASCADE, 900, delayMs = 80) },
            { s.pages[P_MINUTES_CASCADE].enter.go(1f, 1800, LinearEasing, delayMs = 260) },
        )
    }

    private suspend fun firstSong(prevPage: Int) {
        showPage(P_FIRST_SONG)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.avatarTo(P_FIRST_SONG, 900, delayMs = 80) },
            { s.pages[P_FIRST_SONG].enter.go(1f, 1600, LinearEasing, delayMs = 260) },
        )
    }

    private suspend fun month() {
        showPage(P_MONTH)
        val prevPage = when {
            data.stats.firstSong != null -> P_FIRST_SONG
            data.stats.totalMs > 0L -> P_MINUTES_CASCADE
            else -> P_JOURNEY
        }
        together(
            { s.pages[prevPage].exit.go(1f, 700, FastOutSlowInEasing) },
            { s.avatarTo(P_MONTH, 950, delayMs = 120) },
            {
                delay(260)
                for (i in -1..3) {
                    launch { s.text.row(i).slideIn(data.monthName.uppercase(), 1000) }
                    delay(80)
                }
            },
            { s.pages[P_MONTH].enter.go(1f, 2000, LinearEasing, delayMs = 420) },
        )
    }

    private suspend fun weekday() {
        showPage(P_WEEKDAY)
        val dayWord = java.time.DayOfWeek.of(data.favouriteDay + 1).displayName().uppercase()
        together(
            { s.pages[P_MONTH].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.avatarTo(P_WEEKDAY, 950, delayMs = 100) },
            { s.text.offsetY.go(0f, 1200, delayMs = 300) },
            {
                // the month leaves first, then every row becomes the day
                for (i in 3 downTo -1) {
                    launch { s.text.row(i).slideOut(520) }
                    delay(50)
                }
                delay(380)
                for (i in -4..4) {
                    launch { s.text.row(i).slideIn(dayWord, 950) }
                    delay(60)
                }
            },
            { s.pages[P_WEEKDAY].enter.go(1f, 2000, LinearEasing, delayMs = 560) },
        )
    }

    private suspend fun rhythm() {
        showPage(P_RHYTHM)
        together(
            { s.pages[P_WEEKDAY].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.avatarTo(P_RHYTHM, 900, delayMs = 80) },
            { s.pages[P_RHYTHM].enter.go(1f, 1600, LinearEasing, delayMs = 280) },
        )
    }

    private suspend fun habits() {
        showPage(P_HABITS)
        together(
            { s.pages[P_RHYTHM].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.avatarTo(P_HABITS, 900, delayMs = 80) },
            { s.pages[P_HABITS].enter.go(1f, 1600, LinearEasing, delayMs = 280) },
        )
    }

    // -- the colour arrives; the top ten spin past and stop on #1 --------------------------------
    private suspend fun artists(prevPage: Int) {
        showPage(P_ARTISTS)
        val n = data.artists.size.coerceAtLeast(1)
        together(
            { s.pages[prevPage].exit.go(1f, 600, FastOutSlowInEasing) },
            { s.text.alpha.go(0f, 900, FastOutSlowInEasing) },
            { s.dots.go(0f, 900) },
            {
                s.crossfadePalette(artistPalette, 10)
                s.mesh.go(1f, 1400, FastOutSlowInEasing)
            },
            { s.avatarTo(P_ARTISTS, 1000) },
            { s.avRingAlpha.go(0f, 700) },
            { s.pages[P_ARTISTS].enter.go(1f, 1000, delayMs = 250) },
            {
                // three laps, decelerating onto the hero (lap * n is always artist #1)
                s.spin.animateTo(3f * n, tween(3600, 250, CubicBezierEasing(0.35f, 0.1f, 0.15f, 1f)))
            },
        )
        haptic(HapticFeedbackType.Confirm)
        s.spinGlow.go(1f, 1100, LinearEasing)
        showPage(P_ARTIST)
        data.heroArtist?.topSong?.let { snippet.play(it.id) }
        together(
            { s.heroArtist.go(1f, 1000) },
            { s.pages[P_ARTISTS].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.pages[P_ARTIST].enter.go(1f, 2400, LinearEasing, delayMs = 300) },
            { s.artistListHandOff.go(1f, 900, FastOutSlowInEasing, delayMs = 950) },
        )
    }

    private suspend fun genresReel(prevPage: Int) {
        showPage(P_GENRES)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing) },
            { s.pages[P_GENRES].enter.go(1f, 1800, LinearEasing, delayMs = 180) },
        )
    }

    private suspend fun songsFromArtist(prevPage: Int = P_ARTIST) {
        val heroTrackId = data.heroArtist?.topSong?.id
        val sameTrack = heroTrackId != null && heroTrackId == data.heroSong?.id
        showPage(P_SONGS)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.crossfadePalette(songPalette, 1400) },
            { s.pages[P_SONGS].enter.go(1f, 1400, delayMs = 150) },
            { s.gridDrift.go(1f, 3800, LinearEasing) },
        )
        pickTopSong(skipPlay = sameTrack)
    }

    private suspend fun songsFromWeekday(prevPage: Int) {
        showPage(P_SONGS)
        together(
            { s.pages[prevPage].exit.go(1f, 600, FastOutSlowInEasing) },
            { s.text.alpha.go(0f, 900) },
            { s.dots.go(0f, 900) },
            {
                s.crossfadePalette(songPalette, 10)
                s.mesh.go(1f, 1400, FastOutSlowInEasing)
            },
            { s.avatarTo(P_ARTISTS, 1000) },
            { s.avRingAlpha.go(0f, 700) },
            { s.pages[P_SONGS].enter.go(1f, 1400, delayMs = 150) },
            { s.gridDrift.go(1f, 3800, LinearEasing) },
        )
        pickTopSong(skipPlay = false)
    }

    private suspend fun pickTopSong(skipPlay: Boolean) {
        haptic(HapticFeedbackType.Confirm)
        s.gridPick.go(1f, 800)
        showPage(P_MELODY)
        if (!skipPlay) {
            data.heroSong?.let { snippet.play(it.id, fadeInMs = 2200) }
        }
        together(
            { s.heroCover.go(1f, 1000) },
            { s.pages[P_SONGS].exit.go(1f, 600, FastOutSlowInEasing) },
            { s.pages[P_MELODY].enter.go(1f, 1000, delayMs = 300) },
        )
    }

    // -- "Hear the melody.." holds, then becomes the top song's page -----------------------------
    private suspend fun melody() {
        delay(3200)
        showPage(P_SONG)
        together(
            { s.heroCoverUp.go(1f, 1000) },
            { s.pages[P_MELODY].exit.go(1f, 500, FastOutSlowInEasing) },
            { s.pages[P_SONG].enter.go(1f, 2000, LinearEasing, delayMs = 250) },
        )
    }

    private suspend fun countdownSong(pageId: Int, prevPage: Int) {
        showPage(pageId)
        val rankIdx = when (pageId) {
            P_SONG_3 -> 2
            P_SONG_2 -> 1
            else -> 0
        }
        val targetPalette = data.songs.getOrNull(rankIdx)?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing) },
            { s.crossfadePalette(targetPalette, 700) },
            { s.pages[pageId].enter.go(1f, 1400, LinearEasing, delayMs = 220) },
        )
    }

    private suspend fun albumsDeck(prevPage: Int) {
        showPage(P_ALBUMS)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing) },
            { s.pages[P_ALBUMS].enter.go(1f, 1400, LinearEasing, delayMs = 220) },
        )
    }

    private suspend fun repeatPage(prevPage: Int) {
        showPage(P_REPEAT)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.pages[P_REPEAT].enter.go(1f, 1500, LinearEasing, delayMs = 250) },
        )
    }

    private suspend fun discoveries(prevPage: Int) {
        showPage(P_DISCOVERIES)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.pages[P_DISCOVERIES].enter.go(1f, 1500, LinearEasing, delayMs = 250) },
        )
    }

    private suspend fun receipt(prevPage: Int) {
        showPage(P_RECEIPT)
        together(
            { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
            { s.pages[P_RECEIPT].enter.go(1f, 1300, delayMs = 250) },
        )
    }

    // -- the receipt drops away, the shareable summary carousel enters ----------------------------
    private suspend fun end() {
        showPage(P_END)
        s.cardBack = false
        s.cardAlpha.snapTo(0f)
        s.text.offsetY.snapTo(0f)
        together(
            { s.pages[P_RECEIPT].exit.go(1f, 700, EmphasizedAccelerate) },
            { s.avAlpha.go(0f, 500) },
            { s.text.alpha.go(0.9f, 1200, delayMs = 300) },
            {
                for (i in -4..4) {
                    launch { s.text.row(i).slideIn("YUMA", 1000) }
                    delay(50)
                }
            },
            { s.pages[P_END].enter.go(1f, 1300, LinearEasing, delayMs = 250) },
        )
    }

    // -- back into the page: the colour drains, the column returns, the card slots home ----------
    suspend fun returnToPage() {
        returning = true
        snippet.stop(500)
        val row0 = s.text.row(0)
        together(
            {
                s.page.takeIf { it in 0 until StoryPageCount }?.let {
                    s.pages[it].exit.go(1f, 520, FastOutSlowInEasing)
                }
            },
            { s.mesh.go(0f, 950, FastOutSlowInEasing) },
            { s.toHeader.go(1f, 950, FastOutSlowInEasing) },
            { s.dots.go(1f, 950) },
            { s.text.alpha.go(1f, 600) },
            {
                for (i in -4..4) if (i != 0) launch { s.text.row(i).slideOut(560) }
                if (row0.word != "YUMA" || row0.fill.value < 1f) row0.slideIn("YUMA", 700)
            },
            { s.text.rotation.go(90f, 1050, delayMs = 150) },
            { s.text.scale.go(1f, 1050, delayMs = 150) },
            { s.text.centerX.go(GiantTextState.PageColumnCenterX, 1050, delayMs = 150) },
            { s.text.offsetY.go(0f, 1050, delayMs = 150) },
            { s.avAlpha.go(0f, 300) },
            { s.cardAlpha.go(1f, 300) },
            { s.cardX.go(headerCard.left, 1000, delayMs = 120) },
            { s.cardY.go(headerCard.top, 1000, delayMs = 120) },
            { s.cardRot.go(0f, 800) },
            { s.headerClip.go(1f, 1000, delayMs = 160) },
        )
    }

    /** Back pressed mid-story: let everything go and fold home. */
    suspend fun abortToPage() {
        snippet.stop(400)
        together(
            {
                s.pages.forEach { p -> launch { p.exit.go(1f, 380, FastOutSlowInEasing) } }
            },
            {
                if (s.cardBack || s.cardAlpha.value < 0.5f) {
                    s.cardAlpha.snapTo(0f)
                    s.cardBack = false
                    s.cardRot.snapTo(0f)
                    s.cardX.snapTo(headerCard.left)
                    s.cardY.snapTo(headerCard.top + geo.dp(60f))
                }
            },
            { s.band.go(1f, 300) },
        )
        returnToPage()
    }
}

internal val DateLong: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)