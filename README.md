# ShioriX

A manga, novel and anime reader for Windows.
The installer bundles the Tsunagu 0.9.0 backend.

## Publish an update

The apps look for new versions only in this repository's **Releases**.

1. Add the two signing secrets (see Android below). This is needed once.
2. Open **Actions**, choose **Release**, then **Run workflow**, and enter a version higher than the last one (start with `1.2.2`).
3. It builds both apps and publishes `vX.Y.Z` with the Windows installer and `ShioriX.apk`.

Installed apps then offer the update on the next launch (Android checks at most twice a day; **Settings > About** checks on demand).
Test builds from the other two workflows are never offered as updates.
The first version with this updater has to be installed by hand.

## Build the installer on GitHub (nothing to install)

1. Create a new repository on GitHub and upload everything in this folder, including `.github`.
2. Open **Actions**, choose **Build Windows installer**, then **Run workflow**.
3. When it finishes, download `ShioriX-windows-installer` from the run page and run the setup `.exe`.

The installer is not code-signed, so Windows may show an "unknown publisher" warning.

## Build on your own PC

Install Rust, Node.js 24, pnpm and the [Tauri prerequisites](https://tauri.app/start/prerequisites/).
From the Tsunagu 0.9.0 release, put these files in place:

- `tsunagu-windows-amd64.exe` as `src-tauri/resources/tsunagu.exe`
- `sandbox.jar` as `src-tauri/resources/sandbox/sandbox.jar`
- the contents of `runtime-windows-amd64.zip` inside `src-tauri/resources/sandbox/`

Then run `pnpm install` and `pnpm tauri build`.

## Android

The phone app is in `android-app/`. Run **Build Android APK** in **Actions**, then download `ShioriX-android-apk`.

To get builds that can update each other, add two repository secrets under **Settings > Secrets and variables > Actions**:
`KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` (key alias `shiorix`). Keep the keystore safe and never commit it.

To sync: on the PC open **Settings > Sync** and show the pairing code, then on the phone open **Settings > Sync** and scan it.
Both devices must be on the same network.

## License

Apache 2.0, see `LICENSE` and `NOTICE`.
