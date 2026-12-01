# XMB Expanded Options — Design

Date: 2026-11-30
Status: Approved design, pending implementation plan.

## Goal

Expose the full upstream XMB WebGL tuning surface from Ghost Rain Settings:
all month/day-night gradients, RGB tint, brightness, opacity, wave shape,
particle controls, and every remaining raw spline/particle parameter under an
Advanced section.

## Non-goals

- No WebView or live preview inside the Settings screen.
- No new runtime dependency, layout XML, or ViewBinding.
- No changes to the Matrix rain engine, HUD, or per-screen wallpaper selection.
- No full upstream HTML control panel; controls stay native Compose.

## Decisions

- Presentation: curated groups first, every remaining raw slider under
  Advanced.
- Presets: one grouped dropdown with Original, Day, and Night groups, 25
  values total.
- Tint: RGB applies only to the Original preset, matching upstream.
- Storage: one typed registry drives defaults, ranges, UI, reset, and bridge.
- Apply strategy: one changed key on slider writes; all keys on page ready or
  reset.
- XMB settings stay global, shared by home and lock screen, because one XMB
  engine backs both.

## Data model

### Parameter registry

`XmbPrefs.kt` owns a registry of `XmbParam` entries:

```kotlin
internal data class XmbParam(
    val key: String,
    val target: XmbTarget,
    val default: Float,
    val min: Float,
    val max: Float,
    val step: Float,
    val decimals: Int,
    val group: XmbGroup,
    @StringRes val labelRes: Int,
)
```

- `target`: `SPLINE` or `PARTICLE`; selects the upstream settings object.
- `group`: `TINT`, `WAVE`, `PARTICLES`, or `ADVANCED`. Advanced entries also
  carry a raw subgroup for display order: wave model, reverse pipeline,
  distortion/FFD, particle extras.
- `key` is the raw upstream key (`brightness`, `count`), not the pref key.
- The registry is the single source of defaults and ranges. It mirrors
  `app/src/main/assets/xmb/spline-settings.js` and
  `app/src/main/assets/xmb/particles-settings.js`.

### Pref keys

Existing keys stay unchanged:

- `xmbPreset`
- `xmbSpeed`
- `xmbSupported`

New numeric params use `xmb.<target>.<key>` (not `xmb.<key>`), for example:

- `xmb.spline.brightness`
- `xmb.spline.colorR`
- `xmb.particle.count`
- `xmb.particle.opacity`

The target segment is required because `opacity` exists in both upstream
settings objects.

`flowSpeed` and `gradientPreset` are not registry params. Speed and preset keep
their existing dedicated keys and bridge calls.

### Storage API

`MatrixDataStore` gains:

- `getFloat(key, default): Float`
- `putFloat(key, value)`

Writes continue through `PrefWriteQueue`. `XmbPrefs` adds:

- `readParam(param): Float` — stored value clamped to `[min, max]`, or
  `default` when missing.
- `writeParam(param, value)` — clamp then write as `Float`.
- `allParamValues(): Map<XmbParam, Float>` — values for page-ready or reset
  apply.
- `resetAll()` — one `putAll` batch with every registry default.

### Presets

`PRESET_IDS` grows to 25 values:

- `default`
- `01_day` … `12_day`
- `01_night` … `12_night`

`preset(id)` keeps whitelisting and falling back to `08_night`.
`gradientPreset(id)` remains identity for whitelisted ids.
`presetRgb(id)` still returns `Triple(37, 89, 179)` only for `default`.

## Parameter set

Defaults and ranges below mirror upstream. All values are floats; `decimals`
controls display only. `seed`-style keys use `decimals = 0`.

### Curated — Background

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `colorR` | spline | 37 | 0 | 255 | 1 | 0 | Tint red |
| `colorG` | spline | 89 | 0 | 255 | 1 | 0 | Tint green |
| `colorB` | spline | 179 | 0 | 255 | 1 | 0 | Tint blue |

### Curated — Wave

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `brightness` | spline | 0.98 | 0 | 2 | 0.01 | 2 | Brightness |
| `opacity` | spline | 0.7 | 0 | 1 | 0.005 | 3 | Opacity |
| `bandAmplitude` | spline | 0.200 | 0 | 0.6 | 0.002 | 3 | Wave height |
| `spacing` | spline | 407.658 | 10 | 800 | 1 | 0 | Wave spacing |
| `perturbation` | spline | 0.0998587 | 0 | 0.3 | 0.001 | 3 | Wave detail |

### Curated — Particles

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `count` | particle | 2000 | 10 | 4000 | 1 | 0 | Particle count |
| `opacity` | particle | 0.75 | 0 | 1 | 0.01 | 2 | Particle opacity |
| `sizeBase` | particle | 2.6 | 1 | 40 | 0.1 | 1 | Particle size |

