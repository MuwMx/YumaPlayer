/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.ui.component.EditTextPreference
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.LocalPreferenceGroupPosition
import re.muwmix.yuma.ui.component.LocalPreferenceItemIndex
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.PreferenceGroupPosition
import re.muwmix.yuma.ui.component.PreferenceGroupScope
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.rememberPreferenceIconShape
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.viewmodels.QobuzLoginError

@Composable
fun PlaybackSourceSelector(
    playbackSource: PlaybackSource,
    onPlaybackSourceChange: (PlaybackSource) -> Unit,
    onEnableLosslessChange: (Boolean) -> Unit,
) {
    EnumListPreference(
        title = { Text(stringResource(R.string.playback_source)) },
        icon = { Icon(painterResource(R.drawable.album), null) },
        selectedValue = playbackSource,
        onValueSelected = {
            onPlaybackSourceChange(it)
            onEnableLosslessChange(it == PlaybackSource.FLAC)
        },
        valueText = { source ->
            when (source) {
                PlaybackSource.YT_MUSIC -> stringResource(R.string.source_yt_music)
                PlaybackSource.FLAC -> stringResource(R.string.source_flac)
            }
        },
    )
}

fun PreferenceGroupScope.QobuzAccountInputs(
    connectedEmail: String,
    isLoading: Boolean,
    error: QobuzLoginError?,
    onConnect: (String, String) -> Unit,
    onDisconnect: () -> Unit,
    onClearError: () -> Unit,
) {
    if (connectedEmail.isNotBlank()) {
        item {
            QobuzConnectedAccountRow(
                connectedEmail = connectedEmail,
                isLoading = isLoading,
                onDisconnect = onDisconnect,
            )
        }
    } else {
        item {
            QobuzDisconnectedAccountBlock(
                isLoading = isLoading,
                error = error,
                onConnect = onConnect,
                onClearError = onClearError,
            )
        }
    }
}

