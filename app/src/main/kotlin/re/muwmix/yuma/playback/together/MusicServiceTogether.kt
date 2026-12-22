/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.together

import re.muwmix.yuma.playback.MusicService

import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import re.muwmix.yuma.playback.queues.Queue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.MainActivity
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.extensions.mediaItems
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.together.TogetherPlaybackSync
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.getAsync
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

internal data class TogetherPendingGuestControl(
    val desiredIsPlaying: Boolean? = null,
    val desiredIndex: Int? = null,
    val desiredTrackId: String? = null,
    val requestedAtElapsedMs: Long,
    val expiresAtElapsedMs: Long,
)

@Volatile
internal var togetherPendingGuestControl: TogetherPendingGuestControl? = null
internal val togetherParticipantNames = ConcurrentHashMap<String, String>()
private var lastTogetherNoticeAtElapsedMs: Long = 0L
private var lastTogetherNoticeKey: String? = null

internal fun MusicService.showTogetherNotice(
    message: String,
    key: String? = null,
) {
    val now = android.os.SystemClock.elapsedRealtime()
    val normalizedKey = key ?: message
    if (normalizedKey == lastTogetherNoticeKey && now - lastTogetherNoticeAtElapsedMs < 1200L) return
    lastTogetherNoticeKey = normalizedKey
    lastTogetherNoticeAtElapsedMs = now
    scope.launch(SilentHandler) {
        Toast.makeText(this@showTogetherNotice, message, Toast.LENGTH_SHORT).show()
    }
}

internal fun MusicService.startTogetherHost(
    port: Int,
    displayName: String,
    settings: re.muwmix.yuma.together.TogetherRoomSettings,
) {
    ensureScopesActive()
    scope.launch(SilentHandler) {
        togetherSessionState.value = re.muwmix.yuma.together.TogetherSessionState.Idle
    }

    ioScope.launch(SilentHandler) {
        stopTogetherInternal()
        configCollector.togetherIsOnlineSession = false

        val localIp = getLocalIpv4Address()
        val sessionId =
            java.util.UUID
                .randomUUID()
                .toString()
        val sessionKey =
            java.util.UUID
                .randomUUID()
                .toString()
        val joinInfo =
            re.muwmix.yuma.together.TogetherJoinInfo(
                host = localIp ?: "127.0.0.1",
                port = port,
                sessionId = sessionId,
                sessionKey = sessionKey,
            )
        val joinLink =
            re.muwmix.yuma.together.TogetherLink
                .encode(joinInfo)

        val server =
            re.muwmix.yuma.together.TogetherServer(
                scope = ioScope,
                sessionId = sessionId,
                sessionKey = sessionKey,
                hostDisplayName = displayName.trim().ifBlank { getString(R.string.app_name) },
                initialSettings = settings,
                hostParticipantId = configCollector.togetherHostId,
            )

        server.onEvent = { event ->
            ioScope.launch(SilentHandler) {
                handleTogetherHostEvent(event) { server.currentSettings() }
            }
        }

        server.start(port)
        configCollector.togetherServer = server

        scope.launch(SilentHandler) {
            togetherSessionState.value =
                re.muwmix.yuma.together.TogetherSessionState.Hosting(
                    sessionId = sessionId,
                    joinLink = joinLink,
                    localAddressHint = localIp,
                    port = port,
                    settings = settings,
                    roomState = null,
                )
        }

        configCollector.togetherBroadcastJob =
            ioScope.launch(SilentHandler) {
                while (configCollector.togetherServer === server) {
                    if (configCollector.togetherAuthorityParticipantId == null || configCollector.togetherAuthorityParticipantId == configCollector.togetherHostId) {
                        val state = buildTogetherRoomState(sessionId = sessionId, hostId = configCollector.togetherHostId)
                        server.broadcastRoomState(state)
                        scope.launch(SilentHandler) {
                            val hosting = togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Hosting
                            if (hosting?.sessionId == sessionId) {
                                togetherSessionState.value =
                                    hosting.copy(
                                        settings = server.currentSettings(),
                                        roomState =
                                            state.copy(
                                                participants = server.currentParticipants(),
                                                settings = server.currentSettings(),
                                            ),
                                    )
                            }
                        }
                    }
                    kotlinx.coroutines.delay(TogetherPlaybackSync.BroadcastIntervalMs)
                }
            }
    }
}

internal fun MusicService.togetherOnlineErrorMessage(t: Throwable): String {
    if (t is re.muwmix.yuma.together.TogetherOnlineApiException) {
        val code = t.statusCode
        return when {
            code == 404 -> getString(R.string.together_session_not_found)
            code != null && code in 500..599 -> getString(R.string.together_server_error)
            else -> t.message ?: getString(R.string.network_unavailable)
        }
    }
    val root = generateSequence(t) { it.cause }.lastOrNull() ?: t
    return when (root) {
        is UnknownHostException -> getString(R.string.together_server_unreachable)
        is ConnectException -> getString(R.string.together_server_unreachable)
        is SocketTimeoutException -> getString(R.string.together_connection_timed_out)
        is javax.net.ssl.SSLHandshakeException -> getString(R.string.together_server_unreachable)
        else -> getString(R.string.network_unavailable)
    }
}

