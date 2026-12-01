# YumaPlayer Module Directory & Dependency Graph

This document serves as the official reference for the modular structure of YumaPlayer. It defines module categories, layer responsibilities, and explicit dependency rules to maintain architectural integrity and prevent circular dependencies.

---

## 1. Module Design Principles

- **Single Responsibility:** Each module has a focused purpose and encapsulates a single logical domain or subsystem.
- **Explicit Interfaces:** Modules communicate only through exposed domain interfaces or public API surfaces.
- **Feature Isolation:** Feature modules must remain strictly isolated from each other.
- **Centralized Core:** Shared business logic, domain entities, and common utilities belong in `:core:*`.
- **Acyclic Graph:** Circular dependencies between modules are strictly prohibited.

---

## 2. Architecture & Category Hierarchy

YumaPlayer consists of **22 Gradle modules** (SSoT: `settings.gradle.kts` — `:app`, `:designsystem`, `:database`, `:core`, `:core:innertube`, `:core:audio-dsp`, `:lyrics:*` ×6, `:spotifycore`, `:shazamkit`, `:canvas`, `:lastfm`, `:flaccore`, `:addons`, `:moriextractor`, `:morideobfuscator`, `:morideobfuscator-quickjs`, `:cipher-api`). Dependencies point inward toward shared core abstractions. There are no `:feature:*`, `:service:*`, `:core:model`, `:core:domain`, `:core:data`, or `:data` modules — those names are reserved for a possible future split (see §6).

```
                 ┌──────────────┐
                 │    :app      │ (Composition Root: UI, playback, domain, DI)
                 └──────┬───────┘
                        │
 ┌──────────────────────┼──────────────────────────────────┐
 ▼                      ▼                                  ▼
┌──────────────┐ ┌──────────────┐ ┌───────────────────────────────────────┐
│:designsystem │ │  :database   │ │ Integrations & Lyrics                 │
│ (YDS tokens, │ │ (Room, v39)  │ │ (:lyrics:* ×6, :spotifycore,          │
│  UI Kit)     │ │              │ │  :shazamkit, :canvas, :lastfm,        │
└──────────────┘ └──────────────┘ │  :flaccore, :addons)                  │
                                  └───────────────────┬───────────────────┘
                                                      ▼
                          ┌────────────────────────────────────────────┐
                          │  :core + :core:innertube + :core:audio-dsp │
                          │   (shared logic, InnerTube API client,     │
                          │    playback DSP/math, packed models)       │
                          └──────────────────────┬─────────────────────┘
                                                 ▼
                          ┌────────────────────────────────────────────┐
                          │            Low-Level Data Engines          │
                          │  (:moriextractor, :morideobfuscator,       │
                          │   :morideobfuscator-quickjs, :cipher-api)  │
                          └────────────────────────────────────────────┘
```

---

## 3. Module Categories & Responsibilities

### 📱 Application Root
- **`:app`**
  - **Responsibility:** Application entry point, Hilt composition root (`di/AppModule.kt`, `di/NetworkModule.kt`, `di/RepositoryModule.kt`), navigation graph, all Compose screens (`ui/screens/`, `ui/player/player_0/`), background playback subsystem (`playback/MusicService.kt` coordinator + subsystem holders under `playback/audio/`, `engine/`, `session/`, `host/`, resolvers, queue orchestrator, `discord/`, `history/`), colocated domain packages (UseCases, repositories under `artist/`, `search/`, `library/`, `spotify/`, …), and ViewModels.
  - **Rule:** Composition root. No other module may depend on `:app`.

