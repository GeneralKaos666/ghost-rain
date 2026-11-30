# Follow-up Quality, Release Safety, and Settings Backup Design

**Date:** 2026-11-29
**Status:** implemented and verified on 2026-11-29; on-device frame-cost check passed, visual banding check still needs human eyes.
**Scope:** all ten findings from the 2026-11-29 repo review, including PR checks and settings export/import.

## Goal

Close the remaining release-safety, portability, documentation, hot-path, and verification gaps without changing visible rain/HUD behavior. Add settings export/import so user configuration survives a device change despite `android:allowBackup="false"`.

## Non-goals

- Changing pref keys, defaults, or the `layouts` wire format.
- Adding runtime dependencies.
- Changing `minSdk 26`, `targetSdk 35`, `compileSdk 37`, or JDK 17.
- Adding layout XML or ViewBinding.
- Adding a runtime network permission or any analytics.

## Constraints

- `MatrixWallpaperService.kt` and `RainRenderer.kt` stay dependency-free (framework + stdlib only). Shared testable logic goes into pure-Kotlin objects with no Android imports.
- All UI copy stays in `res/values/strings.xml`.
- New source files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Pref writes remain ordered through `PrefWriteQueue`; no parallel DataStore writers.
- Unknown pref tokens (notably `order` and layout fields) round-trip verbatim.
- The wallpaper engine and Settings preview must keep rendering identically after the renderer changes.
- CI release remains `workflow_dispatch` only; PR checks are a separate workflow.

## Architecture

Three independent sub-projects, landed in order:

1. **Release, build, docs** — no runtime behavior change.
2. **Runtime hot paths** — pure helpers plus small wiring changes in engine/preview/settings.
3. **PR checks and backup** — new workflow plus new pure backup codec and Compose UI.

## Section A: Release, build, docs

### A1. Release signing gate (`.github/workflows/build.yml`)

- Add a preflight step that fails unless `KEYSTORE_B64`, `KEYSTORE_STORE_PASSWORD`, `KEYSTORE_KEY_ALIAS`, and `KEYSTORE_KEY_PASSWORD` are all non-empty. Remove the optional-secret branch; the generated dev keystore is never published.
- After decoding the keystore, compute the expected certificate SHA-256 digest with `keytool -exportcert` piped to `openssl dgst -sha256`.
- After `assembleRelease`, run `apksigner verify --print-certs` on `app-release.apk`, extract the signer's SHA-256 digest, and fail if it differs from the expected digest. Keep the existing APK-exists and changelog checks.
- Check that `inputs.tag` equals `v${versionName}` parsed from `app/build.gradle.kts`; fail on mismatch. Keep `--generate-notes` and prerelease behavior.
- Remove the `sed -i '/aapt2FromMavenOverride/d'` step; it becomes unnecessary once A2 lands.

### A2. Portable aapt2 override

- Remove the absolute `android.aapt2FromMavenOverride` line from `gradle.properties`.
- Add an optional `aapt2Override` key to `local.properties` (gitignored) and an `AAPT2_OVERRIDE` environment fallback. In root `build.gradle.kts`, before subprojects are evaluated, set the `android.aapt2FromMavenOverride` project property when either source supplies a non-blank path.
- On Termux, users set `aapt2Override=/data/data/com.termux/files/usr/bin/aapt2` in `local.properties`. Other machines need no configuration, and CI needs no file edits.

### A3. Committed contributor docs

- Add `CONTRIBUTING.md` with: JDK 17 / SDK levels, Termux aapt2 override, build and test commands, dependency catalog rule, dependency-free engine rule, no layout XML, single-source pref keys/defaults, release flow (version bump + changelog + dispatch), and the note that `AGENTS.md` is local-only and not authoritative for contributors.
- Update `README.md` build section: remove "standard Gradle Android project", document the optional override, and link to `CONTRIBUTING.md`.

### A4. Plan status and cleanup

