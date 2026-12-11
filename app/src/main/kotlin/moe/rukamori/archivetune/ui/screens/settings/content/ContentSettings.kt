/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.aicontentfilter.MarkedAiArtist
import moe.rukamori.archivetune.constants.*
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.ui.component.EditTextPreference
import moe.rukamori.archivetune.ui.component.ListPreference
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.screens.settings.components.segmentedSettingsItemShape
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.utils.setAppLocale
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ContentSettings(
    navController: NavController,
    viewModel: ContentSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val aiFilterState by viewModel.aiFilterState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.refreshEvents.collect { success ->
            val msgRes = if (success) R.string.ai_content_filter_updated else R.string.ai_content_filter_update_failed
            Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
        }
    }

    ContentSettingsContent(
        navController = navController,
        aiFilterState = aiFilterState,
        onAiFilterEnabledChange = viewModel::setAiFilterEnabled,
        onAiFilterIncludeModerateChange = viewModel::setAiFilterIncludeModerate,
        onRefreshAiFilter = viewModel::refreshAiFilterList,
        onUnmarkAiArtist = viewModel::unmarkAiArtist,
    )
}

@Composable
private fun ContentSettingsContent(
    navController: NavController,
    aiFilterState: AiFilterUiState,
    onAiFilterEnabledChange: (Boolean) -> Unit,
    onAiFilterIncludeModerateChange: (Boolean) -> Unit,
    onRefreshAiFilter: () -> Unit,
    onUnmarkAiArtist: (String) -> Unit,
) {
    val context = LocalContext.current
    var showMarkedArtistsSheet by remember { mutableStateOf(false) }

    // Used only before Android 13
    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)

    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (playlistSuggestionSource, onPlaylistSuggestionSourceChange) =
        rememberEnumPreference(
            key = PlaylistSuggestionSourceKey,
            defaultValue = PlaylistSuggestionSource.BOTH,
        )
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (hideVideo, onHideVideoChange) = rememberPreference(key = HideVideoKey, defaultValue = false)
    val (lengthTop, onLengthTopChange) = rememberPreference(key = TopSize, defaultValue = "50")
    val (quickPicks, onQuickPicksChange) = rememberEnumPreference(key = QuickPicksKey, defaultValue = QuickPicks.QUICK_PICKS)

    if (showMarkedArtistsSheet) {
        MarkedAiArtistsSheet(
            markedArtists = aiFilterState.markedArtists,
            onUnmarkArtist = onUnmarkAiArtist,
            onDismiss = { showMarkedArtistsSheet = false },
        )
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.content)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
    ) {
                PreferenceGroup(title = stringResource(R.string.general)) {
            item {
                ListPreference(
                    title = { Text(stringResource(R.string.content_language)) },
                    icon = { Icon(painterResource(R.drawable.language), null) },
                    selectedValue = contentLanguage,
                    values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
                    valueText = {
                        LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
                    },
                    onValueSelected = { newValue ->
                        val locale = Locale.getDefault()
                        val languageTag = locale.toLanguageTag().replace("-Hant", "")

                        YouTube.locale =
                            YouTube.locale.copy(
                                hl =
                                    newValue.takeIf { it != SYSTEM_DEFAULT }
                                        ?: locale.language.takeIf { it in LanguageCodeToName }
                                        ?: languageTag.takeIf { it in LanguageCodeToName }
                                        ?: "en",
                            )

                        onContentLanguageChange(newValue)
                    },
                )
            }

            item {
                ListPreference(
                    title = { Text(stringResource(R.string.content_country)) },
                    icon = { Icon(painterResource(R.drawable.location_on), null) },
                    selectedValue = contentCountry,
                    values = listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList(),
                    valueText = {
                        CountryCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
                    },
                    onValueSelected = { newValue ->
                        val locale = Locale.getDefault()

                        YouTube.locale =
                            YouTube.locale.copy(
                                gl =
                                    newValue.takeIf { it != SYSTEM_DEFAULT }
                                        ?: locale.country.takeIf { it in CountryCodeToName }
                                        ?: "US",
                            )

                        onContentCountryChange(newValue)
                    },
                )
            }

            item {
                ListPreference(
                    title = { Text(stringResource(R.string.you_might_like_source)) },
                    icon = { Icon(painterResource(R.drawable.playlist_play), null) },
                    selectedValue = playlistSuggestionSource,
                    values =
                        listOf(
                            PlaylistSuggestionSource.PLAYLIST_TITLE,
                            PlaylistSuggestionSource.PLAYLIST_CONTENT,
                            PlaylistSuggestionSource.BOTH,
                        ),
                    valueText = {
                        when (it) {
                            PlaylistSuggestionSource.PLAYLIST_TITLE -> stringResource(R.string.playlist_suggestion_source_title)
                            PlaylistSuggestionSource.PLAYLIST_CONTENT -> stringResource(R.string.playlist_suggestion_source_content)
                            PlaylistSuggestionSource.BOTH -> stringResource(R.string.playlist_suggestion_source_both)
                        }
                    },
                    onValueSelected = onPlaylistSuggestionSourceChange,
                )
            }

            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.hide_explicit)) },
                    icon = { Icon(painterResource(R.drawable.explicit), null) },
                    checked = hideExplicit,
                    onCheckedChange = onHideExplicitChange,
                )
            }

            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.hide_video)) },
                    icon = { Icon(painterResource(R.drawable.slow_motion_video), null) },
                    checked = hideVideo,
                    onCheckedChange = onHideVideoChange,
                )
            }
        }

        PreferenceGroup(title = stringResource(R.string.ai_content_filter)) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.ai_content_filter_hide)) },
                    description = stringResource(R.string.ai_content_filter_hide_summary),
                    icon = { Icon(painterResource(R.drawable.auto_awesome), null) },
                    checked = aiFilterState.settings.enabled,
                    onCheckedChange = onAiFilterEnabledChange,
                )
            }

            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.ai_content_filter_moderate)) },
                    description = stringResource(R.string.ai_content_filter_moderate_summary),
                    icon = { Icon(painterResource(R.drawable.filter_alt), null) },
                    checked = aiFilterState.settings.includeModerateConfidence,
                    onCheckedChange = onAiFilterIncludeModerateChange,
                    isEnabled = aiFilterState.settings.enabled,
                )
            }

            item {
                val status = aiFilterState.status
                val countsSummary =
                    if (status.blocklistCount > 0 || status.warnlistCount > 0) {
                        stringResource(
                            R.string.ai_content_filter_list_counts,
                            status.blocklistCount,
                            status.warnlistCount,
                        )
                    } else {
                        stringResource(R.string.ai_content_filter_not_downloaded)
                    }
                val lastUpdatedText =
                    if (status.lastUpdatedEpochMillis > 0L) {
                        val formatted = remember(status.lastUpdatedEpochMillis) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(status.lastUpdatedEpochMillis))
                        }
                        stringResource(R.string.ai_content_filter_last_updated, formatted)
                    } else {
                        null
                    }
                val statusDescription =
                    if (lastUpdatedText != null) {
                        "$countsSummary · $lastUpdatedText"
                    } else {
                        countsSummary
                    }

                PreferenceEntry(
                    title = { Text(stringResource(R.string.ai_content_filter_update)) },
                    description = statusDescription,
                    icon = { Icon(painterResource(R.drawable.sync), null) },
                    trailingContent =
                        if (aiFilterState.isRefreshing) {
                            {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        } else {
                            null
                        },
                    onClick = onRefreshAiFilter,
                    isEnabled = !aiFilterState.isRefreshing,
                )
            }

            item {
                val markedCount = aiFilterState.markedArtists.size
                PreferenceEntry(
                    title = { Text(stringResource(R.string.ai_content_filter_marked_artists)) },
                    description =
                        if (markedCount > 0) {
                            stringResource(R.string.ai_content_filter_marked_artists_count, markedCount)
                        } else {
                            stringResource(R.string.ai_content_filter_marked_artists_empty)
                        },
                    icon = { Icon(painterResource(R.drawable.person), null) },
                    onClick = { showMarkedArtistsSheet = true },
                    showChevron = true,
                )
            }
        }

        PreferenceGroup(title = stringResource(R.string.app_language)) {
            item {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.app_language)) },
                        icon = { Icon(painterResource(R.drawable.language), null) },
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APP_LOCALE_SETTINGS,
                                    "package:${context.packageName}".toUri(),
                                ),
                            )
                        },
                        showChevron = true,
                    )
                } else {
                    ListPreference(
                        title = { Text(stringResource(R.string.app_language)) },
                        icon = { Icon(painterResource(R.drawable.language), null) },
                        selectedValue = appLanguage,
                        values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.filter { it in LanguageCodesWithUiResources },
                        valueText = {
                            LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
                        },
                        onValueSelected = { langTag ->
                            val newLocale =
                                langTag
                                    .takeUnless { it == SYSTEM_DEFAULT }
                                    ?.let { Locale.forLanguageTag(it) }
                                    ?: Locale.getDefault()

                            onAppLanguageChange(langTag)
                            setAppLocale(context, newLocale)
                        },
                    )
                }
            }
        }

        PreferenceGroup(title = stringResource(R.string.misc)) {
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.top_length)) },
                    icon = { Icon(painterResource(R.drawable.trending_up), null) },
                    value = lengthTop,
                    isInputValid = { it.toIntOrNull()?.let { num -> num > 0 } == true },
                    onValueChange = onLengthTopChange,
                )
            }

            item {
                ListPreference(
                    title = { Text(stringResource(R.string.set_quick_picks)) },
                    icon = { Icon(painterResource(R.drawable.ic_home_outline), null) },
                    selectedValue = quickPicks,
                    values = listOf(QuickPicks.QUICK_PICKS, QuickPicks.LAST_LISTEN, QuickPicks.DONT_SHOW),
                    valueText = {
                        when (it) {
                            QuickPicks.QUICK_PICKS -> stringResource(R.string.quick_picks)
                            QuickPicks.LAST_LISTEN -> stringResource(R.string.last_song_listened)
                            QuickPicks.DONT_SHOW -> stringResource(R.string.dont_show)
                        }
                    },
                    onValueSelected = onQuickPicksChange,
                )
            }
        }
    }
}

