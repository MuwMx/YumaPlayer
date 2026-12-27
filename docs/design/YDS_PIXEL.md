# Yuma Design System — Tokenized & Pixel Art Theme (`YDS_PIXEL`)

**Status:** Active (branch `feat/ui-tokens-customizer`)  
**Companion to:** [YDS.md](YDS.md)

YumaPlayer supports runtime visual customization through `YumaDesignTokens` (`LocalYumaDesignTokens`), enabling three distinct material modes on top of the shared YDS component library.

---

## 1. Material Modes & Presets

| Preset (`YumaDesignPreset`) | Surface Character | Corners | Hard Shadow | Blur Effects |
| :--- | :--- | :--- | :--- | :--- |
| **`DEFAULT`** | Translucent matte glass (`glassBackground`, `0.7.dp` border) | Rounded (`CornerBasedShape`) | Off | Enabled |
| **`STRICT_MONOCHROME`** | High-contrast monochrome surfaces and borders | Crisp minimal radius | Optional / Off | Minimal |
| **`PASTEL_PIXEL`** | Opaque stepped pixel surfaces (`alpha = 1f`), strong borders, dynamic accent preserved | Stepped pixel corners (`pixelCornersEnabled = true`) | On (`hardShadowEnabled = true`) | Disabled globally |

---

## 2. `YumaDesignTokens` Contract

- Serializable model (`schemaVersion = 1`) normalized via `sanitized()` and stored via `YumaDesignTokensCodec` (`UiDesignTokensKey`).
- Provided at the app root via `LocalYumaDesignTokens` (`YumaApp` -> `ArchiveTuneTheme`).
- Core fields:
  - **Geometry:** `cardSpacingDp`, `cardPaddingDp`, `sectionSpacingDp`, `cornerRadiusDp`, `artistCornerRadiusDp`, `borderWidthDp`
  - **Surfaces:** `surfaceBorderAlpha`, `bgEffectAlpha`
  - **Pixel flags:** `pixelCornersEnabled`, `pixelStepDp` (`2`, `3`, `4` dp), `hardShadowEnabled`
  - **Typography & palette:** optional custom font (`.ttf`/`.otf` in `filesDir/fonts/`), optional accent override (`customAccentHex`, `null` keeps dynamic album-art accent in `PASTEL_PIXEL`).

---

## 3. Pixel Geometry & Rendering Rules

1. **Integer-aligned stepped corners:**
   - Use `PixelCornerShape` (backed by precomputed `InsetsCache`) and shared geometry helpers (`computePixelBoxGeometry`, `drawYumaPixelDynamicFill`, `drawYumaPixelDynamicBorder`, `drawPixelTopHighlight`) instead of ad-hoc `Path` outlines.
   - Use `yumaPixelClippedCover` / `useTrueClip` when clipping artwork or avatars over photos and gradients.
2. **Opaque surfaces & hard shadows:**
   - Pixel-mode cards, sheets, pills, and controls use opaque fills (`alpha = 1f`) derived from `LocalYumaSurfaceColor` / `LocalYumaArtworkSurfaceColor` / `MaterialTheme.colorScheme`.
   - `yumaHardShadow` is rendered strictly opaque via `drawWithCache` and remains stationary during press offset (`ModifierLocalYumaPressOffset`).
   - Add bottom/end padding inside horizontal/vertical containers so `yumaHardShadow` is never clipped by parent bounds.
3. **Segmented lists:**
   - Keep `alwaysSegmented = true` with a `3.dp` inter-row gap (no flat divider lines).
   - For `First`/`Middle` rows, use right-edge segment shadow handling so shadows do not bleed into the gap.
4. **No blur in Pixel Art mode:**
   - When `pixelCornersEnabled` is enabled, backdrop/progressive blur layers (`ScaffoldShell`, `GlassKit`, `ProgressiveBlur`, `HeroDownscaledBlur`, `PlayerCoverGlow`) are disabled to preserve crisp pixel edges and frame pacing.

---

## 4. Shared Controls & Modifier Order

All shared controls read `LocalYumaDesignTokens.current` internally instead of duplicating pixel variants per screen:

- **Buttons & chips:** `YumaButton`, `YumaIconButton`, `YumaChip`, `YumaSortPill`, `YumaPixelPlayButton`
- **Toggles & sliders:** `YumaGooSwitch` (pixel track/border + square stepped thumb, no goo bridge), `YumaElasticSlider` (supports `steps`)
- **Overlays & chrome:** `FloatingNavigationToolbar`, `NavigationDragSelectorOverlay`, `OverlayCapsuleShell`, `YumaPopupSheet` (`yumaPixelSheetSurface`), `MiniPlayerPixelSnake`
- **Icons:** pixel heart icons (`YumaFavoriteIcon`) and orthogonal 24×24 player transport icons (`ic_*_pixel.xml`)

**Modifier order invariant:**
1. Interaction (`.yumaClickable(...)` / `.yumaCombinedClickable(...)` / `.yumaToggleable(...)`)
2. Shadow / surface (`.yumaHardShadow(...)`, `.yumaGlassCard(...)` / `.yumaPixelSurface(...)`)
3. Clipping (`.clip(...)` / `.clipToBounds()` on scroll viewports under sticky headers)

---

## 5. `YumaGlobalMascotOverlay`

- Interactive sprite overlay rendered above app content (`yuma_dj`, `yuma_drag`, `yuma_drop`, `yuma_listen`, `yuma_pause`, `yuma_sleep`, `yuma_like`, `yuma_tap`) using `FilterQuality.None` and explicit `.milliseconds` frame timings.
- Dragging, edge-snapping, free vertical placement, dismiss-to-close (5-minute cooldown with snackbar restore), and position persistence are owned by `YumaMascotOverlayState` / `YumaMascotPositionStore`.
- Settings toggle (`pixelMascotOverlayEnabled`) and `Restore mascot now` belong in `UI Customizer` under `Style & Mascot`.

---

## 6. Customization UX Rules

- `UI Customizer` (`settings/appearance/theme_creator`) is the single home for presets, `Style & Mascot` toggles, geometry sliders, custom font import, and JSON import/export.
- Slider updates write to `PreferenceStore` only in `onValueChangeFinished` to avoid frame drops while scrubbing.
- Scrollable content below the pinned `Yuma Sample` preview must apply `clipToBounds()`, and the preview container must reserve bottom padding for `yumaHardShadow`.
