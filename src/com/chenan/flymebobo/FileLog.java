package com.chenan.flymebobo;

import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

// fixed35: the module records its own diagnostic log to a file, so the
// user can export it without fighting logcat permissions (the Logcat
// Reader app recorded 0 logs — it never got READ_LOGS). Every process
// the module runs in appends to the same file (SystemUI, the listener
// service, incallui), so each line carries its process name — that is
// also what settles the two-process double-pop theory. /data/local/tmp
// is world-writable, so no storage permission is needed from any of
// these processes (the module manifest does not declare one).
public class FileLog {
    public static final String LOG_PATH = "/data/local/tmp/BubbleNotify.log";
    // fixed50: fallback location — on some devices /data/local/tmp is not
    // writable from SystemUI / the listener service (SELinux), so the log
    // file never appears and the export fails ("日志文件不存在"). Try the
    // sdcard copy too; the export checks both paths.
    public static final String LOG_PATH_ALT = "/sdcard/BubbleNotify.log";
    // fixed51: third location — the module app's own private files dir.
    // Only the listener-service process (com.chenan.flymebobo) can
    // write here; SystemUI fails silently. But the service's "Posted" /
    // "Added" lines are the ones that matter most for double-pop, and
    // MainActivity can always read its own private dir, so the export
    // works even when both shared locations are blocked.
    public static final String LOG_PATH_PRIVATE = "/data/data/com.chenan.flymebobo/files/BubbleNotify.log";
    // v158: fourth location — the app-specific external files dir.
    // Always writable without any storage permission (app-specific
    // external storage is exempt from scoped storage), and any file
    // manager can read it WITHOUT root. This is the path the user
    // should check first. The other three all failed silently on
    // the user's phone (rebooted, v156 running, still no file):
    // /data/local/tmp is SELinux-blocked, /sdcard/ root is scoped-
    // storage-blocked for a fresh package, and the private files/
    // dir never existed (no mkdirs) so the stream threw.
    public static final String LOG_PATH_EXT =
            "/sdcard/Android/data/com.chenan.flymebobo/files/BubbleNotify.log";
    private static final long MAX_BYTES = 2 * 1024 * 1024; // 2 MB, then restart the file
    private static final Object LOCK = new Object();
    private static String cachedProcessName;
    // v450（用户 “以后每行日志都给我加上版本号”）：每行都带
    // versionCode，日志发过来一眼就知道是哪个版本，不用再问。
    // 读一次缓存起来，别每行都查 PackageManager。
    private static String cachedVersion = null;
    // v840: 失败重试节流（见 versionTag）。
    private static long versionRetryAt = 0L;

    private static String versionTag() {
        if (cachedVersion != null) {
            return cachedVersion;
        }
        // v840: 只缓存成功值（全盘审计高-11 修复规
        // 格）——此前失败初值 "v?" 被无条件回写缓存，
        // 进程早期首次查 PackageManager 失败一次，
        // 余生每行日志都顶着 v? 不再重试（长驻进程
        // 永远不自愈）。现失败不落缓存、5 秒节流后
        // 下次 write 再试，直到查到真实版本号。
        long now = System.currentTimeMillis();
        if (now < versionRetryAt) {
            return "v?";
        }
        String v = null;
        try {
            android.content.Context ctx = null;
            // SystemUI 进程里没有现成的 app context，用反射拿
            // ActivityThread 的当前应用上下文。
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method m =
                    at.getMethod("currentApplication");
            android.app.Application app =
                    (android.app.Application) m.invoke(null);
            if (app != null) {
                ctx = app.getApplicationContext();
            }
            if (ctx != null) {
                android.content.pm.PackageInfo pi = ctx.getPackageManager()
                        .getPackageInfo("com.chenan.flymebobo", 0);
                if (pi != null) {
                    v = "v" + pi.versionCode;
                }
            }
        } catch (Throwable ignored) {
        }
        if (v != null) {
            cachedVersion = v;
            return v;
        }
        versionRetryAt = now + 5000L;
        return "v?";
    }

    // Mirrors the message to logcat (as before) and appends it to the file.
    public static void i(String msg) {
        try {
            Log.i("flymebobo", msg);
        } catch (Throwable ignored) {
        }
        write(msg);
    }

    private static void write(String msg) {
        synchronized (LOCK) {
            String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                    + " " + versionTag() + " " + processName() + " " + msg + "\n";
            writeTo(LOG_PATH, line);
            writeTo(LOG_PATH_ALT, line);
            writeTo(LOG_PATH_PRIVATE, line);
            writeTo(LOG_PATH_EXT, line);
        }
    }

    private static void writeTo(String path, String line) {
        try {
            File f = new File(path);
            // v158: create the parent dir first. FileOutputStream
            // does NOT create missing parents — the private files/
            // dir and the app-specific external files/ dir may not
            // exist yet (the user never opened MainActivity), so
            // every write threw FileNotFoundException and was
            // swallowed by the catch below. That is why the log
            // file never appeared even after a reboot.
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            if (f.exists() && f.length() > MAX_BYTES) {
                if (!f.delete()) {
                    return;
                }
            }
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write(line.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
            // never crash the module for logging
        }
    }

    private static String processName() {
        if (cachedProcessName != null) {
            return cachedProcessName;
        }
        // v840: 同 versionTag 口径（高-11 附带项）——
        // 失败初值 "?" 此前同样被缓存终身，现只缓存
        // 成功读到的进程名，失败下次再试。
        String name = null;
        try {
            FileInputStream in = new FileInputStream("/proc/self/cmdline");
            byte[] buf = new byte[256];
            int n = in.read(buf);
            in.close();
            if (n > 0) {
                String s = new String(buf, 0, n, "UTF-8");
                int z = s.indexOf('\0');
                if (z >= 0) {
                    s = s.substring(0, z);
                }
                if (!s.isEmpty()) {
                    name = s;
                }
            }
        } catch (Throwable ignored) {
        }
        if (name != null) {
            cachedProcessName = name;
            return name;
        }
        return "?";
    }
}
