/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.utils

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import re.muwmix.yuma.models.ParsedIntentAction
import re.muwmix.yuma.ui.screens.login.LOGIN_URL_ARGUMENT
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class IntentParserTest {
    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver

    @Before
    fun setUp() {
        contentResolver = mockk(relaxed = true) {
            every { getType(any()) } returns null
        }
        context = mockk(relaxed = true) {
            every { contentResolver } returns this@IntentParserTest.contentResolver
        }
        mockkStatic(MimeTypeMap::class)
        every { MimeTypeMap.getFileExtensionFromUrl(any()) } returns ""
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } answers { mockUri(firstArg()) }
    }

    @After
    fun tearDown() {
        unmockkStatic(Uri::class)
        unmockkStatic(MimeTypeMap::class)
    }

    @Test
    fun parseReturnsNullForOpaqueDataUrisWithoutThrowing() {
        val opaqueUris = listOf(
            "mailto:test@example.com",
            "spotify:track:abc",
            "about:blank",
        )

        opaqueUris.forEach { raw ->
            val intent = mockIntent(data = mockUri(raw))
            assertNull("Expected null for opaque URI: $raw", IntentParser.parse(intent, context))
        }
    }

    @Test
    fun parseReturnsNullForOpaqueExtraTextUrisWithoutThrowing() {
        val opaqueUris = listOf(
            "mailto:test@example.com",
            "spotify:track:abc",
            "about:blank",
        )

        opaqueUris.forEach { raw ->
            val intent = mockIntent(extraText = raw)
            assertNull("Expected null for opaque EXTRA_TEXT URI: $raw", IntentParser.parse(intent, context))
        }
    }

    @Test
    fun parseHandlesHierarchicalYouTubeAndAppDeepLinks() {
        assertEquals(
            ParsedIntentAction.YouTubeVideo(videoId = "dQw4w9WgXcQ", playlistId = "PL123"),
            IntentParser.parse(mockIntent(data = mockUri("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123")), context),
        )
        assertEquals(
            ParsedIntentAction.YouTubeVideo(videoId = "dQw4w9WgXcQ", playlistId = null),
            IntentParser.parse(mockIntent(data = mockUri("https://youtu.be/dQw4w9WgXcQ")), context),
        )
        assertEquals(
            ParsedIntentAction.YouTubePlaylist(playlistId = "PL123"),
            IntentParser.parse(mockIntent(data = mockUri("https://www.youtube.com/playlist?list=PL123")), context),
        )
        assertEquals(
            ParsedIntentAction.YouTubeWatchPlaylist(playlistId = "PL123", shuffle = true),
            IntentParser.parse(mockIntent(data = mockUri("https://www.youtube.com/watch?list=PL123&shuffle=1")), context),
        )
        assertEquals(
            ParsedIntentAction.YouTubeWatchPlaylist(playlistId = "PL123", shuffle = true),
            IntentParser.parse(mockIntent(data = mockUri("https://www.youtube.com/watch?list=PL123&shuffle=true")), context),
        )
        assertEquals(
            ParsedIntentAction.YouTubeWatchPlaylist(playlistId = "PL123", shuffle = false),
            IntentParser.parse(mockIntent(data = mockUri("https://www.youtube.com/watch?list=PL123&shuffle=0")), context),
        )
        assertEquals(
            ParsedIntentAction.Login("https://example.com/auth"),
            IntentParser.parse(
                mockIntent(data = mockUri("yuma://login?$LOGIN_URL_ARGUMENT=https%3A%2F%2Fexample.com%2Fauth")),
                context,
            ),
        )
        val togetherUri = mockUri("yuma://together?room=abc")
        assertEquals(
            ParsedIntentAction.TogetherJoin(togetherUri),
            IntentParser.parse(mockIntent(data = togetherUri), context),
        )
    }

    @Test
    fun parseYumaLoginDeepLinkDecodesTargetUrl() {
        val intent =
            mockIntent(
                data = mockUri("yuma://login?$LOGIN_URL_ARGUMENT=https%3A%2F%2Fexample.com%2Fauth%3Fnext%3D1"),
            )
        assertEquals(
            ParsedIntentAction.Login("https://example.com/auth?next=1"),
            IntentParser.parse(intent, context),
        )
    }

    @Test
    fun parseHandlesHierarchicalExtraTextDeepLink() {
        val intent = mockIntent(extraText = "https://www.youtube.com/playlist?list=PL999")
        assertEquals(
            ParsedIntentAction.YouTubePlaylist(playlistId = "PL999"),
            IntentParser.parse(intent, context),
        )
    }

    private fun mockIntent(
        data: Uri? = null,
        extraText: String? = null,
        action: String? = Intent.ACTION_VIEW,
    ): Intent {
        val bundle = extraText?.let { text ->
            mockk<Bundle>(relaxed = true) {
                every { getString(Intent.EXTRA_TEXT) } returns text
            }
        }
        return mockk(relaxed = true) {
            every { this@mockk.data } returns data
            every { this@mockk.action } returns action
            every { type } returns null
            every { extras } returns bundle
        }
    }

    private fun mockUri(raw: String): Uri {
        val parsed = URI(raw)
        val hierarchical = !parsed.isOpaque
        val segments = if (hierarchical) {
            parsed.path.orEmpty().split('/').filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        val queryParams = if (hierarchical) {
            parsed.rawQuery.orEmpty()
                .split('&')
                .filter { it.isNotEmpty() }
                .associate { pair ->
                    val key = URLDecoder.decode(pair.substringBefore('='), StandardCharsets.UTF_8.name())
                    val value = if ('=' in pair) {
                        URLDecoder.decode(pair.substringAfter('='), StandardCharsets.UTF_8.name())
                    } else {
                        ""
                    }
                    key to value
                }
        } else {
            emptyMap()
        }

        return mockk(relaxed = true) {
            every { isHierarchical } returns hierarchical
            every { scheme } returns parsed.scheme
            every { authority } returns if (hierarchical) parsed.authority else null
            every { host } returns if (hierarchical) parsed.host else null
            every { pathSegments } returns segments
            every { lastPathSegment } returns segments.lastOrNull()
            every { getQueryParameter(any()) } answers {
                if (!hierarchical) {
                    throw UnsupportedOperationException("This isn't a hierarchical URI.")
                }
                queryParams[firstArg()]
            }
        }
    }
}
