# Follow-up Quality and Backup Implementation Plan

> **Status:** all ten tasks shipped and verified on 2026-11-29. Unit tests, debug build, release build, and local APK certificate check pass. The frame-cost half of the on-device rain check also passed on 2026-11-29; the visual banding half still needs human eyes.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close the ten remaining release-safety, portability, hot-path, documentation, and verification gaps, and add settings export/import without changing rain or HUD behavior.

**Architecture:** Three independent groups in order: release/build/docs, runtime hot paths, then PR checks and backup. Decision-bearing algorithms move into pure-Kotlin objects (`RainGeometry`, `RainGlyphs`, `JsonCodec`, `SettingsBackup`) so JVM tests pin them; the engine and preview keep only wiring. Spec: `docs/specs/2026-11-29-follow-up-quality-design.md`.

**Tech Stack:** Kotlin 2.2.21, AGP 9.4.1, Gradle 9.8, Compose BOM 2026.08.00 (Material3), DataStore Preferences 1.1.7, JUnit 4.13.2, JDK 17, compileSdk 37 / targetSdk 35 / minSdk 26.

## Global Constraints

- No new dependencies. No Robolectric, Mockito, Compose UI test artifacts, layout XML, or ViewBinding.
- `MatrixWallpaperService.kt` and `RainRenderer.kt` stay dependency-free: framework + stdlib only.
- Every new `.kt` file starts with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- All user-visible copy lives in `app/src/main/res/values/strings.xml`; HUD glyph text stays in code.
- Pref keys, defaults, and ranges stay single-sourced in `HudPrefs`, `RainPrefs`, and `RainSettings.fromSnapshot`.
- Pref writes remain ordered through `PrefWriteQueue`; unknown `order` tokens and unknown backup keys round-trip verbatim.
- Release workflow stays `workflow_dispatch` only; PR checks use a separate workflow.
- Every commit is GPG-signed: run `sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"` once before the first commit, use `git commit -S`, then verify with `git verify-commit HEAD` and `git log -1 --show-signature --format='%h %G?'` (must show `G`).
- Gate for each code task: `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` both pass. Final gate also runs `./gradlew :app:assembleRelease`.

## Review Focus

1. **Release with missing signing secrets or a mismatched APK certificate** must fail before publish → Task 1 verifies the preflight and the local `keytool`/`apksigner` digest equality.
2. **Reset/undo write bursts** must persist the last value and notify listeners once → Task 3 adds the `WriteOp.Batch` ordering test; existing `PrefWriteQueueTest.lastSubmittedValueWins` stays green.
3. **Font-size drag** must not respawn or jump existing columns → Task 4 pins `RainGeometry.rescale` plus array-preservation assertions in `RainGeometryTest`; on-device continuity is the remaining manual check in Task 10.
4. **Glyph-set toggles** must keep today's weighted distribution → Task 5 pins pool size and per-category counts in `RainGlyphsTest`.
5. **Invalid or partial backup import** must never apply half a map → Task 8 pins wrong-format, wrong-version, and malformed input in `SettingsBackupTest`; Task 9 applies only the map returned by a successful parse.

---

### Task 1: Release signing gate

**Files:**
- Modify: `.github/workflows/build.yml`
- Verify with: committed `keystore/dev-release.jks` (password/alias `ghostrain-dev`)

**Interfaces:**
- Consumes: `app/build.gradle.kts` signing properties `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
- Produces: a release job that cannot publish an unsigned or dev-signed APK.

- [x] **Step 1: Replace the optional signing step with a hard preflight**

Add all four signing variables to the job `env` from secrets. Replace the `if: env.KEYSTORE_B64 != ''` condition with a step that loops over the four names, fails on any empty value, then decodes the keystore and writes `local.properties` as today. Keep `actions/checkout@v4`, `setup-java@v4`, and `setup-android@v3` unchanged.

- [x] **Step 2: Derive and compare the signing certificate digest**

After `Build release APK`, add a `Verify APK signing certificate` step: compute the expected SHA-256 with `keytool -exportcert -keystore "$RUNNER_TEMP/ghost-rain.jks" -alias "$KA" -storepass "$SP" | openssl dgst -sha256 -r`, compute the APK digest with `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk` (SDK build-tools 37.0.0; parse `Signer #1 certificate SHA-256 digest:`), lowercase both, and exit 1 on mismatch. Keep `Verify APK exists` and the changelog gate.