- Add a status header to `docs/plans/2026-11-29-quality-remediation.md`: Tasks 1–15 shipped; Task 16 Step 1 (glyph pool) shipped in the follow-up; Step 4 is a manual on-device timing check. Mark shipped checkboxes `[x]` and leave only the manual verification step unchecked.
- Fix the `MatrixDataStore` KDoc that references a removed `clear()` function.
- Fix parameter indentation in `SettingsScreen.kt` (`HudSection` and `RainSection` calls).

## Section B: Runtime hot paths

### B1. Batched pref writes

- `MatrixDataStore`:
  - Extend the private `WriteOp` sealed interface with `Batch(val entries: List<Pair<String, Any>>)`.
  - Factor `applyPref` out of `applyWrite` so Put and Batch share type handling and failure logging.
  - Add `fun putAll(entries: Map<String, Any>)`: update the snapshot once under `lock`, notify listeners exactly once, then submit one `WriteOp.Batch`. Preserve existing Put methods unchanged.
- `HudSection` reset/undo and `RainSection` reset/undo build one map and call `putAll` instead of looping over `putInt`/`putBoolean`/`putString`.
- `PrefWriteQueue` stays unchanged; a Batch is one envelope, so ordering and `awaitIdle` are preserved.

### B2. Font-size change without column respawn

- Add pure `RainGeometry.kt`:
  - `fun cellSize(density: Float, fontSizeMul: Float): Float = density * 13f * fontSizeMul`
  - `fun columns(width: Int, cell: Float): Int = maxOf(1, (width / cell).roundToInt())`
  - `fun rescale(value: Float, oldCell: Float, newCell: Float): Float` — returns `value` when `oldCell <= 0f`, else `value * newCell / oldCell`.
- `RainRenderer`:
  - `resize(width, height, s)` keeps its full-respawn contract and delegates cell/column math to `RainGeometry`.
  - Add `setFontSize(s)`: recompute `cell`, `rain.textSize`, and column count. When the count shrinks, truncate state arrays; when it grows, append newly respawned columns. Rescale `headY` and `speed` by the cell-size ratio. Preserve glyph arrays and brightness for retained columns.
  - `draw` keeps its existing per-frame behavior.
- Engine `repoListener` calls `setFontSize` on `rainFontSize` instead of `resize`. `RainPreview` `SideEffect` calls `setFontSize` after its first `resize`, using the same sentinel logic.
- Visual contract: at a given font size the output must match the previous build; during a drag columns keep falling from their current positions instead of jumping.

### B3. Cached glyph pool

- Add pure `RainGlyphs.kt`:
  - `fun pool(katakana: Boolean, digits: Boolean, latin: Boolean, symbols: Boolean): CharArray`
  - Build the same weighted distribution as today by repeating each glyph in proportion to its category weight: katakana 40 / 83 glyphs, digits 25 / 10, latin 23 / 24, symbols 12 / 15. A 1000-repeat scale keeps every glyph reachable and category probabilities within rounding error of the original weighted draw. Disabled categories contribute zero entries. Empty flags produce an empty pool.
- `RainRenderer` caches the pool and a flags fingerprint; `draw` rebuilds only when flags change. `randGlyph` becomes `pool[rnd.nextInt(pool.size)]`, returning `' '` when empty.
- No visual distribution change; only per-glyph weight arithmetic is removed.

### B4. Diagnostics

- `MatrixDataStore.notifyChanged`: log listener exceptions with `Log.w(TAG, "pref change listener failed", exception)`.
- `StatsSource.request`: log gather exceptions with a `TAG` constant and the cause. Keep the empty-frame fallback.

### B5. Tests

- `RainGeometryTest`: cell size, column count, rescale identity and ratio cases.
- `RainGlyphsTest`: empty flags, single category, category weights, full pool size, disabled flags.
- `PrefsLogicTest`: no changes required for existing clamps.
- `PrefWriteQueueTest`: add a case asserting batch envelope ordering against adjacent Put envelopes.

