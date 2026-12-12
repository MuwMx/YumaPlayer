// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.qbdlx

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import re.muwmix.yuma.flaccore.FlacLogger

data class QobuzWebCreds(val appId: String, val appSecret: String)

fun interface QobuzWebCredentials {
    suspend fun fetch(): QobuzWebCreds?
}

class QobuzWebCredentialsClient(
    private val sharedClient: OkHttpClient,
) : QobuzWebCredentials {
    internal var baseUrl: String = ORIGIN
    private val logger = FlacLogger(TAG)

    override suspend fun fetch(): QobuzWebCreds? = withContext(Dispatchers.IO) {
        runCatching {
            val html = getText("$baseUrl/", "index") ?: run {
                logger.w("fetch failed: index page unavailable")
                return@withContext null
            }
            val chunks = CHUNK_REGEX.findAll(html).map { it.value }.distinct().toList()
            for (chunkPath in chunks) {
                val js = getText("$baseUrl$chunkPath", "chunk") ?: continue
                extractCreds(js)?.let { creds ->
                    logger.i("fetch ok: chunks=${chunks.size} appIdLen=${creds.appId.length}")
                    return@withContext creds
                }
            }
            logger.w("fetch failed: no creds found in chunks=${chunks.size}")
            null
        }.getOrElse { e ->
            logger.w("fetch error: ${e::class.simpleName}")
            null
        }
    }

    internal fun extractCreds(js: String): QobuzWebCreds? {
        val match = CREDS_REGEX.find(js) ?: return null
        val appId = match.groupValues[1]
        val appSecret = match.groupValues[2]
        return QobuzWebCreds(appId = appId, appSecret = appSecret)
    }

    private fun getText(url: String, label: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .get()
            .build()
        return sharedClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                logger.w("$label HTTP ${resp.code}")
                null
            } else {
                resp.body.string()
            }
        }
    }

    companion object {
        private const val TAG = "QobuzWebCreds"
        private const val ORIGIN = "https://open.qobuz.com"
        private const val UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        private val CHUNK_REGEX = Regex("""/resources/[^"']+\.js""")
        private val CREDS_REGEX = Regex("app_id:\"(\\d{9})\",app_secret:\"([a-f0-9]{32})\"")
    }
}
