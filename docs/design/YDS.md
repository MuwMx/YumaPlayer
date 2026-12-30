# Yuma Design System (YDS)

**Version:** 2.3  
**Revision Date:** 2026-12-17  
**Status:** Stable Foundation  

---

## 1. Philosophy

Yuma is a design system centered around music as the primary content. It establishes a strict set of constraints and rules to produce a lightweight, deep, and aesthetically cohesive interface.

The interface avoids generic, monolithic Material 3 templates with flat, continuous lists. Yuma's visual identity is built on segmented glass geometry, accented matte icon badges, breathable whitespace, and tactile micro-interactions.

---

## 2. Visual Language & Character

* **Calmness:** The interface never overwhelms the user or distracts from the listening experience.
* **Depth & Geometry:** Depth is established via subtle translucent surfaces (`glassBackground`) and a 0.7dp hairline outline (`glassBorder`, `SettingsDimensions.GlassBorderThickness`).
* **Soft Geometry:** Composite corner radii (22dp on outer group corners, 6dp on inner joints) visually unify distinct rows into a cohesive group.
* **Low Visual Noise:** Total elimination of divider lines (`Dividers`) in settings lists and selection sheets. Separation is achieved strictly through inter-row gaps (`SegmentGap = 3.dp`) and structural padding.
* **Physicality:** Every interactive element delivers tactile press feedback via a spring-animated scale down to `0.96f`.

---

## 3. Design Principles

1. **Hierarchy Through Scale:**
   * **Preference Rows:** Fixed minimum height of **72dp**.
   * **Primary Actions:** Recommended height of **56dp+**.
   * **Standard Interactive Controls:** Minimum touch target of **48×48dp**.
   * **Icon Badges:** Container size of **32dp / 46dp**.
2. **Segmented Glass Structure:** Settings rows and integration cards are composed as independent segmented glass buttons, grouped into functional blocks separated by `SegmentGap`.
3. **Surface Hierarchy (Strict Separation of Surfaces):**
   * **Solid Surfaces:** Opaque tonal containers (`surface`, `surfaceContainer`) for main content surfaces where translucency is unnecessary.
   * **Static Translucent Glass:** Translucent fill (`glassBackground`) + 0.7dp outline (`glassBorder`, `SettingsDimensions.GlassBorderThickness`) **strictly without backdrop blur**. Applied to segmented settings lists and cards. Modal bottom sheets and selection dialogs utilize elevated sheet surfaces (`sheetBackground` / `sheetSurfaceElevated`).
   * **Backdrop Blur Glass:** Background blur + tonal overlay. Applied **exclusively** to floating overlays (Bottom Player Bar, floating FAB, modal backdrops).
4. **Color Driven:** Dynamic Material 3 Expressive palette generation extracted from the current track's album art for accents, switch thumbs, and active indicators.
5. **No Divider Lines:** Divider lines are omitted in preference lists. Group boundaries are defined solely by card geometry and borders.

---

## 4. Foundations (Design Tokens)

All dimensions, paddings, and radii must be referenced directly from design tokens (`SettingsDimensions` / `SettingsAnimations` / `YdsInsets` in `:designsystem`, plus layout constants in `constants/Dimensions.kt`). Arbitrary hardcoded values are prohibited.

### Spacing
* **`SegmentGap` / `SegmentedItemGap`:** `3.dp` (inter-row gap within a segmented group; updated from `1.5.dp`)
* **`SectionSpacing`:** `12.dp` (spacing between independent preference groups)
* **`ScreenHorizontalPadding`:** `16.dp` (screen and card horizontal padding)
* **`ScreenBottomPadding`:** `24.dp` (bottom screen padding)
* **Shared Spacing Scale:** `SpaceXS` = `4.dp`, `SpaceS` = `8.dp`, `SpaceM` = `12.dp`, `SpaceL` = `16.dp`, `SpaceXL` = `24.dp`

### Radius