@Composable
private fun QobuzConnectedAccountRow(
    connectedEmail: String,
    isLoading: Boolean,
    onDisconnect: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val chipShape = RoundedCornerShape(SettingsDimensions.PreferenceChipCornerRadius)

    PreferenceEntry(
        icon = { Icon(painterResource(R.drawable.person), null) },
        title = {
            Text(
                text = stringResource(R.string.qobuz_connected_as, connectedEmail),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        content = {
            Spacer(Modifier.height(SettingsDimensions.SpaceXS))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(SettingsDimensions.SegmentedBadgeCornerPercent))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.PreferenceChipBgAlpha))
                    .padding(
                        horizontal = SettingsDimensions.SegmentedBadgePaddingH,
                        vertical = SettingsDimensions.SegmentedBadgePaddingV,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(SettingsDimensions.SpaceXS))
                Text(
                    text = stringResource(R.string.provider_qobuz),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        trailingContent = {
            Box(
                modifier = Modifier
                    .yumaClickable(
                        enabled = !isLoading,
                        pressedScale = SettingsAnimations.PressScale,
                        onClick = onDisconnect,
                    )
                    .yumaGlassCard(
                        shape = chipShape,
                        backgroundColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        borderColor = colors.glassBorder,
                    )
                    .clip(chipShape)
                    .heightIn(min = SettingsDimensions.PreferenceChipHeight)
                    .padding(
                        horizontal = SettingsDimensions.PreferenceChipPaddingH,
                        vertical = SettingsDimensions.PreferenceChipPaddingV,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.qobuz_disconnect),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        },
    )
}

@Composable
private fun QobuzDisconnectedAccountBlock(
    isLoading: Boolean,
    error: QobuzLoginError?,
    onConnect: (String, String) -> Unit,
    onClearError: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    val emailFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }

    val outerPosition = LocalPreferenceGroupPosition.current
    val baseIndex = LocalPreferenceItemIndex.current
    val emailPosition = when (outerPosition) {
        PreferenceGroupPosition.Single, PreferenceGroupPosition.First -> PreferenceGroupPosition.First
        else -> PreferenceGroupPosition.Middle
    }
    val connectPosition = when (outerPosition) {
        PreferenceGroupPosition.Single, PreferenceGroupPosition.Last -> PreferenceGroupPosition.Last
        else -> PreferenceGroupPosition.Middle
    }

    val canConnect = !isLoading && email.isNotBlank() && password.isNotEmpty()
    val submitConnect = {
        if (canConnect) {
            onConnect(email, password)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
    ) {
        QobuzGlassInputRow(
            value = email,
            onValueChange = {
                email = it
                onClearError()
            },
            label = stringResource(R.string.qobuz_email),
            iconRes = R.drawable.alternate_email,
            iconKey = baseIndex,
            position = emailPosition,
            enabled = !isLoading,
            focusRequester = emailFocusRequester,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { passwordFocusRequester.requestFocus() },
            ),
        )

        QobuzGlassInputRow(
            value = password,
            onValueChange = {
                password = it
                onClearError()
            },
            label = stringResource(R.string.qobuz_password),
            iconRes = R.drawable.lock,
            iconKey = baseIndex + 1,
            position = PreferenceGroupPosition.Middle,
            enabled = !isLoading,
            focusRequester = passwordFocusRequester,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { submitConnect() },
            ),
            trailingContent = {
                IconButton(
                    onClick = { passwordVisible = !passwordVisible },
                    enabled = !isLoading,
                ) {
                    Icon(
                        painter = painterResource(
                            if (passwordVisible) R.drawable.lock_open else R.drawable.visibility_off,
                        ),
                        contentDescription = null,
                        tint = if (passwordVisible) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            },
        )

        if (error != null) {
            QobuzErrorRow(error = error)
        }

        QobuzConnectButtonRow(
            enabled = canConnect,
            isLoading = isLoading,
            position = connectPosition,
            onClick = submitConnect,
        )
    }
}

@Composable
private fun QobuzGlassInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    iconRes: Int,
    iconKey: Int,
    position: PreferenceGroupPosition,
    enabled: Boolean,
    focusRequester: FocusRequester,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = remember(position) { segmentedShapeForPosition(position) }
    val segmentPosition = remember(position) { toSegmentPosition(position) }
    val iconShape = rememberPreferenceIconShape(iconKey)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = segmentPosition,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                position = segmentPosition,
            )
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
            ) {
                focusRequester.requestFocus()
            }
            .alpha(if (enabled) 1f else SettingsDimensions.AlphaLow)
            .heightIn(min = SettingsDimensions.SegmentedItemMinHeight)
            .padding(
                horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal,
                vertical = SettingsDimensions.SegmentedItemPaddingVertical,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(SettingsDimensions.SegmentedIconBoxSize)
                .clip(iconShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.PreferenceChipBgAlpha)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SettingsDimensions.SegmentedIconSize),
            )
        }

        Spacer(Modifier.width(SettingsDimensions.SegmentedIconSpacing))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(SettingsDimensions.SegmentedRowSpacing))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                enabled = enabled,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    if (value.isEmpty()) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SettingsDimensions.AlphaLow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                },
            )
        }

        if (trailingContent != null) {
            Spacer(Modifier.width(SettingsDimensions.SpaceS))
            trailingContent()
        }
    }
}

