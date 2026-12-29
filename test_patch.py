import pathlib
import subprocess
import sys
import tempfile
import unittest


PATCH = pathlib.Path(__file__).resolve().parents[1] / "patch.py"


class IntegrationPatchTest(unittest.TestCase):
    def test_manifest_activity_and_shortcut_decoder(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            manifest = root / "app/src/main/AndroidManifest.xml"
            shortcut = root / "app/src/main/java/com/winlator/container/Shortcut.java"
            manifest.parent.mkdir(parents=True)
            shortcut.parent.mkdir(parents=True)
            manifest.write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                'package="com.winlator"><application>'
                '<activity android:name="com.winlator.MainActivity" android:exported="true">'
                '<intent-filter><action android:name="android.intent.action.MAIN"/>'
                '<category android:name="android.intent.category.LAUNCHER"/>'
                '</intent-filter></activity>'
                '<activity android:name="com.winlator.XServerDisplayActivity" android:exported="false"/>'
                '</application></manifest>', encoding="utf-8")
            shortcut.write_text(
                'String path = !execArgs.isEmpty() ? StringUtils.unescapeDOSPath('
                'execArgs.substring(execArgs.lastIndexOf("wine ") + 4)) : "";',
                encoding="utf-8")
            subprocess.run([sys.executable, str(PATCH), str(root)], check=True)
            result_manifest = manifest.read_text(encoding="utf-8")
            result_shortcut = shortcut.read_text(encoding="utf-8")
            activity = root / "app/src/main/java/com/raftlauncher/RaftActivity.java"
            icon = root / "app/src/main/res/drawable/raft_icon.xml"
            self.assertIn("com.raftlauncher.RaftActivity", result_manifest)
            self.assertIn("com.winlator.MainActivity", result_manifest)
            self.assertIn(r'.replace("\\\\", "\\")', result_shortcut)
            self.assertTrue(activity.is_file())
            self.assertTrue(icon.is_file())


if __name__ == "__main__":
    unittest.main()
