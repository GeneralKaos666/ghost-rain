# Ghost Rain

A digital-rain (matrix-style) **live wallpaper** for Android with an optional,
fully configurable **system HUD** — RAM, disk, battery, CPU, IP and uptime —
that you can position, size, and curate under one shared config for your home
and lock screens.

- **Private by design:** no internet permission, no trackers, no analytics.
- **Small footprint:** AndroidX + Jetpack Compose (Material 3 Expressive) Settings
  UI over a framework `Canvas` wallpaper engine — no other third-party dependencies.
- **License:** GPL-3.0-or-later.

## Features

- Stateful falling columns with per-glyph brightness and an instant-swap
  "shimmer" (adjustable rate).
- **Fully customizable rain**: speed multiplier, color hue (visual picker),
  glyph font size, column length range, and frame rate — all tunable live.
- **Toggleable glyph sets**: katakana, digits, Latin letters, and symbols
  can each be enabled or disabled independently.
- Balanced katakana / digits / Latin / symbol glyph set over pure black.
- Optional HUD: custom title, RAM, disk, battery, CPU, IP, uptime — each
  toggleable, freely positioned/sized, with a live preview on the HUD and an
  expandable live preview on the rain screen.
- **Material 3 Expressive controls**: connected button groups, expressive
  shapes, spring motion, and reduced-motion fallbacks.

## Screenshots

<table>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01-rain-wallpaper.png" width="200" alt="Home — live wallpaper status and settings sections"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02-hud.png" width="200" alt="HUD — live preview and overlay controls"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03-rain-settings.png" width="200" alt="Rain — presets, hue, glyphs"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04-xmb-wave.png" width="200" alt="XMB wave — live preview and wave controls"></td>
  </tr>
</table>

## Build

Requirements: JDK 21 and Android SDK platform 37 / build-tools 37.0.0
(minSdk 31, targetSdk 36).

```sh
./gradlew assembleDebug                 # debug APK
./gradlew :app:testDebugUnitTest        # pure JVM tests
./gradlew assembleRelease               # signed release APK
# output: app/build/outputs/apk/release/app-release.apk (falls back to
# app-release-unsigned.apk only if no keystore could be created)
```

On Termux, AGP cannot use the Maven AAPT2 binary. Set an override in
`local.properties` (gitignored):

```properties
aapt2Override=/data/data/com.termux/files/usr/bin/aapt2
```

`AAPT2_OVERRIDE` in the environment works too. On other machines, leave both
unset. See [CONTRIBUTING.md](CONTRIBUTING.md) for architecture and release rules.

Publishing to Google Play is documented in
[docs/play-publishing.md](docs/play-publishing.md).

## Setup (in the app)

1. Open **Ghost Rain**, tap **SET GHOST RAIN WALLPAPER**.
2. Choose **Both** (home + lock).
3. After any app update, re-set the wallpaper so the new build is applied.

If the lock-screen clock overlaps the HUD, set the lock clock size to **Small**
in your phone's lock-screen / wallpaper settings.

## Credits & licenses

- **Original author:** [Aquarian Intel](https://codeberg.org/aquarianintel) — Ghost Rain was
  originally created by Aquarian Intel and is maintained by the community.
- App code: GPL-3.0-or-later — see [LICENSE](LICENSE).
- Bundled font **VT323** by Peter Hull, under the SIL Open Font License 1.1 —
  see [app/src/main/assets/OFL.txt](app/src/main/assets/OFL.txt).