### 🎨 Design System
- **`:designsystem`**
  - **Responsibility:** YDS tokens (`ui/settings/SettingsDimensions.kt`, `ui/settings/SettingsAnimations.kt`, `ui/theme/YdsInsets.kt`, `ui/theme/YumaTheme.kt` / `LocalYumaColors`), primitive modifiers (`ui/theme/YumaModifiers.kt`: `yumaGlassCard`, `yumaClickable`, `yumaSegmentPosition`), and the Yuma UI Kit (`ui/component/`: preferences, `YumaMorphingHeader`, `FloatingNavigationToolbar`, `GlassScaffold`, shimmer placeholders, `YumaHaptics`).
  - **Rule:** Pure UI, no business logic, no dependency on `:app` or `:database`.

### 💾 Persistence
- **`:database`** (`namespace moe.rukamori.archivetune.database`, Room `CURRENT_VERSION = 39`; SSoT: `MusicDatabase.kt`)
  - **Responsibility:** Room facade (`db/MusicDatabase.kt`), `db/entities/`, KSP schema snapshots (`schemas/`).
  - **Rule:** Entities must not leak into Composables unmapped (known debt, see `LEGACY_WARNING.md` §B6).

### 🔌 Integrations & Extensions
- **`:lyrics:*`** — 6 standalone providers: `:lyrics:lrclib`, `:lyrics:kugou`, `:lyrics:simpmusic`, `:lyrics:betterlyrics`, `:lyrics:unison`, `:lyrics:youlyplus`. Each implements the shared domain provider contract.
- **`:spotifycore`** — Spotify metadata, sync helpers, and video-loop asset pipeline inputs.
- **`:shazamkit`** — Audio recognition engine integration.
- **`:canvas`** — Resolves video artwork metadata/URLs (source selection across BetterLyrics, Apple Music with dynamic web token, and TIDAL with injected app token; rendering and nested settings screen under `settings/appearance/canvas` live in `:app`; Wi-Fi-only policy and Spotify provider are explicitly excluded from this stage).
  - Canvas rendering in `:app` is organized under `ui/player/canvas/`: `network/` owns HTTP transport, cache access and media-source construction; `playback/` owns the player, source preparation, lifecycle synchronization and stall detection; `ui/` owns the Compose rendering entry point. Metadata providers remain in `:canvas`; disk-cache persistence remains outside these playback components.
- **`:lastfm`** — Scrobbling integration and metadata synchronization.
- **`:flaccore`** — Lossless FLAC domain (`FlacConfig`, `FlacKvStore`, `qbdlx/`: `QbdlxSigner`, `QbdlxCredentialStore`, `QbdlxPoolProvider`, `QbdlxQobuzSource`, `streaming/` resolvers). Implemented via `FlacConfigImpl` / `FlacKvStoreImpl` in `:app` (`lossless/`).
- **`:addons`** — JS streaming addon runtime and repository manager (`AddonModels`, `BitChordIndexLoader`, `SharedCalls`, `QuickJsAddonRuntime`, `AddonManager`). Executes external streaming modules in a sandboxed QuickJS runtime with bounded TTL caching, integrating dynamic resolvers into `FlacStreamRegistry`.

### ⚙️ Core Infrastructure
- **`:core`** — Shared pure-Kotlin logic: `core/common/math/` (`lerp3`, palette/color/image math), `core/model/packed/` models.
- **`:core:innertube`** — InnerTube API client for YouTube Music (`InnerTube.kt`, `YouTube.kt` facade, `utils/`, `pages/`, `models/`, `proxy/`).
- **`:core:audio-dsp`** (`namespace moe.rukamori.archivetune.audiodsp`, Android library, deps: `media3-common`/`media3`, `org.json`, `timber`, `kotlinx-coroutines-core` only) — Playback DSP single home: models (`AutomixModels`, `TrackAnalysisResult`, `FloatChunkList`), planner + math (`TransitionPlanner`, `MusicServiceCrossfadeMath`), constants (`CrossfadeConstants`), Media3 DSP (`DjFilterAudioProcessor`), forwarding set (`DualForwardingPlayer`, `PlayerRole`, role holder, `shouldUseLegacyPath`), deck interfaces (`AudioDeck`, `DeckController`), config/store DTOs (`CrossfadeConfig`, `CrossfadeTarget`, `AnalysisStore`).
- **Responsibility:** Shared domain abstractions, common models, and application-wide utilities.
- **Rule:** Single source of truth for shared contracts; `:core` stays free of Android UI imports. Playback DSP lives only in `:core:audio-dsp` — no DSP/math duplicates in `:app` (only typealias-compat shims where noted); no `:database`, Hilt-app, DataStore-keys, or Compose imports in `:core:audio-dsp`.

