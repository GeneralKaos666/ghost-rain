# Quality Remediation Implementation Plan

> **Status:** Tasks 1–15 and Task 16 Steps 1–3 and 5 shipped. Task 16 Step 4 verified the frame-cost half on device on 2026-11-29; the visual banding half still needs human eyes because no image reading was used. Checkboxes reflect shipped code, not manual verification. The glyph-pool step shipped in the follow-up work recorded in `docs/plans/2026-11-29-follow-up-quality.md`.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix every finding from the 2026-11-29 whole-repo review: restore deleted artifacts, make pref persistence order-safe, remove per-frame and per-composition waste, split the oversized settings file, and close the test/CI/release gaps.

**Architecture:** Move every decision-bearing value and every Android-free algorithm into small pure-Kotlin objects (`HudPrefs`, `RainPrefs`, `HudLayout`, `ProcStats`, `NetFormat`, `PrefWriteQueue`) that JVM unit tests can pin. The wallpaper engine and the Compose screens then keep only wiring. Persistence becomes a single ordered writer instead of one coroutine per write. Compose screens are split by screen, and composition-time side effects become effects.

**Tech Stack:** Kotlin 2.2.21, AGP 9.4.1, Gradle 9.8, Compose BOM 2026.08.00, Material3, DataStore Preferences, JUnit 4.13.2 (plain JVM; no Robolectric, no Mockito, no Compose UI test artifacts).

**Spec:** Findings inventory below (the 2026-11-29 review is the specification; no separate spec doc exists).

## Global Constraints

- Build on Termux: `android.aapt2FromMavenOverride` in `gradle.properties` stays untouched.
- Gate for every task: `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` both pass. Tasks 14-15 also run `./gradlew :app:assembleRelease`.
- No new dependencies except the single version bump in Task 15. No Robolectric, Mockito, or `androidx.compose.ui:ui-test-junit4`.
- `MatrixWallpaperService.kt` and `RainRenderer.kt` stay dependency-free (framework + stdlib only). Shared logic goes to dependency-free Kotlin objects.
- No layout XML, no ViewBinding. UI text lives in `res/values/strings.xml`; HUD glyph text (`RAM`, `DISK`, `UP`, bar art) is wallpaper content, not UI copy, and stays in code.
- `minSdk 26`, `targetSdk 35`, `compileSdk 37`, `sourceCompatibility/targetCompatibility = 17`.
- Every new `.kt` file starts with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Conventional Commits. One finding cluster per commit. No commit mixes a refactor with a behavior change.
- Never persist a filtered list bare: `HudPrefs.mergeOrderOnSave` remains the only order writer.

## Findings Inventory (spec)

| ID | Finding | Task |
|----|---------|------|
| C1 | `LICENSE` deleted from the working tree while all sources are GPL-3.0-or-later | 1 |
| C2 | `app/src/main/assets/VT323-Regular.ttf` deleted while `MatrixWallpaperService.kt:89` and `RainPreview.kt:90` load it | 1 |
| R1 | `MatrixDataStore` writes via `io.launch` on `Dispatchers.IO`: arrival order at DataStore is not call order, so bursts persist a stale value | 5 |
| R2 | `MatrixWallpaperService.kt:200` `\|\| hud.isEmpty()` regathers stats every frame when the HUD is empty | 8 |
| R3 | `SettingsScreen.kt:1076,1136` write state and show Toasts during composition | 10 |
| R4 | `SettingsScreen.kt:274` runs PackageManager/WallpaperManager IPC on every `prefsTick` | 10 |
| R5 | `SettingsScreen.kt` is 1204 lines | 9 |
| R6 | Every UI string is a Kotlin literal; `strings.xml` has two entries | 12 |
| R7 | CI installs SDK 34 against `compileSdk 37` and never runs unit tests | 14 |
| R8 | No `fastlane/.../changelogs/25.txt` for `versionCode 25` | 14 |
| R9 | `LayoutsRepo` KDoc still describes the removed HOME/LOCK split | 13 |
| O1 | Pref defaults duplicated across `RainSettings`, `RAIN_INT_DEFS`, slider literals, `LAYOUT_INT_DEFS`, `"KEEP//HUD"` | 2, 4 |
| O2 | `RainSettings.fromSnapshot` clamps some fields, not `rainSpeed`/`rainFontSize` | 4 |
| O3 | Dead code: `MatrixDataStore.remove/clear`, `RainSettings.fromPrefs/fromMap`, unused catalog entries, stale `Task N`/`Phase N` comments, `WALLPAPER_SPEC.md` reference | 2, 5, 13 |
| O4 | Snapshot is updated before the async write and write failures are swallowed | 5 |
| O5 | No-op `@Suppress("UNUSED_EXPRESSION") snapshotVersion` statements and wrong "subscribed" comments | 10 |
| O6 | `HudPrefs.keyOf` used in engine but raw keys in settings | 2 |
| O7 | `RainRenderer.draw` recomputes glyph weights and `Color.HSVToColor` per glyph per frame | 16 |
| O8 | Stats gathering does binder calls on the engine main thread | 8 |
| O9 | `memInfo()` compiles a `Regex` per line | 6 |
| O10 | `currentLayout` uses `remember`, losing the label on rotation | 10 |
| O11 | `HueBar` has no adjustable semantics; TalkBack cannot change hue | 11 |
| O12 | Engine and preview clamp the HUD panel differently | 3 |
| O13 | Test gaps: `LayoutsRepo` round-trip, order edge cases, clamp coverage, address priority | 3, 4, 7, 13 |
| O14 | `datastore-preferences` pinned at 1.0.0 | 15 |
| O15 | `isMinifyEnabled = true` with no proguard configuration | 14 |
| O16 | Doc moves `docs/superpowers/*` → `docs/*` uncommitted | 13 |

## Review Focus

1. Slider-drag write burst followed by an immediate process kill: the last value the user saw is the value on next launch. Pinned by Task 5.
2. Legacy or corrupt pref values (`Long`, `0`, `100000`): rendering stays in range and nothing crashes. Pinned by Task 4.
3. Degenerate surfaces (HUD panel wider or taller than the surface, tiny preview): the panel stays fully on screen and the engine output matches the preview. Pinned by Task 3.
4. HUD with every element disabled or a blank title: no per-frame stat work and no crash. Pinned by Task 8.
5. Layout JSON written by older builds (unknown keys, missing `hudDynamic`, escaped quotes, trailing garbage): loads, round-trips, never throws. Pinned by Task 13.

## Dependency Order

T1 → {T2, T3, T4, T5, T6, T7} → T8 → {T9 → T10, T11, T12} → T13 → {T14, T15} → T16. T16 touches only `RainRenderer.kt` and may run any time after T3.

---

### Task 1: Restore deleted artifacts and record the baseline

**Files:**
- Restore: `LICENSE`, `app/src/main/assets/VT323-Regular.ttf`

**Interfaces:**
- Consumes: nothing
- Produces: a clean baseline where `git status` shows only the docs move (handled in Task 13)

- [x] **Step 1: Restore both files from HEAD**

```bash
cd /data/data/com.termux/files/home/repos/ghost-rain
git checkout -- LICENSE app/src/main/assets/VT323-Regular.ttf
```

- [x] **Step 2: Verify the restore**

Run: `git status --short`
Expected: no `D LICENSE` and no `D app/src/main/assets/VT323-Regular.ttf` line. `ls -l LICENSE app/src/main/assets/VT323-Regular.ttf` shows both files.

- [x] **Step 3: Record the baseline test run**

