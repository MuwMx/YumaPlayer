/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package moe.rukamori.archivetune.ui.component.lyrics

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.AppLanguageKey
import moe.rukamori.archivetune.constants.SYSTEM_DEFAULT
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.db.entities.LyricsEntity
import moe.rukamori.archivetune.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import moe.rukamori.archivetune.lyrics.parsing.LrcParser.isLineSyncedLrc
import moe.rukamori.archivetune.lyrics.parsing.LrcParser.isTtml
import moe.rukamori.archivetune.lyrics.parsing.LrcParser.parseLyrics
import moe.rukamori.archivetune.lyrics.parsing.LrcParser.parseSongwriters
import moe.rukamori.archivetune.lyrics.parsing.LrcParser.parseTtml
import moe.rukamori.archivetune.lyrics.model.LyricsEntry
import moe.rukamori.archivetune.ui.component.shareLyricsAsText
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
fun LyricsEnhanced(
    sliderPositionProvider: () -> Long?,
    lyricsSyncOffset: Int,
    modifier: Modifier = Modifier,
    textColorOverride: Color? = null,
    lyricsLineBlurOverride: Boolean? = null,
    isReadyToParse: Boolean = true,
    isLyricsVisible: Boolean = true,
    lazyListState: LazyListState? = null,
    bottomOverlayPadding: Dp = 0.dp,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val player = playerConnection.player
    val context = LocalContext.current
    val animationsDisabled = LocalAnimationsDisabled.current

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val playbackParameters by playerConnection.playbackParameters.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val styleState = rememberLyricsStyleState(
        textColorOverride = textColorOverride,
        lyricsLineBlurOverride = lyricsLineBlurOverride,
    )

    var showShareDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showShareImageDialog by remember { mutableStateOf(false) }

    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val lyrics =
        remember(currentLyrics, mediaMetadata?.id) {
            currentLyrics
                ?.takeIf { lyricsEntity -> lyricsEntity.id == mediaMetadata?.id }
                ?.lyrics
        }
    val showTranslations =
        remember(currentLyrics?.source) {
            currentLyrics?.source == LyricsEntity.Source.AI_TRANSLATION.value
        }
    val lyricsSessionKey =
        remember(mediaMetadata?.id, lyrics) {
            mediaMetadata?.id.orEmpty() to lyrics
        }

    val isSynced = remember(lyrics) { lyrics != null && (isLineSyncedLrc(lyrics) || isTtml(lyrics)) }
    val isTtmlFormat = remember(lyrics) { lyrics != null && isTtml(lyrics) }

    val parsedLyrics by produceState(
        initialValue = emptyList<LyricsEntry>() to emptyList<String>(),
        key1 = lyrics,
    ) {
        val raw = lyrics
        if (raw == null || raw == LYRICS_NOT_FOUND) {
            value = emptyList<LyricsEntry>() to emptyList()
        } else {
            value =
                withContext(Dispatchers.Default) {
                    val entries = when {
                        isTtml(raw) -> parseTtml(raw)
                        isLineSyncedLrc(raw) -> parseLyrics(raw)
                        else -> raw.lines().filter { it.isNotBlank() }.map { LyricsEntry(time = -1L, text = it.trim()) }
                    }
                    val writers = parseSongwriters(raw)
                    entries to writers
                }
        }
    }
    val lyricsEntries = parsedLyrics.first
    val songwriters = parsedLyrics.second

    var syncedLyrics by remember(lyricsSessionKey) { mutableStateOf(SyncedLyrics(emptyList())) }
    var syncedLyricsRenderVersion by remember(lyricsSessionKey) { mutableIntStateOf(0) }
    var romanizedLines by remember(lyricsSessionKey) { mutableStateOf<Map<Int, List<String?>>>(emptyMap()) }

    LaunchedEffect(lyricsEntries, isTtmlFormat) {
        syncedLyrics = if (lyricsEntries.isEmpty()) {
            SyncedLyrics(emptyList())
        } else {
            withContext(Dispatchers.Default) { buildSyncedLyrics(lyricsEntries, isTtmlFormat, emptyMap()) }
        }
    }

    LyricsRomanizationEffect(
        lyricsEntries = lyricsEntries,
        isTtmlFormat = isTtmlFormat,
        romanizationPreferences = styleState.romanizationPreferences,
        isReadyToParse = isReadyToParse,
        onEnrichedLyrics = { enriched ->
            syncedLyrics = enriched
            syncedLyricsRenderVersion += 1
        },
        onRomanizationMap = { map ->
            romanizedLines = map
        },
    )

    val defaultListState = key(lyricsSessionKey) { rememberLazyListState() }
    val listState = lazyListState ?: defaultListState

    val timingState =
        rememberLyricsTimingState(
            player = player,
            lyricsSessionKey = lyricsSessionKey,
            syncedLyrics = syncedLyrics,
            isTtmlFormat = isTtmlFormat,
            animationsDisabled = animationsDisabled,
            playbackSpeed = playbackParameters.speed,
            isReadyToParse = isReadyToParse,
            isLyricsVisible = isLyricsVisible,
            sliderPositionProvider = sliderPositionProvider,
            lyricsSyncOffset = lyricsSyncOffset,
            listState = listState,
            isSelectionModeActive = false,
        )

    val (appLanguage) = rememberPreference(AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    val targetLanguageTag =
        remember(context, appLanguage) {
            appLanguage
                .takeIf { it != SYSTEM_DEFAULT && it.isNotBlank() }
                ?: context.resources.configuration.locales
                    .takeUnless { it.isEmpty }
                    ?.get(0)
                    ?.toLanguageTag()
        }

    val yumaDocument =
        remember(
            styleState.useNativeLyricsRenderer,
            lyricsEntries,
            songwriters,
            styleState.romanizationPreferences,
            romanizedLines,
            targetLanguageTag,
        ) {
            if (styleState.useNativeLyricsRenderer) {
                lyricsEntries.toYumaLyricsDocument(
                    romanizationPreferences = styleState.romanizationPreferences,
                    romanizedLines = romanizedLines,
                    songwriters = songwriters,
                    targetLanguageTag = targetLanguageTag,
                )
            } else {
                YumaLyricsDocument(emptyList())
            }
        }

    val selectionState =
        rememberLyricsSelectionState(
            context = context,
            mediaMetadata = mediaMetadata,
            lyricsEntries = lyricsEntries,
            isSynced = isSynced,
            syncedLyrics = syncedLyrics,
            showTranslations = showTranslations,
            lyricsClick = styleState.lyricsClick,
            useNativeLyricsRenderer = styleState.useNativeLyricsRenderer,
            yumaDocument = yumaDocument,
            onSeekTo = timingState.seekTo,
            onShareLyrics = { data ->
                shareDialogData = data
                showShareDialog = true
            },
        )

    LyricsFocusAutoScrollEffect(
        listState = listState,
        syncedLyrics = syncedLyrics,
        lyricsSessionKey = lyricsSessionKey,
        isSynced = isSynced && !styleState.useNativeLyricsRenderer,
        isTtmlFormat = isTtmlFormat,
        isReadyToParse = isReadyToParse,
        isLyricsVisible = isLyricsVisible,
        isManualScrolling = timingState.isManualScrolling,
        isSelectionModeActive = selectionState.isSelectionModeActive,
        lineFocusPosition = timingState.lineFocusPosition,
    )

    val yumaStyle =
        remember(
            styleState.lyricsTextSize,
            styleState.lyricsLineBlur,
            isReadyToParse,
            showTranslations,
            styleState.romanizationPreferences.isEnabled,
            styleState.textColor,
            styleState.lyricsFontFamily,
            styleState.lyricsLineSpacing,
            isTtmlFormat,
        ) {
            YumaLyricsStyle(
                textScale = (styleState.lyricsTextSize / 26f).coerceIn(0.6f, 1.5f),
                alignment = if (isTtmlFormat) YumaLyricsAlignment.AutoByAgent else YumaLyricsAlignment.Start,
                blurEnabled = styleState.lyricsLineBlur && isReadyToParse,
                showTranslation = showTranslations,
                showRomanization = styleState.romanizationPreferences.isEnabled,
                textColor = styleState.textColor,
                fontFamily = styleState.lyricsFontFamily,
                lineSpacingMultiplier = styleState.lyricsLineSpacing,
            )
        }

    val yumaPositionState = rememberYumaLyricsPositionMs(
        currentPositionProvider = { sliderPositionProvider() ?: player.currentPosition },
        isPlaying = styleState.useNativeLyricsRenderer && isPlaying && isReadyToParse && isLyricsVisible,
        isWordSynced = yumaDocument.isWordSynced,
        playbackSpeed = playbackParameters.speed,
        syncOffsetMs = lyricsSyncOffset,
        sessionKey = lyricsSessionKey,
        animationsDisabled = animationsDisabled,
        timingTokens = yumaStyle.tokens.timing,
    )

    val activity = context as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LyricsDisplayView(
        lyrics = lyrics,
        isSynced = isSynced,
        syncedLyrics = syncedLyrics,
        plainLyrics = selectionState.plainLyrics,
        listState = listState,
        selectedLineKeySet = selectionState.selectedLineKeySet,
        textColor = styleState.textColor,
        normalTextStyle = styleState.normalTextStyle,
        accompanimentTextStyle = styleState.accompanimentTextStyle,
        phoneticTextStyle = styleState.phoneticTextStyle,
        lyricsLineBlur = styleState.lyricsLineBlur,
        isReadyToParse = isReadyToParse,
        showTranslations = showTranslations,
        romanizationPreferences = styleState.romanizationPreferences,
        lyricsSessionKey = lyricsSessionKey,
        syncedLyricsRenderVersion = syncedLyricsRenderVersion,
        lyricsTextSize = styleState.lyricsTextSize,
        lyricsLineSpacing = styleState.lyricsLineSpacing,
        timingState = timingState,
        onPlainLineClicked = selectionState.onPlainLineClicked,
        onPlainLinePressed = selectionState.onPlainLinePressed,
        onKaraokeLineClicked = selectionState.onKaraokeLineClicked,
        onKaraokeLinePressed = selectionState.onKaraokeLinePressed,
        useNativeLyricsRenderer = styleState.useNativeLyricsRenderer,
        yumaDocument = yumaDocument,
        yumaPositionMsProvider = { yumaPositionState.value },
        yumaStyle = yumaStyle,
        autoScrollEnabled = styleState.lyricsScroll,
        onYumaSeek = { positionMs ->
            if (styleState.lyricsClick) {
                timingState.seekTo(positionMs)
            }
        },
        onYumaLineLongPress = selectionState.onYumaLinePressed,
        bottomOverlayPadding = bottomOverlayPadding,
        modifier = modifier,
    )

    if (selectionState.isSelectionModeActive && selectionState.selectionLines.isNotEmpty()) {
        LyricsSelectionBottomSheet(
            lines = selectionState.selectionLines,
            selectedLineKeys = selectionState.selectedLineKeySet,
            onToggleLine = selectionState.toggleSelectedLine,
            onDismissRequest = selectionState.dismissSelection,
            onShareSelected = selectionState.shareSelectedLyrics,
        )
    }

    LyricsShareChoiceDialog(
        showShareDialog = showShareDialog,
        onDismissShareDialog = { showShareDialog = false },
        showShareImageDialog = showShareImageDialog,
        onDismissShareImageDialog = { showShareImageDialog = false },
        shareDialogData = shareDialogData,
        mediaMetadata = mediaMetadata,
        onShareText = { payload ->
            shareLyricsAsText(
                context = context,
                payload = payload,
                songId = mediaMetadata?.id,
            )
        },
        onOpenShareImage = { data ->
            shareDialogData = data
            showShareImageDialog = true
        },
    )
}
