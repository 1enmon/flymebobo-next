package com.chenan.flymebobo;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;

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
 * （能写则写，写不进也不影响证据本体）。
 *
 * v986: 自恢复（审计定案）——旧版只报一次就沉默：
 * 2026-12-03 18:59 NS 主线程被下载解析死循环钉死
 * 后，看门狗报完一次便按设计闭嘴，进程假死整晚、
 * 撤通知无人执行、微信横幅照弹、药丸不灭。本版改：
 * ①卡死期间每 15 秒重复落一次报告（假死在日志里
 * 持续可见）；②持续卡死 ≥18 秒升级自救第一级——
 * NotificationListenerService.requestRebind 请
 * 求系统重绑监听；③≥45 秒仍无心跳（重绑无望）升
 * 级第二级——AlarmManager 预约 3 秒后拉起
 * MainActivity，随即结束本进程，让系统在一个干净
 * 的新进程里重新绑定监听。心跳一恢复，本轮自救
 * 标记全清。install(Context) 由两个安装点带入
 * 应用 Context 供自救用；无 Context 时自救降级为
 * 只报告（行为同旧版）。 */
public final class AppWatchdog {

    /** v923: 看门狗自有日志（路径口径同 FileLog 的私有/
     * 专属外部两路，与 BubbleNotify.log 互不相干）。 */
    public static final String WD_PATH_PRIVATE =
            "/data/data/com.chenan.flymebobo/files/watchdog.log";
    public static final String WD_PATH_EXT =
            "/sdcard/Android/data/com.chenan.flymebobo/files/watchdog.log";
    private static final long WD_MAX_BYTES = 1024 * 1024;
    private static final Object WD_LOCK = new Object();

    /** v989(P4): NS 卡死标记文件（外部专属目录，
     * SystemUI 可读）——看门狗在卡死报告的同一节奏
     * 里写/刷新（内容首行 blockedMs=N），心跳一恢复
     * 即删。SystemUI 侧的拦截兜底撤除（NotifCollec-
     * tionHook）只认这份标记：文件新鲜（45 秒内写
     * 过）且 blockedMs ≥ 20000 才算数——双条件防误
     * 报误撤。 */
    public static final String BLOCK_MARKER_PATH =
            "/sdcard/Android/data/com.chenan.flymebobo"
                    + "/files/ns_blocked.txt";

    /** v986: 自救阈值——卡死持续 18 秒请求重绑监听，
     * 45 秒仍不恢复则预约拉起 + 结束本进程。 */
    private static final long ESCALATE_REBIND_MS = 18000;
    private static final long ESCALATE_RESTART_MS = 45000;
    /** v986: 卡死期间重复报告的间隔。 */
    private static final long REREPORT_MS = 15000;

    private static boolean started;

    /** v986: 自救用的应用 Context（install(Context)
     * 带入；为空时只报告不自救）。 */
    private static volatile Context appCtx;

    /** 心跳最后一次被主线程执行的时刻（uptime）。 */
    private static volatile long lastBeatAt;
    /** 主线程最后一次执行的心跳序号。 */
    private static volatile long beatSeq;

    private AppWatchdog() {
    }