Run: `./gradlew :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 4: Create the working branch**

```bash
git switch -c fix/quality-remediation
```

- [x] **Step 5: Commit**

Nothing to commit; the restore returns the tree to HEAD content. Proceed to Task 2.

---

### Task 2: One source for HUD/rain defaults, layout tables, and palette

**Files:**
- Modify: `app/src/main/java/org/ghostrain/HudPrefs.kt`
- Create: `app/src/main/java/org/ghostrain/RainPrefs.kt`
- Create: `app/src/main/java/org/ghostrain/HudPalette.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixDataStore.kt`
- Modify: `app/src/main/java/org/ghostrain/PreviewBridge.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt`
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt` and `RainPreview.kt` (key/default references only)
- Test: `app/src/test/java/org/ghostrain/PrefsLogicTest.kt`
- Test: `app/src/test/java/org/ghostrain/HudPaletteTest.kt` (new)

**Interfaces:**
- Consumes: nothing
- Produces:
  - `HudPrefs.TITLE_DEFAULT: String = "KEEP//HUD"`
  - `HudPrefs.HUD_DYNAMIC_DEFAULT: Boolean = false`
  - `HudPrefs.LAYOUT_BOOLS: List<String>` = `hud`, `el_title`, `el_ram`, `el_disk`, `el_bat`, `el_cpu`, `el_net`, `el_up`, `redactIp`
  - `HudPrefs.LAYOUT_INTS: List<String>` = `hudX`, `hudPos`, `hudScale`
  - `HudPrefs.LAYOUT_INT_DEFAULTS: List<Int>` = `50, 50, 100`
  - `HudPrefs.intDefault(key: String): Int`, `HudPrefs.boolDefault(key: String): Boolean`
  - `RainPrefs.intDefaults: Map<String, Int>`, `RainPrefs.glyphKeys: List<String>`, `RainPrefs.intDefault(key: String): Int`
  - `RainPrefs` range constants: `SPEED_MIN=10`, `SPEED_MAX=300`, `HUE_MIN=0`, `HUE_MAX=360`, `FONT_MIN=50`, `FONT_MAX=200`, `SHIMMER_MIN=0`, `SHIMMER_MAX=100`, `LEN_MIN=1`, `LEN_MAX=50`, `FPS_MIN=10`, `FPS_MAX=60`
  - `HudPalette.LEGACY_TEXT_COLOR`, `HudPalette.LEGACY_PANEL_COLOR`, `HudPalette.colors(dynamic: Boolean, systemText: Int, systemPanel: Int): HudColors`, `HudPalette.HudColors(text: Int, panel: Int)`

- [x] **Step 1: Write the failing tests**

In `PrefsLogicTest.kt` add:

```kotlin
@Test fun hudLayoutTablesMatchDefaults() {
    assertEquals(listOf("hudX", "hudPos", "hudScale"), HudPrefs.LAYOUT_INTS)
    assertEquals(listOf(50, 50, 100), HudPrefs.LAYOUT_INT_DEFAULTS)
    assertEquals(50, HudPrefs.intDefault("hudX"))
    assertEquals(100, HudPrefs.intDefault("hudScale"))
    assertEquals(true, HudPrefs.boolDefault("redactIp"))
    assertEquals("KEEP//HUD", HudPrefs.TITLE_DEFAULT)
    assertEquals(false, HudPrefs.HUD_DYNAMIC_DEFAULT)
}

@Test fun rainDefaultsAreTheDocumentedValues() {
    assertEquals(
        mapOf(
            "rainSpeed" to 100, "rainHue" to 120, "rainFontSize" to 100,
            "rainMinLen" to 6, "rainMaxLen" to 32, "rainFps" to 30, "shimmer" to 60
        ),
        RainPrefs.intDefaults
    )
    assertEquals(
        listOf("glyphKatakana", "glyphDigits", "glyphLatin", "glyphSymbols"),
        RainPrefs.glyphKeys
    )
}

@Test fun orderKeysHandlesEmptyAndWhitespaceOnly() {
    assertEquals(HudPrefs.defaultOrder, HudPrefs.orderKeys(""))
    assertEquals(HudPrefs.defaultOrder, HudPrefs.orderKeys("  ,  ,"))
    assertEquals(HudPrefs.defaultOrder, HudPrefs.orderKeys(null))
}
```

Create `HudPaletteTest.kt` with the three colour tests moved verbatim from `PrefsLogicTest` (`dynamicOffKeepsLegacyColors`, `dynamicOnUsesSystemPalette`, `dynamicHudDefaultsOff` → assert `HudPrefs.HUD_DYNAMIC_DEFAULT`), retargeted to `HudPalette`.

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.PrefsLogicTest'`
Expected: FAIL — unresolved references `RainPrefs`, `HudPrefs.LAYOUT_INTS`, `HudPalette`.

- [x] **Step 3: Implement the constants**

`HudPrefs`: move `LAYOUT_BOOLS`, `LAYOUT_INTS`, `LAYOUT_INT_DEFS`, `LAYOUT_TITLE_DEFAULT`, `HUD_DYNAMIC_DEFAULT` in as `LAYOUT_BOOLS`, `LAYOUT_INTS`, `LAYOUT_INT_DEFAULTS`, `TITLE_DEFAULT`, `HUD_DYNAMIC_DEFAULT`; add `intDefault`/`boolDefault` backed by a private map so `LAYOUT_INTS` and the defaults cannot drift.

`RainPrefs`: new object holding `intDefaults`, `glyphKeys`, `intDefault`, and the range constants. Every UI slider, every reset loop, and `RainSettings.fromSnapshot` read from here.

`HudPalette`: move `HudColors`, `hudColors`, `LEGACY_TEXT_COLOR`, `LEGACY_PANEL_COLOR` out of `MatrixDataStore` (`colors(...)` replaces `hudColors(...)`). Delete `MatrixDataStore.HUD_DYNAMIC_DEFAULT` and `MatrixDataStore.hudColors`.

- [x] **Step 4: Rewire call sites**

- Delete the `LAYOUT_*`/`LAYOUT_TITLE_DEFAULT` block from `PreviewBridge.kt`; import from `HudPrefs`.
- `MatrixWallpaperService.kt`: replace the `"KEEP//HUD"` literal with `HudPrefs.TITLE_DEFAULT`; use `HudPrefs.HUD_DYNAMIC_DEFAULT`, `HudPrefs.intDefault(...)` for `hudPos`/`hudX`/`hudScale`; use `HudPalette.colors`.
- `SettingsScreen.kt`: replace `RAIN_INT_DEFS`/`RAIN_GLYPH_KEYS` with `RainPrefs.intDefaults`/`RainPrefs.glyphKeys`; use `HudPrefs.*` for layout tables, title default and `hudDynamic` default; use `HudPrefs.keyOf(...)` for `hud`, `title`, `order`, `redactIp`, and `el_*` so no raw key remains (O6).
- `RainPreview.kt`: `HudPalette` for the dynamic guard? No — keep Compose colours there; only replace the default constant reference.

- [x] **Step 5: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS, including the new `HudPaletteTest`.

- [x] **Step 6: Compile the app**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 7: Commit**

```bash
git add app/src/main app/src/test
git commit -m "refactor(prefs): single source for HUD/rain defaults, layout tables and palette"
```

---

### Task 3: Shared HUD placement geometry

**Files:**
- Create: `app/src/main/java/org/ghostrain/HudLayout.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt` (`drawHud`)
- Modify: `app/src/main/java/org/ghostrain/RainPreview.kt` (HUD block)
- Test: `app/src/test/java/org/ghostrain/HudLayoutTest.kt` (new)

**Interfaces:**
- Consumes: nothing
- Produces:
  - `HudLayout.Placement(centerX: Float, panelLeft: Float, panelTop: Float, panelWidth: Float, panelHeight: Float, firstBaseline: Float, lineHeight: Float)`
  - `HudLayout.place(surfaceW: Float, surfaceH: Float, textWidth: Float, lineCount: Int, textSize: Float, uX: Float, uPos: Float): Placement`
  - Factors fixed here and used by both call sites: `padX = textSize`, `padY = textSize * 0.6f`, `lineHeight = textSize * 1.35f`, `firstBaseline = panelTop + padY + textSize * 0.8f`

- [x] **Step 1: Write the failing tests**

