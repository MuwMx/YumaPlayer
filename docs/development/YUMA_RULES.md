# Yuma Rules

This document defines the mandatory engineering rules for YumaPlayer.

These rules apply to all contributions, whether written by human contributors or AI assistants.

If a rule conflicts with an implementation, the rule takes precedence.

---

## 1. Project Principles

- **No Shortcuts or Placeholders:** Never use `TODO`, `FIXME`, mock code, or temporary hacks as a final solution.
- **Single Source of Truth:** Every state or piece of data must have one unambiguous owner (StateFlow, Repository cache, or MediaSession).
- **Single Responsibility:** Classes, functions, and modules must have one clear responsibility.
- **Root Cause First (No Rushed Band-Aids):** Fix the underlying cause of an issue instead of introducing quick patches, workarounds, or symptom-level band-aids. If a defect requires an architectural fix, design and implement it from the root cause up (using device logs when needed), even if it takes longer.
- **No Duplicate Implementations:** Reuse existing abstractions, helpers, and components before creating new ones.
- **Fail Gracefully:** Errors must be mapped to structured UI states (`Error`), never swallowed silently or causing unhandled crashes.
- **File Length Limit:** Production source files should generally target under 250 lines. Large or multi-responsibility files must be decomposed into SRP-compliant subcomponents, coordinators, and state holders without compromising architecture (see §1.1 for split vs cohesion criteria).
- **New Responsibility = New File First (No Dump-Then-Split):** New responsibilities (screen, parser, provider, auth handler, animation driver, cache store, test suite) start in their own dedicated file/module from the first commit. Existing files receive only minimal wiring. Do not grow an existing file with a new responsibility and split it later.

### 1.1 Split Criteria (SRP, not line count)
- Split by reasons to change, not by ruler. Monolith = mixes auth, cache, parsing, UI-state or different lifecycles.
- Keep cohesive class untouched even at 250-350 lines if it owns one end-to-end process (transport + retries, scoring math, JNI bridge).
- Facade keeps old signatures, <100 lines, delegates to specialists. No ViewModel/DI rewrite on internal split.
- Single state owner. No shared MutableStateFlow/lists. Playlists request token from Session, never store it.
- Dependencies one-way only, no cycles.
- No micro-files for digit beauty. Never extract 10-line private method to `SomethingHelper.kt` or break one algorithm chain into 3-4 files.

### 1.2 Error Handling & Pipeline Integrity
- No silent drops in playback and queue pipelines: `if (items.isEmpty()) return`, empty `CoroutineExceptionHandler`, raw `runCatching { }.getOrNull()` / `getOrDefault` without state update are forbidden. Dropped error = infinite loader.
- Typed pipeline failures: resolvers and fetchers propagate `Result<T>` with typed cause (`StreamError` sealed: NoInternet, Timeout, SessionExpired, RateLimited, StreamNotFound, BotDetected, LoginRequired, CacheError, Unknown) or typed exception. Raw `Throwable` / `Exception` only at system boundary for logging via `reportException`.
- Explicit failure reaction: every service/queue failure ends deterministically — auto-skip to next playable, prompt user action (relogin, retry), or emit mapped UI error. No hanging states.
- Safe cache fallbacks: corrupt cache read purges damaged entry and falls back to network. No silent empty lists, no crash.

---

## 2. Architecture & Module Isolation

- **Strict Layer Inversion:** Inner domain packages (`:app` colocated domain packages, `:core` contracts) must never import outer UI/playback layers (`:app` `ui/`, `playback/`, `:designsystem`).
- **Feature Isolation:** UI flows inside `:app` cannot depend on each other directly (no screen-to-screen imports). Shared code belongs in `:core` or `:designsystem`. (A future `:feature:*` split is reserved, not real — see `MODULES.md` §6.)
- **UI Logic Separation:** Composable functions must not contain business logic. ViewModels coordinate UI state but must not implement business rules.
- **No Direct API Access from ViewModel:** ViewModels must interact with data strictly via UseCases or Repositories.
- **No Context in ViewModels:** Android `Context` objects must never be referenced inside ViewModel instances.

---

## 3. UI & Design System (YDS)

