/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.settings

import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.data.repository.UserSettings

data class SettingsUiState(
    val isDarkTheme: Boolean = true,
    val activeAccentHex: String = "ED5564",
    val fontPreference: AppFontPreference = AppFontPreference.DEFAULT,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

fun UserSettings.toUiState() = SettingsUiState(
    isDarkTheme = this.isDarkTheme,
    activeAccentHex = this.themeColorHex.removePrefix("#"),
    fontPreference = this.fontPreference,
)
