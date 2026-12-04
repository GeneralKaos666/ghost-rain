# Google Play Publishing Design

**Date:** 2026-12-03
**Status:** draft, awaiting partner review
**Scope:** publish Ghost Rain to Google Play Console from this repo: signed AAB uploads to Play tracks, store-listing sync from `fastlane/metadata/android`, and manual promotion between tracks, with a documented one-time console setup.

## Goal

Make every release publishable with two manual GitHub Actions runs:

1. `mode: upload` — build a signed AAB and push it to a Play track with the
   release notes from `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
2. `mode: promote` — move an already-uploaded release from one track to another
   once it has been verified.

The store listing (title, descriptions, screenshots, icon, feature graphic) is
sourced from the repo on demand through a `metadata` lane.

## Non-goals

- Creating the Play Console app through the API. Play has no API for app
  creation, declarations, or the first upload; those stay manual.
- Automatic promotion to production. Production is only reachable through an
  explicit `mode: promote` run.
- Switching to `gradle-play-publisher`, adding a custom Kotlin/Java Play client,
  or vendoring `google-api-client` beyond the `google-apis-androidpublisher_v3`
  gem.
- Staged rollouts, multi-locale listings, or an in-app update SDK.
- Changing `build.yml`, the APK release flow, unit tests, `minSdk`/`targetSdk`,
  or any wallpaper behaviour.

## Constraints and decisions already made

- Publisher tool is **fastlane supply**; the existing
  `fastlane/metadata/android/en-US/` tree is the metadata source of truth.
- Default upload track is **internal**; `mode: promote` takes `from` and `to`.
- The release event is a manual `workflow_dispatch`; nothing publishes on push.
- Existing release signing stays untouched: `RELEASE_STORE_*` from
  `local.properties`/env, with the dev-keystore fallback kept for local builds.
  The `KEYSTORE_*` repo secrets supply the same key in CI.
- Placeholder listing graphics are generated and committed now; they can be
  replaced before the production review without code changes.
- New Ruby files stay free of repo-specific style rules; no Ruby formatter is
  added.

## Current state

- `app/build.gradle.kts`: `applicationId = "org.ghostrain"`, `versionCode = 32`,
  `versionName = "5.1.0"`; release signing configured from `RELEASE_STORE_*`
  with a generated `keystore/dev-release.jks` fallback.
- `fastlane/metadata/android/en-US/` contains `title.txt`,
  `short_description.txt`, `full_description.txt`, `changelogs/23.txt`–`32.txt`,
  and `phoneScreenshots/*.png` (four 1080×1920 PNGs).
- `README.md` embeds those screenshots with their current paths.
- `.github/workflows/build.yml` builds a signed APK and creates a GitHub release
  from a manual dispatch. It does not build an AAB and has no Play credentials.
- No `Gemfile`, `Fastfile`, `Appfile`, or Play service-account handling exists.

Supply expects images under `<locale>/images/`:

```
fastlane/metadata/android/en-US/images/icon.png
fastlane/metadata/android/en-US/images/featureGraphic.png
fastlane/metadata/android/en-US/images/phoneScreenshots/*.png
```

The current screenshots sit one level too high, `icon.png` does not exist, and
`featureGraphic.png` does not exist. Play requires a 512×512 32-bit PNG icon and
a 1024×500 feature graphic before a listing can be reviewed.

## Approaches considered

1. **fastlane supply + a small Play API promote script (chosen).** Keeps the
   existing metadata layout, one Ruby toolchain in CI, and a promote step that
   copies a release object between tracks.
2. **gradle-play-publisher.** Gradle-only runtime and built-in promote task, but
   it moves metadata to `app/src/main/play/`, duplicating the fastlane tree and
   changing the repo layout.
3. **Direct Play Developer API script for everything.** Full control, but it
   reimplements bundle upload, metadata parsing, and screenshot handling that
   supply already provides.

## File changes

| Path | Change |
| --- | --- |
| `fastlane/Appfile` | new: `app_identifier("org.ghostrain")`; credentials are not a path here because CI passes JSON content |
| `fastlane/Supplyfile` | new: `package_name "org.ghostrain"`, `track "internal"`, `metadata_path "./fastlane/metadata/android"`, `skip_upload_apk true` |
| `fastlane/Fastfile` | new: `validate`, `upload`, `metadata`, `promote` lanes; one `play_credentials` helper resolving `PLAY_SERVICE_ACCOUNT_JSON_FILE` (path), then `PLAY_SERVICE_ACCOUNT_JSON` (content), then `fastlane/play-service-account.json` |
| `fastlane/lib/promote.rb` | new: Play API promotion, no fastlane action required |
| `Gemfile` | new: `fastlane`, `google-apis-androidpublisher_v3` |
| `Gemfile.lock` | new: resolved versions from the first `bundle install` |
| `fastlane/metadata/android/en-US/images/phoneScreenshots/*.png` | move the four existing screenshots here |
| `fastlane/metadata/android/en-US/images/icon.png` | new, 512×512 |
| `fastlane/metadata/android/en-US/images/featureGraphic.png` | new, 1024×500 |
| `.github/workflows/play-publish.yml` | new: manual upload/promote workflow |
| `docs/play-publishing.md` | new: console setup, secrets, release procedure, troubleshooting |
| `README.md` | update screenshot paths to `…/images/phoneScreenshots/`; add a short Play link placeholder only after the app is live |
| `.gitignore` | add `fastlane/play-service-account.json`, `.bundle/`, `vendor/bundle/` |

`app/build.gradle.kts` does not change. The release build gains no new task;
`bundleRelease` already exists.

## Architecture

### Fastfile lanes

| Lane | Purpose |
| --- | --- |
| `fastlane android validate` | Offline checks. Parses `versionCode`/`versionName` from `app/build.gradle.kts`, asserts the matching changelog exists, asserts the icon and feature graphic exist with exact dimensions (PNG IHDR header read in Ruby, no image gem), asserts at least two phone screenshots. Fails on any miss. |
| `fastlane android upload track:<name> status:<status>` | `supply` with `aab: app/build/outputs/bundle/release/app-release.aab`, `track:`, `release_status:`; skips metadata and image upload so only the bundle and release notes go up. Release notes come from `changelogs/<versionCode>.txt`. Rejects `track == "production"`. |
| `fastlane android metadata` | `supply` with `skip_upload_aab: true`, pushing title, descriptions, screenshots, icon and feature graphic. Used after listing edits, not on every release. |
| `fastlane android promote from:<track> to:<track> [status:<status>]` | `fastlane/lib/promote.rb`: create an edit, read the source track, select the release with the highest `versionCodes`, write the same release object to the target track, commit the edit. Refuses identical `from`/`to` and refuses a source track with no releases. |

Production is reachable only through `promote`; `upload` rejects it outright.
`promote` does not rebuild or re-upload; it moves the existing release.

The signing guard is not part of `validate`, because local validation must work
without credentials. It is a dedicated CI step that fails when any
`RELEASE_STORE_*` value is missing, and `upload` itself fails if the AAB is
absent.

### promote.rb

Uses `Google::Apis::AndroidpublisherV3::AndroidPublisherService` with the
service-account JSON and `https://www.googleapis.com/auth/androidpublisher`:

1. `edits.insert(package_name)`.
2. `tracks.get(package_name, edit_id, from_track)`.
3. Pick the release with the highest `versionCodes`, keep its `name`,
   `versionCodes`, `releaseNotes`, and set `status` to the requested status
   (default `completed`).
4. `tracks.update(package_name, edit_id, to_track, track_object)`.
5. `edits.commit(package_name, edit_id)`.

Errors from the commit are re-raised with the track names and version codes in
the message. A rescue block calls `edits.delete` when an edit was created but
not committed, so a failed run does not leave a dangling edit.

### CI workflow `play-publish.yml`

`on: workflow_dispatch` with inputs:

| Input | Type | Default | Meaning |
| --- | --- | --- | --- |
| `mode` | choice, `upload` / `promote` | `upload` | Bundle upload or track promotion |
| `track` | choice, `internal` / `closed` / `open` / `production` | `internal` | Target for `upload` |
| `from_track` | choice, same list | `internal` | Source for `promote` |
| `to_track` | choice, same list | `closed` | Target for `promote` |
| `status` | choice, `completed` / `draft` | `completed` | Release status |

`concurrency: group: play-publish, cancel-in-progress: false` so two runs cannot
interleave edits.

Steps:

1. `actions/checkout@v7`, `actions/setup-java@v6` (Zulu 21),
   `android-actions/setup-android@v4` with the same packages as `build.yml`.
2. `ruby/setup-ruby` with `bundler-cache: true`.
3. Verify `KEYSTORE_*` and `PLAY_SERVICE_ACCOUNT_JSON` are non-empty.
4. Write `$RUNNER_TEMP/ghost-rain.jks` from `KEYSTORE_B64` and
   `local.properties` from the keystore secrets (same block as `build.yml`).
5. Write `$RUNNER_TEMP/play-service-account.json` from
   `PLAY_SERVICE_ACCOUNT_JSON`, `chmod 600`.
6. `bundle exec fastlane android validate`.
7. `mode: upload` → `./gradlew bundleRelease`, assert
   `app/build/outputs/bundle/release/app-release.aab` exists, verify the AAB
   signer with `keytool -printcert -jarfile` against the keystore certificate,
   then `bundle exec fastlane android upload …`.
8. `mode: promote` → `bundle exec fastlane android promote …`; no build.

Secrets are never echoed. The service-account file lives only under
`$RUNNER_TEMP`. Production promotion requires selecting `to_track=production`
by hand.

### Listing graphics

Placeholder generation happens once during implementation and the results are
committed:

- `icon.png` — 512×512, upscaled from `app/src/main/res/drawable/ic_launcher.png`
  (192×192). Accepted for internal and closed testing; replace with a real
  512×512 source before the production review.
- `featureGraphic.png` — 1024×500, center-cropped from a rain wallpaper screenshot
  (no title overlay; the wallpaper itself carries the brand).

The generation command is recorded in `docs/play-publishing.md` so the assets
can be regenerated when better sources exist. No image tool becomes a build
dependency.

## One-time console setup (documented, not automated)

`docs/play-publishing.md` covers, in order:

1. Create the app in Play Console with package `org.ghostrain`, complete every
   declaration (content rating, data safety, target audience, ads, news, COVID),
   and enable Play App Signing using the existing release keystore as the upload
   key.
2. Build the first AAB locally with real `RELEASE_STORE_*` credentials and
   upload it by hand to the internal track. The API cannot do this first step.
3. Create a Google Cloud project, enable the Android Publisher API, create a
   service account, download its JSON key, and grant the account
   *Release manager* access in Play Console → Users and permissions.
4. Store `PLAY_SERVICE_ACCOUNT_JSON` as a repository secret next to the existing
   `KEYSTORE_*` secrets.
5. Note the new-account gate: a personal developer account cannot publish to
   production until a closed test runs with the required testers for the
   required days; the internal-first flow matches that.

## Error handling and guards

- Missing changelog for the current `versionCode` → `validate` fails before any
  upload.
- Tag/`versionName` mismatch → existing `build.yml` check stays; the Play
  workflow does not create tags, so it only checks the changelog.
- Dev-keystore fallback in CI → the signing-secret step fails because
  `RELEASE_STORE_*` is absent; a dev-signed AAB would be rejected by Play anyway.
- Duplicate `versionCode` → supplied by Play as an API error; the documentation
  says to bump `versionCode` before rerunning.
- Missing upload-key enrollment → Play rejects the AAB; documented remediation
  is re-uploading the first AAB with the enrolled key.
- Promote from an empty track → the lane fails with the track name.
- Service account lacks permission → Play returns 401/403; documented remedy is
  the *Release manager* grant.

## Testing

- `bundle exec fastlane android validate` is the offline test: it exercises the
  version-code parser, changelog lookup, PNG dimension reader, and screenshot
  count without network access.
- `promote.rb` is exercised against the real internal → closed move once the app
  exists; there is no offline API mock, and adding one is out of scope.
- The real verification is the first internal-track upload. Unit tests and
  `build.yml` behaviour are unchanged and must still pass.

## Risks

- `fastlane` install on Termux is heavy (native gem builds). Local publishing is
  optional; CI on Ubuntu is the supported path, and `docs/play-publishing.md`
  says so.
- Placeholder graphics may fail the production review. They are explicitly
  labelled replaceable, and only internal/closed testing is expected to use
  them.
- Play policy changes (target SDK floor, tester requirements) can invalidate the
  documented gate; the docs page states the rule with a date so drift is visible.
- A failed promote leaves the release on the source track only; the rescue
  path deletes the uncommitted edit, so no half-written state reaches Play.
