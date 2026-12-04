# Google Play Publishing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Publish Ghost Rain to Google Play from this repo with manual `upload` and `promote` GitHub Actions runs, driven by fastlane supply and the existing `fastlane/metadata/android` tree.

**Architecture:** fastlane lanes resolve Play credentials, validate listing assets offline, and upload a signed AAB to a non-production track. A small `google-apis-androidpublisher_v3` script clones the latest release between tracks for promotion. One `workflow_dispatch` workflow runs either lane after writing the keystore and service-account JSON from secrets.

**Tech Stack:** fastlane supply, `google-apis-androidpublisher_v3`, Ruby/Bundler, Gradle `bundleRelease`, GitHub Actions, ImageMagick for one-time listing graphics.

**Spec:** `docs/specs/2026-12-03-play-publishing-design.md`

## Global Constraints

- `applicationId` stays `org.ghostrain`; `versionCode` = 32 and `versionName` = "5.1.0" at plan time.
- Tracks are exactly `internal`, `closed`, `open`, `production`; default upload track is `internal`.
- `upload` MUST reject `production`; production is reachable only through `promote`.
- Publishing is manual `workflow_dispatch` only; nothing runs on push.
- `app/build.gradle.kts` does not change. `build.yml`, unit tests, `minSdk 31`, `targetSdk 36`, `compileSdk 37.1`, JDK 21 stay unchanged.
- Release notes come from `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
- Listing limits: title ≤ 30 chars, short description ≤ 80, full description ≤ 4000.
- Required graphics: `icon.png` 512×512 32-bit PNG, `featureGraphic.png` 1024×500, ≥ 2 phone screenshots.
- Secrets: `PLAY_SERVICE_ACCOUNT_JSON`, plus the existing `KEYSTORE_B64`, `KEYSTORE_STORE_PASSWORD`, `KEYSTORE_KEY_ALIAS`, `KEYSTORE_KEY_PASSWORD`.
- Every commit is GPG-signed (`git commit -S`); verify with `git verify-commit HEAD`.
- Metadata dir may be overridden with `PLAY_METADATA_DIR` for offline validation tests.

## Review Focus

- Missing changelog for a bumped `versionCode` → `validate` fails before any upload. Tested in Task 2.
- `icon.png` at the wrong size → `validate` fails. Tested in Task 2 with a fixture dir.
- Listing text over Play limits (`title.txt` > 30) → `validate` fails. Tested in Task 2.
- `upload` aimed at `production` → lane refuses and points at `promote`. Tested in Task 3.
- `promote` with identical or unknown tracks → fails before creating a Play edit. Tested in Task 4.
- AAB signed with the dev keystore → CI signing-secret step fails instead of uploading a rejected bundle. Verified in Task 5 review; no offline test possible.

---

### Task 1: Supply-compatible listing assets

**Files:**
- Move: `fastlane/metadata/android/en-US/phoneScreenshots/` → `fastlane/metadata/android/en-US/images/phoneScreenshots/`
- Create: `fastlane/metadata/android/en-US/images/icon.png`
- Create: `fastlane/metadata/android/en-US/images/featureGraphic.png`
- Modify: `README.md` (four screenshot `src` paths)
- Modify: `.gitignore`

**Interfaces:**
- Produces: `fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png,phoneScreenshots/*.png}`, the layout fastlane supply reads.

- [ ] **Step 1: Move the screenshots**

```bash
mkdir -p fastlane/metadata/android/en-US/images
git mv fastlane/metadata/android/en-US/phoneScreenshots \
  fastlane/metadata/android/en-US/images/phoneScreenshots
```

- [ ] **Step 2: Generate the two required graphics**

```bash
magick app/src/main/res/drawable/ic_launcher.png \
  -filter Lanczos -resize 512x512! -alpha on \
  PNG32:fastlane/metadata/android/en-US/images/icon.png
magick fastlane/metadata/android/en-US/images/phoneScreenshots/01-rain-wallpaper.png \
  -resize 1024x1820^ -gravity center -crop 1024x500+0+0 +repage \
  PNG24:fastlane/metadata/android/en-US/images/featureGraphic.png
```

No text overlay: the feature graphic is a center strip of the rain wallpaper, so no font is required on Termux. Both files are placeholders to be replaced before the production review.

- [ ] **Step 3: Verify dimensions**

Run:

```bash
identify -format '%f %wx%h %[channels]\n' \
  fastlane/metadata/android/en-US/images/icon.png \
  fastlane/metadata/android/en-US/images/featureGraphic.png
```

Expected: `icon.png 512x512 srgba` and `featureGraphic.png 1024x500 srgb`.

- [ ] **Step 4: Update README screenshot paths**

Replace all four occurrences of `fastlane/metadata/android/en-US/phoneScreenshots/` with `fastlane/metadata/android/en-US/images/phoneScreenshots/` in `README.md`.

Run: `grep -c "en-US/images/phoneScreenshots/" README.md` → expected `4`; `grep -c "en-US/phoneScreenshots/" README.md` → expected `0`.

- [ ] **Step 5: Ignore credentials and Bundler output**

Append to `.gitignore`:

```
fastlane/play-service-account.json
.bundle/
vendor/bundle/
```

- [ ] **Step 6: Commit**

```bash
git add fastlane/metadata README.md .gitignore
git commit -S -m "build(play): add supply-compatible listing assets"
```

---

### Task 2: fastlane scaffold and `validate` lane

**Files:**
- Create: `Gemfile`
- Create: `Gemfile.lock`
- Create: `fastlane/Appfile`
- Create: `fastlane/Supplyfile`
- Create: `fastlane/Fastfile`

**Interfaces:**
- Produces: `fastlane android validate`; constants `PACKAGE_NAME = "org.ghostrain"`, `PLAY_TRACKS`, `BUNDLE_PATH`, `IMAGE_DIR`, `LISTING_DIR`; helpers `png_dimensions(path)`, `play_credentials`, `validate_listing`; `METADATA_DIR` overridable via `PLAY_METADATA_DIR`.

- [ ] **Step 1: Write the failing test (fixture-based validate run)**

Old listing must fail before graphics exist? Graphics already exist from Task 1, so test the negative case with a fixture:

```bash
tmp="$(mktemp -d)"; mkdir -p "$tmp/en-US/changelogs" "$tmp/en-US/images/phoneScreenshots"
cp fastlane/metadata/android/en-US/{title.txt,short_description.txt,full_description.txt} "$tmp/en-US/"
cp fastlane/metadata/android/en-US/changelogs/32.txt "$tmp/en-US/changelogs/"
magick -size 400x400 xc:black "$tmp/en-US/images/icon.png"
magick -size 1024x500 xc:black "$tmp/en-US/images/featureGraphic.png"
cp fastlane/metadata/android/en-US/images/phoneScreenshots/0{1,2}-*.png "$tmp/en-US/images/phoneScreenshots/"
PLAY_METADATA_DIR="$tmp" bundle exec fastlane android validate
```

Run it and expect it to fail because fastlane is not installed yet (`Could not locate Gemfile` / `fastlane: command not found`). Keep `$tmp` for Step 5.

- [ ] **Step 2: Add the Gemfile**

```ruby
source "https://rubygems.org"

gem "fastlane", ">= 2.220"
gem "google-apis-androidpublisher_v3", ">= 0.60"
```

Run `bundle install` and commit the generated `Gemfile.lock` with the file. Run `bundle lock --add-platform x86_64-linux` before committing so CI resolves the same lock. Local install is optional; if a native gem fails on Termux, the workflow on Ubuntu is the supported path, and the lock can be produced on any machine.

- [ ] **Step 3: Add `fastlane/Appfile` and `fastlane/Supplyfile`**

`fastlane/Appfile`:

```ruby
app_identifier("org.ghostrain")
```

`fastlane/Supplyfile`:

```ruby
package_name "org.ghostrain"
track "internal"
metadata_path "./fastlane/metadata/android"
skip_upload_apk true
```

- [ ] **Step 4: Write `fastlane/Fastfile`**

Required top-level values:

```ruby
PACKAGE_NAME = "org.ghostrain"
ROOT = File.expand_path("..", __dir__)
METADATA_DIR = ENV["PLAY_METADATA_DIR"] || File.join(ROOT, "fastlane", "metadata", "android")
LISTING_DIR = File.join(METADATA_DIR, "en-US")
IMAGE_DIR = File.join(LISTING_DIR, "images")
BUNDLE_PATH = File.join(ROOT, "app", "build", "outputs", "bundle", "release", "app-release.aab")
PLAY_TRACKS = %w[internal closed open production].freeze
```

Required helper behaviour:

- `png_dimensions(path)` reads the first 24 bytes, rejects non-PNG with `UI.user_error!`, returns `[width, height]` from bytes 16–24 (`unpack("NN")`).
- `play_credentials` returns the contents of `ENV["PLAY_SERVICE_ACCOUNT_JSON_FILE"]` when set, else `ENV["PLAY_SERVICE_ACCOUNT_JSON"]` when non-blank, else `fastlane/play-service-account.json` when it exists, else `UI.user_error!` naming both env vars.
- `validate_listing` parses `versionCode` (`/versionCode\s*=\s*(\d+)/`) and `versionName` (`/versionName\s*=\s*"([^"]+)"/`) from `app/build.gradle.kts`, then fails unless:
  - `changelogs/<versionCode>.txt` exists and is non-empty;
  - `images/icon.png` is 512×512;
  - `images/featureGraphic.png` is 1024×500;
  - `images/phoneScreenshots/*.png` has at least 2 files;
  - `title.txt` ≤ 30 chars, `short_description.txt` ≤ 80, `full_description.txt` ≤ 4000 (whitespace-trimmed length).
  Returns `{ code: <Integer>, name: <String> }`.

Lanes inside `platform :android do`:

| Lane | Required arguments | Behaviour |
| --- | --- | --- |
| `validate` | none | Calls `validate_listing`, then `UI.message` with name and code. |
| `upload` | `track:` default `"internal"`, `status:` default `"completed"` | Implemented in Task 3. Stub with `UI.user_error!("not implemented")` for now. |
| `metadata` | none | Implemented in Task 3. Stub for now. |
| `promote` | `from:`, `to:`, `status:` default `"completed"` | Implemented in Task 4. Stub for now. |

- [ ] **Step 5: Run the validate test to verify it fails on the bad icon**

```bash
tmp="$(mktemp -d)"; mkdir -p "$tmp/en-US/changelogs" "$tmp/en-US/images/phoneScreenshots"
cp fastlane/metadata/android/en-US/{title.txt,short_description.txt,full_description.txt} "$tmp/en-US/"
cp fastlane/metadata/android/en-US/changelogs/32.txt "$tmp/en-US/changelogs/"
magick -size 400x400 xc:black "$tmp/en-US/images/icon.png"
magick -size 1024x500 xc:black "$tmp/en-US/images/featureGraphic.png"
cp fastlane/metadata/android/en-US/images/phoneScreenshots/0{1,2}-*.png "$tmp/en-US/images/phoneScreenshots/"
PLAY_METADATA_DIR="$tmp" bundle exec fastlane android validate
```

Expected: `icon.png is 400x400, expected 512x512`.

- [ ] **Step 6: Verify the real metadata passes**

```bash
bundle exec fastlane android validate
```

Expected: exit 0 and a message containing `5.1.0 (32)`.

- [ ] **Step 7: Verify the title-limit guard**

```bash
tmp="$(mktemp -d)"; mkdir -p "$tmp/en-US/changelogs" "$tmp/en-US/images/phoneScreenshots"
cp fastlane/metadata/android/en-US/{short_description.txt,full_description.txt} "$tmp/en-US/"
cp fastlane/metadata/android/en-US/changelogs/32.txt "$tmp/en-US/changelogs/"
cp fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png} "$tmp/en-US/images/"
cp fastlane/metadata/android/en-US/images/phoneScreenshots/0{1,2}-*.png "$tmp/en-US/images/phoneScreenshots/"
printf 'x%.0s' {1..31} > "$tmp/en-US/title.txt"
PLAY_METADATA_DIR="$tmp" bundle exec fastlane android validate
```

Expected: `title.txt is 31 chars, max 30`.

- [ ] **Step 8: Verify the changelog guard**

```bash
tmp="$(mktemp -d)"; mkdir -p "$tmp/en-US/changelogs" "$tmp/en-US/images/phoneScreenshots"
cp fastlane/metadata/android/en-US/{title.txt,short_description.txt,full_description.txt} "$tmp/en-US/"
cp fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png} "$tmp/en-US/images/"
cp fastlane/metadata/android/en-US/images/phoneScreenshots/0{1,2}-*.png "$tmp/en-US/images/phoneScreenshots/"
PLAY_METADATA_DIR="$tmp" bundle exec fastlane android validate
```

Expected: `missing changelog` naming `changelogs/32.txt`.

- [ ] **Step 9: Commit**

```bash
git add Gemfile Gemfile.lock fastlane/Appfile fastlane/Supplyfile fastlane/Fastfile
git commit -S -m "build(play): add fastlane scaffold and listing validation"
```

---

### Task 3: `upload` and `metadata` lanes

**Files:**
- Modify: `fastlane/Fastfile`

**Interfaces:**
- Consumes: `validate`, `play_credentials`, `BUNDLE_PATH`, `PLAY_TRACKS`, `PACKAGE_NAME`.
- Produces: `fastlane android upload track:<name> status:<status>`, `fastlane android metadata`.

- [ ] **Step 1: Write the failing test**

```bash
PLAY_SERVICE_ACCOUNT_JSON='{}' bundle exec fastlane android upload track:production
```

Run before implementing. Expected: `not implemented`.

- [ ] **Step 2: Implement `upload`**

Rules, in order:

1. `track = options[:track] || "internal"`, `status = options[:status] || "completed"`.
2. `UI.user_error!("production is only reachable through \`fastlane android promote\`")` when `track == "production"`.
3. `UI.user_error!("unknown track #{track}")` unless `PLAY_TRACKS.include?(track)`.
4. `UI.user_error!("AAB not found at #{BUNDLE_PATH}; run \`./gradlew bundleRelease\` first")` unless `File.file?(BUNDLE_PATH)`.
5. Call the `validate` lane.
6. `supply(package_name: PACKAGE_NAME, json_key: play_credentials, aab: BUNDLE_PATH, track: track, release_status: status, skip_upload_apk: true, skip_upload_metadata: true, skip_upload_images: true, skip_upload_screenshots: true)`.

- [ ] **Step 3: Implement `metadata`**

Call the `validate` lane, then `supply(package_name: PACKAGE_NAME, json_key: play_credentials, skip_upload_apk: true, skip_upload_aab: true)`. This lane uploads the listing, screenshots, icon and feature graphic together with release notes; it does not touch an AAB.

- [ ] **Step 4: Run the tests to verify they pass**

```bash
PLAY_SERVICE_ACCOUNT_JSON='{}' bundle exec fastlane android upload track:production
```

Expected: exit non-zero with `production is only reachable through`.

```bash
PLAY_SERVICE_ACCOUNT_JSON='{}' bundle exec fastlane android upload track:beta
```

Expected: `unknown track beta`.

```bash
PLAY_SERVICE_ACCOUNT_JSON='{}' bundle exec fastlane android upload track:internal
```

Expected: `AAB not found at .../app-release.aab` (no network call, no credentials error first).

```bash
PLAY_SERVICE_ACCOUNT_JSON='' bundle exec fastlane android metadata
```

Expected: `Play credentials missing: set PLAY_SERVICE_ACCOUNT_JSON_FILE or PLAY_SERVICE_ACCOUNT_JSON` after validation passes.

```bash
bundle exec fastlane lanes
```

Expected: `validate`, `upload`, `metadata` listed with descriptions.

- [ ] **Step 5: Commit**

```bash
git add fastlane/Fastfile
git commit -S -m "feat(play): add bundle upload and listing sync lanes"
```

---

### Task 4: Track promotion

**Files:**
- Create: `fastlane/lib/promote.rb`
- Modify: `fastlane/Fastfile`

**Interfaces:**
- Produces: `Promote.new(package_name:, credentials:, from_track:, to_track:, status: "completed")` with `#run`; `fastlane android promote from:<track> to:<track> status:<status>`.
- Consumes: `play_credentials`, `PACKAGE_NAME`.

- [ ] **Step 1: Write the failing test**

```bash
ruby -I fastlane/lib -e 'require "promote"; begin; Promote.new(package_name: "org.ghostrain", credentials: "{}", from_track: "internal", to_track: "internal"); puts "FAIL: no error"; rescue ArgumentError => e; puts "ok: #{e.message}"; end'
```

Expected before implementation: `LoadError: cannot load such file -- promote`.

- [ ] **Step 2: Implement `fastlane/lib/promote.rb`**

Class contract:

- `VALID_TRACKS = %w[internal closed open production].freeze`.
- `initialize(package_name:, credentials:, from_track:, to_track:, status: "completed")` raises `ArgumentError` when either track is not in `VALID_TRACKS`, when `from_track == to_track`, or when `credentials` is blank. All checks happen before any network call.
- `#run`:
  1. Build `Google::Apis::AndroidpublisherV3::AndroidPublisherService` and authorize with `Google::Auth::ServiceAccountCredentials.make_creds(json_key_io: StringIO.new(credentials), scope: "https://www.googleapis.com/auth/androidpublisher")`.
  2. `insert_edit(package_name)`, keeping `edit.id`.
  3. `get_track(package_name, edit.id, from_track)`; select the release with the highest `version_codes.map(&:to_i).max`; raise `UI.user_error!("track #{from_track} has no releases to promote")` when none.
  4. Clone that release, keep `name`, `version_codes`, `release_notes`, set `status` to the requested status.
  5. `update_track(package_name, edit.id, to_track, Track.new(track: to_track, releases: [release]))`.
  6. `commit_edit(package_name, edit.id)`.
  7. Rescue any exception: best-effort `delete_edit(package_name, edit.id)` when an edit exists, then re-raise with the track names and version codes in the message.

Requires `json`, `stringio`, `google/apis/androidpublisher_v3`.

- [ ] **Step 3: Implement the `promote` lane**

`from_track = options[:from]`, `to_track = options[:to]`. Fail with `UI.user_error!("pass from: and to: track names")` when either is nil or empty. Then call `Promote.new(package_name: PACKAGE_NAME, credentials: play_credentials, from_track: from_track, to_track: to_track, status: options[:status] || "completed").run`.

- [ ] **Step 4: Run the tests to verify they pass**

```bash
ruby -I fastlane/lib -e 'require "promote"; begin; Promote.new(package_name: "org.ghostrain", credentials: "{}", from_track: "internal", to_track: "internal"); puts "FAIL: no error"; rescue ArgumentError => e; puts "ok: #{e.message}"; end'
```

Expected: `ok: from and to tracks must differ`.

```bash
ruby -I fastlane/lib -e 'require "promote"; begin; Promote.new(package_name: "org.ghostrain", credentials: "{}", from_track: "internal", to_track: "beta"); rescue ArgumentError => e; puts "ok: #{e.message}"; end'
```

Expected: `ok: unknown track beta`.

```bash
bundle exec fastlane android promote
```

Expected: `pass from: and to: track names`.

```bash
bundle exec fastlane android promote from:internal to:closed
```

Expected: `Play credentials missing:` (no Play call).

- [ ] **Step 5: Commit**

```bash
git add fastlane/lib/promote.rb fastlane/Fastfile
git commit -S -m "feat(play): add release promotion between Play tracks"
```

---

### Task 5: Publish workflow

**Files:**
- Create: `.github/workflows/play-publish.yml`

**Interfaces:**
- Consumes: `fastlane android validate|upload|promote`, `bundleRelease`, secrets from Global Constraints.
- Produces: manual workflow `Play publish` with inputs `mode`, `track`, `from_track`, `to_track`, `status`.

- [ ] **Step 1: Write the workflow**

```yaml
name: Play publish

on:
  workflow_dispatch:
    inputs:
      mode:
        description: "upload a new bundle or promote an existing release"
        required: true
        default: upload
        type: choice
        options: [upload, promote]
      track:
        description: "target track for mode=upload"
        required: true
        default: internal
        type: choice
        options: [internal, closed, open, production]
      from_track:
        description: "source track for mode=promote"
        required: true
        default: internal
        type: choice
        options: [internal, closed, open, production]
      to_track:
        description: "target track for mode=promote"
        required: true
        default: closed
        type: choice
        options: [internal, closed, open, production]
      status:
        description: "release status"
        required: true
        default: completed
        type: choice
        options: [completed, draft]

permissions:
  contents: read

concurrency:
  group: play-publish
  cancel-in-progress: false

jobs:
  publish:
    runs-on: ubuntu-latest
    env:
      PLAY_SERVICE_ACCOUNT_JSON_FILE: ${{ runner.temp }}/play-service-account.json

    steps:
      - uses: actions/checkout@v7

      - uses: actions/setup-java@v6
        with:
          distribution: zulu
          java-version: 21

      - name: Set up Android SDK
        uses: android-actions/setup-android@v4
        with:
          accept-android-sdk-licenses: true
          packages: >-
            platform-tools
            platforms;android-37.1
            build-tools;37.0.0

      - uses: ruby/setup-ruby@v1
        with:
          ruby-version: "3.4"
          bundler-cache: true

      - name: Verify publishing secrets
        env:
          KEYSTORE_B64: ${{ secrets.KEYSTORE_B64 }}
          KEYSTORE_STORE_PASSWORD: ${{ secrets.KEYSTORE_STORE_PASSWORD }}
          KEYSTORE_KEY_ALIAS: ${{ secrets.KEYSTORE_KEY_ALIAS }}
          KEYSTORE_KEY_PASSWORD: ${{ secrets.KEYSTORE_KEY_PASSWORD }}
          PLAY_JSON: ${{ secrets.PLAY_SERVICE_ACCOUNT_JSON }}
        run: |
          for name in KEYSTORE_B64 KEYSTORE_STORE_PASSWORD KEYSTORE_KEY_ALIAS KEYSTORE_KEY_PASSWORD PLAY_JSON; do
            if [ -z "${!name}" ]; then
              echo "missing required secret: $name"
              exit 1
            fi
          done

      - name: Write signing config
        env:
          KEYSTORE_B64: ${{ secrets.KEYSTORE_B64 }}
          SP: ${{ secrets.KEYSTORE_STORE_PASSWORD }}
          KA: ${{ secrets.KEYSTORE_KEY_ALIAS }}
          KP: ${{ secrets.KEYSTORE_KEY_PASSWORD }}
        run: |
          printf '%s' "$KEYSTORE_B64" | base64 -d --ignore-garbage > "$RUNNER_TEMP/ghost-rain.jks"
          cat > local.properties <<EOF
          RELEASE_STORE_FILE=$RUNNER_TEMP/ghost-rain.jks
          RELEASE_STORE_PASSWORD=$SP
          RELEASE_KEY_ALIAS=$KA
          RELEASE_KEY_PASSWORD=$KP
          EOF

      - name: Write Play service account
        env:
          PLAY_JSON: ${{ secrets.PLAY_SERVICE_ACCOUNT_JSON }}
        run: |
          umask 077
          printf '%s' "$PLAY_JSON" > "$PLAY_SERVICE_ACCOUNT_JSON_FILE"
          test -s "$PLAY_SERVICE_ACCOUNT_JSON_FILE"

      - name: Validate listing
        run: bundle exec fastlane android validate

      - name: Build release bundle
        if: inputs.mode == 'upload'
        run: bash ./gradlew bundleRelease

      - name: Verify bundle and signature
        if: inputs.mode == 'upload'
        env:
          KA: ${{ secrets.KEYSTORE_KEY_ALIAS }}
          SP: ${{ secrets.KEYSTORE_STORE_PASSWORD }}
        run: |
          AAB=app/build/outputs/bundle/release/app-release.aab
          test -f "$AAB"
          expected=$(keytool -exportcert -keystore "$RUNNER_TEMP/ghost-rain.jks" \
            -alias "$KA" -storepass "$SP" | openssl dgst -sha256 -r | awk '{print tolower($1)}')
          actual=$(keytool -printcert -jarfile "$AAB" | awk -F': ' '/SHA256:/ {print tolower($NF); exit}')
          echo "expected=$expected"
          echo "actual=$actual"
          [ -n "$expected" ] && [ "$expected" = "$actual" ] \
            || { echo "AAB certificate does not match the release keystore"; exit 1; }

      - name: Upload bundle
        if: inputs.mode == 'upload'
        run: bundle exec fastlane android upload track:"${{ inputs.track }}" status:"${{ inputs.status }}"

      - name: Promote release
        if: inputs.mode == 'promote'
        run: bundle exec fastlane android promote from:"${{ inputs.from_track }}" to:"${{ inputs.to_track }}" status:"${{ inputs.status }}"
```

`keytool -printcert -jarfile` prints `SHA256: <HEX>` with lowercase hex; if the format differs, adjust the awk pattern to the actual line, not the comparison.

- [ ] **Step 2: Validate the YAML**

```bash
yamllint -d '{extends: default, rules: {line-length: disable, truthy: disable}}' \
  .github/workflows/play-publish.yml
```

Expected: no output, exit 0.

- [ ] **Step 3: Check the workflow references real lanes**

```bash
grep -o 'fastlane android [a-z]*' .github/workflows/play-publish.yml | sort -u
bundle exec fastlane lanes | grep -E 'validate|upload|promote'
```

Expected: workflow names `validate`, `upload`, `promote`; all three appear in the lane list. `metadata` is intentionally absent from the workflow and is run locally.

- [ ] **Step 4: Commit**

```bash
git add .github/workflows/play-publish.yml
git commit -S -m "ci(play): add manual bundle upload and promotion workflow"
```

---

### Task 6: Publishing documentation

**Files:**
- Create: `docs/play-publishing.md`
- Modify: `README.md` (short "Publishing" pointer to the doc)

**Interfaces:**
- Consumes: lane names, secret names, and commands defined in Tasks 2–5.

- [ ] **Step 1: Write `docs/play-publishing.md`**

Sections, with these exact facts:

1. **One-time Play Console setup** — create the app with package `org.ghostrain`; complete content rating, data safety, target audience, ads, news and COVID declarations; enable Play App Signing with the existing release keystore as the upload key; upload the first AAB by hand to `internal` (build it with `./gradlew bundleRelease` and real `RELEASE_STORE_*` credentials). State that the Play API cannot create the app or perform the first upload.
2. **Service account** — Google Cloud project, enable Android Publisher API, create service account, download JSON key, grant *Release manager* in Play Console → Users and permissions.
3. **Secrets** — `PLAY_SERVICE_ACCOUNT_JSON` (raw JSON key), `KEYSTORE_B64` (base64 of the upload keystore), `KEYSTORE_STORE_PASSWORD`, `KEYSTORE_KEY_ALIAS`, `KEYSTORE_KEY_PASSWORD`.
4. **Local setup** — `pkg install ruby` on Termux is optional and heavy; `bundle install`; export `PLAY_SERVICE_ACCOUNT_JSON` or place `fastlane/play-service-account.json`; `bundle exec fastlane android validate` works offline.
5. **Release procedure** — bump `versionCode`/`versionName`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, run `build.yml` for the GitHub APK, run `Play publish` with `mode=upload` and `track=internal`, verify on a device, then run `mode=promote`.
6. **New-account gate** — a personal developer account cannot reach production until a closed test runs with Google's required testers for the required days (policy observed 2026-12-03); internal-first matches it.
7. **Troubleshooting** — version code already used (bump it); upload key mismatch (enroll the key, re-upload the first AAB); 401/403 (grant *Release manager*); missing changelog or wrong icon size (the `validate` lane output names the file).
8. **Graphics** — the two `magick` commands from Task 1 and a note that the committed files are placeholders.

- [ ] **Step 2: Add the README pointer**

Add one sentence after the Build section: publishing to Play is documented in `docs/play-publishing.md`.

- [ ] **Step 3: Verify references resolve**

```bash
grep -o 'docs/play-publishing.md' README.md
for lane in validate upload metadata promote; do grep -q "lane :$lane" fastlane/Fastfile; done && echo "lanes ok"
grep -q 'PLAY_SERVICE_ACCOUNT_JSON' docs/play-publishing.md && echo "secret documented"
```

Expected: the README path, `lanes ok`, `secret documented`.

- [ ] **Step 4: Commit**

```bash
git add docs/play-publishing.md README.md
git commit -S -m "docs(play): document console setup and release procedure"
```

---

### Task 7: Final verification

**Files:** none.

- [ ] **Step 1: Run the offline gate**

```bash
bundle exec fastlane android validate
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

Expected: validate passes for `5.1.0 (32)`, unit tests pass, debug APK builds.

- [ ] **Step 2: Confirm the production guard and promotion guards**

```bash
PLAY_SERVICE_ACCOUNT_JSON='{}' bundle exec fastlane android upload track:production || true
bundle exec fastlane android promote from:internal to:internal || true
```

Expected: `production is only reachable through` and `from and to tracks must differ`.

- [ ] **Step 3: Confirm build config is untouched**

```bash
git diff --stat v5.1.0 -- app/build.gradle.kts .github/workflows/build.yml
```

Expected: empty output.

- [ ] **Step 4: Confirm every commit is signed**

```bash
git log --format='%h %G?' v5.1.0..HEAD
```

Expected: every line ends in `G`.

- [ ] **Step 5: Report**

Report the offline gate result and state that the first real check is the manual first upload plus one `mode=upload` run to `internal`. Do not claim Play publishing works until that run succeeds.