@Composable
private fun QobuzErrorRow(error: QobuzLoginError) {
    val errorRes = when (error) {
        QobuzLoginError.INVALID_CREDENTIALS -> R.string.qobuz_login_invalid
        QobuzLoginError.FREE_ACCOUNT -> R.string.qobuz_login_free
        QobuzLoginError.GENERIC_ERROR -> R.string.qobuz_login_error
    }
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = remember { segmentedShapeForPosition(PreferenceGroupPosition.Middle) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = YumaSegmentPosition.Middle,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                position = YumaSegmentPosition.Middle,
            )
            .clip(shape)
            .padding(
                horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal,
                vertical = SettingsDimensions.SegmentedItemPaddingVertical,
            ),
    ) {
        Icon(
            painter = painterResource(R.drawable.error),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
        )
        Spacer(Modifier.width(SettingsDimensions.SpaceM))
        Text(
            text = stringResource(errorRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QobuzConnectButtonRow(
    enabled: Boolean,
    isLoading: Boolean,
    position: PreferenceGroupPosition,
    onClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = remember(position) { segmentedShapeForPosition(position) }
    val segmentPosition = remember(position) { toSegmentPosition(position) }
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.AlphaDisabled)
    }
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = SettingsDimensions.AlphaMedium)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(
                enabled = enabled,
                pressedScale = SettingsAnimations.PressScale,
                onClick = onClick,
            )
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = segmentPosition,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = containerColor,
                borderColor = colors.glassBorder,
                position = segmentPosition,
            )
            .clip(shape)
            .heightIn(min = 56.dp)
            .padding(
                horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal,
                vertical = SettingsDimensions.SegmentedItemPaddingVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.login),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(SettingsDimensions.SpaceS))
            Text(
                text = stringResource(R.string.qobuz_connect),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
        }
    }
}

private fun segmentedShapeForPosition(position: PreferenceGroupPosition): Shape =
    when (position) {
        PreferenceGroupPosition.Single -> RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
        PreferenceGroupPosition.First -> RoundedCornerShape(
            topStart = SettingsDimensions.SegmentedCornerLarge,
            topEnd = SettingsDimensions.SegmentedCornerLarge,
            bottomStart = SettingsDimensions.SegmentedCornerSmall,
            bottomEnd = SettingsDimensions.SegmentedCornerSmall,
        )
        PreferenceGroupPosition.Middle -> RoundedCornerShape(SettingsDimensions.SegmentedCornerSmall)
        PreferenceGroupPosition.Last -> RoundedCornerShape(
            topStart = SettingsDimensions.SegmentedCornerSmall,
            topEnd = SettingsDimensions.SegmentedCornerSmall,
            bottomStart = SettingsDimensions.SegmentedCornerLarge,
            bottomEnd = SettingsDimensions.SegmentedCornerLarge,
        )
    }

private fun toSegmentPosition(position: PreferenceGroupPosition): YumaSegmentPosition =
    when (position) {
        PreferenceGroupPosition.Single -> YumaSegmentPosition.Single
        PreferenceGroupPosition.First -> YumaSegmentPosition.First
        PreferenceGroupPosition.Middle -> YumaSegmentPosition.Middle
        PreferenceGroupPosition.Last -> YumaSegmentPosition.Last
    }

fun PreferenceGroupScope.FlacTokenInputs(
    qobuzAppId: String,
    onQobuzAppIdChange: (String) -> Unit,
    qobuzAppSecret: String,
    onQobuzAppSecretChange: (String) -> Unit,
    qobuzUserAuthToken: String,
    onQobuzUserAuthTokenChange: (String) -> Unit,
) {
    item {
        EditTextPreference(
            title = { Text(stringResource(R.string.qobuz_app_id)) },
            icon = { Icon(painterResource(R.drawable.lock), null) },
            value = qobuzAppId,
            onValueChange = onQobuzAppIdChange,
            isMasked = true,
        )
    }
    item {
        EditTextPreference(
            title = { Text(stringResource(R.string.qobuz_app_secret)) },
            icon = { Icon(painterResource(R.drawable.lock), null) },
            value = qobuzAppSecret,
            onValueChange = onQobuzAppSecretChange,
            isMasked = true,
        )
    }
    item {
        EditTextPreference(
            title = { Text(stringResource(R.string.qobuz_user_auth_token)) },
            icon = { Icon(painterResource(R.drawable.lock), null) },
            value = qobuzUserAuthToken,
            onValueChange = onQobuzUserAuthTokenChange,
            isMasked = true,
        )
    }
}

