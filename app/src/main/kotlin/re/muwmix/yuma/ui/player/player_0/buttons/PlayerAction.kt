/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.buttons

sealed interface PlayerAction {
    // Воспроизведение
    object PlayPause : PlayerAction

    // Вперёд (закрывает и Next, и SkipNext)
    object Next : PlayerAction
    object SkipNext : PlayerAction

    // Назад (закрывает и Previous, и SkipPrevious)
    data class Previous(val forceSkip: Boolean = false) : PlayerAction
    object SkipPrevious : PlayerAction

    // Лайки
    object Like : PlayerAction
    object ToggleLike : PlayerAction

    // Лирика
    object Lyrics : PlayerAction
    object ToggleLyrics : PlayerAction
    object SearchLyrics : PlayerAction
    object ForceRefresh : PlayerAction
    object DeleteLyrics : PlayerAction
    object ToggleAutoDownload : PlayerAction
    data class ApplyLyrics(val songId: String, val lyrics: String) : PlayerAction

    // Таймер сна
    data class StartSleepTimer(val minutes: Int) : PlayerAction
    object StopSleepTimer : PlayerAction
    data class AdjustSleepTimer(val minutes: Int) : PlayerAction
    // Управление очередью и фичи
    object Shuffle : PlayerAction
    object Repeat : PlayerAction
    object Share : PlayerAction
    data object ToggleAutoMix : PlayerAction
    data object ClearQueue : PlayerAction
    data object ShuffleQueue : PlayerAction
    data class PlayQueueItem(val windowUid: Any) : PlayerAction
    data class RemoveQueueItem(val windowUid: Any) : PlayerAction
    data class MoveQueueItem(val fromUid: Any, val toUid: Any) : PlayerAction
    // Перемотка трека
    data class SeekTo(val positionMs: Long) : PlayerAction

    // Дополнительные функции лирики (смещение, редактирование, перевод)
    object PrepareLyricsEdit : PlayerAction
    data class SetLyricsSyncOffset(val offsetMs: Int) : PlayerAction
    data class UpdateLyricsEditText(val text: String) : PlayerAction
    data class UpdateTranslateLanguage(val langCode: String) : PlayerAction
    data class SaveLyrics(val text: String) : PlayerAction
    data class TranslateLyrics(val langCode: String, val useAi: Boolean) : PlayerAction

    // Навигация по метаданным и функции плеера
    object OpenAlbum : PlayerAction
    object OpenArtist : PlayerAction
    data class OpenQueueOrigin(val route: String) : PlayerAction
    object StartRadio : PlayerAction
    object AddToPlaylist : PlayerAction
    object TogglePin : PlayerAction

    // Дополнительные действия с треком
    object DownloadTrack : PlayerAction
    object ShowDetails : PlayerAction
    object OpenEqualizer : PlayerAction
    object OpenPlaybackSpeed : PlayerAction
    object ToggleCodecInfo : PlayerAction
    object ToggleAlbumCoverGlow : PlayerAction
    object ToggleLiveBackground : PlayerAction

    data class UpdateColors(val vibrant: Int, val darkMuted: Int, val gradient: Int) : PlayerAction

    data class SetVideoMode(val enabled: Boolean) : PlayerAction
    object ToggleVideoMode : PlayerAction

    object Dismiss : PlayerAction
}

enum class LyricsMenuScreen { MAIN, EDIT, TRANSLATE, SYNC_OFFSET, PROVIDERS}