internal fun MusicService.startTogetherOnlineHost(
    displayName: String,
    settings: re.muwmix.yuma.together.TogetherRoomSettings,
) {
    ensureScopesActive()
    scope.launch(SilentHandler) {
        togetherSessionState.value = re.muwmix.yuma.together.TogetherSessionState.Idle
    }

    ioScope.launch(SilentHandler) {
        stopTogetherInternal()
        configCollector.togetherIsOnlineSession = true

        val baseUrl =
            re.muwmix.yuma.together.TogetherOnlineEndpoint
                .baseUrlOrNull(dataStore)
        if (baseUrl == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_online_not_configured),
                        recoverable = true,
                    )
            }
            return@launch
        }

        val togetherToken =
            re.muwmix.yuma.BuildConfig.TOGETHER_BEARER_TOKEN
                .trim()
                .takeIf { it.isNotBlank() }
        if (togetherToken == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_token_missing),
                        recoverable = true,
                    )
            }
            return@launch
        }

        val api =
            re.muwmix.yuma.together
                .TogetherOnlineApi(baseUrl = baseUrl, bearerToken = togetherToken)
        val hostName = displayName.trim().ifBlank { getString(R.string.app_name) }

        val created =
            runCatching {
                api.createSession(
                    hostDisplayName = hostName,
                    settings = settings,
                )
            }.getOrElse { t ->
                scope.launch(SilentHandler) {
                    togetherSessionState.value =
                        re.muwmix.yuma.together.TogetherSessionState.Error(
                            message = togetherOnlineErrorMessage(t),
                            recoverable = true,
                        )
                }
                reportException(t)
                return@launch
            }

        val onlineHost =
            re.muwmix.yuma.together.TogetherOnlineHost(
                externalScope = ioScope,
                sessionId = created.sessionId,
                sessionKey = created.hostKey,
                hostId = configCollector.togetherHostId,
                hostDisplayName = hostName,
                initialSettings = created.settings,
                clientId = getOrCreateTogetherClientId(),
                bearerToken = togetherToken,
            )

        onlineHost.onEvent = { event ->
            ioScope.launch(SilentHandler) {
                handleTogetherHostEvent(event) { onlineHost.currentSettings() }
            }
        }

        configCollector.togetherOnlineHost = onlineHost

        scope.launch(SilentHandler) {
            togetherSessionState.value =
                re.muwmix.yuma.together.TogetherSessionState.HostingOnline(
                    sessionId = created.sessionId,
                    code = created.code,
                    settings = created.settings,
                    roomState = null,
                )
        }

        val wsUrl =
            re.muwmix.yuma.together.TogetherOnlineEndpoint.onlineWebSocketUrlOrNull(
                rawWsUrl = created.wsUrl,
                baseUrl = baseUrl,
            )
        if (wsUrl == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_invalid_server_url),
                        recoverable = true,
                    )
            }
            ioScope.launch(SilentHandler) { stopTogetherInternal() }
            return@launch
        }

        configCollector.togetherOnlineConnectJob?.cancel()
        configCollector.togetherOnlineConnectJob =
            ioScope.launch(SilentHandler) {
                onlineHost.connect(wsUrl)
            }

        configCollector.togetherBroadcastJob =
            ioScope.launch(SilentHandler) {
                while (configCollector.togetherOnlineHost === onlineHost) {
                    val state =
                        if (configCollector.togetherAuthorityParticipantId == null || configCollector.togetherAuthorityParticipantId == configCollector.togetherHostId) {
                            buildTogetherRoomState(
                                sessionId = created.sessionId,
                                hostId = configCollector.togetherHostId,
                            )
                        } else {
                            null
                        }
                    if (state != null) {
                        onlineHost.broadcastRoomState(state)
                        scope.launch(SilentHandler) {
                            val hosting =
                                togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.HostingOnline
                            if (hosting?.sessionId == created.sessionId) {
                                val currentSettings = onlineHost.currentSettings()
                                togetherSessionState.value =
                                    hosting.copy(
                                        settings = currentSettings,
                                        roomState =
                                            state.copy(
                                                participants = onlineHost.currentParticipants(),
                                                settings = currentSettings,
                                            ),
                                    )
                            }
                        }
                    }
                    kotlinx.coroutines.delay(TogetherPlaybackSync.BroadcastIntervalMs)
                }
            }
    }
}

