# EDGE_CASES — Playback and Network Boundary Scenarios (Happy Path Is Forbidden)

**Status:** Mandatory.
**Purpose:** Agents must design from failure, not from the ideal scenario.
**Global rule:** Every failure maps to `UiState.Error` or a structured domain error. Empty `catch` blocks, `null` instead of an error, crashes, and infinite `Loading` are forbidden (`YUMA_RULES.md`).

---

## 1. Network and Streaming Sources

| Case | Trigger | Expected behavior |
| :--- | :--- | :--- |
| 403 / 401 from InnerTube / Spotify | Expired cookie, revoked `sp_dc`, rotated signature | Single token refresh under mutex (ADR-011) with exactly one retry. On repeated 403, emit `Error` with a "Re-login" action and zero network spam |
| 429 Too Many Requests | Frequent URL resolves, N+1 like requests | Exponential backoff plus batching (Spotify chunks of up to 50 URIs via `SyncUtils`). Looped retries without delay are forbidden |
| Mid-stream network drop | Tunnel, Wi-Fi to LTE handover, VPN flap | Cancel the stale job, show buffering with a retry button. On reconnect, resume the stream instead of restarting the queue |
| Cast handoff / proxy resolution | Cast queue conversion or proxy request requires resolving a playback URL | Media3's synchronous item converter returns a LAN proxy URL without network resolution; the proxy resolves and opens upstream media on `Dispatchers.IO`. Log upstream resolution failures and return a gateway error; never block the main thread or send an unresolved media ID to the receiver |
| Cast with dual-deck playback | Crossfade or crossmix promotes a different local ExoPlayer during an active Cast session | Keep the CastPlayer as the service's stable player; switch its local-player delegate to the active deck instead of replacing the CastPlayer wrapper. Cancel or defer local dual-deck transitions while connected so a secondary ExoPlayer cannot resume phone audio |
| Empty / malformed JSON | Provider-side API change | Parser returns `Result.failure`; UI shows `Empty` or `Error`; logs contain no PII |
| Empty ArtistItems screen | Shelf header navigation / YouTube InnerTube browse change | Diagnostic trace `ArtistItemsTrace` logs navigation parameters, ViewModel filter counters, and response branches/rejections without PII |

## 2. Playback Fallback (FLAC to Opus / AAC)

| Case | Trigger | Expected behavior |
| :--- | :--- | :--- |
| FLAC resolve exceeds 10000ms or returns 404 | No lossless source, empty qbdlx token | Silent fallback to high-bitrate YouTube Music (Opus / AAC); `PlaybackSource` stays consistent in `MediaSession`; UI does not flicker |
| User has no FLAC token | Empty Qobuz settings | qbdlx branch is disabled upfront through the lazy token provider, without blocking DataStore reads in the DI graph (ADR-009) |
| Forbidden | — | Holding UI in `Loading` during resolve, spawning parallel resolve jobs for one `songId`, or caching a failed URL in `StreamUrlCache` is forbidden |

## 3. Audio Focus and System Interruptions

| Case | Trigger | Expected behavior |
| :--- | :--- | :--- |
| Transient call / assistant | `AUDIOFOCUS_LOSS_TRANSIENT` | Pause with position retained; resume on focus return only if playback was active before the interruption (owned by `MediaSession`, never by a ViewModel flag) |
| Parallel media / navigation prompts | `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` | Duck volume without pausing the queue |
| Permanent focus loss / headset disconnect | `AUDIOFOCUS_LOSS`, `ACTION_AUDIO_BECOMING_NOISY` | Full pause; notification and widget stay synchronized through `MediaController` |
| Forbidden | — | Driving pause directly from a Composable or duplicating `isPlaying` outside `MediaSession` is forbidden |

## 4. Input Debouncing and Sheet Gestures

