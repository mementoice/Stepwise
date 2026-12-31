# Stepwise

An Android app that breaks tasks into steps, with optional AI help from your own provider.

## Builds and updates

GitHub Actions builds the R8-shrunk release APK. Builds of `main` are signed with a private
release key from Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`) and
published as a GitHub Release tagged `build-<run number>`, which is also the `versionCode`.
**Settings > Check for updates** checks the latest release, downloads the APK, opens Android's
installer and deletes the file on the next start (`AppUpdater.kt`). Without the secrets, as on
pull requests, the build falls back to the debug key and nothing is published.
