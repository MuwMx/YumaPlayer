/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.playlist.cache.CachedSong
import moe.rukamori.archivetune.spotify.models.SpotifyTrack

/**
 * Conversions from each playlist source's native item into the unified
 * [PlaylistTrack] with a strongly typed [PlaylistTrackOrigin].
 */

fun PlaylistSong.toPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = song.id,
        title = song.song.title,
        artists = song.artists.map { it.name },
        durationMs = song.song.duration * 1000L,
        thumbnailUrl = song.song.thumbnailUrl,
        explicit = song.song.explicit,
        origin = PlaylistTrackOrigin.Local(this),
    )

fun Song.toAutoPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = id,
        title = song.title,
        artists = artists.map { it.name },
        durationMs = song.duration * 1000L,
        thumbnailUrl = song.thumbnailUrl,
        explicit = song.explicit,
        origin = PlaylistTrackOrigin.Auto(this),
    )

fun Song.toTopPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = id,
        title = song.title,
        artists = artists.map { it.name },
        durationMs = song.duration * 1000L,
        thumbnailUrl = song.thumbnailUrl,
        explicit = song.explicit,
        origin = PlaylistTrackOrigin.Top(this),
    )

fun Song.toPlaylistTrack(): PlaylistTrack = toAutoPlaylistTrack()

fun SongItem.toPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = id,
        title = title,
        artists = artists.map { it.name },
        durationMs = duration?.times(1000L),
        thumbnailUrl = thumbnail,
        explicit = explicit,
        origin = PlaylistTrackOrigin.Online(this),
    )

fun SpotifyTrack.toPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = id,
        title = name,
        artists = artists.map { it.name },
        durationMs = durationMs.takeIf { it > 0 }?.toLong(),
        thumbnailUrl = album?.images?.firstOrNull()?.url,
        explicit = explicit,
        origin = PlaylistTrackOrigin.Spotify(this),
    )

fun CachedSong.toPlaylistTrack(): PlaylistTrack =
    PlaylistTrack(
        id = id,
        title = title,
        artists = artists.map { it.name },
        durationMs = duration * 1000L,
        thumbnailUrl = thumbnailUrl,
        explicit = song.song.explicit,
        origin = PlaylistTrackOrigin.Cache(this),
    )
