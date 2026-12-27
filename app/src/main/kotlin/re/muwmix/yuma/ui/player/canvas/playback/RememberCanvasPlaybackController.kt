/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("UnstableApi")

package re.muwmix.yuma.ui.player.canvas.playback

import android.app.ActivityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import re.muwmix.yuma.ui.player.canvas.network.createCanvasMediaSourceFactory
import re.muwmix.yuma.ui.player.canvas.network.createOkHttpClient
import re.muwmix.yuma.ui.player.canvas.network.resolveCanvasCache
import timber.log.Timber

private const val CanvasMaxVideoWidth = 1_280
private const val CanvasMaxVideoHeight = 1_280
private const val CanvasLowRamMaxVideoSize = 720
private const val CanvasMinVideoSize = 480
private const val CanvasMaxBitrate = 8_000_000
private const val CanvasLowRamMaxBitrate = 2_200_000

@Composable
internal fun rememberCanvasPlaybackController(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    onReadyChange: (Boolean) -> Unit = {},
): CanvasPlaybackController {
    val currentOnReadyChange by rememberUpdatedState(onReadyChange)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val isStarted = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback

    val canvasCache =
        remember(context) {
            resolveCanvasCache(context)
        }
    val okHttpClient =
        remember(context) {
            createOkHttpClient(context)
        }
    val mediaSourceFactory =
        remember(context, okHttpClient, canvasCache) {
            createCanvasMediaSourceFactory(
                context = context,
                okHttpClient = okHttpClient,
                canvasCache = canvasCache,
            )
        }
    val (maxVideoSize, maxBitrate) =
        remember(context) {
            val isLowRam =
                runCatching {
                    context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
                }.getOrDefault(false)
            val displayMetrics = context.resources.displayMetrics
            val displayShortSide =
                minOf(displayMetrics.widthPixels, displayMetrics.heightPixels)
                    .coerceIn(CanvasMinVideoSize, 1_440)
            val baseCap = if (isLowRam) minOf(CanvasMaxVideoWidth, CanvasLowRamMaxVideoSize) else CanvasMaxVideoWidth
            val maxSize = minOf(baseCap, displayShortSide).coerceAtLeast(CanvasMinVideoSize)
            val bitrate = if (maxSize <= CanvasLowRamMaxVideoSize || isLowRam) CanvasLowRamMaxBitrate else CanvasMaxBitrate
            maxSize to bitrate
        }
    val exoPlayer =
        remember(mediaSourceFactory) {
            val renderersFactory =
                DefaultRenderersFactory(context.applicationContext)
                    .setEnableDecoderFallback(true)
            ExoPlayer
                .Builder(context.applicationContext, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    trackSelectionParameters =
                        trackSelectionParameters
                            .buildUpon()
                            .setForceHighestSupportedBitrate(true)
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                            .setMaxVideoSize(
                                minOf(maxVideoSize, CanvasMaxVideoWidth),
                                minOf(maxVideoSize, CanvasMaxVideoHeight),
                            )
                            .setMaxVideoBitrate(maxBitrate)
                            .setViewportSizeToPhysicalDisplaySize(true)
                            .build()
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    playWhenReady = isPlaying
                }
        }

    val controller =
        remember(exoPlayer) {
            CanvasPlaybackController(
                player = exoPlayer,
                initialUrl = initial,
            )
        }

    controller.onReadyChange = currentOnReadyChange

    LaunchedEffect(controller.isVideoReady) {
        currentOnReadyChange(controller.isVideoReady)
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnReadyChange(false)
        }
    }

    LaunchedEffect(primary, fallback, controller) {
        if (primary == null && fallback == null) {
            controller.clear()
        } else {
            controller.updateTargets(primary, fallback)
        }
    }

    LaunchedEffect(isPlaying, isStarted, controller, controller.hasFailed) {
        controller.syncPlayback(
            isPlaying = isPlaying,
            isStarted = isStarted,
            lifecycleStateName = lifecycleState.name,
        )
    }

    LaunchedEffect(controller.currentUrl, isPlaying, primary, fallback, controller) {
        controller.monitorPlaybackStall(
            primary = primary,
            fallback = fallback,
            isPlaying = isPlaying,
            isStartedProvider = { lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) },
        )
    }

    val currentIsPlaying by rememberUpdatedState(isPlaying)
    DisposableEffect(controller, primary, fallback) {
        val detach =
            controller.attachListener(
                primary = primary,
                fallback = fallback,
                isPlayingProvider = { currentIsPlaying },
                isStartedProvider = { lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) },
            )
        onDispose {
            detach()
        }
    }

    LaunchedEffect(controller.currentUrl, controller) {
        controller.prepareMedia(
            primary = primary,
            fallback = fallback,
            isPlaying = isPlaying,
            isStarted = isStarted,
        )
    }

    DisposableEffect(exoPlayer) {
        Timber.tag("CanvasPlayback").d(
            "Controller start controllerHash=${System.identityHashCode(controller)} hasFallback=${fallback != null}",
        )
        onDispose {
            Timber.tag("CanvasPlayback").d(
                "Controller dispose controllerHash=${System.identityHashCode(controller)}",
            )
            controller.release()
        }
    }

    return controller
}
