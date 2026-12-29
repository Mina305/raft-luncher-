# RaftLauncher v3 — review report

## Upstream API contract

The integration targets Winlator app source commit `d8a1a25084afa1530e76cf2739b8aa730624b7f3`. The exact upstream source paths were checked for `ContainerManager`, `Container`, `Shortcut`, `RootFS`, `XServerDisplayActivity`, and the Android manifest.

Verified contracts include:

- `ContainerManager(Context)`, `getContainers()`, and `createContainerAsync(JSONObject, Callback<Container>)`.
- `Container.getName()`, `getRootDir()`, `getUserDir()`, and public container ID.
- `RootFS.find(context)` and `isValid()`.
- `XServerDisplayActivity` intent extras `container_id` and `shortcut_path`.
- `Shortcut` parses the `Exec` entry using `StringUtils.unescapeDOSPath`; the patch replaces only this exact expression with a decoder for the two escapes emitted by the launcher.
- Winlator's pinned Gradle configuration uses compile SDK 35, NDK `24.0.8215888`, and CMake `3.22.1`; these are installed by CI.

## Changes in v3

- Enforced ARM64 support even when the user enters a manual Windows executable path.
- Replaced status-text parsing as the gate for normal startup with a direct game-root validation.
- Explicitly require Android's persisted read permission before accepting a selected folder.
- Pinned the complete upstream commit hash and verify the checked-out hash in CI.
- Added source-contract tests for ARM64 enforcement and persisted SAF read permission.
- Removed generated Python cache files from the release archive.

## Local checks

- `python3 -m py_compile engine/patch.py engine/tests/*.py` — passed.
- `python3 -m unittest discover -s engine/tests -v` — 8 tests passed.
- `engine/raft_icon.xml` XML parse — passed.
- ZIP integrity — passed.

## Remaining external verification

- Full Gradle/NDK build in GitHub Actions.
- APK installation on Android and first-run RootFS initialization.
- Container creation and shortcut execution on device.
- Raft startup and gameplay performance on the target phone.

No APK build or successful Raft gameplay is claimed until those external tests actually pass.
