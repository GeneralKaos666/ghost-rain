# XMB Simplified Controls + Live Preview Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the XMB Advanced section, replace three tint sliders with a 2D hue/value pad + saturation slider, and add a collapsible live WebGL preview.

**Architecture:** A new `XmbPreview` WebView composable reuses the bundled XMB page and the shared `xmbApplyScript` payload. Tint is converted HSV↔RGB in pure Kotlin and still writes the existing `colorR/G/B` prefs. Advanced values remain stored and applied but lose their UI.

**Tech Stack:** Kotlin, Jetpack Compose Material3, WebView WebGL2, JUnit 4.

**Spec:** `docs/specs/2026-11-30-xmb-simplified-preview-design.md`

## Global Constraints

- JDK 17; compileSdk 37, targetSdk 35, minSdk 26.
- Dependencies only via `gradle/libs.versions.toml`; add no runtime dependency.
- No layout XML; no ViewBinding. Values XML is fine.
- All user-facing copy in `res/values/strings.xml`.
- New Kotlin files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Advanced params stay in `XmbPrefs.params`; removal is UI-only.
- All commits GPG-signed; verify with `git verify-commit HEAD`.

## Review Focus

1. Preview lifecycle: collapse, background, navigate away, rapid toggle — WebView must pause and destroy, never leak or double-run.
2. Preview page load: slow/failed page leaves a black card, no crash, no stale callback after destroy.
3. HSV edges: gray/black, saturation 0, hue 0/360, out-of-range values, round-trip accuracy.
4. Tint sync: reset and preset changes update the pad; own writes do not feed back or drift.
5. Advanced removal: hidden params still apply, reset, and back up; no UI or string references remain.

---

### Task 1: Pure HSV ↔ RGB conversion

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbColor.kt`
- Create: `app/src/test/java/org/ghostrain/XmbColorTest.kt`

**Interfaces:**
- Produces:
  - `internal data class XmbHsv(val hue: Float, val saturation: Float, val value: Float)`
  - `internal fun rgbToHsv(red: Int, green: Int, blue: Int): XmbHsv`
  - `internal fun hsvToRgb(hsv: XmbHsv): Triple<Int, Int, Int>`

- [ ] **Step 1: Write failing tests**

Create `XmbColorTest.kt` with SPDX header:

```kotlin
@Test fun `primary colors map to expected hue`() {
    assertEquals(0f, rgbToHsv(255, 0, 0).hue, 0.01f)
    assertEquals(120f, rgbToHsv(0, 255, 0).hue, 0.01f)
    assertEquals(240f, rgbToHsv(0, 0, 255).hue, 0.01f)
}

@Test fun `gray and black have zero saturation`() {
    assertEquals(0f, rgbToHsv(128, 128, 128).saturation, 0.001f)
    assertEquals(0f, rgbToHsv(0, 0, 0).value, 0.001f)
}

@Test fun `rgb round trips within one channel step`() {
    val colors = listOf(
        Triple(37, 89, 179),
        Triple(203, 89, 179),
        Triple(12, 200, 90),
        Triple(255, 255, 255)
    )
    for ((r, g, b) in colors) {
        val back = hsvToRgb(rgbToHsv(r, g, b))
        assertEquals(r.toFloat(), back.first.toFloat(), 1f)
        assertEquals(g.toFloat(), back.second.toFloat(), 1f)
        assertEquals(b.toFloat(), back.third.toFloat(), 1f)
    }
}

