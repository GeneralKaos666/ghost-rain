# Dual-Engine Wallpaper: WebGL XMB Wave Design

**Date:** 2026-11-30
**Status:** draft, awaiting partner review
**Scope:** add a second live-wallpaper engine based on the MIT-licensed PlayStation 3 XMB wave WebGL2 project, and expose both engines from one Compose settings app so the user can choose one for home and the other for lock screen.

## Goal

Ship one APK with two independently selectable live wallpapers:

- the existing Matrix rain + HUD engine;
- an XMB wave engine that renders the vendored WebGL2 page inside a hardware-accelerated `WebView`.

The user decides which engine goes on home and which on lock through the Android system wallpaper picker. The app must never silently change the wallpaper component.

## Non-goals

- Porting the XMB shaders to native Kotlin/Canvas.
- Adding runtime dependencies, layout XML, or ViewBinding.
- Changing rain/HUD pref keys, defaults, or rendering behavior.
- Adding network permissions, analytics, or remote asset loading.
- Changing `minSdk 26`, `targetSdk 35`, `compileSdk 37`, or JDK 17.
- Changing CI triggers or adding a lint workflow.

## Constraints and decisions already made

- Two wallpaper services, one APK, one picker entry each.
- The user picks per screen; no automatic home/lock assignment.
- XMB settings expose a small preset list and a speed slider, not full shader controls.
- The XMB picker entry is hidden when the device WebView cannot create a WebGL2 context.
- The existing rain engine stays dependency-free; the WebGL page and WebView plumbing live in separate files and assets.
- All strings remain in `res/values/strings.xml`; new Kotlin files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Pref keys/defaults have one source of truth; XMB keys go in a new `XmbPrefs.kt`.

## Relevant current code

- `AndroidManifest.xml` declares one `WallpaperService` (`.MatrixWallpaperService`) with `BIND_WALLPAPER`, the `WallpaperService` intent filter, and `@xml/wallpaper`.
- `WallpaperActions.setWallpaper()` launches `ACTION_CHANGE_LIVE_WALLPAPER` with a component extra; `isOurWallpaperActive()` checks only the home screen via `WallpaperManager.wallpaperInfo`.
- `SettingsScreen.kt` hosts a main screen plus HUD and Rain detail screens. Pref writes bump `prefsTick` and recompose the screen.
- `MatrixDataStore` is the single read source; `PrefWriteQueue` orders writes; `SettingsBackup`/`JsonCodec` export and import pref keys.
- Upstream asset source: `https://github.com/linkev/PlayStation-3-XMB`, MIT License, active implementation under `ps3xmbwave/`.

## Approaches considered

1. **Two services, WebView + VirtualDisplay + Presentation (chosen).** Reuses upstream WebGL2 code with small HTML-only changes. Costs: WebView startup/memory, WebGL2 dependency, lifecycle care.
2. **Two services, native Canvas XMB port.** No WebView, smaller runtime, no WebGL2 requirement. Costs: shader rewrite, fidelity risk, more maintained code. Rejected.
3. **One service using `Engine.getWallpaperFlags()`.** One component, but that API is 34+ while `minSdk` is 26, and it does not produce two picker entries. Rejected.

The supplied snippet is insufficient as written: `Presentation.show()` requires the backing virtual display to have `VIRTUAL_DISPLAY_FLAG_PRESENTATION`; using only `VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY` can throw `WindowManager.InvalidDisplayException`.

## Architecture

### Components

| Component | Role |
| --- | --- |
| `MatrixWallpaperService` | Existing rain/HUD engine. Unchanged. |
| `XmbWallpaperService` | New engine. Owns virtual display, presentation, WebView, JS bridge. |
| `XmbPrefs` | Single source for XMB keys, defaults, preset whitelist, speed bounds, pure mapping helpers. |
| `XmbSupport` | WebGL2 capability probe used by Settings; records capability in the pref snapshot. |
| `XmbScreen` | Compose detail screen with preset choice, speed slider, and two picker buttons. |
| `WallpaperActions` | Parameterized picker launcher and per-screen active-state check. |
| `SettingsScreen` / `MainScreen` | Two setup/status rows; hide XMB row when unsupported. |
| `assets/xmb/` | Vendored web assets, MIT notice, provenance note. |

### Manifest and metadata

