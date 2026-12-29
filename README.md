# RaftLauncher — Winlator Engine Build

RaftLauncher is a small Android launcher integrated into the real Winlator application. It does not include Raft game files. Use a legally obtained PC installation and select its folder inside the app.

## Upload this project to GitHub (important)

Extract this ZIP and upload **the contents of the extracted folder** to the top level of your `Raft-luncher` repository. Do not upload the ZIP as one file, and do not leave the files inside an extra `raft4/` folder.

The repository root must contain at least:

- `.github/workflows/build-engine.yml`
- `engine/RaftActivity.java`
- `engine/patch.py`
- `engine/raft_icon.xml`
- `README.md`

The workflow must appear under the repository's **Actions** tab after the files are committed.

## Build the APK

1. Open the repository on GitHub and confirm the files above are in the repository root.
2. Open **Actions**.
3. Select **Build RaftLauncher Engine APK** and choose **Run workflow**, or push a commit / open a pull request targeting `main` or `master`.
4. Wait for the workflow to finish. A successful build creates an artifact named `RaftLauncher-engine-apk`.
5. Download the APK artifact from that workflow run and install it on an ARM64 Android device.
6. On first launch, open Winlator settings and wait for its RootFS/system files to finish installing.
7. Return to RaftLauncher, select the folder containing `Raft.exe`, `UnityPlayer.dll`, and `Raft_Data`, and run the checks.

## Launcher behavior

- The game folder picker uses Android's Storage Access Framework and persists read permission.
- The launcher searches nested folders for `Raft.exe`, `UnityPlayer.dll`, and `Raft_Data`.
- It checks the Windows executable's PE header for x64 and checks the phone for ARM64 support.
- It supports either copying the selected game folder into the container's `C:\Raft` folder or entering a manual Windows executable path.
- Before copying, it estimates required space, checks available storage, verifies copied file sizes, and limits recursive traversal depth.
- The launcher can copy a diagnostic log to the clipboard.
- Persisted folder access is accepted only when Android grants durable read permission.

## What the workflow verifies

- It checks the pinned Winlator APIs used for container creation, container paths, RootFS validation, shortcut parsing, and session launch.
- It applies the launcher integration to the upstream Winlator source.
- It builds the actual Winlator Android app with the RaftLauncher activity, rather than building a separate placeholder APK.
- It checks the generated APK label, launcher activity, Winlator session activity, and ARM64 native libraries.

A successful CI build proves that the APK was assembled and passed these package checks. It does **not** prove that Raft starts or runs smoothly on a specific phone. Installation, RootFS initialization, Windows test-app launch, and Raft gameplay still need device testing.

## Current design notes

- The launcher reuses a container named `Raft`; if none exists, it creates one through Winlator's `ContainerManager`.
- It copies the selected game folder into the container's `C:\\Raft` directory. Large game installations require enough free storage.
- The launcher creates a Winlator `.desktop` shortcut and starts the upstream `XServerDisplayActivity` using its documented intent extras.
- The game itself is not bundled in this repository or APK.

## Upstream and licenses

The build fetches the Winlator source at revision `d8a1a25`. Winlator is distributed under LGPL-2.1; bundled third-party components retain their respective licenses. The workflow also uploads the upstream license with the build reports. See `SOURCES.md`.