| Token | Value | Usage |
| :--- | :--- | :--- |
| **`SegmentedCornerSmall`** | `6.dp` | Inner joint corners between grouped rows (updated from `5.dp`) |
| **`RadiusS`** | `8.dp` | Compact badges, small chips |
| **`RadiusM`** | `12.dp` | Preference icon shapes, selected chips, small library items |
| **`RadiusL`** | `16.dp` | Standard cards, buttons, action chips |
| **`SegmentedCornerLarge`** | `22.dp` | Outer corners of first/last group rows and cards |
| **`DialogCornerRadius`** | `22.dp` | Modal dialogs (`YumaAlertDialog`, `Dialog.kt`) |
| **`RadiusXL`** | `24.dp` | Large containers, sheet inner lists (`BottomSheetListCornerRadius`) |
| **`BottomSheetCornerRadius`** | `28.dp` | Modal bottom sheets (`YumaPopupSheet`) |
| **`Max / Pill`** | `32.dp` / `CircleShape` | FAB, toggle badges, circular indicators |

### Colors, Borders & Alphas
* **`glassBackground`:** Static translucent matte fill for dark and light themes (no runtime blur shaders).
* **`glassBorder`:** `0.7.dp` subtle translucent outline (`SettingsDimensions.GlassBorderThickness`, updated from `0.5.dp`) for crisp hairline edge definition. Note: `0.5.dp` remains in use for switches (`SwitchBorderWidth = 0.5.dp`) and dialogs (`DialogBorderWidth = 0.5.dp`).
* **`sheetBackground` / `sheetSurfaceElevated`:** Primary-tinted opaque sheet container and elevated inner card surface in `YumaColorScheme`.
* **`AlphaDisabled`:** `0.38f` (standard disabled alpha, matching `SwitchDisabledAlpha = 0.38f` and `SliderDisabledAlpha = 0.38f`), whereas `YumaRowDisabledAlpha = 0.5f` applies to disabled sheet/menu rows.
* **`primaryContainer` / `primary`:** Dynamic accent color for active toggle pills, badges, and switch thumbs.
* **`Semantic Token Integrity`:** Design tokens must be selected by semantic purpose, not numerical equivalence. A token describing padding must not be reused for elevation, or a horizontal spacing token for an unrelated vertical gap, solely because their values match. Introduce a properly named token when no suitable semantic token exists. Avoid unnecessary global tokens for isolated component-specific values.
* **Tokenized & Pixel Art Theme (`YDS_PIXEL`):** Runtime material modes (`DEFAULT`, `STRICT_MONOCHROME`, `PASTEL_PIXEL`), `YumaDesignTokens`, pixel geometry primitives, hard shadows, and mascot overlay rules are documented in [YDS_PIXEL.md](YDS_PIXEL.md).
---

## 5. Settings & Preferences (Pattern: Glass Segmented Rows)

### 5.1 Preference Group Anatomy

Each row within a group is an **independent glass card** (`Modifier.yumaGlassCard`), rather than an item inside a single shared container.


┌─────────────────────────────────────────────────────────┐  ◄── Top Corners: 22dp (SegmentedCornerLarge) | Top Alpha: 0.20f
│  [Badge]  Title & Description                 [Control] │
└─────────────────────────────────────────────────────────┘  ◄── Bottom Corners: 6dp (SegmentedCornerSmall) | Bottom Alpha: 0.08f
▲
Gap: 3.dp (SegmentGap, No Divider)
▼
┌─────────────────────────────────────────────────────────┐  ◄── All Corners: 6dp (SegmentedCornerSmall) | Top Alpha: 0.08f
│  [Badge]  Title & Description                 [Control] │
└─────────────────────────────────────────────────────────┘  ◄── All Corners: 6dp (SegmentedCornerSmall) | Bottom Alpha: 0.08f
▲
Gap: 3.dp (SegmentGap, No Divider)
▼
┌─────────────────────────────────────────────────────────┐  ◄── Top Corners: 6dp (SegmentedCornerSmall) | Top Alpha: 0.08f
│  [Badge]  Title & Description                 [Chevron] │
└─────────────────────────────────────────────────────────┘  ◄── Bottom Corners: 22dp (SegmentedCornerLarge) | Bottom Alpha: 0.04f


* **Corner Radii by Position (`PreferenceGroupPosition` / `YumaSegmentPosition`):**
  * **`Single`:** 22dp on all four corners.
  * **`First`:** Top corners 22dp, bottom corners 6dp.
  * **`Middle`:** All corners 6dp.
  * **`Last`:** Top corners 6dp, bottom corners 22dp.
