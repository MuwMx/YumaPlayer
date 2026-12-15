// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.monochrome

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import re.muwmix.yuma.flaccore.FlacKvStore
import re.muwmix.yuma.flaccore.model.TrackQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class MonochromeSessionTest {

    private class InMemoryKvStore : FlacKvStore {
        val map = ConcurrentHashMap<String, String>()
        override suspend fun get(key: String): String? = map[key]
        override suspend fun put(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private class FakeHttpClient : MonoHttpClient {
        @Volatile
        var onPost: suspend (url: String, body: ByteArray) -> MonoHttpResponse =
            { _, _ -> MonoHttpResponse(200, """{"session":"abc","expires":9999999999}""") }
        @Volatile
        var onGet: suspend (url: String) -> MonoHttpResponse =
            { MonoHttpResponse(200, "") }
        val postBodies = mutableListOf<String>()

        override suspend fun get(url: String, headers: Map<String, String>): MonoHttpResponse =
            onGet(url)

        override suspend fun post(
            url: String,
            headers: Map<String, String>,
            body: ByteArray,
            contentType: String,
        ): MonoHttpResponse {
            synchronized(postBodies) { postBodies.add(body.decodeToString()) }
            return onPost(url, body)
        }
    }

    private fun manager(
        kv: InMemoryKvStore,
        http: FakeHttpClient,
        webCheck: MonochromeWebCheck?,
        nowMs: () -> Long,
    ) = MonochromeSessionManager(kv, http, webCheck, nowMs)

    @Test
    fun `withSession appends with question mark or ampersand`() {
        val now = AtomicLong(NowMs)
        val session = manager(InMemoryKvStore(), FakeHttpClient(), null) { now.get() }
        assertEquals(
            "https://tracks.monochrome.st/track/1?s=abc",
            session.withSession("https://tracks.monochrome.st/track/1", "abc"),
        )
        assertEquals(
            "https://tracks.monochrome.st/track/1?q=flac&s=abc",
            session.withSession("https://tracks.monochrome.st/track/1?q=flac", "abc"),
        )
        assertEquals(
            "https://tracks.monochrome.st/track/1",
            session.withSession("https://tracks.monochrome.st/track/1", ""),
        )
        assertEquals(
            "https://tracks.monochrome.st/track/1",
            session.withSession("https://tracks.monochrome.st/track/1", null),
        )
    }

    @Test
    fun `needsSession only for own streamer hosts`() {
        val now = AtomicLong(NowMs)
        val session = manager(InMemoryKvStore(), FakeHttpClient(), null) { now.get() }
        assertTrue(session.needsSession("https://tracks.monochrome.st"))
        assertTrue(session.needsSession("https://apiv2.monochrome.st/session"))
        assertFalse(session.needsSession("https://relay.example.com"))
    }

    @Test
    fun `exchange stores session and a fresh one needs no new check`() = runBlocking {
        val now = AtomicLong(NowMs)
        val kv = InMemoryKvStore()
        val http = FakeHttpClient()
        http.onPost = { _, _ ->
            MonoHttpResponse(200, """{"session":"abc","expires":${now.get() / 1000 + 3600}}""")
        }
        var checks = 0
        val session = manager(kv, http, MonochromeWebCheck { _, _ -> checks++; "token" }) { now.get() }

        assertEquals("abc", session.sessionFor())
        assertEquals("abc", kv.map["mono_session"])
        assertEquals("token", http.postBodies.single().let {
            if ("token" in it) "token" else it
        })

        assertEquals("abc", session.sessionFor())
        assertEquals(1, checks)
    }

    @Test
    fun `no session back still yields an empty value for a while`() = runBlocking {
        val now = AtomicLong(NowMs)
        val kv = InMemoryKvStore()
        val http = FakeHttpClient()
        http.onPost = { _, _ -> MonoHttpResponse(200, """{"session":""}""") }
        val session = manager(kv, http, MonochromeWebCheck { _, _ -> "token" }) { now.get() }

        assertEquals("", session.sessionFor())
        assertEquals(
            (now.get() / 1000 + MonochromeSessionManager.NoSessionS).toString(),
            kv.map["mono_session_expires"],
        )
    }

    @Test
    fun `near-expiry session is returned now and renewed in the background`() = runBlocking {
        val now = AtomicLong(NowMs)
        val kv = InMemoryKvStore()
        kv.map["mono_session"] = "old"
        kv.map["mono_session_expires"] = (now.get() / 1000 + 900).toString()
        val http = FakeHttpClient()
        http.onPost = { _, _ ->
            MonoHttpResponse(200, """{"session":"fresh","expires":${now.get() / 1000 + 7200}}""")
        }
        val session = manager(kv, http, MonochromeWebCheck { _, _ -> "token" }) { now.get() }

        assertEquals("old", session.sessionFor())
        repeat(100) {
            if (kv.map["mono_session"] == "fresh") return@repeat
            delay(20)
        }
        assertEquals("fresh", kv.map["mono_session"])
    }

    @Test
    fun `failed check rests before the next one`() = runBlocking {
        val now = AtomicLong(NowMs)
        var checks = 0
        val session = manager(
            InMemoryKvStore(),
            FakeHttpClient(),
            MonochromeWebCheck { _, _ -> checks++; null },
        ) { now.get() }

        assertNull(session.sessionFor())
        assertEquals(1, checks)

        assertNull(session.sessionFor())
        assertEquals(1, checks)

        now.addAndGet(61_000)
        assertNull(session.sessionFor())
        assertEquals(2, checks)
    }

    @Test
    fun `streamer 401 forgets the session and retries with a fresh one`() = runBlocking {
        val kv = InMemoryKvStore()
        val nowS = System.currentTimeMillis() / 1000
        kv.map["mono_session"] = "old"
        kv.map["mono_session_expires"] = (nowS + 7200).toString()

        val http = FakeHttpClient()
        val sessionSeenAtPost = mutableListOf<String?>()
        http.onPost = { _, _ ->
            sessionSeenAtPost.add(kv.map["mono_session"])
            val expires = System.currentTimeMillis() / 1000 + 7200
            MonoHttpResponse(200, """{"session":"new","expires":$expires}""")
        }
        val trackUrls = mutableListOf<String>()
        http.onGet = { url ->
            when {
                "/search/tracks" in url -> MonoHttpResponse(
                    200,
                    """{"tracks":[{"trackId":"42","title":"Starboy","artistNames":["The Weeknd"],"duration":230000,"playable":true}]}""",
                )
                "/track/" in url -> {
                    trackUrls.add(url)
                    if ("s=old" in url) {
                        MonoHttpResponse(401, "")
                    } else {
                        MonoHttpResponse(200, "", bytes = "fLaC".toByteArray())
                    }
                }
                else -> MonoHttpResponse(404, "")
            }
        }
        val session = MonochromeSessionManager(
            kv,
            http,
            MonochromeWebCheck { _, _ -> "token" },
        )
        val source = MonochromeSource(MonochromeServers(kv), http, session)

        val result = source.resolve(TrackQuery(artist = "The Weeknd", title = "Starboy"))

        assertTrue(result is MonochromeResolveResult.Found)
        val found = result as MonochromeResolveResult.Found
        assertTrue(found.url.endsWith("s=new"))
        assertEquals(2, trackUrls.size)
        assertTrue("s=old" in trackUrls[0])
        assertTrue("s=new" in trackUrls[1])
        // the old session was forgotten before the exchange that produced the new one
        assertEquals(listOf<String?>(null), sessionSeenAtPost)
        assertEquals("new", kv.map["mono_session"])
    }

    @Test
    fun `search 429 returns rate limited and does not mark server down`() = runBlocking {
        val kv = InMemoryKvStore()
        val http = FakeHttpClient()
        http.onGet = { url ->
            if ("/search/tracks" in url) {
                MonoHttpResponse(429, "", headers = mapOf("Retry-After" to "1"))
            } else {
                MonoHttpResponse(404, "")
            }
        }
        val source = MonochromeSource(MonochromeServers(kv), http, null)

        val result = source.resolve(TrackQuery(artist = "The Weeknd", title = "Starboy"))

        assertTrue(result is MonochromeResolveResult.Unavailable)
        assertEquals(
            "tracks.monochrome.st rate limited (429)",
            (result as MonochromeResolveResult.Unavailable).reason,
        )
        assertTrue(kv.map.keys.none { it.startsWith("mono_down_") })
    }

    @Test
    fun `stream 429 returns unavailable and preserves cached session`() = runBlocking {
        val kv = InMemoryKvStore()
        val nowS = System.currentTimeMillis() / 1000
        val expires = (nowS + 7200).toString()
        kv.map["mono_session"] = "cached"
        kv.map["mono_session_expires"] = expires

        val http = FakeHttpClient()
        http.onGet = { url ->
            when {
                "/search/tracks" in url -> MonoHttpResponse(
                    200,
                    """{"tracks":[{"trackId":"42","title":"Starboy","artistNames":["The Weeknd"],"duration":230000,"playable":true}]}""",
                )
                "/track/" in url -> MonoHttpResponse(429, "", headers = mapOf("Retry-After" to "1"))
                else -> MonoHttpResponse(404, "")
            }
        }
        val session = MonochromeSessionManager(
            kv,
            http,
            MonochromeWebCheck { _, _ -> "token" },
        )
        val source = MonochromeSource(MonochromeServers(kv), http, session)

        val result = source.resolve(TrackQuery(artist = "The Weeknd", title = "Starboy"))

        assertTrue(result is MonochromeResolveResult.Unavailable)
        assertEquals("cached", kv.map["mono_session"])
        assertEquals(expires, kv.map["mono_session_expires"])
    }

    private companion object {
        const val NowMs = 1_700_000_000_000L
    }
}
