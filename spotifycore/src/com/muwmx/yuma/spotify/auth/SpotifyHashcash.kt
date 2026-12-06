// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import moe.rukamori.archivetune.spotify.Spotify
import java.nio.ByteBuffer
import java.security.MessageDigest

internal suspend fun solveHashcash(
    context: ByteArray,
    prefix: ByteArray,
    bits: Int,
): ByteArray = coroutineScope {
    if (bits !in 0..64 || prefix.size !in 1..256) {
        throw Spotify.SpotifyException(400, "Invalid Hashcash challenge parameters")
    }
    val startedNs = System.nanoTime()
    val seed = ByteBuffer.wrap(MessageDigest.getInstance("SHA-1").digest(context)).getLong(12)
    val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    val workers = List(workerCount) { worker ->
        async(Dispatchers.Default) {
            val digest = MessageDigest.getInstance("SHA-1")
            val input = prefix.copyOf(prefix.size + 16)
            val candidate = ByteBuffer.wrap(input)
            val hash = ByteArray(20)
            val result = ByteBuffer.wrap(hash)
            var counter = worker.toLong()
            var iterations = 0
            while (true) {
                if (iterations++ and 1023 == 0) {
                    ensureActive()
                    if (System.nanoTime() - startedNs >= 30_000_000_000L) {
                        throw Spotify.SpotifyException(408, "Hashcash challenge timed out")
                    }
                }
                candidate.putLong(prefix.size, seed + counter).putLong(prefix.size + 8, counter)
                digest.update(input)
                digest.digest(hash, 0, hash.size)
                if (java.lang.Long.numberOfTrailingZeros(result.getLong(12)) >= bits) {
                    return@async input.copyOfRange(prefix.size, input.size)
                }
                counter += workerCount
            }
            @Suppress("UNREACHABLE_CODE")
            error("Unreachable")
        }
    }
    try {
        select {
            workers.forEach { worker ->
                worker.onAwait { it }
            }
        }
    } finally {
        workers.forEach { it.cancel() }
    }
}