```kotlin
class HudLayoutTest {
    @Test fun centersAtHalfByDefault() {
        val p = HudLayout.place(1000f, 2000f, 600f, 7, 30f, 0.5f, 0.5f)
        assertEquals(500f, p.centerX, 0.01f)
        assertEquals(1000f, p.panelTop + p.panelHeight / 2, 0.01f)
    }

    @Test fun panelWiderThanSurfaceStaysOnScreen() {
        val p = HudLayout.place(320f, 640f, 900f, 4, 40f, 0.5f, 0.5f)
        assertTrue(p.panelLeft >= 0f)
        assertTrue(p.panelLeft + p.panelWidth <= 320f + 0.01f)
    }

    @Test fun panelTallerThanSurfaceIsPinnedToTop() {
        val p = HudLayout.place(1000f, 200f, 400f, 20, 40f, 0.5f, 0.5f)
        assertTrue(p.panelTop >= 0f)
    }

    @Test fun extremePositionFractionsStayInsideSurface() {
        for (u in listOf(0f, 1f)) {
            val p = HudLayout.place(1000f, 2000f, 600f, 7, 30f, u, u)
            assertTrue(p.centerX - p.panelWidth / 2 >= -0.01f)
            assertTrue(p.centerX + p.panelWidth / 2 <= 1000f + 0.01f)
        }
    }

    @Test fun emptyHudProducesZeroSizedPanel() {
        val p = HudLayout.place(1000f, 2000f, 0f, 0, 30f, 0.5f, 0.5f)
        assertEquals(0f, p.panelHeight, 0.01f)
    }
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.HudLayoutTest'`
Expected: FAIL — `HudLayout` unresolved.

- [x] **Step 3: Implement `HudLayout.place`**

Panel width is `minOf(textWidth + 2 * padX, surfaceW)`; centre clamps to `panelWidth/2 .. surfaceW - panelWidth/2`; top clamps to `padY` only when the panel fits, otherwise `panelTop = 0f`; `lineCount <= 0` yields a zero-height panel with `panelLeft = 0f`.

- [x] **Step 4: Wire the engine**

`drawHud` measures the panel text as today, then calls `HudLayout.place(w.toFloat(), h.toFloat(), panelW, n, size, uX, uPos)` and draws the fill rect and baselines from `Placement`. Delete the inline clamp block.

- [x] **Step 5: Wire the preview**

`RainPreview` computes `textSize` in virtual-screen pixels, calls `HudLayout.place(sw.toFloat(), sh.toFloat(), panelW, lines.size, textSize, px, py)`, then maps `Placement` through `translate/scale` exactly as today. Delete the inline `bw/bh/bcx/bcy` clamp block.

- [x] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 7: Manual verification**

Install debug APK. Open Settings, set position to 0%/0% and 100%/100%, size 200%. Rotate to landscape. Confirm the HUD stays fully on screen in the preview and that the wallpaper (set it, then return) matches the preview.

- [x] **Step 8: Commit**

```bash
git add app/src/main app/src/test
git commit -m "fix(hud): one placement rule for engine and preview"
```

---

### Task 4: Clamp every rain value and read defaults from RainPrefs

**Files:**
- Modify: `app/src/main/java/org/ghostrain/RainRenderer.kt` (`RainSettings.fromSnapshot`)
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt` (slider defaults/ranges)
- Test: `app/src/test/java/org/ghostrain/PrefsLogicTest.kt`

**Interfaces:**
- Consumes: `RainPrefs` (Task 2)
- Produces: `RainSettings.fromSnapshot(s: Map<String, Any?>)` with every numeric field clamped; `fromMap` deleted (`fromPrefs` also deleted, Task 5 or here)

- [x] **Step 1: Write the failing tests**

```kotlin
@Test fun rainSpeedIsClamped() {
    assertEquals(3f, RainSettings.fromSnapshot(mapOf("rainSpeed" to 100_000)).speedMul, 0.001f)
    assertEquals(0.1f, RainSettings.fromSnapshot(mapOf("rainSpeed" to 0)).speedMul, 0.001f)
}

@Test fun rainFontSizeIsClamped() {
    assertEquals(2f, RainSettings.fromSnapshot(mapOf("rainFontSize" to 1000)).fontSizeMul, 0.001f)
    assertEquals(0.5f, RainSettings.fromSnapshot(mapOf("rainFontSize" to 1)).fontSizeMul, 0.001f)
}

@Test fun rainHueAndShimmerAreClamped() {
    assertEquals(360, RainSettings.fromSnapshot(mapOf("rainHue" to 9999)).hue)
    assertEquals(0, RainSettings.fromSnapshot(mapOf("rainHue" to -40)).hue)
    assertEquals(1f, RainSettings.fromSnapshot(mapOf("shimmer" to 400)).shimmer, 0.001f)
    assertEquals(0f, RainSettings.fromSnapshot(mapOf("shimmer" to -5)).shimmer, 0.001f)
}

