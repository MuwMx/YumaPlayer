/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import re.muwmix.yuma.data.repository.SettingsRepository
import re.muwmix.yuma.di.DefaultDispatcher
import re.muwmix.yuma.di.IoDispatcher
import re.muwmix.yuma.deeplink.ResolveAlbumBrowseIdUseCase
import re.muwmix.yuma.deeplink.ResolveQueueMediaItemUseCase
import re.muwmix.yuma.deeplink.ResolveWatchPlaylistEndpointUseCase
import re.muwmix.yuma.lyrics.model.LyricsEntry
import re.muwmix.yuma.lyrics.LyricsHelper
import re.muwmix.yuma.lyrics.language.LyricsTranslationUseCase
import re.muwmix.yuma.lyrics.language.LyricsTranslationUseCaseImpl
import re.muwmix.yuma.models.ParsedIntentAction
import re.muwmix.yuma.repository.LyricsRepository
import re.muwmix.yuma.search.AddSearchHistoryUseCase
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.video.TrackVideoKey
import re.muwmix.yuma.ui.state.PlayerEvent
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.*
import re.muwmix.yuma.db.entities.LyricsEntity
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.spotify.SpotifyPageTargets
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.isLocalMediaId
import java.util.Locale



/**
 * Единый источник правды и бизнес-логики для плеера Yuma.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val application: Application? = null,
    private val connectionHolder: re.muwmix.yuma.playback.host.PlayerConnectionHolder,
    private val settingsRepository: SettingsRepository,
    private val lyricsHelper: LyricsHelper,
    addSearchHistoryUseCase: AddSearchHistoryUseCase? = null,
    resolveAlbumBrowseIdUseCase: ResolveAlbumBrowseIdUseCase? = null,
    resolveQueueMediaItemUseCase: ResolveQueueMediaItemUseCase? = null,
    resolveWatchPlaylistEndpointUseCase: ResolveWatchPlaylistEndpointUseCase? = null,
    lyricsRepository: LyricsRepository? = null,
    lyricsTranslationUseCase: LyricsTranslationUseCase? = null,
    @IoDispatcher ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val playerConnection get() = connectionHolder.connection.value
    private val audioPlayer get() = playerConnection?.player

    private val effectiveLyricsRepository: LyricsRepository = lyricsRepository ?: object : LyricsRepository {
        override suspend fun getLyricsById(id: String): LyricsEntity? =
            playerConnection?.database?.getLyricsById(id)

        override suspend fun replaceLyrics(id: String, lyrics: String, source: String) {
            playerConnection?.database?.query {
                replaceLyrics(id, lyrics, source)
            }
        }
    }

    private val effectiveLyricsTranslationUseCase: LyricsTranslationUseCase = lyricsTranslationUseCase
        ?: (application?.let { LyricsTranslationUseCaseImpl(it) } ?: object : LyricsTranslationUseCase {
            override suspend fun translateAi(lyrics: String, targetLanguage: String): String = lyrics
            override suspend fun onAiTranslationFailed() {}
            override suspend fun translateStandard(lyrics: String, targetLanguage: String, trackId: String?): String = lyrics
        })

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val trackVideoKey: StateFlow<TrackVideoKey> = uiState
        .map { state ->
            TrackVideoKey(
                trackUrl = state.trackUrl,
                title = state.title,
                artist = state.artist,
                durationMs = state.durationMs,
            )
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = uiState.value.let { state ->
                TrackVideoKey(
                    trackUrl = state.trackUrl,
                    title = state.title,
                    artist = state.artist,
                    durationMs = state.durationMs,
                )
            },
        )

    val appearanceStateHolder = AppearanceStateHolder(
        coroutineScope = viewModelScope,
        settingsRepository = settingsRepository,
        uiStateProvider = { _uiState.value },
        updateUiState = { transform -> _uiState.update(transform) },
    )

    val queueStateHolder = QueueStateHolder(
        coroutineScope = viewModelScope,
        connectionFlow = connectionHolder.connection,
        playerConnectionProvider = { playerConnection },
        audioPlayerProvider = { audioPlayer },
        updateUiState = { transform -> _uiState.update(transform) },
    )
    val queueState: StateFlow<QueueUiState> = queueStateHolder.queueState

    val deepLinkHandler = DeepLinkHandler(
        coroutineScope = viewModelScope,
        playerConnectionProvider = { playerConnection },
        requestSheetCollapse = { requestSheetCollapse() },
        sendEvent = { event -> _event.send(event) },
        resolveAlbumBrowseIdUseCase = resolveAlbumBrowseIdUseCase,
        resolveQueueMediaItemUseCase = resolveQueueMediaItemUseCase,
        resolveWatchPlaylistEndpointUseCase = resolveWatchPlaylistEndpointUseCase,
    )

    val searchHistoryWriter = SearchHistoryWriter(
        coroutineScope = viewModelScope,
        addSearchHistoryUseCase = addSearchHistoryUseCase,
    )

    private val _playbackProgress = MutableStateFlow(0L)
    val playbackProgress: StateFlow<Long> = _playbackProgress.asStateFlow()

    val progressMsProvider: () -> Long = { _playbackProgress.value }

    val lyricsDelegate = LyricsDelegate(
        coroutineScope = viewModelScope,
        lyricsHelper = lyricsHelper,
        lyricsRepository = effectiveLyricsRepository,
        lyricsTranslationUseCase = effectiveLyricsTranslationUseCase,
        playerConnectionProvider = { playerConnection },
        audioPlayerProvider = { audioPlayer },
        uiState = _uiState.asStateFlow(),
        updateUiState = { transform -> _uiState.update(transform) },
        playbackProgressProvider = { _playbackProgress.value },
        ioDispatcher = ioDispatcher,
        defaultDispatcher = defaultDispatcher,
    )

    val parsedLyrics: StateFlow<ParsedLyricsState> = lyricsDelegate.parsedLyrics

    val progressTicker = ProgressTicker(
        coroutineScope = viewModelScope,
        audioPlayerProvider = { audioPlayer },
        updatePlaybackProgress = { progressMs -> _playbackProgress.value = progressMs },
        updateDuration = { durationMs ->
            _uiState.update { current ->
                if (current.durationMs <= 0L || current.durationMs != durationMs) {
                    current.copy(durationMs = durationMs)
                } else {
                    current
                }
            }
        },
        onLyricsProgressUpdate = { progressMs -> lyricsDelegate.updateLyricsProgress(progressMs) },
    )

    var isUserSeeking: Boolean
        get() = progressTicker.isUserSeeking
        set(value) {
            progressTicker.isUserSeeking = value
        }

    val playbackStateHolder = PlaybackStateHolder(
        coroutineScope = viewModelScope,
        connectionFlow = connectionHolder.connection,
        playerConnectionProvider = { playerConnection },
        audioPlayerProvider = { audioPlayer },
        uiStateProvider = { _uiState.value },
        updateUiState = { transform -> _uiState.update(transform) },
        onResetLyrics = { lyricsDelegate.resetLyrics() },
        onManageTicker = { playing -> manageTicker(playing) },
    )

    private val _event = Channel<PlayerEvent>(Channel.BUFFERED)
    val event: Flow<PlayerEvent> = _event.receiveAsFlow()

    private var lastAutoTranslatedSongId: String? = null

    init {
        // Подписка на лирику из базы данных через холдер плеера
        viewModelScope.launch {
            connectionHolder.connection
                .filterNotNull()
                .flatMapLatest { connection -> connection.currentLyrics }
                .collect { cached ->
                    lyricsDelegate.onCurrentLyricsUpdated(
                        cached = cached,
                        audioPlayer = audioPlayer,
                        playbackProgressMs = _playbackProgress.value,
                        expectedMediaId = _uiState.value.trackUrl,
                        generation = lyricsDelegate.currentGeneration,
                    )
                    maybeAutoTranslateLyrics(cached)
                }
        }

        viewModelScope.launch {
            _playbackProgress.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collect { hasCollectors ->
                    progressTicker.setCollectorsActive(hasCollectors)
                }
        }

        viewModelScope.launch {
            settingsRepository.lyricsRomanizationPrefsFlow.collect { prefs ->
                _uiState.update { it.copy(lyricsRomanizationPrefs = prefs) }
                if (_uiState.value.lyricsList.isNotEmpty()) {
                    startRomanizationJob(_uiState.value.lyricsList)
                }
            }
        }
    }

    // ==========================================
    // Единая точка входа для UI-действий шторки
    // ==========================================
    fun handleAction(action: PlayerAction) {
        when (action) {
            is PlayerAction.PlayPause -> playbackStateHolder.togglePlayPause()
            is PlayerAction.Next, is PlayerAction.SkipNext -> playbackStateHolder.playNext()
            is PlayerAction.Previous -> if (action.forceSkip) playbackStateHolder.forceSkipPrevious() else playbackStateHolder.playPrevious()
            is PlayerAction.SkipPrevious -> playbackStateHolder.forceSkipPrevious()
            is PlayerAction.PlayQueueItem -> queueStateHolder.playQueueItem(action.windowUid)
            is PlayerAction.RemoveQueueItem -> queueStateHolder.removeQueueItem(action.windowUid)
            is PlayerAction.MoveQueueItem -> queueStateHolder.moveQueueItem(action.fromUid, action.toUid)
            is PlayerAction.ClearQueue -> queueStateHolder.clearQueue()
            is PlayerAction.ShuffleQueue -> playbackStateHolder.toggleShuffle()
            is PlayerAction.ToggleAutoMix -> {
                val enabled = !_uiState.value.isAutoMixEnabled
                _uiState.update { it.copy(isAutoMixEnabled = enabled) }
                if (enabled) {
                    playerConnection?.service?.onInfiniteQueueEnabled()
                } else {
                    playerConnection?.service?.onInfiniteQueueDisabled()
                }
            }
            is PlayerAction.Like, is PlayerAction.ToggleLike -> playbackStateHolder.toggleLike()
            is PlayerAction.Shuffle -> playbackStateHolder.toggleShuffle()
            is PlayerAction.Repeat -> playbackStateHolder.toggleRepeat()
            is PlayerAction.ToggleAutoDownload -> appearanceStateHolder.toggleAutoDownload()
            is PlayerAction.SearchLyrics -> refreshLyrics()
            is PlayerAction.ApplyLyrics -> applyLyrics(action.songId, action.lyrics)
            is PlayerAction.Lyrics -> setLyricsVisible(true)
            is PlayerAction.StartSleepTimer -> playbackStateHolder.startSleepTimer(action.minutes)
            is PlayerAction.StopSleepTimer -> playbackStateHolder.stopSleepTimer()
            is PlayerAction.AdjustSleepTimer -> playbackStateHolder.adjustSleepTimer(action.minutes)
            is PlayerAction.ForceRefresh -> refreshLyrics()
            is PlayerAction.Share -> shareTrack()
            is PlayerAction.SetLyricsSyncOffset -> {
                _uiState.update { it.copy(lyricsSyncOffset = action.offsetMs) }
                audioPlayer?.currentPosition?.let { updateLyricsProgress(it) }
            }
            is PlayerAction.UpdateLyricsEditText -> {
                _uiState.update { it.copy(lyricsEditText = action.text) }
            }
            is PlayerAction.UpdateTranslateLanguage -> {
                _uiState.update { it.copy(lyricsTranslateLanguage = action.langCode) }
            }
            is PlayerAction.PrepareLyricsEdit -> {
                prepareLyricsEditText()
            }
            is PlayerAction.SaveLyrics -> {
                saveLyrics(action.text)
            }
            is PlayerAction.StartRadio -> playerConnection?.startRadioSeamlessly()
            is PlayerAction.ToggleCodecInfo -> appearanceStateHolder.toggleCodecInfo()
            is PlayerAction.ToggleAlbumCoverGlow -> appearanceStateHolder.toggleAlbumCoverGlow()
            is PlayerAction.ToggleLiveBackground -> appearanceStateHolder.toggleLiveBackground()
            is PlayerAction.UpdateColors -> {
                appearanceStateHolder.updateColors(action.vibrant, action.darkMuted, action.gradient)
            }
            is PlayerAction.Dismiss -> {
                _uiState.update { it.copy(trackUrl = "", title = "", artist = "", coverUrl = "", isPlaying = false) }
                audioPlayer?.stop()
                audioPlayer?.clearMediaItems()
            }
            is PlayerAction.TranslateLyrics -> translateLyrics(action.langCode, action.useAi)
            is PlayerAction.DeleteLyrics -> deleteLyricsCache()
            is PlayerAction.OpenAlbum -> {
                val metadata = playerConnection?.mediaMetadata?.value
                val album = metadata?.album
                val albumId = album?.id
                if (albumId != null) {
                    viewModelScope.launch {
                        if (SpotifyPageTargets.isYouTubeAlbumId(albumId)) {
                            requestSheetCollapse()
                            _event.send(PlayerEvent.Navigate("album/$albumId"))
                        } else {
                            val db = playerConnection?.database
                            val target =
                                if (db != null) {
                                    SpotifyPageTargets.albumId(
                                        songId = metadata.id,
                                        albumId = albumId,
                                        albumTitle = album.title,
                                        artistName = metadata.artists.firstOrNull()?.name,
                                        database = db,
                                    )
                                } else {
                                    null
                                }
                            if (target != null) {
                                requestSheetCollapse()
                                _event.send(PlayerEvent.Navigate("album/$target"))
                            } else {
                                _event.send(PlayerEvent.ShowToast(R.string.page_not_found_on_youtube))
                            }
                        }
                    }
                }
            }
            is PlayerAction.OpenArtist -> {
                val metadata = playerConnection?.mediaMetadata?.value
                val artist = metadata?.artists?.firstOrNull()
                val artistId = artist?.id
                if (artistId != null) {
                    viewModelScope.launch {
                        if (SpotifyPageTargets.isYouTubeArtistId(artistId)) {
                            requestSheetCollapse()
                            _event.send(PlayerEvent.Navigate("artist/$artistId"))
                        } else {
                            val db = playerConnection?.database
                            val target =
                                if (db != null) {
                                    SpotifyPageTargets.artistId(
                                        songId = metadata.id,
                                        artistId = artistId,
                                        artistName = artist.name,
                                        database = db,
                                    )
                                } else {
                                    null
                                }
                            if (target != null) {
                                requestSheetCollapse()
                                _event.send(PlayerEvent.Navigate("artist/$target"))
                            } else {
                                _event.send(PlayerEvent.ShowToast(R.string.page_not_found_on_youtube))
                            }
                        }
                    }
                }
            }
            else -> { /* Обработка в UI или узкоспециализированных холдерах */ }
        }
    }

    fun requestSheetCollapse() {
        _uiState.update { it.copy(isSheetCollapseRequested = true) }
        viewModelScope.launch {
            delay(150)
            _uiState.update { it.copy(isSheetCollapseRequested = false) }
        }
    }


    fun adjustSleepTimer(minutes: Int) {
        playbackStateHolder.adjustSleepTimer(minutes)
    }

    fun onConnectStatusChanged(isActive: Boolean) {
        _uiState.update { it.copy(isConnectActive = isActive) }
    }

    fun onControlStatesChanged(shuffle: String, repeat: String) {
        _uiState.update {
            it.copy(shuffleState = shuffle, repeatState = repeat)
        }
    }

    fun startSleepTimer(minutes: Int) {
        playbackStateHolder.startSleepTimer(minutes)
    }

    fun stopSleepTimer() {
        playbackStateHolder.stopSleepTimer()
    }


    fun dismissWelcome() {
        appearanceStateHolder.dismissWelcome()
    }

    fun setAutoDownloadEnabled(enabled: Boolean) {
        appearanceStateHolder.setAutoDownloadEnabled(enabled)
    }

    fun setBlurBackgroundEnabled(enabled: Boolean) {
        appearanceStateHolder.setBlurBackgroundEnabled(enabled)
    }

    fun setImmersiveEnabled(enabled: Boolean) {
        appearanceStateHolder.setImmersiveEnabled(enabled)
    }

    fun onTrackChanged(
        title: String,
        artist: String,
        coverUrl: String,
        isPlaying: Boolean,
        isLiked: Boolean,
        trackUrl: String
    ) {
        val current = _uiState.value
        val cleanCoverUrl = coverUrl.trim()

        if (current.trackUrl == trackUrl && trackUrl.isNotEmpty()) {
            val resolvedCoverUrl = cleanCoverUrl.takeIf(String::isNotBlank) ?: current.coverUrl
            _uiState.update {
                it.copy(isPlaying = isPlaying, isLiked = isLiked, title = title, artist = artist, coverUrl = resolvedCoverUrl)
            }
            if (current.isPlaying != isPlaying) {
                manageTicker(isPlaying)
            }
            return
        }

        lyricsDelegate.cancelJobs()
        lyricsDelegate.onTrackChanged(trackUrl)

        _uiState.update {
            it.copy(
                title = title,
                artist = artist,
                trackUrl = trackUrl,
                isPlaying = isPlaying,
                isLiked = isLiked,
                lyricsList = emptyList(),
                lyricsError = null,
                currentLineIndex = -1,
                isLoadingLyrics = false,
                coverUrl = cleanCoverUrl,
            )
        }

        manageTicker(isPlaying)

        if (cleanCoverUrl.isEmpty()) {
            appearanceStateHolder.resetColors()
        }

        if (_uiState.value.isLyricsVisible && _uiState.value.isAutoDownloadEnabled) {
            fetchLyrics()
        }
    }

    fun addSearchHistory(query: String) {
        searchHistoryWriter.addSearchHistory(query)
    }

    fun onPlaybackProgress(currentTimeSec: Int, durationSec: Int) {
        progressTicker.onPlaybackProgress(currentTimeSec, durationSec)
    }

    fun onSeekStarted() {
        progressTicker.onSeekStarted()
    }

    fun onSeekFinished() {
        progressTicker.onSeekFinished()
    }

    fun handleDeepLinkAction(action: ParsedIntentAction) {
        deepLinkHandler.handleDeepLinkAction(action)
    }

    fun deleteLyricsCache() {
        lyricsDelegate.deleteLyricsCache()
    }

    fun manageTicker(isPlaying: Boolean) {
        progressTicker.manageTicker(isPlaying)
    }

    fun findCurrentLineIndex(lyricsList: List<LyricsEntry>, progressMs: Long, syncOffset: Int): Int {
        return lyricsDelegate.findCurrentLineIndex(lyricsList, progressMs, syncOffset)
    }

    fun updateLyricsProgress(progressMs: Long) {
        lyricsDelegate.updateLyricsProgress(progressMs)
    }

    fun prepareLyricsEditText() {
        lyricsDelegate.prepareLyricsEditText()
    }

    fun saveLyrics(text: String) {
        lyricsDelegate.saveLyrics(text)
    }

    fun applyLyrics(songId: String, lyrics: String) {
        if (songId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            effectiveLyricsRepository.replaceLyrics(
                id = songId,
                lyrics = lyrics,
                source = LyricsEntity.Source.USER_SELECTION.value,
            )
        }
    }

    fun translateLyrics(langCode: String, useAi: Boolean) {
        lyricsDelegate.translateLyrics(langCode, useAi)
    }

    private suspend fun maybeAutoTranslateLyrics(cached: LyricsEntity?) {
        val app = application ?: return
        val mediaId = _uiState.value.trackUrl
        if (mediaId.isBlank() || lastAutoTranslatedSongId == mediaId) return
        val prefs = app.dataStore.data.first()
        if (prefs[AutoTranslateLyricsKey] != true) return
        val state = _uiState.value
        if (state.trackUrl != mediaId) return
        if (state.lyricsList.isEmpty()) return
        if (state.isAiTranslating || state.isStandardTranslating) return
        if (cached?.source == LyricsEntity.Source.AI_TRANSLATION.value) return

        val provider = prefs[AiProviderKey].toEnum(AiProvider.NONE)
        val useAi = provider != AiProvider.NONE &&
            prefs[AiApiKeyKey].orEmpty().isNotBlank() &&
            (provider != AiProvider.CUSTOM || prefs[AiCustomEndpointKey].orEmpty().isNotBlank()) &&
            prefs[AiApiValidationStatusKey].toEnum(AiApiValidationStatus.UNKNOWN) != AiApiValidationStatus.FAILED

        val targetLang = state.lyricsTranslateLanguage
            .ifBlank { Locale.getDefault().language.uppercase(Locale.US) }

        lastAutoTranslatedSongId = mediaId
        translateLyrics(targetLang, useAi)
    }

    fun fetchLyrics(force: Boolean = false) {
        lyricsDelegate.fetchLyrics(force)
    }

    fun parseLyrics(rawLyrics: String, durationMs: Long): List<LyricsEntry> {
        return lyricsDelegate.parseLyrics(rawLyrics, durationMs)
    }

    fun setLyricsVisible(isVisible: Boolean) {
        lyricsDelegate.setLyricsVisible(isVisible)
    }

    fun setQueueVisible(visible: Boolean) {
        _uiState.update { it.copy(isQueueVisible = visible) }
    }

    fun refreshLyrics() {
        lyricsDelegate.refreshLyrics()
    }

    fun togglePlayPause() {
        playbackStateHolder.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        audioPlayer?.seekTo(positionMs)
        progressTicker.onSeekFinished()
        _playbackProgress.value = positionMs
    }

    fun playNext() {
        playbackStateHolder.playNext()
    }

    fun playPrevious() {
        playbackStateHolder.playPrevious()
    }

    fun toggleShuffle() {
        playbackStateHolder.toggleShuffle()
    }

    fun toggleRepeat() {
        playbackStateHolder.toggleRepeat()
    }

    fun toggleLike() {
        playbackStateHolder.toggleLike()
    }

    private fun shareTrack() {
        val trackId = _uiState.value.trackUrl
        if (trackId.isEmpty()) return

        val shareUrl = "https://music.youtube.com/watch?v=$trackId"
        viewModelScope.launch {
            _event.send(PlayerEvent.ShareTrack(shareUrl))
        }
    }

    fun startRomanizationJob(entries: List<LyricsEntry>, generation: Long = lyricsDelegate.currentGeneration) {
        lyricsDelegate.startRomanizationJob(entries, generation)
    }
}
