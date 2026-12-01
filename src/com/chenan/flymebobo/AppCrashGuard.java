package com.chenan.flymebobo;

/** v919: App 进程崩溃哨兵（wei 2026-12-02 令）——
 * 与 XposedEntry 给 SystemUI 装的那份同款：默认
 * 未捕获异常处理器先把「FATAL thread=... + 堆栈」
 * 落 FileLog，再交回原处理器，不改变崩溃行为、
 * 只留证。此前哨兵只装在 SystemUI / Aicy 进程，
 * App 本体（与 NS 同进程）没有，v918 真机出现
 * 「打开 App 什么都没点就闪退」时没留下任何堆
 * 栈。装在 App 入口（MainActivity / RiskGate-
 * Activity 的 onCreate 最开头）即覆盖本进程。
 * 进程级只装一次（两个入口同进程，重复装会让
 * FATAL 记两遍）。 */
public final class AppCrashGuard {

    private static boolean installed;

    private AppCrashGuard() {
    }

    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            final Thread.UncaughtExceptionHandler prev =
                    Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(
                    new Thread.UncaughtExceptionHandler() {
                        @Override
                        public void uncaughtException(
                                Thread t, Throwable e) {
                            try {
                                FileLog.i("FATAL thread="
                                        + t.getName()
                                        + "\n"
                                        + android.util.Log
                                                .getStackTraceString(
                                                        e));
                            } catch (Throwable ignored) {
                            }
                            if (prev != null) {
                                prev.uncaughtException(t, e);
                            }
                        }
                    });
            FileLog.i("Crash sentinel installed (app)");
        } catch (Throwable ignored) {
        }
    }
}