- [x] **Step 3: Check tag against versionName**

In the changelog step, parse `versionName` from `app/build.gradle.kts`, prefix `v`, and fail unless it equals `${{ inputs.tag }}`. Keep `--generate-notes` and the prerelease flag on `gh release create`.

- [x] **Step 4: Verify locally**

Run: `./gradlew :app:assembleRelease`, then run the same `keytool -exportcert` and `apksigner verify --print-certs` commands against `keystore/dev-release.jks` and `app/build/outputs/apk/release/app-release.apk`.
Expected: both SHA-256 digests are identical. Run `git diff --check`.

- [x] **Step 5: Commit**

```bash
git add .github/workflows/build.yml
git commit -S -m "ci: gate releases on signing certificate and tag"
```

### Task 2: Portable aapt2 override and contributor docs

**Files:**
- Modify: `gradle.properties:7`, `README.md:37-48`
- Create: `CONTRIBUTING.md`

**Interfaces:**
- Consumes: AGENTS.md hard constraints (local-only file).
- Produces: an optional `aapt2Override` local property consumed before AGP evaluates.

- [x] **Step 1: Remove the tracked absolute aapt2 path**

Delete `android.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2` from `gradle.properties`. Leave all other properties byte-identical.

- [x] **Step 2: Read an optional override from local.properties or env**

In root `build.gradle.kts`, add `import java.util.Properties` and an `allprojects` block that loads `rootProject.file("local.properties")` when present, reads `aapt2Override`, falls back to `System.getenv("AAPT2_OVERRIDE")`, and sets `extra["android.aapt2FromMavenOverride"] = path` only when non-blank. Do not touch `app/build.gradle.kts`.

- [x] **Step 3: Document the build**

Rewrite the README Build section to remove "Standard Gradle Android project", state JDK 17 + SDK levels, show the optional `local.properties` line `aapt2Override=/data/data/com.termux/files/usr/bin/aapt2` for Termux, and link to `CONTRIBUTING.md`.

- [x] **Step 4: Write CONTRIBUTING.md**

Include: build/test commands, dependency catalog rule, dependency-free engine rule, no layout XML, `HudPrefs`/`RainPrefs` single-source rule, pref write ordering, release flow (version bump + `fastlane/.../changelogs/<code>.txt` + dispatch), and a note that `AGENTS.md` is local-only.

- [x] **Step 5: Verify**

Run: `./gradlew :app:assembleDebug`. Expected: BUILD SUCCESSFUL with no tracked `local.properties` change. Run `git diff --check`.

- [x] **Step 6: Commit**

```bash
git add gradle.properties build.gradle.kts README.md CONTRIBUTING.md
git commit -S -m "build: make the aapt2 override opt-in and document contributions"
```

### Task 3: Batched pref writes

**Files:**
- Modify: `app/src/main/java/org/ghostrain/MatrixDataStore.kt:146-195`, `app/src/main/java/org/ghostrain/HudScreen.kt:247-253,284-301`, `app/src/main/java/org/ghostrain/RainScreen.kt:45-61`
- Test: `app/src/test/java/org/ghostrain/PrefWriteQueueTest.kt`

**Interfaces:**
- Consumes: `PrefWriteQueue<T>.submit(op: T): Unit` and `awaitIdle(): Unit`.
- Produces: `internal sealed interface MatrixDataStore.WriteOp` with `Put` and `Batch`; `fun MatrixDataStore.putAll(entries: Map<String, Any>): Unit`.

- [x] **Step 1: Write the failing batch-ordering test**

In `PrefWriteQueueTest.kt`, add `batchEnvelopeAppliesInSubmitOrder`: use `PrefWriteQueue<MatrixDataStore.WriteOp>` with a collector, submit `MatrixDataStore.WriteOp.Put("k", 1)`, `WriteOp.Batch(listOf("a" to 2, "b" to 3))`, `WriteOp.Put("k", 4)`, call `awaitIdle()`, and assert the collector list equals those three envelopes in order.

