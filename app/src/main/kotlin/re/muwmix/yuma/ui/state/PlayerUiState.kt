/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.state

import android.graphics.Color
import android.graphics.drawable.Drawable
import re.muwmix.yuma.lyrics.model.LyricsEntry
import re.muwmix.yuma.lyrics.language.LyricsRomanizationPreferences
import re.muwmix.yuma.audiodsp.TrackAnalysisResult
import re.muwmix.yuma.playback.TransitionMarker
import androidx.compose.runtime.Immutable
/**
 * Единый источник правды (State) для всего интерфейса Spot.
 * Описывает текущий визуальный снимок экрана в любую миллисекунду времени.
 */
@Immutable
data class PlayerUiState(
    // Метаданные текущего трека
    val title: String = "Yuma",
    val artist: String = "Playback...",
    val album: String? = null,
    val queueTitle: String? = null,
    val queueOriginRoute: String? = null,
    val coverUrl: String = "",
    val trackUrl: String = "",

    // Статусы плеера
    val isPlaying: Boolean = false,
    val isReady: Boolean = false,
    val isLiked: Boolean = false,
    val durationMs: Long = 0L,

    // Состояние лирики
    val lyricsList: List<LyricsEntry> = emptyList(),
    val lyricsRomanizationPrefs: LyricsRomanizationPreferences? = null,
    val currentLineIndex: Int = -1,
    val isSynced: Boolean = false,
    val isLyricsVisible: Boolean = false,
    val isQueueVisible: Boolean = false,
    val isRefreshingLyrics: Boolean = false,
    val isLoadingLyrics: Boolean = false,
    val lyricsError: String? = null,
    val lyricsProviderName: String? = null,
    val isLyricsUserSelected: Boolean = false,

    // Динамическая палитра цветов (Material You)
    val vibrantColor: Int = Color.WHITE,
    val darkMutedColor: Int = Color.parseColor("#282828"), // Цвет таблетки мини-плеера и шапки лирики
    val gradientColor: Int = Color.parseColor("#121212"),   // Верхний цвет градиента большого пульта

    val isBlurBackgroundEnabled: Boolean = false,
    val isAutoDownloadEnabled: Boolean = false,
    val isAutoMixEnabled: Boolean = false,
    val shouldShowWelcome: Boolean = false,
    val shuffleState: String = "off",
    val repeatState: String = "off",

    val sleepTimerRemainingSeconds: Int? = null,

    val placeholderResId: Int = re.muwmix.yuma.designsystem.R.drawable.yuma_chill,

    val isLoading: Boolean = false,
    val isConnectActive: Boolean = false,

    // Смещение таймингов и состояние меню лирики
    val lyricsSyncOffset: Int = 0,
    val lyricsEditText: String = "",
    val lyricsTranslateLanguage: String = "",
    val isAiTranslating: Boolean = false,
    val isStandardTranslating: Boolean = false,
    val aiTranslationError: String? = null,

    val isImmersiveEnabled: Boolean = false,
    val showCodecInfo: Boolean = false,
    val isAlbumCoverGlowEnabled: Boolean = false,
    val isLiveBackgroundEnabled: Boolean = false,
    val codecInfo: String = "",
    val coverDrawable: android.graphics.drawable.Drawable? = null,
    val isSheetCollapseRequested: Boolean = false,
    val trackAnalysis: TrackAnalysisResult? = null,
    val transitionMarker: TransitionMarker? = null,
    val isMixing: Boolean = false,
    val playbackError: androidx.media3.common.PlaybackException? = null,
    val isVideoMode: Boolean = false,
    val videoModeState: re.muwmix.yuma.playback.video.VideoModeState = re.muwmix.yuma.playback.video.VideoModeState.Idle,
)