### Advanced — Wave model

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `gradientTopMul` | spline | 0.09 | 0 | 0.3 | 0.005 | 3 | Gradient top |
| `gradientBotMul` | spline | 0.62 | 0.2 | 1.2 | 0.005 | 3 | Gradient bottom |
| `tension` | spline | 0.12 | 0 | 0.5 | 0.005 | 3 | Tension |
| `damping` | spline | 0.0001 | 0 | 0.002 | 0.00001 | 5 | Damping |
| `length` | spline | 0.306001 | 0.05 | 1.2 | 0.001 | 3 | Wave length |
| `timeStep` | spline | 1.0 | 0.1 | 4 | 0.05 | 2 | Time step |
| `bandSecondaryFreq` | spline | 7.0 | 0.5 | 16 | 0.1 | 1 | Secondary frequency |
| `bandSecondaryAmp` | spline | 0.025 | 0 | 0.12 | 0.002 | 3 | Secondary amplitude |
| `travelSpeed1` | spline | 0.25 | 0 | 1.5 | 0.01 | 2 | Travel speed 1 |
| `travelAmp1` | spline | 0.014 | 0 | 0.08 | 0.001 | 3 | Travel amplitude 1 |
| `travelSpeed2` | spline | 0.15 | 0 | 1.5 | 0.01 | 2 | Travel speed 2 |
| `travelAmp2` | spline | 0.008 | 0 | 0.08 | 0.001 | 3 | Travel amplitude 2 |

### Advanced — Reverse pipeline

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `rePipelineBlend` | spline | 0.45 | 0 | 1 | 0.01 | 2 | Pipeline blend |
| `reDescriptorStrength` | spline | 0.7 | 0 | 2 | 0.01 | 2 | Descriptor strength |
| `reSyntheticDescriptorSeed` | spline | 1337 | 0 | 100000 | 1 | 0 | Descriptor seed |
| `reSyntheticDescriptorMotion` | spline | 0.65 | 0 | 5 | 0.05 | 2 | Descriptor motion |
| `reKernelGain` | spline | 0.04 | 0 | 1 | 0.005 | 3 | Kernel gain |
| `reNormalizeGain` | spline | 0.08 | 0 | 2 | 0.01 | 2 | Normalize gain |
| `reKernelPhaseStep` | spline | 0.45 | 0 | 8 | 0.05 | 2 | Kernel phase step |
| `reIndexJitter` | spline | 0.006 | 0 | 0.5 | 0.001 | 3 | Index jitter |
| `reTemporalSmooth` | spline | 0.84 | 0 | 0.98 | 0.01 | 2 | Temporal smooth |

### Advanced — Distortion / FFD

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `perturbationScale` | spline | 0.07 | 0 | 0.3 | 0.001 | 3 | Perturbation scale |
| `waveCosAmp` | spline | 0.09 | 0 | 0.3 | 0.001 | 3 | Cosine amplitude |
| `waveBias` | spline | -0.1 | -0.3 | 0.3 | 0.001 | 3 | Wave bias |
| `waveHeightScale` | spline | 0.5 | 0 | 1 | 0.005 | 3 | Height scale |
| `waveSoftClip` | spline | 0.22 | 0.05 | 0.5 | 0.005 | 3 | Soft clip |
| `fresnelPower` | spline | 4.0 | 0.2 | 8 | 0.05 | 2 | Fresnel power |
| `fresnelScale` | spline | 0.5 | 0 | 2 | 0.01 | 2 | Fresnel scale |
| `zDetailScale` | spline | 0.08 | 0 | 0.25 | 0.001 | 3 | Z detail |
| `ffdScale1X` | spline | 5.67726 | 0 | 8 | 0.01 | 2 | FFD scale 1 X |
| `ffdScale1Y` | spline | 1.00077 | 0 | 3 | 0.01 | 2 | FFD scale 1 Y |
| `ffdScale1Z` | spline | 1.0 | 0 | 3 | 0.01 | 2 | FFD scale 1 Z |
| `ffdScale2X` | spline | 2.82755 | 0 | 8 | 0.01 | 2 | FFD scale 2 X |
| `ffdScale2Y` | spline | 1.27579 | 0 | 3 | 0.01 | 2 | FFD scale 2 Y |
| `ffdScale2Z` | spline | 2.88782 | 0 | 6 | 0.01 | 2 | FFD scale 2 Z |
| `ffdOffsetX` | spline | 0.0 | -2 | 2 | 0.01 | 2 | FFD offset X |
| `ffdOffsetY` | spline | -0.469999 | -2 | 2 | 0.01 | 2 | FFD offset Y |
| `ffdOffsetZ` | spline | 0.0 | -2 | 2 | 0.01 | 2 | FFD offset Z |
| `ffdYAmp` | spline | 0.05 | 0 | 0.3 | 0.001 | 3 | FFD Y amplitude |
| `ffdZAmp` | spline | 0.06 | 0 | 0.3 | 0.001 | 3 | FFD Z amplitude |

