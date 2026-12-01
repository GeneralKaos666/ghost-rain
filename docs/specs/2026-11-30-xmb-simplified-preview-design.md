# XMB Simplified Controls + Live Preview — Design

Date: 2026-11-30
Status: Approved design, pending implementation plan.

## Goal

Simplify the XMB settings screen by removing the Advanced section, replacing
the three tint sliders with one combined 2D tint control, and adding a
collapsible live WebGL preview matching the Rain/HUD preview pattern.

## Non-goals

- No changes to the Matrix rain engine, HUD, or wallpaper picker.
- No removal of stored advanced values; they remain applied by the engine.
- No new runtime dependency, layout XML, or ViewBinding.
- No lock-screen-specific preview work.

## Decisions

- Curated controls stay: preset, speed, brightness, opacity, wave height,
  spacing, detail, particle count, particle opacity, particle size.
- Advanced section and its 41 sliders are removed from the UI.
- Tint becomes one 2D hue × value pad plus a saturation slider.
- Tint still writes the existing `colorR/G/B` params.
- Preview is collapsible, closed by default, session-only, 400dp Card.
- Preview is a live WebGL WebView using the bundled XMB page.
- Preview pauses when collapsed, backgrounded, or the XMB screen is left.

## Architecture

### Preview component

New `app/src/main/java/org/ghostrain/XmbPreview.kt`:

```kotlin
@Composable
internal fun XmbPreview(
    animating: Boolean,
    snapshotVersion: Int,
    modifier: Modifier = Modifier
)
```

- `AndroidView` hosts a hardware-accelerated `WebView`.
- Settings: JavaScript enabled, file access enabled, black background.
- URL: `file:///android_asset/xmb/index.html`.
- `WebViewClient.onPageFinished`:
  - Return when the view is no longer the current WebView.
  - Evaluate `window.xmbWebGL2 === true && window.xmbReady === true`.
  - On `"true"`: set `ready`, apply state, pause if `!animating`.
  - On `"false"`: leave the card black. The XMB feature is already gated by
    the capability probe.
- `LaunchedEffect(ready, snapshotVersion)` applies:
  - `XmbPrefs.readPreset()`
  - `XmbPrefs.readSpeed()`
  - `XmbPrefs.allParamValues()`
  - through `xmbApplyScript(...)`.
- `LaunchedEffect(animating)`:
  - `ready && animating` → `window.setPaused(false)`, `webView.onResume()`.
  - `ready && !animating` → `window.setPaused(true)`, `webView.onPause()`.
  - Guard against duplicate pause/resume calls.
- `DisposableEffect(Unit)` destroys the WebView, clears refs, and stops the
  page when the preview leaves composition.

### Shared script builder

Move `xmbApplyScript(values, preset, speed)` from
`XmbWallpaperService.kt` to new `XmbBridge.kt`.

- Engine and preview both call it.
- `XmbBridgeScriptTest` moves with the function or updates its import.
- No behavior change.

### XMB screen

`XmbSection(animating: Boolean, snapshotVersion: Int)`:

- `var previewOpen by remember { mutableStateOf(false) }`.
- Header row: `Preview` + `Show preview` / `Hide preview` button.
- If open: `Card { XmbPreview(animating && previewOpen, snapshotVersion, height 400.dp) }`.
- If closed: no WebView is composed.
- `SettingsScreen` passes `animating = resumed`.

### Simplified controls

Remove:

- `advancedOpen` state.
- Advanced toggle.
- Four advanced group headings.
- Advanced parameter rows.
- `XmbPrefs.advancedParams` helper.

Keep:

- Preset dropdown.
- Speed.
- Brightness, opacity.
- Wave height, spacing, detail.
- Particle count, opacity, size.
- Reset dialog.

Advanced params remain in `XmbPrefs.params`, storage, reset, backup, and the
engine apply path. They are simply not editable from Settings.

## Combined tint control

### Color math

New `app/src/main/java/org/ghostrain/XmbColor.kt`:

