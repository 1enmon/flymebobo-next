package com.chenan.flymebobo;

/** v1334: 打开 App 的窗口模式（小窗 / 全屏）只有这一份实现。
 * 通知行（openPendingIntent / openIntent）原来走 BubbleWindow
 * 里三份私有方法；推荐卡 openRecoPlan / launchAppPkg 裸
 * startActivity、恒全屏，v1334 起推荐卡「打开」也走这里——
 * 按 miniwindow 设置（小窗/全屏与普通通知同步，wei
 * 2026-12-19 07:43「是的」点头）。放歌（play）那路 v1334
 * 时有自己的 openIntent(false) 全屏拉起；v1345 起全部统
 * 一——放也走这里，跟 miniwindow 设置走（wei 2026-12-19
 * 20:20 定「改成跟打开一样，跟小窗设置走」「全部统一」）。
 * 任何一步失败都回落到裸 startActivity，不拦、不抛。
 */
public class MiniWindow {

    /** v1353: 最近一次 makeFreeformOptions 有没有走
     * Flyme 小窗路（setStartWindowMode 成了），与
     * 最近一次 startActivity 的窗口模式结果——面
     * 板侧（SystemUI 进程）日志到不了导出文件，
     * 靠这两个值随广播带到 App 进程记进日志：
     * flyme（Flyme 小窗路）/ freeform（标准
     * freeform 兜底）/ fullscreen（显式全屏）/
     * bare（裸拉起回落）/ fail（都没拉起来）。
     * 只记诊断，不改拉起行为。 */
    public static volatile boolean lastFlyme = false;
    public static volatile String lastOutcome = "";

    /** v1353: 窗口模式结果的纯分类（JVM 可测）：
     * Flyme 路成了就是 flyme；没成、给了 options
     * 就是 freeform（小窗）或 fullscreen（全屏）；
     * 没给 options、裸拉起成了就是 bare；裸拉起
     * 也没成就是 fail。 */
    static String outcomeFor(boolean flymeOk, boolean freeform,
            boolean optsOk, boolean bareOk) {
        if (flymeOk) {
            return "flyme";
        }
        if (optsOk) {
            return freeform ? "freeform" : "fullscreen";
        }
        if (bareOk) {
            return "bare";
        }
        return "fail";
    }

