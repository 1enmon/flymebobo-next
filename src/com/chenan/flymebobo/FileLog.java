package com.chenan.flymebobo;

import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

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

    // v923: 异步单写线程模型（全盘审计卡死候选 1 修复）——
    // 此前 write() 在全局 LOCK 内做格式化（含 versionTag 的
    // PackageManager Binder 调用）+ 四路文件逐个 open/write/
    // close：任一线程在锁内被存储层或 PMS 卡住，全进程日志
    // 与所有要打日志的工作一起停摆（两次白屏「日志全断、
    // 无 ANR、无堆栈」与此同形）。现调用线程只做格式化 +
    // 入队（短临界区仅护队列），专用写线程按序落盘四路；
    // versionTag/processName 的慢调用移出锁外、由写线程启
    // 动时预热缓存。队列有界（512 行），满时丢最旧并计数，
    // 写线程恢复落盘后补一行丢弃计数。对外 API（i 的签名、
    // 行格式、四路文件路径）与旧版一字不变，调用点零改动。
    private static final int QUEUE_CAP = 512;
    private static final ArrayBlockingQueue<String> QUEUE =
            new ArrayBlockingQueue<String>(QUEUE_CAP);
    private static final AtomicLong DROPPED = new AtomicLong(0);
    private static volatile boolean writerStarted = false;
    private static long lastDropNoted = 0L; // 只写线程碰

    private static volatile String cachedProcessName;
    // v450（用户 “以后每行日志都给我加上版本号”）：每行都带
    // versionCode，日志发过来一眼就知道是哪个版本，不用再问。
    // 读一次缓存起来，别每行都查 PackageManager。
    private static volatile String cachedVersion = null;
    // v840: 失败重试节流（见 versionTag）。
    private static volatile long versionRetryAt = 0L;

    private static String versionTag() {
        String cached = cachedVersion;
        if (cached != null) {
            return cached;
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

    private static String formatLine(String msg) {
        return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                + " " + versionTag() + " " + processName() + " " + msg + "\n";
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
        try {
            ensureWriter();
            String line = formatLine(msg);
            if (!QUEUE.offer(line)) {
                // 队列满：丢最旧一行腾位并计数（写线程恢复
                // 后会补一行丢弃数）。调用线程绝不阻塞等待。
                QUEUE.poll();
                DROPPED.incrementAndGet();
                QUEUE.offer(line);
            }
        } catch (Throwable ignored) {
            // never crash the module for logging
        }
    }

    private static void ensureWriter() {
        if (writerStarted) {
            return;
        }
        synchronized (FileLog.class) {
            if (writerStarted) {
                return;
            }
            writerStarted = true;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    // 预热缓存：PackageManager / /proc 读取都
                    // 在写线程上做，不占任何调用线程。
                    try {
                        versionTag();
                    } catch (Throwable ignored) {
                    }
                    try {
                        processName();
                    } catch (Throwable ignored) {
                    }
                    while (true) {
                        try {
                            String line = QUEUE.take();
                            long d = DROPPED.get();
                            if (d != lastDropNoted) {
                                long n = d - lastDropNoted;
                                lastDropNoted = d;
                                writeLineAll(formatLine(
                                        "FileLog dropped " + n
                                                + " line(s) (queue full)"));
                            }
                            writeLineAll(line);
                        } catch (InterruptedException ie) {
                            // 写线程不接受打断退出语义，继续。
                        } catch (Throwable ignored) {
                            // 单行落盘失败不许带死写线程。
                        }
                    }
                }
            }, "FileLogWriter");
            t.setDaemon(true);
            t.start();
        }
    }

    private static void writeLineAll(String line) {
        writeTo(LOG_PATH, line);
        writeTo(LOG_PATH_ALT, line);
        writeTo(LOG_PATH_PRIVATE, line);
        writeTo(LOG_PATH_EXT, line);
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
        String cached = cachedProcessName;
        if (cached != null) {
            return cached;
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
