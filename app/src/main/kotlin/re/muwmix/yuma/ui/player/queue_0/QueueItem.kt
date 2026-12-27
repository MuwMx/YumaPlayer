/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.queue_0

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Timeline
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.ui.component.ActiveBoxAlpha
import re.muwmix.yuma.ui.component.ListItem
import re.muwmix.yuma.ui.component.PlayingIndicatorBox
import re.muwmix.yuma.ui.component.YumaPopupMenu
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

private val QueueThumbnailShape = RoundedCornerShape(YumaThumbnailCornerRadius)
private const val QueueThumbnailDecodePx = 144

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
                val context = LocalContext.current
                val subtitle = remember(metadata.id, metadata.artists, metadata.duration, context) {
                    joinByBullet(
                        metadata.artists.joinToString { it.name },
                        makeTimeString(metadata.duration * 1000L, context),
                    )
                }

                ListItem(
                    title = metadata.title,
                    subtitle = subtitle,
                    thumbnailContent = {
                        QueueItemThumbnail(
                            thumbnailUrl = metadata.thumbnailUrl,
                            isActive = isActive,
                            shouldLoadImage = shouldLoadImage,
                            cropToSquare = cropToSquare,
                        )
                    },
                    isActive = isActive,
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
                    YumaPopupMenu(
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

@Composable
private fun QueueItemThumbnail(
    thumbnailUrl: String?,
    isActive: Boolean,
    shouldLoadImage: Boolean,
    cropToSquare: Boolean,
) {
    val context = LocalContext.current
    val tokens = LocalYumaDesignTokens.current
    val shouldApplySquareCrop = remember(thumbnailUrl, cropToSquare) {
        cropToSquare && thumbnailUrl?.contains("ytimg.com", ignoreCase = true) == true
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(ListThumbnailSize)
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelClippedCover(
                            cornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(YumaThumbnailCornerRadius.value),
                            tokens = tokens,
                        )
                    } else {
                        Modifier.clip(QueueThumbnailShape)
                    },
                ),
    ) {
        if (shouldLoadImage && !thumbnailUrl.isNullOrBlank()) {
            val request =
                remember(thumbnailUrl, context) {
                    ImageRequest
                        .Builder(context)
                        .data(thumbnailUrl.resize(QueueThumbnailDecodePx, QueueThumbnailDecodePx))
                        .size(QueueThumbnailDecodePx)
                        .allowHardware(true)
                        .build()
                }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = if (shouldApplySquareCrop) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }

        PlayingIndicatorBox(
            isActive = isActive,
            playWhenReady = isActive,
            color = Color.White,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        color = Color.Black.copy(alpha = ActiveBoxAlpha),
                        shape = if (tokens.pixelCornersEnabled) RectangleShape else QueueThumbnailShape,
                    ),
        )
    }
}
