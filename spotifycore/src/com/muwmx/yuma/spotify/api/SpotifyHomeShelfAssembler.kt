/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeed
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedItem
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedSection
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

internal object SpotifyHomeShelfAssembler {
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MADE_FOR_YOU_PATTERNS =
        listOf(
            "daily mix",
            "discover weekly",
            "release radar",
            "daylist",
            "on repeat",
            "repeat rewind",
            "time capsule",
            "your top songs",
            "blend",
        )

    internal data class ArtistMoreLikeGroup(
        val anchorArtist: SpotifyArtist,
        val playlists: List<SpotifyPlaylist> = emptyList(),
        val relatedArtists: List<SpotifyArtist> = emptyList(),
    )

    internal fun isSpotifyOwnedPlaylist(playlist: SpotifyPlaylist): Boolean =
        playlist.id.startsWith("37i9dQZF1") ||
            playlist.id.startsWith("37i9dQZEVX") ||
            playlist.owner?.id.equals("spotify", ignoreCase = true) ||
            playlist.owner?.displayName.equals("Spotify", ignoreCase = true)

    internal fun isMadeForYouPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return MADE_FOR_YOU_PATTERNS.any { normalized.contains(it) }
    }

    internal fun isTopMixPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        if (isMadeForYouPlaylist(playlist) || isBestOfArtistPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return normalized.endsWith(" mix") || normalized.contains(" mix ")
    }

    internal fun isBestOfArtistPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return normalized.startsWith("this is ")
    }

    internal fun partitionHomePlaylists(
        playlists: List<SpotifyPlaylist>,
        limit: Int,
    ): Pair<List<SpotifyPlaylist>, List<SpotifyPlaylist>> {
        val unique = playlists.distinctBy { it.id }
        val (madeForYou, userOwned) = unique.partition(::isMadeForYouPlaylist)
        return madeForYou.take(limit) to userOwned.take(limit)
    }

    internal fun contextualDayTimeTitle(
        dayOfWeek: Int,
        hourOfDay: Int,
    ): String {
        val safeDay = ((dayOfWeek - 1).mod(7)) + 1
        val weekday = DayOfWeek.of(safeDay).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val period =
            when (hourOfDay.mod(24)) {
                in 5..11 -> "morning"
                in 12..17 -> "afternoon"
                else -> "evening"
            }
        return "Soundtrack your $weekday $period"
    }

    internal fun contextualDayTimeKeywords(hourOfDay: Int): List<String> =
        when (hourOfDay.mod(24)) {
            in 5..11 -> listOf("morning", "coffee", "wake up", "acoustic", "happy", "sunrise")
            in 12..17 -> listOf("afternoon", "focus", "energy", "work", "upbeat", "pop")
            else -> listOf("evening", "late night", "night", "lofi", "lo-fi", "relax", "chill", "sleep")
        }

    internal fun contextualDayTimeQueries(hourOfDay: Int): List<String> =
        when (hourOfDay.mod(24)) {
            in 5..11 -> listOf("morning mix", "coffee chill", "wake up happy")
            in 12..17 -> listOf("afternoon mix", "focus mix", "upbeat energy")
            else -> listOf("evening chill", "late night vibes", "lofi relax")
        }

    internal fun deduplicateStationUris(uris: List<String?>): List<String> =
        uris
            .mapNotNull { raw ->
                val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                SpotifySpclientMetadata.canonicalMusicUri(trimmed) ?: trimmed
            }.filter { it.startsWith("spotify:playlist:") }
            .distinct()

    internal fun selectDiverseStationSeeds(
        trackUris: List<String>,
        artistUris: List<String>,
        maxSeeds: Int = 10,
    ): List<String> {
        val result = LinkedHashSet<String>()
        val maxLen = maxOf(trackUris.size, artistUris.size)
        for (i in 0 until maxLen) {
            if (result.size >= maxSeeds) break
            trackUris.getOrNull(i)?.let { result.add(it) }
            if (result.size >= maxSeeds) break
            artistUris.getOrNull(i)?.let { result.add(it) }
        }
        return result.toList()
    }

    internal fun assembleSpclientHomeFeed(
        recentTargetContexts: List<RecentlyPlayedContext>,
        allKnownPlaylists: Map<String, SpotifyPlaylist>,
        hydratedAlbums: Map<String, SpotifyAlbum>,
        hydratedArtists: Map<String, SpotifyArtist>,
        madeForYouPlaylists: List<SpotifyPlaylist>,
        userPlaylists: List<SpotifyPlaylist>,
        stationPlaylists: List<SpotifyPlaylist>,
        savedAlbumUris: List<String>,
        topArtistsUris: List<String>,
        topMixPlaylists: List<SpotifyPlaylist> = emptyList(),
        bestOfArtistsPlaylists: List<SpotifyPlaylist> = emptyList(),
        moreLikeGroups: List<ArtistMoreLikeGroup> = emptyList(),
        contextualPlaylists: List<SpotifyPlaylist> = emptyList(),
        dayOfWeek: Int = LocalDate.now().dayOfWeek.value,
        hourOfDay: Int = LocalTime.now().hour,
    ): SpotifyHomeFeed {
        val seenUris = HashSet<String>()
        val seenTitleKeys = HashSet<String>()

        fun dedupeItems(items: List<SpotifyHomeFeedItem>): List<SpotifyHomeFeedItem> =
            items.filter { item ->
                val canonicalUri = SpotifySpclientMetadata.canonicalMusicUri(item.uri) ?: item.uri
                val titleKey = itemTitleKey(item)
                val uriAdded = seenUris.add(canonicalUri)
                val titleAdded = titleKey == null || seenTitleKeys.add(titleKey)
                if (uriAdded && titleAdded) {
                    true
                } else {
                    if (uriAdded) seenUris.remove(canonicalUri)
                    if (titleAdded && titleKey != null) seenTitleKeys.remove(titleKey)
                    false
                }
            }

        val madeForYouItems = madeForYouPlaylists.map(::toHomePlaylistItem)
        val topMixItems = topMixPlaylists.map(::toHomePlaylistItem)
        val contextualItems = contextualPlaylists.map(::toHomePlaylistItem)
        val bestOfItems = bestOfArtistsPlaylists.map(::toHomePlaylistItem)
        val userPlaylistItems = userPlaylists.map(::toHomePlaylistItem)
        val stationItems = stationPlaylists.map(::toHomePlaylistItem)
        val albumItems = savedAlbumUris.mapNotNull { uri -> hydratedAlbums[uri]?.toHomeAlbumItem(uri) }
        val artistItems = topArtistsUris.mapNotNull { uri -> hydratedArtists[uri]?.toHomeArtistItem(uri) }

        val hydratedRecentItems =
            recentTargetContexts
                .mapNotNull { ctx ->
                    when {
                        ctx.uri.startsWith("spotify:playlist:") -> allKnownPlaylists[ctx.uri]?.let(::toHomePlaylistItem)
                        ctx.uri.startsWith("spotify:album:") -> hydratedAlbums[ctx.uri]?.toHomeAlbumItem(ctx.uri)
                        ctx.uri.startsWith("spotify:artist:") -> hydratedArtists[ctx.uri]?.toHomeArtistItem(ctx.uri)
                        else -> null
                    }
                }.take(8)
        val rawRecentItems =
            if (hydratedRecentItems.isNotEmpty()) {
                hydratedRecentItems
            } else {
                ((madeForYouItems + userPlaylistItems).take(4) + albumItems.take(4)).take(8)
            }

        val sections =
            buildList {
                fun addSection(
                    sectionUri: String,
                    title: String?,
                    typename: String,
                    candidates: List<SpotifyHomeFeedItem>,
                    cap: Int? = null,
                ) {
                    val deduped = dedupeItems(candidates).let { if (cap != null) it.take(cap) else it }
                    if (deduped.isEmpty()) return
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = sectionUri,
                            title = title,
                            typename = typename,
                            totalCount = deduped.size,
                            items = deduped,
                        ),
                    )
                }

                addSection(
                    sectionUri = "spotify:section:recent",
                    title = null,
                    typename = "HomeShortsSectionData",
                    candidates = rawRecentItems,
                    cap = 8,
                )
                addSection(
                    sectionUri = "spotify:section:made_for_you",
                    title = "Made For You",
                    typename = "HomeGenericSectionData",
                    candidates = madeForYouItems,
                )
                addSection(
                    sectionUri = "spotify:section:top_mixes",
                    title = "Your Top Mixes",
                    typename = "HomeGenericSectionData",
                    candidates = topMixItems,
                )
                addSection(
                    sectionUri = "spotify:section:contextual_day_time",
                    title = contextualDayTimeTitle(dayOfWeek, hourOfDay),
                    typename = "HomeGenericSectionData",
                    candidates = contextualItems,
                )
                addSection(
                    sectionUri = "spotify:section:best_of_artists",
                    title = "Best of Artists",
                    typename = "HomeGenericSectionData",
                    candidates = bestOfItems,
                )
                addSection(
                    sectionUri = "spotify:section:stations",
                    title = "Recommended Stations",
                    typename = "HomeGenericSectionData",
                    candidates = stationItems,
                )
                moreLikeGroups.take(2).forEach { group ->
                    val mixed =
                        group.playlists.map(::toHomePlaylistItem) +
                            group.relatedArtists.map { artist ->
                                artist.toHomeArtistItem(artist.uri ?: "spotify:artist:${artist.id}")
                            }
                    addSection(
                        sectionUri = "spotify:section:more_like_${group.anchorArtist.id}",
                        title = "More Like ${group.anchorArtist.name}",
                        typename = "HomeGenericSectionData",
                        candidates = mixed,
                    )
                }
                addSection(
                    sectionUri = "spotify:section:playlists",
                    title = "Your Playlists",
                    typename = "HomeGenericSectionData",
                    candidates = userPlaylistItems,
                )
                addSection(
                    sectionUri = "spotify:section:artists",
                    title = "Your Favorite Artists",
                    typename = "HomeGenericSectionData",
                    candidates = artistItems,
                )
                addSection(
                    sectionUri = "spotify:section:albums",
                    title = "Saved Albums",
                    typename = "HomeGenericSectionData",
                    candidates = albumItems,
                )
            }

        return SpotifyHomeFeed(
            greeting = null,
            sections = sections,
        )
    }

    internal fun normalizeDedupeKey(value: String): String =
        value.trim().replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)

    private fun itemTitleKey(item: SpotifyHomeFeedItem): String? {
        val rawTitle =
            when (item) {
                is SpotifyHomeFeedItem.Playlist -> item.name
                is SpotifyHomeFeedItem.Album -> item.name
                is SpotifyHomeFeedItem.Artist -> item.name
            }
        val norm = normalizeDedupeKey(rawTitle)
        if (norm.isEmpty()) return null
        val kind =
            when (item) {
                is SpotifyHomeFeedItem.Playlist -> "playlist"
                is SpotifyHomeFeedItem.Album -> "album"
                is SpotifyHomeFeedItem.Artist -> "artist"
            }
        return "$kind:$norm"
    }

    private fun toHomePlaylistItem(pl: SpotifyPlaylist): SpotifyHomeFeedItem.Playlist =
        SpotifyHomeFeedItem.Playlist(
            uri = pl.uri ?: "spotify:playlist:${pl.id}",
            id = pl.id,
            name = pl.name,
            description = pl.description,
            format = null,
            totalCount = pl.tracks?.total ?: 0,
            imageUrl = pl.images.firstOrNull()?.url,
            extractedColorHex = null,
            ownerName = pl.owner?.displayName ?: pl.owner?.id,
            madeForUsername = null,
            images = pl.images,
        )

    private fun SpotifyAlbum.toHomeAlbumItem(fallbackUri: String): SpotifyHomeFeedItem.Album =
        SpotifyHomeFeedItem.Album(
            uri = uri ?: fallbackUri,
            id = id,
            name = name,
            albumType = albumType,
            artists = artists,
            imageUrl = images.firstOrNull()?.url,
            images = images,
        )

    private fun SpotifyArtist.toHomeArtistItem(fallbackUri: String): SpotifyHomeFeedItem.Artist =
        SpotifyHomeFeedItem.Artist(
            uri = uri ?: fallbackUri,
            id = id,
            name = name,
            imageUrl = images.firstOrNull()?.url,
            images = images,
        )
}