@Test fun emptySnapshotEqualsDocumentedDefaults() {
    assertEquals(30, RainSettings.fromSnapshot(emptyMap()).frameDelayMs)
    assertEquals(6, RainSettings.fromSnapshot(emptyMap()).minLen)
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.PrefsLogicTest'`
Expected: FAIL on the clamp assertions.

- [x] **Step 3: Implement clamping**

`fromSnapshot` reads each key through `RainPrefs.intDefault` and coerces into the `RainPrefs` range before deriving `speedMul`, `fontSizeMul`, `shimmer`, `hue`, `minLen`/`maxLen`, and `frameDelayMs`. Delete `fromPrefs`, the `android.content.SharedPreferences` import, and `fromMap`.

- [x] **Step 4: Point the UI at the same ranges**

Every `HudSlider` call for rain keys uses `RainPrefs.intDefault(...)` for `value`, and `RainPrefs.SPEED_MIN/MAX` etc. for `min`/`max`. No numeric literal remains in the rain sliders.

- [x] **Step 5: Update the migrated test**

`PrefsLogicTest.rainLenClampSwapsMinMax` calls `RainSettings.fromMap(...)`; change it to `RainSettings.fromSnapshot(mapOf(...))`.

- [x] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 7: Commit**

```bash
git add app/src/main app/src/test
git commit -m "fix(rain): clamp every rain pref and single-source the ranges"
```

---

### Task 5: Ordered, single-writer pref persistence

**Files:**
- Create: `app/src/main/java/org/ghostrain/PrefWriteQueue.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixDataStore.kt`
- Test: `app/src/test/java/org/ghostrain/PrefWriteQueueTest.kt` (new)

**Interfaces:**
- Consumes: nothing
- Produces:
  - `internal class PrefWriteQueue<T>(private val scope: CoroutineScope, private val applyOp: suspend (T) -> Unit)` with `fun submit(op: T)` (non-blocking, call-ordered) and `suspend fun awaitIdle()` (returns after the most recently submitted op finished)
  - `MatrixDataStore` public API unchanged: `getBoolean/getInt/getString/snapshot/putBoolean/putInt/putString/addOnChangeListener/removeOnChangeListener/startup`
  - `MatrixDataStore.remove` and `MatrixDataStore.clear` deleted (no callers)

- [x] **Step 1: Write the failing test**

```kotlin
class PrefWriteQueueTest {
    @Test fun submitsApplyInCallOrder() = runBlocking {
        val applied = mutableListOf<Int>()
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { applied += it }
        for (i in 1..500) queue.submit(i)
        queue.awaitIdle()
        assertEquals((1..500).toList(), applied)
    }

    @Test fun awaitIdleReturnsImmediatelyWhenNothingSubmitted() = runBlocking {
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { }
        queue.awaitIdle()
    }

    @Test fun lastSubmittedValueWins() = runBlocking {
        var last = -1
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { last = it }
        for (i in 1..1000) queue.submit(i)
        queue.awaitIdle()
        assertEquals(1000, last)
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.PrefWriteQueueTest'`
Expected: FAIL — `PrefWriteQueue` unresolved.

- [x] **Step 3: Implement `PrefWriteQueue`**

One `Channel<T>(Channel.UNLIMITED)` and one consumer coroutine launched on `scope`, so application order equals submit order. `awaitIdle` awaits a `CompletableDeferred` belonging to the most recently submitted op (tracked under a lock); no pending op means immediate return.

- [x] **Step 4: Rewire `MatrixDataStore`**

Replace the six `io.launch` blocks with one `PrefWriteQueue<WriteOp>` built on the existing `io` scope, where `WriteOp` is `data class Put(val key: String, val value: Any)`. `applyOp` dispatches on the runtime type (`Boolean`/`Int`/`Long`/`Float`/`String` → the matching `*PreferencesKey`; anything else → `error("unsupported pref type")`). Keep the synchronous snapshot update and `notifyChanged(key)` before submitting. Wrap `applyOp` in `try/catch` that calls `android.util.Log.e("GhostRain", "pref write failed: ${op.key}", e)` (O4: failures are now visible, snapshot stays authoritative in-session).

- [x] **Step 5: Delete the dead API**

Remove `remove(key)` and `clear()`. Run `grep -rn "MatrixDataStore.remove\|MatrixDataStore.clear" app/src` and confirm zero hits before deleting.

- [x] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 7: Manual verification of the Review Focus case**

Install debug. Drag "Rain speed" from 100 to 300 and press Home immediately. Reopen Settings. The slider shows 300.

- [x] **Step 8: Commit**

```bash
git add app/src/main app/src/test
git commit -m "fix(prefs): persist writes through one ordered writer"
```

---

### Task 6: Extract `/proc` parsing and stat formatting to testable Kotlin

**Files:**
- Create: `app/src/main/java/org/ghostrain/ProcStats.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt` (`memInfo`, `cpu`, `bar`, `gib`, `uptime`)
- Test: `app/src/test/java/org/ghostrain/ProcStatsTest.kt` (new)

**Interfaces:**
- Consumes: nothing
- Produces:
  - `ProcStats.parseMeminfo(lines: Sequence<String>): LongArray?` → `[totalKb, anonKb]` or null
  - `ProcStats.CpuSample(idle: Long, total: Long)`, `ProcStats.parseCpuLine(line: String): CpuSample?`
  - `ProcStats.cpuPercent(prev: CpuSample?, cur: CpuSample): Int` → `-1` when not computable
  - `ProcStats.bar(pct: Int): String` (8 cells, `#` full, `·` empty)
  - `ProcStats.gib(bytes: Long): Long`
  - `ProcStats.uptime(seconds: Long): String` (`"3d 04:12"` or `"00:05"`)

- [x] **Step 1: Write the failing tests**

```kotlin
class ProcStatsTest {
    private val meminfo = sequenceOf(
        "MemTotal:        7812345 kB",
        "MemFree:          123456 kB",
        "AnonPages:        987654 kB",
        "Buffers:           12345 kB"
    )

    @Test fun parsesMemTotalAndAnonPages() {
        assertArrayEquals(longArrayOf(7812345L, 987654L), ProcStats.parseMeminfo(meminfo))
    }

    @Test fun missingAnonPagesIsNull() {
        assertNull(ProcStats.parseMeminfo(sequenceOf("MemTotal: 10 kB")))
    }

    @Test fun parsesCpuLine() {
        assertEquals(ProcStats.CpuSample(idle = 40, total = 150), ProcStats.parseCpuLine("cpu  10 20 30 40 50"))
    }

    @Test fun rejectsNonCpuLine() {
        assertNull(ProcStats.parseCpuLine("intr 1 2 3"))
    }

    @Test fun cpuPercentFromDelta() {
        val prev = ProcStats.CpuSample(idle = 100, total = 200)
        val cur = ProcStats.CpuSample(idle = 120, total = 300)
        assertEquals(80, ProcStats.cpuPercent(prev, cur))
    }

    @Test fun cpuPercentWithoutPreviousSampleIsMinusOne() {
        assertEquals(-1, ProcStats.cpuPercent(null, ProcStats.CpuSample(1, 2)))
    }

    @Test fun barRendersEightCells() {
        assertEquals("[········]", ProcStats.bar(0))
        assertEquals("[########]", ProcStats.bar(100))
        assertEquals(10, ProcStats.bar(50).length)
    }

    @Test fun uptimeFormatsDaysAndHours() {
        assertEquals("3d 04:12", ProcStats.uptime(3L * 86400 + 4 * 3600 + 12 * 60))
        assertEquals("00:05", ProcStats.uptime(5 * 60))
    }

    @Test fun gibTruncates() {
        assertEquals(1L, ProcStats.gib(1024L * 1024L * 1024L + 5))
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.ProcStatsTest'`
Expected: FAIL — `ProcStats` unresolved.

- [x] **Step 3: Implement `ProcStats`**

Port the existing logic from the engine extension functions without changing output. `parseMeminfo` reads `MemTotal:`/`AnonPages:` by prefix and digit filter with no per-line `Regex` compilation (O9). `parseCpuLine` requires the trimmed line to start with `cpu ` and at least five tokens. `bar` keeps the existing `(pct * n + 50) / 100` rounding. `uptime` keeps `String.format(Locale.US, "%02d:%02d", ...)`.

- [x] **Step 4: Rewire the engine**

`memInfo()`, `cpu()`, `bar()`, `gib()`, `uptime()` become thin file/clock readers that delegate to `ProcStats`. The engine keeps `cpuIdleLast`/`cpuTotalLast`/`cpuPercent` fields as `CpuSample` plus an `Int`.

- [x] **Step 5: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 6: Manual verification**

Set the wallpaper, enable CPU/RAM/DISK/BAT/UP. Values render in the same format as before and update once per second.

- [x] **Step 7: Commit**

```bash
git add app/src/main app/src/test
git commit -m "refactor(stats): extract /proc parsing and stat formatting for tests"
```

---

### Task 7: Extract IPv6 formatting and address priority

**Files:**
- Create: `app/src/main/java/org/ghostrain/NetFormat.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt` (`ip`, `fallbackIp`, `prettyV6`, `expandV6`)
- Test: `app/src/test/java/org/ghostrain/NetFormatTest.kt` (new)

**Interfaces:**
- Consumes: nothing
- Produces:
  - `NetFormat.prettyV6(raw: String): String`
  - `NetFormat.expandV6(host: String): Array<String>?` (8 groups, leading zeros stripped)
  - `enum class TransportKind { WIFI, CELL, OTHER }`
  - `data class AddrCandidate(val kind: TransportKind, val host: String, val ipv6: Boolean)`
  - `NetFormat.pickAddress(candidates: List<AddrCandidate>, fallback: () -> String?): String?` — priority `WIFI v4 > OTHER v4 > CELL v4 > WIFI v6 > OTHER v6 > CELL v6`, then `fallback()`

- [x] **Step 1: Write the failing tests**

```kotlin
class NetFormatTest {
    @Test fun prettyV6KeepsFirstAndLastTwoGroups() {
        assertEquals("2607:fb90:..:5678:9abc", NetFormat.prettyV6("2607:fb90:0000:0000:0000:0000:5678:9abc"))
    }

    @Test fun prettyV6HandlesCompressedForm() {
        assertEquals("fe80:1:..:6:7", NetFormat.prettyV6("fe80:1::6:7"))
    }

    @Test fun prettyV6LeavesUnparsableInput() {
        assertEquals("bogus", NetFormat.prettyV6("bogus"))
    }

    @Test fun expandV6StripsZoneAndLeadingZeros() {
        assertArrayEquals(
            arrayOf("fe80", "0", "0", "0", "0", "0", "0", "1"),
            NetFormat.expandV6("fe80::1%wlan0")
        )
    }

    @Test fun prefersWifiV4OverCellV4() {
        val picked = NetFormat.pickAddress(
            listOf(
                AddrCandidate(TransportKind.CELL, "10.0.0.2", false),
                AddrCandidate(TransportKind.WIFI, "192.168.1.5", false)
            )
        ) { null }
        assertEquals("192.168.1.5", picked)
    }

    @Test fun v4WinsOverV6AcrossTransports() {
        val picked = NetFormat.pickAddress(
            listOf(
                AddrCandidate(TransportKind.WIFI, "fe80::1", true),
                AddrCandidate(TransportKind.CELL, "10.0.0.2", false)
            )
        ) { null }
        assertEquals("10.0.0.2", picked)
    }

    @Test fun fallsBackWhenNoCandidate() {
        assertEquals("9.9.9.9", NetFormat.pickAddress(emptyList()) { "9.9.9.9" })
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.NetFormatTest'`
Expected: FAIL — `NetFormat` unresolved.

- [x] **Step 3: Implement `NetFormat`**

Port `prettyV6`/`expandV6` unchanged in behavior (strip `%zone`, expand `::`, 8 groups, `Integer.parseInt(..., 16) and 0xffff`). `pickAddress` scans candidates and returns the first non-null by priority order; prefer the first candidate encountered for a given priority.

- [x] **Step 4: Rewire the engine**

`ip()` builds `List<AddrCandidate>` from `allNetworks` (skip VPN, classify Wi-Fi/Ethernet as WIFI, cellular as CELL, else OTHER) and calls `NetFormat.pickAddress(candidates) { fallbackIp() }`. Delete the six local `wV4/.../cV6` variables and the two helper methods.

- [x] **Step 5: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 6: Manual verification**

Enable the NET line. On Wi-Fi the line shows the Wi-Fi LAN address; with a VPN active the VPN address must not appear. Toggle airplane mode to confirm the `--` fallback.

- [x] **Step 7: Commit**

```bash
git add app/src/main app/src/test
git commit -m "refactor(net): extract address priority and IPv6 formatting"
```

---

### Task 8: HUD stats off the frame thread, and no per-frame stats when empty

**Files:**
- Create: `app/src/main/java/org/ghostrain/StatsSource.kt`
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt`
- Test: none (executor + binder; covered by manual verification and by Task 6/7 helpers)

**Interfaces:**
- Consumes: `HudPrefs`, `HudLines`, `ProcStats`, `NetFormat` (Tasks 2, 6, 7)
- Produces:
  - `internal class StatsSource(private val context: Context)`
  - `fun request(locked: Boolean, onMain: Handler, onResult: (Array<String>) -> Unit)` — gathers on a single-thread executor, delivers on the handler thread
  - `fun shutdown()`
  - `fun orderKeys(): List<String>` (reads `HudPrefs.orderKeys` from `MatrixDataStore`)

- [x] **Step 1: Move the gathering code**

Move `gatherStats`, `lineFor`, `elOn`, `netDetail`, `NetDetail`, `refreshDynamicColors`, `memInfo`, `cpu`, `ip`, `fallbackIp`, `uptime`, `bar`, `gib` from `MatrixEngine` into `StatsSource`. The engine keeps only: scheduling, `hud` array, paint values, and drawing.

- [x] **Step 2: Make the gather asynchronous and single-flight**

`StatsSource` owns `Executors.newSingleThreadExecutor()`. `request` ignores a request while one is in flight. Results posted through `onMain.post { onResult(lines) }`. `shutdown()` calls `shutdownNow()`.

- [x] **Step 3: Fix the empty-HUD frame loop**

In `drawHud` replace

```kotlin
if (now - lastStats > 1000 || hud.isEmpty()) {
```

with

```kotlin
if (lastStats == 0L || now - lastStats > 1000) {
```

set `lastStats = now` when a request is issued, and keep the `lastStats = 0` resets on visibility, lock change and network change. Remove the now-unused `hudDynamic`/`dynText`/`dynPanel` fields from the engine if no reference remains after the move.

- [x] **Step 4: Wire lifecycle**

`onCreate` constructs `StatsSource(applicationContext)`; `onDestroy` calls `shutdown()`. `drawHud` draws the last delivered `hud` array.

- [x] **Step 5: Build and run tests**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 6: Manual verification (Review Focus 4)**

Set the wallpaper. Disable every HUD element. Watch `top -H -p $(pidof org.ghostrain)` (or the CPU line in the HUD) for 30 s: no sustained CPU beyond the rain renderer, and no crash when all elements are off. Re-enable one element: it appears within ~1 s.

- [x] **Step 7: Commit**

```bash
git add app/src/main
git commit -m "fix(engine): gather HUD stats off the frame thread and only once per second"
```

---

### Task 9: Split `SettingsScreen.kt` by screen

**Files:**
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt` (nav host only)
- Create: `app/src/main/java/org/ghostrain/MainScreen.kt`
- Create: `app/src/main/java/org/ghostrain/HudScreen.kt`
- Create: `app/src/main/java/org/ghostrain/RainScreen.kt`
- Create: `app/src/main/java/org/ghostrain/LayoutsRow.kt`
- Create: `app/src/main/java/org/ghostrain/SettingsControls.kt`
- Create: `app/src/main/java/org/ghostrain/WallpaperActions.kt`

**Interfaces:**
- Consumes: `HudPrefs`, `RainPrefs` (Task 2)
- Produces (all `internal` unless noted):
  - `SettingsScreen.kt`: `fun SettingsScreen()`, private `DetailScreen(content)`, `SCREEN_MAIN/HUD/RAIN` constants
  - `MainScreen.kt`: `internal fun MainScreen(prefsTick: Int, resumed: Boolean, onChanged: () -> Unit, onOpen: (String) -> Unit)`, private `NavRow`, private `SetupCard`, private `StatusCard`
  - `HudScreen.kt`: `internal fun HudSection(animating, snapshotVersion, onChanged, snacks, currentLayout, onLayoutChange)`, private `HudSnapshot`, `snapshotHud`, `restoreHud`, `labelFor`, `moveOrder`
  - `RainScreen.kt`: `internal fun RainSection(animating, snapshotVersion, onChanged, snacks)`, private `RainSnapshot`, `snapshotRain`, `restoreRain`, `resetRain`, `glyphLabel`
  - `LayoutsRow.kt`: `internal fun LayoutsRow(onChanged, currentLayout, onLayoutChange)`
  - `SettingsControls.kt`: `internal fun DetailHeader(title, resetDescription, onReset)`, `internal fun HudSlider(label, value, min, max, suffix, onValue)`
  - `WallpaperActions.kt`: `internal fun setWallpaper(context)`, `internal fun isOurWallpaperActive(context): Boolean`, `internal fun currentVersionCode(context): Int`, `internal fun toast(context, text)`

- [x] **Step 1: Move code with no edits**

Cut and paste each block into its new file, adding the imports it needs and the GPL SPDX header. No signatures change and no logic changes. Keep every `@Composable` `private` unless listed as `internal` above.

- [x] **Step 2: Resolve visibility**

`SettingsScreen` calls `MainScreen`, `HudSection`, `RainSection`; `HudSection` calls `LayoutsRow`, `DetailHeader`, `HudSlider`, `PreviewBridge`; `RainSection` calls `DetailHeader`, `HudSlider`, `HueBar`, `PreviewBridge`. Mark cross-file declarations `internal`.

- [x] **Step 3: Build**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`. `wc -l app/src/main/java/org/ghostrain/SettingsScreen.kt` is under 220 for the nav host; no file exceeds 500 lines.

- [x] **Step 4: Manual smoke test**

Open Settings. Visit HUD, Rain, back. Change a slider, toggle an element, save a layout, load it, delete it. All behave as before.

- [x] **Step 5: Commit**

```bash
git add app/src/main
git commit -m "refactor(settings): split the settings screen into per-screen files"
```

---

### Task 10: Compose side-effect and IPC fixes

**Files:**
- Modify: `app/src/main/java/org/ghostrain/SettingsScreen.kt` (host state)
- Modify: `app/src/main/java/org/ghostrain/MainScreen.kt` (`SetupCard`)
- Modify: `app/src/main/java/org/ghostrain/LayoutsRow.kt`
- Modify: `app/src/main/java/org/ghostrain/HudScreen.kt`, `RainScreen.kt`, `PreviewBridge.kt` (drop no-op statements)
- Modify: `app/src/main/java/org/ghostrain/RainPreview.kt` (drop no-op statement)

**Interfaces:**
- Consumes: Task 9 file split
- Produces: `SetupCard(resumed: Boolean, onChanged: () -> Unit)` — `prefsTick` parameter removed; `PreviewBridge(animating: Boolean, snapshotVersion: Int, modifier: Modifier)` unchanged

- [x] **Step 1: Stop the per-write IPC**

In `SetupCard`:

```kotlin
val current = remember { currentVersionCode(context) }
val active = remember(resumed) { isOurWallpaperActive(context) }
```

Remove the `prefsTick` parameter from `SetupCard` and from its call in `MainScreen`. `MainScreen` keeps `prefsTick` for `PreviewBridge`.

- [x] **Step 2: Remove composition-time writes in `LayoutsRow`**

Load-button handler owns the empty case:

```kotlin
Button(onClick = {
    if (loadLayouts().isEmpty()) toast(context, stringResource(R.string.layout_none))
    else showPicker = true
}, modifier = Modifier.fillMaxWidth()) { Text(currentLayout ?: stringResource(R.string.layout_unsaved)) }
```

Delete the `if (layouts.isEmpty()) { showPicker = false; toast(...) }` branch. Delete-dialog renders only inside `currentLayout?.let { name -> ... }`; delete the `if (name == null) { showDelete = false; toast(...) }` branch.

- [x] **Step 3: Persist the loaded-layout label**

`currentLayout` becomes `rememberSaveable { mutableStateOf<String?>(null) }`.

- [x] **Step 4: Drop the no-op refresh statements**

Remove every `@Suppress("UNUSED_EXPRESSION") snapshotVersion` / `tick` statement line and its suppression in `HudSection`, `RainSection`, `PreviewBridge`, `RainPreview`. Rewrite the surrounding comments to say what the parameter actually does: a changed value defeats skipping so the screen recomposes after a pref write. Keep the parameters.

- [x] **Step 5: Build**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 6: Manual verification**

Drag each slider: labels follow the thumb and the preview updates. Rotate on the HUD screen after loading a layout: the button still shows the layout name. Open "Load layout" with no saved layouts: one toast, no dialog, no logcat warning about state writes during composition.

- [x] **Step 7: Commit**

```bash
git add app/src/main
git commit -m "fix(settings): move IPC out of recomposition and composition-time side effects into handlers"
```

---

### Task 11: Make the hue picker operable without sight

**Files:**
- Modify: `app/src/main/java/org/ghostrain/HueBar.kt`

**Interfaces:**
- Consumes: nothing
- Produces: `HueBar(hue: Int, onHue: (Int) -> Unit, modifier: Modifier)` unchanged signature, with adjustable semantics

- [x] **Step 1: Add semantics**

On the `Canvas` modifier chain, after `contentDescription`, add:

```kotlin
role = Role.Slider
progressBarRangeInfo = ProgressBarRangeInfo(coerced.toFloat(), 0f..360f)
setProgress { target ->
    latestOnHue(target.roundToInt().coerceIn(0, 360))
    true
}
```

Import `androidx.compose.ui.semantics.Role`, `ProgressBarRangeInfo`, `setProgress`, `role`.

- [x] **Step 2: Build**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 3: Manual verification with TalkBack**

Enable TalkBack. Focus the hue picker: it announces "Rain color hue picker, N degrees" and responds to swipe-up/swipe-down by changing the hue by a visible amount; the preview colour follows.

- [x] **Step 4: Commit**

```bash
git add app/src/main
git commit -m "fix(a11y): expose the hue picker as an adjustable slider"
```

---

### Task 12: Move UI copy into `strings.xml`

**Files:**
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `SettingsScreen.kt`, `MainScreen.kt`, `HudScreen.kt`, `RainScreen.kt`, `LayoutsRow.kt`, `SettingsControls.kt`, `WallpaperActions.kt`, `RainScreen.kt` (presets)

**Interfaces:**
- Consumes: Task 9 split
- Produces: every Compose-visible literal reads `stringResource(R.string.<key>)`; `RAIN_PRESETS` holds `@StringRes` name ids; `toast(context, text)` keeps a `String` parameter and callers pass `context.getString(R.string.<key>)`

- [x] **Step 1: Write the resource file**

```xml
<resources>
    <string name="app_name">Ghost Rain</string>
    <string name="wp_desc">Digital rain + configurable system HUD</string>

    <string name="title_main">Ghost Rain</string>
    <string name="title_hud">HUD</string>
    <string name="title_rain">Rain</string>
    <string name="action_back">‹ Back</string>
    <string name="action_reset">Reset</string>
    <string name="action_cancel">Cancel</string>
    <string name="action_save">Save</string>
    <string name="action_delete">Delete</string>
    <string name="action_new">New</string>
    <string name="action_save_as">Save as…</string>
    <string name="action_later">Later</string>
    <string name="action_undo">Undo</string>
    <string name="nav_hud_subtitle">Overlay, elements, position, color</string>
    <string name="nav_rain_subtitle">Speed, color, glyphs, presets</string>

    <string name="setup_heading">SETUP</string>
    <string name="setup_instructions">SETUP - DO THIS NOW:\n  1.  Tap  &gt; SET GHOST RAIN WALLPAPER  below\n  2.  Choose  BOTH  (home + lock screen)\n\nTip: if the lock-screen clock covers the HUD, set the lock clock size to Small (in your phone\'s lock screen / wallpaper settings).</string>
    <string name="setup_update_prompt">Updated to version %1$d - apply the new build:\nTap  &gt; SET GHOST RAIN WALLPAPER  below, then choose BOTH.</string>
    <string name="action_set_wallpaper">SET GHOST RAIN WALLPAPER</string>

    <string name="hud_layouts_hint">New = fresh config; Save as… = store it as a named layout.</string>
    <string name="hud_show_overlay">Show HUD overlay</string>
    <string name="hud_title_label">Title text:</string>
    <string name="hud_position_x">Horizontal position</string>
    <string name="hud_position_y">Vertical position</string>
    <string name="hud_size">Size</string>
    <string name="hud_elements_heading">HUD elements (check = show, arrows = reorder):</string>
    <string name="hud_redact_lock">Redact IP on lock screen</string>
    <string name="hud_dynamic">Match system color</string>
    <string name="hud_dynamic_hint">Off = classic green HUD</string>
    <string name="hud_redact_dialog_title">Show IP on the lock screen?</string>
    <string name="hud_redact_dialog_text">Not recommended. Your device IP will be visible to anyone who can see your lock screen, without unlocking. Are you sure?</string>
    <string name="hud_redact_confirm">Show it anyway</string>
    <string name="hud_redact_keep">Keep redacted</string>
    <string name="hud_reset_dialog_title">Reset HUD to defaults?</string>
    <string name="hud_reset_dialog_text">Restores position, size, title and element visibility.</string>
    <string name="hud_reset_done">HUD reset to defaults</string>
    <string name="hud_reset_description">Reset HUD to defaults</string>
    <string name="move_up">Move %1$s up</string>
    <string name="move_down">Move %1$s down</string>
    <string name="reset_description">Reset %1$s to defaults</string>

    <string name="hud_el_title">Title</string>
    <string name="hud_el_ram">RAM</string>
    <string name="hud_el_disk">Disk</string>
    <string name="hud_el_bat">Battery</string>
    <string name="hud_el_cpu">CPU</string>
    <string name="hud_el_net">Network / IP</string>
    <string name="hud_el_up">Uptime</string>

    <string name="rain_title">Rain (global)</string>
    <string name="rain_preset_heading">Preset (color + shimmer only):</string>
    <string name="rain_preset_classic">Classic</string>
    <string name="rain_preset_amber">Amber</string>
    <string name="rain_preset_ice">Ice</string>
    <string name="rain_shimmer">Glyph shimmer</string>
    <string name="rain_speed">Rain speed</string>
    <string name="rain_hue_value">Rain color hue:  %1$d°</string>
    <string name="rain_font_size">Glyph font size</string>
    <string name="rain_min_len">Column min length</string>
    <string name="rain_max_len">Column max length</string>
    <string name="rain_fps">Frame rate</string>
    <string name="rain_glyph_heading">Glyph set:</string>
    <string name="rain_glyph_katakana">Katakana</string>
    <string name="rain_glyph_digits">Digits</string>
    <string name="rain_glyph_latin">Latin</string>
    <string name="rain_glyph_symbols">Symbols</string>
    <string name="rain_reset_dialog_title">Reset rain to defaults?</string>
    <string name="rain_reset_dialog_text">Restores speed, color, glyph sets, column length and frame rate.</string>
    <string name="rain_reset_done">Rain reset to defaults</string>
    <string name="rain_reset_description">Reset rain to defaults</string>

    <string name="layout_heading">Layouts</string>
    <string name="layout_unsaved">(unsaved layout)</string>
    <string name="layout_none">No saved layouts yet - tap Save</string>
    <string name="layout_load_title">Load layout</string>
    <string name="layout_loaded">Loaded \"%1$s\"</string>
    <string name="layout_save_title">Save layout as</string>
    <string name="layout_saved">Saved \"%1$s\"</string>
    <string name="layout_save_failed">Save failed</string>
    <string name="layout_not_saved">This layout isn\'t saved yet</string>
    <string name="layout_delete_title">Delete layout \"%1$s\"?</string>
    <string name="layout_new_config">New config</string>
</resources>
```

`res/values` stays the only locale (the project ships no translations); this task does not add languages.

- [x] **Step 2: Replace the literals**

Replace each literal with `stringResource(R.string.<key>)` in composables and `context.getString(R.string.<key>)` in click handlers and `setWallpaper`. Element labels route through a `@StringRes` lookup in `labelFor`; glyph labels likewise in `glyphLabel`. `RAIN_PRESETS` becomes `Triple(R.string.rain_preset_classic, 120, 60)` etc. The `Reset $title` content description becomes `stringResource(R.string.reset_description, title)`.

Leave untouched: `previewLines()` sample HUD strings, engine HUD lines, `"GhostRain"` log tags.

- [x] **Step 3: Build**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL` with no `HardcodedText` lint failures (no lint config exists, so this is compile-only).

- [x] **Step 4: Manual verification**

Walk all three screens and both dialogs. Copy matches the previous build word for word, including the trailing `%` suffixes and the two-space gaps in the hue label.

- [x] **Step 5: Commit**

```bash
git add app/src/main
git commit -m "refactor(ui): move user-visible copy into strings.xml"
```

---

### Task 13: Layouts round-trip tests, doc truth, dead code, docs commit

**Files:**
- Test: `app/src/test/java/org/ghostrain/LayoutsRepoTest.kt` (new)
- Modify: `app/src/main/java/org/ghostrain/LayoutsRepo.kt` (KDoc only)
- Modify: `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt`, `RainRenderer.kt`, `MatrixDataStore.kt`, `PreviewBridge.kt`, `HudPrefs.kt`, `RainPreview.kt`, `SettingsScreen.kt` (stale comments only)
- Modify: `gradle/libs.versions.toml` (unused aliases)
- Docs: `docs/plans/2026-09-24-rain-preview.md`, `docs/plans/2026-10-02-compose-rewrite.md`, `docs/specs/2026-09-24-rain-preview-design.md`, `docs/specs/2026-10-02-compose-material3-rewrite-design.md` (already moved in the working tree)

**Interfaces:**
- Consumes: `LayoutsRepo.load(raw: String?)` / `serialize(list: List<LayoutSnapshot>): String` unchanged
- Produces: no code behavior change except deleting unused declarations

- [x] **Step 1: Write the failing tests**

```kotlin
class LayoutsRepoTest {
    @Test fun roundTripPreservesEveryField() {
        val layouts = listOf(
            LayoutSnapshot("Night", mapOf("hud" to true, "el_ram" to false), mapOf("hudX" to 30, "hudPos" to 70, "hudScale" to 120), "N\"1")
        )
        assertEquals(layouts, LayoutsRepo.load(LayoutsRepo.serialize(layouts)))
    }

    @Test fun legacyShapeWithoutDynamicLoads() {
        val raw = """[{"name":"Old","hud":true,"hudX":25,"title":"OLD"}]"""
        val loaded = LayoutsRepo.load(raw)
        assertEquals(1, loaded.size)
        assertEquals(mapOf("hud" to true, "hudX" to 25), loaded[0].bools + loaded[0].ints)
    }

    @Test fun unknownFieldsAreKept() {
        val raw = """[{"name":"A","futureFlag":true,"futureInt":7,"title":"T"}]"""
        val loaded = LayoutsRepo.load(raw).single()
        assertTrue(loaded.bools.containsKey("futureFlag"))
        assertTrue(loaded.ints.containsKey("futureInt"))
        assertEquals(raw, LayoutsRepo.serialize(listOf(loaded)))
    }

    @Test fun malformedShapesLoadAsEmpty() {
        assertEquals(0, LayoutsRepo.load("{}").size)
        assertEquals(0, LayoutsRepo.load("[1,2,3]").size)
        assertEquals(0, LayoutsRepo.load("[{\"name\":\"A\"}] trailing").size)
    }

    @Test fun escapesSurviveRoundTrip() {
        val s = LayoutSnapshot("a\tb\nc", emptyMap(), emptyMap(), "quote \" and backslash \\")
        assertEquals(listOf(s), LayoutsRepo.load(LayoutsRepo.serialize(listOf(s))))
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.LayoutsRepoTest'`
Expected: at least one FAIL (the unknown-field serialization order or the legacy-shape union assertion); if all pass, keep the tests as regression coverage and note that in the commit body.

- [x] **Step 3: Fix what failed**

Keep `LayoutsRepo` behavior. If `unknownFieldsAreKept` fails on field order, serialize unknown fields after the known ones using a stable order taken from the loaded maps, then re-assert.

- [x] **Step 4: Rewrite the stale KDoc**

`LayoutsRepo`, `LayoutSnapshot`, `HudPrefs`, `MatrixDataStore`, `PreviewBridge`, `RainPreview` and the engine header: delete HOME/LOCK wording, `Task N`/`Phase N` plan references, and the `WALLPAPER_SPEC.md` reference. Describe single-config reality in two or three sentences each.

- [x] **Step 5: Delete remaining dead declarations**

Confirm each with `grep -rn "<name>" app/src` first: any `MaterialTheme`-unreferenced leftovers, `compose-ui-tooling-preview` and `kotlin-gradle-plugin` aliases in `gradle/libs.versions.toml`, and any function whose only hit is its own declaration. Do not delete `ghost-rain.jks`, `keystore/`, or the `AGENTS.md` gitignore rule.

- [x] **Step 6: Stage the docs move**

```bash
git add docs/specs docs/plans && git status --short docs
```

Expected: the four files appear as renames (`R`), not add+delete pairs.

- [x] **Step 7: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

- [x] **Step 8: Commit**

```bash
git add app/src gradle docs
git commit -m "test(layouts): pin the layouts wire format; docs: describe single config"
```

---

### Task 14: CI parity, changelog, minify config

**Files:**
- Modify: `.github/workflows/build.yml`
- Create: `fastlane/metadata/android/en-US/changelogs/25.txt`
- Create: `app/proguard-rules.pro`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- Consumes: `versionCode = 25` in `app/build.gradle.kts`
- Produces: CI that runs unit tests on the matching SDK and refuses to publish without a changelog

- [x] **Step 1: Match the SDK and add the test gate**

In `build.yml`: `packages:` becomes `platform-tools`, `platforms;android-37`, `build-tools;37.0.0`. Insert before "Build release APK":

```yaml
      - name: Unit tests
        run: bash ./gradlew :app:testDebugUnitTest
```

- [x] **Step 2: Guard the changelog**

Insert after the test step:

```yaml
      - name: Verify release changelog
        run: |
          code=$(grep -oP 'versionCode\s*=\s*\K[0-9]+' app/build.gradle.kts)
          test -f "fastlane/metadata/android/en-US/changelogs/${code}.txt" \
            || { echo "missing changelog for versionCode ${code}"; exit 1; }
```

- [x] **Step 3: Write the changelog**

`fastlane/metadata/android/en-US/changelogs/25.txt`:

```
Settings rewritten in Material 3 with a live preview on every screen.
Single HUD config for home and lock screen, named layout presets, and an
opt-in Material You HUD colour. Rain settings apply instantly, and the
HUD stays on screen at any position or size.
```

- [x] **Step 4: Configure R8 explicitly**

`app/build.gradle.kts`, in the `release` block:

```kotlin
isMinifyEnabled = true
proguardFiles(
    getDefaultProguardFile("proguard-android-optimize.txt"),
    "proguard-rules.pro"
)
```

Create `app/proguard-rules.pro` containing only the GPL-style comment header documenting that no custom keeps are needed (manifest components and Compose consumer rules cover the app).

- [x] **Step 5: Build the release and verify**

Run: `./gradlew :app:testDebugUnitTest :app:assembleRelease`
Expected: `BUILD SUCCESSFUL`, `app/build/outputs/apk/release/app-release.apk` exists.

Install the release APK on the device, set the wallpaper, open Settings, save and load a layout, toggle every HUD element.

- [x] **Step 6: Lint the workflow locally**

Run: `grep -n "android-37" .github/workflows/build.yml` and `grep -n "testDebugUnitTest" .github/workflows/build.yml`
Expected: one hit each.

- [x] **Step 7: Commit**

```bash
git add .github app/build.gradle.kts app/proguard-rules.pro fastlane
git commit -m "ci: test on the real SDK level, gate releases on changelog, pin R8 config"
```

---

### Task 15: Bump `datastore-preferences`

**Files:**
- Modify: `gradle/libs.versions.toml`

**Interfaces:**
- Consumes: `DataStoreMigrationTest`
- Produces: latest stable 1.1.x line, or the current version if the upgrade regresses

- [x] **Step 1: Read the available versions**

```bash
curl -s https://dl.google.com/dl/android/maven2/androidx/datastore/datastore-preferences/maven-metadata.xml \
  | grep -oP '<version>1\.1\.[0-9]+</version>' | tail -1
```

Expected: one version tag printed. Record it.

- [x] **Step 2: Bump the single line**

Set `datastorePreferences = "<that version>"` in `gradle/libs.versions.toml`. No other dependency changes in this commit.

- [x] **Step 3: Run the migration gate**

Run: `./gradlew :app:testDebugUnitTest --tests 'org.ghostrain.DataStoreMigrationTest'`
Expected: PASS. If it fails, revert the version, run the same test to confirm it passes on 1.0.0, and stop: report the regression instead of working around it.

- [x] **Step 4: Run the full gate and the app**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / `BUILD SUCCESSFUL`.

Install and verify prefs survive a restart: change rain speed, force-stop, reopen, value persists.

- [x] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml
git commit -m "chore(deps): bump datastore-preferences to <version>"
```

---

### Task 16: Stop recomputing rain glyphs and colours per glyph per frame

**Files:**
- Modify: `app/src/main/java/org/ghostrain/RainRenderer.kt`
- Test: none (Canvas-bound); verification is visual equivalence plus frame timing

**Interfaces:**
- Consumes: `RainPrefs` (Task 2)
- Produces: `RainRenderer` public API unchanged (`resize`, `draw`, `cell`)

- [x] **Step 1: Cache the glyph pool**

Add private state built on `resize`/settings change: `glyphPool: CharArray` containing the enabled glyphs (katakana range expanded, digits, latin, symbols), and `glyphWeights` no longer needed. `randGlyph` becomes `glyphPool[rnd.nextInt(glyphPool.size)]`, falling back to `' '` when the pool is empty. Rebuild the pool when any `glyph*` flag changes; `draw` compares a cached settings fingerprint (`glyphKatakana, glyphDigits, glyphLatin, glyphSymbols`) and rebuilds once.

- [x] **Step 2: Cache per-column colours**

In `respawn`, alongside `brightness`, precompute `leadColor` per frame is still needed for hue changes, but body colours depend only on `brightness` and `hue`. Precompute one `IntArray` of colours per frame: 32 buckets, `Color.HSVToColor(255, floatArrayOf(hue, 1f, bucketValue))`, and index by `min(31, (brightness * 32).toInt())`.

- [x] **Step 3: Keep the existing visual contract**

Head glyph keeps saturation `0.30` and value `1.0`. Body keeps saturation `1.0` and the falloff `maxOf(0.08, (1 - j / denom)^1.4)`. Bucket colours must be within one HSV value step of the current per-glyph colour; note this in the commit body.

- [ ] **Step 4: Build and time**

Run: `./gradlew :app:assembleDebug`

On device, set the wallpaper with shimmer 100%, FPS 60. Compare a screen recording before and after: no visible banding, and `adb shell dumpsys gfxinfo org.ghostrain` (or the HUD CPU line) shows no worse frame cost. Delete `_lastSettings` fingerprint state in `onDestroy` if it holds no other references.

Device evidence, 2026-11-29, NX789J API 36: wallpaper set for home and lock; the Rain screen read back `Glyph shimmer: 100%` and `Frame rate: 60 fps`. Baseline `43cbdda` used 403 CPU jiffies over 10 s (4030 ms); current `0f3e1a2` used 130 jiffies (1300 ms), about 68% lower. `dumpsys gfxinfo org.ghostrain` reports zero frames for the direct Canvas wallpaper loop, so process CPU time was the frame-cost proxy. Visual banding was not inspected; no screenshot or recording was read.

- [x] **Step 5: Commit**

```bash
git add app/src/main
git commit -m "perf(rain): reuse a glyph pool and a per-frame colour table"
```

---

## Self-Review

**1. Spec coverage:** every row of the Findings Inventory names a task; C1/C2 → 1, R1 → 5, R2/O8 → 8, R3/R4/O5/O10 → 10, R5 → 9, R6 → 12, R7/R8/O15 → 14, R9/O3/O13/O16 → 13, O1/O6 → 2, O2/O13 → 4, O4/O3 → 5, O7 → 16, O9 → 6, O11 → 11, O12 → 3, O14 → 15.

**2. Step scan:** every behavior change has a test step or an explicit manual verification step plus a run command. Steps that only move code (Task 9, Task 8 Step 1) carry a build gate and a smoke test instead of a test, because the codebase has no Compose UI test infrastructure and the plan forbids adding one.

**3. Type consistency:** `HudPrefs.LAYOUT_INT_DEFAULTS`, `HudPrefs.TITLE_DEFAULT`, `HudPrefs.HUD_DYNAMIC_DEFAULT`, `RainPrefs.intDefaults`, `HudPalette.colors`, `HudLayout.Placement`, `PrefWriteQueue.submit/awaitIdle`, `ProcStats.CpuSample`, `NetFormat.AddrCandidate`, `StatsSource.request/shutdown` are defined once (Tasks 2, 3, 5, 6, 7, 8) and referenced by those exact names later.

**4. Review Focus:** the five risk classes map to Task 5 (write order), Task 4 (clamps), Task 3 (degenerate surfaces), Task 8 (empty HUD), Task 13 (layout JSON). Each owning task has the test or manual step named in the Review Focus list.

**5. Proportion:** the plan carries signatures, test assertions and exact copy only; no function bodies except the two one-line snippets whose exact text is the decision (`drawHud` condition, `SetupCard` remembers).
