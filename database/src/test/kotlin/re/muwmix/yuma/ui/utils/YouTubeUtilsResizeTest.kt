// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeUtilsResizeTest {

    @Test
    fun `googleusercontent w-h query param normalizes suffix with crop flag`() {
        val url = "https://lh3.googleusercontent.com/some-art-id=w120-h120-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/some-art-id=w544-h544-p-l90-rj",
            url.resize(544, 544),
        )
        assertEquals(
            "https://lh3.googleusercontent.com/some-art-id=w544-h544-c-l90-rj",
            url.resize(544, 544, smartCrop = false),
        )
    }

    @Test
    fun `googleusercontent bare w-h query param appends crop and quality suffix`() {
        val url = "https://lh3.googleusercontent.com/some-art-id=w120-h120"
        assertEquals(
            "https://lh3.googleusercontent.com/some-art-id=w544-h544-p-l90-rj",
            url.resize(544, 544),
        )
        assertEquals(
            "https://lh3.googleusercontent.com/some-art-id=w544-h544-c-l90-rj",
            url.resize(544, 544, smartCrop = false),
        )
    }

    @Test
    fun `googleusercontent path w-h segment replaces dimensions without corrupting path`() {
        val url = "https://lh3.googleusercontent.com/proxy/w120-h120/cover.jpg"
        assertEquals(
            "https://lh3.googleusercontent.com/proxy/w544-h544/cover.jpg",
            url.resize(544, 544),
        )
    }

    @Test
    fun `ggpht s param updates size and strips trailing -s suffix`() {
        val url = "https://yt3.ggpht.com/abc-def=s120-c-k-c0x00ffffff-no-rj"
        assertEquals(
            "https://yt3.ggpht.com/abc-def=s544-c-k-c0x00ffffff-no-rj",
            url.resize(544, 544),
        )
    }

    @Test
    fun `resize returns original string when both width and height are null`() {
        val url = "https://lh3.googleusercontent.com/some-art-id=w120-h120-l90-rj"
        assertEquals(url, url.resize())
    }
}