internal fun MusicService.joinTogether(
    rawLink: String,
    displayName: String,
) {
    ensureScopesActive()
    val joinInfo =
        re.muwmix.yuma.together.TogetherLink
            .decode(rawLink)
    if (joinInfo == null) {
        scope.launch(SilentHandler) {
            togetherSessionState.value =
                re.muwmix.yuma.together.TogetherSessionState.Error(
                    message = getString(R.string.invalid_link),
                    recoverable = true,
                )
        }
        return
    }

    scope.launch(SilentHandler) {
        togetherSessionState.value =
            re.muwmix.yuma.together.TogetherSessionState
                .Joining(joinInfo.toDeepLink())
    }

    ioScope.launch(SilentHandler) {
        stopTogetherInternal()
        configCollector.togetherIsOnlineSession = false
        val client =
            re.muwmix.yuma.together.TogetherClient(
                ioScope,
                clientId = getOrCreateTogetherClientId(),
            )
        configCollector.togetherClient = client
        configCollector.togetherClock =
            re.muwmix.yuma.together
                .TogetherClock()
        configCollector.togetherSelfParticipantId = null
        configCollector.togetherLastAppliedQueueHash = null

        configCollector.togetherClientEventsJob?.cancel()
        configCollector.togetherClientEventsJob =
            ioScope.launch(SilentHandler) {
                client.events.collect { event ->
                    when (event) {
                        is re.muwmix.yuma.together.TogetherClientEvent.Welcome -> {
                            configCollector.togetherSelfParticipantId = event.welcome.participantId
                            scope.launch(SilentHandler) {
                                val state = togetherSessionState.value
                                if (state is re.muwmix.yuma.together.TogetherSessionState.Joining) {
                                    val selfName = displayName.trim().ifBlank { getString(R.string.together_role_guest) }
                                    val initial =
                                        re.muwmix.yuma.together.TogetherRoomState(
                                            sessionId = joinInfo.sessionId,
                                            hostId = configCollector.togetherHostId,
                                            participants =
                                                listOf(
                                                    re.muwmix.yuma.together.TogetherParticipant(
                                                        id = event.welcome.participantId,
                                                        name = selfName,
                                                        isHost = false,
                                                        isPending = event.welcome.isPending,
                                                        isConnected = true,
                                                    ),
                                                ),
                                            settings = event.welcome.settings,
                                            queue = emptyList(),
                                            queueHash = "",
                                            currentIndex = 0,
                                            isPlaying = false,
                                            positionMs = 0L,
                                            repeatMode = 0,
                                            shuffleEnabled = false,
                                            sentAtElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime(),
                                        )
                                    togetherSessionState.value =
                                        re.muwmix.yuma.together.TogetherSessionState.Joined(
                                            role = re.muwmix.yuma.together.TogetherRole.Guest,
                                            sessionId = joinInfo.sessionId,
                                            selfParticipantId = event.welcome.participantId,
                                            roomState = initial,
                                        )
                                }
                            }
                            startTogetherHeartbeat(joinInfo.sessionId, client)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.RoomState -> {
                            applyRemoteRoomState(event.state)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.HostTransferred -> {
                            handleTogetherClientHostTransferred(event.transfer)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.ControlRequested -> {
                            val joined =
                                togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                            if (configCollector.togetherAuthorityParticipantId == configCollector.togetherSelfParticipantId &&
                                joined?.roomState?.settings?.allowGuestsToControlPlayback == true
                            ) {
                                applyHostControl(event.request.action)
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.AddTrackRequested -> {
                            val joined =
                                togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                            if (configCollector.togetherAuthorityParticipantId == configCollector.togetherSelfParticipantId &&
                                joined?.roomState?.settings?.allowGuestsToAddTracks == true
                            ) {
                                applyHostAddTrack(event.request.track, event.request.mode)
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.JoinDecision -> {
                            if (!event.decision.approved) {
                                scope.launch(SilentHandler) {
                                    togetherSessionState.value =
                                        re.muwmix.yuma.together.TogetherSessionState.Error(
                                            message = getString(R.string.not_allowed),
                                            recoverable = true,
                                        )
                                }
                                ioScope.launch(SilentHandler) { stopTogetherInternal() }
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.ServerIssue -> {
                            Timber.tag("Together").w("server issue (lan) code=${event.code.orEmpty()} message=${event.message}")
                            when (event.code) {
                                "GUEST_CONTROL_DISABLED" -> {
                                    showTogetherNotice(event.message, key = "GUEST_CONTROL_DISABLED")
                                    val joined =
                                        togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                                    if (joined?.role is re.muwmix.yuma.together.TogetherRole.Guest) {
                                        togetherPendingGuestControl = null
                                        configCollector.togetherLastSentControlAction = null
                                        scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState, force = true) }
                                    }
                                }

                                "GUEST_ADD_DISABLED" -> {
                                    showTogetherNotice(event.message, key = "GUEST_ADD_DISABLED")
                                }

                                "HOST_OFFLINE" -> {
                                    showTogetherNotice(event.message, key = "HOST_OFFLINE")
                                }

                                else -> {
                                    scope.launch(SilentHandler) {
                                        togetherSessionState.value =
                                            re.muwmix.yuma.together.TogetherSessionState.Error(
                                                message = event.message,
                                                recoverable = true,
                                            )
                                    }
                                    ioScope.launch(SilentHandler) { stopTogetherInternal() }
                                }
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.HeartbeatPong -> {
                            val clock = configCollector.togetherClock ?: return@collect
                            clock.onPong(
                                sentAtElapsedMs = event.pong.clientElapsedRealtimeMs,
                                receivedAtElapsedMs = event.receivedAtElapsedRealtimeMs,
                                serverElapsedMs = event.pong.serverElapsedRealtimeMs,
                            )
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.Error -> {
                            scope.launch(SilentHandler) {
                                togetherSessionState.value =
                                    re.muwmix.yuma.together.TogetherSessionState.Error(
                                        message = event.message,
                                        recoverable = true,
                                    )
                            }
                            ioScope.launch(SilentHandler) { stopTogetherInternal() }
                        }

                        re.muwmix.yuma.together.TogetherClientEvent.Disconnected -> {
                            val current = togetherSessionState.value
                            if (current is re.muwmix.yuma.together.TogetherSessionState.Idle) return@collect
                            scope.launch(SilentHandler) {
                                val currentState = togetherSessionState.value
                                togetherSessionState.value =
                                    re.muwmix.yuma.together.TogetherSessionState.Error(
                                        message =
                                            if (currentState is re.muwmix.yuma.together.TogetherSessionState.Joined &&
                                                currentState.role is re.muwmix.yuma.together.TogetherRole.Guest
                                            ) {
                                                getString(R.string.together_host_left_session)
                                            } else {
                                                getString(R.string.network_unavailable)
                                            },
                                        recoverable = true,
                                    )
                            }
                            ioScope.launch(SilentHandler) { stopTogetherInternal() }
                        }
                    }
                }
            }

        client.connect(joinInfo, displayName.trim().ifBlank { getString(R.string.together_role_guest) })
    }
}

internal fun MusicService.joinTogetherOnline(
    code: String,
    displayName: String,
) {
    ensureScopesActive()
    val trimmedCode = code.trim()
    if (trimmedCode.isBlank()) {
        scope.launch(SilentHandler) {
            togetherSessionState.value =
                re.muwmix.yuma.together.TogetherSessionState.Error(
                    message = getString(R.string.invalid_code),
                    recoverable = true,
                )
        }
        return
    }

    scope.launch(SilentHandler) {
        togetherSessionState.value =
            re.muwmix.yuma.together.TogetherSessionState
                .JoiningOnline(trimmedCode)
    }

    ioScope.launch(SilentHandler) {
        stopTogetherInternal()
        configCollector.togetherIsOnlineSession = true

        val baseUrl =
            re.muwmix.yuma.together.TogetherOnlineEndpoint
                .baseUrlOrNull(dataStore)
        if (baseUrl == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_online_not_configured),
                        recoverable = true,
                    )
            }
            return@launch
        }

        val togetherToken =
            re.muwmix.yuma.BuildConfig.TOGETHER_BEARER_TOKEN
                .trim()
                .takeIf { it.isNotBlank() }
        if (togetherToken == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_token_missing),
                        recoverable = true,
                    )
            }
            return@launch
        }

        val api =
            re.muwmix.yuma.together
                .TogetherOnlineApi(baseUrl = baseUrl, bearerToken = togetherToken)
        val resolved =
            runCatching { api.resolveCode(trimmedCode) }
                .getOrElse { t ->
                    scope.launch(SilentHandler) {
                        togetherSessionState.value =
                            re.muwmix.yuma.together.TogetherSessionState.Error(
                                message = togetherOnlineErrorMessage(t),
                                recoverable = true,
                            )
                    }
                    reportException(t)
                    return@launch
                }

        val client =
            re.muwmix.yuma.together.TogetherClient(
                ioScope,
                clientId = getOrCreateTogetherClientId(),
                bearerToken = togetherToken,
            )
        configCollector.togetherClient = client
        configCollector.togetherClock =
            re.muwmix.yuma.together
                .TogetherClock()
        configCollector.togetherSelfParticipantId = null
        configCollector.togetherLastAppliedQueueHash = null

        configCollector.togetherClientEventsJob?.cancel()
        configCollector.togetherClientEventsJob =
            ioScope.launch(SilentHandler) {
                client.events.collect { event ->
                    when (event) {
                        is re.muwmix.yuma.together.TogetherClientEvent.Welcome -> {
                            configCollector.togetherSelfParticipantId = event.welcome.participantId
                            scope.launch(SilentHandler) {
                                val state = togetherSessionState.value
                                if (state is re.muwmix.yuma.together.TogetherSessionState.JoiningOnline) {
                                    val selfName = displayName.trim().ifBlank { getString(R.string.together_role_guest) }
                                    val initial =
                                        re.muwmix.yuma.together.TogetherRoomState(
                                            sessionId = resolved.sessionId,
                                            hostId = configCollector.togetherHostId,
                                            participants =
                                                listOf(
                                                    re.muwmix.yuma.together.TogetherParticipant(
                                                        id = event.welcome.participantId,
                                                        name = selfName,
                                                        isHost = false,
                                                        isPending = event.welcome.isPending,
                                                        isConnected = true,
                                                    ),
                                                ),
                                            settings = event.welcome.settings,
                                            queue = emptyList(),
                                            queueHash = "",
                                            currentIndex = 0,
                                            isPlaying = false,
                                            positionMs = 0L,
                                            repeatMode = 0,
                                            shuffleEnabled = false,
                                            sentAtElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime(),
                                        )
                                    togetherSessionState.value =
                                        re.muwmix.yuma.together.TogetherSessionState.Joined(
                                            role = re.muwmix.yuma.together.TogetherRole.Guest,
                                            sessionId = resolved.sessionId,
                                            selfParticipantId = event.welcome.participantId,
                                            roomState = initial,
                                        )
                                }
                            }
                            startTogetherHeartbeat(resolved.sessionId, client)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.RoomState -> {
                            applyRemoteRoomState(event.state)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.HostTransferred -> {
                            handleTogetherClientHostTransferred(event.transfer)
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.ControlRequested -> {
                            val joined =
                                togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                            if (configCollector.togetherAuthorityParticipantId == configCollector.togetherSelfParticipantId &&
                                joined?.roomState?.settings?.allowGuestsToControlPlayback == true
                            ) {
                                applyHostControl(event.request.action)
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.AddTrackRequested -> {
                            val joined =
                                togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                            if (configCollector.togetherAuthorityParticipantId == configCollector.togetherSelfParticipantId &&
                                joined?.roomState?.settings?.allowGuestsToAddTracks == true
                            ) {
                                applyHostAddTrack(event.request.track, event.request.mode)
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.JoinDecision -> {
                            if (!event.decision.approved) {
                                scope.launch(SilentHandler) {
                                    togetherSessionState.value =
                                        re.muwmix.yuma.together.TogetherSessionState.Error(
                                            message = getString(R.string.not_allowed),
                                            recoverable = true,
                                        )
                                }
                                ioScope.launch(SilentHandler) { stopTogetherInternal() }
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.ServerIssue -> {
                            Timber.tag("Together").w("server issue (online) code=${event.code.orEmpty()} message=${event.message}")
                            when (event.code) {
                                "GUEST_CONTROL_DISABLED" -> {
                                    showTogetherNotice(event.message, key = "GUEST_CONTROL_DISABLED")
                                    val joined =
                                        togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
                                    if (joined?.role is re.muwmix.yuma.together.TogetherRole.Guest) {
                                        togetherPendingGuestControl = null
                                        configCollector.togetherLastSentControlAction = null
                                        scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState, force = true) }
                                    }
                                }

                                "GUEST_ADD_DISABLED" -> {
                                    showTogetherNotice(event.message, key = "GUEST_ADD_DISABLED")
                                }

                                "HOST_OFFLINE" -> {
                                    showTogetherNotice(event.message, key = "HOST_OFFLINE")
                                }

                                else -> {
                                    scope.launch(SilentHandler) {
                                        togetherSessionState.value =
                                            re.muwmix.yuma.together.TogetherSessionState.Error(
                                                message = event.message,
                                                recoverable = true,
                                            )
                                    }
                                    ioScope.launch(SilentHandler) { stopTogetherInternal() }
                                }
                            }
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.HeartbeatPong -> {
                            val clock = configCollector.togetherClock ?: return@collect
                            clock.onPong(
                                sentAtElapsedMs = event.pong.clientElapsedRealtimeMs,
                                receivedAtElapsedMs = event.receivedAtElapsedRealtimeMs,
                                serverElapsedMs = event.pong.serverElapsedRealtimeMs,
                            )
                        }

                        is re.muwmix.yuma.together.TogetherClientEvent.Error -> {
                            scope.launch(SilentHandler) {
                                togetherSessionState.value =
                                    re.muwmix.yuma.together.TogetherSessionState.Error(
                                        message = event.message,
                                        recoverable = true,
                                    )
                            }
                            ioScope.launch(SilentHandler) { stopTogetherInternal() }
                        }

                        re.muwmix.yuma.together.TogetherClientEvent.Disconnected -> {
                            val current = togetherSessionState.value
                            if (current is re.muwmix.yuma.together.TogetherSessionState.Idle) return@collect
                            scope.launch(SilentHandler) {
                                val currentState = togetherSessionState.value
                                togetherSessionState.value =
                                    re.muwmix.yuma.together.TogetherSessionState.Error(
                                        message =
                                            if (currentState is re.muwmix.yuma.together.TogetherSessionState.Joined &&
                                                currentState.role is re.muwmix.yuma.together.TogetherRole.Guest
                                            ) {
                                                getString(R.string.together_host_left_session)
                                            } else {
                                                getString(R.string.network_unavailable)
                                            },
                                        recoverable = true,
                                    )
                            }
                            ioScope.launch(SilentHandler) { stopTogetherInternal() }
                        }
                    }
                }
            }

        val wsUrl =
            re.muwmix.yuma.together.TogetherOnlineEndpoint.onlineWebSocketUrlOrNull(
                rawWsUrl = resolved.wsUrl,
                baseUrl = baseUrl,
            )
        if (wsUrl == null) {
            scope.launch(SilentHandler) {
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Error(
                        message = getString(R.string.together_invalid_server_url),
                        recoverable = true,
                    )
            }
            ioScope.launch(SilentHandler) { stopTogetherInternal() }
            return@launch
        }

        client.connect(
            wsUrl = wsUrl,
            sessionId = resolved.sessionId,
            sessionKey = resolved.guestKey,
            displayName = displayName.trim().ifBlank { getString(R.string.together_role_guest) },
        )
    }
}

internal fun MusicService.leaveTogether() {
    ensureScopesActive()
    scope.launch(SilentHandler) {
        togetherSessionState.value = re.muwmix.yuma.together.TogetherSessionState.Idle
    }
    ioScope.launch(SilentHandler) { stopTogetherInternal() }
}

internal fun MusicService.updateTogetherSettings(settings: re.muwmix.yuma.together.TogetherRoomSettings) {
    val server = configCollector.togetherServer
    val onlineHost = configCollector.togetherOnlineHost
    if (server == null && onlineHost == null) return
    ioScope.launch(SilentHandler) {
        server?.updateSettings(settings)
        onlineHost?.updateSettings(settings)
    }
}

internal fun MusicService.approveTogetherParticipant(
    participantId: String,
    approved: Boolean,
) {
    val server = configCollector.togetherServer
    val onlineHost = configCollector.togetherOnlineHost
    if (server == null && onlineHost == null) return
    ioScope.launch(SilentHandler) {
        server?.approveParticipant(participantId, approved)
        onlineHost?.approveParticipant(participantId, approved)
    }
}

internal fun MusicService.kickTogetherParticipant(
    participantId: String,
    reason: String? = null,
) {
    val onlineHost = configCollector.togetherOnlineHost ?: return
    ioScope.launch(SilentHandler) {
        onlineHost.kickParticipant(participantId, reason)
    }
}

internal fun MusicService.banTogetherParticipant(
    participantId: String,
    reason: String? = null,
) {
    val onlineHost = configCollector.togetherOnlineHost ?: return
    ioScope.launch(SilentHandler) {
        onlineHost.banParticipant(participantId, reason)
    }
}

internal fun MusicService.transferTogetherHostOwnership(participantId: String) {
    val targetId = participantId.trim()
    if (targetId.isBlank() || targetId == configCollector.togetherHostId || targetId == configCollector.togetherSelfParticipantId) return
    val server = configCollector.togetherServer
    val onlineHost = configCollector.togetherOnlineHost
    val client = configCollector.togetherClient
    val joined = togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
    ioScope.launch(SilentHandler) {
        when {
            server != null -> {
                server.transferHostOwnership(targetId)
            }

            onlineHost != null -> {
                onlineHost.transferHostOwnership(targetId)
            }

            joined?.role is re.muwmix.yuma.together.TogetherRole.Host && client != null -> {
                client.transferHostOwnership(joined.sessionId, targetId)
            }
        }
    }
}

internal fun MusicService.requestTogetherControl(action: re.muwmix.yuma.together.ControlAction) {
    val client =
        configCollector.togetherClient ?: run {
            showTogetherNotice(getString(R.string.network_unavailable), key = "TOGETHER_CLIENT_MISSING")
            return
        }
    val state = togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined ?: return
    if (state.role !is re.muwmix.yuma.together.TogetherRole.Guest) return
    if (!state.roomState.settings.allowGuestsToControlPlayback) {
        Timber.tag("Together").i("control blocked locally (disabled) action=${action::class.java.simpleName}")
        showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_CONTROL_DISABLED_LOCAL")
        return
    }
    val now = android.os.SystemClock.elapsedRealtime()
    val lastAction = configCollector.togetherLastSentControlAction
    val lastAt = configCollector.togetherLastSentControlAtElapsedMs
    if (lastAction == action && now - lastAt < 350L) return
    configCollector.togetherLastSentControlAction = action
    configCollector.togetherLastSentControlAtElapsedMs = now

    val timeout = if (configCollector.togetherIsOnlineSession) 5000L else 2000L
    togetherPendingGuestControl =
        when (action) {
            re.muwmix.yuma.together.ControlAction.Play -> {
                TogetherPendingGuestControl(desiredIsPlaying = true, requestedAtElapsedMs = now, expiresAtElapsedMs = now + timeout)
            }

            re.muwmix.yuma.together.ControlAction.Pause -> {
                TogetherPendingGuestControl(desiredIsPlaying = false, requestedAtElapsedMs = now, expiresAtElapsedMs = now + timeout)
            }

            is re.muwmix.yuma.together.ControlAction.SeekToIndex -> {
                TogetherPendingGuestControl(
                    desiredIndex = action.index.coerceAtLeast(0),
                    requestedAtElapsedMs = now,
                    expiresAtElapsedMs =
                        now + timeout,
                )
            }

            is re.muwmix.yuma.together.ControlAction.SeekToTrack -> {
                TogetherPendingGuestControl(
                    desiredTrackId = action.trackId.trim().ifBlank { null },
                    requestedAtElapsedMs = now,
                    expiresAtElapsedMs = now + timeout,
                )
            }

            else -> {
                togetherPendingGuestControl
            }
        }
    client.requestControl(state.sessionId, action)
}

internal fun MusicService.requestTogetherAddTrack(
    track: re.muwmix.yuma.together.TogetherTrack,
    mode: re.muwmix.yuma.together.AddTrackMode,
) {
    val client = configCollector.togetherClient ?: return
    val state = togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined ?: return
    if (state.role !is re.muwmix.yuma.together.TogetherRole.Guest) return
    if (!state.roomState.settings.allowGuestsToAddTracks) {
        Timber.tag("Together").i("add blocked locally (disabled) mode=$mode trackId=${track.id}")
        showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_ADD_DISABLED_LOCAL")
        return
    }
    client.requestAddTrack(state.sessionId, track, mode)
}

internal suspend fun MusicService.handleTogetherHostEvent(
    event: re.muwmix.yuma.together.TogetherServerEvent,
    currentSettings: suspend () -> re.muwmix.yuma.together.TogetherRoomSettings,
) {
    when (event) {
        is re.muwmix.yuma.together.TogetherServerEvent.ControlRequested -> {
            val settings = currentSettings()
            if (!settings.allowGuestsToControlPlayback) return
            applyHostControl(event.request.action)
        }

        is re.muwmix.yuma.together.TogetherServerEvent.AddTrackRequested -> {
            val settings = currentSettings()
            if (!settings.allowGuestsToAddTracks) return
            applyHostAddTrack(event.request.track, event.request.mode)
        }

        is re.muwmix.yuma.together.TogetherServerEvent.ParticipantJoined -> {
            val participant = event.participant
            if (!participant.isHost && !participant.isPending) {
                togetherParticipantNames[participant.id] = participant.name
                showTogetherParticipantNotification(participant.name, joined = true)
            }
        }

        is re.muwmix.yuma.together.TogetherServerEvent.ParticipantLeft -> {
            val participantName =
                togetherParticipantNames.remove(event.participantId)
                    ?: return
            showTogetherParticipantNotification(participantName, joined = false)
        }

        is re.muwmix.yuma.together.TogetherServerEvent.HostTransferred -> {
            handleTogetherHostTransferred(event.participantId)
        }

        is re.muwmix.yuma.together.TogetherServerEvent.RoomStateReceived -> {
            if (event.state.hostId != configCollector.togetherHostId) {
                configCollector.togetherSelfParticipantId = configCollector.togetherHostId
                applyRemoteRoomState(event.state, force = true)
            }
        }

        is re.muwmix.yuma.together.TogetherServerEvent.Error -> {
            val current = togetherSessionState.value
            if (current is re.muwmix.yuma.together.TogetherSessionState.Idle) return
            togetherSessionState.value =
                re.muwmix.yuma.together.TogetherSessionState.Error(
                    message = event.message,
                    recoverable = true,
                )
            ioScope.launch(SilentHandler) { stopTogetherInternal() }
        }

        else -> {
            Unit
        }
    }
}

internal fun MusicService.markTogetherHostParticipant(
    state: re.muwmix.yuma.together.TogetherRoomState,
    hostId: String,
): re.muwmix.yuma.together.TogetherRoomState =
    state.copy(
        hostId = hostId,
        participants =
            state.participants.map { participant ->
                participant.copy(isHost = participant.id == hostId)
            },
    )

internal fun MusicService.handleTogetherHostTransferred(participantId: String) {
    configCollector.togetherAuthorityParticipantId = participantId
    if (participantId != configCollector.togetherHostId) {
        configCollector.togetherSelfParticipantId = configCollector.togetherHostId
    }
    scope.launch(SilentHandler) {
        when (val current = togetherSessionState.value) {
            is re.muwmix.yuma.together.TogetherSessionState.Hosting -> {
                val roomState = current.roomState?.let { markTogetherHostParticipant(it, participantId) }
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Joined(
                        role =
                            if (participantId == configCollector.togetherHostId) {
                                re.muwmix.yuma.together.TogetherRole.Host
                            } else {
                                re.muwmix.yuma.together.TogetherRole.Guest
                            },
                        sessionId = current.sessionId,
                        selfParticipantId = configCollector.togetherHostId,
                        roomState =
                            roomState
                                ?: re.muwmix.yuma.together.TogetherRoomState(
                                    sessionId = current.sessionId,
                                    hostId = participantId,
                                ),
                    )
            }

            is re.muwmix.yuma.together.TogetherSessionState.HostingOnline -> {
                val roomState = current.roomState?.let { markTogetherHostParticipant(it, participantId) }
                togetherSessionState.value =
                    re.muwmix.yuma.together.TogetherSessionState.Joined(
                        role =
                            if (participantId == configCollector.togetherHostId) {
                                re.muwmix.yuma.together.TogetherRole.Host
                            } else {
                                re.muwmix.yuma.together.TogetherRole.Guest
                            },
                        sessionId = current.sessionId,
                        selfParticipantId = configCollector.togetherHostId,
                        roomState =
                            roomState
                                ?: re.muwmix.yuma.together.TogetherRoomState(
                                    sessionId = current.sessionId,
                                    hostId = participantId,
                                ),
                    )
            }

            is re.muwmix.yuma.together.TogetherSessionState.Joined -> {
                togetherSessionState.value =
                    current.copy(
                        role =
                            if (current.selfParticipantId == participantId) {
                                re.muwmix.yuma.together.TogetherRole.Host
                            } else {
                                re.muwmix.yuma.together.TogetherRole.Guest
                            },
                        roomState = markTogetherHostParticipant(current.roomState, participantId),
                    )
            }

            else -> {
                Unit
            }
        }
    }
}

internal fun MusicService.handleTogetherClientHostTransferred(transfer: re.muwmix.yuma.together.HostTransferred) {
    val participantId = transfer.participantId
    handleTogetherHostTransferred(participantId)
    val client = configCollector.togetherClient ?: return
    if (participantId != configCollector.togetherSelfParticipantId) return
    startTogetherAuthorityBroadcast(transfer.sessionId, participantId, client)
}

internal fun MusicService.startTogetherAuthorityBroadcast(
    sessionId: String,
    participantId: String,
    client: re.muwmix.yuma.together.TogetherClient,
) {
    configCollector.togetherBroadcastJob?.cancel()
    configCollector.togetherBroadcastJob =
        ioScope.launch(SilentHandler) {
            while (configCollector.togetherClient === client && configCollector.togetherAuthorityParticipantId == participantId) {
                val state = buildTogetherRoomState(sessionId = sessionId, hostId = participantId)
                client.sendRoomState(state)
                kotlinx.coroutines.delay(TogetherPlaybackSync.BroadcastIntervalMs)
            }
        }
}

internal fun MusicService.startTogetherHeartbeat(
    sessionId: String,
    client: re.muwmix.yuma.together.TogetherClient,
) {
    configCollector.togetherHeartbeatJob?.cancel()
    configCollector.togetherHeartbeatJob =
        ioScope.launch(SilentHandler) {
            var pingId = 0L
            while (configCollector.togetherClient === client) {
                val now = android.os.SystemClock.elapsedRealtime()
                client.sendHeartbeat(sessionId = sessionId, pingId = pingId++, clientElapsedRealtimeMs = now)
                kotlinx.coroutines.delay(2000)
            }
        }
}

internal suspend fun MusicService.stopTogetherInternal() {
    configCollector.togetherBroadcastJob?.cancel()
    configCollector.togetherBroadcastJob = null

    configCollector.togetherOnlineConnectJob?.cancel()
    configCollector.togetherOnlineConnectJob = null

    configCollector.togetherClientEventsJob?.cancel()
    configCollector.togetherClientEventsJob = null

    configCollector.togetherHeartbeatJob?.cancel()
    configCollector.togetherHeartbeatJob = null

    configCollector.togetherClock = null
    configCollector.togetherSelfParticipantId = null
    configCollector.togetherAuthorityParticipantId = null
    togetherParticipantNames.clear()
    configCollector.togetherLastAppliedQueueHash = null
    configCollector.togetherIsOnlineSession = false
    configCollector.togetherApplyingRemote = false
    configCollector.togetherSuppressEchoUntilElapsedMs = 0L
    configCollector.togetherLastAppliedRoomStateSentAtElapsedMs = 0L
    configCollector.togetherLastRemoteAppliedPlayWhenReady = null
    configCollector.togetherLastRemoteAppliedIndex = -1
    configCollector.togetherLastSentControlAtElapsedMs = 0L
    configCollector.togetherLastSentControlAction = null
    togetherPendingGuestControl = null

    try {
        configCollector.togetherClient?.disconnect()
    } catch (_: Exception) {
    }
    configCollector.togetherClient = null

    try {
        configCollector.togetherOnlineHost?.disconnect()
    } catch (_: Exception) {
    }
    configCollector.togetherOnlineHost = null

    try {
        configCollector.togetherServer?.stop()
    } catch (_: Exception) {
    }
    configCollector.togetherServer = null
}

internal fun re.muwmix.yuma.together.TogetherTrack.toMediaMetadata(): re.muwmix.yuma.models.MediaMetadata =
    re.muwmix.yuma.models.MediaMetadata(
        id = id,
        title = title,
        artists =
            artists.map { name ->
                re.muwmix.yuma.models.MediaMetadata
                    .Artist(id = null, name = name)
            },
        duration = durationSec,
        thumbnailUrl = thumbnailUrl,
        album = null,
        setVideoId = null,
        explicit = false,
        liked = false,
        likedDate = null,
        inLibrary = null,
    )

internal fun MusicService.getLocalIpv4Address(): String? =
    runCatching {
        java.net.NetworkInterface
            .getNetworkInterfaces()
            .toList()
            .asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<java.net.Inet4Address>()
            .map { it.hostAddress }
            .firstOrNull { it?.isNotBlank() == true && it != "127.0.0.1" }
    }.getOrNull()

internal fun MusicService.createTogetherCoordinator(): ServiceTogetherCoordinator =
    ServiceTogetherCoordinator(
        configCollector = configCollector,
        playerProvider = { player },
        delegate = object : ServiceTogetherCoordinator.Delegate {
            override fun getString(resId: Int): String = this@createTogetherCoordinator.getString(resId)
            override fun showTogetherNotice(message: String, key: String?) = this@createTogetherCoordinator.showTogetherNotice(message, key)
            override fun playNext(items: List<MediaItem>) = this@createTogetherCoordinator.playNext(items)
            override fun addToQueue(items: List<MediaItem>) = this@createTogetherCoordinator.addToQueue(items)
            override var suppressAutoPlayback: Boolean
                get() = this@createTogetherCoordinator.suppressAutoPlayback
                set(value) { this@createTogetherCoordinator.suppressAutoPlayback = value }
            override var currentQueue: Queue
                get() = this@createTogetherCoordinator.currentQueue
                set(value) { this@createTogetherCoordinator.currentQueue = value }
            override var queueTitle: String?
                get() = this@createTogetherCoordinator.queueTitle
                set(value) { this@createTogetherCoordinator.queueTitle = value }
            override fun getPendingGuestControl(): TogetherPendingGuestControl? = togetherPendingGuestControl
            override fun clearPendingGuestControl() { togetherPendingGuestControl = null }
        },
    )