* **Group Lighting (`YumaSegmentPosition` Gradient Alphas):**
  * To prevent blinding double-bright divider lines at inter-item joints, borders dynamically adapt their top/bottom gradient alphas based on position within the group:
    * **`Single`:** `0.20f to 0.04f` (full top-to-bottom light falloff).
    * **`First`:** `0.20f to 0.08f` (bright ceiling highlight, soft joint transition).
    * **`Middle`:** `0.08f to 0.08f` (uniform soft outline without harsh joint flashes).
    * **`Last`:** `0.08f to 0.04f` (soft joint top, subtle bottom fade).
* **Modifier Chaining Order:**
  * For tactile whole-card compression, `.yumaClickable(...)` must precede `.yumaGlassCard(...)` in the modifier chain:
    ```kotlin
    Modifier
        .fillMaxWidth()
        .yumaClickable(pressedScale = 0.96f, onClick = onClick)
        .yumaGlassCard(
            shape = shape,
            backgroundColor = backgroundColor,
            borderColor = borderColor,
            position = position,
        )
        .clip(shape)
        .padding(...)
    ```
* **Icon Badges:** `46dp` container (`SegmentedIconBoxSize`) with custom squircle/petal geometry and monochrome or accent fill.
* **Typography:**
  * Title: `titleMedium` Bold (W700), color `onSurface`.
  * Description: `bodyMedium`, color `onSurfaceVariant`, single-line truncated with ellipsis.
* **Navigation Items:** Display a trailing chevron `R.drawable.ic_arrow_right` with `RowChevronAlpha` opacity.

---

### 5.2 Provider Chip (Segmented Toggle)

Interactive music provider toggle (YouTube Music / Spotify):
* Implemented as a `yumaGlassCard` segmented card.
* Features a track with a sliding 36dp container (`primary`) that smoothly animates on provider change.
* Active label renders in `onPrimary`, inactive in `onSurfaceVariant`.

---

### 5.3 Conditional Settings (Progressive Disclosure)

- Settings controlled by a parent toggle must use progressive disclosure.
- When the parent toggle is disabled, dependent preference rows are hidden rather than displayed as disabled or greyed-out controls.
- When enabled, dependent rows are revealed within the same segmented preference group.
- Visibility changes use subtle expand/collapse animations and respect `LocalAnimationsDisabled`.
- Hidden settings retain their persisted values. Disabling a feature must not reset its configuration.
- Segmented corner positions (`Single`, `First`, `Middle`, `Last`) must update dynamically as rows appear or disappear.
- Dependent settings must not create unnecessary nested cards or separate preference groups.
- Use existing YDS preference components and animation tokens. Avoid feature-specific disclosure implementations.

---

### 5.4 Dropdowns & Selection Dialogs

Dropdowns, context dialogs, and single-choice selectors follow **YDS 2.3 segmented glass patterns**:
* Each selection option is an independent segmented glass card with position-aware lighting (`YumaSegmentPosition`).
* Outer modal surface utilizes `sheetBackground` (or `sheetSurfaceElevated` for inner items) with `22.dp` corner radius for dialogs (`DialogCornerRadius`) and `0.5.dp` border (`DialogBorderWidth`), or `28.dp` corner radius (`BottomSheetCornerRadius`) for sheets.
* Total elimination of `HorizontalDivider` between options; separation is maintained by `SegmentGap = 3.dp`.
* Selected items feature a subtle `primary.copy(alpha = 0.16f)` container tint and a right-aligned checkmark icon.

---

### 5.5 Multi-Selection Bottom Sheets

- Multi-selection sheets follow the same YDS segmented selection pattern as single-choice dialogs.
- Each option is a full-width, independently clickable segmented row using `Modifier.yumaClickable()` and `Modifier.yumaGlassCard()`.
- Selection is indicated through a subtle accent-tinted surface and a trailing checkmark icon.
- Do not use default square Material 3 `Checkbox` controls for segmented selection lists.
- Use position-aware corner radii, lighting and `SegmentGap` between options.
- The modal container uses an opaque `surfaceContainerHigh` surface and existing YDS sheet tokens.
- Selection changes should provide tactile feedback and subtle animated state transitions.
- Touch targets must meet YDS minimum dimensions.
- For confirmed multi-selection, changes remain temporary until the user selects Confirm. Cancel or dismiss discards pending changes.
- Reuse a shared YDS selection component instead of recreating BottomSheet layouts for each feature.