## Section C: PR checks and settings backup

### C1. PR workflow

- Add `.github/workflows/pr-checks.yml` triggered on `pull_request` (opened, synchronize, reopened).
- Steps: checkout, JDK 17, Android SDK 37 + build-tools 37.0.0, `:app:testDebugUnitTest`, `:app:assembleDebug`. No signing, no release, no publish.

### C2. Pure JSON codec

- Extract `LayoutsRepo.Json` into `internal object JsonCodec` in a new pure-Kotlin file with `read`, `writeStringInto`, and the parser. `LayoutsRepo` delegates to it; its public API and wire format are unchanged.

### C3. Settings backup format

- Add pure `SettingsBackup.kt`:
  - `const val FORMAT = "ghost-rain-settings"` and `const val VERSION = 1`.
  - `fun serialize(snapshot: Map<String, Any?>): String` — emits `{"format":"ghost-rain-settings","version":1,"values":{...}}`. Values retain Boolean/Int/Long/Float/String types: JSON integers within `Int` range parse back as `Int` (the app's common case), larger integers as `Long`, decimals as `Float`. Exclude `lastAppliedVersion` and `updatePromptDismissed`. Unsupported or null values are skipped.
  - `fun parse(raw: String): Map<String, Any>` — validates format and version, returns only supported typed entries, and throws `IllegalArgumentException` with a short reason on invalid format/version/value container.
- Unknown keys are preserved so dormant legacy keys survive a round trip. `version` must be an integral JSON number equal to `1`; `1.5` is rejected.
- `SettingsBackupTest` pins round-trip, exclusion of tracking keys, unknown-key preservation, malformed input, wrong format, and unsupported version.

### C4. Export/import UI

- Add `BackupActions` rows to `MainScreen` with two buttons; pass `SnackbarHostState` from `SettingsScreen` down to `MainScreen`.
- Use `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"))` for export and `OpenDocument()` with `arrayOf("application/json", "text/plain")` for import.
- Export: `SettingsBackup.serialize(MatrixDataStore.snapshot())` written to the returned Uri via `ContentResolver.openOutputStream`.
- Import: read the Uri via `openInputStream`, parse with `SettingsBackup.parse`, apply with `MatrixDataStore.putAll(entries)`, show success/failure through the existing snackbar host. Never apply a partial map on a parse failure.
- Import does not overwrite `lastAppliedVersion` or `updatePromptDismissed`; the in-app update prompt behavior is unchanged.
- All labels, messages, and content descriptions come from `strings.xml`.

## Data flow

- Pref writes: UI handler → `MatrixDataStore.put*` / `putAll` → snapshot + one listener notification → `PrefWriteQueue` → DataStore edit.
- Engine reads: `startup()` snapshot → sync readers on the frame thread; listener triggers `readPrefs()` and either `setFontSize` or `resize` on the engine's handler thread.
- Backup export: snapshot → `SettingsBackup.serialize` → SAF output stream.
- Backup import: SAF input stream → `SettingsBackup.parse` → validated map → `MatrixDataStore.putAll` → existing listener-driven refresh.

## Error handling

- Missing signing secrets, cert mismatch, tag mismatch, missing changelog: fail the release workflow before publish.
- Unreadable/unwritable SAF Uri or invalid backup: snackbar error; current prefs untouched.
- Listener or stats exceptions: logged, not propagated; existing fallbacks retained.
- Corrupt backup JSON: throw in pure codec, caught at the UI boundary.

## Verification

- `./gradlew :app:testDebugUnitTest`
- `./gradlew :app:assembleDebug`
- `./gradlew :app:assembleRelease`
- Local shell check of the release verification logic using the committed `ghost-rain.jks`: `keytool -exportcert` digest equals `apksigner verify --print-certs` digest for `app-release.apk` built with that key.
- Manual on-device check (not automatable here): rain drag continuity, glyph distribution, HUD placement unchanged; recorded as the only unchecked plan step.
