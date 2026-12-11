/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.aicontentfilter

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.Artist
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.models.MediaMetadata
import javax.inject.Inject

class ObserveAiContentFilterUseCase
    @Inject
    constructor(
        private val repository: AiContentFilterRepository,
    ) {
        operator fun invoke(): Flow<Pair<AiContentFilterSettings, AiContentFilterStatus>> =
            combine(repository.observeSettings(), repository.observeStatus(), ::Pair)
    }

class UpdateAiContentFilterSettingsUseCase
    @Inject
    constructor(
        private val repository: AiContentFilterRepository,
    ) {
        suspend fun setEnabled(enabled: Boolean) {
            repository.setEnabled(enabled)
        }

        suspend fun setIncludeModerateConfidence(enabled: Boolean) {
            repository.setIncludeModerateConfidence(enabled)
        }
    }

class RefreshAiContentFilterUseCase
    @Inject
    constructor(
        private val repository: AiContentFilterRepository,
    ) {
        suspend operator fun invoke(force: Boolean): AiContentFilterRefreshResult = repository.refreshIfStale(force)
    }

class LoadAiContentFilterPolicyUseCase
    @Inject
    constructor(
        private val repository: AiContentFilterRepository,
    ) {
        suspend operator fun invoke(): AiContentFilterPolicy {
            val settings = repository.getSettings()
            if (!settings.enabled) return AiContentFilterPolicy.Disabled

            repository.triggerBackgroundRefreshIfStale()
            val lists = repository.loadLists()
            val blockedKeys =
                if (settings.includeModerateConfidence) {
                    lists.blocklistNames + lists.warnlistNames
                } else {
                    lists.blocklistNames
                }
            val blockedIds =
                if (settings.includeModerateConfidence) {
                    lists.blocklistIds + lists.warnlistIds
                } else {
                    lists.blocklistIds
                }
            return AiContentFilterPolicy(
                enabled = true,
                blockedChannelKeys = blockedKeys,
                blockedArtistIds = blockedIds,
            )
        }
    }

