# Dual-Engine WebGL XMB Wallpaper Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship one APK with two independently selectable live wallpapers: the existing Matrix rain engine and a WebGL2 XMB wave engine hosted in a WebView on a virtual display.

**Architecture:** Add a second `WallpaperService` beside `MatrixWallpaperService`. Its engine creates a `VirtualDisplay` with `VIRTUAL_DISPLAY_FLAG_PRESENTATION or VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY`, hosts a `WebView` in a `Presentation`, and drives vendored upstream WebGL2 assets through a tiny JS bridge. Compose settings gain XMB presets, speed, and two picker buttons; capability probing hides the XMB option on devices without WebGL2.

**Tech Stack:** Kotlin, Android framework `WallpaperService`/`DisplayManager`/`WebView`, Jetpack Compose Material3, DataStore Preferences, JUnit JVM tests, upstream WebGL2/JS assets pinned to commit `1ec453a9dddec5448d615116ff428349f42d454e`.

**Spec:** `docs/specs/2026-11-30-xmb-webgl-wallpaper-design.md`

## Global Constraints

- JDK 17; `compileSdk 37`, `targetSdk 35`, `minSdk 26`.
- Dependencies only via `gradle/libs.versions.toml`; add no runtime dependency.
- No layout XML and no ViewBinding. Values XML and code-created Views are fine.
- `MatrixWallpaperService.kt` and `RainRenderer.kt` stay dependency-free and unchanged.
- All user-facing copy in `res/values/strings.xml`.
- New Kotlin files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Pref keys/defaults only in `XmbPrefs.kt`; writes go through `MatrixDataStore` (and thus `PrefWriteQueue`).
- Upstream JS/shader files stay unmodified; HTML bridge changes only.
- All commits are GPG-signed: use `git commit -S -m "..."`; unlock with `sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"` once per session.
- Build on Termux uses the existing optional `aapt2Override` in `local.properties`; do not commit that file.

## Review Focus

- **Virtual display missing presentation flag:** `Presentation.show()` throws. Task 6 adds a source assertion test for both flags and a device check.
- **rAF keeps running while hidden:** expected behavior is GPU sleep. Task 2 adds an asset test for `cancelAnimationFrame` in `setPaused`.
- **No WebGL2 context:** expected behavior is hidden XMB option, not a black picker entry. Task 1 pins default/whitelist behavior; Task 5 owns probe behavior; Task 9 checks on device.
- **WebView recreated on every resize:** expected behavior is `virtualDisplay.resize` reuse. Task 6 adds a source assertion test.
- **Old backup without XMB keys:** expected behavior is defaults, no import failure. Task 8 adds a round-trip test for all three keys.

---

### Task 1: XMB pref logic

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbPrefs.kt`
- Test: `app/src/test/java/org/ghostrain/XmbPrefsTest.kt`

**Interfaces:**
- Consumes: `MatrixDataStore.getString/getInt/getBoolean/putString/putInt/putBoolean`.
- Produces: `XmbPrefs.KEY_PRESET/KEY_SPEED/KEY_SUPPORTED`, `DEFAULT_PRESET`, `DEFAULT_SPEED`, `MIN_SPEED`, `MAX_SPEED`, `PRESET_IDS`, `preset(id: String?): String`, `gradientPreset(id: String): String`, `presetRgb(id: String): Triple<Int, Int, Int>?`, `clampSpeed(value: Int): Int`, `speedMultiplier(value: Int): Float`, `supportedFrom(value: Boolean?): Boolean`, `readPreset(): String`, `readSpeed(): Int`, `readSupported(): Boolean`, `writePreset(id: String)`, `writeSpeed(percent: Int)`, `writeSupported(ok: Boolean)`.

- [ ] **Step 1: Write failing tests for defaults, whitelist, mappings, and bounds**

```kotlin
class XmbPrefsTest {
    @Test fun `default preset is ocean night`() =
        assertEquals("08_night", XmbPrefs.DEFAULT_PRESET)

    @Test fun `unknown preset falls back to default`() =
        assertEquals(XmbPrefs.DEFAULT_PRESET, XmbPrefs.preset("bogus"))

    @Test fun `preset ids are whitelisted`() =
        assertEquals(listOf("default", "08_night", "09_night", "12_day"), XmbPrefs.PRESET_IDS)

    @Test fun `gradient preset mapping is exact`() {
        assertEquals("12_day", XmbPrefs.gradientPreset("12_day"))
        assertEquals("default", XmbPrefs.gradientPreset("default"))
    }

