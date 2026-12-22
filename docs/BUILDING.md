# Building and releasing ShioriX

## Publishing a release

1. Add the version's section to [CHANGELOG.md](../CHANGELOG.md) and push it. It becomes the release notes.
2. Open **Actions > Release > Run workflow** and enter a version higher than the last one.
3. The workflow builds both apps and publishes `vX.Y.Z` with the Windows installer and `ShioriX.apk`.

Installed apps only offer releases tagged this way. Test builds are never offered as updates.

### Signing key (needed once)

Add two repository secrets under **Settings > Secrets and variables > Actions**: `KEYSTORE_BASE64` and
`KEYSTORE_PASSWORD` (key alias `shiorix`). Keep the keystore safe and never commit it. Android only installs an
update signed with the same key.

## Test builds

Run **Build Windows installer** or **Build Android APK** in **Actions** and download the file from the run page.

## Windows on your own PC

Install Rust, Node.js 24, pnpm and the [Tauri prerequisites](https://tauri.app/start/prerequisites/).
From the Tsunagu 0.9.0 release, put these files in place:

- `tsunagu-windows-amd64.exe` as `src-tauri/resources/tsunagu.exe`
- `sandbox.jar` as `src-tauri/resources/sandbox/sandbox.jar`
- the contents of `runtime-windows-amd64.zip` inside `src-tauri/resources/sandbox/`

Then run `pnpm install` and `pnpm tauri build`.

## Android

The phone app is in `android-app/`.