- **YDS Is the Source of Truth:** New UI components and screens must follow Yuma Design System. Do not introduce screen-specific design patterns unless they become part of YDS.
- **Use Yuma UI Kit:** Prefer Yuma UI Kit components over raw Material 3 components. Direct Material components should only be used when no Yuma equivalent exists or within Yuma UI Kit implementations.
- **No Material Dividers:** Never use `HorizontalDivider` or `VerticalDivider`. Separate content using spacing tokens and surface color contrast.
- **No Card-in-Card Nesting:** Never nest a `Card` inside another `Card`. Use surface elevation or container fills.
- **Glass Effect Restrictions:** Translucency and blur effects are permitted ONLY for Overlay surfaces (Player bar, Bottom Sheets, Dialogs), with the sole exception of the live backdrop in the expanded player.
- **No Hardcoded UI Values:** User-facing strings must reside in `strings.xml`. Colors, dimensions, spacing, typography, and shapes must use YDS tokens whenever available.

---

## 4. Jetpack Compose & State Management

- **Reusable UI Components are Stateless:** Reusable UI components must be stateless, receiving immutable state objects and emitting intent lambdas (`onClick: () -> Unit`).
- **State Hoisting:** Components expose state and callbacks instead of owning business state.
- **Explicit Lazy Layout Keys:** Every item in `LazyColumn`, `LazyRow`, and `LazyVerticalGrid` must define an explicit unique `key`.
- **Compose Stability:** UI state models should be immutable whenever practical. Use `@Immutable` or `@Stable` where appropriate. Collect flows using `collectAsStateWithLifecycle()`.
- **No State Mutation in Composition:** Side effects and state changes inside Composable functions are strictly prohibited.
- **No Prop Drilling & Deep Parameter Cascades:** Passing state, offsets, or callbacks through more than two intermediate Composable layers is strictly forbidden. Cohesive UI parameters must be encapsulated within a dedicated `@Stable` state holder class or supplied via a scoped `CompositionLocal`.
- **Phase-Isolated Recomposition Guard:** Continuously changing values (gesture deltas, scroll progress, animation fractions) must never be read directly in the composition body or passed as static dimension values (`Dp`, `Float`). Pass them as state holders or lambda providers (`() -> Float`) and consume them strictly inside the Draw or Layout phase (`Modifier.graphicsLayer`, `Modifier.drawWithContent`, or `Modifier.offset { ... }`).
- **Screen Coordinator (Wiring) Pattern:** Every decomposed screen or complex module must have a single top-level coordinator (`*Screen.kt` or `*Wiring.kt`). The coordinator is exclusively responsible for UDF state collection (`collectAsStateWithLifecycle`), launching side-effects (`*Effects.kt`), and preparing event handlers.
- **No Infrastructure Leaks in Leaf UI:** Passing infrastructure objects (`NavController`, `PlayerConnection`, `CoroutineScope`, `MenuState`, or `ViewModel`) into leaf items (`LazyItemScope.*Row`, `*Item`, small cards) is strictly forbidden. Leaf components must be pure stateless layouts accepting domain data models and primitive click/action lambdas (`onClick`, `onMenuClick`).
- **Action & Media Context Encapsulation:** When a component requires more than 3–4 callbacks or shared infrastructure instances across sub-sections, encapsulate them into a dedicated `@Immutable data class` (e.g. `AlbumActions` or `HomeFeedMediaContext`).

---

## 5. Concurrency & Performance

- **Explicit Thread Dispatching:** Disk/Network I/O MUST use `Dispatchers.IO`. Heavy CPU calculations/parsing MUST use `Dispatchers.Default`.
- **Zero Main-Thread Blocking:** Blocking the main thread (`runBlocking`, synchronous I/O) is strictly forbidden.
- **ViewModel Scope:** All ViewModel coroutines must be launched within `viewModelScope` and properly handle cancellation.
- **Playback Authority:** Playback control must occur exclusively through AndroidX Media3 `MediaController`.

---

## 6. Code Hygiene & Security

- **No Unsafe Casts:** Avoid unchecked casts (`as`) unless correctness is guaranteed and documented.
- **Avoid `@Suppress`:** Do not suppress compiler warnings or lint checks without a documented reason.
- **No Secrets in Code:** Hardcoded API keys, tokens, or absolute local paths are strictly prohibited. Use `local.properties` / `BuildConfig`.
- **Code Shrinking Compatibility:** Types used by serialization, reflection, or code generation must remain compatible with R8/ProGuard (e.g. `@Serializable`, `@Keep`, or explicit keep rules).