    public static void install(Context ctx) {
        if (ctx != null) {
            try {
                appCtx = ctx.getApplicationContext();
            } catch (Throwable ignored) {
                appCtx = ctx;
            }
        }
        install();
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
                    // v1369: 本轮空闲已记过（心跳恢复
                    // 即清掉，下轮空闲可再记）。
                    boolean idleReported = false;
                    long lastReportAt = 0;
                    boolean rebindTried = false;
                    boolean restartTried = false;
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
                            long now =
                                    SystemClock.uptimeMillis();
                            long blockedMs = now - lastBeatAt;
                            if (beatSeq != seenSeq) {
                                // 主线程还活着（心跳有
                                // 推进）：解除本次卡死
                                // 标记，允许下次再记；
                                // v986: 自救标记一并清。
                                // v989(P4): 卡死标记文件
                                // 同步删（幂等，文件不在
                                // 时 delete 返回 false）。
                                // v1369: 本轮空闲记录清
                                // 掉（下轮空闲可再记）。
                                seenSeq = beatSeq;
                                reported = false;
                                idleReported = false;
                                lastReportAt = 0;
                                rebindTried = false;
                                restartTried = false;
                                clearBlockMarker();
                            }
                            if (blockedMs > 5000) {
                                // v1369: 先看栈顶再定性
                                // 能不能报——栈顶是空闲
                                // 等待就不报卡住，只记一
                                // 次空闲；不写卡死标记、
                                // 不升级自救。
                                StackTraceElement[] stack =
                                        mainThread
                                                .getStackTrace();
                                boolean idle =
                                        isIdleStack(stack);
                                if (idle) {
                                    if (!idleReported) {
                                        idleReported = true;
                                        writeReport("WATCHDOG "
                                                + "main idle gap "
                                                + (blockedMs
                                                        / 1000)
                                                + "s (nativePollOnce, "
                                                + "not blocked)");
                                    }
                                } else {
                                    if (!reported
                                            || now - lastReportAt
                                                    >= REREPORT_MS) {
                                        // v986: 首次报告 + 卡
                                        // 死期间每 15 秒重复
                                        // 报告（旧版只报一次
                                        // 就永久沉默）。
                                        reported = true;
                                        lastReportAt = now;
                                        reportBlocked(mainThread,
                                                blockedMs,
                                                stack);
                                        // v989(P4): 卡死标记与
                                        // 报告同节奏刷新（≤1 次
                                        // /15 秒），供 SystemUI
                                        // 侧兜底判据读。
                                        writeBlockMarker(
                                                blockedMs);
                                    }
                                    if (!rebindTried
                                            && blockedMs
                                                    >= ESCALATE_REBIND_MS) {
                                        rebindTried = true;
                                        tryRebind(blockedMs);
                                    }
                                    if (!restartTried
                                            && blockedMs
                                                    >= ESCALATE_RESTART_MS) {
                                        restartTried = true;
                                        tryRestart(blockedMs);
                                    }
                                }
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

    /** v986 自救第一级：请求系统重绑通知监听。主线
     * 程卡死时 onListenerConnected 回调同样投递不
     * 进来，重绑多半救不回——它是给「监听被系统解
     * 绑/绑定丢失」类假卡死留的正道，真正的兜底是
     * 第二级进程重启。 */
    /** v989(P4): 自救开关（设置键 wdRescue，默认开）
     * ——现读镜像文件值，文件里没有/读不到按开处理；
     * 关掉时两级自救都只记一行「skipped」不执行。 */
    private static boolean rescueEnabled() {
        try {
            Boolean v = SettingsStore.fileFeature("wdRescue");
            return v == null || v.booleanValue();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** v989(P4): 写卡死标记（自有锁内直写，口径同
     * watchdog.log：卡死时其他通道未必写得进）。 */
    private static void writeBlockMarker(long blockedMs) {
        synchronized (WD_LOCK) {
            java.io.FileOutputStream out = null;
            try {
                java.io.File f = new java.io.File(
                        BLOCK_MARKER_PATH);
                java.io.File parent = f.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                out = new java.io.FileOutputStream(f, false);
                out.write(("blockedMs=" + blockedMs + "\n"
                        + "wall=" + System.currentTimeMillis()
                        + "\n").getBytes("UTF-8"));
                out.flush();
            } catch (Throwable ignored) {
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private static void clearBlockMarker() {
        try {
            new java.io.File(BLOCK_MARKER_PATH).delete();
        } catch (Throwable ignored) {
        }
    }

    private static void tryRebind(long blockedMs) {
        String outcome;
        if (!rescueEnabled()) {
            writeReport("WATCHDOG escalate rebind blocked="
                    + (blockedMs / 1000)
                    + "s skipped (wdRescue off)");
            return;
        }
        try {
            Context ctx = appCtx;
            if (ctx == null) {
                outcome = "skipped (no context)";
            } else if (android.os.Build.VERSION.SDK_INT < 29) {
                outcome = "skipped (sdk < 29)";
            } else {
                NotificationListenerService.requestRebind(
                        new ComponentName(ctx.getPackageName(),
                                NotificationService.class
                                        .getName()));
                outcome = "requestRebind sent";
            }
        } catch (Throwable th) {
            outcome = "requestRebind threw: " + th;
        }
        writeReport("WATCHDOG escalate rebind blocked="
                + (blockedMs / 1000) + "s " + outcome);
    }

    /** v986 自救第二级：预约 3 秒后拉起 MainActivity，
     * 然后结束本进程——卡死的主线程随进程一起消
     * 失，系统在新进程里重新绑定监听、恢复拦截。
     * 预约失败（无 Context 等）则不自杀（杀了也没人
     * 拉起来，只会更糟）。 */
    private static void tryRestart(long blockedMs) {
        if (!rescueEnabled()) {
            writeReport("WATCHDOG escalate restart blocked="
                    + (blockedMs / 1000)
                    + "s skipped (wdRescue off)");
            return;
        }
        Context ctx = appCtx;
        if (ctx == null) {
            writeReport("WATCHDOG escalate restart blocked="
                    + (blockedMs / 1000)
                    + "s skipped (no context)");
            return;
        }
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(
                            Context.ALARM_SERVICE);
            Intent intent = new Intent(ctx,
                    MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    ctx, 0x986, intent,
                    PendingIntent.FLAG_CANCEL_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            if (am != null) {
                am.set(AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + 3000,
                        pi);
            }
        } catch (Throwable th) {
            writeReport("WATCHDOG escalate restart blocked="
                    + (blockedMs / 1000)
                    + "s schedule threw: " + th
                    + " (not killing)");
            return;
        }
        writeReport("WATCHDOG escalate restart blocked="
                + (blockedMs / 1000)
                + "s relaunch scheduled, killing process");
        try {
            Thread.sleep(200);
        } catch (Throwable ignored) {
        }
        android.os.Process.killProcess(
                android.os.Process.myPid());
    }

    /** v1369: 空闲等待判定——主线程栈顶是
     * MessageQueue.nativePollOnce 时，主线程只是
     * 在消息循环里空闲等着，不是卡死（12-24 两次
     * “卡住”误报与 124 条里 95 条空闲栈同款）。
     * 栈用一次采样：判定与报告共用同一份，避免两
     * 次采样各说各话。 */
    static boolean isIdleStack(StackTraceElement[] els) {
        try {
            if (els == null || els.length == 0) {
                return false;
            }
            StackTraceElement top = els[0];
            return "android.os.MessageQueue".equals(
                    top.getClassName())
                    && "nativePollOnce".equals(
                            top.getMethodName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v923: 卡死报告落自有通道——自有锁直写 watchdog
     * .log 两路（私有 + 专属外部），不经过 FileLog；
     * 写完再往 FileLog 补一行指针（best-effort）。
     * v1369: 栈由调用方一次采样传入。 */
    private static void reportBlocked(Thread mainThread,
            long blockedMs, StackTraceElement[] stack) {
        String text;
        try {
            String ts = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm:ss.SSS",
                    java.util.Locale.US)
                    .format(new java.util.Date());
            text = ts + " WATCHDOG main blocked "
                    + (blockedMs / 1000) + "s\n"
                    + stackOf(mainThread, stack) + "\n";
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

    /** v986: 自救动作同样落自有通道（主线程卡死时
     * FileLog 未必写得进，口径同 v923）。 */
    private static void writeReport(String line) {
        try {
            String ts = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm:ss.SSS",
                    java.util.Locale.US)
                    .format(new java.util.Date());
            String text = ts + " " + line + "\n";
            synchronized (WD_LOCK) {
                writeWatchdogFile(WD_PATH_PRIVATE, text);
                writeWatchdogFile(WD_PATH_EXT, text);
            }
            try {
                FileLog.i(line);
            } catch (Throwable ignored) {
            }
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
    private static String stackOf(Thread thread,
            StackTraceElement[] els) {
        try {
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