---

## 6. Interaction Guidelines

| State | Visual Feedback |
| :--- | :--- |
| **Default** | Translucent `glassBackground` fill + 0.7dp hairline `glassBorder` with position-aware lighting. |
| **Pressed** | Whole-card scale down to `0.96f` (`SettingsAnimations.PressScale`) with `spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)` via `SettingsAnimations.pressSpring()`. When animations are disabled (`LocalAnimationsDisabled` / `LocalDisableAnimations`), the press resolves via `snap()` with zero animation. |
| **Active / Selected** | Active indicator filled with `primary`, text colored `onPrimary` or tinted container. |
| **Disabled** | Standard controls/switches/sliders use `AlphaDisabled` (`0.38f`); sheet/menu rows use `YumaRowDisabledAlpha` (`0.5f`), with touch handling blocked. |

---

### 6.1 Conditional Visibility & Selection Feedback

- Parent toggle changes must animate dependent content visibility without abrupt layout jumps.
- Selection feedback must communicate state through tonal color, geometry and checkmark indicators rather than default Material controls.
- Press feedback applies to the entire selectable row, not only its icon or label.
- All state transitions must respect `LocalAnimationsDisabled`.
- Hidden dependent controls are removed from focus and accessibility navigation.
- Selection and disclosure animations must not delay preference persistence or playback operations.

---

### 6.2 Navigation Transitions

- **Centralized Helper:** Screen transition specifications and route matching are centralized in `NavigationTransitions` (`re.muwmix.yuma.ui.navigation`) to keep `NavigationHost` concise and declarative.
- **Stacked Transitions:** Standard stacked navigation uses `StackingDurationMs = 350` with `StackingEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)` combined with alpha fades:
  - **Stack Enter:** `slideInHorizontally { it / 3 }` (350ms, `StackingEasing`) + `fadeIn(tween(200, delayMillis = 80))`.
  - **Stack Exit:** `slideOutHorizontally { -it / 3 }` (350ms, `StackingEasing`) + `scaleOut(targetScale = 0.92f)` (350ms, `StackingEasing`) + `fadeOut(tween(110), targetAlpha = 0f)`.
  - **Stack Pop Enter:** `slideInHorizontally { -it / 3 }` (350ms, `StackingEasing`) + `scaleIn(initialScale = 0.92f)` (350ms, `StackingEasing`) + `fadeIn(tween(350))`.
  - **Stack Pop Exit:** `slideOutHorizontally { it }` (350ms, `LinearEasing`) + `scaleOut(targetScale = 0.85f)` (350ms, `StackingEasing`) + `fadeOut(tween(200))`.
- **Top-Level Tabs:** Navigation between top-level destinations (`isTopLevelTransition`) uses crossfade: `fadeIn(tween(250))` / `fadeOut(tween(200))`.
- **Container Transform (`ContainerTransform.kt`):** Artwork detail routes (`isArtworkDetailRoute`) and settings subpages (`settings/*`, `stats`) use `ContainerTransformTokens` (`DefaultCardCornerRadius = 16.dp`, `OpenDamping = 0.88f`, `OpenStiffness = 270f`, `OpenMillis = 400`, `OpenEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)`, `CloseMillis = 420`, `CloseEasing = CubicBezierEasing(0.4f, 0f, 0.1f, 1f)`, `RecedeSpring`, `ReturnSpec`, `RecedeScale = 0.92f`, `RecedeAlpha = 0.45f`).
  - Enter: `fadeIn(tween(220, delayMillis = 35))`
  - Exit: `scaleOut(ContainerTransformTokens.RecedeSpring, targetScale = 0.92f) + fadeOut(tween(120), targetAlpha = 0f)`
  - Pop Enter: `scaleIn(ContainerTransformTokens.ReturnSpec, initialScale = 0.92f) + fadeIn(tween(420, easing = LinearEasing), initialAlpha = 0f)`
  - Pop Exit: `scaleOut(tween(260), targetScale = 0.82f, transformOrigin = TransformOrigin(0.5f, 0.22f)) + fadeOut(tween(180))`