```kotlin
internal data class XmbHsv(
    val hue: Float,        // 0..360
    val saturation: Float, // 0..1
    val value: Float       // 0..1
)

internal fun rgbToHsv(red: Int, green: Int, blue: Int): XmbHsv
internal fun hsvToRgb(hsv: XmbHsv): Triple<Int, Int, Int>
```

- Inputs clamp to `0..255`; outputs round to Int.
- `hsvToRgb` clamps hue into `0..360`, saturation/value into `0..1`.
- Gray/black colors return hue `0`, saturation `0`.
- Pure Kotlin, JVM-testable.

### Component

New private `XmbTintPicker` in `XmbScreen.kt` or
`SettingsControls.kt`:

```kotlin
@Composable
internal fun XmbTintPicker(
    red: Int,
    green: Int,
    blue: Int,
    onColor: (Int, Int, Int) -> Unit
)
```

- Local `XmbHsv` state seeded from current RGB.
- `LaunchedEffect(red, green, blue)` resyncs after external changes such as
  reset. Own writes record the last emitted RGB so the effect does not loop.
- 2D pad:
  - X = hue `0..360`.
  - Y = value `1` at top, `0` at bottom.
  - Background: horizontal hue gradient at the current saturation, with a
    vertical black overlay for value.
  - Drag updates hue/value, converts HSV→RGB, calls `onColor`.
  - Height 160dp, full width.
- Saturation slider `0..1` below the pad; updates saturation and RGB.
- Color swatch beside the labels shows the current RGB.
- Tint only renders when the preset is `ORIGINAL_PRESET`.
- Writes go through `XmbPrefs.writeParam` for `colorR`, `colorG`, `colorB`.

### Strings

Add:

- `xmb_preview_heading` — "Preview"
- `xmb_preview_show` — "Show preview"
- `xmb_preview_hide` — "Hide preview"
- `xmb_tint_heading` — "Tint"
- `xmb_tint_saturation` — "Saturation"
- `xmb_tint_swatch` — "Tint color"
- `xmb_tint_pad` — "Hue and brightness"

Remove advanced-only strings:

- `xmb_advanced_toggle`
- `xmb_advanced_hide`
- `xmb_advanced_wave_model`
- `xmb_advanced_reverse_pipeline`
- `xmb_advanced_distortion_ffd`
- `xmb_advanced_particle_extras`

## Testing

Unit tests:

- `XmbColorTest`:
  - Red `(255,0,0)` → hue 0, sat 1, value 1.
  - Green `(0,255,0)` → hue 120.
  - Blue `(0,0,255)` → hue 240.
  - Gray `(128,128,128)` → saturation 0.
  - Black → value 0.
  - Round-trip RGB→HSV→RGB within ±1 per channel.
  - Out-of-range inputs clamp.
- `XmbPreviewSourceTest`:
  - Loads `file:///android_asset/xmb/index.html`.
  - Calls `xmbApplyScript`, `window.setPaused`, `onPause/onResume`.
  - Destroys the WebView in disposal.
- Existing `XmbBridgeScriptTest` passes with the moved builder.
- Existing registry/reset/backup tests stay green.

Device checks:

- Preview closed by default; expands to 400dp and animates.
- Preset, tint, speed, and curated sliders update preview live.
- Collapse stops animation; CPU drops.
- Leave/re-enter XMB screen; no crash or leak.
- Advanced toggle and groups are gone.
- Tint pad + saturation slider write RGB; tint hidden on non-Original.
- Reset restores preset/speed/params.

Build gates:

- `./gradlew :app:testDebugUnitTest`
- `./gradlew assembleDebug assembleRelease`

## Compatibility

- Existing RGB tint values remain valid; the HSV control reads them.
- Advanced values remain stored, applied, backed up, and reset.
- Preview is independent of the wallpaper service; it does not change the
  active wallpaper.
- If WebGL2 is unavailable, the XMB screen is already hidden, so the preview
  is never offered.
