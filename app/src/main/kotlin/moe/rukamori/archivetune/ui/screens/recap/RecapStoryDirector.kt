// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration.Companion.milliseconds

// a page has been up at least this long before a tap moves the story on
private const val MinPageMillis = 350L

// ---------------------------------------------------------------------------------------------
// The script

internal class StoryDirector(
    private val s: StoryState,
    private val dataProvider: () -> RecapStoryData,
    private val gestures: Channel<StoryGesture>,
    private val snippet: RecapSnippetPlayer,
    private val haptic: (HapticFeedbackType) -> Unit,
    private val startCard: Rect,
    private val onBackdropProgress: (Float) -> Unit = {},
) {
    private val hasCardOrigin: Boolean = startCard != Rect.Zero
    private val hasAvatarOrigin: Boolean = s.startAvatar != Rect.Zero
    private val data: RecapStoryData get() = dataProvider()
    var artistPalette: RecapPalette = dataProvider().artistPalette
    var songPalette: RecapPalette = dataProvider().songPalette
    var returning = false
        private set
    var covered = false
        private set

    private val geo get() = s.geo

    private enum class StepAction { Next, Prev, Close }

    suspend fun run(onCovered: () -> Unit): Boolean {
        intro(onCovered)
        val initialSongId = data.stats.backgroundRotationSongFor(0)?.id
            ?: data.heroSong?.id
            ?: data.stats.topSongs.firstOrNull()?.id
        initialSongId?.let { snippet.play(it, fadeInMs = 1600L) }
        hey()
        var index = 0
        var prevRenderedPage = P_HEY
        var goingBack = false
        while (index in data.activeSteps.indices) {
            val targetPage = data.activeSteps[index]
            syncAudioForPage(targetPage)
            val upcomingIds = (1..2)
                .mapNotNull { offset ->
                    val upcomingPage = data.activeSteps.getOrNull(index + offset) ?: return@mapNotNull null
                    if (upcomingPage == P_SONG) data.heroSong?.id else songIdForPage(upcomingPage)
                }
                .distinct()
            if (upcomingIds.isNotEmpty()) {
                snippet.prebuffer(upcomingIds)
            }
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

    private fun songIdForPage(page: Int): String? {
        if (page == P_SONG) return null
        val slot0 = data.stats.backgroundRotationSongFor(0)?.id
        val slot1 = data.stats.backgroundRotationSongFor(1)?.id ?: slot0
        val act1Fallback = slot0 ?: data.heroSong?.id ?: data.stats.topSongs.firstOrNull()?.id
        val act2Fallback = slot1 ?: act1Fallback
        return when (page) {
            P_HEY, P_JOURNEY, P_MINUTES_CASCADE -> act1Fallback
            P_FIRST_SONG, P_MONTH, P_WEEKDAY, P_RHYTHM, P_HABITS -> data.stats.firstSong?.song?.id ?: act1Fallback
            P_ARTISTS, P_ARTIST -> data.heroArtist?.topSong?.id ?: act2Fallback
            P_SONG_3 -> data.songs.getOrNull(2)?.id ?: act2Fallback
            P_SONG_2 -> data.songs.getOrNull(1)?.id ?: act2Fallback
            P_SONG_1, P_END -> data.songs.getOrNull(0)?.id ?: data.heroSong?.id
            P_ALBUMS -> data.stats.topAlbums.firstOrNull()?.previewSong?.id ?: act2Fallback
            P_REPEAT -> data.stats.repeat?.song?.id ?: act2Fallback
            P_GENRES, P_DISCOVERIES -> act2Fallback
            else -> act2Fallback
        }
    }

    private fun syncAudioForPage(page: Int) {
        val songId = songIdForPage(page) ?: return
        snippet.play(songId, fadeInMs = 700L)
    }

    private fun stepDurationMs(page: Int): Long = when (page) {
        P_MONTH -> 5000L
        P_ARTIST -> 8500L
        P_GENRES -> 7000L
        P_SONG -> 13500L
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
                    s.spin.snapTo(0f)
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
                    if (prevPage == P_ARTIST) {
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
                P_END -> end(prevPage)
            }
        } else {
            enterStepBackward(targetPage, prevPage)
        }
    }

    private fun isMeshPage(page: Int): Boolean =
        page in P_ARTISTS..P_END || page in P_SONG_3..P_GENRES

    private suspend fun enterStepBackward(targetPage: Int, prevPage: Int) {
        if (prevPage == P_ARTIST) {
            s.spin.snapTo(0f)
            s.spinGlow.snapTo(0f)
            s.heroArtist.snapTo(0f)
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
                s.spin.snapTo(1f)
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
                data.heroSong?.let { snippet.play(it.id, fadeInMs = 700L) }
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
        val entryPalette = data.songPalette.takeIf { it != RecapPalette.Fallback } ?: data.artistPalette
        if (s.paletteFrom == RecapPalette.Fallback && entryPalette != RecapPalette.Fallback) {
            s.paletteFrom = entryPalette
            s.paletteTo = entryPalette
            s.paletteMix.snapTo(1f)
        }
        s.cardAlpha.snapTo(0f)
        s.cardBack = false
        s.text.centerX.snapTo(0.5f)
        s.text.row(-1).fill.snapTo(1f)
        s.text.row(1).fill.snapTo(1f)
        s.mesh.snapTo(0f)
        if (hasAvatarOrigin) {
            val startD = minOf(s.startAvatar.width, s.startAvatar.height).coerceAtLeast(1f)
            s.avX.snapTo(s.startAvatar.center.x)
            s.avY.snapTo(s.startAvatar.center.y)
            s.avD.snapTo(startD)
            s.avPop.snapTo(1f)
            s.avAlpha.snapTo(1f)
            s.avRingAlpha.snapTo(0f)
        }
        val backdropAnim = Animatable(0f)
        val openMs = if (hasAvatarOrigin) 450 else 380
        together(
            { s.reveal.go(1f, openMs, Emphasized) },
            {
                if (hasCardOrigin) {
                    backdropAnim.animateTo(1f, tween(openMs, easing = Emphasized)) {
                        onBackdropProgress(value)
                    }
                }
            },
            {
                if (hasAvatarOrigin) {
                    launch { s.avatarTo(P_HEY, openMs) }
                    launch { s.avRingAlpha.go(1f, openMs, Emphasized) }
                }
            },
        )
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
                    delay(70.milliseconds)
                }
            },
            {
                if (!hasAvatarOrigin) {
                    delay(520.milliseconds)
                    s.avAlpha.snapTo(1f)
                    haptic(HapticFeedbackType.ContextClick)
                    s.avPop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
                }
            },
            { s.pages[P_HEY].enter.go(1f, 800, delayMs = 760) },
        )
        delay(1300.milliseconds)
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
                    delay(60.milliseconds)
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
                delay(260.milliseconds)
                for (i in -1..3) {
                    launch { s.text.row(i).slideIn(data.monthName.uppercase(), 1000) }
                    delay(80.milliseconds)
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
                    delay(50.milliseconds)
                }
                delay(380.milliseconds)
                for (i in -4..4) {
                    launch { s.text.row(i).slideIn(dayWord, 950) }
                    delay(60.milliseconds)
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

    // -- the colour arrives; artists pan & rise past, then settle onto #1 -------------------------
    private suspend fun artists(prevPage: Int) {
        showPage(P_ARTISTS)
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
            { s.spin.animateTo(1f, tween(3400, 200, LinearEasing)) },
        )
        haptic(HapticFeedbackType.Confirm)
        showPage(P_ARTIST)
        data.heroArtist?.topSong?.let { snippet.play(it.id) }
        together(
            { s.spinGlow.go(1f, 900, LinearEasing) },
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
            { s.pages[P_GENRES].enter.go(1f, 2400, LinearEasing, delayMs = 180) },
        )
    }

    private suspend fun songsFromArtist(prevPage: Int = P_ARTIST) {
        val heroTrackId = data.heroArtist?.topSong?.id
        val sameTrack = heroTrackId != null && heroTrackId == data.heroSong?.id
        showPage(P_SONGS)
        together(
            { s.pages[prevPage].exit.go(1f, 800, FastOutSlowInEasing) },
            { s.crossfadePalette(songPalette, 950) },
            { s.pages[P_SONGS].enter.go(1f, 950, FastOutSlowInEasing) },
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
        if (!skipPlay) {
            data.heroSong?.let { snippet.play(it.id, fadeInMs = 800L) }
        }
        s.gridPick.go(1f, 800)
        showPage(P_MELODY)
        together(
            { s.heroCover.go(1f, 1000) },
            { s.pages[P_SONGS].exit.go(1f, 600, FastOutSlowInEasing) },
            { s.pages[P_MELODY].enter.go(1f, 1000, delayMs = 300) },
        )
    }

    // -- "Hear the melody.." holds, then becomes the top song's page -----------------------------
    private suspend fun melody() {
        delay(2400.milliseconds)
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

    // -- the previous slide exits, the shareable summary carousel enters -------------------------
    private suspend fun end(prevPage: Int) {
        showPage(P_END)
        s.cardBack = false
        s.cardAlpha.snapTo(0f)
        s.text.offsetY.snapTo(0f)
        together(
            { s.pages[prevPage].exit.go(1f, 700, EmphasizedAccelerate) },
            { s.avAlpha.go(0f, 500) },
            { s.crossfadePalette(songPalette, 900) },
            { s.text.alpha.go(0.9f, 1200, delayMs = 300) },
            {
                for (i in -4..4) {
                    launch { s.text.row(i).slideIn("YUMA", 1000) }
                    delay(50.milliseconds)
                }
            },
            { s.pages[P_END].enter.go(1f, 1300, LinearEasing, delayMs = 250) },
        )
    }

    // -- back into the origin card/avatar (or clean fade/scale dismiss) --------------------------
    suspend fun returnToPage() {
        returning = true
        snippet.stop(400)
        val backdropAnim = Animatable(if (hasCardOrigin) 1f else 0f)
        val durationMs = if (hasCardOrigin || hasAvatarOrigin) 420 else 300
        val easing = if (hasCardOrigin || hasAvatarOrigin) Emphasized else EmphasizedAccelerate
        if (hasAvatarOrigin) {
            s.avPop.snapTo(1f)
        }
        together(
            {
                s.page.takeIf { it in 0 until StoryPageCount }?.let {
                    s.pages[it].exit.go(1f, 260, FastOutSlowInEasing)
                }
            },
            {
                if (hasAvatarOrigin) {
                    launch { s.text.alpha.go(0f, 220, FastOutSlowInEasing) }
                    launch { s.mesh.go(0f, 260, FastOutSlowInEasing) }
                    launch { s.avAlpha.go(1f, 120, FastOutSlowInEasing) }
                    launch { s.avRingAlpha.go(0f, durationMs, Emphasized) }
                    val targetD = minOf(s.startAvatar.width, s.startAvatar.height).coerceAtLeast(1f)
                    launch { s.avX.go(s.startAvatar.center.x, durationMs, easing) }
                    launch { s.avY.go(s.startAvatar.center.y, durationMs, easing) }
                    launch { s.avD.go(targetD, durationMs, easing) }
                }
            },
            { s.collapse.go(1f, durationMs, easing) },
            { s.backdrop.go(0f, durationMs, LinearEasing) },
            {
                if (hasCardOrigin) {
                    backdropAnim.animateTo(0f, tween(durationMs, easing = Emphasized)) {
                        onBackdropProgress(value)
                    }
                }
            },
        )
    }

    /** Back pressed mid-story: let everything go and fold home. */
    suspend fun abortToPage() {
        snippet.stop(350)
        together(
            { s.band.go(1f, 200) },
        )
        returnToPage()
    }
}

internal val DateLong: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