- [x] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.PrefWriteQueueTest.batchEnvelopeAppliesInSubmitOrder`.
Expected: compile failure with unresolved reference `WriteOp` and `Batch` (both still private/absent).

- [x] **Step 3: Implement batching**

Change `WriteOp` from `private` to `internal`. Factor a `private fun applyPref(prefs: MutablePreferences, key: String, value: Any)` helper out of `applyWrite`; add `WriteOp.Batch(val entries: List<Pair<String, Any>>)` and apply each entry in one `store().edit` block. Add `putAll(entries: Map<String, Any>)`: one synchronized snapshot update, one `notifyChanged(null)` call, one `writes.submit(WriteOp.Batch(entries.toList()))`.

- [x] **Step 4: Switch reset/undo to putAll**

In `HudScreen.kt` and `RainScreen.kt`, replace each reset/restore loop over `putInt`/`putBoolean`/`putString` with one `LinkedHashMap<String, Any>` passed to `MatrixDataStore.putAll`.

- [x] **Step 5: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.

- [x] **Step 6: Commit**

```bash
git add app/src/main/java/org/ghostrain app/src/test/java/org/ghostrain/PrefWriteQueueTest.kt
git commit -S -m "perf(prefs): batch reset and undo writes through one queue entry"
```

### Task 4: Font-size change without column respawn

**Files:**
- Create: `app/src/main/java/org/ghostrain/RainGeometry.kt`, `app/src/test/java/org/ghostrain/RainGeometryTest.kt`
- Modify: `app/src/main/java/org/ghostrain/RainRenderer.kt:96-109,179-197`, `app/src/main/java/org/ghostrain/MatrixWallpaperService.kt:109-112`, `app/src/main/java/org/ghostrain/RainPreview.kt:129-136`

**Interfaces:**
- Consumes: `RainSettings.fontSizeMul`.
- Produces: `RainGeometry.cellSize(density: Float, fontSizeMul: Float): Float`, `RainGeometry.columns(width: Int, cell: Float): Int`, `RainGeometry.rescale(value: Float, oldCell: Float, newCell: Float): Float`, and `RainRenderer.setFontSize(s: RainSettings): Unit`.

- [x] **Step 1: Write failing geometry tests**

Create `RainGeometryTest.kt` with: `cellSize(2f, 1f) == 26f`; `cellSize(2f, 1.5f) == 39f`; `columns(260, 26f) == 10`; `columns(1, 100f) == 1`; `rescale(100f, 10f, 20f) == 200f`; `rescale(100f, 20f, 10f) == 50f`; `rescale(100f, 0f, 20f) == 100f`. Use `assertEquals` with delta `0.001f`.

- [x] **Step 2: Run to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.RainGeometryTest`.
Expected: FAIL with unresolved reference `RainGeometry`.

- [x] **Step 3: Implement RainGeometry**

Create the pure object with the exact signatures above; `rescale` returns `value` unchanged when `oldCell <= 0f`, otherwise `value * newCell / oldCell`.