---

## 7. Documentation

- **Keep Specs Updated:** Update documentation whenever architecture, APIs, workflows, or design rules change.
- **No Hidden Conventions:** Do not introduce undocumented conventions.
- **Centralized Decisions:** Long-term project decisions belong in `docs/`, not in pull request discussions or commit messages.
- **Doc Hygiene (Keep Entry Docs Lean):** Keep overview and onboarding docs concise with short pointers; place detailed rules, thresholds, and examples in topic docs under `docs/` and avoid duplicating rules across files.
- **Tried & Reverted:** When an approach is tried and reverted (for example due to lag, visual regression, or broken invariants), add a short note in the relevant doc stating what was tried, why it failed, and what replaced it, so agents do not retry dead ends.

---

## 8. Gestures, Custom Layouts & Effect Guardrails

- **Single-Root Screen Requirement:** Every screen Composable must have exactly one root layout container (`Scaffold` or `Box`). Placing toolbars (`TopAppBar`), dialogs, or overlay layers as sibling nodes outside the screen's root container is strictly prohibited (multi-root breaks parent `NavHost` measurement constraints and touch gesture dispatch).
- **Mandatory ScrollBehavior Wiring:** If a screen accepts a `scrollBehavior: TopAppBarScrollBehavior` parameter, it MUST be passed to the top bar (`TopAppBar(..., scrollBehavior = scrollBehavior)`). Dangling unattached scroll behavior parameters lock or desynchronize parent `nestedScroll` connections.
- **TopAppBar Alignment in Free-Form Screens:** On screens utilizing free-form overlays (e.g. `Box` with `LazyColumn` and `YumaMorphingHeader`), the `TopAppBar` must be placed inside the common root `Box` with explicit `Modifier.align(Alignment.TopCenter)` above the content lists.
- **BackHandler Cascading Hierarchy:** The top-level player `BackHandler` must never be disabled via child overlay flags (`!isLyricsVisible`, `!isOverlayVisible`). Back navigation must cascade strictly from top to bottom:
  1. Dismiss open modal overlays (lyrics, queue).
  2. Collapse the expanded player sheet.
  3. Allow navigation pop in the underlying screen stack.
  - *Exception (`PredictiveBackHandler`):* Interactive predictive-back gestures in `YumaPopupSheet` and `PlayerSheetPredictiveBackHandler` use `PredictiveBackHandler` to drive gesture progress while still preserving the top-to-bottom cascade and discrete visibility gating.
- **Custom Layout Trimming (Borders):** Clipping modifiers (`clipToBounds`, offset layout shifts) must be applied directly to the container that renders the border or background (`sheetBackground`), never to nested child content. In custom `layout { ... }`, the layout must report `constraints.maxWidth` to the parent to enforce boundaries.
- **Semantic Theme Tokens Only:** Never hardcode `Color.Black`, `Color.White`, or arbitrary hex codes for containers and text. Always use semantic design tokens (`surfaceContainerHighest`, `onSurface`, or YDS tokens) to ensure contrast in both light and dark themes.
- **No Duplicate Side-Effect Writers:** Never keep duplicate `LaunchedEffect` blocks writing to the same `MutableState`. Before adding or extending an effect, remove or refactor existing writers.
- **Single Source for UI Visibility:** Never pipe manual visibility callbacks (`onVisibilityChanged`) across composable layers if that state is already exposed by the ViewModel's UDF StateFlow. Read directly from the state source.
- **120fps Gesture Kinematics & Sheet Freeze Rules:**
  - **Draw Phase Isolation:** Never read continuous animation fractions (`queueFraction.value`, `lyricsFraction.value`, `fractionProvider()`) inside Composable function bodies (Composition phase). Read continuous values strictly inside `graphicsLayer { ... }` or `drawWithContent { ... }` (Draw phase).
  - **Discrete BackHandler Attachment:** Do not bind `BackHandler` to continuous floating-point thresholds (`fraction > 0.05f`) or place dynamic `BackHandler` inside child screens (`QueueScreen`, `LyricsColumn`). `BackHandler` (and `PredictiveBackHandler` in `YumaPopupSheet` / `PlayerSheetPredictiveBackHandler`) must be attached strictly to discrete `StateFlow` / visibility flags (`isQueueVisible`, `isLyricsVisible`, sheet visibility).
  - **Lazy List CompositingStrategy:** Never force constant `CompositingStrategy.Offscreen` during active swipe gestures. Use `CompositingStrategy.Auto` during drag (`fraction < 0.99f`), and switch to `Offscreen` only when resting statically at `fraction >= 0.99f` for edge fade masks.
  - **Isolated MatchParentSize Underlays:** Background styling with border shifts must be isolated to a dedicated underlay `Box(Modifier.matchParentSize().layout { placeRelative(-borderPx, 0) }.sheetBackground())`. Content composables (`QueueScreen`, `LyricsColumn`) render as siblings on top with standard `Modifier.fillMaxSize()`.
  - **Agent Freeze Policy:** AI agents are strictly forbidden from modifying or refactoring gesture kinematics, swipe physics, animation controllers, sheet layers, and player video surfaces (`UnifiedPlayerSheetV2`, `UnifiedPlayerSheetLayers`, `QueueScreen`, `LyricsColumn`, `YouTubeVideoSurface`, `ImmersiveVideoLayer`, `VideoCoverOverlay`, `VideoFrameSampler`) without explicit, direct user instructions.
