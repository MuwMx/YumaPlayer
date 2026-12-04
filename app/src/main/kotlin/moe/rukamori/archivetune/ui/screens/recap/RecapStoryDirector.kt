// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// a page has been up at least this long before a tap moves the story on
private const val MinPageMillis = 350L

// ---------------------------------------------------------------------------------------------
// The script

internal class StoryDirector(
    internal val s: StoryState,
    private val dataProvider: () -> RecapStoryData,
    private val gestures: Channel<StoryGesture>,
    internal val snippet: RecapSnippetPlayer,
    internal val haptic: (HapticFeedbackType) -> Unit,
    private val startCard: Rect,
    private val onBackdropProgress: (Float) -> Unit = {},
) {
    private val hasCardOrigin: Boolean = startCard != Rect.Zero
    internal val hasAvatarOrigin: Boolean = s.startAvatar != Rect.Zero
    internal val data: RecapStoryData get() = dataProvider()
    var artistPalette: RecapPalette = dataProvider().artistPalette
    var songPalette: RecapPalette = dataProvider().songPalette
    var returning = false
        private set
    var covered = false
        private set

    internal val geo get() = s.geo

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

    internal suspend fun showPage(page: Int) {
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
