// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import re.muwmix.yuma.LocalAnimationsDisabled

@Composable
fun YumaPopupSheetHost(state: YumaPopupSheetHostState, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        val frames = state.frames
        if (frames.isEmpty()) return@Box
        val animationsDisabled = LocalAnimationsDisabled.current

        // Discrete pass for structural decisions only (peek strip presence):
        // depthAbove counts only non-closing frames above each frame. Visual
        // recession below uses continuous presence sums read in the draw phase,
        // so an exiting front sheet returns covered cards smoothly instead of
        // snapping their depth to zero on the first closing frame.
        val depthAbove = IntArray(frames.size)
        val frontIndex = frames.indexOfLast { !it.closing }
        var depth = 0
        for (index in frames.indices.reversed()) {
            depthAbove[index] = depth
            if (!frames[index].closing) depth++
        }

        // One shared scrim for the whole stack; its alpha is read in the draw
        // phase from the maximum presence, never from composition.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val presence = if (animationsDisabled) {
                        if (frontIndex >= 0) 1f else 0f
                    } else {
                        frames.maxOfOrNull { it.presence } ?: 0f
                    }
                    val alpha = (YumaSheetTokens.ScrimMaxAlpha * presence).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(Color.Black.copy(alpha = alpha))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = frontIndex >= 0,
                    onClick = { state.dismissTop() },
                ),
        )

        frames.forEachIndexed { index, frame ->
            val request = frame.request
            val aboveFrame = frames.getOrNull(index + 1)
            key(frame.id) {
                // Providers are invoked only inside draw-phase blocks in the
                // sheet, so continuous presence/height reads never recompose.
                val abovePresence = remember(frame.id, aboveFrame?.id, animationsDisabled) {
                    {
                        if (animationsDisabled) {
                            if (aboveFrame != null && !aboveFrame.closing) 1f else 0f
                        } else {
                            aboveFrame?.presence ?: 0f
                        }
                    }
                }
                val aboveHeight = remember(frame.id, aboveFrame?.id) {
                    {
                        aboveFrame?.heightPx ?: 0f
                    }
                }
                val effectiveDepthAbove = remember(state, frame.id, animationsDisabled) {
                    {
                        // Read live in the draw phase; summing here avoids
                        // allocating a sublist on every recomposition.
                        val allFrames = state.frames
                        val myIndex = allFrames.indexOfFirst { it.id == frame.id }
                        if (myIndex < 0) {
                            0f
                        } else {
                            var sum = 0f
                            for (i in myIndex + 1 until allFrames.size) {
                                sum += if (animationsDisabled) {
                                    if (!allFrames[i].closing) 1f else 0f
                                } else {
                                    allFrames[i].presence
                                }
                            }
                            sum
                        }
                    }
                }
                YumaPopupSheetContent(
                    visible = request.visible && !frame.closing,
                    closing = frame.closing,
                    isFront = index == frontIndex && !frame.closing,
                    depthAbove = depthAbove[index],
                    abovePresenceProvider = abovePresence,
                    aboveHeightProvider = aboveHeight,
                    effectiveDepthAboveProvider = effectiveDepthAbove,
                    onFrameHeightChanged = { frame.heightPx = it },
                    onCoveredStripTap = { state.dismissTop() },
                    includeScrim = false,
                    externalOffset = frame.offsetAnimatable,
                    externalDragOffsetFraction = frame.dragOffsetFraction,
                    externalIsDragActive = frame.isDragActive,
                    onExitFinished = { state.finishFrame(frame.id) },
                    onDismiss = request.onDismiss,
                    modifier = request.modifier,
                    containerColor = request.containerColor,
                    contentColor = request.contentColor,
                    showDragHandle = request.showDragHandle,
                    onProgressProviderChanged = request.onProgressProviderChanged,
                    onDismissFinished = request.onDismissFinished,
                    content = request.content,
                )
            }
        }
    }
}