- **Diff Cleanliness:** Zero trailing whitespace. Verify that any newly added modifier produces a verifiable layout or visual change before finalizing changes.
- **Zero-Remeasurement Kinematics:** Dynamic motion, sliding, collapsing, or docking of UI elements must never modify container layout constraints, bounds, or dimension multipliers (e.g. `height * factor`) during active interaction. All real-time movement must be purely transform-based via GPU-accelerated draw properties (`graphicsLayer { translationX/Y, scaleX/Y }`).
- **Deferred Routing & State Commits in Gestures:** Continuous touch gestures (swipes, drags) must remain entirely decoupled from structural navigation or heavy composition tree changes. Visual feedback during a gesture must be lightweight and isolated. Route changes, screen navigations, and heavy state commits are permitted exclusively upon gesture completion (`onDragEnd`, `onFling`).

---

## 9. Testing Strategy & Verification Tiers

- **Rule Compliance Before Implementation:** Before modifying any subsystem, agents must identify applicable rules in `YUMA_RULES.md` and ensure proposed changes do not contradict them. Introducing new UX behaviors or breaking existing invariants without explicit instructions is strictly prohibited.

- **Risk-Based Testing:** Tests must prevent silent regressions (data loss, cache corruption, broken queue, broken playback) without artificially slowing down iteration. Never generate tests merely to inflate metrics or test counts.

- **Mandatory Logic Coverage:** Automated unit tests are strictly required for:
  - **Cache & Storage:** Spans, byte ranges, `contentLength` preservation, key isolation (`stream_v2_*`), signature matching, Room migrations and queries.
  - **Playback & Queue State:** Track ordering, Media3 timeline mutations, source isolation, generation tokens, and race condition guards.
  - **Data & Parsing:** InnerTube parser contracts, API mapping, and typed failure propagation.
  - **Concurrency & Lifecycle:** Cancellation propagation, atomic StateFlow updates, and mutex synchronization.

- **UI & Motion Test Restrictions:**
  - **No Physics / Visual Tests:** Strictly forbidden to write unit tests for spring values (`dampingRatio`, `stiffness`), intermediate frame coordinates, jelly stretch factors, colors, or spacing. Motion quality and feel must be validated exclusively on a physical device.
  - **Behavioral Invariants Only:** Gesture and navigation state tests are permitted strictly for logical contracts:
    1. Active drag never triggers navigation before release.
    2. Release triggers target navigation exactly once.
    3. Cancel triggers zero navigations.
  - **No Subjective Timing Locks:** Do not encode subjective UX timing, animation thresholds, or gesture tuning constants into tests. Test timing and thresholds only when they protect functional correctness, concurrency safety, or explicit business requirements.

