package com.raftlauncher;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.View;
import android.widget.*;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.xenvironment.RootFS;
import org.json.JSONObject;
import java.io.*;
import java.util.*;

public class RaftActivity extends Activity {
    private static final String ENGINE = "__ENGINE_ACTIVITY__"; // filled by patch.py
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 48, 48, 48);
        TextView title = new TextView(this);
        title.setText("RAFT Android Launcher");
        title.setTextSize(28);
        title.setTextColor(0xFFFFAA3C);
        root.addView(title);
        button(root, "Select Game Folder", v ->
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1));
        button(root, "فحص ملفات اللعبة والجهاز", v -> check());
        button(root, "نسخ مرجع مجلد اللعبة", v -> copyPath());
        button(root, "إعدادات المحرك (Winlator)", v ->
            startActivity(new Intent().setClassName(getPackageName(), ENGINE)));
        TextView hint = new TextView(this);
        hint.setText("اتركه فارغاً لنسخ اللعبة داخل الحاوية (مستحسن)، أو اكتب مسار Windows يدوياً دون مسافات:");
        hint.setTextColor(0xFFBBBBBB);
        root.addView(hint);
        winPath = new EditText(this);
        winPath.setSingleLine(true);
        winPath.setTextColor(0xFFFFFFFF);
        winPath.setText(getSharedPreferences("raft", MODE_PRIVATE).getString("manualPath", ""));
        root.addView(winPath);
        button(root, "START GAME", v -> start());
        button(root, "نسخ سجل الأخطاء", v -> copyLog());
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(15);
        root.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0C121C);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
        if (folder() != null) check(); else status.setText("لم يتم اختيار مجلد");
    }

    private EditText winPath;
    private boolean busy;
    private String gameRootDocumentId;
    private static final long MIN_FREE_RESERVE = 128L * 1024L * 1024L;
    private static final int MAX_SCAN_DEPTH = 20;

    private void say(String text) { runOnUiThread(() -> status.setText(text)); }

    private void fail(String text, Throwable e) {
        android.util.Log.e("RaftLauncher", text, e);
        busy = false;
        say(text + (e == null ? "" : "\n" + e));
    }

    private void start() {
        if (busy) return;
        String manual = winPath.getText().toString().trim();
        if (folder() == null && manual.isEmpty()) { status.setText("اختر مجلد اللعبة أو أدخل مسار Windows للعبة."); return; }
        if (!supportsArm64()) {
            status.setText("هذا الإصدار يحتاج جهاز Android بمعمارية ARM64 لتشغيل محرك Winlator.");
            return;
        }
        if (folder() != null) {
            check();
            if (manual.isEmpty() && gameRootDocumentId == null) return;
        } else {
            gameRootDocumentId = null;
        }
        if (!manual.isEmpty() && !manual.matches("[A-Za-z]:\\\\[^ \"]+\\.[Ee][Xx][Ee]")) {
            status.setText("مسار Windows غير صالح"); return;
        }
        getSharedPreferences("raft", MODE_PRIVATE).edit().putString("manualPath", manual).apply();
        try {
            RootFS rootFS = RootFS.find(this);
            if (rootFS == null || !rootFS.isValid()) {
                status.setText("بيئة Winlator غير مثبتة بالكامل. افتح إعدادات المحرك وانتظر اكتمال تثبيت ملفات النظام، ثم ارجع."); return;
            }
        } catch (RuntimeException e) {
            fail("تعذر فحص ملفات نظام Winlator. افتح المحرك مرة ثم أعد المحاولة.", e);
            return;
        }
        if (gameRootDocumentId == null && manual.isEmpty()) {
            status.setText("لم يتم العثور على Raft.exe مع UnityPlayer.dll وRaft_Data في مجلد اللعبة أو أحد مجلداته الفرعية."); return;
        }
        busy = true;
        try {
            ContainerManager manager = new ContainerManager(this);
            for (Container existing : manager.getContainers()) {
                if ("Raft".equalsIgnoreCase(existing.getName())) {
                    prepare(existing, manual);
                    return;
                }
            }
            status.setText("جاري إنشاء حاوية Raft…");
            manager.createContainerAsync(new JSONObject().put("name", "Raft"), container -> {
                if (container == null) fail("تعذر إنشاء الحاوية", null);
                else prepare(container, manual);
            });
        } catch (Exception e) { fail("خطأ في الحاوية", e); }
    }

    private void prepare(Container container, String manual) {
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            try {
                File drive = new File(container.getRootDir(), ".wine/drive_c");
                if (!drive.isDirectory() && !drive.mkdirs())
                    throw new IOException("تعذر تجهيز قرص C داخل الحاوية: " + drive);
                if (!drive.canWrite()) throw new IOException("لا توجد صلاحية كتابة داخل قرص C للحاوية.");
                String exe = manual;
                if (exe.isEmpty()) {
                    Uri tree = folder();
                    String rootId = gameRootDocumentId;
                    File game = new File(drive, "Raft");
                    long bytesToCopy = walk(tree, rootId, game, false, 0);
                    long reserve = Math.max(MIN_FREE_RESERVE, bytesToCopy / 10L);
                    long required;
                    try { required = Math.addExact(bytesToCopy, reserve); }
                    catch (ArithmeticException overflow) { throw new IOException("حجم ملفات اللعبة أكبر من الحد المدعوم."); }
                    long available = drive.getUsableSpace();
                    if (available < required)
                        throw new IOException("المساحة غير كافية. النسخ يحتاج " + bytesToCopy / 1048576 +
                            " MB مع احتياطي " + reserve / 1048576 + " MB، والمتاح " + available / 1048576 + " MB.");
                    long copiedPlan = walk(tree, rootId, game, true, 0);
                    if (copiedPlan != bytesToCopy) android.util.Log.w("RaftLauncher", "Copy plan changed: " + bytesToCopy + " -> " + copiedPlan);
                    File copiedExe = new File(game, "Raft.exe");
                    if (!copiedExe.isFile()) throw new IOException("لم يتم العثور على Raft.exe بعد النسخ.");
                    exe = "C:\\Raft\\Raft.exe";
                }
                File desktop = new File(container.getUserDir(), "Desktop");
                if (!desktop.isDirectory() && !desktop.mkdirs()) throw new IOException("تعذر إنشاء Desktop");
                File shortcut = new File(desktop, "Raft.desktop");
                try (Writer w = new OutputStreamWriter(new FileOutputStream(shortcut), "UTF-8")) {
                    w.write("[Desktop Entry]\nType=Application\nName=Raft\nTerminal=false\nStartupNotify=false\nExec=wine "
                        + exe.replace("\\", "\\\\").replace(" ", "\\ ") + "\n");
                }
                runOnUiThread(() -> launch(container.id, shortcut));
            } catch (Exception e) { fail("فشل تجهيز اللعبة", e); }
        }).start();
    }

    /* Returns bytes still needed. Unknown SAF sizes are measured by streaming the document. */
    private long walk(Uri tree, String id, File target, boolean copy, int depth) throws IOException {
        if (depth > MAX_SCAN_DEPTH) throw new IOException("مجلد اللعبة متداخل بعمق أكبر من الحد المسموح.");
        if (copy && !target.isDirectory() && !target.mkdirs()) throw new IOException("mkdir " + target);
        long total = 0;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        try (android.database.Cursor c = getContentResolver().query(children, new String[]{
                Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE}, null, null, null)) {
            if (c == null) throw new IOException("تعذر سرد المجلد المحدد.");
            while (c.moveToNext()) {
                String name = c.getString(0);
                if (name == null || name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\"))
                    throw new IOException("اسم ملف غير آمن داخل مجلد اللعبة.");
                File out = new File(target, name);
                boolean isDir = Document.MIME_TYPE_DIR.equals(c.getString(2));
                if (isDir) {
                    total = safeAdd(total, walk(tree, c.getString(1), out, copy, depth + 1));
                }
                else {
                    Uri document = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(1));
                    long reported = c.isNull(3) ? -1L : c.getLong(3);
                    long size = reported >= 0 ? reported : measureDocument(document);
                    boolean complete = out.isFile() && out.length() == size;
                    if (!complete) {
                        total = safeAdd(total, size);
                        if (copy) {
                            File parent = out.getParentFile();
                            if (parent != null && !parent.isDirectory() && !parent.mkdirs())
                                throw new IOException("تعذر إنشاء مجلد: " + parent);
                            say("جاري النسخ: " + name);
                            long written = copyDocument(document, out);
                            if (written != size || out.length() != size)
                                throw new IOException("حجم الملف بعد النسخ غير مطابق: " + name + " (" + written + "/" + size + ")");
                        }
                    }
                }
            }
        } catch (SecurityException e) {
            throw new IOException("انتهت صلاحية الوصول إلى مجلد اللعبة. أعد اختيار المجلد.", e);
        }
        return total;
    }

    private long measureDocument(Uri document) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(document)) {
            if (in == null) throw new IOException("تعذر فتح ملف من مجلد اللعبة: " + document);
            byte[] buffer = new byte[1 << 16];
            long count = 0;
            for (int n; (n = in.read(buffer)) != -1; ) count = safeAdd(count, n);
            return count;
        }
    }

    private long copyDocument(Uri document, File out) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(document);
             OutputStream output = new FileOutputStream(out, false)) {
            if (in == null) throw new IOException("تعذر فتح ملف المصدر: " + document);
            byte[] buffer = new byte[1 << 16];
            long count = 0;
            for (int n; (n = in.read(buffer)) != -1; ) {
                output.write(buffer, 0, n);
                count = safeAdd(count, n);
            }
            output.flush();
            return count;
        }
    }

    private static long safeAdd(long a, long b) throws IOException {
        try { return Math.addExact(a, b); }
        catch (ArithmeticException e) { throw new IOException("حجم ملفات اللعبة يتجاوز الحد المدعوم.", e); }
    }

    private String findGameRoot(Uri tree, String documentId, int depth, Set<String> visited) throws IOException {
        if (depth > MAX_SCAN_DEPTH || !visited.add(documentId)) return null;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId);
        boolean hasExe = false, hasDll = false, hasData = false;
        ArrayList<String[]> directories = new ArrayList<>();
        try (android.database.Cursor c = getContentResolver().query(children, new String[]{
                Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            if (c == null) throw new IOException("تعذر قراءة محتويات مجلد اللعبة.");
            while (c.moveToNext()) {
                String name = c.getString(0);
                String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
                boolean dir = Document.MIME_TYPE_DIR.equals(c.getString(2));
                if (!dir && lower.equals("raft.exe")) hasExe = true;
                if (!dir && lower.equals("unityplayer.dll")) hasDll = true;
                if (dir && lower.equals("raft_data")) hasData = true;
                if (dir) directories.add(new String[]{c.getString(1), name});
            }
        } catch (SecurityException e) {
            throw new IOException("صلاحية قراءة مجلد اللعبة غير متاحة. أعد اختياره.", e);
        }
        if (hasExe && hasDll && hasData) return documentId;
        for (String[] child : directories) {
            String found = findGameRoot(tree, child[0], depth + 1, visited);
            if (found != null) return found;
        }
        return null;
    }

    private boolean hasPersistedReadPermission(Uri tree) {
        for (android.content.UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (permission.getUri().equals(tree) && permission.isReadPermission()) return true;
        }
        return false;
    }

    private void launch(int id, File shortcut) {
        busy = false;
        try {
            android.util.Log.i("RaftLauncher", "start container=" + id + " shortcut=" + shortcut);
            status.setText("أُرسل أمر التشغيل إلى المحرك");
            startActivity(new Intent()
                .setClassName(getPackageName(), "com.winlator.XServerDisplayActivity")
                .putExtra("container_id", id)
                .putExtra("shortcut_path", shortcut.getAbsolutePath()));
        } catch (RuntimeException e) { fail("فشل التشغيل", e); }
    }

    private void copyLog() {
        new Thread(() -> {
            StringBuilder log = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-t", "600"}).getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) log.append(line).append('\n');
            } catch (IOException e) { log.append(e); }
            runOnUiThread(() -> {
                getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("log", log));
                status.setText("نُسخ السجل. آخر جزء منه:\n"
                    + log.substring(Math.max(0, log.length() - 3000)));
            });
        }).start();
    }

    private void button(LinearLayout root, String text, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(action);
        root.addView(b);
    }

    private Uri folder() {
        String s = getSharedPreferences("raft", MODE_PRIVATE).getString("folder", null);
        return s == null ? null : Uri.parse(s);
    }

    private String realPath() {
        // SAF document IDs are not guaranteed to map to a directly accessible filesystem path.
        return folder() == null ? "" : folder().toString();
    }

    private void copyPath() {
        if (folder() == null) { status.setText("اختر المجلد أولاً"); return; }
        getSystemService(ClipboardManager.class)
            .setPrimaryClip(ClipData.newPlainText("Raft SAF URI", realPath()));
        Toast.makeText(this, "تم نسخ مرجع المجلد (ليس مسار تخزين مباشر)", Toast.LENGTH_LONG).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            int readFlags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if (readFlags == 0) {
                status.setText("مدير الملفات لم يمنح صلاحية القراءة الدائمة. اختر المجلد مرة أخرى واسمح بالوصول.");
                return;
            }
            getContentResolver().takePersistableUriPermission(uri, readFlags);
            getSharedPreferences("raft", MODE_PRIVATE).edit().putString("folder", uri.toString()).apply();
            check();
        } catch (SecurityException e) {
            status.setText("لم يتم حفظ صلاحية الوصول للمجلد. أعد اختياره من مدير الملفات.");
        }
    }

    private static String mark(boolean ok, String name) { return (ok ? "✅ " : "❌ ") + name + "\n"; }

    private boolean supportsArm64() {
        return Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a");
    }

    private void check() {
        Uri tree = folder();
        gameRootDocumentId = null;
        if (tree == null) { status.setText("اختر مجلد اللعبة أولاً"); return; }
        if (!hasPersistedReadPermission(tree)) {
            status.setText("صلاحية قراءة مجلد اللعبة غير محفوظة. أعد اختيار المجلد واسمح بالوصول.");
            return;
        }
        try {
            gameRootDocumentId = findGameRoot(tree, DocumentsContract.getTreeDocumentId(tree), 0, new HashSet<>());
            String report = "مصدر الملفات (SAF): " + tree + "\n";
            report += mark(gameRootDocumentId != null, "Raft.exe + UnityPlayer.dll + Raft_Data (في نفس المجلد)");
            if (gameRootDocumentId != null) {
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, gameRootDocumentId);
                try (android.database.Cursor c = getContentResolver().query(children, new String[]{
                        Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
                    if (c != null) while (c.moveToNext()) {
                        if ("raft.exe".equalsIgnoreCase(c.getString(0)))
                            report += mark(isX64(tree, c.getString(1)), "Raft.exe بصيغة x64");
                    }
                }
            }
            report += mark(supportsArm64(), "ARM64");
            android.app.ActivityManager.MemoryInfo mem = new android.app.ActivityManager.MemoryInfo();
            getSystemService(android.app.ActivityManager.class).getMemoryInfo(mem);
            report += String.format(Locale.US, "%s, Android %s, RAM %.1f GB", Build.MODEL,
                Build.VERSION.RELEASE, mem.totalMem / 1073741824.0);
            status.setText(report);
        } catch (Exception e) {
            status.setText("تعذرت قراءة مجلد اللعبة أو انتهت صلاحيته. أعد اختياره.\n" + e.getMessage());
        }
    }

    private boolean isX64(Uri tree, String id) throws IOException {
        byte[] b = new byte[4096];
        int n = 0, r;
        try (InputStream in = getContentResolver().openInputStream(
                DocumentsContract.buildDocumentUriUsingTree(tree, id))) {
            while (n < b.length && (r = in.read(b, n, b.length - n)) >= 0) n += r;
        }
        if (n < 64 || b[0] != 'M' || b[1] != 'Z') return false;
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int pe = buf.getInt(0x3C);
        return pe >= 0 && pe <= n - 6 && buf.getInt(pe) == 0x4550
            && (buf.getShort(pe + 4) & 0xFFFF) == 0x8664;
    }
}
