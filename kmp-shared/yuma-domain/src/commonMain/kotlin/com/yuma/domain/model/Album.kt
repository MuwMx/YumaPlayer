package com.yuma.domain.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

@Serializable
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val coverUrl: String? = null,
    val releaseDate: LocalDateTime? = null,
    val totalTracks: Int = 0,
    val durationSec: Int = 0,
    val genre: String? = null,
    val label: String? = null,
    val year: Int? = null,
    val sourceService: SourceService = SourceService.LOCAL,
    val externalIds: Map<String, String> = emptyMap(),
    val tracks: List<Track> = emptyList(),
) {
    val displayTitle: String
        get() = if (title.isNotEmpty()) title else "Unknown Album"

    val displayArtist: String
        get() = if (artist.isNotEmpty()) artist else "Unknown Artist"

    val formattedReleaseDate: String
        get() = releaseDate?.let { "${it.year}-${it.monthNumber.toString().padStart(2, '0')}-${it.dayOfMonth.toString().padStart(2, '0')}" } ?: "Unknown Date"

    val isComplete: Boolean
        get() = tracks.size == totalTracks && totalTracks > 0
}

@Serializable
data class Artist(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val bio: String? = null,
    val genres: List<String> = emptyList(),
    val totalTracks: Int = 0,
    val totalAlbums: Int = 0,
    val sourceService: SourceService = SourceService.LOCAL,
    val externalIds: Map<String, String> = emptyMap(),
    val topTracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
) {
    val displayName: String
        get() = if (name.isNotEmpty()) name else "Unknown Artist"
}

@Serializable
data class Playlist(
    val id: String,
    val title: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val owner: String? = null,
    val ownerId: String? = null,
    val isPublic: Boolean = true,
    val isCollaborative: Boolean = false,
    val totalTracks: Int = 0,
    val durationSec: Int = 0,
    val sourceService: SourceService = SourceService.LOCAL,
    val externalIds: Map<String, String> = emptyMap(),
    val tracks: List<Track> = emptyList(),
    val dateCreated: LocalDateTime = LocalDateTime.now(),
    val dateModified: LocalDateTime = LocalDateTime.now(),
) {
    val displayTitle: String
        get() = if (title.isNotEmpty()) title else "Untitled Playlist"

    val trackCount: Int
        get() = tracks.size.coerceAtLeast(totalTracks)

    fun copyWithTracks(newTracks: List<Track>): Playlist = copy(
        tracks = newTracks,
        totalTracks = newTracks.size,
        durationSec = newTracks.sumOf { it.durationSec },
        dateModified = LocalDateTime.now()
    )
}