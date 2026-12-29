import pathlib, shutil, sys, xml.etree.ElementTree as ET

root = pathlib.Path(sys.argv[1])
here = pathlib.Path(__file__).parent
A = "{http://schemas.android.com/apk/res/android}"
ET.register_namespace("android", A[1:-1])
ET.register_namespace("tools", "http://schemas.android.com/tools")
manifest = root / "app/src/main/AndroidManifest.xml"
tree = ET.parse(manifest)
app = tree.getroot().find("application")

engine = None
for node in list(app):
    for f in node.findall("intent-filter"):
        if any(c.get(A + "name") == "android.intent.category.LAUNCHER" for c in f.findall("category")):
            engine = node.get(A + "targetActivity") or node.get(A + "name")
            node.remove(f)
if not engine:
    sys.exit("launcher activity not found in Winlator manifest")
if engine.startswith("."):
    engine = (tree.getroot().get("package") or "com.winlator") + engine

mine = ET.SubElement(app, "activity", {A + "name": "com.raftlauncher.RaftActivity",
    A + "exported": "true", A + "theme": "@android:style/Theme.Material.NoActionBar"})
f = ET.SubElement(mine, "intent-filter")
ET.SubElement(f, "action", {A + "name": "android.intent.action.MAIN"})
ET.SubElement(f, "category", {A + "name": "android.intent.category.LAUNCHER"})
app.set(A + "label", "Raft Android Launcher")
app.set(A + "icon", "@drawable/raft_icon")
app.set(A + "roundIcon", "@drawable/raft_icon")
mine.set(A + "label", "Raft Android Launcher")
res = root / "app/src/main/res/drawable"
res.mkdir(parents=True, exist_ok=True)
shutil.copy(here / "raft_icon.xml", res / "raft_icon.xml")
tree.write(manifest, encoding="utf-8", xml_declaration=True)

# Winlator's current unescapeDOSPath implementation removes ordinary path
# separators in some escaped Windows paths. Keep the shortcut parser local and
# decode only the two escapes used by this launcher (\\ and \ ).
shortcut_java = root / "app/src/main/java/com/winlator/container/Shortcut.java"
shortcut_text = shortcut_java.read_text(encoding="utf-8")
old_decoder = 'String path = !execArgs.isEmpty() ? StringUtils.unescapeDOSPath(execArgs.substring(execArgs.lastIndexOf("wine ") + 4)) : "";'
new_decoder = r'String path = !execArgs.isEmpty() ? execArgs.substring(execArgs.lastIndexOf("wine ") + 4).replace("\\\\", "\\").replace("\\ ", " ").trim() : "";'
if old_decoder not in shortcut_text:
    sys.exit("Winlator Shortcut path decoder changed; refusing unsafe patch")
shortcut_java.write_text(shortcut_text.replace(old_decoder, new_decoder), encoding="utf-8")

out = root / "app/src/main/java/com/raftlauncher"
out.mkdir(parents=True, exist_ok=True)
java = (here / "RaftActivity.java").read_text(encoding="utf-8")
(out / "RaftActivity.java").write_text(java.replace("__ENGINE_ACTIVITY__", engine), encoding="utf-8")
print("engine activity:", engine)
