/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify.matching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TrackMatcherTest {
    private val matcher = TrackMatcher()

    @Test
    fun `canonicalTitle normalizes straight and curly apostrophes`() {
        assertEquals(matcher.canonicalTitle("Don't Stop"), matcher.canonicalTitle("Don’t Stop"))
        assertEquals(matcher.canonicalTitle("Don't Stop"), matcher.canonicalTitle("Dont Stop"))
        assertEquals(1.0, matcher.jaroWinklerSimilarity(matcher.canonicalTitle("I'm Alive"), matcher.canonicalTitle("I’m Alive")), 0.0)
    }

    @Test
    fun `canonicalTitle normalizes hyphens dots and slashes and collapses spaces`() {
        assertEquals(matcher.canonicalTitle("Spider-Man"), matcher.canonicalTitle("Spider Man"))
        assertEquals(matcher.canonicalTitle("Mr. Blue"), matcher.canonicalTitle("Mr Blue"))
        assertEquals(matcher.canonicalTitle("Love/Hate"), matcher.canonicalTitle("Love Hate"))
        assertEquals(matcher.canonicalTitle("A  -  B"), matcher.canonicalTitle("A B"))
    }

    @Test
    fun `canonicalTitle preserves parenthetical and feat stripping`() {
        assertEquals(matcher.canonicalTitle("Song (Live)"), matcher.canonicalTitle("Song"))
        assertEquals(matcher.canonicalTitle("Song feat. Someone"), matcher.canonicalTitle("Song"))
        assertEquals(matcher.canonicalTitle("Don't Stop (Remix)"), matcher.canonicalTitle("Don’t Stop"))
    }

    @Test
    fun `canonicalTitle keeps distinct titles distinct`() {
        assertNotEquals(matcher.canonicalTitle("Blue Moon"), matcher.canonicalTitle("Blue Sky"))
        assertNotEquals(matcher.canonicalTitle("Part 1"), matcher.canonicalTitle("Part 2"))
    }
}
