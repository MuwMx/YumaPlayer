/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package re.muwmix.yuma.ui.component.lyrics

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.constants.AppLanguageKey
import re.muwmix.yuma.constants.SYSTEM_DEFAULT
import re.muwmix.yuma.ui.ParsedLyricsState
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.component.shareLyricsAsText
import re.muwmix.yuma.ui.player.player_0.effectivePlaybackSpeed
import re.muwmix.yuma.utils.rememberPreference

val LocalParsedLyrics = staticCompositionLocalOf<StateFlow<ParsedLyricsState>?> { null }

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
    val varispeedEffect by VarispeedEffectsState.state.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val styleState = rememberLyricsStyleState(
        textColorOverride = textColorOverride,
        lyricsLineBlurOverride = lyricsLineBlurOverride,
    )

    var showShareDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showShareImageDialog by remember { mutableStateOf(false) }

    val parsedLyricsFlow = LocalParsedLyrics.current
    val fallbackParsedLyrics = remember { MutableStateFlow(ParsedLyricsState()) }
    val parsedLyricsState by (parsedLyricsFlow ?: fallbackParsedLyrics).collectAsStateWithLifecycle()
    val currentTrackId = mediaMetadata?.id.orEmpty()
    val isMatchingTrack = parsedLyricsState.trackId == currentTrackId || parsedLyricsState.trackId.isEmpty()
    val lyrics = if (isMatchingTrack) parsedLyricsState.rawLyrics else null
    val showTranslations = styleState.showLyricsTranslation
    val lyricsSessionKey =
        remember(currentTrackId, lyrics) {
            currentTrackId to lyrics
        }

    val isSynced = isMatchingTrack && parsedLyricsState.isSynced
    val isTtmlFormat = isMatchingTrack && parsedLyricsState.isTtmlFormat
    val isParsing = !isMatchingTrack || parsedLyricsState.isParsing
    val lyricsEntries = if (isMatchingTrack) parsedLyricsState.entries else emptyList()
    val songwriters = if (isMatchingTrack) parsedLyricsState.writers else emptyList()

    var romanizedLines by remember(lyricsSessionKey) { mutableStateOf<Map<Int, List<String?>>>(emptyMap()) }

    LyricsRomanizationEffect(
        lyricsEntries = lyricsEntries,
        isTtmlFormat = isTtmlFormat,
        romanizationPreferences = styleState.romanizationPreferences,
        isReadyToParse = isReadyToParse,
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
            listState = listState,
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
            lyricsEntries,
            songwriters,
            styleState.romanizationPreferences,
            romanizedLines,
            targetLanguageTag,
        ) {
            lyricsEntries.toYumaLyricsDocument(
                romanizationPreferences = styleState.romanizationPreferences,
                romanizedLines = romanizedLines,
                songwriters = songwriters,
                targetLanguageTag = targetLanguageTag,
            )
        }

    val selectionState =
        rememberLyricsSelectionState(
            context = context,
            mediaMetadata = mediaMetadata,
            lyricsEntries = lyricsEntries,
            isSynced = isSynced,
            showTranslations = showTranslations,
            yumaDocument = yumaDocument,
            onShareLyrics = { data ->
                shareDialogData = data
                showShareDialog = true
            },
        )

    val yumaStyle =
        remember(
            styleState.lyricsTextSize,
            styleState.lyricsLineBlur,
            isReadyToParse,
            showTranslations,
            styleState.showLyricsRomanization,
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
                showRomanization = styleState.showLyricsRomanization && styleState.romanizationPreferences.isEnabled,
                textColor = styleState.textColor,
                fontFamily = styleState.lyricsFontFamily,
                lineSpacingMultiplier = styleState.lyricsLineSpacing,
            )
        }

    val yumaPositionState = rememberYumaLyricsPositionMs(
        currentPositionProvider = { sliderPositionProvider() ?: player.currentPosition },
        isPlaying = isPlaying && isReadyToParse && isLyricsVisible,
        isWordSynced = yumaDocument.isWordSynced,
        playbackSpeed = effectivePlaybackSpeed(playbackParameters.speed, varispeedEffect.speed),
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
        isParsing = isParsing,
        lyricsSessionKey = lyricsSessionKey,
        isSynced = isSynced,
        plainLyrics = selectionState.plainLyrics,
        listState = listState,
        selectedLineKeySet = selectionState.selectedLineKeySet,
        textColor = styleState.textColor,
        normalTextStyle = styleState.normalTextStyle,
        onPlainLineClicked = selectionState.onPlainLineClicked,
        onPlainLinePressed = selectionState.onPlainLinePressed,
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

    val menuState = LocalMenuState.current
    var wasMenuShownForSelection by remember { mutableStateOf(false) }
    val latestSelectionState by rememberUpdatedState(selectionState)

    val shouldShowSelectionSheet = selectionState.isSelectionModeActive && selectionState.selectionLines.isNotEmpty()
    LaunchedEffect(shouldShowSelectionSheet) {
        if (shouldShowSelectionSheet) {
            wasMenuShownForSelection = true
            menuState.show {
                val currentState = latestSelectionState
                LyricsSelectionSheetContent(
                    lines = currentState.selectionLines,
                    selectedLineKeys = currentState.selectedLineKeySet,
                    onToggleLine = currentState.toggleSelectedLine,
                    onDismissRequest = currentState.dismissSelection,
                    onShareSelected = currentState.shareSelectedLyrics,
                )
            }
        } else if (wasMenuShownForSelection) {
            wasMenuShownForSelection = false
            if (menuState.isVisible) {
                menuState.dismiss()
            }
        }
    }

    LaunchedEffect(menuState.isVisible) {
        if (!menuState.isVisible && wasMenuShownForSelection) {
            wasMenuShownForSelection = false
            if (selectionState.isSelectionModeActive) {
                selectionState.dismissSelection()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (wasMenuShownForSelection) {
                menuState.dismiss()
            }
        }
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
