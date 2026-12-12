// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.qbdlx

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class QobuzWebCredentialsClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: QobuzWebCredentialsClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = QobuzWebCredentialsClient(OkHttpClient()).also {
            it.baseUrl = server.url("/").toString().trimEnd('/')
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `extractCreds finds appId and appSecret in bundle`() {
        val js = """var e={};const x={app_id:"798273057",app_secret:"0123456789abcdef0123456789abcdef",foo:1}"""
        val creds = client.extractCreds(js)
        assertEquals(QobuzWebCreds("798273057", "0123456789abcdef0123456789abcdef"), creds)
    }

    @Test
    fun `extractCreds returns null when pattern does not match`() {
        assertNull(client.extractCreds("""app_id:"12345",app_secret:"short""""))
        assertNull(client.extractCreds("""no credentials here"""))
    }

    @Test
    fun `fetch scans js chunks until first matching credentials`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """<html><script src="/resources/1.0.0/chunk-a.js"></script><script src="/resources/1.0.0/chunk-b.js"></script></html>""",
            ),
        )
        server.enqueue(MockResponse().setBody("""console.log("no creds");"""))
        server.enqueue(MockResponse().setBody("""const cfg={app_id:"123456789",app_secret:"abcdef0123456789abcdef0123456789"};"""))

        val creds = client.fetch()
        assertEquals(QobuzWebCreds("123456789", "abcdef0123456789abcdef0123456789"), creds)
    }

    @Test
    fun `fetch returns null on http error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        assertNull(client.fetch())
    }
}
