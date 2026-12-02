# Summary

<!-- What changes, and why. Link the issue when one exists. -->

## Type

- [ ] Bug fix
- [ ] Feature
- [ ] Refactor (no behavior change)
- [ ] Build, CI, or docs

## Testing

<!-- List what you ran, with results. -->

- [ ] `./gradlew :app:testDebugUnitTest`
- [ ] `./gradlew :app:assembleDebug`
- [ ] Manual check on a device or emulator (describe below)

## Checklist

- [ ] Pref keys and defaults are read through `MatrixDataStore` only (no new `SharedPreferences`).
- [ ] A pref-default or key change was made in its single source (`HudPrefs`, `RainPrefs`, `XmbPrefs`).
- [ ] No new dependency on the wallpaper engine path (`RainRenderer`, `MatrixWallpaperService`).
- [ ] No layout XML or ViewBinding added; Settings stays Compose.
- [ ] README/fastlane metadata updated if user-visible behavior or version changed.
- [ ] Commits follow Conventional Commits.

## Screenshots or recordings

<!-- Required for visible UI changes. -->
