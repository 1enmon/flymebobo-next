package com.chenan.flymebobo;

import android.app.Application;
import android.content.Intent;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/**
 * v734: Aicy 进程黑匣子（只跑在
 * com.meizu.voiceassistant 进程里）。
 *
 * 背景：v733 真机实证，克隆「分词」塞进识屏
 * 栏后约 600ms Aicy 进程重启（渲染期崩），
 * 但崩溃堆栈死在 Aicy 自己进程里，咱们的
 * BubbleNotify 日志里看不到。本类在钩子装
 * 载的最早点（onPackageLoaded 的
 * voiceassistant 分支）包一层
 * Thread.setDefaultUncaughtExceptionHandler：
 * 先把堆栈记下来，再原样放行原 handler（宿
 * 主该怎么死还怎么死，咱们不改它的命）。
 *
 * 记录三路（进程马上要死，可靠性从高到低）：
 * 1) 同步写 Aicy 私有目录 aicy-crash-last.txt
 *    （带 fd.sync 落盘）——最可靠；
 * 2) 立刻经 ACTION_AICY_LOG 广播回
 *    SystemUI 落 FileLog——赶得上最好；
 * 3) 下次 Aicy 进程起来时 tryInitAicy 调
 *    replayStash 把存量记录回放进日志并删
 *    文件——兜底必达。
 *
 * 日志口径：AicyCrash captured <线程>
 * <异常类>: <消息> <- 帧1 <- 帧2 …（前
 * 12 帧，另附 cause 前 6 帧）。
 */
public class AicyCrashGuard {

    private static final String STASH_NAME =
            "aicy-crash-last.txt";

    private static volatile boolean installed = false;
    private static volatile Application app;
    private static volatile
            Thread.UncaughtExceptionHandler prev;

    /** 尽量早装：此时还没有 Application，
     * handler 里崩溃时才惰性取（attachApp
     * 优先，否则 ActivityThread 反射）。 */
    public static void installEarly() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(
                    new Thread.UncaughtExceptionHandler() {
                        @Override
                        public void uncaughtException(
                                Thread t, Throwable e) {
                            try {
                                capture(t, e);
                            } catch (Throwable ignored) {
                            }
                            Thread.UncaughtExceptionHandler p =
                                    prev;
                            if (p != null) {
                                try {
                                    p.uncaughtException(t, e);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    public static void attachApp(Application a) {
        if (a != null) {
            app = a;
        }
    }

    private static Application resolveApp() {
        if (app != null) {
            return app;
        }
        try {
            Class<?> at = Class.forName(
                    "android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object o = m.invoke(null);
            if (o instanceof Application) {
                app = (Application) o;
                return app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void appendFrames(StringBuilder sb,
            Throwable e, int max) {
        StackTraceElement[] st = e.getStackTrace();
        int n = Math.min(max, st.length);
        for (int i = 0; i < n; i++) {
            sb.append(" <- ")
                    .append(st[i].getClassName())
                    .append('.')
                    .append(st[i].getMethodName())
                    .append('(')
                    .append(st[i].getFileName())
                    .append(':')
                    .append(st[i].getLineNumber())
                    .append(')');
        }
        if (st.length > n) {
            sb.append(" <- …(+")
                    .append(st.length - n).append(')');
        }
    }

    private static String format(Thread t, Throwable e) {
        StringBuilder sb = new StringBuilder();
        sb.append("AicyCrash captured thread=")
                .append(t == null ? "?" : t.getName())
                .append(' ')
                .append(e.getClass().getName())
                .append(": ")
                .append(String.valueOf(e.getMessage()));
        appendFrames(sb, e, 12);
        Throwable cause = e.getCause();
        if (cause != null && cause != e) {
            sb.append(" | cause ")
                    .append(cause.getClass().getName())
                    .append(": ")
                    .append(String.valueOf(cause.getMessage()));
            appendFrames(sb, cause, 6);
        }
        return sb.toString();
    }

    private static void capture(Thread t, Throwable e) {
        String line = format(t, e);
        Application a = resolveApp();
        // 1) 同步落盘（进程马上死，最可靠一路）。
        if (a != null) {
            try {
                File f = new File(a.getFilesDir(),
                        STASH_NAME);
                FileOutputStream out =
                        new FileOutputStream(f, false);
                out.write(line.getBytes("UTF-8"));
                out.flush();
                try {
                    out.getFD().sync();
                } catch (Throwable ignored) {
                }
                out.close();
            } catch (Throwable ignored) {
            }
        }
        // 2) 立刻广播，能赶在进程死前到最好。
        sendLog(a, line);
    }

    private static void sendLog(Application a, String msg) {
        if (a == null) {
            return;
        }
        try {
            Intent it = new Intent(AicyBorrow.ACTION_AICY_LOG);
            it.putExtra("msg", msg);
            a.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** tryInitAicy 里调：绑 app + 回放上次
     * 崩溃记录（回放完删文件，只报一次）。 */
    public static void replayStash(Application a) {
        attachApp(a);
        if (a == null) {
            return;
        }
        try {
            File f = new File(a.getFilesDir(), STASH_NAME);
            if (!f.exists() || f.length() == 0) {
                return;
            }
            byte[] data = new byte[(int) Math.min(
                    f.length(), 8192)];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(data);
            in.close();
            // 先删后发，防回放广播丢了又重复报。
            f.delete();
            if (n > 0) {
                sendLog(a, "AicyCrash replay "
                        + new String(data, 0, n, "UTF-8"));
            }
        } catch (Throwable ignored) {
        }
    }
}
