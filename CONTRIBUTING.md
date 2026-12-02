# Contributing to Ghost Rain

## Build and test

- JDK 21; Android SDK platform 37 and build-tools 37.0.0; minSdk 31, targetSdk 36.
- `./gradlew :app:testDebugUnitTest` runs pure JVM tests. No device or emulator is needed.
- `./gradlew assembleDebug` builds the debug APK.
- `./gradlew assembleRelease` builds a signed APK. Without configured signing credentials, it uses a generated dev keystore under `keystore/` (gitignored); that APK cannot update a store-published install.
- On Termux, set `aapt2Override=/data/data/com.termux/files/usr/bin/aapt2` in `local.properties`, or set the `AAPT2_OVERRIDE` environment variable. Other machines need no override.

## Java 21 target

- Source and bytecode target are Java 21; build with JDK 21.
- The API surface is still the Android platform (`android.jar`), not the JDK. JDK 21-only classes (`SequencedCollection`, etc.) do not exist on Android 12+ and fail at runtime, so stay on the platform API surface.
- The Kotlin compiler's boot classpath does include the JDK, so a JDK-only API can compile and then crash with `NoClassDefFoundError`. Prefer calls that `android.jar` can resolve.
- Kotlin is the only source language. If Java sources are added, D8 in AGP 9.4.1 accepts Java 21 records and pattern switches down to minSdk 31 (verified with a probe build).

## Architecture rules

- Dependencies go in `gradle/libs.versions.toml` only. Current runtime dependencies are Compose (BOM, Material3, foundation, runtime, UI), `activity-compose`, and `datastore-preferences`. Do not add libraries to the wallpaper engine path.
- `MatrixWallpaperService.kt` and `RainRenderer.kt` stay dependency-free: Android framework plus Kotlin stdlib only. Put testable decision logic in pure-Kotlin objects with no Android imports.
- The settings UI is entirely Compose in `SettingsScreen.kt`, `MainScreen.kt`, `HudScreen.kt`, `RainScreen.kt`, and the small canvas helpers. There is no layout XML and no ViewBinding. Value XML (`themes.xml`, `strings.xml`) is fine.
- All user-visible strings live in `res/values/strings.xml`.
- New source files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.

## Preferences

- `HudPrefs`, `RainPrefs`, `AppPrefs`, and `RainSettings.fromSnapshot` are the single sources of pref keys, defaults, and ranges. Change a key or default in one place only.
- There is one HUD config (`keyOf(base)`); legacy `*Lock` keys stay dormant in storage. All rain settings and element `order` are global.
- Pref writes go through `MatrixDataStore` and `PrefWriteQueue`, in submission order. Unknown `order` tokens round-trip verbatim; never persist a filtered order bare.
- Named layouts are JSON snapshots in the `layouts` pref. Keep that wire format compatible with older builds.

## Tests and reviews

- Add a JVM unit test for every new pure-logic branch. Tests must not depend on Android framework classes.
- Keep commits small and conventional (`feat:`, `fix:`, `perf:`, `docs:`, `ci:`, `build:`, `test:`, `refactor:`).
- Every commit is GPG-signed: unlock the key, commit with `-S`, then verify with `git verify-commit HEAD`.

## Releases

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and update other metadata as needed.
3. Dispatch the `Build signed release APK` workflow with tag `v<versionName>`. The workflow requires all four signing secrets and verifies the APK certificate before publishing.
4. Pull requests run unit tests and a debug build via `pr-checks.yml`.

`AGENTS.md` exists only on some local machines; it is not tracked. This file is the contributor-facing source of truth.