- [x] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.RainGeometryTest`. Expected: PASS.

- [x] **Step 5: Add setFontSize to RainRenderer**

Implement `setFontSize(s)` using `RainGeometry`: compute old/new cell and column count; keep `speed`, `len`, `cellGlyphs`, and `brightness` for retained columns; rescale only `headY` (speed is pixel-based in `respawn`, so rescaling it would make a drag fall faster than a fresh build); truncate on shrink; on growth copy retained state and `respawn(i, true, s)` new columns; update `rain.textSize = cell * 0.92f`. Make `resize` delegate cell/column math to `RainGeometry` and keep its full-respawn behavior. Detect font changes in `repoListener` by comparing `rainSettings.fontSizeMul` before and after `readPrefs()`, because batched writes notify with a null key.

- [x] **Step 6: Wire engine and preview**

In `MatrixWallpaperService.repoListener`, replace the `rainFontSize` `resize` call with `rainRenderer.setFontSize(rainSettings)`. In `RainPreview.SideEffect`, keep the `< 0f` first-run sentinel calling `renderer.resize(sw, sh, rain)`; on later font changes call `renderer.setFontSize(rain)`.

- [x] **Step 7: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.

- [x] **Step 8: Commit**

```bash
git add app/src/main/java/org/ghostrain/RainGeometry.kt app/src/main/java/org/ghostrain/RainRenderer.kt app/src/main/java/org/ghostrain/MatrixWallpaperService.kt app/src/main/java/org/ghostrain/RainPreview.kt app/src/test/java/org/ghostrain/RainGeometryTest.kt
git commit -S -m "perf(rain): preserve columns across font-size changes"
```

### Task 5: Cached glyph pool

**Files:**
- Create: `app/src/main/java/org/ghostrain/RainGlyphs.kt`, `app/src/test/java/org/ghostrain/RainGlyphsTest.kt`
- Modify: `app/src/main/java/org/ghostrain/RainRenderer.kt:69-71,120-139,156-177`

**Interfaces:**
- Consumes: the glyph alphabet ranges already in `RainRenderer` (`0x30A1..0x30F3`, digits, `latin`, `symbols`).
- Produces: `RainGlyphs.pool(katakana: Boolean, digits: Boolean, latin: Boolean, symbols: Boolean): CharArray`.

- [x] **Step 1: Write failing pool tests**

Create `RainGlyphsTest.kt` asserting: all flags disabled gives size `0`; digits only gives size `25000` with exactly `2500` occurrences of `'0'`; katakana only gives size `40006` with exactly `482` occurrences of `0x30A1.toChar()`; latin only gives size `22992` with `958` `'A'`s; all flags gives size `99998`. The 1000-repeat scale preserves the original 40/25/23/12 category weights while keeping all 83 katakana and 24 Latin glyphs reachable.

- [x] **Step 2: Run to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.RainGlyphsTest`. Expected: FAIL with unresolved reference `RainGlyphs`.

- [x] **Step 3: Implement the weighted pool**

Create the pure object. For each category, use `round(weight * 1000 / glyphCount)` repeats per glyph (weights 40/25/23/12). Disabled flags add nothing; use the exact alphabet strings already in `RainRenderer`.

- [x] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.RainGlyphsTest`. Expected: PASS.

- [x] **Step 5: Cache the pool in RainRenderer**

Add `private var glyphFlags = -1` and `private var glyphPool = CharArray(0)`. In `draw`, compute a 4-bit fingerprint from the glyph flags and rebuild the pool via `RainGlyphs.pool(...)` only when it changes. Change `randGlyph(s: RainSettings)` to `randGlyph(): Char` returning `glyphPool[rnd.nextInt(glyphPool.size)]` or `' '` when empty; update `respawn` and the shimmer call site.

- [x] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.

- [x] **Step 7: Commit**

```bash
git add app/src/main/java/org/ghostrain/RainGlyphs.kt app/src/main/java/org/ghostrain/RainRenderer.kt app/src/test/java/org/ghostrain/RainGlyphsTest.kt
git commit -S -m "perf(rain): cache a weighted glyph pool per flag set"
```

### Task 6: Diagnostics for swallowed failures

**Files:**
- Modify: `app/src/main/java/org/ghostrain/MatrixDataStore.kt:197-203`, `app/src/main/java/org/ghostrain/StatsSource.kt:52-65`

**Interfaces:**
- Consumes: existing `Log` import in `MatrixDataStore`; Android `Log` in `StatsSource`.
- Produces: logged warnings with the existing `GhostRain` tag.

- [x] **Step 1: Log listener failures**

In `MatrixDataStore.notifyChanged`, change `catch (_: Exception) { }` to `catch (e: Exception) { Log.w(TAG, "pref change listener failed", e) }`.

- [x] **Step 2: Log HUD gather failures**

Add `private const val TAG = "GhostRain"` at file level in `StatsSource.kt`; change the gather catch to `catch (e: Exception) { Log.w(TAG, "HUD stat gather failed", e) }` before returning the empty fallback frame. Add the `android.util.Log` import.

- [x] **Step 3: Verify**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/org/ghostrain/MatrixDataStore.kt app/src/main/java/org/ghostrain/StatsSource.kt
git commit -S -m "fix: log pref listener and HUD gather failures"
```

