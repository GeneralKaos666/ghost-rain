# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Primary users are Android tinkerers and fans of matrix-style aesthetics who
want a striking, deeply customizable live wallpaper with optional
at-a-glance system stats and no tracking. They configure the wallpaper from
the Ghost Rain settings app on their phone and apply it to home and lock
screens through the Android wallpaper picker.

## Product Purpose

Ghost Rain turns Android home and lock screens into a personalized system
surface. It ships two wallpaper modes under one lightweight app:

- **Rain** — falling digital-rain columns plus an optional, configurable
  system HUD (title, RAM, disk, battery, CPU, network/IP, uptime).
- **XMB wave** — a WebGL2 wave wallpaper with presets and tuning.

The product exists to make a visually distinctive, locally rendered
wallpaper easy to tune in real time while keeping the user's data on their
device. Success is qualitative at present: fast setup, immediate live
feedback while adjusting, and confidence that nothing leaves the phone. No
product metrics or targets are recorded.

## Positioning

Privacy-first by architecture, not by promise. Ghost Rain has no internet
permission, no trackers, and no analytics; it reads system stats locally and
renders everything on device. It combines two distinct wallpaper modes with
deep live customization, a shared configuration across home and lock
screens, and lock-screen IP redaction by default as an opt-out safeguard.

## Operating Context

- Android 12+ (minSdk 31, targetSdk 36), phone and tablet form factors;
  Material 3 Expressive controls over a framework `Canvas` engine and a
  WebGL2 WebView for XMB wave.
- Users set the wallpaper through the system picker ("Set Ghost Rain
  wallpaper" / "Set XMB wallpaper"), choosing Home, Lock, or Both. Android
  gives no completion signal; after an app update users must re-apply the
  wallpaper through the existing picker flow.
- One shared HUD configuration applies to both home and lock screens; only
  IP redaction branches on real lock state. Legacy HOME/LOCK split keys remain
  dormant.
- Settings are organized as a top-level main menu plus HUD, Rain, and XMB
  detail screens. Rain and HUD screens host live previews; XMB has a
  collapsible live WebGL preview. Detail screens are scrollable columns, not
  lazy lists.
- Distribution includes Android APKs and documented Google Play publishing;
  the project is community-maintained and GPL-3.0-or-later.

## Capabilities and Constraints

### Rain wallpaper and HUD

- Stateful rain columns with per-glyph brightness, instant-swap shimmer,
  katakana/digits/Latin/symbol glyph sets, speed, hue, font size, column
  length range, frame rate, and color+shimmer presets. Tunable live.
- Optional HUD with toggleable and reorderable elements: custom title, RAM,
  disk, battery, CPU, network/IP, uptime. Position and size sliders; HUD
  color follows system dynamic color or classic green fallback.
- IP is redacted on the real lock screen by default; showing it requires a
  warning confirmation. Redaction does not apply to the wallpaper-picker
  preview.
- Named layouts serialize HUD preferences to JSON; reset clears the current
  layout label. Layout reorder-save preserves unknown stored order tokens.
- The engine path (`MatrixWallpaperService.kt`, `RainRenderer.kt`) stays
  dependency-free.

### XMB wave wallpaper

- Co-equal second wallpaper mode using a bundled WebGL2 page. Hidden when
  WebGL2 is unavailable.
- Presets (Original, Ocean night, Violet night, Sunset day), wave speed,
  brightness, opacity, wave height, spacing, detail, particle count/opacity/
  size, and tint controls (2D hue × value pad, saturation slider).
- Collapsible live preview, closed by default, session-only; pauses when
  collapsed, backgrounded, or the screen is left.

### Technical constraints

- Kotlin only, single Gradle module `:app`, Compose Material 3 settings UI;
  no layout XML, no ViewBinding, no third-party dependencies beyond listed
  AndroidX/Compose/DataStore/JUnit libraries.
- Java 21 source/bytecode target built on JDK 21, but APIs come from
  `android.jar`; JDK-only classes unavailable on Android 12+ are off limits.
- `MatrixDataStore` is the single source of truth: blocking startup
  migration from legacy `SharedPreferences` ("matrix") then snapshot-backed
  synchronous reads and writes; DataStore is the store.
- Global rain preferences and element order are shared across screens, not
  per-screen. `HudPrefs.keyOf` is the single source for HUD pref
  keys/defaults.
- Signing: committed `ghost-rain.jks` is intentional; release builds prefer
  `local.properties`/environment credentials, else a persistent dev keystore.
- No lint configuration and no push CI; `.github/workflows/build.yml` is
  manually dispatched release build.
- GPL-3.0-or-later; bundled VT323 font under SIL OFL 1.1.
- Fastlane full description still advertises separate HOME/LOCK HUD configs;
  current code does not implement that split. This copy is stale.

## Brand Commitments

- Name: **Ghost Rain**. Wallpaper modes are **Rain** and **XMB wave**;
  overlay is **HUD**; primary action is **Set Ghost Rain wallpaper** or
  **Set XMB wallpaper**.
- Community-maintained open-source project, originally created by Aquarian
  Intel.
- Privacy-first posture is a binding product and communication constraint:
  never add network access, telemetry, or data collection.
- Existing visual assets are committed: four phone screenshots under
  `fastlane/metadata/android/en-US/images/phoneScreenshots/`, plus VT323 font
  and bundled XMB page. No other brand kit is recorded.

## Evidence on Hand

- `README.md` — features, build, setup, credits.
- `fastlane/metadata/android/en-US/` — title, short/full description,
  changelogs, four phone screenshots (`01-rain-wallpaper.png`,
  `02-hud.png`, `03-rain-settings.png`, `04-xmb-wave.png`).
- `AGENTS.md` and `CONTRIBUTING.md` — architecture, pref conventions,
  release rules.
- `docs/specs/` and `docs/plans/` — approved designs for Compose rewrite,
  rain preview, XMB WebGL mode and simplified controls/preview, Play
  publishing, quality passes.
- Unit tests: `PrefsLogicTest`, `DataStoreMigrationTest` (pure JVM).
- Privacy policy URL configured in strings:
  https://generalkaos666.github.io/ghost-rain/privacy-policy.html
- No testimonials, press coverage, benchmarks, or download/user metrics are
  recorded. Do not fabricate them.

## Product Principles

1. **Privacy is structural.** No network permission, no analytics, no
   accounts; sensitive data such as IP stays redacted on lock by default.
2. **Tune it live.** Settings changes should show up immediately through live
   previews, and changes apply without restarting the wallpaper.
3. **Two modes, one app.** Rain + HUD and XMB wave are both first-class
   wallpaper choices; future work should not treat XMB as disposable.
4. **Local, at a glance.** HUD stats and controls should stay fast, compact,
   and legible on the lock and home screens.
5. **Community-owned openness.** Preserve GPL-3.0-or-later licensing,
   attribution, and a low-dependency engine.

## Accessibility & Inclusion

- Reduced-motion handling exists for UI press feedback: spring scale
  animations are skipped when system animations are disabled
  (`animationsReduced`).
- Touch controls use Material 3 components; minimum touch target and formal
  accessibility conformance level are not documented.
- No accessibility conformance target (e.g., WCAG) is recorded; treat
  formal compliance as an undecided product decision.
