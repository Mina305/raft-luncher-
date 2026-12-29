from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "engine/RaftActivity.java").read_text(encoding="utf-8")


class ActivitySourceContractTest(unittest.TestCase):
    def test_uses_android_storage_access_framework(self):
        self.assertIn("Intent.ACTION_OPEN_DOCUMENT_TREE", SOURCE)
        self.assertIn("takePersistableUriPermission", SOURCE)
        self.assertIn("getPersistedUriPermissions", SOURCE)

    def test_checks_game_and_arm64_requirements(self):
        self.assertIn('lower.equals("raft.exe")', SOURCE)
        self.assertIn('lower.equals("unityplayer.dll")', SOURCE)
        self.assertIn('lower.equals("raft_data")', SOURCE)
        self.assertIn('Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a")', SOURCE)
        self.assertIn("0x8664", SOURCE)

    def test_container_and_launch_contract(self):
        self.assertIn('new JSONObject().put("name", "Raft")', SOURCE)
        self.assertIn('"Raft".equalsIgnoreCase(existing.getName())', SOURCE)
        self.assertIn('"container_id", id', SOURCE)
        self.assertIn('"shortcut_path", shortcut.getAbsolutePath()', SOURCE)
        self.assertIn('"com.winlator.XServerDisplayActivity"', SOURCE)

    def test_copy_is_bounded_and_checks_storage(self):
        self.assertIn("depth > MAX_SCAN_DEPTH", SOURCE)
        self.assertIn("drive.getUsableSpace()", SOURCE)
        self.assertIn("copyDocument(document, out)", SOURCE)

    def test_manual_windows_path_does_not_require_folder_picker(self):
        self.assertIn("folder() == null && manual.isEmpty()", SOURCE)
        self.assertIn("[A-Za-z]:\\\\", SOURCE)

    def test_arm64_is_required_even_for_manual_path(self):
        start = SOURCE.split("private void start()", 1)[1].split("private void prepare(", 1)[0]
        self.assertIn("if (!supportsArm64())", start)
        self.assertIn("private boolean supportsArm64()", SOURCE)

    def test_persisted_permission_requires_read_access(self):
        self.assertIn("int readFlags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION", SOURCE)
        self.assertIn("if (readFlags == 0)", SOURCE)


if __name__ == "__main__":
    unittest.main()