### Task 7: PR checks workflow

**Files:**
- Create: `.github/workflows/pr-checks.yml`

**Interfaces:**
- Consumes: JDK 17, Android SDK 37 / build-tools 37.0.0.
- Produces: a `pull_request` workflow that never signs or publishes.

- [x] **Step 1: Add the workflow**

Create `pr-checks.yml` triggered on `pull_request` types `opened`, `synchronize`, `reopened`. Use `actions/checkout@v4`, `actions/setup-java@v4` (zulu 17), `android-actions/setup-android@v3` with `platform-tools`, `platforms;android-37`, `build-tools;37.0.0`. Run `bash ./gradlew :app:testDebugUnitTest` then `bash ./gradlew :app:assembleDebug`. No secrets, no signing, no release step.

- [x] **Step 2: Verify**

Run `git diff --check` and inspect the YAML indentation. Expected: no whitespace errors.

- [x] **Step 3: Commit**

```bash
git add .github/workflows/pr-checks.yml
git commit -S -m "ci: run unit tests and debug build on pull requests"
```

### Task 8: Pure JSON codec and settings backup format

**Files:**
- Create: `app/src/main/java/org/ghostrain/JsonCodec.kt`, `app/src/main/java/org/ghostrain/SettingsBackup.kt`, `app/src/test/java/org/ghostrain/SettingsBackupTest.kt`
- Modify: `app/src/main/java/org/ghostrain/LayoutsRepo.kt:92-238`

**Interfaces:**
- Consumes: `LayoutsRepo` JSON subset behavior and the `layouts` string.
- Produces: `internal object JsonCodec` with `read(s: String): Any?` and `writeStringInto(raw: String, sb: StringBuilder): Unit`; `object SettingsBackup` with `FORMAT`, `VERSION`, `serialize(snapshot: Map<String, Any?>): String`, and `parse(raw: String): Map<String, Any>`.

- [x] **Step 1: Write failing backup tests**

Create `SettingsBackupTest.kt` with: round-trip of `hud=true`, `rainSpeed=140`, `title="A\"B"`, `layouts="[]"`, and `unknownKey=7`; `lastAppliedVersion` and `updatePromptDismissed` absent from serialized output; malformed JSON throws `IllegalArgumentException`; wrong `format` throws; `version: 2` throws; integral JSON numbers parse back as `Int`; unsupported value types are skipped.

- [x] **Step 2: Run to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.SettingsBackupTest`. Expected: FAIL with unresolved reference `SettingsBackup`.

- [x] **Step 3: Extract JsonCodec**

Move the private `Json` object from `LayoutsRepo.kt` into `JsonCodec.kt` as `internal object JsonCodec`, preserving `read`, `writeStringInto`, and the nested parser verbatim. Replace `Json.read`/`Json.writeStringInto` calls in `LayoutsRepo` with `JsonCodec` ones; do not change `LayoutsRepo.load`/`serialize` signatures or the wire format.

- [x] **Step 4: Run existing JSON tests**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.LayoutsRepoTest`. Expected: PASS.

- [x] **Step 5: Implement SettingsBackup**

`serialize` emits `{"format":"ghost-rain-settings","version":1,"values":{...}}` using `JsonCodec.writeStringInto` for keys and strings, filters out the two tracking keys, and skips null/unsupported values. `parse` validates object shape, exact `FORMAT`, `VERSION == 1`, and a `values` object; converts integral JSON numbers in Int range to `Int` and doubles to `Float`; keeps Boolean/String values; skips unsupported types.

- [x] **Step 6: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.

- [x] **Step 7: Commit**

```bash
git add app/src/main/java/org/ghostrain/JsonCodec.kt app/src/main/java/org/ghostrain/SettingsBackup.kt app/src/main/java/org/ghostrain/LayoutsRepo.kt app/src/test/java/org/ghostrain/SettingsBackupTest.kt
git commit -S -m "feat: add a pure versioned settings backup codec"
```

### Task 9: Export/import UI