### 🛠️ Low-Level Engines
- **`:moriextractor`** — Media extraction engine and stream link resolution utilities.
- **`:morideobfuscator`** — Low-level code execution engine for decoding streaming signatures.
- **`:morideobfuscator-quickjs`** — QuickJS-backed runtime for `:morideobfuscator`.
- **`:cipher-api`** — Shared cipher/deobfuscation contract interfaces.
- **Rule:** Isolated data components. Independent of Android UI and upper layers.

---

## 4. Layer Dependency Rules

| Category / Layer | Allowed Dependencies | Forbidden Dependencies |
| :--- | :--- | :--- |
| **Application Root** (`:app`) | `:designsystem`, `:database`, `:core`, `:core:innertube`, `:core:audio-dsp`, Integrations, `:lyrics:*`, low-level engines | None (Root container) |
| **Design System** (`:designsystem`) | Design/token dependencies only | `:app`, `:database`, business logic, data sources |
| **Persistence** (`:database`) | Internal Room/KSP dependencies only | `:app`, `:designsystem`, network clients |
| **Integrations & Lyrics** | `:core` (+ `:database`/`network` only via domain interfaces where applicable) | `:app`, `:designsystem`, direct dependencies between independent integration modules |
| **Core Infrastructure** (`:core`, `:core:innertube`, `:core:audio-dsp`) | `:core:audio-dsp` → `media3`, `org.json`, `timber`, `coroutines` only; `:core:innertube` → `:moriextractor`, `:morideobfuscator` | `:app`, `:designsystem`, `:database`, Integrations, `:lyrics:*`, Hilt-app, DataStore-keys, Compose |
| **Low-Level Engines** | Internal utility dependencies only | Higher-level modules (`:core`, `:app`, etc.) |

---

## 5. Anti-Patterns & Enforcement Rules

1. **Cross-Provider / Cross-Feature Imports:** Direct imports between `:lyrics:*` submodules or between distinct `:feature:*` modules are forbidden. Shared functionality must be hoisted to `:core:*`.
2. **Circular Dependencies:** Module A depending on Module B while Module B depends on Module A is strictly blocked at the build system level.
3. **Leaky Integration Models:** Exposing third-party DTOs or network response models directly to UI features instead of mapping them through Domain models defined in `:core:*`.
4. **Shared Utility Duplication:** Common utilities, models, or helpers must not be duplicated across modules. Shared functionality belongs in `:core:*`.
5. **Playback DSP Outside `:core:audio-dsp`:** Crossfade math/planner (`TransitionPlanner`, `MusicServiceCrossfadeMath`, `CrossfadeConstants`), `DjFilterAudioProcessor`, and the dual-player forwarding set must not be duplicated or reimplemented in `:app` — `:app` keeps only orchestration (`MusicService`, deck impl, DataStore mapping).

---

## 6. Reserved Target Names (Not Real Modules)

The names `:feature:*`, `:service:*` (e.g. `:service:playback`), `:core:model`, `:core:domain`, `:core:data`, `:core:network`, `:core:database`, and `:data` do **not** exist in `settings.gradle.kts`. They describe a possible future split (UI features, playback service, domain/data layers) and must not be referenced as real dependency targets in code or new docs. Until the split happens, their responsibilities live inside `:app` (screens, `playback/`, colocated domain packages) and `:core` / `:core:innertube` / `:database`.
