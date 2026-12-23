/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify

import re.muwmix.yuma.db.entities.EventWithSong
import re.muwmix.yuma.db.entities.SpotifyMatchEntity
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import java.time.ZoneOffset

data class TimedSpotifyTrack(
    val track: SpotifyTrack,
    val timestampMs: Long,
)

fun mergeRecentTracks(
    local: List<TimedSpotifyTrack>,
    remote: List<TimedSpotifyTrack>,
    limit: Int = 20,
): List<SpotifyTrack> {
    if (limit <= 0) return emptyList()
    val combined =
        (local + remote).sortedWith(
            compareByDescending<TimedSpotifyTrack> { it.timestampMs }
                .thenByDescending { metadataScore(it.track) },
        )

    val seenIds = HashSet<String>()
    val byId =
        combined.filter { entry ->
            val id = entry.track.id.trim()
            id.isBlank() || seenIds.add(id)
        }

    val seenFallbackKeys = HashSet<String>()
    val deduped =
        byId.filter { entry ->
            val key = fallbackKey(entry.track)
            key == null || seenFallbackKeys.add(key)
        }

    return deduped.take(limit).map { it.track }
}

private fun metadataScore(track: SpotifyTrack): Int =
    listOf(
        track.id.isNotBlank(),
        track.name.isNotBlank(),
        track.artists.any { it.name.isNotBlank() },
        track.durationMs > 0,
    ).count { it }

private fun fallbackKey(track: SpotifyTrack): String? {
    val title = normalizeKeyPart(track.name)
    val artist = normalizeKeyPart(track.artists.firstOrNull()?.name.orEmpty())
    if (title.isBlank() || artist.isBlank()) return null
    return "$title|$artist"
}

private val PARENTHETICAL_NOISE = Regex("[(\\[][^)\\]]*[)\\]]")
private val NON_ALPHANUMERIC = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizeKeyPart(value: String): String =
    value
        .lowercase()
        .replace(PARENTHETICAL_NOISE, " ")
        .replace(NON_ALPHANUMERIC, " ")
        .trim()
        .replace(Regex("\\s+"), " ")

fun mapLocalRecentEvents(
    events: List<EventWithSong>,
    matchLoader: (List<String>) -> List<SpotifyMatchEntity>,
): List<TimedSpotifyTrack> {
    if (events.isEmpty()) return emptyList()
    val youtubeIds = events.map { it.event.songId }.distinct()
    val matchesByYouTubeId = matchLoader(youtubeIds).associateBy { it.youtubeId }

    return events.mapNotNull { entry ->
        val match = matchesByYouTubeId[entry.event.songId] ?: return@mapNotNull null
        if (match.spotifyId.isBlank()) return@mapNotNull null
        val song = entry.song
        val artistNames =
            song.artists
                .map { it.name }
                .filter { it.isNotBlank() }
                .ifEmpty { listOfNotNull(match.artist.takeIf { it.isNotBlank() }) }
        val thumbUrl =
            song.thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: song.album?.thumbnailUrl?.takeIf { it.isNotBlank() }
        val images = thumbUrl?.let { listOf(SpotifyImage(url = it)) }.orEmpty()
        val album =
            if (song.album != null || images.isNotEmpty()) {
                SpotifySimpleAlbum(
                    id = song.album?.id.orEmpty(),
                    name = song.album?.title.orEmpty(),
                    images = images,
                )
            } else {
                null
            }
        TimedSpotifyTrack(
            track =
                SpotifyTrack(
                    id = match.spotifyId,
                    name = song.title.ifBlank { match.title },
                    artists = artistNames.map { SpotifySimpleArtist(name = it) },
                    album = album,
                    durationMs = (song.song.duration * 1000).coerceAtLeast(0),
                    explicit = song.song.explicit,
                ),
            timestampMs = entry.event.timestamp.toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
    }
}