    public static boolean prepareFlymeMiniWindow(
            android.content.Context ctx, String pkg) {
        android.content.Context appCtx = ctx == null ? null
                : (ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext() : ctx);
        if (pkg == null) {
            return false;
        }
        try {
            Class<?> cls =
                    Class.forName("flyme.view.WindowManagerExt");
            Object inst = cls.getMethod("getInstance",
                    android.content.Context.class).invoke(null, appCtx);
            if (inst == null) {
                return false;
            }
            cls.getMethod("setStartWindowMode", String.class)
                    .invoke(inst, pkg);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void clearFlymeMiniWindow(
            android.content.Context ctx, String pkg) {
        android.content.Context appCtx = ctx == null ? null
                : (ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext() : ctx);
        if (pkg == null) {
            return;
        }
        try {
            Class<?> cls =
                    Class.forName("flyme.view.WindowManagerExt");
            Object inst = cls.getMethod("getInstance",
                    android.content.Context.class).invoke(null, appCtx);
            if (inst == null) {
                return;
            }
            try {
                cls.getMethod("setStartWindowMode", String.class,
                        Boolean.TYPE).invoke(inst, pkg, Boolean.FALSE);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    public static android.os.Bundle makeFreeformOptions(
            android.content.Context ctx, String pkg,
            boolean freeform) {
        android.content.Context appCtx = ctx == null ? null
                : (ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext() : ctx);
        final int WINDOWING_MODE_FULLSCREEN = 1;
        final int WINDOWING_MODE_FREEFORM = 5;
        // v1353: 每次重算 Flyme 路有没有走通（上一次
        // 的值不能漏进来）。
        lastFlyme = false;
        if (!freeform) {
            // Fullscreen: clear any persisted mini-window mode, then
            // launch with explicit fullscreen windowing mode (fixed143
            // all-ROM background-start opt-in).
            clearFlymeMiniWindow(ctx, pkg);
            try {
                android.app.ActivityOptions opts =
                        android.app.ActivityOptions.makeBasic();
                try {
                    android.app.ActivityOptions.class.getMethod(
                            "setLaunchWindowingMode", Integer.TYPE)
                            .invoke(opts, WINDOWING_MODE_FULLSCREEN);
                } catch (Throwable ignored) {
                }
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    try {
                        opts.setPendingIntentBackgroundActivityStartMode(1);
                    } catch (Throwable ignored) {
                    }
                } else {
                    try {
                        android.app.ActivityOptions.class.getMethod(
                                "setPendingIntentBackgroundActivityStartMode",
                                Integer.TYPE).invoke(opts, 1);
                    } catch (Throwable ignored) {
                    }
                }
                return opts.toBundle();
            } catch (Throwable ignored) {
                return null;
            }
        }
        try {
            android.app.ActivityOptions opts =
                    android.app.ActivityOptions.makeBasic();
            // Flyme path first: proprietary small window.
            if (prepareFlymeMiniWindow(ctx, pkg)) {
                // v1353: Flyme 路走通了（包名非空且
                // setStartWindowMode 成了）。
                lastFlyme = true;
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    try {
                        opts.setPendingIntentBackgroundActivityStartMode(1);
                    } catch (Throwable ignored) {
                    }
                }
                android.os.Bundle bundle = opts.toBundle();
                bundle.putBoolean("start_windowmode", true);
                return bundle;
            }
            // Standard Android freeform fallback (non-Flyme devices).
            float f = 1080f;
            float f2 = 2400f;
            try {
                android.util.DisplayMetrics dm =
                        appCtx.getResources().getDisplayMetrics();
                f = dm.widthPixels;
                f2 = dm.heightPixels;
            } catch (Throwable ignored) {
            }
            android.graphics.Rect rect = new android.graphics.Rect(
                    Math.round(0.075f * f), Math.round(0.175f * f2),
                    Math.round(f * 0.925f), Math.round(f2 * 0.825f));
            opts.setLaunchBounds(rect);
            try {
                android.app.ActivityOptions.class.getMethod(
                        "setLaunchWindowingMode", Integer.TYPE)
                        .invoke(opts, WINDOWING_MODE_FREEFORM);
            } catch (Throwable ignored) {
            }
            return opts.toBundle();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 按窗口模式打开一个 Intent：freeform=true 小窗，
     * false 全屏。成功返回 true；窗口模式那档失败回落
     * 裸 startActivity，成了也返回 true；都失败返回
     * false。v1302 的 1.5 秒前台复核照旧（只记日志，
     * 不改拉起行为）。
     */
    public static boolean startActivity(
            android.content.Context ctx,
            android.content.Intent intent, String targetPkg,
            boolean freeform) {
        android.content.Context appCtx = ctx == null ? null
                : (ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext() : ctx);
        if (ctx == null || intent == null || appCtx == null) {
            return false;
        }
        try {
            intent.addFlags(
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            if (targetPkg == null
                    && intent.getComponent() != null) {
                targetPkg = intent.getComponent().getPackageName();
            }
            android.os.Bundle opts =
                    makeFreeformOptions(appCtx, targetPkg, freeform);
            if (opts != null) {
                appCtx.startActivity(intent, opts);
                // v1353: 记下这次的窗口模式结果（Flyme
                // 路／标准 freeform／显式全屏）。
                lastOutcome = outcomeFor(lastFlyme, freeform,
                        true, false);
            } else {
                appCtx.startActivity(intent);
                // v1353: options 没拼出来，裸拉起回落。
                lastOutcome = outcomeFor(false, freeform,
                        false, true);
            }
            // v1302: 诊断——startActivity 不抛错不等于 App 真到
            // 了前台（18:14 倩倩卡 mode=launch ok=true，微信却
            // 没弹出来）。只加日志不改拉起行为：1.5 秒后查一次
            // 目标包在不在前台，下份日志定死拉起那路通不通。
            if (targetPkg != null) {
                final String fgPkg = targetPkg;
                final android.content.Context fgCtx = appCtx;
                new android.os.Handler(
                        android.os.Looper.getMainLooper())
                        .postDelayed(new Runnable() {
                    @Override public void run() {
                        boolean fg = false;
                        try {
                            android.app.ActivityManager am =
                                    (android.app.ActivityManager)
                                    fgCtx.getSystemService(
                                    android.content.Context
                                    .ACTIVITY_SERVICE);
                            if (am != null
                                    && am.getRunningAppProcesses()
                                    != null) {
                                for (android.app.ActivityManager
                                        .RunningAppProcessInfo pi
                                        : am.getRunningAppProcesses()) {
                                    if (pi == null) continue;
                                    if (fgPkg.equals(pi.processName)
                                            && pi.importance
                                            == android.app
                                            .ActivityManager
                                            .RunningAppProcessInfo
                                            .IMPORTANCE_FOREGROUND) {
                                        fg = true;
                                        break;
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        FileLog.i("RecoCard openIntent fg pkg="
                                + fgPkg + " fg=" + fg);
                    }
                }, 1500);
            }
            return true;
        } catch (Throwable th) {
            try {
                appCtx.startActivity(intent);
                // v1353: 带 options 拉起抛错，裸拉起成了。
                lastOutcome = outcomeFor(false, freeform,
                        false, true);
                return true;
            } catch (Throwable ignored) {
                // v1353: 裸拉起也没成。
                lastOutcome = outcomeFor(false, freeform,
                        false, false);
                return false;
            }
        }
    }
}
