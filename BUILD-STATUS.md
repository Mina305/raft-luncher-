# RaftLauncher v3 — verification status

## Completed in this package

- Integrated launcher source targets the pinned Winlator `d8a1a25084afa1530e76cf2739b8aa730624b7f3` source revision.
- CI workflow checks the exact upstream commit before patching.
- Launcher refuses to start on non-ARM64 Android devices, including manual-path mode.
- SAF selection requires a durable read permission before the folder is saved.
- Container creation, shortcut creation, and XServer launch use the upstream API contracts checked by the workflow.
- Python source tests: 8 passed.
- Icon XML parse: passed.
- Python bytecode compilation: passed.
- ZIP integrity: verified after packaging.

## Not completed / cannot be truthfully marked complete here

- Full Gradle/Android NDK build: not run in this environment because Android SDK/NDK are not installed and GitHub cannot be resolved from this container.
- APK installation and first-run RootFS setup: requires a real Android device.
- Raft game startup, graphics, controls, stability, and FPS: requires testing with the user's legally obtained game files on the target device.

The GitHub Actions workflow is included and will perform the full APK build after this repository content is committed to the repository root and the workflow is run. A successful build still does not prove gameplay compatibility.