@Composable
internal fun PlayerLosslessSection(
    state: PlayerSettingsUiState,
    actions: PlayerSettingsUiActions,
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.lossless_integration),
        modifier = modifier,
    ) {
        item {
            PlaybackSourceSelector(
                playbackSource = state.playbackSource,
                onPlaybackSourceChange = actions.onPlaybackSourceChange,
                onEnableLosslessChange = actions.onEnableLosslessChange,
            )
        }
        if (state.playbackSource == PlaybackSource.FLAC) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.lossless_only_mode)) },
                    description = stringResource(R.string.lossless_only_mode_desc),
                    icon = { Icon(painterResource(R.drawable.album), null) },
                    checked = state.losslessOnlyMode,
                    onCheckedChange = actions.onLosslessOnlyModeChange,
                )
            }
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.lossless_wifi_only)) },
                    description = stringResource(R.string.lossless_wifi_only_desc),
                    icon = { Icon(painterResource(R.drawable.wifi_proxy), null) },
                    checked = state.losslessWifiOnly,
                    onCheckedChange = actions.onLosslessWifiOnlyChange,
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.flac_streaming_quality)) },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    selectedValue = state.flacStreamingQuality,
                    onValueSelected = actions.onFlacStreamingQualityChange,
                    valueText = { quality ->
                        when (quality) {
                            FlacQuality.CD -> stringResource(R.string.flac_quality_cd)
                            FlacQuality.HI_RES -> stringResource(R.string.flac_quality_hi_res)
                            FlacQuality.MAX -> stringResource(R.string.flac_quality_max)
                        }
                    },
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.flac_download_quality)) },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    selectedValue = state.flacDownloadQuality,
                    onValueSelected = actions.onFlacDownloadQualityChange,
                    valueText = { quality ->
                        when (quality) {
                            FlacQuality.CD -> stringResource(R.string.flac_quality_cd)
                            FlacQuality.HI_RES -> stringResource(R.string.flac_quality_hi_res)
                            FlacQuality.MAX -> stringResource(R.string.flac_quality_max)
                        }
                    },
                )
            }
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.memory_cache_toggle)) },
                    icon = { Icon(painterResource(R.drawable.cached), null) },
                    checked = state.memoryCacheToggle,
                    onCheckedChange = actions.onMemoryCacheToggleChange,
                )
            }
            item {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.select_flac_download_folder)) },
                    description = state.flacFolderPath,
                    icon = { Icon(painterResource(R.drawable.snippet_folder), null) },
                    onClick = actions.onSelectFlacDownloadFolder,
                )
            }
            QobuzAccountInputs(
                connectedEmail = state.qobuzConnectedEmail,
                isLoading = state.qobuzLoginLoading,
                error = state.qobuzLoginError,
                onConnect = actions.onQobuzConnect,
                onDisconnect = actions.onQobuzDisconnect,
                onClearError = actions.onQobuzLoginErrorClear,
            )
            FlacTokenInputs(
                qobuzAppId = state.qobuzAppId,
                onQobuzAppIdChange = actions.onQobuzAppIdChange,
                qobuzAppSecret = state.qobuzAppSecret,
                onQobuzAppSecretChange = actions.onQobuzAppSecretChange,
                qobuzUserAuthToken = state.qobuzUserAuthToken,
                onQobuzUserAuthTokenChange = actions.onQobuzUserAuthTokenChange,
            )
        } else {
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.audio_quality)) },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    selectedValue = state.audioQuality,
                    onValueSelected = actions.onAudioQualityChange,
                    valueText = { quality ->
                        when (quality) {
                            AudioQuality.AUTO -> stringResource(R.string.audio_quality_auto)
                            AudioQuality.HIGH -> stringResource(R.string.audio_quality_high)
                            AudioQuality.LOW -> stringResource(R.string.audio_quality_low)
                            AudioQuality.HIGHEST -> stringResource(R.string.audio_quality_highest)
                        }
                    },
                )
            }
        }
    }
}