@Composable
private fun MarkedAiArtistsSheet(
    markedArtists: List<MarkedAiArtist>,
    onUnmarkArtist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }

        YumaPopupSheet(
            visible = true,
            onDismiss = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            ProvideTextStyle(
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = SettingsDimensions.BottomSheetTitleBottomPadding),
                ) {
                    Text(stringResource(R.string.ai_content_filter_marked_artists))
                }
            }

            if (markedArtists.isEmpty()) {
                Text(
                    text = stringResource(R.string.ai_content_filter_marked_artists_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = SettingsDimensions.SpaceL),
                )
            } else {
                val colors = LocalYumaColors.current
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = SettingsDimensions.BottomSheetListMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
                ) {
                    itemsIndexed(
                        items = markedArtists,
                        key = { _, item -> item.key },
                        contentType = { _, _ -> "marked_ai_artist" },
                    ) { index, artist ->
                        val shape = remember(index, markedArtists.size) {
                            segmentedSettingsItemShape(index, markedArtists.size)
                        }
                        val position = remember(index, markedArtists.size) {
                            yumaSegmentPosition(index, markedArtists.size)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .yumaGlassCard(
                                    shape = shape,
                                    backgroundColor = colors.glassBackground,
                                    borderColor = colors.glassBorder,
                                    position = position,
                                )
                                .padding(
                                    start = SettingsDimensions.SpaceL,
                                    end = SettingsDimensions.SpaceS,
                                    top = SettingsDimensions.SpaceS,
                                    bottom = SettingsDimensions.SpaceS,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = artist.artistName,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onUnmarkArtist(artist.key) }) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(R.string.ai_content_filter_remove_mark),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(SettingsDimensions.BottomSheetActionRowSpacing))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text(
                        text = stringResource(android.R.string.ok),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun ContentSettingsPreview() {
    TestThemeWrapper {
        ContentSettingsContent(
            navController = rememberNavController(),
            aiFilterState = AiFilterUiState(),
            onAiFilterEnabledChange = {},
            onAiFilterIncludeModerateChange = {},
            onRefreshAiFilter = {},
            onUnmarkAiArtist = {},
        )
    }
}
