/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component.carousel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import moe.rukamori.archivetune.db.entities.Album
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.LocalItem
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.models.SimilarRecommendation
import moe.rukamori.archivetune.ui.screens.recap.RecapHomeEntrySummary

@Immutable
data class HeroItem(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
)

@Immutable
data class HeroCardLabel(
    val text: String,
    val prefix: String? = null,
    val seedCoverUrl: String? = null,
    val isRoundSeed: Boolean = false,
)

typealias HeroCarouselItem = HeroDisplayItem

sealed interface HeroDisplayItem {
    val key: String

    @Immutable
    data class Track(val item: HeroItem) : HeroDisplayItem {
        override val key: String get() = "hero_track_${item.id}"
    }

    @Immutable
    data class Continue(
        val item: HeroItem,
        val localItem: LocalItem? = null,
        val label: HeroCardLabel = HeroCardLabel(text = "Continue"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_continue_${item.id}"
    }

    @Immutable
    data class OnRepeat(
        val item: HeroItem,
        val localItem: LocalItem? = null,
        val label: HeroCardLabel = HeroCardLabel(text = "On repeat"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_on_repeat_${item.id}"
    }

    @Immutable
    data class BackInRotation(
        val item: HeroItem,
        val song: Song? = null,
        val label: HeroCardLabel = HeroCardLabel(text = "Back in rotation"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_back_in_rotation_${item.id}"
    }

    @Immutable
    data class BecauseYouListenToArtist(
        val item: HeroItem,
        val ytItem: YTItem? = null,
        val label: HeroCardLabel,
    ) : HeroDisplayItem {
        override val key: String get() = "hero_because_artist_${item.id}"
    }

    @Immutable
    data class BecauseYouPlayedAlbum(
        val item: HeroItem,
        val ytItem: YTItem? = null,
        val label: HeroCardLabel,
    ) : HeroDisplayItem {
        override val key: String get() = "hero_because_album_${item.id}"
    }

    @Immutable
    data class FromYourPlaylists(
        val playlist: PlaylistItem,
        val item: HeroItem,
        val label: HeroCardLabel = HeroCardLabel(text = "From your playlists"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_playlist_${playlist.id}"
    }

    @Immutable
    data class Discover(
        val item: HeroItem,
        val song: Song? = null,
        val label: HeroCardLabel = HeroCardLabel(text = "Discover"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_discover_${item.id}"
    }

    @Immutable
    data class YearlyRewrap(
        val year: Int,
        val totalMs: Long,
        val thumbnailUrl: String?,
        val label: HeroCardLabel = HeroCardLabel(text = "Yearly rewrap"),
    ) : HeroDisplayItem {
        override val key: String get() = "hero_yearly_rewrap_$year"
    }

    @Immutable
    data object RollCard : HeroDisplayItem {
        override val key: String get() = "hero_roll_card"
    }
}

internal fun buildHeroCarouselItems(
    richCardsEnabled: Boolean,
    quickPicks: List<Song>,
    rollCandidatesCount: Int,
    keepListening: List<LocalItem> = emptyList(),
    forgottenFavorites: List<Song> = emptyList(),
    similarRecommendations: List<SimilarRecommendation> = emptyList(),
    accountPlaylists: List<PlaylistItem> = emptyList(),
    activeRecapSummary: RecapHomeEntrySummary? = null,
    maxItems: Int = 10,
): List<HeroDisplayItem> {
    if (!richCardsEnabled) {
        return buildList {
            quickPicks.forEach { song ->
                add(HeroDisplayItem.Track(song.toHeroItem()))
            }
            if (rollCandidatesCount >= HeroCarouselTokens.GachaMinPool) {
                add(HeroDisplayItem.RollCard)
            }
        }
    }

    val result = mutableListOf<HeroDisplayItem>()
    val usedIds = mutableSetOf<String>()

    if (activeRecapSummary != null) {
        result += HeroDisplayItem.YearlyRewrap(
            year = activeRecapSummary.year,
            totalMs = activeRecapSummary.totalMs,
            thumbnailUrl = activeRecapSummary.topSongThumbnailUrl,
        )
    }

    keepListening.firstOrNull()?.let { firstKeep ->
        if (usedIds.add(firstKeep.id)) {
            result += HeroDisplayItem.Continue(
                item = firstKeep.toHeroItem(),
                localItem = firstKeep,
            )
        }
    }

    if (rollCandidatesCount >= HeroCarouselTokens.GachaMinPool && result.size < maxItems) {
        result += HeroDisplayItem.RollCard
    }

    val playlistsToReserve = accountPlaylists.filter { it.id !in usedIds }.take(2)
    val middleLimit = (maxItems - playlistsToReserve.size).coerceAtLeast(result.size)

    val discoverQueue = ArrayDeque(quickPicks)
    val onRepeatQueue = ArrayDeque<LocalItem>().apply {
        addAll(keepListening.drop(1))
        addAll(quickPicks)
    }
    val backInRotationQueue = ArrayDeque(forgottenFavorites)
    val artistRecQueue = ArrayDeque(
        similarRecommendations.filter { it.title is Artist },
    )
    val albumRecQueue = ArrayDeque(
        similarRecommendations.filter { it.title is Album },
    )

    fun nextDiscover(): HeroDisplayItem? {
        while (discoverQueue.isNotEmpty()) {
            val song = discoverQueue.removeFirst()
            if (usedIds.add(song.id)) {
                return HeroDisplayItem.Discover(item = song.toHeroItem(), song = song)
            }
        }
        return null
    }

    fun nextOnRepeat(): HeroDisplayItem? {
        while (onRepeatQueue.isNotEmpty()) {
            val candidate = onRepeatQueue.removeFirst()
            if (usedIds.add(candidate.id)) {
                return HeroDisplayItem.OnRepeat(item = candidate.toHeroItem(), localItem = candidate)
            }
        }
        return null
    }

    fun nextBackInRotation(): HeroDisplayItem? {
        while (backInRotationQueue.isNotEmpty()) {
            val song = backInRotationQueue.removeFirst()
            if (usedIds.add(song.id)) {
                return HeroDisplayItem.BackInRotation(item = song.toHeroItem(), song = song)
            }
        }
        return null
    }

    fun nextBecauseArtist(): HeroDisplayItem? {
        while (artistRecQueue.isNotEmpty()) {
            val rec = artistRecQueue.removeFirst()
            val artist = rec.title as? Artist ?: continue
            val ytItem = rec.items.firstOrNull { usedIds.add(it.id) } ?: continue
            return HeroDisplayItem.BecauseYouListenToArtist(
                item = ytItem.toHeroItem(),
                ytItem = ytItem,
                label = HeroCardLabel(
                    text = artist.artist.name,
                    seedCoverUrl = artist.thumbnailUrl,
                    isRoundSeed = true,
                ),
            )
        }
        return null
    }

    fun nextBecauseAlbum(): HeroDisplayItem? {
        while (albumRecQueue.isNotEmpty()) {
            val rec = albumRecQueue.removeFirst()
            val album = rec.title as? Album ?: continue
            val ytItem = rec.items.firstOrNull { usedIds.add(it.id) } ?: continue
            return HeroDisplayItem.BecauseYouPlayedAlbum(
                item = ytItem.toHeroItem(),
                ytItem = ytItem,
                label = HeroCardLabel(
                    text = album.album.title,
                    seedCoverUrl = album.thumbnailUrl,
                    isRoundSeed = false,
                ),
            )
        }
        return null
    }

    val generators: List<() -> HeroDisplayItem?> = listOf(
        ::nextDiscover,
        ::nextOnRepeat,
        ::nextBackInRotation,
        ::nextBecauseArtist,
        ::nextBecauseAlbum,
    )

    var madeProgress = true
    while (result.size < middleLimit && madeProgress) {
        madeProgress = false
        for (gen in generators) {
            if (result.size >= middleLimit) break
            val next = gen()
            if (next != null) {
                result += next
                madeProgress = true
            }
        }
    }

    for (playlist in playlistsToReserve) {
        if (result.size >= maxItems) break
        if (usedIds.add(playlist.id)) {
            result += HeroDisplayItem.FromYourPlaylists(
                playlist = playlist,
                item = playlist.toHeroItem(),
            )
        }
    }

    return result
}

private fun LocalItem.toHeroItem(): HeroItem =
    when (this) {
        is Song -> HeroItem(
            id = id,
            title = song.title,
            artist = artists.joinToString(", ") { it.name },
            thumbnailUrl = song.thumbnailUrl,
        )
        is Album -> HeroItem(
            id = id,
            title = album.title,
            artist = artists.joinToString(", ") { it.name },
            thumbnailUrl = album.thumbnailUrl,
        )
        is Artist -> HeroItem(
            id = id,
            title = artist.name,
            artist = "",
            thumbnailUrl = artist.thumbnailUrl,
        )
        else -> HeroItem(
            id = id,
            title = title,
            artist = "",
            thumbnailUrl = thumbnailUrl,
        )
    }

private fun YTItem.toHeroItem(): HeroItem =
    when (this) {
        is SongItem -> HeroItem(
            id = id,
            title = title,
            artist = artists.joinToString(", ") { it.name },
            thumbnailUrl = thumbnail,
        )
        is AlbumItem -> HeroItem(
            id = id,
            title = title,
            artist = artists?.joinToString(", ") { it.name }.orEmpty(),
            thumbnailUrl = thumbnail,
        )
        is PlaylistItem -> HeroItem(
            id = id,
            title = title,
            artist = author?.name.orEmpty(),
            thumbnailUrl = thumbnail,
        )
        is ArtistItem -> HeroItem(
            id = id,
            title = title,
            artist = "",
            thumbnailUrl = thumbnail,
        )
    }

enum class HeroRollPhase {
    Idle,
    Rolling,
    Landed,
}

@Immutable
class HeroRollTint(
    val light: Color,
    val deep: Color,
)

@Stable
class HeroRollState {
    var candidates by mutableStateOf<List<HeroItem>>(emptyList())
    var phase by mutableStateOf(HeroRollPhase.Idle)
    var result by mutableStateOf<HeroItem?>(null)
    var completionToken by mutableLongStateOf(0L)

    val reel: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val pointerKick: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val landPop: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val burst: Animatable<Float, AnimationVector1D> = Animatable(0f)

    val tints = mutableStateMapOf<String, HeroRollTint>()
}