class FilterAiContentUseCase
    @Inject
    constructor(
        private val aiMarkedArtistsStore: AiMarkedArtistsStore?,
    ) {
        constructor() : this(null)
        operator fun <T : YTItem> invoke(
            items: List<T>,
            policy: AiContentFilterPolicy,
        ): List<T> {
            val hasManualMarks = aiMarkedArtistsStore?.markedArtists?.value?.isNotEmpty() == true
            if (!policy.enabled && !hasManualMarks) return items
            return items.filterNot { item -> matchesYtItem(item, policy) }
        }

        fun matchesMediaMetadata(
            metadata: MediaMetadata,
            policy: AiContentFilterPolicy,
        ): Boolean {
            if (isManuallyMarked(metadata)) return true
            if (!policy.enabled) return false
            if (matchesBlocklist(metadata, policy)) return true
            return matchesRegexHeuristic(metadata)
        }

        fun isAiMedia(
            metadata: MediaMetadata,
            policy: AiContentFilterPolicy,
        ): Boolean = matchesMediaMetadata(metadata, policy)

        private fun isManuallyMarked(metadata: MediaMetadata): Boolean {
            val store = aiMarkedArtistsStore ?: return false
            return metadata.artists.any { artist -> store.isArtistMarked(artist.id, artist.name) }
        }

        private fun matchesBlocklist(
            metadata: MediaMetadata,
            policy: AiContentFilterPolicy,
        ): Boolean {
            if (policy.blockedArtistIds.isEmpty() && policy.blockedChannelKeys.isEmpty()) return false
            return metadata.artists.any { artist ->
                val cleanId = artist.id?.trim()?.takeIf { it.isNotEmpty() }
                (cleanId != null && cleanId in policy.blockedArtistIds) ||
                    (cleanId?.let(::normalizeChannelKey)?.let(policy.blockedChannelKeys::contains) == true) ||
                    (normalizeChannelKey(artist.name)?.let(policy.blockedChannelKeys::contains) == true)
            }
        }

        private fun matchesRegexHeuristic(metadata: MediaMetadata): Boolean =
            AI_GENERATED_PATTERN.containsMatchIn(metadata.title) ||
                (metadata.album?.title?.let(AI_GENERATED_PATTERN::containsMatchIn) == true) ||
                metadata.artists.any { artist -> AI_GENERATED_PATTERN.containsMatchIn(artist.name) }

        private fun matchesYtItem(
            item: YTItem,
            policy: AiContentFilterPolicy,
        ): Boolean {
            if (isYtItemManuallyMarked(item)) return true
            if (!policy.enabled) return false
            if (item.matchesPolicyBlocklist(policy)) return true
            return item.matchesRegexHeuristic()
        }

        private fun isYtItemManuallyMarked(item: YTItem): Boolean {
            val store = aiMarkedArtistsStore ?: return false
            return when (item) {
                is SongItem -> item.artists.any { store.isArtistMarked(it.id, it.name) }
                is AlbumItem -> item.artists.orEmpty().any { store.isArtistMarked(it.id, it.name) }
                is PlaylistItem -> item.author?.let { store.isArtistMarked(it.id, it.name) } == true
                is ArtistItem -> store.isArtistMarked(item.channelId ?: item.id, item.title)
            }
        }

        private fun YTItem.matchesPolicyBlocklist(policy: AiContentFilterPolicy): Boolean {
            if (policy.blockedArtistIds.isEmpty() && policy.blockedChannelKeys.isEmpty()) return false
            val idMatch = rawCreatorIds().any(policy.blockedArtistIds::contains)
            if (idMatch) return true
            return creatorKeys().any(policy.blockedChannelKeys::contains)
        }

        private fun YTItem.matchesRegexHeuristic(): Boolean =
            when (this) {
                is SongItem -> {
                    AI_GENERATED_PATTERN.containsMatchIn(title) ||
                        (album?.name?.let(AI_GENERATED_PATTERN::containsMatchIn) == true) ||
                        artists.any { AI_GENERATED_PATTERN.containsMatchIn(it.name) }
                }

                is AlbumItem -> {
                    AI_GENERATED_PATTERN.containsMatchIn(title) ||
                        artists.orEmpty().any { AI_GENERATED_PATTERN.containsMatchIn(it.name) }
                }

                is PlaylistItem -> {
                    AI_GENERATED_PATTERN.containsMatchIn(title) ||
                        (author?.name?.let(AI_GENERATED_PATTERN::containsMatchIn) == true)
                }

                is ArtistItem -> {
                    AI_GENERATED_PATTERN.containsMatchIn(title)
                }
            }

        private fun YTItem.rawCreatorIds(): Sequence<String> =
            when (this) {
                is SongItem -> artists.asSequence().mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }
                is AlbumItem -> artists.orEmpty().asSequence().mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }
                is PlaylistItem -> author?.id?.trim()?.takeIf(String::isNotEmpty)?.let { sequenceOf(it) } ?: emptySequence()
                is ArtistItem -> sequenceOf(id, channelId).filterNotNull().map(String::trim).filter(String::isNotEmpty)
            }

        private fun YTItem.creatorKeys(): Sequence<String> =
            when (this) {
                is SongItem -> {
                    artists.asSequence().flatMap { artist -> artist.keys() }
                }

                is AlbumItem -> {
                    artists.orEmpty().asSequence().flatMap { artist -> artist.keys() }
                }

                is PlaylistItem -> {
                    author?.keys().orEmpty()
                }

                is ArtistItem -> {
                    sequenceOf(title, id, channelId)
                        .filterNotNull()
                        .mapNotNull(::normalizeChannelKey)
                }
            }

        private fun Artist.keys(): Sequence<String> =
            sequenceOf(name, id)
                .filterNotNull()
                .mapNotNull(::normalizeChannelKey)

        companion object {
            val AI_GENERATED_PATTERN =
                Regex(
                    """\b(ai[\s-]?generated|made\s+with\s+ai|suno\s*ai|udio\s*ai|ai\s+music|ai\s+cover)\b""",
                    RegexOption.IGNORE_CASE,
                )
        }
    }