- **Verification Tiers (Gradle Execution Scope):**
  - **FAST (Default for minor edits & visual tuning):** Review diff and diagnostics. Skip Gradle by default for visual-only adjustments. Run the smallest relevant compile/test task if code correctness cannot be guaranteed by inspection alone.
  - **TARGETED (Required for completed subsystem logic):** Compile the smallest affected module or consumer needed to verify the change (e.g. `:designsystem:compileDebugKotlin`). Run only directly relevant test classes via `--tests "package.ClassName"`. Expanding scope to full project test suites is strictly forbidden.
  - **FULL (Release & High-Risk Core Refactoring):** Full build, R8 minification check, and physical device run. Never trigger FULL tier automatically after isolated changes.

- **Agent Verification Rules:**
  - When a test fails, determine whether the implementation or the test violates the intended contract. Update or remove a test only when its expected behavior is demonstrably obsolete. Never weaken or delete a valid regression test merely to make the suite pass.
  - Do not re-run expensive Gradle tasks if the underlying source code was not modified.
  - Always report explicitly: what was verified via CLI, what was skipped, and what requires physical device testing.

---
## 10. Performance, GPU & Media Guardrails

> Canonical source for Lazy layout (`key` + `contentType` + `LazyLayoutPrefetchStrategy`), thread dispatch (§5: `Dispatchers.IO` / `Dispatchers.Default`, no `runBlocking`), and 120fps/GPU rules. Other documents reference this section instead of duplicating it.

### 10.1 Memory, Assets & Buffers
- **Large `nodpi` Sprites & Assets:** Do not preload all PNGs via `remember { mapOf(...) }` as `ARGB_8888`. Decode lazily with `inSampleSize` sized to the slot's actual `dp * density` behind a bounded LRU cache (e.g. `YumaGlobalMascotOverlay.kt`: ~`46 MiB -> 1.4-6.6 MiB`).
- **ExoPlayer `DefaultLoadControl`:** Always set `setTargetBufferBytes(...)` explicitly for both primary and crossfade players (guideline: `8 MB` / `12 MB`); do not rely on default time limits without a byte cap.
- **Heavy Dictionaries & Caches (`kuromoji`):** Release in `App.onTrimMemory` on `TRIM_MEMORY_UI_HIDDEN`, `TRIM_MEMORY_BACKGROUND`, and low-RAM signals, before any early return on `memoryCache ?: return`.
- **Notification & `MediaSession` `BitmapLoader`:** Set `.memoryCachePolicy(CachePolicy.DISABLED)`, omit a separate `memoryCacheKey("notification:...")`, and copy to immutable `ARGB_8888` only when `config != ARGB_8888 || isMutable`. Set a shared `diskCacheKey` for HTTP/HTTPS URLs.
- **Image Sizing & Tiered Memory Trim:** Configure Coil `ImageLoader` with `Precision.INEXACT`, `allowRgb565(true)`, and an explicit target `size(...)` matching container bounds (never decode full-size 1200px bitmaps into 52dp list rows). Use `allowHardware(false)` for bitmap transformations. Memory cache scaling follows `AppImageLoaderFactory.resolveImageMemoryCachePercent()`: `0.08` on TV or low-RAM devices, `0.12` when `memoryClass <= 256`, `0.15` by default. Implement tiered cleanup in `Application.onTrimMemory`: `TRIM_MEMORY_BACKGROUND` → clear memory cache, `UI_HIDDEN` → trim to `1/4`, `RUNNING_LOW` → trim to `1/2`.

