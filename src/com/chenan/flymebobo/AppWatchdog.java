package com.chenan.flymebobo;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** v922: App 进程主线程看门狗（wei 2026-12-02 令）
 * ——抓「白屏卡死」用：v921 真机复现过一次，日志
 * 在一条通知后直接断、进程卡死、无 FATAL（不是
 * 崩溃，AppCrashGuard 抓不到）、系统也没生成
 * ANR 文件，全无证据。看门狗守护线程每约 2 秒向
 * 主线程 Looper 投一个心跳；主线程超过 5 秒没处
 * 理心跳即判定卡死，把主线程完整堆栈以
 * 「WATCHDOG main blocked Ns」落 FileLog。同
 * 一次卡死只记一次，恢复后可再记（防刷屏）。
 * 守护线程 daemon、自身绝不抛异常、绝不阻塞主
 * 线程。与 AppCrashGuard 并列安装（MainActivity
 * .onCreate 开头 / NotificationService.onListen-
 * erConnected 各一处），进程级只启一次。
 *
 * v923: 卡死报告改走自有通道（全盘审计候选 1 的附带
 * 盲区）——若卡死正源于日志通道本身，走 FileLog 的
 * 证据同样落不了盘。现报告用自有锁直写两个小文件
 * （App 私有目录 + 专属外部目录各一份 watchdog.log），
 * 不经过 FileLog；直写完只往 FileLog 补一行指针
 * （能写则写，写不进也不影响证据本体）。 */
public final class AppWatchdog {

    /** v923: 看门狗自有日志（路径口径同 FileLog 的私有/
     * 专属外部两路，与 BubbleNotify.log 互不相干）。 */
    public static final String WD_PATH_PRIVATE =
            "/data/data/com.chenan.flymebobo/files/watchdog.log";
    public static final String WD_PATH_EXT =
            "/sdcard/Android/data/com.chenan.flymebobo/files/watchdog.log";
    private static final long WD_MAX_BYTES = 1024 * 1024;
    private static final Object WD_LOCK = new Object();

    private static boolean started;

    /** 心跳最后一次被主线程执行的时刻（uptime）。 */
    private static volatile long lastBeatAt;
    /** 主线程最后一次执行的心跳序号。 */
    private static volatile long beatSeq;

    private AppWatchdog() {
    }

    public static synchronized void install() {
        if (started) {
            return;
        }
        started = true;
        try {
            final Thread mainThread =
                    Looper.getMainLooper().getThread();
            final Handler mainHandler =
                    new Handler(Looper.getMainLooper());
            lastBeatAt = SystemClock.uptimeMillis();
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean reported = false;
                    long seenSeq = 0;
                    while (true) {
                        try {
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    beatSeq++;
                                    lastBeatAt =
                                            SystemClock
                                                    .uptimeMillis();
                                }
                            });
                            Thread.sleep(2000);
                            long blockedMs =
                                    SystemClock.uptimeMillis()
                                            - lastBeatAt;
                            if (beatSeq != seenSeq) {
                                // 主线程还活着（心跳有
                                // 推进）：解除本次卡死
                                // 标记，允许下次再记。
                                seenSeq = beatSeq;
                                reported = false;
                            }
                            if (blockedMs > 5000 && !reported) {
                                reported = true;
                                reportBlocked(mainThread,
                                        blockedMs);
                            }
                        } catch (InterruptedException ie) {
                            // 守护线程不接受打断退出语义，
                            // 继续巡逻。
                        } catch (Throwable ignored) {
                            // 守护线程自身绝不抛异常出
                            // 循环；睡一会儿再继续。
                            try {
                                Thread.sleep(2000);
                            } catch (Throwable ignored2) {
                            }
                        }
                    }
                }
            }, "AppWatchdog");
            t.setDaemon(true);
            t.start();
            FileLog.i("Watchdog installed (app)");
        } catch (Throwable ignored) {
        }
    }

    /** v923: 卡死报告落自有通道——自有锁直写 watchdog
     * .log 两路（私有 + 专属外部），不经过 FileLog；
     * 写完再往 FileLog 补一行指针（best-effort）。 */
    private static void reportBlocked(Thread mainThread,
            long blockedMs) {
        String text;
        try {
            String ts = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm:ss.SSS",
                    java.util.Locale.US)
                    .format(new java.util.Date());
            text = ts + " WATCHDOG main blocked "
                    + (blockedMs / 1000) + "s\n"
                    + stackOf(mainThread) + "\n";
        } catch (Throwable ignored) {
            return;
        }
        synchronized (WD_LOCK) {
            writeWatchdogFile(WD_PATH_PRIVATE, text);
            writeWatchdogFile(WD_PATH_EXT, text);
        }
        try {
            FileLog.i("WATCHDOG main blocked "
                    + (blockedMs / 1000)
                    + "s (report in watchdog.log)");
        } catch (Throwable ignored) {
        }
    }

    private static void writeWatchdogFile(String path,
            String text) {
        java.io.FileOutputStream out = null;
        try {
            java.io.File f = new java.io.File(path);
            java.io.File parent = f.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            if (f.exists() && f.length() > WD_MAX_BYTES) {
                if (!f.delete()) {
                    return;
                }
            }
            out = new java.io.FileOutputStream(f, true);
            out.write(text.getBytes("UTF-8"));
            out.flush();
        } catch (Throwable ignored) {
            // 证据写不上也不许带死守护线程。
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** 主线程堆栈转成与 Log.getStackTraceString
     * 相近的文本（类名.方法(文件:行)）。 */
    private static String stackOf(Thread thread) {
        try {
            StackTraceElement[] els =
                    thread.getStackTrace();
            StringBuilder sb = new StringBuilder();
            sb.append("main thread stack (state=")
                    .append(thread.getState())
                    .append("):");
            for (StackTraceElement el : els) {
                sb.append("\n\tat ").append(el.toString());
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "(stack unavailable)";
        }
    }
}
