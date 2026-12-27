/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.theme.ArtworkPaletteRepository
import re.muwmix.yuma.ui.theme.ColorSaver
import re.muwmix.yuma.ui.theme.DefaultThemeColor
import re.muwmix.yuma.ui.theme.ThemeSeedPalette
import re.muwmix.yuma.ui.theme.ThemeSeedPaletteCodec
import kotlin.time.Duration.Companion.milliseconds

data class DynamicThemeColorState(
    val themeColor: Color,
    val seedPalette: ThemeSeedPalette?,
    val useSystemDynamicColor: Boolean,
)

internal fun resolveStaticThemeColorState(
    enableDynamicTheme: Boolean,
    customThemeColorValue: String,
    customThemeColor: Color,
    customThemeSeedPalette: ThemeSeedPalette? = null,
): DynamicThemeColorState =
    if (!enableDynamicTheme) {
        DynamicThemeColorState(
            themeColor = customThemeColor,
            seedPalette = customThemeSeedPalette,
            useSystemDynamicColor = customThemeColorValue == "default",
        )
    } else {
        DynamicThemeColorState(
            themeColor = DefaultThemeColor,
            seedPalette = customThemeSeedPalette,
            useSystemDynamicColor = true,
        )
    }

@Composable
fun rememberDynamicThemeColor(
    activity: ComponentActivity,
    playerConnection: PlayerConnection?,
    enableDynamicTheme: Boolean,
    customThemeColorValue: String,
    isSystemInDarkTheme: Boolean = isSystemInDarkTheme(),
): DynamicThemeColorState {
    val customThemeSeedPalette =
        remember(customThemeColorValue) {
            if (customThemeColorValue.startsWith("seedPalette:")) {
                ThemeSeedPaletteCodec.decodeFromPreference(customThemeColorValue)
            } else {
                null
            }
        }

    val customThemeColor =
        remember(customThemeColorValue, customThemeSeedPalette) {
            if (customThemeColorValue.startsWith("#")) {
                try {
                    val colorString = customThemeColorValue.removePrefix("#")
                    Color(android.graphics.Color.parseColor("#$colorString"))
                } catch (e: Exception) {
                    DefaultThemeColor
                }
            } else {
                customThemeSeedPalette?.primary ?: DefaultThemeColor
            }
        }

    var themeColor by rememberSaveable(stateSaver = ColorSaver) {
        mutableStateOf(DefaultThemeColor)
    }
    var useSystemDynamicColor by rememberSaveable(customThemeColorValue) {
        mutableStateOf(customThemeColorValue == "default")
    }

    LaunchedEffect(playerConnection, enableDynamicTheme, isSystemInDarkTheme, customThemeColor, customThemeColorValue) {
        val playerConnection = playerConnection
        if (!enableDynamicTheme || playerConnection == null) {
            val resolved =
                resolveStaticThemeColorState(
                    enableDynamicTheme = enableDynamicTheme,
                    customThemeColorValue = customThemeColorValue,
                    customThemeColor = customThemeColor,
                    customThemeSeedPalette = customThemeSeedPalette,
                )
            themeColor = resolved.themeColor
            useSystemDynamicColor = resolved.useSystemDynamicColor
            return@LaunchedEffect
        }
        playerConnection.service.currentMediaMetadata.collectLatest { song ->
            delay(300.milliseconds)
            if (song != null) {
                val thumbnailUrl = song.thumbnailUrl?.trim()?.takeIf(String::isNotBlank)
                val resolvedColor =
                    if (thumbnailUrl == null) {
                        null
                    } else {
                        val bundle =
                            ArtworkPaletteRepository.getCached(thumbnailUrl)
                                ?: ArtworkPaletteRepository.getOrLoad(activity.applicationContext, thumbnailUrl)
                        bundle?.let { Color(it.seedColor) }
                    }
                withFrameNanos { }
                if (resolvedColor != null) {
                    themeColor = resolvedColor
                    useSystemDynamicColor = false
                } else {
                    themeColor = DefaultThemeColor
                    useSystemDynamicColor = true
                }
            } else {
                val useSystemFallback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val fallback =
                    if (useSystemFallback) {
                        DefaultThemeColor
                    } else {
                        customThemeColor
                    }
                withFrameNanos { }
                themeColor = fallback
                useSystemDynamicColor = useSystemFallback || customThemeColorValue == "default"
            }
        }
    }

    return DynamicThemeColorState(
        themeColor = themeColor,
        seedPalette = customThemeSeedPalette,
        useSystemDynamicColor = useSystemDynamicColor,
    )
}
