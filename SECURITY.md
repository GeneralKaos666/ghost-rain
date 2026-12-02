# Security Policy

## Supported versions

Only the latest release receives security fixes. The app ships through GitHub
Releases and Google Play; older versions are not patched.

## Reporting a vulnerability

Do **not** open a public issue for a security problem.

Preferred: use GitHub's private reporting flow — go to the repository's
**Security** tab, then **Report a vulnerability**.

Fallback: email xkiller1177@gmail.com with:

- affected version (`Settings > About` or the release tag),
- Android version and device,
- steps to reproduce,
- impact and any proof of concept.

You can expect an acknowledgement within a few days and a fix or a documented
decision once the report is triaged. Please give a reasonable window before any
public disclosure.

## Scope

Ghost Rain runs with no internet permission and no analytics. Reports that are
in scope include:

- the wallpaper engines (`MatrixWallpaperService`, `XmbWallpaperService`) and
  the shared renderer,
- the preference store and its legacy `SharedPreferences` migration,
- backup/export and named-layout JSON parsing,
- the XMB WebView bridge and its local-only page.

Reports about the Android platform itself belong to the Android security team.