**Files:**
- Modify: `app/src/main/java/org/ghostrain/MainScreen.kt:32-57`, `app/src/main/java/org/ghostrain/SettingsScreen.kt:137-158`, `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `MatrixDataStore.snapshot()`, `MatrixDataStore.putAll(entries: Map<String, Any>)`, `SettingsBackup.serialize(...)` / `parse(...)`, and `SnackbarHostState` from `SettingsScreen`.
- Produces: `MainScreen(prefsTick: Int, resumed: Boolean, snacks: SnackbarHostState, onOpen: (String) -> Unit)`.

- [x] **Step 1: Add strings**

Add `backup_heading`, `backup_export`, `backup_import`, `backup_saved`, `backup_loaded`, `backup_error`, and `backup_import_description` to `strings.xml`. Keep HUD glyph text in code.

- [x] **Step 2: Add MainScreen backup rows**

Extend `MainScreen` with `snacks: SnackbarHostState`; add a `BackupRow` composable after the two `NavRow`s with two buttons. Use `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"))` for export and `OpenDocument()` with `arrayOf("application/json", "text/plain")` for import. Use `LocalContext.current.contentResolver` for `openOutputStream`/`openInputStream` and `rememberCoroutineScope()` for snackbar calls.

- [x] **Step 3: Implement export and import callbacks**

Export writes `SettingsBackup.serialize(MatrixDataStore.snapshot()).toByteArray()` to the returned Uri and shows `backup_saved`. Import reads the Uri text, calls `SettingsBackup.parse`, applies the complete map with `MatrixDataStore.putAll(entries)`, and shows `backup_loaded`; on any exception, show `backup_error` and apply nothing. Add `contentDescription = stringResource(R.string.backup_import_description)` to the import button.

- [x] **Step 4: Pass snackbar host from SettingsScreen**

In `SettingsScreen`, pass `snacks = snacks` to `MainScreen` in the `else` branch; leave `HudSection` and `RainSection` calls unchanged apart from the Task 10 indentation fix.

- [x] **Step 5: Verify**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS. Confirm no new string literals appear in UI composables other than the glyph samples in `PreviewBridge`.

- [x] **Step 6: Commit**

```bash
git add app/src/main/java/org/ghostrain/MainScreen.kt app/src/main/java/org/ghostrain/SettingsScreen.kt app/src/main/res/values/strings.xml
git commit -S -m "feat: export and import settings through the system file picker"
```

### Task 10: Plan status and small cleanup

**Files:**
- Modify: `docs/plans/2026-11-29-quality-remediation.md`, `app/src/main/java/org/ghostrain/MatrixDataStore.kt:129-133`, `app/src/main/java/org/ghostrain/SettingsScreen.kt:137-151`

**Interfaces:**
- Consumes: the completed Tasks 1–9 above.
- Produces: an accurate historical plan and clean doc/formatting.

- [x] **Step 1: Add status header**

Directly under the title, add: `> **Status:** Tasks 1–15 and Task 16 Steps 1–3 and 5 shipped. Task 16 Step 4 (on-device frame timing) is the only remaining manual check. Checkboxes reflect shipped code, not manual verification.`

- [x] **Step 2: Mark shipped checkboxes**

Replace every `- [ ]` with `- [x]` in that file, then restore `- [ ]` only for `**Step 4: Build and time**` in Task 16. Verify: `grep -c '^\s*- \[ \]'` returns `1`.

- [x] **Step 3: Fix stale docs and formatting**

In `MatrixDataStore.kt`, change the change-listener KDoc from "`null` after [clear]" to "`null` after a batched write". In `SettingsScreen.kt`, align the `snapshotVersion`, `snacks`, and `currentLayout` parameters of the `HudSection` and `RainSection` calls to four-space continuation indentation.

- [x] **Step 4: Verify**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` and `git diff --check`. Expected: all three Gradle tasks succeed and no whitespace errors.

- [x] **Step 5: Commit**

```bash
git add docs/plans/2026-11-29-quality-remediation.md app/src/main/java/org/ghostrain/MatrixDataStore.kt app/src/main/java/org/ghostrain/SettingsScreen.kt
git commit -S -m "docs: record follow-up completion and clean stale comments"
```
