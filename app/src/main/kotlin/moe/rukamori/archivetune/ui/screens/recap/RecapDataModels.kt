// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Immutable
data class StatsRange(val kind: Kind, val year: Int, val month: Int = 1) {
    enum class Kind { Month, Year }

    val start: LocalDate get() = if (kind == Kind.Month) LocalDate.of(year, month, 1) else LocalDate.of(year, 1, 1)
    val endExclusive: LocalDate get() = if (kind == Kind.Month) start.plusMonths(1) else start.plusYears(1)

    val monthName: String get() = Month.of(month).getDisplayName(TextStyle.FULL, Locale.getDefault())

    /** What the recap calls the period: "October", or "2026" for a whole year. */
    val label: String get() = if (kind == Kind.Month) monthName else "$year"

    fun previous(): StatsRange =
        if (kind == Kind.Month) monthOf(start.minusMonths(1)) else StatsRange(Kind.Year, year - 1)

    /** Days in the month, or 12 for a year: how many buckets [ListeningStats.bucketMs] has. */
    val bucketCount: Int get() = if (kind == Kind.Month) start.lengthOfMonth() else 12

    companion object {
        fun monthOf(date: LocalDate) = StatsRange(Kind.Month, date.year, date.monthValue)
        fun yearOf(date: LocalDate) = StatsRange(Kind.Year, date.year)
    }
}

@Immutable
data class RecapSong(
    val id: String,
    val title: String,
    val artistName: String,
    val artistThumbnailUrl: String?,
    val thumbnailUrl: String?,
    val playTimeMs: Long,
    val plays: Int,
    val monthlyMs: List<Long> = emptyList(),
    /** 1-based month (1..12) with highest listening time, or null if none. */
    val peakMonth: Int? = null,
    val peakDayPlays: Int = 0,
)

@Immutable
data class RecapFirstSong(
    val song: RecapSong,
    val timestampMs: Long,
)

@Immutable
data class RecapArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String?,
    val playTimeMs: Long,
    val plays: Int,
    /** The song by this artist played the most in the period. */
    val topSong: RecapSong?,
    val monthlyMs: List<Long> = emptyList(),
)

@Immutable
data class RecapAlbum(
    val id: String,
    val title: String,
    val artistName: String,
    val thumbnailUrl: String?,
    val playTimeMs: Long,
    val playCount: Int,
    val previewSong: RecapSong? = null,
    val monthlyMs: List<Long> = emptyList(),
)

// the one day a single song got played the most, if it's at least a few times
@Immutable
data class RepeatDay(val song: RecapSong, val date: LocalDate, val plays: Int)

// when and how steadily the listening happened, for the habits card
@Immutable
data class ListeningHabits(
    val activeDays: Int,
    val elapsedDays: Int,
    val longestStreak: Int,
    val biggestDay: LocalDate?,
    val biggestDayMs: Long,
    val longestSessionMs: Long,
    val longestSessionStart: LocalDateTime?,
)

@Immutable
class ListeningStats(
    val range: StatsRange,
    val totalMs: Long,
    val plays: Int,
    val songCount: Int,
    val artistCount: Int,
    val albumCount: Int,
    /** Most played first (by plays, then time), up to [MaxSongs]. */
    val topSongs: List<RecapSong>,
    /** Most listened first (by time), up to [MaxArtists]. */
    val topArtists: List<RecapArtist>,
    /** Listening time per weekday, Monday first. */
    val weekdayMs: List<Long>,
    /** Listening time per hour of the day, 0..23. */
    val hourMs: List<Long>,
    /** Listening time per day of the month, or per month of the year. */
    val bucketMs: List<Long>,
    val habits: ListeningHabits? = null,
    // songs never played before this period, best first, with how many there were and how long they played
    val newSongs: List<RecapSong> = emptyList(),
    val newSongCount: Int = 0,
    val newMs: Long = 0L,
    val repeat: RepeatDay? = null,
    // the period before this one, null when nothing was played then; partial means only up to the same day
    val previousTotalMs: Long? = null,
    val previousIsPartial: Boolean = false,
    val topAlbums: List<RecapAlbum> = emptyList(),
    val firstSong: RecapFirstSong? = null,
) {
    val isEmpty: Boolean get() = plays == 0

    /**
     * Mid-list songs (#4..#12, indices 3..11) for background audio rotation on intro and generic
     * slides so the #1 song is not spoiled early. Falls back to #2..#3 (indices 1..2) when
     * fewer than 4 top songs exist.
     */
    fun backgroundRotationSongs(): List<RecapSong> {
        val midList = topSongs.drop(3).take(9)
        if (midList.isNotEmpty()) return midList
        return topSongs.drop(1).take(2)
    }

    fun backgroundRotationSongFor(slotIndex: Int): RecapSong? {
        val pool = backgroundRotationSongs()
        if (pool.isEmpty()) return null
        return pool[slotIndex.mod(pool.size)]
    }

    companion object {
        const val MaxSongs = 20
        const val MaxArtists = 20
        const val MaxAlbums = 20
    }
}

/** What the recap card's barcode leads to once it's scanned. */
sealed interface RecapAvailability {
    data class Ready(val stats: ListeningStats, val monthProgressPercent: Int) : RecapAvailability

    /** Not unlocked yet; [comeBack] finishes "come back later ...". */
    data class NotYet(val comeBack: String) : RecapAvailability
}

@Immutable
internal data class RecapHomeEntrySummary(
    val year: Int,
    val totalMs: Long,
    val topSongThumbnailUrl: String?,
)
