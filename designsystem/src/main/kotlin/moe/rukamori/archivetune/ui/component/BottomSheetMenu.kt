/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager

val LocalMenuState = compositionLocalOf { MenuState() }

@Stable
class MenuState(
    isVisible: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    var isVisible by mutableStateOf(isVisible)
    var content by mutableStateOf(content)
    var progressProvider: () -> Float by mutableStateOf({ 0f })

    fun show(content: @Composable ColumnScope.() -> Unit) {
        isVisible = true
        this.content = content
    }

    fun dismiss() {
        isVisible = false
    }
}

@Composable
fun BottomSheetMenu(
    modifier: Modifier = Modifier,
    state: MenuState,
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val focusManager = LocalFocusManager.current

    YumaPopupSheet(
        visible = state.isVisible,
        onDismiss = {
            focusManager.clearFocus()
            state.dismiss()
        },
        modifier = modifier,
        containerColor = background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        onProgressProviderChanged = { provider ->
            state.progressProvider = provider
        },
        onDismissFinished = {
            state.content = {}
            state.progressProvider = { 0f }
        },
    ) {
        state.content(this)
    }
}