    @Test fun `rgb only applies to default preset`() {
        assertEquals(Triple(37, 89, 179), XmbPrefs.presetRgb("default"))
        assertNull(XmbPrefs.presetRgb("08_night"))
    }

    @Test fun `speed clamps to 25 through 200`() {
        assertEquals(25, XmbPrefs.clampSpeed(1))
        assertEquals(200, XmbPrefs.clampSpeed(999))
        assertEquals(100, XmbPrefs.clampSpeed(100))
    }

    @Test fun `speed multiplier is percent over 100`() {
        assertEquals(1f, XmbPrefs.speedMultiplier(100))
        assertEquals(2f, XmbPrefs.speedMultiplier(200))
    }
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest`
Expected: FAIL with unresolved `XmbPrefs`.

- [ ] **Step 3: Implement `XmbPrefs` in `app/src/main/java/org/ghostrain/XmbPrefs.kt`**

Use keys `xmbPreset`, `xmbSpeed`, `xmbSupported`; defaults `08_night`, `100`, `true`. Read/write wrappers call `MatrixDataStore` with the constants. Pure functions contain no Android imports so the tests stay JVM-only.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/test/java/org/ghostrain/XmbPrefsTest.kt
git commit -S -m "feat: add XMB wallpaper preference logic"
```

### Task 2: Vendor XMB assets and JS bridge

**Files:**
- Create: `app/src/main/assets/xmb/index.html` (modified upstream copy), `styles.css`, `background-gradients-day.js`, `background-gradients-night.js`, `spline-settings.js`, `particles-settings.js`, `settings-panels.js`, `spline-reverse.js`, `spline.js`, `particles.js`, `LICENSE-MIT.txt`, `README.txt`
- Test: `app/src/test/java/org/ghostrain/XmbAssetsTest.kt`

**Interfaces:**
- Consumes: upstream files at commit `1ec453a9dddec5448d615116ff428349f42d454e`; preset ids and RGB values from `XmbPrefs`.
- Produces: JS globals `window.xmbWebGL2`, `window.xmbReady`, `window.setPaused(Boolean)`, `window.setPreset(String)`, `window.setSpeed(Number)` consumed by Task 6.

- [ ] **Step 1: Write failing asset contract test**

```kotlin
class XmbAssetsTest {
    private val dir = File("src/main/assets/xmb")

    @Test fun `required upstream files are bundled`() = listOf(
        "index.html", "styles.css", "background-gradients-day.js",
        "background-gradients-night.js", "spline-settings.js",
        "particles-settings.js", "settings-panels.js", "spline-reverse.js",
        "spline.js", "particles.js"
    ).forEach { assertTrue(it, File(dir, it).isFile) }

    @Test fun `control panels are removed`() =
        assertFalse(File(dir, "index.html").readText().contains("createSettingsPanel("))

    @Test fun `bridge exposes pause preset speed and readiness`() {
        val html = File(dir, "index.html").readText()
        listOf("window.xmbWebGL2", "window.xmbReady", "window.setPaused",
               "window.setPreset", "window.setSpeed", "cancelAnimationFrame")
            .forEach { assertTrue(it, html.contains(it)) }
    }

    @Test fun `license and provenance are bundled`() {
        assertTrue(File(dir, "LICENSE-MIT.txt").readText().contains("MIT License"))
        assertTrue(File(dir, "README.txt").readText()
            .contains("1ec453a9dddec5448d615116ff428349f42d454e"))
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbAssetsTest`
Expected: FAIL because asset folder does not exist.

- [ ] **Step 3: Copy upstream files and license notice**

Copy the listed files from `ps3xmbwave/` at the pinned commit. Skip `old-research/`, `dds/`, icons, favicon, and Docker files. Copy upstream `LICENSE` to `LICENSE-MIT.txt`. Write `README.txt` with source URL, pinned SHA, MIT notice, and the HTML-only changes made in Step 4.

- [ ] **Step 4: Modify only `index.html`**

In `index.html`:
- remove both `createSettingsPanel({...})` calls;
- keep script tags and renderer code intact;
- set `window.xmbWebGL2 = !!gl` immediately after the `webgl2` context request, and keep the existing early return when context creation fails;
- add the bridge after the config scripts: `setPaused` cancels the stored rAF id and sets a paused flag; resume resets `prevFrameMs` before requesting a new frame; `setPreset(id)` whitelists via `XmbPrefs.PRESET_IDS`-equivalent ids, assigns `SPLINE_SETTINGS.gradientPreset`, and for `default` assigns RGB `37, 89, 179`; `setSpeed(percent)` clamps to `25..200`, divides by 100, and assigns that multiplier times `0.18` to `SPLINE_SETTINGS.flowSpeed` and `PARTICLE_SETTINGS.flowSpeed`; set `window.xmbReady = true` after both layers are created.

- [ ] **Step 5: Run test to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbAssetsTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/assets/xmb app/src/test/java/org/ghostrain/XmbAssetsTest.kt
git commit -S -m "feat: bundle XMB WebGL assets with wallpaper bridge"
```

### Task 3: Manifest, metadata, and strings

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/xml/xmb_wallpaper.xml`

**Interfaces:**
- Consumes: `SettingsActivity`, existing `@drawable/ic_launcher`, `R.string.wp_xmb_desc` created in this task.
- Produces: component `org.ghostrain.XmbWallpaperService` (class added in Task 6); string resources used by Tasks 5, 7, and 9.

- [ ] **Step 1: Add manifest entry and metadata**

Add a second `<service>` for `.XmbWallpaperService` with `android:exported="true"`, `android:permission="android.permission.BIND_WALLPAPER"`, the `android.service.wallpaper.WallpaperService` intent filter, and `meta-data android:name="android.service.wallpaper"` → `@xml/xmb_wallpaper`. Change `<uses-feature android:name="android.software.live_wallpaper" />` to `android:required="true"`. Keep rain service unchanged.

- [ ] **Step 2: Add wallpaper metadata**

Create `xmb_wallpaper.xml` mirroring `wallpaper.xml`: thumbnail `@drawable/ic_launcher`, description `@string/wp_xmb_desc`, `android:settingsActivity="org.ghostrain.SettingsActivity"`.

- [ ] **Step 3: Add strings**

Add exactly these names: `wp_xmb_desc`, `title_xmb`, `nav_xmb_subtitle`, `xmb_preset_heading`, `xmb_preset_original`, `xmb_preset_ocean_night`, `xmb_preset_violet_night`, `xmb_preset_sunset_day`, `xmb_speed`, `xmb_unsupported`, `action_set_rain_wallpaper`, `action_set_xmb_wallpaper`, `setup_rain_active`, `setup_xmb_active`, `setup_screen_unknown`. Copy must tell the user to choose home or lock in the system picker.

- [ ] **Step 4: Verify resource compile**

Run: `./gradlew :app:processDebugResources`
Expected: BUILD SUCCESSFUL. `XmbWallpaperService` does not exist yet, so do not run a full assemble in this task.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/AndroidManifest.xml app/src/main/res/xml/xmb_wallpaper.xml app/src/main/res/values/strings.xml
git commit -S -m "feat: register XMB wallpaper service metadata"
```

### Task 4: Parameterized picker launcher and active-state check

**Files:**
- Modify: `app/src/main/java/org/ghostrain/WallpaperActions.kt`

**Interfaces:**
- Consumes: `ComponentName`, `WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER`, `EXTRA_LIVE_WALLPAPER_COMPONENT`.
- Produces: `setRainWallpaper(context: Context)`, `setXmbWallpaper(context: Context)`, `isWallpaperActive(context: Context, which: Int, component: ComponentName): Boolean?` (`null` means unknown on API < 34), and existing `isOurWallpaperActive(context: Context): Boolean` retained for rain compatibility.

- [ ] **Step 1: Refactor launcher to take a component**

Replace the hard-coded rain `ComponentName` in `setWallpaper` with a `component: ComponentName` parameter. Add `setRainWallpaper` and `setXmbWallpaper` wrappers. Keep the fallback chain and toast unchanged.

- [ ] **Step 2: Add per-screen active check**

`isWallpaperActive` returns `true`/`false` from `WallpaperManager.getWallpaperInfo(which)` on API 34+; below 34, return `true`/`false` for `FLAG_SYSTEM` from the existing `wallpaperInfo` call and `null` for `FLAG_LOCK`. Compare returned `info.component` to the requested component. Keep `isOurWallpaperActive` delegating to the home-screen rain check.

- [ ] **Step 3: Verify compile**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL. Full assemble still fails until Task 6 adds the service class; use `compileDebugKotlin` only if the manifest reference causes aapt failure, then continue to Task 6 before assembling.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/org/ghostrain/WallpaperActions.kt
git commit -S -m "feat: allow picking either wallpaper engine"
```

### Task 5: WebGL2 capability probe

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbSupport.kt`

**Interfaces:**
- Consumes: `XmbPrefs.writeSupported(Boolean)`, `LocalContext`, Compose `DisposableEffect`, `AndroidView`.
- Produces: `@Composable fun rememberXmbWebGl2Supported(): Boolean`.

- [ ] **Step 1: Implement hidden probe composable**

Create a 1 dp, alpha-0 `WebView` through `AndroidView` on the Activity context. Enable JavaScript only. Load a local data URL, then in `WebViewClient.onPageFinished` evaluate `!!document.createElement('canvas').getContext('webgl2')`; callback parses `"true"`, writes it with `XmbPrefs.writeSupported`, and updates a `mutableStateOf` returned to callers. Missing callback, exception, or absent `PackageManager.FEATURE_WEBVIEW` writes `false`. Destroy the WebView in `DisposableEffect.onDispose`.

- [ ] **Step 2: Add pure fallback test**

Append to `app/src/test/java/org/ghostrain/XmbPrefsTest.kt`:

```kotlin
@Test fun `support default is true and stored false is preserved`() {
    assertEquals(true, XmbPrefs.supportedFrom(null))
    assertEquals(false, XmbPrefs.supportedFrom(false))
}
```

Implement `XmbPrefs.supportedFrom(value: Boolean?): Boolean = value ?: true` in Task 1's file and call it from `readSupported()`.

- [ ] **Step 3: Run tests and compile**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest :app:compileDebugKotlin`
Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbSupport.kt app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/test/java/org/ghostrain/XmbPrefsTest.kt
git commit -S -m "feat: probe WebGL2 support for XMB option"
```

### Task 6: XMB wallpaper engine

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbWallpaperService.kt`
- Test: `app/src/test/java/org/ghostrain/XmbEngineSourceTest.kt`

**Interfaces:**
- Consumes: assets from Task 2; `XmbPrefs` from Task 1; `MatrixDataStore.addOnChangeListener/removeOnChangeListener`.
- Produces: `XmbWallpaperService` referenced by Task 3 manifest and Task 4 launcher.

- [ ] **Step 1: Write failing source contract test**

```kotlin
class XmbEngineSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbWallpaperService.kt").readText()

    @Test fun `virtual display uses presentation and own-content flags`() {
        assertTrue(src.contains("VIRTUAL_DISPLAY_FLAG_PRESENTATION"))
        assertTrue(src.contains("VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY"))
    }

    @Test fun `resize reuses virtual display`() =
        assertTrue(src.contains("virtualDisplay.resize"))

    @Test fun `visibility pauses JavaScript before WebView`() {
        val pause = src.indexOf("window.setPaused")
        val webPause = src.indexOf("webView.onPause")
        assertTrue(pause >= 0 && webPause > pause)
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbEngineSourceTest`
Expected: FAIL because source file does not exist.

- [ ] **Step 3: Implement service and engine**

`XmbWallpaperService.onCreateEngine()` returns `XmbEngine`. In `onCreate`, read prefs and register a stored listener property. In `onSurfaceChanged`, create the `VirtualDisplay` when missing using width/height from callback, display density, `holder.surface`, and flags `VIRTUAL_DISPLAY_FLAG_PRESENTATION or VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY`; otherwise call `virtualDisplay.resize(width, height, densityDpi)`. Create `displayContext = createDisplayContext(display)`, `WebView(displayContext)`, and `Presentation(displayContext, display)`; configure JavaScript/file access, black background, and a `WebViewClient` whose `onPageFinished` sets `jsReady` and applies `window.setPreset("...")` and `window.setSpeed(...)` from `XmbPrefs`. Use whitelisted preset ids only. Call `presentation.show()` in a `try/catch` for `InvalidDisplayException`; on failure or missing WebGL2, call `XmbPrefs.writeSupported(false)` and clean up. Pref listener reapplies preset/speed when `jsReady`. `onVisibilityChanged(true)` calls `webView.onResume()` then JS resume; hidden calls JS pause then `webView.onPause()`. `onSurfaceDestroyed` and `onDestroy` dismiss presentation, destroy WebView, release virtual display, and remove listener; do not destroy WebView on resize.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbEngineSourceTest :app:assembleDebug`
Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbWallpaperService.kt app/src/test/java/org/ghostrain/XmbEngineSourceTest.kt
git commit -S -m "feat: render XMB WebGL wallpaper through virtual display"
```

### Task 7: Compose settings for both engines

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt`, `app/src/main/java/org/ghostrain/MainScreen.kt`

**Interfaces:**
- Consumes: `SCREEN_HUD`/`SCREEN_RAIN` nav pattern, `DetailHeader`, `HudSlider`, `XmbPrefs`, `WallpaperActions`, `rememberXmbWebGl2Supported`, strings from Task 3.
- Produces: `SCREEN_XMB = "xmb"`, `XmbSection(snapshotVersion: Int)`, two picker buttons in the main screen.

- [ ] **Step 1: Write failing test for screen constant and strings**

Append to `app/src/test/java/org/ghostrain/XmbPrefsTest.kt`:

```kotlin
@Test fun `xmb screen id is stable`() = assertEquals("xmb", SCREEN_XMB)
```

`SCREEN_XMB` is defined in `SettingsScreen.kt` as an `internal const val`; JVM tests can reference it because the test source set is a friend module.

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest`
Expected: FAIL with unresolved `SCREEN_XMB`.

- [ ] **Step 3: Implement `XmbSection` and nav wiring**

Create `XmbScreen.kt` with preset buttons for `default`, `08_night`, `09_night`, `12_day` using the Task 3 strings, and a `HudSlider` for speed using `XmbPrefs.MIN_SPEED/MAX_SPEED`. Writes go through `XmbPrefs.writePreset/writeSpeed`. No preview and no WebView in this screen. In `SettingsScreen.kt`, add `SCREEN_XMB`, whitelist it in `effectiveScreen`, add the title string, and route to `XmbSection(snapshotVersion = prefsTick)`.

- [ ] **Step 4: Rework main setup card into two engine rows**

In `MainScreen.kt`, keep the existing `lastAppliedVersion`/`updatePromptDismissed` behavior, but show one row per engine: rain row always visible with `action_set_rain_wallpaper`; XMB row visible only when `rememberXmbWebGl2Supported()` is true, with `action_set_xmb_wallpaper`. Show `setup_rain_active` / `setup_xmb_active` when known, and `setup_screen_unknown` for API < 34 lock state. Do not claim silent apply; buttons only launch the picker.

- [ ] **Step 5: Run tests and assemble**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/java/org/ghostrain/SettingsScreen.kt app/src/main/java/org/ghostrain/MainScreen.kt app/src/test/java/org/ghostrain/XmbPrefsTest.kt
git commit -S -m "feat: add XMB settings and dual wallpaper setup"
```

### Task 8: Backup round-trip coverage

**Files:**
- Modify: `app/src/test/java/org/ghostrain/SettingsBackupTest.kt`

**Interfaces:**
- Consumes: generic `SettingsBackup.serialize/parse`, `XmbPrefs` keys.
- Produces: regression test only; no production change needed because serialize/parse already carries every snapshot key.

- [ ] **Step 1: Write failing round-trip test**

```kotlin
@Test fun `XMB keys round-trip through backup`() {
    val input = mapOf<String, Any>(
        XmbPrefs.KEY_PRESET to "09_night",
        XmbPrefs.KEY_SPEED to 150,
        XmbPrefs.KEY_SUPPORTED to true
    )
    val parsed = SettingsBackup.parse(SettingsBackup.serialize(input))
    assertEquals("09_night", parsed[XmbPrefs.KEY_PRESET])
    assertEquals(150, parsed[XmbPrefs.KEY_SPEED])
    assertEquals(true, parsed[XmbPrefs.KEY_SUPPORTED])
}
```

- [ ] **Step 2: Run test to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.SettingsBackupTest`
Expected: PASS. If this fails, fix only the test's input map to match the file's existing helper conventions; do not add key-specific production code.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/org/ghostrain/SettingsBackupTest.kt
git commit -S -m "test: cover XMB keys in settings backup"
```

### Task 9: Full verification

**Files:** none (verification only)

- [ ] **Step 1: Run all JVM tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS.

- [ ] **Step 2: Run debug and release builds**

Run: `./gradlew assembleDebug assembleRelease`
Expected: BUILD SUCCESSFUL; release output `app/build/outputs/apk/release/app-release.apk` signed with configured or dev key.

- [ ] **Step 3: Device checks**

Install the debug APK. On a device whose WebView lacks WebGL2, confirm the XMB row is hidden. On a supported device, set rain on home and XMB on lock through the system picker; confirm both animate, no control panels appear, hidden surfaces pause animation, preset/speed changes apply live, and rotation resizes without recreating the WebView. Confirm leaving and re-entering Settings leaks no WebView.

- [ ] **Step 4: No commit**

Verification produces no source change. If a failure is found, fix it in the owning task and commit that fix separately.

## Final handoff

After Task 9 passes, report the tested APK paths and the device-check result. Version bump and fastlane changelog belong to a separate release step, as stated in the spec.
