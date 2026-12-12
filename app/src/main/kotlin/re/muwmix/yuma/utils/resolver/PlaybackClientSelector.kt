/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.utils.resolver

import re.muwmix.yuma.constants.PlayerStreamClient
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_CREATOR
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_MUSIC
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_TESTSUITE
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_UNPLUGGED
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_43_32
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_61_48
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.ANDROID_VR_NO_AUTH
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.IOS
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.IOS_MUSIC
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.IPADOS
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.MOBILE
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.TVHTML5
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.TVHTML5_SIMPLY_EMBEDDED_PLAYER
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.VISIONOS
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.WEB
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.WEB_CREATOR
import re.muwmix.yuma.innertube.models.YouTubeClient.Companion.WEB_REMIX
import re.muwmix.yuma.utils.StreamClientUtils
import re.muwmix.yuma.utils.StreamUrlCache

object PlaybackClientSelector {
    /**
     * The main client is used for metadata and initial streams.
     * Do not use other clients for this because it can result in inconsistent metadata.
     * For example other clients can have different normalization targets (loudnessDb).
     *
     * [re.muwmix.yuma.innertube.models.YouTubeClient.WEB_REMIX] should be preferred here because currently it is the only client which provides:
     * - the correct metadata (like loudnessDb)
     * - premium formats
     */
    val MAIN_CLIENT: YouTubeClient = WEB_REMIX

    /**
     * Clients used for fallback streams in case the streams of the main client do not work.
     */
    val STREAM_FALLBACK_CLIENTS: Array<YouTubeClient> =
        arrayOf(
            IOS,
            MOBILE,
            ANDROID_MUSIC,
            IOS_MUSIC,
            ANDROID_VR_NO_AUTH,
            ANDROID_VR_1_61_48,
            ANDROID_VR_1_43_32,
            ANDROID_CREATOR,
            ANDROID_TESTSUITE,
            ANDROID_UNPLUGGED,
            IPADOS,
            VISIONOS,
            TVHTML5,
            TVHTML5_SIMPLY_EMBEDDED_PLAYER,
            WEB,
            WEB_CREATOR,
            WEB_REMIX,
        )

    internal val downloadPreferredStreamClientAttempts: List<PlayerStreamClient> =
        buildList {
            add(PlayerStreamClient.WEB_REMIX)
            addAll(
                PlayerStreamClient
                    .values()
                    .filterNot {
                        it == PlayerStreamClient.WEB_REMIX ||
                            it == PlayerStreamClient.ANDROID_VR ||
                            it == PlayerStreamClient.ARCHIVETUNE_EXTRACTOR
                    },
            )
            add(PlayerStreamClient.ANDROID_VR)
        }.distinct()

    fun resolveMetadataClient(authState: PlaybackAuthState): YouTubeClient =
        if (authState.hasPlaybackLoginContext) {
            MAIN_CLIENT
        } else {
            VISIONOS
        }

    fun resolvePreferredPlaybackClient(
        preferredStreamClient: PlayerStreamClient,
        authState: PlaybackAuthState,
    ): YouTubeClient {
        if (
            PlaybackAuthCoordinator.shouldPreferWebRemixForLoggedInPlayback(
                preferredStreamClient = preferredStreamClient,
                isLoggedIn = authState.hasPlaybackLoginContext,
                webClientPoTokenEnabled = authState.webClientPoTokenEnabled,
                hasPlayerPoToken = !authState.resolvePlayerPoToken(WEB_REMIX).isNullOrBlank(),
                hasGvsPoToken = !authState.resolveGvsPoToken(WEB_REMIX).isNullOrBlank(),
            )
        ) {
            return WEB_REMIX
        }

        return when (preferredStreamClient) {
            PlayerStreamClient.ANDROID_VR -> {
                if (authState.hasPlaybackLoginContext) ANDROID_MUSIC else ANDROID_VR_NO_AUTH
            }

            PlayerStreamClient.WEB_REMIX -> {
                WEB_REMIX
            }

            PlayerStreamClient.ARCHIVETUNE_EXTRACTOR -> {
                if (authState.hasPlaybackLoginContext) ANDROID_MUSIC else ANDROID_VR_NO_AUTH
            }

            PlayerStreamClient.HI_RES_LOSSLESS -> {
                WEB_REMIX
            }

            PlayerStreamClient.IOS -> {
                IOS
            }

            PlayerStreamClient.TVHTML5 -> {
                TVHTML5
            }

            PlayerStreamClient.ANDROID_MUSIC -> {
                ANDROID_MUSIC
            }
        }
    }

    fun buildStreamClientOrder(
        preferredStreamClient: PlayerStreamClient,
        authState: PlaybackAuthState,
        includeVisionOs: Boolean = true,
    ): List<YouTubeClient> {
        val preferredYouTubeClient = resolvePreferredPlaybackClient(preferredStreamClient, authState)
        val lastSuccessfulClient =
            StreamUrlCache.lastSuccessfulClientKey?.let { key ->
                STREAM_FALLBACK_CLIENTS
                    .find { StreamClientUtils.buildClientKey(it) == key }
                    ?.takeIf { includeVisionOs || it != VISIONOS }
            }

        val fallbackPool =
            if (includeVisionOs) {
                STREAM_FALLBACK_CLIENTS.toList()
            } else {
                STREAM_FALLBACK_CLIENTS.filterNot { it == VISIONOS }
            }
        val orderedFallbackClients =
            if (authState.hasPlaybackLoginContext) {
                fallbackPool.filter { it.loginSupported } + fallbackPool.filterNot { it.loginSupported }
            } else {
                fallbackPool
            }

        val order = buildList {
            if (includeVisionOs) {
                add(VISIONOS)
            }

            lastSuccessfulClient?.let { add(it) }
            if (authState.hasPlaybackLoginContext && PlaybackAuthCoordinator.hasCompleteWebPlaybackPoToken(authState)) {
                add(WEB_REMIX)
            }
            add(preferredYouTubeClient)
            addAll(orderedFallbackClients)
            if (preferredYouTubeClient != MAIN_CLIENT) add(MAIN_CLIENT)
            if (preferredStreamClient == PlayerStreamClient.WEB_REMIX) {
                addAll(fallbackPool)
            }
        }.distinct().also { built ->
            if (re.muwmix.yuma.BuildConfig.DEBUG) {
                re.muwmix.yuma.playback.PlaybackTiming.log(
                    "STREAM_CLIENT_ORDER_BUILT",
                    extra = "count=${built.size} login=${authState.hasPlaybackLoginContext}",
                )
            }
        }
        return order
    }

    internal fun describeClient(client: YouTubeClient): String = "${client.clientName}@${client.clientVersion}"
}
