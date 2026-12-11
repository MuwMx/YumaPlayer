/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.queue_0

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Timeline
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.ui.component.MediaMetadataListItem

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueueItem(
    window: Timeline.Window,
    isActive: Boolean,
    isDisliked: Boolean = false,
    isDragging: Boolean,
    cropToSquare: Boolean,
    itemWidthPx: Float,
    shouldLoadImage: Boolean,
    isSheetActive: Boolean,
    enableHapticFeedback: Boolean,
    hapticView: View,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onToggleDislike: (() -> Unit)? = null,
    dragHandle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metadata = window.mediaItem.metadata ?: return
    val dismissScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissOffsetAnimatable = remember(window.queueItemKey) { Animatable(0f) }
    var showRowMenu by remember { mutableStateOf(false) }

    val dismissEnabled = !isDragging
    val dismissHandler =
        remember(window.queueItemKey, dismissEnabled, itemWidthPx, enableHapticFeedback) {
            if (dismissEnabled && itemWidthPx > 0f) {
                QueueItemDismissGestureHandler(
                    scope = dismissScope,
                    density = density,
                    hapticView = hapticView,
                    hapticFeedbackEnabled = enableHapticFeedback,
                    offsetAnimatable = dismissOffsetAnimatable,
                    itemWidthPx = itemWidthPx,
                    onDismiss = onRemove,
                )
            } else {
                null
            }
        }

    val isDismissActive by remember {
        derivedStateOf { dismissOffsetAnimatable.value != 0f }
    }

    val dismissGestureModifier =
        if (dismissEnabled && dismissHandler != null) {
            Modifier.pointerInput(window.queueItemKey, dismissHandler) {
                detectHorizontalDragGestures(
                    onDragStart = { dismissHandler.onDragStart() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dismissHandler.onHorizontalDrag(dragAmount)
                    },
                    onDragEnd = { dismissHandler.onDragEnd() },
                    onDragCancel = { dismissHandler.onDragCancel() },
                )
            }
        } else {
            Modifier
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier.weight(1f),
        ) {
            if (isDismissActive) {
                QueueItemDismissReveal(
                    dismissHandler = dismissHandler,
                    dismissOffsetAnimatable = dismissOffsetAnimatable,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationX = dismissOffsetAnimatable.value }
                        .then(dismissGestureModifier),
            ) {
                MediaMetadataListItem(
                    mediaMetadata = metadata,
                    isActive = isActive,
                    isPlaying = isActive,
                    cropToSquare = cropToSquare,
                    shouldLoadImage = shouldLoadImage,
                    isSheetActive = isSheetActive,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (isDisliked) 0.45f else 1f }
                            .combinedClickable(
                                enabled = !isDismissActive,
                                onClick = {
                                    if (dismissOffsetAnimatable.value == 0f) {
                                        onPlay()
                                    }
                                },
                                onLongClick = {
                                    if (dismissOffsetAnimatable.value == 0f && onToggleDislike != null) {
                                        showRowMenu = true
                                    }
                                },
                            ),
                )

                if (onToggleDislike != null) {
                    DropdownMenu(
                        expanded = showRowMenu,
                        onDismissRequest = { showRowMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(if (isDisliked) R.string.remove_dislike else R.string.dislike),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onToggleDislike()
                            },
                        )
                    }
                }
            }
        }

        dragHandle()
    }
}