- **Transparent Destinations & Backgrounds:** Destinations remain transparent to preserve the global Canvas/background (`ScreenBackground`).
- **Disabled Animations:** `disableAnimations` takes top priority across all transitions, resolving immediately via `fadeIn(tween(0))` / `fadeOut(tween(0))`.
- **Predictive Back:**
  - `YumaPopupSheet` registers `PredictiveBackHandler(enabled = visible && isFront && !effectiveClosing)` in `YumaPopupSheet.kt`, driving `offsetAnimatable` up to `0.35f` during the gesture, calling `onDismiss` on commit, or springing back to `0f` with `SheetSpring` on cancellation (using `snapTo(0f)` instead when `LocalAnimationsDisabled == true`).
  - The fullscreen player sheet uses `PlayerSheetPredictiveBackHandler` (`re.muwmix.yuma.ui.player.player_0.scoped`), which attaches `PredictiveBackHandler` on Android 14+ (`Build.VERSION_CODES.UPSIDE_DOWN_CAKE`) with a `BackHandler` fallback on older APIs, updating `predictiveBackFractionValue` and snapping `sheetMotionController` on completion.
- **Modal Sheet Backdrop Recession:** When any modal popup sheet (`YumaPopupSheetHost` / `MenuState`) expands, the player overlay layer recedes:
  - **Modifier (`Modifier.yumaSheetBackdropRecession`):** Defined in `re.muwmix.yuma.ui.component.sheet` and attached to `PlayerOverlayHost` in `ScaffoldShell.kt`, driven by `maxOf(menuState.progressProvider(), popupSheetHost.progressProvider?.invoke() ?: 0f)`.
  - **Tokens (`SheetMotionTokens`):** `BackdropRecessionScale = 0.92f`, `BackdropRecessionDelta = 0.08f`, `BackdropMaxCornerRadius = 28.dp`, `MotionSpring` (`DampingRatioNoBouncy`, `StiffnessLow`, `visibilityThreshold = 0.0005f`).
  - **Scrim Alpha:** Active scrim alpha is `YumaSheetTokens.ScrimMaxAlpha = 0.55f` (used by `YumaPopupSheetHost` and `YumaPopupSheetScrim`). Note: `SheetMotionTokens.ScrimMaxAlpha = 0.5f` in `SheetMotionTokens.kt` is unused/legacy.
  - **Compositing & Disabled State:** Uses `CompositingStrategy.Offscreen` only while `0f < p < 1f` (and `!disableOffscreen`), falling back to `CompositingStrategy.Auto` when static. When `LocalAnimationsDisabled` is true or `enabled = false`, no scale or clip is applied.

---

### 6.3 `YumaPopupSheet` Stack & Sheet Surfaces

- **Stacked Sheet Host (`YumaPopupSheetHost` & `YumaPopupSheetHostState`):**
  - `ScaffoldShell` provides `LocalYumaPopupSheetHost` with a `YumaPopupSheetHostState` (`YumaPopupSheetState.kt`), tracking stacked `YumaPopupSheetFrame` entries without recomposing per frame (draw-phase reads of `offsetAnimatable` / `presence`).
  - **Single Shared Scrim:** `YumaPopupSheetHost` renders one shared backdrop scrim (`YumaSheetTokens.ScrimMaxAlpha = 0.55f`) driven by the maximum `presence` across the stack; tapping the scrim calls `state.dismissTop()`.
  - **Stack Geometry (`YumaSheetTokens`):** `MaxHeightFraction = 0.86f`, `StackPeekHeight = 36.dp`, `StackScaleStep = 0.1f`, `StackMinScale = 0.8f`, `StackDimAlpha = 0.14f`, `DismissDragFraction = 0.35f`, `DismissVelocityPx = 1200f`.
  - **Covered Peek Strip:** Sheets covered by another sheet (`depthAbove > 0`) expose a `StackPeekHeight = 36.dp` top tap target (`onCoveredStripTap`) that calls `state.dismissTop()` to dismiss the front sheet.
- **Sheet Surfaces & Top-Glow:**
  - `YumaPopupSheetCard` (`YumaPopupSheetLayout.kt`) defaults to `LocalYumaColors.current.sheetBackground` for the outer sheet container and overrides `LocalYumaColors` inside the sheet so nested cards (`glassBackground` / `cardBackgroundOpaque`) resolve to `sheetSurfaceElevated`.
  - A subtle primary-tinted top-glow (`topGlowAlpha = 0.14f` in dark theme, `0.09f` in light theme) accents the top edge of the sheet card.
