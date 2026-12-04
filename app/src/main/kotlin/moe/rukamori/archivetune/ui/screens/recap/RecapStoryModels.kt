// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    val songPalette: RecapPalette
        get() = heroSong?.thumbnailUrl?.let { coverPalettes[it] } ?: RecapPalette.Fallback
    val artistPalette: RecapPalette
        get() = (heroArtist?.thumbnailUrl ?: heroSong?.thumbnailUrl)?.let { coverPalettes[it] } ?: songPalette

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
        if (heroSong != null) add(P_SONG)
        if (songs.size >= 3) add(P_SONG_3)
        if (songs.size >= 2) add(P_SONG_2)
        if (songs.isNotEmpty()) add(P_SONG_1)
        if (stats.topAlbums.isNotEmpty()) add(P_ALBUMS)
        if (stats.repeat != null) add(P_REPEAT)
        if (stats.newSongCount > 0) add(P_DISCOVERIES)
        if (genres.isNotEmpty()) add(P_GENRES)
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

internal suspend fun together(vararg blocks: suspend CoroutineScope.() -> Unit) = coroutineScope {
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
        else -> floatArrayOf(width / 2f, maxOf(top, dp(28f)) + dp(42f), dp(34f))
    }

    private fun slot(left: Float, top: Float, d: Float) = floatArrayOf(left + d / 2f, top + d / 2f, d)
}

/** Every animated value that outlives a single page. */
@Stable
internal class StoryState(
    val geo: StoryGeometry,
    startCard: Rect,
    initialPalette: RecapPalette = RecapPalette.Fallback,
) {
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
    var paletteFrom by mutableStateOf(initialPalette)
    var paletteTo by mutableStateOf(initialPalette)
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
        val introSubtle = Color.White.copy(alpha = 0.028f)
        val base = lerp(introSubtle, HeaderText, toHeader.value)
        return lerp(base, Color.White.copy(alpha = 0.03f), mesh.value)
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