@Test fun `hsv values clamp`() {
    val red = hsvToRgb(XmbHsv(0f, 1f, 1f))
    assertEquals(red, hsvToRgb(XmbHsv(-30f, 2f, 2f)))
    assertEquals(red, hsvToRgb(XmbHsv(400f, 1f, 1f)))
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbColorTest --console=plain`

Expected: FAIL with unresolved `rgbToHsv` / `XmbHsv`.

- [ ] **Step 3: Implement `XmbColor.kt`**

Use the standard RGB→HSV and HSV→RGB algorithms:

- Normalize channels by `255f`.
- `max`/`min` determine value, saturation, and hue sector.
- Zero denominator returns saturation `0`.
- `hue` is degrees `0..360`; gray/black return `0`.
- `hsvToRgb` clamps hue/saturation/value, handles `hue == 360` as `0`, and rounds each channel with `roundToInt().coerceIn(0, 255)`.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbColorTest --console=plain`

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbColor.kt app/src/test/java/org/ghostrain/XmbColorTest.kt
git commit -S -m "feat: add XMB HSV color conversion"
git verify-commit HEAD
```

---

### Task 2: Move shared script builder

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbBridge.kt`
- Modify: `app/src/main/java/org/ghostrain/XmbWallpaperService.kt`
- Verify: `app/src/test/java/org/ghostrain/XmbBridgeScriptTest.kt`

**Interfaces:**
- Produces: `internal fun xmbApplyScript(values: Map<XmbParam, Float>, preset: String, speed: Int): String`.
- Consumes: `XmbParam`, `XmbTarget`.

- [ ] **Step 1: Move `xmbApplyScript`**

Cut the existing top-level function from `XmbWallpaperService.kt` and paste it into new `XmbBridge.kt` with the SPDX header and package. Keep the body byte-identical.

- [ ] **Step 2: Run the existing script test**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbBridgeScriptTest --console=plain`

Expected: PASS. Same package, so no test change.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbBridge.kt app/src/main/java/org/ghostrain/XmbWallpaperService.kt
git commit -S -m "refactor: share XMB apply script with preview"
git verify-commit HEAD
```

---

### Task 3: Preview WebView component

**Files:**
- Create: `app/src/main/java/org/ghostrain/XmbPreview.kt`
- Create: `app/src/test/java/org/ghostrain/XmbPreviewSourceTest.kt`

**Interfaces:**
- Consumes: `xmbApplyScript`, `XmbPrefs.readPreset`, `readSpeed`, `allParamValues`.
- Produces: `@Composable internal fun XmbPreview(animating: Boolean, snapshotVersion: Int, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Write the source-contract test**

`XmbPreviewSourceTest.kt` with SPDX header:

```kotlin
private val src = File("src/main/java/org/ghostrain/XmbPreview.kt").readText()

@Test fun `preview loads the bundled page`() =
    assertTrue(src.contains("file:///android_asset/xmb/index.html"))

@Test fun `preview applies shared script and pauses`() {
    assertTrue(src.contains("xmbApplyScript"))
    assertTrue(src.contains("window.setPaused"))
    assertTrue(src.contains("onPause()"))
    assertTrue(src.contains("onResume()"))
}

@Test fun `preview destroys the webview`() =
    assertTrue(src.contains("webView.destroy()"))
```

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPreviewSourceTest --console=plain`

Expected: FAIL because `XmbPreview.kt` does not exist.

- [ ] **Step 3: Implement `XmbPreview.kt`**

Behavior:

- `AndroidView` creates a `WebView`; store it in `remember { arrayOfNulls<WebView>(1) }`.
- Settings: `javaScriptEnabled = true`, `allowFileAccess = true`; `setBackgroundColor(android.graphics.Color.BLACK)`.
- Load `file:///android_asset/xmb/index.html`.
- `WebViewClient.onPageFinished`:
  - Return if `webViewHolder[0] !== view`.
  - Evaluate `window.xmbWebGL2 === true && window.xmbReady === true`.
  - On `"true"`, set `ready = true`; on anything else do nothing.
- `LaunchedEffect(ready, snapshotVersion)` when ready:
  - `webView.evaluateJavascript(xmbApplyScript(XmbPrefs.allParamValues(), XmbPrefs.gradientPreset(XmbPrefs.readPreset()), XmbPrefs.readSpeed()), null)`
- `LaunchedEffect(ready, animating)` when ready:
  - `animating` → `window.setPaused(false)`, `webView.onResume()`.
  - hidden → `window.setPaused(true)`, `webView.onPause()`.
  - Track a `paused` boolean to avoid duplicate calls.
- `DisposableEffect(Unit)`:
  - `window.setPaused(true)` best-effort, `webView.destroy()`, clear holder.
- If not ready or page fails, the card remains black.

- [ ] **Step 4: Run test to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPreviewSourceTest --console=plain`

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbPreview.kt app/src/test/java/org/ghostrain/XmbPreviewSourceTest.kt
git commit -S -m "feat: add live XMB preview WebView"
git verify-commit HEAD
```

---

### Task 4: Wire collapsible preview into XMB screen

**Files:**
- Modify: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt:155-157`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `XmbPreview`, `Card`, `remember`.
- Produces: `XmbSection(animating: Boolean, snapshotVersion: Int)`.

- [ ] **Step 1: Add strings**

```xml
<string name="xmb_preview_heading">Preview</string>
<string name="xmb_preview_show">Show preview</string>
<string name="xmb_preview_hide">Hide preview</string>
```

- [ ] **Step 2: Change `XmbSection` signature and add preview state**

```kotlin
internal fun XmbSection(animating: Boolean, snapshotVersion: Int) {
    ...
    var previewOpen by remember { mutableStateOf(false) }
```

After `DetailHeader`, add:

```kotlin
Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
) {
    Text(stringResource(R.string.xmb_preview_heading), modifier = Modifier.weight(1f))
    TextButton(onClick = { previewOpen = !previewOpen }) {
        Text(stringResource(if (previewOpen) R.string.xmb_preview_hide else R.string.xmb_preview_show))
    }
}
if (previewOpen) {
    Card(modifier = Modifier.fillMaxWidth()) {
        XmbPreview(
                animating = animating,
                snapshotVersion = snapshotVersion,
                modifier = Modifier.fillMaxWidth().height(400.dp)
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}
```

Add imports: `Row`, `Alignment`, `Card`.

- [ ] **Step 3: Update `SettingsScreen` call**

```kotlin
XmbSection(animating = resumed, snapshotVersion = prefsTick)
```

- [ ] **Step 4: Compile and run tests**

Run: `./gradlew :app:testDebugUnitTest :app:compileDebugKotlin --console=plain`

Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/java/org/ghostrain/SettingsScreen.kt app/src/main/res/values/strings.xml
git commit -S -m "feat: add collapsible XMB preview"
git verify-commit HEAD
```

---

### Task 5: Combined hue/value tint pad

**Files:**
- Modify: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/main/java/org/ghostrain/XmbPrefs.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `XmbColor` (`XmbHsv`, `rgbToHsv`, `hsvToRgb`), `XmbPrefs.writeColor`, `XmbFloatSlider`.
- Produces:
  - `XmbPrefs.writeColor(red: Int, green: Int, blue: Int)` — one batched `putAll`.
  - private `XmbTintPicker(red, green, blue, onColor)`.

- [ ] **Step 1: Add strings**

```xml
<string name="xmb_tint_heading">Tint</string>
<string name="xmb_tint_saturation">Saturation</string>
<string name="xmb_tint_swatch">Tint color</string>
<string name="xmb_tint_pad">Hue and brightness</string>
```

- [ ] **Step 2: Add batched color writer to `XmbPrefs`**

```kotlin
fun writeColor(red: Int, green: Int, blue: Int) {
    val r = params.first { it.key == "colorR" }
    val g = params.first { it.key == "colorG" }
    val b = params.first { it.key == "colorB" }
    MatrixDataStore.putAll(linkedMapOf(
            prefKey(r) to clampParam(r, red.toFloat()),
            prefKey(g) to clampParam(g, green.toFloat()),
            prefKey(b) to clampParam(b, blue.toFloat())
    ))
}
```

This produces one pref notification, so the pad does not flicker through
partial colors.

- [ ] **Step 3: Replace the tint loop in `XmbSection`**

```kotlin
if (preset == XmbPrefs.ORIGINAL_PRESET) {
    val red = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorR" })
    val green = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorG" })
    val blue = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorB" })
    XmbTintPicker(
            red = red.toInt(),
            green = green.toInt(),
            blue = blue.toInt(),
            onColor = { r, g, b -> XmbPrefs.writeColor(r, g, b) }
    )
}
```

- [ ] **Step 4: Implement `XmbTintPicker`**

State:

```kotlin
var hsv by remember { mutableStateOf(rgbToHsv(red, green, blue)) }
var lastWritten by remember { mutableStateOf(Triple(red, green, blue)) }
LaunchedEffect(red, green, blue) {
    val current = Triple(red, green, blue)
    if (current != lastWritten) {
        hsv = rgbToHsv(red, green, blue)
        lastWritten = current
    }
}
fun emit(next: XmbHsv) {
    hsv = next
    val rgb = hsvToRgb(next)
    lastWritten = rgb
    onColor(rgb.first, rgb.second, rgb.third)
}
```

Layout:

- Heading row: `Text(xmb_tint_heading)`, swatch `Box(Modifier.size(32.dp).background(Color(red, green, blue)))`.
- 2D pad: `Canvas` full width, `height(160.dp)`, `onSizeChanged` stores `IntSize`.
  - Background: horizontal hue gradient (`hue = 0,60,...,360`) at current saturation, then vertical transparent→black overlay.
  - Drag: `detectDragGestures` updates `emit(hsv.copy(hue = x/width*360, value = 1 - y/height))`.
  - Thumb: white circle at `(hue/360*width, (1-value)*height)` with dark outline.
  - Semantics: `contentDescription = stringResource(R.string.xmb_tint_pad)`.
- Saturation: `XmbFloatSlider(label = xmb_tint_saturation, value = hsv.saturation, min = 0f, max = 1f, step = 0.01f, decimals = 2, onValue = { emit(hsv.copy(saturation = it)) })`.

- [ ] **Step 5: Compile and run tests**

Run: `./gradlew :app:testDebugUnitTest :app:compileDebugKotlin --console=plain`

Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/main/res/values/strings.xml
git commit -S -m "feat: add combined HSV tint pad"
git verify-commit HEAD
```

---

### Task 6: Remove Advanced UI

**Files:**
- Modify: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/main/java/org/ghostrain/XmbPrefs.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Removes: `XmbPrefs.advancedParams`.
- Keeps: all `XmbParam` entries, `advancedGroup` metadata, engine apply, reset, backup.

- [ ] **Step 1: Remove UI**

From `XmbSection` delete:

- `advancedOpen` state.
- `Spacer` + `TextButton` advanced toggle.
- `if (advancedOpen) { ... }` group loop.

- [ ] **Step 2: Remove unused helper**

Delete `val advancedParams: List<XmbParam>` from `XmbPrefs`.

- [ ] **Step 3: Remove advanced-only strings**

Delete `xmb_advanced_toggle`, `xmb_advanced_hide`, `xmb_advanced_wave_model`, `xmb_advanced_reverse_pipeline`, `xmb_advanced_distortion_ffd`, `xmb_advanced_particle_extras`.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :app:testDebugUnitTest :app:compileDebugKotlin --console=plain`

Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/main/res/values/strings.xml
git commit -S -m "refactor: remove XMB advanced controls"
git verify-commit HEAD
```

---

### Task 7: Full verification and device pass

**Files:** none.

- [ ] **Step 1: Run full gates**

Run: `./gradlew :app:testDebugUnitTest assembleDebug assembleRelease --console=plain`

Expected: BUILD SUCCESSFUL, 0 failures/errors; both APKs.

- [ ] **Step 2: Device checks**

Install the debug APK and verify:

- XMB screen opens with preview closed.
- Show preview → 400dp card animates; change preset/tint/speed → preview updates live.
- Hide preview → animation stops; CPU drops.
- Leave/re-enter XMB screen → no crash or leak.
- Advanced toggle and groups are gone.
- Tint pad + saturation slider write color; tint hidden on non-Original.
- Reset restores preset/speed/params.
- Wallpaper engine still active and controls still apply.

- [ ] **Step 3: No commit**

Verification produces no source change.