- **Synchronous Drag Offset (do not regress):** Active drag and nested scroll deltas write synchronously to `dragOffsetFraction` (`mutableFloatStateOf`) with `isDragActive = true`, instead of calling `Animatable.snapTo` on every drag event. `offsetAnimatable` handles enter, exit, settle, and predictive back.
- **Caller-Owned Visibility & Stacked Height:** Visibility is controlled by the caller (`visible`, `onDismiss`, `onDismissFinished`; there is no public close handle). Stacked sheets do not inherit a 1:1 `minHeightPx`; each sheet uses a fixed `120.dp` floor and aligns shorter covered sheets in the draw phase via `heightAlignmentPx`.
- **Active vs. Removed Sheet APIs:**
  - `BottomSheetMenu` (`LocalMenuState` / `MenuState`) delegates directly to `YumaPopupSheet`.
  - `BottomSheetState` (`BottomSheet.kt`) remains active for the player sheet.
  - Legacy `BottomSheet()` composable and `BottomSheetPage` have been removed.

---

### 6.4 `HomeBackgroundStyle` & `YumaAmbientCanvas`

- **14 Background Styles (`HomeBackgroundStyle` in `PreferenceKeys.kt`):**
  `OFF`, `TONAL`, `CIRCLES`, `RINGS`, `MESH`, `GRID`, `PARTICLES`, `SNOW`, `SPACE`, `LAVA`, `AURORA_FIELD`, `PIXEL_SNOW`, `AURORA_SNOW`, `DOT_GRID`.
- **Defaults & Controls (`HomeBackgroundSettings` in `HomeBackground.kt`):**
  - Default style: `HomeBackgroundStyle.PARTICLES`.
  - Default brightness: `0.5f` (`brightness = 0.5f`).
  - `dotGridWave`: `Boolean` toggle (default `false`) enabling wave animation for `HomeBackgroundStyle.DOT_GRID`.
- **Ambient Canvas (`YumaAmbientCanvas`):**
  - `AURORA_FIELD`, `PIXEL_SNOW`, `AURORA_SNOW`, and `DOT_GRID` map to `YumaCanvasPreset` (`AuroraField`, `PixelSnow`, `AuroraSnow`, `DotGrid`, plus `None` and `SignalFlow` in `YumaAmbientCanvas.kt`), ticking only when visible, unobstructed, and animations are enabled.

---

### 6.5 Platform Degradation (API < 31) & `AnimationLevel`

- **API < 31 (`Build.VERSION_CODES.S`) Degradation:**
  - `BlurEffectCache.get()` / `getNative()` returns `null` below API 31 (`RenderEffect` blur is API 31+).
  - `Modifier.glassRoot` (`GlassKit.kt`) skips `RenderNode` recording below API 31 and executes plain `drawContent()`.
  - `ProgressiveGlassBackground` (`GlassKit.kt`) degrades cleanly below API 31 to a single gradient-masked `GlassPillBackground` (`blurRadius = { 0f }`) without stacked blur passes.
  - `pseudoGlass` / `yumaGlassCard` (`YumaModifiers.kt`) always render static translucent `glassBackground` + `glassBorder` without runtime blur shaders on all API levels.
- **`AnimationLevel` (`FULL`, `REDUCED`, `OFF` in `AnimationPreferences.kt`):**
  - `AnimationLevel.OFF` sets `disableAnimations = true` (`LocalAnimationsDisabled` / `LocalDisableAnimations`), causing sheets (`YumaPopupSheet`, `YumaPopupSheetHost`), backdrop recession (`yumaSheetBackdropRecession`), press feedback (`yumaClickable` / `yumaToggleable`), and `NavigationTransitions` to snap immediately without motion.
  - `AnimationLevel.REDUCED` currently behaves like `AnimationLevel.FULL` across most surfaces (with localized handling in components such as `YumaRollingText`, `SettingsScreen` tab transitions, and `AppearanceLivePreviews`).

### 6.6 Motion Physics & 120Hz Engineering Principles

