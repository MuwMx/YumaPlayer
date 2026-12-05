// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private fun isMeshPage(page: Int): Boolean =
    page in P_ARTISTS..P_END || page in P_SONG_3..P_GENRES

internal suspend fun StoryDirector.enterStepBackward(targetPage: Int, prevPage: Int) {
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

private suspend fun StoryDirector.restoreTextPlaneFor(page: Int) {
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

// -- columns warp into rows, the avatar pops -------------------------------------------------
internal suspend fun StoryDirector.hey() {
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
internal suspend fun StoryDirector.journey() {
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

internal suspend fun StoryDirector.minutesCascade(prevPage: Int) {
    showPage(P_MINUTES_CASCADE)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.avatarTo(P_MINUTES_CASCADE, 900, delayMs = 80) },
        { s.pages[P_MINUTES_CASCADE].enter.go(1f, 1800, LinearEasing, delayMs = 260) },
    )
}

internal suspend fun StoryDirector.firstSong(prevPage: Int) {
    showPage(P_FIRST_SONG)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.avatarTo(P_FIRST_SONG, 900, delayMs = 80) },
        { s.pages[P_FIRST_SONG].enter.go(1f, 1600, LinearEasing, delayMs = 260) },
    )
}

internal suspend fun StoryDirector.month() {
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

internal suspend fun StoryDirector.weekday() {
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

internal suspend fun StoryDirector.rhythm() {
    showPage(P_RHYTHM)
    together(
        { s.pages[P_WEEKDAY].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.avatarTo(P_RHYTHM, 900, delayMs = 80) },
        { s.pages[P_RHYTHM].enter.go(1f, 1600, LinearEasing, delayMs = 280) },
    )
}

internal suspend fun StoryDirector.habits() {
    showPage(P_HABITS)
    together(
        { s.pages[P_RHYTHM].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.avatarTo(P_HABITS, 900, delayMs = 80) },
        { s.pages[P_HABITS].enter.go(1f, 1600, LinearEasing, delayMs = 280) },
    )
}

// -- the colour arrives; artists pan & rise past, then settle onto #1 -------------------------
internal suspend fun StoryDirector.artists(prevPage: Int) {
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

internal suspend fun StoryDirector.genresReel(prevPage: Int) {
    showPage(P_GENRES)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing) },
        { s.pages[P_GENRES].enter.go(1f, 2400, LinearEasing, delayMs = 180) },
    )
}

internal suspend fun StoryDirector.songsFromArtist(prevPage: Int = P_ARTIST) {
    val heroTrackId = data.heroArtist?.topSong?.id
    val sameTrack = prevPage == P_ARTIST && heroTrackId != null && heroTrackId == data.heroSong?.id
    showPage(P_SONGS)
    together(
        { s.pages[prevPage].exit.go(1f, 800, FastOutSlowInEasing) },
        { s.crossfadePalette(songPalette, 950) },
        { s.pages[P_SONGS].enter.go(1f, 950, FastOutSlowInEasing) },
        { s.gridDrift.go(1f, 3800, LinearEasing) },
    )
    pickTopSong(skipPlay = sameTrack)
}

internal suspend fun StoryDirector.songsFromWeekday(prevPage: Int) {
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

private suspend fun StoryDirector.pickTopSong(skipPlay: Boolean) {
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
internal suspend fun StoryDirector.melody() {
    delay(2400.milliseconds)
    showPage(P_SONG)
    together(
        { s.heroCoverUp.go(1f, 1000) },
        { s.pages[P_MELODY].exit.go(1f, 500, FastOutSlowInEasing) },
        { s.pages[P_SONG].enter.go(1f, 2000, LinearEasing, delayMs = 250) },
    )
}

internal suspend fun StoryDirector.countdownSong(pageId: Int, prevPage: Int) {
    showPage(pageId)
    val rankIdx = when (pageId) {
        P_SONG_3 -> 2
        else -> 1
    }
    val targetPalette = data.songs.getOrNull(rankIdx)?.thumbnailUrl?.let { data.coverPalettes[it] } ?: songPalette
    val enteringMesh = !isMeshPage(prevPage)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        {
            if (enteringMesh) {
                launch { s.text.alpha.go(0f, 900) }
                launch { s.dots.go(0f, 900) }
                launch { s.avatarTo(P_ARTISTS, 1000) }
                launch { s.avRingAlpha.go(0f, 700) }
            }
            if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing)
        },
        { s.crossfadePalette(targetPalette, 700) },
        { s.pages[pageId].enter.go(1f, 1400, LinearEasing, delayMs = 220) },
    )
}

internal suspend fun StoryDirector.albumsDeck(prevPage: Int) {
    showPage(P_ALBUMS)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { if (s.mesh.value < 1f) s.mesh.go(1f, 900, FastOutSlowInEasing) },
        { s.pages[P_ALBUMS].enter.go(1f, 1400, LinearEasing, delayMs = 220) },
    )
}

internal suspend fun StoryDirector.repeatPage(prevPage: Int) {
    showPage(P_REPEAT)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.pages[P_REPEAT].enter.go(1f, 1500, LinearEasing, delayMs = 250) },
    )
}

internal suspend fun StoryDirector.discoveries(prevPage: Int) {
    showPage(P_DISCOVERIES)
    together(
        { s.pages[prevPage].exit.go(1f, 650, FastOutSlowInEasing) },
        { s.pages[P_DISCOVERIES].enter.go(1f, 1500, LinearEasing, delayMs = 250) },
    )
}

// -- the previous slide exits, the shareable summary carousel enters -------------------------
internal suspend fun StoryDirector.end(prevPage: Int) {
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