| Case | Trigger | Expected behavior |
| :--- | :--- | :--- |
| Double / triple track taps | Rapid taps under 300ms | Debounce the intent; keep exactly one active load job per screen inside `viewModelScope` and cancel the stale one. Double stream starts are forbidden |
| Fast queue swipe / sheet drag | Continuous `fraction` sweep across 0.0–1.0 | Zero fraction reads in the composition phase; reads only inside `graphicsLayer` / `drawWithContent`. `BackHandler` reacts only to `isQueueVisible` / `isLyricsVisible` (ADR-010) |
| Shuffle or clear during playback | Shuffle pressed or queue cleared while a track plays | Player queue in `MediaSession` is the Single Source of Truth. UI only mirrors it; the current track index is never lost |
| Offline launch | No network at startup | Cached YT tracks play; FLAC-offline is labeled in development; sync actions are deferred without WorkManager spam |

## 5. Empty and Degraded States

- Empty playlist, history, or lyric result renders `UiState.Empty` with an explanation and a call to action, never a blank screen.
- No lyric provider reachable (all 6+ sources down: LRCLIB, Kugou, BetterLyrics, and others): show the plain unsynced text without karaoke highlighting; keep the failure in logs only.
- AI translation unavailable: show the source text without blocking the player.
- Last.fm / ListenBrainz scrobble unavailable: fire and forget, with no UI-thread retry.

## 6. Video Subsystem and Audio Session Boundaries

| Case | Trigger | Expected behavior |
| :--- | :--- | :--- |
| Codec overlap on rapid `+2` skip | User skips multiple tracks rapidly while a previous `YouTubeVideoSession` is still lingering | `YouTubeVideoSessions.acquire` immediately releases any other idle/lingering session (`users == 0 || pendingRelease != null`), and `YouTubeVideoSessions.release` skips the 1500ms `LINGER_MS` delay when `showing` has already moved to a newer session, preventing hardware `MediaCodec` exhaustion |
| `MusicVideoMatcher` UGC / remix filtering | Candidate search returns fan uploads, covers, remixes, slowed/reverb, or live edits | When `requireOfficialMusicVideo` is true, `MusicVideoMatcher.findBestMatch` accepts only `MUSIC_VIDEO_TYPE_OMV` (rejecting UGC and `MUSIC_VIDEO_TYPE_ATV` art tracks) and disqualifies variants via `DISQUALIFYING_VARIANT_PATTERNS` unless the source track itself is a non-original variant (`isNonOriginalVariantTitle`) |
| `VideoFrameSampler` failure / GPU stall | `PixelCopy` fails or stalls on a decoder `Surface` during 1500ms polling | `VideoFrameSampler` backs off after `BackoffAfter = 3` misses and switches to `TextureView.getBitmap(bitmap)` fallback for that surface after `GiveUpAfter = 4` misses; sampling runs only when globally visible, playing, `hasFrame`, and `slideOffset() > 0.95f` |
| `keepAliveForLiveBackdrop` while paused under overlays | Lyrics or queue sheet covers the player while `isBlurBackgroundEnabled` or `isLiveBackgroundEnabled` is active | `keepAliveForLiveBackdrop` keeps `YouTubeVideoSurface` mounted in expanded state (`slideOffset > 0.95f`) so live backdrop/blur remains warm; `isSamplingActive` only checks `isGlobalVisibleState`, `isPlayingState`, `hasFrame`, and `slideOffset() > 0.95f`, so 1500ms frame polling continues while playing behind an open lyrics/queue overlay with a live backdrop and stops only on pause or when the player is collapsed (or not globally visible / `!hasFrame`), while `DisposableEffect` calls `canvasGlassState?.discard()` on unmount |
| External EQ across crossfade / crossmix / automix | Deck handoff or `createIncoming` / `prepareNext` initializes a secondary `ExoPlayer` | Both `ExoDeckController.prepareNext` and `MusicService.createIncoming` copy `localPlayer.audioSessionId` via `setAudioSessionId(...)` before `prepare()`. On `promote()`, `rebindAudioEffectSession` skips closing/reopening `AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` when `oldSessionId == newSessionId`, keeping external EQs (e.g., Poweramp EQ) bound without dropout |
