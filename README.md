# Stepwise

An Android app that breaks tasks into steps, with optional AI help from your own provider.

## Builds and updates

GitHub Actions builds the R8-shrunk release APK, signed with a private release key from Actions
secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`). Only a new version on `main`
publishes a GitHub Release (see below). **Settings > Check for updates** checks the latest release, downloads the APK, opens Android's
installer and deletes the file on the next start (`AppUpdater.kt`). Without the secrets, as on
pull requests, the build falls back to the debug key and nothing is published.

### Versions and releases

Work goes on the `dev` branch, and branch pushes build an APK (an Actions artifact) without
publishing anything. The version lives in the `VERSION` file. When `main` holds a version that has
no release yet, its build becomes that release: CI creates the `v1.2.3` tag, uses it as the app's
`versionName` (Settings shows "Version 1.2.3"), and publishes a GitHub Release named `1.2.3` with
the APK attached as `<app>-1.2.3-<versionCode>.apk`. Pushing a `v1.2.3` tag by hand also releases.
The `versionCode` is still the Actions run number, so it always rises and updates install over
older builds; the in-app updater compares by it. Builds not made from a tag show
"Development build".

Versions follow semantic versioning, starting at `v1.0.0`: bump the patch (`1.0.1`) for fixes
and small tweaks, the minor (`1.1.0`) for new features, and the major (`2.0.0`) only for a big
redesign. To release: raise `VERSION` on `dev`, then merge `dev` into `main`.

The first version tag also publishes a one-off `build-<versionCode>` release, because builds
from before version tags only look for `build-<number>` releases. Older `build-*` releases are
removed once version releases exist.
