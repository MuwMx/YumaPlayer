/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import re.muwmix.yuma.desktop.data.DesktopPaths
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import okio.ByteString.Companion.encodeUtf8

/**
 * Lightweight image loader compatible with Compose Multiplatform Desktop (Skia).
 * Memory LRU + disk cache under ~/.cache/yuma-desktop/artwork.
 */
object ImageLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val memory = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 160
    }

    private val failed = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 128
    }

    private var customHeadersProvider: (() -> Map<String, String>)? = null
    private var proxyProvider: (() -> java.net.Proxy?)? = null

    fun configure(headers: () -> Map<String, String>, proxy: () -> java.net.Proxy?) {
        customHeadersProvider = headers
        proxyProvider = proxy
    }

    fun invalidate(url: String) {
        synchronized(memory) { memory.remove(url) }
        runCatching { diskFile(url).delete() }
    }

    private fun diskFile(url: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(url.encodeUtf8().toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(DesktopPaths.artworkCacheDir, hash)
    }

    suspend fun load(url: String?, allowNetwork: Boolean = true): ImageBitmap? {
        val key = normalizeArtworkUrl(url) ?: return null
        synchronized(memory) { memory[key] }?.let { return it }
        val now = System.currentTimeMillis()
        synchronized(failed) {
            failed[key]?.let { if (now - it < 20_000L) return null }
        }

        return withContext(Dispatchers.IO) {
            val file = diskFile(key)
            var bytes: ByteArray? = null
            if (file.exists() && file.length() > 0) {
                bytes = runCatching { file.readBytes() }.getOrNull()
            }
            if (bytes == null && allowNetwork) {
                bytes = fetch(key)
                if (bytes != null) {
                    runCatching {
                        val tmp = File(file.parentFile, file.name + ".tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(file)
                    }
                }
            }
            val decoded = bytes?.let { data ->
                runCatching { data.decodeToImageBitmap() }.getOrNull()
            }
            if (decoded != null) {
                synchronized(memory) { memory[key] = decoded }
            } else if (allowNetwork) {
                synchronized(failed) { failed[key] = System.currentTimeMillis() }
            }
            decoded
        }
    }

    private fun fetch(url: String): ByteArray? {
        return runCatching {
            val builder = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/141.0 Safari/537.36")
            customHeadersProvider?.invoke()?.forEach { (k, v) -> builder.header(k, v) }
            val clientToUse = proxyProvider?.invoke()?.let { proxy ->
                client.newBuilder().proxy(proxy).build()
            } ?: client
            clientToUse.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val ct = response.header("Content-Type").orEmpty()
                if (ct.startsWith("text/html")) return null
                response.body?.bytes()
            }
        }.getOrNull()
    }

    fun normalizeArtworkUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (raw.startsWith("data:")) return null
        return raw
            .replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
            .replace(Regex("=s\\d+(-c[^&]*)?$"), "=w544-h544")
            .replace("http://", "https://")
    }
}
