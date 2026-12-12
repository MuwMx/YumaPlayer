// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.qbdlx

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QobuzLoginClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: QobuzLoginClient
    private val testCreds = QobuzWebCreds("798273057", "0123456789abcdef0123456789abcdef")

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = QobuzLoginClient(
            sharedClient = OkHttpClient(),
            webCredentials = QobuzWebCredentials { testCreds },
        ).also {
            it.baseUrl = server.url("/").toString().trimEnd('/')
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `cleanToken trims valid token and rejects blank, too long, or whitespace`() {
        assertEquals("abc_123", client.cleanToken("  abc_123  "))
        assertNull(client.cleanToken("   "))
        assertNull(client.cleanToken("a".repeat(513)))
        assertNull(client.cleanToken("tok\nen"))
        assertNull(client.cleanToken("tok en"))
    }

    @Test
    fun `classify returns Success for paid subscription`() {
        val body = """
            {
              "user_auth_token": "tok_paid",
              "user": {
                "email": "user@example.com",
                "credential": {
                  "parameters": {
                    "lossless_streaming": true,
                    "hires_streaming": true
                  }
                }
              }
            }
        """.trimIndent()
        val result = client.classify(200, body, testCreds)
        assertEquals(
            QobuzLoginResult.Success("tok_paid", testCreds.appId, testCreds.appSecret, "user@example.com"),
            result,
        )
    }

    @Test
    fun `classify returns FreeAccount when lossless is disabled or subscription missing`() {
        val noSubBody = """{"user_auth_token":"tok_free","user":{"email":"free@example.com","subscription":null}}"""
        assertEquals(QobuzLoginResult.FreeAccount, client.classify(200, noSubBody, testCreds))

        val lossyOnlyBody = """{"user_auth_token":"tok_free","user":{"email":"free@example.com","credential":{"parameters":{"lossless_streaming":false,"hires_streaming":false}}}}"""
        assertEquals(QobuzLoginResult.FreeAccount, client.classify(200, lossyOnlyBody, testCreds))
    }

    @Test
    fun `classify maps 400 and 401 to InvalidCredentials and 5xx to Error`() {
        assertEquals(QobuzLoginResult.InvalidCredentials, client.classify(401, """{"status":"error"}""", testCreds))
        assertEquals(QobuzLoginResult.InvalidCredentials, client.classify(400, """{"status":"error"}""", testCreds))
        assertEquals(QobuzLoginResult.Error, client.classify(500, """error""", testCreds))
    }

    @Test
    fun `classifyToken handles paid, free, invalid, and error responses`() {
        val paid = """{"email":"tok@example.com","subscription":{"offer":"studio"}}"""
        assertEquals(
            QobuzLoginResult.Success("tok_1", testCreds.appId, testCreds.appSecret, "tok@example.com"),
            client.classifyToken(200, paid, "tok_1", testCreds),
        )

        val free = """{"email":"tok@example.com","subscription":null}"""
        assertEquals(QobuzLoginResult.FreeAccount, client.classifyToken(200, free, "tok_1", testCreds))
        assertEquals(QobuzLoginResult.InvalidCredentials, client.classifyToken(401, "", "tok_1", testCreds))
        assertEquals(QobuzLoginResult.Error, client.classifyToken(503, "", "tok_1", testCreds))
    }

    @Test
    fun `login sends md5 password and X-App-Id header`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"user_auth_token":"tok_live","user":{"email":"a@b.com","subscription":{"offer":"studio"}}}""",
            ),
        )
        val res = client.login("a@b.com", "secret")
        assertTrue(res is QobuzLoginResult.Success)
        val req = server.takeRequest()
        assertEquals(testCreds.appId, req.getHeader("X-App-Id"))
        assertTrue(req.path!!.contains("password=5ebe2294ecd0e0f08eab7690d2a6ee69"))
        assertTrue(req.path!!.contains("app_id=${testCreds.appId}"))
    }
}
