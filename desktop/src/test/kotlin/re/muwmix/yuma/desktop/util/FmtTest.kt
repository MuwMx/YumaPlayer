/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FmtTest {
    @Test
    fun `formats durations`() {
        assertEquals("--:--", Fmt.duration(-1))
        assertEquals("--:--", Fmt.duration(null as Int?))
        assertEquals("0:00", Fmt.duration(0))
        assertEquals("0:59", Fmt.duration(59))
        assertEquals("3:18", Fmt.duration(198))
        assertEquals("59:59", Fmt.duration(3599))
        assertEquals("1:00:00", Fmt.duration(3600))
        assertEquals("1:31:08", Fmt.duration(5468))
        assertEquals("3:18", Fmt.durationFromMs(198_900L))
    }

    @Test
    fun `formats counts and size`() {
        assertEquals("", Fmt.views(null))
        assertEquals("", Fmt.views(0))
        assertEquals("999 views", Fmt.views(999))
        assertEquals("1.5K views", Fmt.views(1500))
        assertEquals("2.3M views", Fmt.views(2_300_000))
        assertEquals("1.0B views", Fmt.views(1_000_000_000))
        assertEquals("950", Fmt.compactNumber(950))
        assertEquals("1.5K", Fmt.compactNumber(1500))
        assertEquals("2.0M", Fmt.compactNumber(2_000_000))
        assertEquals("1.5 KB", Fmt.bytes(1536))
        assertEquals("2 MB", Fmt.bytes(2 * 1024 * 1024))
    }

    @Test
    fun `formats plural and initials`() {
        assertEquals("1 song", Fmt.pluralize(1, "song"))
        assertEquals("2 songs", Fmt.pluralize(2, "song"))
        assertEquals("0 plays", Fmt.pluralize(0, "play"))
        assertEquals("1 play", Fmt.pluralize(1, "play"))
        assertEquals("AB", "  alpha   beta gamma".initials())
        assertEquals("Y", "   ".initials())
        assertEquals("Foo, Bar", "Foo ,  Bar".cleanArtists())
    }
}