- Keep the existing `.MatrixWallpaperService` service and `@xml/wallpaper` metadata unchanged.
- Add `.XmbWallpaperService` with `android:exported="true"`, `android.permission.BIND_WALLPAPER`, the `android.service.wallpaper.WallpaperService` intent filter, and `meta-data android:name="android.service.wallpaper"` pointing to new `res/xml/xmb_wallpaper.xml`.
- `xmb_wallpaper.xml` contains a description, launcher thumbnail, and `android:settingsActivity="org.ghostrain.SettingsActivity"`.
- Change `<uses-feature android:name="android.software.live_wallpaper" />` to `android:required="true"`.

### Preferences

Keys live only in `XmbPrefs.kt`:

| Key | Type | Default | Meaning |
| --- | --- | --- | --- |
| `xmbPreset` | string | `08_night` | Selected preset id; must be in the whitelist. |
| `xmbSpeed` | int | `100` | Speed percent, clamped to `25..200`. |
| `xmbSupported` | boolean | `true` | Last WebGL2 probe result; re-probed on every Settings start. |

Writes go through `MatrixDataStore.putString/putInt/putBoolean`, so `PrefWriteQueue` ordering and snapshot updates stay intact. Add the three keys to the settings export/import codec with defaults for old backups. `xmbSupported` is capability state, not a user setting, but is stored so the engine can report a late failure.

Pure mapping helpers in `XmbPrefs` (no Android imports, unit-testable):

- preset ids: `default`, `08_night`, `09_night`, `12_day`;
- `gradientPreset(id)` maps id to the upstream `gradientPreset` value;
- `presetRgb(id)` supplies RGB only for `default`;
- `clampSpeed(percent)` enforces `25..200`;
- `speedMultiplier(percent)` returns `percent / 100f`.

### Settings and picker flow

- `WallpaperActions.setWallpaper(context, component)` replaces the hard-coded rain component. Existing rain callers pass `MatrixWallpaperService`; XMB callers pass `XmbWallpaperService`. Fallback chain stays unchanged.
- `isOurWallpaperActive(context, which, component)` checks `WallpaperManager.getWallpaperInfo(which)` on API 34+, and keeps the existing home-only `wallpaperInfo` check below 34. Lock-screen active state is unknown below 34; UI text says "check in the system picker" instead of claiming active.
- Main screen shows one status/setup row per engine. Each row has a picker button and, when known, the active screen (`Home`, `Lock`, both, or none).
- XMB row is hidden when `xmbSupported == false`, with one short explanation string in its place.
- `XmbScreen` writes `xmbPreset` and `xmbSpeed`; every write bumps `prefsTick` through the existing listener path so the preview/engine sees it immediately.

### WebGL2 probe

- `XmbSupport` creates a small hidden `WebView` from the Activity context (Compose `AndroidView`, 1 dp, alpha 0, destroyed on disposal).
- It loads a local data URL with no network access, then evaluates `!!document.createElement('canvas').getContext('webgl2')`.
- Callback stores the boolean in `xmbSupported`. Missing callback, exception, or `PackageManager.FEATURE_WEBVIEW` absent means `false`.
- Probe runs on each Settings start, so a WebView update can restore the XMB option.

### `XmbWallpaperService` lifecycle

All WebView and Presentation calls run on the main thread. Engine callbacks already run there.

1. `onCreate`: read XMB prefs, register `MatrixDataStore` change listener.
2. `onSurfaceChanged`:
   - create `VirtualDisplay` named `XmbWallpaperDisplay` with width/height from the callback, `resources.displayMetrics.densityDpi`, `holder.surface`, and flags `VIRTUAL_DISPLAY_FLAG_PRESENTATION or VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY`;
   - create `displayContext = createDisplayContext(display)`, `WebView(displayContext)`, and `Presentation(displayContext, display)`;
   - configure `settings.javaScriptEnabled = true`, `settings.allowFileAccess = true`, black background, and a `WebViewClient` whose `onPageFinished` applies current preset/speed and marks JS ready;
   - load `file:///android_asset/xmb/index.html`, set the WebView as presentation content with `MATCH_PARENT`, and call `show()` inside a `try/catch` for `InvalidDisplayException`;
   - on later size changes, call `virtualDisplay.resize(...)` rather than rebuilding the WebView;
   - do not recreate the WebView on every `surfaceChanged` callback.
