# Engine components and origin

The CI workflow fetches the Winlator Android source from:
https://github.com/brunodev85/winlator-app

Pinned source revision: `d8a1a25084afa1530e76cf2739b8aa730624b7f3` (full commit hash; verified against the upstream raw source paths).

Winlator is licensed under LGPL-2.1. Third-party components retain their own licenses, including Wine, Box86/Box64, Mesa (Turnip/Zink/VirGL), DXVK, VKD3D, CNC DDraw, and GLIBC patches. The build workflow preserves and uploads the upstream Winlator license with its build reports.

The Raft game files are not part of this repository and must be supplied separately by the user.
