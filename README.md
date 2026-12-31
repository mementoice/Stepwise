# Stepwise

An Android app that breaks tasks into steps, with optional AI help from your own provider.

## Builds and updates

GitHub Actions builds the R8-shrunk release APK, signed with a private release key from Actions
secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`). Only version tags publish a
GitHub Release (see below). **Settings > Check for updates** checks the latest release, downloads the APK, opens Android's
installer and deletes the file on the next start (`AppUpdater.kt`). Without the secrets, as on
pull requests, the build falls back to the debug key and nothing is published.

### Versions and releases

Work goes on the `dev` branch. Pushes to `dev` and `main` build an APK (an Actions artifact) but
publish nothing. A release happens only when a version tag such as `v1.2.3` is pushed: CI builds
the signed APK, uses the tag as the app's `versionName` (Settings shows "Version 1.2.3"), and
publishes a GitHub Release named `1.2.3` with the APK attached as `<app>-1.2.3-<versionCode>.apk`.
The `versionCode` is still the Actions run number, so it always rises and updates install over
older builds; the in-app updater compares by it. Builds not made from a tag show
"Development build".

Versions follow semantic versioning, starting at `v1.0.0`: bump the patch (`1.0.1`) for fixes
and small tweaks, the minor (`1.1.0`) for new features, and the major (`2.0.0`) only for a big
redesign. To release: merge `dev` into `main`, then tag `main` with the next version and push
the tag.

The first version tag also publishes a one-off `build-<versionCode>` release, because builds
from before version tags only look for `build-<number>` releases. Older `build-*` releases are
removed once version releases exist.
