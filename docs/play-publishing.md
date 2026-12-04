# Publishing to Google Play

Ghost Rain is published to Google Play from this repository with fastlane
`supply` and a small Play API promotion script. Uploads and promotions are
manual GitHub Actions runs; nothing publishes on push.

## One-time Play Console setup

Complete these steps once. The Play API cannot create an app, pass the Play
declarations, or perform the first upload.

1. In [Play Console](https://play.google.com/console), create the app with the
   package name `org.ghostrain`.
2. Complete every declaration: content rating, data safety, target audience and
   content, ads, news, and COVID-19 contact tracing.
3. Add the privacy policy URL
   `https://generalkaos666.github.io/ghost-rain/privacy-policy.html` under
   **App content → Privacy policy**. The Data safety answers are **no data
   collected** and **no data shared**: the app has no `INTERNET` permission and
   no analytics or ads. The policy is `docs/privacy-policy.html`, published by
   `.github/workflows/pages.yml`; enable **Settings → Pages → Source: GitHub
   Actions** once. The app links the same page from its main screen.
4. Enable **Play App Signing** and register the existing release keystore as the
   upload key. The keystore is the one behind `RELEASE_STORE_FILE`
   (`ghost-rain.jks`), not the generated `keystore/dev-release.jks` dev key.
5. Build the first bundle locally with real signing credentials and upload it to
   the **internal** or **closed testing** track by hand in the Play Console:

   ```bash
   ./gradlew bundleRelease
   # app/build/outputs/bundle/release/app-release.aab
   ```

   The upload key enrolled in step 4 is what makes later API uploads match this
   first one.

## Service account

1. Create a Google Cloud project and enable the **Android Publisher API**.
2. Create a service account and download its JSON key.
3. In Play Console → **Users and permissions**, invite the service account email
   and grant **Release manager** (app-level permission).

The JSON key becomes the `PLAY_SERVICE_ACCOUNT_JSON` GitHub secret.

## Repository secrets

| Secret | Value |
| --- | --- |
| `PLAY_SERVICE_ACCOUNT_JSON` | Raw JSON key of the Play service account |
| `KEYSTORE_B64` | Base64 of the upload keystore (`base64 -w0 ghost-rain.jks`) |
| `KEYSTORE_STORE_PASSWORD` | Keystore password |
| `KEYSTORE_KEY_ALIAS` | Upload key alias |
| `KEYSTORE_KEY_PASSWORD` | Upload key password |

The `KEYSTORE_*` secrets are the same ones `Build signed release APK` already
uses. Missing any of them fails the `Verify publishing secrets` step when
`mode=upload`; promote runs need only `PLAY_SERVICE_ACCOUNT_JSON`.

## Local setup

Publishing locally is optional; CI on Ubuntu is the supported path.

```bash
# Termux only; the fastlane install is heavy
pkg install ruby
bundle install

# Credentials: either a file path or the JSON content
export PLAY_SERVICE_ACCOUNT_JSON_FILE=/path/to/play-service-account.json
# or
export PLAY_SERVICE_ACCOUNT_JSON="$(cat /path/to/play-service-account.json)"

bundle exec fastlane android validate   # offline, no credentials needed
bundle exec fastlane android check      # credentials + Play app access
```

A local `fastlane/play-service-account.json` is also read, and it is gitignored.

## Release procedure

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` with the
   release notes (plain text, Play displays them as-is).
3. Run **Build signed release APK** (`build.yml`) for the GitHub release.
4. Run **Play publish** with `mode=upload`, `track=alpha` (closed testing; use
   `internal` for a private build). The workflow builds the AAB, validates the
   listing, verifies the bundle signature and uploads the bundle with the
   release notes.
5. Install from that track and verify on a device.
6. Run **Play publish** with `mode=promote` to move the release to `alpha`
   (closed testing), `beta` (open testing), or `production` once you are
   satisfied.

`Play publish` uses `status=completed` by default, which submits for review on
alpha, beta and production tracks. Choose `status=draft` to stage without
submitting.

Track IDs follow the Play API: `internal`, `alpha` (closed testing), `beta`
(open testing) and `production`. A custom closed track keeps its own ID, so add
it to `PLAY_TRACKS` in `fastlane/Fastfile` and to the workflow choices before
using it. Promotion uses the same `PLAY_TRACKS` list.

The metadata lane finds the track that already contains the current
`versionCode` (falling back to `alpha`), so upload the bundle first or pass
`track:<name>`. It updates the listing text, screenshots and graphics, not the
release notes.

To push listing changes (title, descriptions, screenshots, icon, feature
graphic), run the metadata lane locally or from a shell with credentials:

```bash
bundle exec fastlane android metadata
```

## New-account gate

A personal developer account cannot publish to production until a closed test
runs with the number of testers and the number of days Google requires. As
observed on 2026-12-03 that is 12 testers for 14 continuous days. The
closed-testing default (`alpha`) matches this gate; organization accounts are
not subject to it.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| `Version code N has already been used` | Bump `versionCode`, add the changelog, rebuild |
| Upload rejected with a certificate error | The AAB was signed by a key Play does not know. Enroll that upload key, or rebuild with the enrolled key; the dev keystore can never upload |
| `401`/`403` from the Play API | Service account lacks **Release manager**, or the Android Publisher API is not enabled |
| `missing changelog … for versionCode N` | Add `changelogs/N.txt`; `fastlane android validate` prints the exact path |
| `icon.png is WxH, expected 512x512` | Regenerate the listing icon (see below) |
| Promote says the source track has no releases | Upload to that track first; a track with no release cannot be promoted |
| Bundle signature step fails | `RELEASE_STORE_*` points at a different key than the enrolled upload key |

## Listing graphics

The committed assets are generated from the app itself, not stock art:

- `icon.png` — 512×512 redraw of the launcher's six falling columns, as a
  32-bit PNG. Redrawn at listing size instead of upscaling the 192 px launcher
  source, so the edges stay sharp.
- `featureGraphic.png` — 1024×500: "Ghost Rain" headline, tagline and a HUD
  screen capture on the dark green background.
- `phoneScreenshots/` — four 1080×1920 composites of the main screen, HUD,
  Rain and XMB settings, each framed with a headline.

Regenerate them from a current device build (ImageMagick, 1080×1920 canvas)
after a major UI change, and keep the same file names so `supply` replaces the
existing images. Play requires the icon at exactly 512×512 (32-bit PNG), the
feature graphic at 1024×500, and phone screenshots no wider than a 2:1 ratio.