### Advanced — Particle extras

| Key | Target | Default | Min | Max | Step | Decimals | Label |
|---|---|---:|---:|---:|---:|---:|---|
| `sizeVar` | particle | 1.5 | 0 | 50 | 0.1 | 1 | Particle size variance |

## JS bridge

`app/src/main/assets/xmb/index.html` adds:

```js
window.setParam = function setParam(target, name, value) { ... }
window.setParams = function setParams(values) { ... }
```

Behavior:

- `target` must be `spline` or `particle`; anything else is ignored.
- `setParam` accepts finite numbers only.
- It ignores `gradientPreset` and `flowSpeed`; those have dedicated calls.
- It assigns to `SPLINE_SETTINGS[name]` or `PARTICLE_SETTINGS[name]` only
  when that key already exists and is numeric. The settings objects are the
  whitelist; no separate duplicated key list.
- `setParams` parses `{spline: {...}, particle: {...}}` and calls
  `setParam(target, name, value)` per entry. Malformed input is ignored.
- Target qualification is required because `opacity` exists in both settings
  objects.
- `setPreset` accepts every value in `window.BG_GRADIENT_PRESET_OPTIONS` and
  falls back to `08_night`. It does not touch RGB; tint is a persisted param,
  so selecting `default` must not overwrite a custom color.
- `setSpeed` is unchanged.

## Engine apply path

`XmbWallpaperService` changes:

- `refreshPrefs()` reads preset, speed, and all param values.
- Page-ready applies all params through
  `window.setParams({spline:{...}, particle:{...}})`, then
  `window.setPreset(...)` and `window.setSpeed(...)`.
- A single pref write applies only the changed key:
  - preset key -> `window.setPreset(...)`
  - speed key -> `window.setSpeed(...)`
  - registry key -> `window.setParam("<target>", "<raw key>", value)`
  - `null` (batch/reset) -> apply all params, preset, and speed
  - `xmbSupported` -> ignored by the apply path
- Listener reacts to `null` or any key starting with `xmb`.
- No change to pause/resume, readiness retry, or cleanup ordering.

## Compose UI

`XmbScreen.kt` replaces the four-button preset row with:

1. Preset dropdown
   - One button showing the current preset label.
   - Scrollable menu: Original group, Day group (`01`…`12`), Night group.
   - Month labels use `xmb_preset_day` / `xmb_preset_night` format strings.
2. Background group
   - Preset, speed, tint R/G/B.
   - Tint sliders render only when the selected preset is `default`.
3. Wave group
   - Brightness, opacity, wave height, wave spacing, wave detail.
4. Particles group
   - Particle count, particle opacity, particle size.
5. Advanced section
   - Collapsed by default; toggled by a full-width row.
   - Subgroups in order: Wave model, Reverse pipeline, Distortion/FFD,
     Particle extras.
6. Reset
   - Button opens a confirmation dialog.
   - Confirm calls `XmbPrefs.resetAll()`; cancel does nothing.

New `XmbFloatSlider` composable:

- Label plus formatted value using `decimals`.
- Continuous Material3 `Slider` between `min` and `max`.
- Writes rounded-to-step float on change.
- Integer-like params (`decimals = 0`) may reuse `HudSlider` with Int values.

All user-facing strings, including every param label, group header, preset
format, Advanced toggle, and reset dialog copy, live in `strings.xml`.
`XmbParam` carries `@StringRes labelRes`; no user-facing copy is hardcoded in
Kotlin.

## Testing

Unit tests:

- Registry: unique keys, defaults inside `[min, max]`, steps positive,
  decimals non-negative, all existing upstream numeric keys covered.
- Presets: 25 ids, identity mapping, `default` tint only, unknown fallback.
- Prefs: missing param returns default, out-of-range clamps, reset writes
  defaults.
- Bridge asset: `setParam`/`setParams` present, finite-only guard, reserved
  keys ignored, all 25 presets accepted, fallback safe.
- Engine source: listener reacts to `xmb*`, ready path applies all params,
  changed-key path applies one, pause order unchanged.
- Backup: representative spline and particle params round-trip.

Build gates:

- `./gradlew :app:testDebugUnitTest`
- `./gradlew assembleDebug assembleRelease`

Device checklist:

- Every preset renders and switches live.
- Tint changes only affect Original.
- Every curated and advanced slider applies live.
- Reset restores defaults in one step.
- Particle count/opacity/size respond.
- No upstream control panels appear.
- Hidden surface pauses animation; resume does not jump.
- Rotation resizes without recreating the WebView.

## Compatibility

- Existing preset ids (`default`, `08_night`, `09_night`, `12_day`) stay
  valid.
- Missing new pref keys use registry defaults, so existing installs need no
  migration.
- Backup/restore carries new keys through the existing generic serializer.
- Speed bounds and `xmbSupported` semantics stay unchanged.
