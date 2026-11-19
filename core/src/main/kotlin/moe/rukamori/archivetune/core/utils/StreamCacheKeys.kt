/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.core.utils

const val STREAM_V2_YT_PREFIX = "stream_v2_YT_MUSIC_"
const val STREAM_V2_FLAC_PREFIX = "stream_v2_FLAC_"
const val LEGACY_FLAC_CACHE_KEY_PREFIX = "flac_"

fun ytStreamCacheKey(mediaId: String): String = "$STREAM_V2_YT_PREFIX$mediaId"

fun flacStreamCacheKey(mediaId: String): String = "$STREAM_V2_FLAC_PREFIX$mediaId"

fun flacCacheKey(mediaId: String): String = "$LEGACY_FLAC_CACHE_KEY_PREFIX$mediaId"

fun extractMediaIdFromCacheKey(key: String): String =
    when {
        key.startsWith(STREAM_V2_YT_PREFIX) -> key.removePrefix(STREAM_V2_YT_PREFIX)
        key.startsWith(STREAM_V2_FLAC_PREFIX) -> key.removePrefix(STREAM_V2_FLAC_PREFIX)
        key.startsWith(LEGACY_FLAC_CACHE_KEY_PREFIX) -> key.removePrefix(LEGACY_FLAC_CACHE_KEY_PREFIX)
        else -> key
    }

fun Long.saturatingAdd(value: Long): Long {
    if (value <= 0L) return this
    val result = this + value
    return if (result < this) Long.MAX_VALUE else result
}
