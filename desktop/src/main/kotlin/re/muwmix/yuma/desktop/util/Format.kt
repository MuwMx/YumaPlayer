/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.util

import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

object Fmt {
    fun duration(seconds: Int?): String {
        if (seconds == null || seconds < 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun duration(seconds: Long): String = duration(seconds.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())

    fun durationFromMs(ms: Long): String = duration((ms / 1000L).toInt())

    fun durationLong(seconds: Long): String {
        val totalMinutes = seconds / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }

    fun views(count: Long?): String {
        if (count == null || count <= 0) return ""
        return when {
            count >= 1_000_000_000 -> String.format(Locale.US, "%.1fB views", count / 1_000_000_000.0)
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM views", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK views", count / 1_000.0)
            else -> "$count views"
        }
    }

    fun compactNumber(count: Long): String {
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }

    fun relativeTime(ms: Long): String {
        if (ms <= 0) return ""
        val diff = System.currentTimeMillis() - ms
        val min = diff / 60_000
        val hr = diff / 3_600_000
        val day = diff / 86_400_000
        return when {
            min < 1 -> "Just now"
            min < 60 -> "${min}m ago"
            hr < 24 -> "${hr}h ago"
            day < 7 -> "${day}d ago"
            else -> DateTimeFormatter.ofPattern("MMM d").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
        }
    }

    fun date(ms: Long): String =
        DateTimeFormatter.ofPattern("MMM d, yyyy").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun dayLabel(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        return date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
    }

    fun greeting(hour: Int = java.time.LocalTime.now().hour): String = when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        in 18..22 -> "Good evening"
        else -> "Good night"
    }

    fun bytes(size: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = size.toDouble()
        var idx = 0
        while (value >= 1024 && idx < units.lastIndex) {
            value /= 1024
            idx++
        }
        return "${DecimalFormat("0.#").format(value)} ${units[idx]}"
    }

    fun pluralize(count: Int, singular: String, plural: String = "${singular}s"): String =
        "$count ${if (abs(count) == 1) singular else plural}"
}

fun String.initials(): String =
    trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
        .ifBlank { "Y" }

fun String.cleanArtists(): String = this.replace(Regex("\\s*,\\s*"), ", ").trim()