3. `onVisibilityChanged(true)`: `webView.onResume()` then `evaluateJavascript("window.setPaused && window.setPaused(false);", null)`. Hidden: JS pause first, then `webView.onPause()`.
4. Pref listener: call `window.setPreset(...)` or `window.setSpeed(...)` through `evaluateJavascript`; ignore calls before JS ready and reapply on `onPageFinished`.
5. If JS reports no WebGL2, set `xmbSupported=false`, clean up, and leave a black surface until the user switches engines.
6. `onSurfaceDestroyed` and `onDestroy`: remove listener, dismiss presentation, destroy WebView, release virtual display, clear references. No `destroy()` on resize.

### Vendored web assets

Copy only the rendering files from upstream `ps3xmbwave/` into `app/src/main/assets/xmb/`:

- `index.html`, `styles.css`;
- `background-gradients-day.js`, `background-gradients-night.js`;
- `spline-settings.js`, `particles-settings.js`, `settings-panels.js`;
- `spline-reverse.js`, `spline.js`, `particles.js`.

Skip `old-research/`, `dds/`, icons, favicon, Docker files, and reverse-engineering notes.

Modify only `index.html`:

- remove the two `createSettingsPanel(...)` calls so no overlay renders;
- keep the upstream script tags and renderer code intact;
- add a bridge after upstream config scripts and before the renderer IIFE:
  - `window.xmbWebGL2` reports the `webgl2` context result;
  - `window.setPaused(paused)` cancels/reschedules `requestAnimationFrame` and resets `prevFrameMs` on resume;
  - `window.setPreset(id)` writes `SPLINE_SETTINGS.gradientPreset` and, for `default`, the RGB triplet;
  - `window.setSpeed(percent)` scales `SPLINE_SETTINGS.flowSpeed` and `PARTICLE_SETTINGS.flowSpeed`;
  - `window.xmbReady = true` after both layers are created.

License and provenance:

- copy upstream `LICENSE` to `assets/xmb/LICENSE-MIT.txt`;
- add `assets/xmb/README.txt` with source URL, pinned commit SHA, MIT notice, and a list of local HTML-only changes;
- do not alter upstream JS or shader files.

## Risks and mitigations

| Risk | Mitigation |
| --- | --- |
| `Presentation.show()` throws on unsuitable display | Add `VIRTUAL_DISPLAY_FLAG_PRESENTATION`; catch and record unsupported. |
| WebView paste/copy from surface is CPU-heavy | Do not use `draw(Canvas)` or snapshots; render compositor output straight to the virtual display surface. |
| rAF keeps running while wallpaper hidden | JS pause before `WebView.onPause()`; resume only on `onVisibilityChanged(true)`. |
| WebView leak on resize or surface loss | Reuse on resize; full cleanup only on surface destroy/engine destroy. |
| WebGL2 unavailable | Capability probe hides XMB option; engine records late failure. |
| Lock-screen state unreadable below API 34 | Show neutral status text instead of incorrect "active" state. |
| Old backup lacks XMB keys | Codec supplies documented defaults. |

## Testing and verification

- Add pure JVM tests for `XmbPrefs` defaults, preset whitelist, gradient/RGB mapping, speed clamp, and multiplier.
- Run `./gradlew :app:testDebugUnitTest`, `./gradlew assembleDebug`, `./gradlew assembleRelease` with the existing JDK 17 and Termux aapt2 override setup.
- On-device checks:
  1. WebGL2-less WebView: XMB row hidden, explanation visible.
  2. Supported device: rain set on home and XMB on lock through the system picker.
  3. Both animations render; no view overlay or control panel appears.
  4. Hide/show home and lock: rAF pauses and resumes without a time jump.
  5. Change preset and speed while the engine is running; effect appears without relaunch.
  6. Rotate/resize; display resizes without recreating the WebView.
  7. Leave and re-enter Settings; no leaked WebView or presentation.
  8. Release APK still signs with the configured/dev key.

## Release scope

Implementation does not change version code/name or fastlane metadata. A separate release step bumps `versionCode`/`versionName` in `app/build.gradle.kts`, adds `fastlane/metadata/android/en-US/changelogs/<code>.txt`, and dispatches the existing release workflow.
