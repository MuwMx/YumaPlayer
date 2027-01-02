// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.cipher

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CipherBridgeTest {
    @Before
    fun setUp() {
        CipherBridge.resetForTesting()
    }

    @After
    fun tearDown() {
        CipherBridge.resetForTesting()
    }

    @Test
    fun `routes calls through registered quickjs engine`() =
        runBlocking {
            val engine =
                object : CipherEngine {
                    override suspend fun signatureTimestamp(videoId: String): Result<Int?> = Result.success(7)

                    override suspend fun resolveStreamUrl(
                        videoId: String,
                        signatureCipher: String,
                    ): Result<String> = Result.success("resolved:$videoId:$signatureCipher")

                    override suspend fun transformN(
                        videoId: String,
                        url: String,
                    ): Result<String> = Result.success("$url?n=transformed")
                }

            CipherBridge.registerFactory(CipherEngineType.QUICKJS) { engine }
            CipherBridge.selectEngine(CipherEngineType.QUICKJS)

            assertEquals(CipherEngineType.QUICKJS, CipherBridge.getSelectedEngineType())
            assertEquals(7, CipherBridge.signatureTimestamp("vid").getOrThrow())
            assertEquals("resolved:vid:sig", CipherBridge.resolveStreamUrl("vid", "sig").getOrThrow())
            assertEquals(
                "https://example.test/v?n=transformed",
                CipherBridge.transformN("vid", "https://example.test/v").getOrThrow(),
            )
        }

    @Test
    fun `fromStoredValue safely falls back to quickjs`() {
        assertEquals(CipherEngineType.QUICKJS, CipherEngineType.fromStoredValue("RHINO"))
        assertEquals(CipherEngineType.QUICKJS, CipherEngineType.fromStoredValue(null))
        assertEquals(CipherEngineType.QUICKJS, CipherEngineType.fromStoredValue("unknown"))
        assertEquals(CipherEngineType.QUICKJS, CipherEngineType.fromStoredValue("QUICKJS"))
    }

    @Test
    fun `quickjs failure propagates without hidden fallback`() =
        runBlocking {
            val failure = IllegalStateException("quickjs failed")
            val calls = java.util.concurrent.atomic.AtomicInteger(0)

            CipherBridge.registerFactory(CipherEngineType.QUICKJS) {
                object : CipherEngine {
                    override suspend fun signatureTimestamp(videoId: String): Result<Int?> = Result.failure(failure)

                    override suspend fun resolveStreamUrl(
                        videoId: String,
                        signatureCipher: String,
                    ): Result<String> = Result.failure(failure)

                    override suspend fun transformN(
                        videoId: String,
                        url: String,
                    ): Result<String> {
                        calls.incrementAndGet()
                        return Result.failure(failure)
                    }
                }
            }
            CipherBridge.selectEngine(CipherEngineType.QUICKJS)

            val result = CipherBridge.transformN("vid", "https://example.test/v")
            assertTrue(result.isFailure)
            assertSame(failure, result.exceptionOrNull())
            assertEquals(1, calls.get())
        }

    @Test
    fun `quickjs exception propagates without hidden fallback`() =
        runBlocking {
            val failure = IllegalStateException("quickjs threw")
            val calls = java.util.concurrent.atomic.AtomicInteger(0)

            CipherBridge.registerFactory(CipherEngineType.QUICKJS) {
                object : CipherEngine {
                    override suspend fun signatureTimestamp(videoId: String): Result<Int?> = throw failure

                    override suspend fun resolveStreamUrl(
                        videoId: String,
                        signatureCipher: String,
                    ): Result<String> = throw failure

                    override suspend fun transformN(
                        videoId: String,
                        url: String,
                    ): Result<String> {
                        calls.incrementAndGet()
                        throw failure
                    }
                }
            }
            CipherBridge.selectEngine(CipherEngineType.QUICKJS)

            val result = CipherBridge.transformN("vid", "https://example.test/v")
            assertTrue(result.isFailure)
            assertSame(failure, result.exceptionOrNull())
            assertEquals(1, calls.get())
        }
}