### 10.2 GPU, Offscreen Layers & Compose Tree
- **Hardware-Tiered Blur & Downscaling:** Runtime blur must be routed through the unified `BlurEffectCache` / `GlassBlurQuality` pipeline (`designsystem/src/main/kotlin/re/muwmix/yuma/ui/component/glass/BlurEffectCache.kt`, `GlassKit.kt`) and respect device GPU capability (`BlurQuality.LOW` / `GlassBlurQuality.LOW` by default on mid-range SoCs, `HIGH` restricted to flagship SoCs or `MEDIA_PERFORMANCE_CLASS >= S`). In `LOW` mode, downscale render buffers early (`>= 2f` radius → `2x`, `>= 32f` → `4x`) and disable multi-pass progressive/bleed effects. When blur is disabled (`disableBlur == true`, `radius <= 0.5f`, or API < S), `BlurEffectCache.get(...)` returns `null` so callers skip offscreen blur layers with zero active blur passes.
- **`CompositingStrategy.Offscreen`:** Do not keep enabled at rest for occasional transitions or masks (`HorizontalPager`, carousels, lists, `CoverMorphLayer`, `FadingEdge`, `MarqueeText`). Enable `Offscreen` strictly during active swipe/wipe transitions (`fraction > 0f`) and use `CompositingStrategy.ModulateAlpha` for item fades. Do not disable `Offscreen` for `BlendMode.DstIn` (such as `PlayerArtworkFade`), or the gradient renders as a black rectangle. Isolate continuously animating nodes (equalizers, canvas visualizers, active covers) inside clipped `RenderNode` / `graphicsLayer` boundaries so they do not invalidate sibling glass surfaces.
- **Full-Screen Blurs & `glassRoot`:** Always pass `isActive = { ... }` to every `Modifier.glassRoot(...)`. Do not render static `PlayerBlurBackdrop` beneath a fully opaque `CanvasLiveBlurLayer` (`alpha >= 0.995f`), and do not draw a sharp image beneath an opaque `GlassPillBackground` (keep `blurDisabled` / `API < 31` as the fallback).
- **Content Occlusion & Refresh Rate Gating:** Expose a global `LocalAppContentObscured` state (`derivedStateOf { playerSheetProgress > 0.001f }`). While obscured or in background (`Lifecycle.State < STARTED`), pause all underlying background animations, shaders, and high-refresh-rate (`120Hz`) requests. Background ambient shaders must tick at `<= 30Hz` (`33ms`).
- **Hidden Tree Beneath Full Player:** Never read high-frequency states (`playerUiState`, `playbackState`, `isPlaying`, `error`) at the top of `ScaffoldShell`; push subscriptions down into leaf scopes (`PlayerOverlayScope`, `MascotOverlayScope`). When `LocalAppContentObscured == true`, apply `Modifier.clearAndSetSemantics {}` to the background `NavigationHost` and obscured toolbar.
- **Zero-Recomposition Top-Level State & Insets:** Never read rapidly changing playback states (`isPlaying`, `mediaMetadata`, `currentPosition`) or `currentBackStackEntryAsState()` directly inside top-level screen bodies (`HomeScreen`). Pass state down as stable lambda providers (`() -> T`). Use `systemBarsIgnoringVisibility` / `statusBarsIgnoringVisibility` with `@NonRestartableComposable` for layout padding instead of live animating `WindowInsets.systemBars`.
- **Zero-Allocation Draw & Monotonic Playback Clock:** Never allocate `Paint`, `Path`, `Brush`, or `Shader` inside `onDraw` — cache them in `drawWithCache` or quantized caches. Extrapolate seekbar and synced lyrics positions from monotonic clock deltas (`elapsedRealtime` / `currentAnimationTimeMillis * speed`) rather than polling `player.currentPosition` every frame.

### 10.3 Player Lifecycle, Skips & Visual Transitions
- **Canvas `ExoPlayer`:** Do not wrap `rememberCanvasPlaybackController(...)` in an `if` gated on sheet open/close (`>= 0.995f` / `<= 0.005f`). Keep the controller at a stable scope with immediate pause/`stop()`/`clearVideoSurface()` on collapse and deferred `release()` after an idle timeout (`45s`).
- **No Quality Downgrades as Quick Fixes:** Do not lower Canvas video resolution or bitrate (`setMaxVideoSize` / `setMaxVideoBitrate`) or degrade mascot/artwork sharpness to bypass architectural slowdowns; remove unnecessary recreations, GC churn, and offscreen layers first.
- **Rapid Skips:** Defer heavy side effects (`YouTubeVideoSession`, video decoder, `Crossmix` analysis, full-screen blur, and theme recomputation) behind a settle debounce or carousel scroll-end signal so intermediate tracks do not trigger a `c2.qti.avc.decoder` storm or GC pauses.
- **Frame & Artwork Retention:** Keep displaying the current artwork or last valid frame until `onRenderedFirstFrame` (video/Canvas) or the next cover finishes loading, without flashing the mascot placeholder. Show the placeholder only when no URL exists or loading actually fails.

