# ShioriX

A manga, novel and anime reader for Windows, based on [Moku](https://github.com/moku-project/Moku) 0.16.0.
It uses the [Tsunagu](https://github.com/moku-project/Tsunagu) 0.9.0 backend, bundled into the installer.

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

## License

Apache 2.0, see `LICENSE`. Changes from Moku are listed in `CHANGES.md`.