- **Centralized Spring Tokens:** Prefer a centralized spring token table over scattered inline `tween()` calls for interruptible gestures and transitions.
- **Predictive Back Invariant:** **Predictive Back** remains mandatory for `YumaPopupSheet` and the player sheet.
- **120fps, GPU & Draw-Phase Rules:** Follow [YUMA_RULES.md](../development/YUMA_RULES.md) §10 (canonical source for 120Hz rendering, offscreen layers, draw-phase reads, and baseline profile rules). Do not duplicate those rules here.
- **NOT IMPLEMENTED — TODO:** The following target mechanisms do not exist in the codebase yet; do not reference them as available APIs:
  - Unified `WindowRecomposer` `durationScale` (see [YUMA_RULES.md](../development/YUMA_RULES.md) §11).
  - Adaptive `settle-omega` release stiffness and sub-threshold drag accumulation for player sheet kinematics (see [YUMA_RULES.md](../development/YUMA_RULES.md) §11).

---

## 7. Component Checklist



Design Tokens (SettingsDimensions, SettingsAnimations, YdsInsets, LocalYumaColors, YumaSheetTokens, SheetMotionTokens, ContainerTransformTokens)
↓
Primitive Modifiers & Glass
(Modifier.yumaGlassCard, Modifier.pseudoGlass, Modifier.glassStroke, Modifier.yumaClickable, Modifier.yumaToggleable, Modifier.yumaCombinedClickable, Modifier.yumaSheetBackdropRecession, yumaSegmentPosition / yumaSegmentAlphas, glass/*)
↓
Composite Components & Hosts
(YumaPopupSheet, YumaPopupSheetHost, YumaPopupSheetHostState, BottomSheetMenu, YumaAmbientCanvas,
YumaButton, YumaChip, YumaGooSwitch, YumaElasticSlider, YumaPopupMenu, YumaAlertDialog, YumaTextField,
PreferenceGroup, PreferenceEntry, SwitchPreference, EditTextPreference, SliderPreference, NumberPickerPreference,
YumaMorphingHeader, FloatingNavigationToolbar / FluidTabsContainer, GlassScaffold, ExpressivePullToRefreshBox,
LibraryFilterChipBar, shimmer placeholders)
↓
Shared Foundations
(YumaHaptics, YdsInsets safe-area helpers, LocalAnimationLevel / LocalAnimationsDisabled, ThemePreviews / TestThemeWrapper)
↓
Screens
(SettingsScreen, AccountSettings, AppearanceSettings, GraphicsSettings, HomeScreen, player_0 sheets, etc.)


---

## 8. Do / Don't

### ✔ DO
* Use `Modifier.yumaGlassCard()` with `glassBackground` fill, 0.7dp `glassBorder`, and position-aware lighting for all preference rows and selection options.
* Precede `.yumaGlassCard(...)` with `.yumaClickable(...)` (or `.yumaToggleable(...)` / `.yumaCombinedClickable(...)`) in modifier chains for tactile whole-card compression.
* Use the `SegmentGap` token (`3.dp`) to separate grouped rows instead of `HorizontalDivider`.
* Apply segmented corner radii (`22.dp` outer `SegmentedCornerLarge`, `6.dp` inner `SegmentedCornerSmall`) to unify items within a group.
* Use custom squircle/petal badge shapes for icons.
* Use progressive disclosure for dependent settings.
* Use segmented selectable rows with trailing checkmarks for multi-selection.
* Reuse shared YDS sheet components (`YumaPopupSheet`, `BottomSheetMenu`) and design tokens.

### ✘ DON'T
* Wrap an entire preference group into a single opaque container without individual segmented rows.
* Apply heavy runtime blur shaders (`BackdropBlur`) to list items or preference rows (blur is strictly reserved for floating overlays).
* Put `.yumaClickable(...)` after `.yumaGlassCard(...)` or inside inner layout containers, which causes disconnected content-only scaling.
* Introduce arbitrary corner radii or paddings outside the defined YDS tokens.
* Use generic circular solid chips from default Material 3.
* Keep dependent settings visible as greyed-out rows when their parent feature is disabled.
* Use raw Material 3 Checkbox widgets in YDS segmented selection sheets.
* Duplicate custom BottomSheet implementations across individual features.