### 10.4 Network, Resolvers & Logging
- **Expected Network Errors & Misses:** Do not route expected misses (`Could not find format url`, `BetterLyricsTransientException` with `401`/`429`/`5xx`, `get_transcript`) through `reportException()` or `printStackTrace()` to `System.err`. Log via `Timber.d` while preserving `TransientFailure` classification so temporary failures are not stored in the long `negativeCache`.
- **Request Deduplication:** Cache and deduplicate in-flight `base.js` requests (`PlayerScriptClient`) and repeated `albumId` / empty misses in `AppleMusicProvider` within a single search and session.
- **Lyrics Providers:** Always filter through `provider.isEnabled(context)` in `orderedProviders()`.

### 10.5 Lazy Layouts, Compose Stability & Draw Phase
- **Lazy List Prefetch & Typing:** Every `LazyColumn`, `LazyRow`, and `LazyVerticalGrid` must define an explicit unique `key` per item and a `contentType`. Horizontal carousels (`LazyRow`) must configure `LazyLayoutPrefetchStrategy(nestedPrefetchItemCount = 4)` (and `6` for grids) to prevent frame drops during fast vertical scrolling.
- **Compiler-Level Stability:** `compose_compiler_config.conf` (repo root, wired into `app/build.gradle.kts` and `designsystem/build.gradle.kts`) pins stability for standard collections (`List`/`Map`/`Set`/`Collection`), `MediaItem`, `ImageRequest`, and domain/DB models. Extend the config when stable models cross composition boundaries instead of scattering `@Stable`.
- **Draw-Phase State Reads:** Read continuous 60/120Hz progress values (scroll, swipes, seekbar, accent color blending) strictly via lambdas (`() -> Float` / `() -> Color`) inside `graphicsLayer {}`, `drawBehind`, or `Canvas` — never during Composition.

### 10.6 Baseline Profile
- **Generated Profiles:** Keep `app/src/fossMobileArm64{Profile,Release}/generated/baselineProfiles/{baseline-prof,startup-prof}.txt` committed in git (with `automaticGenerationDuringBuild = false` and `saveInSrc = true`, builds lose AOT rules for Compose/Media3/Coil without them). Regenerate after major library upgrades or substantial player/startup changes.

---

## 11. Target Standard (NOT IMPLEMENTED — TODO)

> None of the APIs or mechanisms in this section exist in the codebase yet. Do not reference them in implementation, specs, or reviews; treat them as future direction only.

- **Centralized `AppMemory`:** Shared caches (artwork palettes, `BlurEffectCache`, `RuntimeShader`) deduplicate concurrent in-flight requests and shrink or clear centrally on `onTrimMemory`.
- **Unified `WindowRecomposer` `durationScale`:** Compose animations and custom frame loops (`withFrameNanos`, tickers) respect system `ANIMATOR_DURATION_SCALE` and stop completely when paused or off-screen.
- **Adaptive `settle-omega` Kinematics:** Accumulate sub-threshold high-refresh drag deltas and derive release stiffness from velocity in the player sheet.
- **Conditional Placement Instead of `alpha = 0f`:** Gate heavy hidden branches via `derivedStateOf` and skip `placeable.place(...)` below the visibility threshold (`0.01f`).
- **Quantization & Pre-Allocation of Expensive Objects:** Bucket `RenderEffect` blur radii (`0.5 / 1 / 2 / 4 px`), cache `RuntimeShader` instances per surface, and pre-allocate or cache animated `RoundedCornerShape` instances.

---

## 12. Logging & Live Verification

### 12.1 Log Severity Levels (`Timber` / `Log` / `logcat`)

| Level | Use for |
| :--- | :--- |
| **`ERROR`** | Flow-breaking or UI-surfaced failures: decoder/audio errors, unhandled stream failure, fatal crashes. |
| **`WARN`** | Recoverable anomalies: retry/fallback trigger, stale prefetch dropped, unexpected response shape. |
| **`INFO`** | Lifecycle milestones: screen/home/search loaded, stream resolved, source/fallback switch. |
| **`DEBUG`** | Expected non-blocking misses (missing cover/lyrics, expected `401`/`429`/`5xx` prior to fallback) so `ERROR` logs stay clean. |

### 12.2 Live Run Verification Discipline
A live device/playback/network check counts as verified only when the target event appears in a fresh `logcat` tail captured after a clean marker or reset timestamp (e.g. `logcat -c` or a recorded start marker), plus a screenshot for visual changes. Never extrapolate from stale logs or compile-only checks.
