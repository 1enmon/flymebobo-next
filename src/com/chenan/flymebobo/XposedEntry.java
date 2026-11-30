package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import java.lang.reflect.Method;

/**
 * flymebobo 2.0 — LSPosed entry.
 *
 * Fresh code for 2.0 (not copied from 1.x).
 *
 * The bubble window lives in the SystemUI process: it is created here
 * (when SystemUI's Application starts) and draws through SystemUI's
 * own WindowManager, so it needs no overlay permission from the user
 * — SystemUI already holds it. The module's NotificationService reads
 * notifications in its own process and hands them over via a broadcast
 * (ACTION_NOTIFY), which this entry receives and forwards to the
 * bubble window.
 *
 * Hooks for small-window open / call-banner suppression land here
 * later, step by step, as the user directs.
 */
public class XposedEntry extends XposedModule {
    private static final String TAG = "flymebobo";
    private static volatile boolean initialized = false;

    // v174: the bubble receiver must be registered exactly once per
    // process. `initialized` used to be an instance field, so a second
    // XposedEntry instance re-ran tryInit and registered a second
    // receiver — every broadcast was delivered twice and every
    // notification popped twice (all apps, once it started). The
    // static guard plus unregister-before-register below make the
    // registration process-level idempotent.
    private static android.content.BroadcastReceiver bubbleReceiver;
    private static android.content.Context bubbleReceiverContext;

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        String pkg = param.getPackageName();
        if ("com.android.systemui".equals(pkg)) {
            // v650: 崩溃哨兵（诊断包）——SystemUI 进程
            // 里装默认未捕获异常处理器，先把堆栈落
            // FileLog 再交回原处理器（不改变崩溃行为，
            // 只留证）。定位「常亮+空栈点呼吸灯重启」
            // 用，定位后撤。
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
                FileLog.i("Crash sentinel installed");
            } catch (Throwable ignored) {
            }
            log(4, TAG, "flymebobo 2.0 loaded in SystemUI");
            hookAppOnCreate(false);
        } else if ("com.android.incallui".equals(pkg)) {
            // Incoming-call UI interception (v104, 1.x InCallUiHide):
            // hide the system fullscreen call page so only the bubble
            // shows. scope.list already includes incallui.
            log(4, TAG, "flymebobo 2.0 loaded in incallui");
            hookAppOnCreate(true);
            // v120: the incallui process is often already running
            // when the module loads, so Application.onCreate already
            // fired and the hook above never triggers. 1.x also
            // inits immediately from ActivityThread
            // .currentApplication() for exactly this case; without
            // it InCallUiHide never installs, the system call page
            // shows (its two answer buttons), and the system's
            // earpiece route overrides our setSpeakerphoneOn.
            tryInitInCallUiNow();
        } else if ("com.autonavi.minimap".equals(pkg)) {
            // v311: Amap live navigation (foot/ride only, user
            // "不写驾车"). The notification never carries turn
            // data, so hook Amap's own Ajx bridge
            // (ModuleRoute.notifyNaviInfo) for turn + distance.
            log(4, TAG, "flymebobo 2.0 loaded in Amap");
            hookAppOnCreateAmap();
        } else if ("com.meizu.voiceassistant".equals(pkg)) {
            // v620: Aicy 借道侦察——截获 LLM 路由客户端实例，
            // 自动发一条测试请求验证借道链路（见 AicyBorrow）。
            log(4, TAG, "flymebobo 2.0 loaded in Aicy");
            aicyClassLoader = param.getDefaultClassLoader();
            // v734: 黑匣子尽量早装——包一层未捕获
            // 异常记录器，抓 Aicy 主线程崩溃堆栈
            // （识屏栏塞钮渲染期崩栈在此落盘）。
            AicyCrashGuard.installEarly();
            hookAppOnCreateAicy();
        } else if ("com.meizu.flyme.launcher".equals(pkg)) {
            // v693: 概览（最近任务）探针——Flyme 系统界
            // 面里没有 AOSP 的 OverviewProxy 类（v691 实
            // 测 no candidate），改到启动器进程里探
            // RecentsView 的可见性与 ISystemUiProxy 回
            // 调，钩到哪个用哪个，广播回 SystemUI。
            log(4, TAG, "flymebobo 2.0 loaded in launcher");
            launcherClassLoader = param.getDefaultClassLoader();
            hookAppOnCreateLauncher();
        } else if ("com.meizu.media.music".equals(pkg)) {
            // v334: QQ音乐 Flyme 版免费听（自动补时长到 4 小时）。
            // 开关在 APP 里，只有一个，叫“QQ音乐flyme版免费听”。
            log(4, TAG, "flymebobo 2.0 loaded in QQ Music Flyme");
            qqFreeClassLoader = param.getDefaultClassLoader();
            hookAppOnCreateQQFree();
        }
    }

    // v334: QQ音乐 Flyme 版免费听。跟 Amap 一个套路：hook
    // Application.onCreate + 立即从当前 Application 初始化（进程
    // 可能已经跑起来了，onCreate 早过了）。
    private static volatile boolean qqFreeInitialized = false;
    // v620: Aicy 借道（同 QQ 套路：onCreate 钩子 + 立即初始化）。
    private static volatile boolean aicyInitialized = false;
    private static ClassLoader aicyClassLoader;

    private void hookAppOnCreateAicy() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            tryInitAicy((Application) thisObj);
                        }
                    } catch (Throwable t) {
                        log(6, TAG, "flymebobo aicy init error", t);
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log(6, TAG, "flymebobo failed to hook Application.onCreate (aicy)", t);
        }
        tryInitAicyNow();
    }

    private void tryInitAicy(Application app) {
        if (aicyInitialized) {
            return;
        }
        aicyInitialized = true;
        // v734: 黑匣子绑 app + 回放上次崩溃记录。
        AicyCrashGuard.replayStash(app);
        try {
            new AicyBorrow(this, app, aicyClassLoader).install();
        } catch (Throwable t) {
            log(6, TAG, "AicyBorrow install failed", t);
        }
        // v728: 识屏取字探针（方案 A 直调
        // PlatformOcrEngine + 方案 B 广播中继）。
        try {
            new OcrDirectProbe(app, aicyClassLoader).install();
        } catch (Throwable t) {
            log(6, TAG, "OcrDirectProbe install failed", t);
        }
        // v733: 识屏现成结果缓存——在 capture 结
        // 果广播的共用送达点常驻截获栏已识别好的
        // 全文，供「识别」钮缓存优先取字。
        try {
            new OcrTextCache(app).install();
        } catch (Throwable t) {
            log(6, TAG, "OcrTextCache install failed", t);
        }
        // v777: 识屏线收口——识屏栏塞钮已撤，本
        // 类只剩会话标记（u 钩子）与识屏选字菜
        // 单「解释」→「识别」替换（src=explain
        // 走同一条取字链）。
        try {
            new AiBarButtonHook(this, app, aicyClassLoader)
                    .install();
        } catch (Throwable t) {
            log(6, TAG, "AiBarButtonHook install failed", t);
        }
    }

    private void tryInitAicyNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                tryInitAicy((Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    // v693: 启动器概览探针（同 Aicy 套路：onCreate 钩
    // 子 + 立即初始化）。
    private static volatile boolean launcherInitialized = false;
    private static ClassLoader launcherClassLoader;
    private static Application launcherApp;

    private void hookAppOnCreateLauncher() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            tryInitLauncher((Application) thisObj);
                        }
                    } catch (Throwable ignored) {
                    }
                    return result;
                }
            });
        } catch (Throwable ignored) {
        }
        tryInitLauncherNow();
    }

    private void tryInitLauncherNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                tryInitLauncher((Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    private void tryInitLauncher(Application app) {
        if (launcherInitialized) {
            return;
        }
        launcherInitialized = true;
        launcherApp = app;
        ClassLoader cl = launcherClassLoader != null
                ? launcherClassLoader : app.getClassLoader();
        int probes = 0;
        // 探针一：RecentsView 的可见性聚合回调——概览
        // 态时 RecentsView 可见、桌面态不可见。
        try {
            Class<?> rv = Class.forName(
                    "com.android.quickstep.views.RecentsView",
                    false, cl);
            for (Method m : rv.getDeclaredMethods()) {
                if (!m.getName().equals("onVisibilityAggregated")) {
                    continue;
                }
                hook(m).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain)
                            throws Throwable {
                        Object r = chain.proceed();
                        try {
                            Object a0 = chain.getArg(0);
                            if (a0 instanceof Boolean) {
                                sendOverviewBroadcast(
                                        (Boolean) a0);
                            }
                        } catch (Throwable ignored) {
                        }
                        return r;
                    }
                });
                probes++;
            }
        } catch (Throwable ignored) {
        }
        // 探针二：启动器调 ISystemUiProxy 的概览回调
        // （共享库的 Stub Proxy 类在启动器进程里）。
        try {
            Class<?> proxy = Class.forName(
                    "com.android.systemui.shared.recents"
                            + ".ISystemUiProxy$Stub$Proxy",
                    false, cl);
            for (Method m : proxy.getDeclaredMethods()) {
                final boolean shown;
                if (m.getName().equals("onOverviewShown")) {
                    shown = true;
                } else if (m.getName().equals("onOverviewHidden")) {
                    shown = false;
                } else {
                    continue;
                }
                hook(m).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain)
                            throws Throwable {
                        Object r = chain.proceed();
                        try {
                            sendOverviewBroadcast(shown);
                        } catch (Throwable ignored) {
                        }
                        return r;
                    }
                });
                probes++;
            }
        } catch (Throwable ignored) {
        }
        // v718 探针三：RecentsView 的 onVisibilityChanged
        // （View 回调，部分版本概览显隐走这条）——
        // VISIBLE 记 shown、其余记 hidden。v693 两探针实
        // 测只报 shown 从不报 hidden，这里多备一条路；
        // 就算这条也不报，SystemUI 侧看门狗兜底。
        try {
            Class<?> rv = Class.forName(
                    "com.android.quickstep.views.RecentsView",
                    false, cl);
            for (Method m : rv.getDeclaredMethods()) {
                if (!m.getName().equals("onVisibilityChanged")) {
                    continue;
                }
                hook(m).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain)
                            throws Throwable {
                        Object r = chain.proceed();
                        try {
                            Object a1 = chain.getArg(1);
                            if (a1 instanceof Integer) {
                                sendOverviewBroadcast(
                                        (Integer) a1
                                                == android.view.View
                                                        .VISIBLE);
                            }
                        } catch (Throwable ignored) {
                        }
                        return r;
                    }
                });
                probes++;
            }
        } catch (Throwable ignored) {
        }
        // v718 探针四：View.setVisibility（启动器进程全
        // 局钩，只认 RecentsView 实例）——概览退出时
        // RecentsView 若被置 GONE/INVISIBLE，这条就是
        // hidden 边；每次命中都留一行日志便于对账。
        try {
            Method sv = android.view.View.class
                    .getDeclaredMethod("setVisibility",
                            int.class);
            hook(sv).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain)
                        throws Throwable {
                    Object r = chain.proceed();
                    try {
                        Object thiz = chain.getThisObject();
                        if (thiz != null && thiz.getClass()
                                .getName().equals(
                                        "com.android.quickstep"
                                                + ".views"
                                                + ".RecentsView")) {
                            Object a0 = chain.getArg(0);
                            if (a0 instanceof Integer) {
                                int v = (Integer) a0;
                                FileLog.i("OverviewLauncherHook:"
                                        + " recents visibility="
                                        + v);
                                sendOverviewBroadcast(v
                                        == android.view.View
                                                .VISIBLE);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    return r;
                }
            });
            probes++;
        } catch (Throwable ignored) {
        }
        FileLog.i("OverviewLauncherHook: probes=" + probes);
    }

    private static void sendOverviewBroadcast(boolean shown) {
        try {
            Application app = launcherApp;
            if (app == null) {
                return;
            }
            android.content.Intent intent =
                    new android.content.Intent(
                            NotificationService.ACTION_OVERVIEW);
            intent.putExtra("shown", shown);
            app.sendBroadcast(intent);
            FileLog.i("OverviewLauncherHook: shown=" + shown);
        } catch (Throwable ignored) {
        }
    }
    // v337: standalone qqfreemode 用 param 的 classloader；app.getClassLoader()
    // 在某些进程里拿到的不是 QQ 音乐的 loader，这里直接用 param 的。
    private static ClassLoader qqFreeClassLoader;

    private void hookAppOnCreateQQFree() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            tryInitQQFree((Application) thisObj);
                        }
                    } catch (Throwable t) {
                        log(6, TAG, "flymebobo qqfree init error", t);
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log(6, TAG, "flymebobo failed to hook Application.onCreate (qqfree)", t);
        }
        tryInitQQFreeNow();
    }

    private void tryInitQQFree(Application app) {
        if (qqFreeInitialized) {
            return;
        }
        qqFreeInitialized = true;
        try {
            new QQFreeMode(this, app, qqFreeClassLoader).install();
        } catch (Throwable t) {
            log(6, TAG, "QQFreeMode install failed", t);
        }
    }

    private void tryInitQQFreeNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object appObj = m.invoke(null);
            if (appObj instanceof Application) {
                tryInitQQFree((Application) appObj);
            }
        } catch (Throwable ignored) {
        }
    }

    private void hookAppOnCreate(final boolean inCallUi) {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            if (inCallUi) {
                                tryInitInCallUi((Application) thisObj);
                            } else {
                                tryInit((Application) thisObj);
                            }
                        }
                    } catch (Throwable t) {
                        log(6, TAG, "flymebobo init error", t);
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log(6, TAG, "flymebobo failed to hook Application.onCreate", t);
        }
    }

    private static volatile boolean inCallUiInitialized = false;

    private void tryInitInCallUi(Application app) {
        if (inCallUiInitialized) {
            return;
        }
        inCallUiInitialized = true;
        try {
            new InCallUiHide(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "InCallUiHide install failed", t);
        }
    }

    // v120: init InCallUiHide from the already-running Application
    // (1.x BubbleNotifyModule does the same via
    // ActivityThread.currentApplication()). Safe to call alongside
    // the onCreate hook — tryInitInCallUi guards against double
    // init.
    private void tryInitInCallUiNow() {
        try {
            Class<?> at =
                    Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object appObj = m.invoke(null);
            if (appObj instanceof Application) {
                tryInitInCallUi((Application) appObj);
            }
        } catch (Throwable ignored) {
        }
    }

    private static volatile boolean amapInitialized = false;

    private void hookAppOnCreateAmap() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            tryInitAmap((Application) thisObj);
                        }
                    } catch (Throwable t) {
                        log(6, TAG, "flymebobo amap init error", t);
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log(6, TAG, "flymebobo failed to hook Application.onCreate (amap)", t);
        }
        // Amap may already be running when the module loads.
        tryInitAmapNow();
    }

    private void tryInitAmap(Application app) {
        if (amapInitialized) {
            return;
        }
        amapInitialized = true;
        try {
            new AmapNaviHook(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "AmapNaviHook install failed", t);
        }
        // v320: Amap bus live navigation (no voice announcements).
        try {
            new BusNaviHook(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "BusNaviHook install failed", t);
        }
    }

    private void tryInitAmapNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object appObj = m.invoke(null);
            if (appObj instanceof Application) {
                tryInitAmap((Application) appObj);
            }
        } catch (Throwable ignored) {
        }
    }

    private void tryInit(Application app) {
        if (initialized) {
            return;
        }
        initialized = true;
        // v198: only the main SystemUI process runs the bubble.
        // SystemUI spawns sub-processes (e.g. :screenshot) that also
        // load this module; each gets its own BubbleWindow + broadcast
        // receiver, so a running sub-process pops a SECOND bubble for
        // every notification. v197's seen-keys guard is per-process
        // (the static INSTANCE is per-process) and cannot stop a
        // second process. The main process is the one whose process
        // name equals the package name; sub-processes carry ":suffix".
        String procName = null;
        try {
            procName = android.app.Application.getProcessName();
        } catch (Throwable ignored) {
        }
        if (procName == null) {
            try {
                procName = app.getApplicationInfo().processName;
            } catch (Throwable ignored) {
            }
        }
        if (procName != null && !procName.equals(app.getPackageName())) {
            return;
        }
        BubbleWindow.getInstance().init(app);
        // v176 (method 1): read notifications straight from
        // SystemUI's NotifCollection instead of the listener
        // service + broadcast. One notification reaches the
        // collection exactly once, so a double pop becomes
        // structurally impossible. If the hook cannot install on
        // this ROM, the broadcast path below stays live.
        try {
            new NotifCollectionHook(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "NotifCollectionHook install failed", t);
        }
        // Suppress the system incoming-call heads-up banner in
        // SystemUI (v104, 1.x CallBannerSuppress) — dropping it at
        // the heads-up layer removes the race with the listener's
        // cancelNotification.
        try {
            new CallBannerSuppress(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "CallBannerSuppress install failed", t);
        }
        // Drop the call notification from SystemUI's collection (v136)
        // so it never renders anywhere — heads-up, shade, or the
        // ongoing-call card in the control center. The module's own
        // listener still gets it, so the bubble keeps working.
        try {
            new CallNotifSuppress(this, app).install();
        } catch (Throwable t) {
            log(6, TAG, "CallNotifSuppress install failed", t);
        }
        // v565 曾在此装 LightQsMediaSuppress 藏控制中心
        // 的系统音乐卡；v566 摘除——wei 2026-11-27 定
        // 「状态栏的音乐不管他了」，控制中心音乐卡保持
        // 系统原样，不再拦截（类文件保留，不安装）。
        IntentFilter filter = new IntentFilter(NotificationService.ACTION_NOTIFY);
        filter.addAction(NotificationService.ACTION_LYRIC);
        filter.addAction(NotificationService.ACTION_DOWNLOAD);
        filter.addAction(NotificationService.ACTION_DOWNLOAD_REMOVE);
        filter.addAction(NotificationService.ACTION_MUSIC_GONE);
        filter.addAction(NotificationService.ACTION_CALL);
        filter.addAction(NotificationService.ACTION_CALL_RESULT);
        filter.addAction(NotificationService.ACTION_MUSIC_PROGRESS);
        filter.addAction(NotificationService.ACTION_FEATURE_TOGGLE);
        filter.addAction(NotificationService.ACTION_AI_RESULT);
        filter.addAction(NotificationService.ACTION_OVERVIEW);
        filter.addAction(
                NotificationService.ACTION_AI_INFO_RESULT);
        filter.addAction(
                NotificationService.ACTION_MANUAL_RESULT);
        filter.addAction(
                NotificationService.ACTION_MANUAL_TEXT);
        filter.addAction(
                NotificationService.ACTION_PICK_TEXT);
        filter.addAction(
                NotificationService.ACTION_MANUAL_SHOW_INPUT);
        filter.addAction(ScreenOcrRelay.ACTION_OCR_TEXT);
        filter.addAction(
                NotificationService.ACTION_OCR_AI_RESULT);
        // v802: 图片识别回执（开始亮识别中药丸 /
        // 结果落卡出卡）。
        filter.addAction(
                NotificationService
                        .ACTION_PICK_IMAGE_RESULT);
        filter.addAction(
                ScreenOcrRelay.ACTION_TILE_RECOGNIZE);
        // v645: 识屏 OCR 广播探针（验证包）——Aicy 的
        // AIBar 截屏 OCR 后广播全文，先验证收不收得到。
        filter.addAction(
                "com.meizu.voiceassistant"
                        + ".ACTION_SEND_CAPTURE_CURRENT_SCREEN");
        filter.addAction(MorningReceiver.ACTION_REPORT);
        filter.addAction(MorningReceiver.ACTION_NUDGE);
        // v735: 今日卡实时天气 + 今日一句（随机刷新
        // 到点 ASK / 生成结果回送）。
        filter.addAction(
                MorningReceiver.ACTION_TODAY_WEATHER);
        filter.addAction(
                MorningReceiver.ACTION_TODAY_LINE);
        filter.addAction(
                MorningReceiver.ACTION_TODAY_LINE_ASK);
        filter.addAction(NotificationService.ACTION_LIGHT_OPEN);
        filter.addAction(NotificationService.ACTION_LIGHT_RECALL_OPEN);
        filter.addAction(NotificationService.ACTION_APP_RULES);
        filter.addAction(NotificationService.ACTION_SCENE_EXC);
        filter.addAction(NotificationService.ACTION_SOUND_RULES);
        filter.addAction(NotificationService.ACTION_GAME_LIST);
        filter.addAction(NotificationService.ACTION_APPEARANCE);
        // v471: 打开 App 时恢复本地备份后推一次全量重载（见
        // ACTION_RELOAD_SETTINGS）。
        filter.addAction(NotificationService.ACTION_RELOAD_SETTINGS);
        filter.addAction(NotificationService.ACTION_NAVI_INFO);
        filter.addAction(NotificationService.ACTION_NAVI_END);
        filter.addAction(NotificationService.ACTION_NAVI_HOOK_STATUS);
        filter.addAction(NotificationService.ACTION_NAVI_REMAIN);
        // v427: push-cancel diagnostic from the listener service
        // (see ACTION_CANCEL_DIAG) — log it in SystemUI so it
        // lands in the log the user sends.
        filter.addAction(NotificationService.ACTION_CANCEL_DIAG);
        // v620: Aicy 进程的侦察日志（其 FileLog 不落盘）。
        filter.addAction(AicyBorrow.ACTION_AICY_LOG);
        // v320: Amap bus live navigation.
        filter.addAction(NotificationService.ACTION_BUS_INFO);
        filter.addAction(NotificationService.ACTION_BUS_ROUTE);
        filter.addAction(NotificationService.ACTION_BUS_HOOK_STATUS);
        // v322: Amap foot navigation route (compute-it-yourself).
        filter.addAction(NotificationService.ACTION_FOOT_ROUTE);
        filter.addAction(NotificationService.ACTION_FOOT_DIAG);
        filter.addAction(NotificationService.ACTION_FOOT_HOOK_STATUS);
        // v326: route details JSON diagnostic.
        filter.addAction(NotificationService.ACTION_ROUTE_DIAG);
        filter.addAction(
                NotificationService.ACTION_ROUTE_HOOK_STATUS);
        // v374: screen on/off — hide the bubble windows while the
        // screen is off so they never show on the AOD.
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        // v524: unlock — re-render code capsules for the masking
        // state (a masked capsule gets its full text back).
        filter.addAction(Intent.ACTION_USER_PRESENT);
        // v525: temporary-silence state pushes from the APP, and
        // the system DND state changing under our feet (the
        // queue flush on DND-off must not depend on the APP
        // process being alive).
        filter.addAction(NotificationService.ACTION_TEMP_SILENCE);
        // v541: APP 设置里播了场景动画 → 同步冷却时间戳进来。
        filter.addAction(NotificationService.ACTION_SCENE_ANIM);
        filter.addAction(android.app.NotificationManager
                .ACTION_INTERRUPTION_FILTER_CHANGED);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }
                // v374: screen off -> hide the bubble windows so
                // they never show on top of the always-on display
                // (息屏显示); screen on -> show them again (lock
                // screen included, TYPE_SYSTEM_ERROR keeps them
                // above the keyguard).
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())
                        || Intent.ACTION_SCREEN_ON.equals(
                                intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        boolean on = Intent.ACTION_SCREEN_ON.equals(
                                intent.getAction());
                        bw.setScreenOn(on);
                        // v524: waking to the lockscreen re-renders
                        // visible code capsules masked; the unlock
                        // itself comes through ACTION_USER_PRESENT.
                        if (on) {
                            bw.refreshMasking();
                        }
                    }
                    return;
                }
                // v524: unlock — a masked code capsule gets its
                // full text back (and a capsule that popped while
                // unlocked gets masked if recording started since).
                if (Intent.ACTION_USER_PRESENT.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.refreshMasking();
                        // v539: unlocked — the recall handle may
                        // show again (if its 3 minutes are not up).
                        bw.refreshRecallHandle();
                        // v564: unlocked — the light dot may
                        // show again too.
                        bw.refreshLightDot();
                    }
                    return;
                }
                if (NotificationService.ACTION_MANUAL_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onManualResult(intent);
                    }
                    return;
                }
                if (NotificationService.ACTION_MANUAL_TEXT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onScreenOcrText("manual",
                                intent.getStringExtra("text"));
                    }
                    return;
                }
                // v755: 选择栏「识别」的选中文字——
                // 本地先收卡、没认出才 AI 兜底。
                if (NotificationService.ACTION_PICK_TEXT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onPickedText(
                                intent.getStringExtra("text"));
                    }
                    return;
                }
                if (NotificationService.ACTION_MANUAL_SHOW_INPUT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.showManualInput();
                    }
                    return;
                }
                if (ScreenOcrRelay.ACTION_OCR_TEXT.equals(
                        intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        // v733: OCR 全文投递——探针日
                        // 志保留，全文直喂 AI 识别（NS
                        // 的 OCR 专线），不再停在报字
                        // 数（原 onScreenOcrText 手动
                        // 管线只留给 ACTION_MANUAL_TEXT
                        // 文字入口）。
                        bw.onScreenOcrDeliver(
                                intent.getStringExtra("app"),
                                intent.getStringExtra("text"),
                                intent.getStringExtra("src"));
                    }
                    return;
                }
                // v733: 识屏 OCR 专线的 AI 结果——认出
                // 票/码自动落卡进面板，没认出出悬浮卡。
                if (NotificationService.ACTION_OCR_AI_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onScreenOcrAiResult(intent);
                    }
                    return;
                }
                // v802: 图片识别回执——开始信号亮识
                // 别中药丸，结果落卡/出结果卡。
                if (NotificationService
                        .ACTION_PICK_IMAGE_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onPickImageResult(intent);
                    }
                    return;
                }
                if (ScreenOcrRelay.ACTION_TILE_RECOGNIZE
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        String src = intent.getStringExtra(
                                "src");
                        bw.startScreenRecognize(
                                src == null || src.isEmpty()
                                        ? "tile" : src);
                    }
                    return;
                }
                // v620: Aicy 借道侦察日志，原样落盘。
                if (AicyBorrow.ACTION_AICY_LOG.equals(
                        intent.getAction())) {
                    FileLog.i("Aicy " + intent.getStringExtra("msg"));
                    return;
                }
                // v541: the APP played the scene-mode
                // animation from its settings switch — merge
                // the timestamp into the shared 30-minute
                // cooldown so a real scene entry/exit right
                // after does not replay the animation.
                if (NotificationService.ACTION_SCENE_ANIM.equals(
                        intent.getAction())) {
                    long ts = intent.getLongExtra("ts", 0);
                    SceneAnimCooldown.noteExternalPlayed(ts);
                    FileLog.i("SceneAnim cooldown sync (app)"
                            + " ts=" + ts);
                    return;
                }
                // v525: temporary-silence state pushed by the
                // APP (start / end / settings change). Apply it
                // at once; the note rides along so APP-side
                // events (DND opened, grant denied, end reason)
                // land in this process's log.
                if (NotificationService.ACTION_TEMP_SILENCE.equals(
                        intent.getAction())) {
                    String tsSource = intent.getStringExtra(
                            TempSilence.EXTRA_SOURCE);
                    TempSilence.applyState(
                            intent.getLongExtra(
                                    TempSilence.EXTRA_UNTIL, 0),
                            intent.getBooleanExtra(
                                    TempSilence.EXTRA_CALL_BREAK,
                                    true),
                            intent.getBooleanExtra(
                                    TempSilence.EXTRA_LINK_DND,
                                    true),
                            "broadcast", tsSource);
                    String tsNote = intent.getStringExtra(
                            TempSilence.EXTRA_NOTE);
                    if (tsNote != null) {
                        FileLog.i("TempSilence " + tsNote);
                    }
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        // v533: the end reason rides along —
                        // BubbleWindow routes the silence-exit
                        // animation by it (an in-app "cancel"
                        // is receipted by the APP itself, every
                        // other road by SystemUI).
                        bw.onTempSilenceStateChanged(
                                intent.getStringExtra(
                                        TempSilence
                                                .EXTRA_END_REASON));
                        // v529: a fresh DND-linkage activation
                        // gets the same start-animation receipt
                        // the in-app button plays — here, since
                        // the APP UI is not on screen. Source
                        // keeps the two roads from double-playing:
                        // app starts carry no anim flag.
                        if (intent.getBooleanExtra(
                                TempSilence.EXTRA_ANIM, false)
                                && TempSilence.SRC_DND.equals(
                                        tsSource)) {
                            bw.maybePlayDndSilenceAnim();
                        }
                    }
                    return;
                }
                // v525: the system DND state changed (any
                // source — quick settings, a schedule, our own
                // silence starting/ending). Log the new filter
                // and let BubbleWindow flush whatever a DND-off
                // un-queues.
                if (android.app.NotificationManager
                        .ACTION_INTERRUPTION_FILTER_CHANGED.equals(
                                intent.getAction())) {
                    try {
                        android.app.NotificationManager nm =
                                (android.app.NotificationManager)
                                        context.getSystemService(
                                                Context
                                                        .NOTIFICATION_SERVICE);
                        if (nm != null) {
                            FileLog.i("TempSilence dnd filter="
                                    + nm.getCurrentInterruptionFilter()
                                    + " timed="
                                    + TempSilence.isActive());
                        }
                    } catch (Throwable ignored) {
                    }
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onDndChanged();
                    }
                    return;
                }
                // v427: push-cancel diagnostic from the listener
                // service — the listener's own FileLog lines never
                // reach the log the user sends, so the result is
                // forwarded here (SystemUI process) to be visible.
                // v575: App 收纳/时光机页点行打开——转给
                // BubbleWindow 走面板同款流程（按 key 找条目）。
                if (NotificationService.ACTION_LIGHT_OPEN.equals(
                        intent.getAction())) {
                    BubbleWindow.getInstance().lightOpenByKey(
                            intent.getStringExtra("key"));
                    return;
                }
                if (NotificationService.ACTION_LIGHT_RECALL_OPEN
                        .equals(intent.getAction())) {
                    BubbleWindow.getInstance()
                            .lightRecallOpenByKey(
                                    intent.getStringExtra("key"));
                    return;
                }
                if (NotificationService.ACTION_CANCEL_DIAG.equals(
                        intent.getAction())) {
                    FileLog.i("CancelDiag key=" + intent.getStringExtra("key")
                            + " stillActive=" + intent.getBooleanExtra(
                                    "stillActive", true)
                            + " pkg=" + intent.getStringExtra("pkg")
                            + " tag=" + intent.getStringExtra("tag")
                            + " id=" + intent.getIntExtra("id", -1));
                    return;
                }
                // v259: APP feature switch flipped — update the
                // live flag at once, no restart needed.
                if (NotificationService.ACTION_FEATURE_TOGGLE.equals(
                        intent.getAction())) {
                    String fkey = intent.getStringExtra("key");
                    boolean fenabled = intent.getBooleanExtra("enabled", true);
                    FeatureFlags.set(fkey, fenabled);
                    // v723: 气泡提示音整个取消——bubbleSoundId /
                    // bubbleSoundCustom 的字符串开关通道随之
                    // 摘除（设置页已无此功能，广播不会再来）。
                    // v262: scroll switch flips apply at once.
                    if ("scroll".equals(fkey)) {
                        BubbleWindow.getInstance().refreshLyricsScroll();
                    }
                    // v539: 回看胶囊关掉时立即清栈收把手（开着
                    // 时不用做什么——入栈发生在划掉的那一刻）。
                    if ("recallCapsule".equals(fkey) && !fenabled) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onRecallCapsuleDisabled();
                        }
                    }
                    // v564: 轻气泡设计模式翻动——SystemUI 侧
                    // 立即换挡（开：小签按栈刷新；关：面板与
                    // 小签立即收、音乐状态清）。
                    if ("lightMode".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLightModeChanged(fenabled);
                        }
                    }
                    // v572: 轻气泡黑/白模式翻动——小签与面板
                    // 立即按新皮重画。
                    if ("lightPanelWhite".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLightPanelThemeChanged();
                        }
                    }
                    // v578: 轻气泡「音乐卡片」开关翻动——关时
                    // 立即清掉面板音乐卡与歌词跟随状态。
                    if ("lightMusicCard".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLightMusicCardChanged(fenabled);
                        }
                    }
                    // v591: 边缘发光开关翻动——refresh 里
                    // 同步光晕窗口的挂/撤。
                    if ("lightDotGlow".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.refreshLightDot();
                        }
                    }
                    // v596: 常亮开关翻动——refresh 里按常显
                    // 口径重判小签显隐（v597 定正：常亮 =
                    // 一直显示，呼吸不变）。
                    if ("lightDotSteady".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.refreshLightDot();
                        }
                    }
                    // v600: AI 三个开关翻动——开则立即按当前
                    // 收纳栈请求一次分析，关总开关则清掉摘
                    // 要与标签。
                    if ("aiEnabled".equals(fkey)
                            || "aiSummary".equals(fkey)
                            || "aiTags".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onAiSettingsChanged();
                        }
                    }
                    // v601: 信息卡片总开关翻动——关掉时
                    // BubbleWindow 清卡重建面板。
                    if ("infoCards".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onInfoCardsChanged();
                        }
                    }
                    // v564: 小签位置是字符串——设置页 chips /
                    // 拖动落盘回推都借这条广播带 pos extra。
                    if ("lightDotPos".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.lightDotPos =
                                    FeatureFlags
                                            .parseLightDotPos(pos);
                            // v666: 自定义高度同行（拖动
                            // 自由停放 / 设置页点档位清零）。
                            String yf = intent
                                    .getStringExtra("yfrac");
                            if (yf != null) {
                                FeatureFlags.lightDotY = yf;
                            }
                            FileLog.i("Light pos -> "
                                    + FeatureFlags.lightDotPos);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.refreshLightDot();
                            }
                        }
                    }
                    // v701: 摘要显示三档是字符串——设置页
                    // chips 借这条广播带 show extra，
                    // SystemUI 即时换档（切到 never 时正
                    // 在闪的摘要由 onAiSettingsChanged 收
                    // 掉）。
                    if ("aiSummaryShow".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.aiSummaryShow =
                                    FeatureFlags
                                            .parseAiSummaryShow(
                                                    show);
                            FileLog.i("Light aiSummaryShow -> "
                                    + FeatureFlags
                                            .aiSummaryShow);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onAiSettingsChanged();
                            }
                        }
                    }
                    // v706: 细条长度是数字字符串——设置页
                    // 滑条借这条广播带 len extra，SystemUI
                    // 即时按新长度重排呼吸灯。
                    if ("lightSlimLen".equals(fkey)) {
                        String len = intent.getStringExtra(
                                "len");
                        if (len != null) {
                            FeatureFlags.lightSlimLen =
                                    FeatureFlags
                                            .parseLightSlimLen(
                                                    len);
                            FileLog.i("Light slimLen -> "
                                    + FeatureFlags
                                            .lightSlimLen);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.refreshLightDot();
                            }
                        }
                    }
                    // v567: 面板外观是打包字符串——设置页滑条
                    // 借这条广播带 style extra，SystemUI 侧更
                    // 新静态值，下次开面板按新外观建。
                    if ("lightPanelStyle".equals(fkey)) {
                        String style = intent.getStringExtra(
                                "style");
                        if (style != null) {
                            FeatureFlags.lightPanelStyle =
                                    FeatureFlags
                                            .parseLightPanelStyle(
                                                    style);
                            FileLog.i("Light style -> "
                                    + FeatureFlags
                                            .lightPanelStyle);
                        }
                    }
                    // v595: 呼吸灯颜色是字符串——设置页色点
                    // 借这条广播带 color extra，SystemUI 立
                    // 即给小签与光晕换色。
                    if ("lightDotColor".equals(fkey)) {
                        String cid = intent.getStringExtra(
                                "color");
                        if (cid != null) {
                            FeatureFlags.lightDotColor =
                                    FeatureFlags
                                            .parseLightDotColor(
                                                    cid);
                            FileLog.i("Light dotColor -> "
                                    + FeatureFlags
                                            .lightDotColor);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onLightDotColorChanged();
                            }
                        }
                    }
                    // v557: 长按菜单开关关掉——正开着的菜单立即
                    // 硬摘。旧版漏了这个分支：关开关只改标志位，
                    // 开着的全屏菜单没人收，会一直赖着吃触摸。
                    if ("longPressMenu".equals(fkey) && !fenabled) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLongPressMenuDisabled();
                        }
                    }
                    // v557: 通知气泡总开关关掉——全屏浮层
                    // （长按菜单）一并收掉。
                    if ("notif".equals(fkey) && !fenabled) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onNotifMasterDisabled();
                        }
                    }
                    // v555: 关键词词表不是布尔开关——设置页
                    // 改词表时借这条广播带 words extra 过来，
                    // SystemUI 立刻换上新词表（同 recallTtlMin
                    // 的路子）。
                    if ("filterWords".equals(fkey)) {
                        String words = intent.getStringExtra("words");
                        if (words != null) {
                            FeatureFlags.filterWords = words;
                            FileLog.i("FilterWords -> "
                                    + FeatureFlags.filterWordList()
                                            .size() + " words");
                        }
                    }
                    // v543: 回看保留时长不是布尔开关——设置页
                    // 改时长时借这条广播带 int extra 过来，
                    // SystemUI 立刻换上新值并按新值重排栈的
                    // 到期定时器（同 bubbleSoundId 的路子）。
                    if ("recallTtlMin".equals(fkey)) {
                        int mins = intent.getIntExtra("minutes", -1);
                        if (mins > 0) {
                            FeatureFlags.recallTtlMin =
                                    FeatureFlags.clampRecallTtlMin(mins);
                            FileLog.i("RecallTtl -> "
                                    + FeatureFlags.recallTtlMin + " min");
                            BubbleWindow bw = BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onRecallTtlChanged();
                            }
                        }
                    }
                    // v376: callRight flips move an active call
                    // capsule between the dock and the right window.
                    if ("callRight".equals(fkey)) {
                        BubbleWindow.getInstance().onCallRightChanged();
                    }
                    // v443: simCall flips show/hide the fake call
                    // capsule (position preview for the call-height
                    // slider). Only on a live flip; never auto-shown
                    // at startup.
                    if ("simCall".equals(fkey)) {
                        BubbleWindow.getInstance().setSimCall(fenabled);
                    }
                    // v459: simMusic flips show/hide the fake music
                    // capsule (size preview for the music capsule /
                    // card sliders). Same pattern as simCall.
                    if ("simMusic".equals(fkey)) {
                        BubbleWindow.getInstance().setSimMusic(fenabled);
                    }
                    // v459: fanAutoDim flips the fan idle-dim on/off.
                    // Off = fan stays fully opaque, any dim is lifted.
                    if ("fanAutoDim".equals(fkey)) {
                        BubbleWindow.getInstance().setFanAutoDim(fenabled);
                    }
                    // v465: autoTint flips re-tint the capsules that
                    // are already out (icon colour <-> default dark).
                    if ("autoTint".equals(fkey)) {
                        BubbleWindow.getInstance().refreshCapsuleTint();
                    }
                    // v478: 反方向的钟——开关翻动。开着：正在放音乐
                    // 就亮跑马灯；关着：灯灭（正在跑也灭）。
                    if ("musicLed".equals(fkey)) {
                        BubbleWindow.getInstance().setMusicLed(fenabled);
                    }
                    return;
                }
                // v438/v439: APP appearance slider moved — update the
                // live value at once and re-lay out, no restart.
                // One slider only (the fan / whole unit anchor).
                // v442: 同一条广播也带来电高度 callPct——只移右边来电窗，
                // 不重排左边胶囊（onCallPositionChanged）。两个值各管各的，
                // 广播里带哪个就改哪个。
                // v456: 外观细调全家都走这条广播——带哪个改哪个；改了
                // 尺寸/圆角/扇子的，重排整组（onAppearanceChanged，
                // rebuildDock，胶囊按新值重造）；只改来电高度的还是
                // 只移右窗。
                if (NotificationService.ACTION_APPEARANCE.equals(
                        intent.getAction())) {
                    int dockPct = intent.getIntExtra("dockPct", -1);
                    int callPct = intent.getIntExtra("callPct", -1);
                    BubbleWindow bw = BubbleWindow.getInstance();
                    boolean relayout = false;
                    if (dockPct >= 0) {
                        Appearance.setDock(dockPct);
                        relayout = true;
                    }
                    if (intent.hasExtra("cornerRadius")) {
                        Appearance.setCornerRadius(intent.getIntExtra(
                                "cornerRadius", Appearance.DEF_CORNER_RADIUS));
                        relayout = true;
                    }
                    if (intent.hasExtra("capsuleHeight")) {
                        Appearance.setCapsuleHeight(intent.getIntExtra(
                                "capsuleHeight", Appearance.DEF_CAPSULE_HEIGHT));
                        relayout = true;
                    }
                    if (intent.hasExtra("capsuleWidth")) {
                        Appearance.setCapsuleWidth(intent.getIntExtra(
                                "capsuleWidth", Appearance.DEF_CAPSULE_WIDTH));
                        relayout = true;
                    }
                    if (intent.hasExtra("cardWidth")) {
                        Appearance.setCardWidth(intent.getIntExtra(
                                "cardWidth", Appearance.DEF_CARD_WIDTH));
                        relayout = true;
                    }
                    if (intent.hasExtra("cardCornerRadius")) {
                        Appearance.setCardCornerRadius(intent.getIntExtra(
                                "cardCornerRadius",
                                Appearance.DEF_CARD_CORNER_RADIUS));
                        relayout = true;
                    }
                    if (intent.hasExtra("cardMaxRows")) {
                        Appearance.setCardMaxRows(intent.getIntExtra(
                                "cardMaxRows", Appearance.DEF_CARD_MAX_ROWS));
                        relayout = true;
                    }
                    if (intent.hasExtra("fanOverlap")) {
                        Appearance.setFanOverlap(intent.getIntExtra(
                                "fanOverlap", Appearance.DEF_FAN_OVERLAP));
                        relayout = true;
                    }
                    if (intent.hasExtra("fanDirection")) {
                        Appearance.setFanDirection(intent.getIntExtra(
                                "fanDirection", Appearance.DEF_FAN_DIRECTION));
                        relayout = true;
                    }
                    if (intent.hasExtra("callCornerRadius")) {
                        Appearance.setCallCornerRadius(intent.getIntExtra(
                                "callCornerRadius",
                                Appearance.DEF_CALL_CORNER_RADIUS));
                        relayout = true;
                    }
                    if (intent.hasExtra("callCapsuleHeight")) {
                        Appearance.setCallCapsuleHeight(intent.getIntExtra(
                                "callCapsuleHeight",
                                Appearance.DEF_CALL_CAPSULE_HEIGHT));
                        relayout = true;
                    }
                    if (intent.hasExtra("callCapsuleWidth")) {
                        Appearance.setCallCapsuleWidth(intent.getIntExtra(
                                "callCapsuleWidth",
                                Appearance.DEF_CALL_CAPSULE_WIDTH));
                        relayout = true;
                    }
                    if (intent.hasExtra("musicCornerRadius")) {
                        Appearance.setMusicCornerRadius(intent.getIntExtra(
                                "musicCornerRadius",
                                Appearance.DEF_MUSIC_CORNER_RADIUS));
                        relayout = true;
                    }
                    if (intent.hasExtra("musicCapsuleHeight")) {
                        Appearance.setMusicCapsuleHeight(intent.getIntExtra(
                                "musicCapsuleHeight",
                                Appearance.DEF_MUSIC_CAPSULE_HEIGHT));
                        relayout = true;
                    }
                    if (intent.hasExtra("musicCapsuleWidth")) {
                        Appearance.setMusicCapsuleWidth(intent.getIntExtra(
                                "musicCapsuleWidth",
                                Appearance.DEF_MUSIC_CAPSULE_WIDTH));
                        relayout = true;
                    }
                    // v458: 音乐卡片宽 / 圆角（播放卡大小调整）。
                    if (intent.hasExtra("musicCardWidth")) {
                        Appearance.setMusicCardWidth(intent.getIntExtra(
                                "musicCardWidth",
                                Appearance.DEF_MUSIC_CARD_WIDTH));
                        relayout = true;
                    }
                    if (intent.hasExtra("musicCardCornerRadius")) {
                        Appearance.setMusicCardCornerRadius(intent.getIntExtra(
                                "musicCardCornerRadius",
                                Appearance.DEF_MUSIC_CARD_CORNER_RADIUS));
                        relayout = true;
                    }
                    // v462: 音乐卡片比例（60–100%）。
                    if (intent.hasExtra("musicCardScale")) {
                        Appearance.setMusicCardScalePct(intent.getIntExtra(
                                "musicCardScale",
                                Appearance.DEF_MUSIC_CARD_SCALE));
                        relayout = true;
                    }
                    // v484: 展开卡片（普通卡）比例（60–100%）。
                    if (intent.hasExtra("cardScale")) {
                        Appearance.setCardScalePct(intent.getIntExtra(
                                "cardScale",
                                Appearance.DEF_CARD_SCALE));
                        relayout = true;
                    }
                    if (relayout && bw != null) {
                        bw.onAppearanceChanged();
                    }
                    if (callPct >= 0) {
                        Appearance.setCall(callPct);
                        if (bw != null) {
                            bw.onCallPositionChanged();
                        }
                    }
                    return;
                }
                // v471: 打开 App 时恢复本地备份后推一次全量重载（用户
                // 2026-11-23 “改成打开自动加载一次”）。重读
                // FeatureFlags + Appearance（文件优先，没文件读
                // prefs——App 刚把文件值写进 prefs，所以一定读到
                // 恢复后的值），再重排 dock、重着色胶囊，开关和
                // 功能就对上了。Application context 走
                // ActivityThread.currentApplication()（receiver
                // 的 context 是受限的，createPackageContext 会炸）。
                // v504 (2.4.2): a per-app bubble rule changed —
                // reload the rule map at once (same restricted-
                // context dance as ACTION_RELOAD_SETTINGS below).
                if (NotificationService.ACTION_APP_RULES.equals(
                        intent.getAction())) {
                    // v2.4.3: rules ride the intent (flattened
                    // extra) — the live channel; load() from
                    // cross-process prefs can serve a stale map.
                    String flatRules = intent.getStringExtra(
                            AppRules.EXTRA_RULES);
                    if (flatRules != null) {
                        AppRules.applyFlat(flatRules);
                    } else {
                        try {
                            Class<?> at = Class.forName(
                                    "android.app.ActivityThread");
                            java.lang.reflect.Method m =
                                    at.getMethod("currentApplication");
                            android.app.Application app =
                                    (android.app.Application) m.invoke(null);
                            if (app != null) {
                                AppRules.load(app);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    // v507: a rule change also evicts capsules
                    // already on screen for NEVER-ruled apps.
                    try {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.evictNeverRuled();
                        }
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v508: a scene exception changed — same live
                // channel as app rules (flattened extra wins,
                // prefs load is only the fallback).
                if (NotificationService.ACTION_SCENE_EXC.equals(
                        intent.getAction())) {
                    String flatExc = intent.getStringExtra(
                            SceneExceptions.EXTRA_EXC);
                    if (flatExc != null) {
                        SceneExceptions.applyFlat(flatExc);
                    } else {
                        try {
                            Class<?> at = Class.forName(
                                    "android.app.ActivityThread");
                            java.lang.reflect.Method m =
                                    at.getMethod("currentApplication");
                            android.app.Application app =
                                    (android.app.Application) m.invoke(null);
                            if (app != null) {
                                SceneExceptions.load(app);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    return;
                }
                // v535: a per-app sound rule changed — same live
                // channel as scene exceptions (flattened extra
                // wins, prefs load is only the fallback).
                if (NotificationService.ACTION_SOUND_RULES.equals(
                        intent.getAction())) {
                    String flatSound = intent.getStringExtra(
                            SoundRules.EXTRA_RULES);
                    if (flatSound != null) {
                        SoundRules.applyFlat(flatSound);
                    } else {
                        try {
                            Class<?> at = Class.forName(
                                    "android.app.ActivityThread");
                            java.lang.reflect.Method m =
                                    at.getMethod("currentApplication");
                            android.app.Application app =
                                    (android.app.Application) m.invoke(null);
                            if (app != null) {
                                SoundRules.load(app);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    return;
                }
                // v511: the online game list was refreshed —
                // same live channel as scene exceptions.
                if (NotificationService.ACTION_GAME_LIST.equals(
                        intent.getAction())) {
                    String flatGames = intent.getStringExtra(
                            GamePackages.EXTRA_LIST);
                    if (flatGames != null) {
                        GamePackages.applyFlat(flatGames);
                    } else {
                        try {
                            Class<?> at = Class.forName(
                                    "android.app.ActivityThread");
                            java.lang.reflect.Method m =
                                    at.getMethod("currentApplication");
                            android.app.Application app =
                                    (android.app.Application) m.invoke(null);
                            if (app != null) {
                                GamePackages.load(app);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    return;
                }
                if (NotificationService.ACTION_RELOAD_SETTINGS.equals(
                        intent.getAction())) {
                    try {
                        Class<?> at = Class.forName(
                                "android.app.ActivityThread");
                        java.lang.reflect.Method m =
                                at.getMethod("currentApplication");
                        android.app.Application app =
                                (android.app.Application) m.invoke(null);
                        if (app != null) {
                            reloadSettingsFull(app);
                        }
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v171: music progress tick — update the open music
                // card's bar / times / play-pause icon.
                if (NotificationService.ACTION_MUSIC_PROGRESS.equals(
                        intent.getAction())) {
                    String pkey = intent.getStringExtra("key");
                    long pos = intent.getLongExtra("position", 0);
                    long dur = intent.getLongExtra("duration", 0);
                    boolean playing =
                            intent.getBooleanExtra("playing", false);
                    // v174: the real heart-rating state rides the same
                    // tick, so the card's heart reflects whether this
                    // song is actually favorited.
                    boolean favorite =
                            intent.getBooleanExtra("favorite", false);
                    boolean hasFavorite =
                            intent.hasExtra("favorite");
                    BubbleWindow.getInstance().onMusicProgress(
                            pkey, pos, dur, playing, favorite, hasFavorite);
                    // v204: the full state also carries title/artist
                    // — forward them so a manual skip renames the
                    // card at once.
                    String pTitle = intent.getStringExtra("title");
                    String pArtist = intent.getStringExtra("artist");
                    if (pTitle != null || pArtist != null) {
                        BubbleWindow.getInstance().onMusicState(
                                pkey, pTitle, pArtist);
                    }
                    // v218: session album art push — the live
                    // controller's art, sent when it first appears
                    // for a song. Forward it so late art (NetEase)
                    // shows without waiting for a notification
                    // re-post.
                    android.graphics.Bitmap pArt = null;
                    try {
                        pArt = intent.getParcelableExtra("album_art");
                    } catch (Throwable ignored) {
                    }
                    if (pArt != null) {
                        BubbleWindow.getInstance().onMusicArt(
                                pkey, pArt);
                    }
                    return;
                }
                // Live lyric line for a pinned music capsule (v76).
                if (NotificationService.ACTION_LYRIC.equals(
                        intent.getAction())) {
                    String key = intent.getStringExtra("key");
                    String lyrics = intent.getStringExtra("lyrics");
                    String lyricSrc =
                            intent.getStringExtra("lyricSrc");
                    BubbleWindow.getInstance().updateMusicLyric(
                            key, lyrics, lyricSrc);
                    return;
                }
                // Incoming / ongoing call (v103).
                if (NotificationService.ACTION_CALL_RESULT.equals(
                        intent.getAction())) {
                    // v142: diagnostic Toast removed — the toggle
                    // works now, no prompt needed.
                    return;
                }
                if (NotificationService.ACTION_CALL.equals(
                        intent.getAction())) {
                    String state = intent.getStringExtra("call_state");
                    String name = intent.getStringExtra("call_name");
                    String number = intent.getStringExtra("call_number");
                    String callKey = intent.getStringExtra("call_key");
                    android.app.PendingIntent spkOn =
                            intent.getParcelableExtra(
                                    "speaker_on_intent");
                    android.app.PendingIntent spkOff =
                            intent.getParcelableExtra(
                                    "speaker_off_intent");
                    BubbleWindow.getInstance().onCall(
                            state, name, number, callKey,
                            spkOn, spkOff);
                    return;
                }
                // v242: download notification gone — drop its
                // capsule (finished or cancelled).
                if (NotificationService.ACTION_DOWNLOAD_REMOVE.equals(
                        intent.getAction())) {
                    String rkey = intent.getStringExtra("key");
                    BubbleWindow.getInstance()
                            .onNotificationRemoved(rkey);
                    return;
                }
                // v564: music notification gone — the light
                // panel's music card comes down.
                if (NotificationService.ACTION_MUSIC_GONE.equals(
                        intent.getAction())) {
                    String mkey = intent.getStringExtra("key");
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onLightMusicGone(mkey);
                    }
                    return;
                }
                // v600: AI 分析结果（App 进程联网算完广播
                // 回来）——交给 BubbleWindow 存摘要与标签。
                if (NotificationService.ACTION_AI_RESULT.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onAiResult(
                                intent.getStringExtra("sig"),
                                intent.getStringExtra(
                                        "summaryText"),
                                intent.getStringExtra("tagsBlob"),
                                intent.getIntExtra("seq", 0));
                    }
                    return;
                }
                // v693: 概览显隐（启动器进程探针广播回
                // 来）——呼吸灯在最近任务里让位/恢复。
                if (NotificationService.ACTION_OVERVIEW.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        if (intent.getBooleanExtra("shown",
                                false)) {
                            bw.onOverviewShown();
                        } else {
                            bw.onOverviewHidden();
                        }
                    }
                    return;
                }
                // v631: 每日早报（App 进程拉完天气广播
                // 回来）——交给 BubbleWindow 成卡 + 闪。
                if (MorningReceiver.ACTION_REPORT.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onMorningReport(
                                intent.getStringExtra("line"),
                                intent.getStringExtra("body"),
                                intent.getStringExtra("dateStr"),
                                intent.getStringExtra("city"),
                                intent.getStringExtra(
                                        "digestHead"),
                                intent.getStringExtra(
                                        "digestText"),
                                intent.getStringExtra(
                                        "digestChips"),
                                intent.getStringExtra(
                                        "weeklyHead"),
                                intent.getStringExtra(
                                        "weeklyText"),
                                intent.getStringExtra(
                                        "digestStats"),
                                intent.getStringExtra(
                                        "weeklyStats"));
                    }
                    return;
                }
                // v640: AI 管家傍晚主动提醒——边缘药
                // 丸闪一句话（优先级低于摘要、高于早报）。
                if (MorningReceiver.ACTION_NUDGE.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onButlerNudge(
                                intent.getStringExtra("text"));
                    }
                    return;
                }
                // v735: 今日卡实时天气（NS 代拉回送）。
                if (MorningReceiver.ACTION_TODAY_WEATHER
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onTodayWeather(
                                intent.getStringExtra("city"),
                                intent.getStringExtra("cond"),
                                intent.getStringExtra("tmin"),
                                intent.getStringExtra("tmax"),
                                intent.getStringExtra("aqi"),
                                intent.getStringExtra("cur"));
                    }
                    return;
                }
                // v735: 今日一句生成结果回送。
                if (MorningReceiver.ACTION_TODAY_LINE
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onTodayLine(
                                intent.getBooleanExtra("ok",
                                        false),
                                intent.getStringExtra("text"),
                                intent.getBooleanExtra(
                                        "fromSummary", false));
                    }
                    return;
                }
                // v735: 今日一句随机刷新到点——组上下文。
                if (MorningReceiver.ACTION_TODAY_LINE_ASK
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onTodayLineAsk();
                    }
                    return;
                }
                // v645: 识屏 OCR 探针——只记日志验证。
                if (("com.meizu.voiceassistant"
                        + ".ACTION_SEND_CAPTURE_CURRENT_SCREEN")
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onScreenOcrProbe(
                                intent.getStringExtra(
                                        "KEY_APP_NAME"),
                                intent.getStringExtra(
                                        "KEY_OCR_DATA"));
                    }
                    return;
                }
                // v605: 信息卡 AI 兜底/核对结果——交给
                // BubbleWindow 补卡/补时间。
                if (NotificationService.ACTION_AI_INFO_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onAiInfoResult(
                                intent.getStringExtra(
                                        "infoResult"));
                    }
                    return;
                }
                // Live download progress (v95, v98, v99: title
                // carries the percent, "正在下载 45%", text is content).
                if (NotificationService.ACTION_DOWNLOAD.equals(
                        intent.getAction())) {
                    String key = intent.getStringExtra("key");
                    String title = intent.getStringExtra("title");
                    String text = intent.getStringExtra("text");
                    int pct = intent.getIntExtra("pct", -1);
                    boolean completed =
                            intent.getBooleanExtra("completed", false);
                    BubbleWindow.getInstance().updateDownloadProgress(
                            key, title, text, pct, completed);
                    return;
                }
                // v190: the v176 guard is REMOVED. It dropped the
                // broadcast whenever the hook was active, so a
                // notification the hook failed to pop (for any
                // reason) was lost entirely — no fallback. Before
                // the method-1 change the broadcast path popped
                // com.meizu.media.music fine (user 2026-11-20 "没换
                // 通知获取方法前 2.0 也是正常修好了的"); the hook
                // change regressed it. The broadcast is the
                // fallback again: if the hook already popped this
                // key, popCapsule's dedup (same key = update, never
                // a second pop) absorbs the duplicate, so restoring
                // the broadcast cannot double-pop.
                // v311: Amap live navigation (foot/ride) — the
                // hook in the Amap process forwards turn + distance.
                if (NotificationService.ACTION_NAVI_INFO.equals(
                        intent.getAction())) {
                    String bizType = intent.getStringExtra("bizType");
                    String nTitle = intent.getStringExtra("title");
                    String nContent = intent.getStringExtra("content");
                    int nStatus = intent.getIntExtra("status", 0);
                    int nIcon = intent.getIntExtra("icon", 0);
                    // v515: foot label stream's route total
                    // (walked + remaining); absent (0) for ride.
                    int nTotal = intent.getIntExtra(
                            "totalMeters", 0);
                    BubbleWindow.getInstance().onNaviInfo(
                            bizType, nTitle, nContent, nStatus,
                            nIcon, nTotal);
                    return;
                }
                // v312: Amap hook install status — FileLog it so
                // the user can see from BubbleNotify.log whether the
                // hook got into the Amap process at all.
                if (NotificationService.ACTION_NAVI_HOOK_STATUS.equals(
                        intent.getAction())) {
                    String st = intent.getStringExtra("status");
                    String err = intent.getStringExtra("error");
                    try {
                        FileLog.i("NaviHook status=" + st
                                + (err != null ? " error=" + err : ""));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v318 (diagnostic): remaining nav data from the
                // engine's PerfOptimization store — FileLog it so
                // the user can see whether foot/ride populate
                // remainDistance/remainTime and in what format.
                if (NotificationService.ACTION_NAVI_REMAIN.equals(
                        intent.getAction())) {
                    String rd = intent.getStringExtra("remainDistance");
                    String rt = intent.getStringExtra("remainTime");
                    String d = intent.getStringExtra("distance");
                    String ct = intent.getStringExtra("costTime");
                    String src = intent.getStringExtra("src");
                    try {
                        FileLog.i("NaviRemain src=" + src
                                + " remainDistance=" + rd
                                + " remainTime=" + rt
                                + " distance=" + d
                                + " costTime=" + ct);
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v311: Amap navigation ended (its notification was
                // removed) — drop the nav capsule for this type.
                if (NotificationService.ACTION_NAVI_END.equals(
                        intent.getAction())) {
                    String bizType = intent.getStringExtra("bizType");
                    BubbleWindow.getInstance().onNaviEnd(bizType);
                    return;
                }
                // v320: Amap bus live navigation. BUS_INFO (mode A,
                // real-time arrival) and BUS_ROUTE (mode B station
                // list) come from BusNaviHook in the Amap process.
                if (NotificationService.ACTION_BUS_INFO.equals(
                        intent.getAction())) {
                    BubbleWindow.getInstance().onBusInfo(
                            intent.getStringExtra("line"),
                            intent.getStringExtra("station"),
                            intent.getStringExtra("stationLeft"),
                            intent.getStringExtra("arrival"),
                            intent.getStringExtra("busX"),
                            intent.getStringExtra("busY"));
                    return;
                }
                if (NotificationService.ACTION_BUS_ROUTE.equals(
                        intent.getAction())) {
                    BubbleWindow.getInstance().onBusRoute(
                            intent.getStringExtra("busname"),
                            intent.getStringExtra("direction"),
                            intent.getStringExtra("startName"),
                            intent.getStringExtra("endName"),
                            intent.getStringExtra("passNames"),
                            intent.getStringExtra("passCoords"));
                    return;
                }
                if (NotificationService.ACTION_BUS_HOOK_STATUS.equals(
                        intent.getAction())) {
                    String st = intent.getStringExtra("status");
                    String err = intent.getStringExtra("error");
                    try {
                        FileLog.i("BusHook status=" + st
                                + (err != null ? " error=" + err : ""));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v322: Amap foot navigation route (compute-it-
                // yourself) — store the polyline and start
                // position tracking.
                if (NotificationService.ACTION_FOOT_ROUTE.equals(
                        intent.getAction())) {
                    BubbleWindow.getInstance().onFootRoute(
                            intent.getIntExtra("totalLength", -1),
                            intent.getIntExtra("totalTime", -1),
                            intent.getStringExtra("points"));
                    return;
                }
                // v322 (diagnostic): foot route JSON structure —
                // FileLog it so the user can report whether the JS
                // route JSON carries a polyline at all.
                if (NotificationService.ACTION_FOOT_DIAG.equals(
                        intent.getAction())) {
                    try {
                        FileLog.i("FootDiag jsonKeys="
                                + intent.getStringExtra("jsonKeys")
                                + " hasPolyline="
                                + intent.getBooleanExtra(
                                        "hasPolyline", false)
                                + " jsonLen="
                                + intent.getIntExtra("jsonLen", -1));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v323: foot route hook install status.
                // v325: detail now lists WHICH hooks installed
                // (jumpFootNavi/startFootNaviPage/onPageCreated).
                if (NotificationService.ACTION_FOOT_HOOK_STATUS.equals(
                        intent.getAction())) {
                    String st = intent.getStringExtra("status");
                    String dt = intent.getStringExtra("detail");
                    try {
                        FileLog.i("FootHook status=" + st
                                + (dt != null ? " detail=" + dt
                                        : ""));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v326 (diagnostic): route details JSON structure
                // — the JSON JS renders as route options + the
                // "路线详情" step list. Log it so the user can
                // report the top-level keys and whether a steps
                // array exists.
                if (NotificationService.ACTION_ROUTE_DIAG.equals(
                        intent.getAction())) {
                    try {
                        FileLog.i("RouteDiag mode="
                                + intent.getStringExtra("mode")
                                + " action="
                                + intent.getStringExtra("action")
                                + " jsonKeys="
                                + intent.getStringExtra("jsonKeys")
                                + " hasSteps="
                                + intent.getBooleanExtra(
                                        "hasSteps", false)
                                + " jsonLen="
                                + intent.getIntExtra("jsonLen", -1));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                // v327: route jump hook install status.
                if (NotificationService.ACTION_ROUTE_HOOK_STATUS
                        .equals(intent.getAction())) {
                    String st = intent.getStringExtra("status");
                    String dt = intent.getStringExtra("detail");
                    try {
                        FileLog.i("RouteHook status=" + st
                                + (dt != null ? " detail=" + dt
                                        : ""));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                String key = intent.getStringExtra("key");
                boolean isMusic = intent.getBooleanExtra("isMusic", false);
                // v194 (smart guard): v190 removed the v176 guard
                // outright, so the hook AND the broadcast both pop
                // the same notification — test app A started
                // double-popping. The content fingerprints in
                // popCapsule do not catch it (the two paths parse
                // title/text differently). Drop the broadcast ONLY
                // when the hook already popped this exact key; if
                // the hook missed it, the broadcast still pops it
                // (the v190 fallback for com.meizu.media.music).
                // v226: music is EXEMPT from this guard. A music
                // notification reuses the SAME key across song
                // changes, so hasNotificationKey is true for
                // every update after the first song — the guard
                // dropped every Flyme song change (the hook never
                // sees Flyme, so the broadcast is its only update
                // path) and the capsule and card only refreshed
                // after a manual dismiss cleared the key.
                // popCapsule already treats a same-key music
                // re-post as an update, never a second pop, so
                // the guard is not needed for music.
                // v309: WeChat/QQ are EXEMPT too (user 2026-11-21).
                // Same conversation reuses the SAME key for every
                // message, so the guard dropped every message after
                // the first — only one capsule ever popped. The
                // popCapsule dedup (v146 key+content) still catches
                // true duplicates.
                String pkg = intent.getStringExtra("pkg");
                boolean isChatApp = "com.tencent.mm".equals(pkg)
                        || "com.tencent.mobileqq".equals(pkg);
                if (!isMusic && !isChatApp && key != null
                        && BubbleWindow.isNotifCollectionHookActive()
                        && BubbleWindow.getInstance()
                                .hasNotificationKey(key)) {
                    return;
                }
                String title = intent.getStringExtra("title");
                String text = intent.getStringExtra("text");
                long postTime = intent.getLongExtra("postTime", 0);
                String lyrics = intent.getStringExtra("lyrics");
                boolean isDownload = intent.getBooleanExtra("isDownload", false);
                // v24: no Bitmap is passed across processes any
                // more (see NotificationService) — the icon is loaded
                // in SystemUI from the package, the way v1 does it.
                // v171: exception — the music album art, downscaled
                // to 128px in the module, rides the broadcast so the
                // music card can show the real cover.
                android.graphics.Bitmap albumArt = null;
                try {
                    albumArt = intent.getParcelableExtra("album_art");
                } catch (Throwable ignored) {
                }
                // v328: push-service delegation (same as the hook
                // path) — when a push service posts on an app's
                // behalf, the key's 2nd field is the real app
                // package. Use it for display so the capsule shows
                // the real app (BOSS直聘) instead of "推送服务".
                // Guards above already ran on the original pkg.
                String displayPkg = pkg;
                if (key != null) {
                    String[] parts = key.split("\\|");
                    if (parts.length >= 2) {
                        String keyPkg = parts[1];
                        if (keyPkg != null && !keyPkg.isEmpty()
                                && !keyPkg.equals(pkg)
                                && isInstalledApp(keyPkg)) {
                            displayPkg = keyPkg;
                        }
                    }
                }
                NotifData data = new NotifData(
                        key, displayPkg, title, text, postTime, null,
                        albumArt, isMusic, lyrics, isDownload);
                // v604: NS 路带来的完整正文（经典侧识别
                // 同轻气泡走 fullText，wei 定）。
                try {
                    data.bigText = intent.getStringExtra(
                            "bigText");
                } catch (Throwable ignored) {
                }
                // v800: NS 路带来的渠道 ID（自家 AI 通知认
                // 亲用，见 BubbleWindow.isOwnAiNotice）。
                try {
                    data.channelId = intent.getStringExtra(
                            "channelId");
                } catch (Throwable ignored) {
                }
                // v239: download percent for the capsule bar.
                try {
                    data.downloadPct = intent.getIntExtra(
                            "download_pct", -1);
                } catch (Throwable ignored) {
                }
                // v143: the tap action for the card's open buttons.
                try {
                    data.contentIntent = intent.getParcelableExtra(
                            "content_intent");
                } catch (Throwable ignored) {
                }
                // v723: 原通知声音 + 撤除标记（OrigSound 回放
                // 用）：NS 只在确实撤除时带 origCancelled=true
                // 并尽量带解析好的声音 Uri。
                try {
                    data.soundUri = intent.getStringExtra(
                            "origSound");
                } catch (Throwable ignored) {
                }
                try {
                    data.origCancelled = intent.getBooleanExtra(
                            "origCancelled", false);
                } catch (Throwable ignored) {
                }
                BubbleWindow.getInstance().onNotification(data);
            }
        };
        // v174: drop any previously registered receiver first, so a
        // re-run of tryInit can never leave two receivers live.
        try {
            if (bubbleReceiver != null && bubbleReceiverContext != null) {
                bubbleReceiverContext.unregisterReceiver(bubbleReceiver);
            }
        } catch (Throwable ignored) {
        }
        bubbleReceiver = receiver;
        bubbleReceiverContext = app;
        // The broadcast comes from our service (another process), so the
        // receiver must be exported. Use the hidden 3-arg registerReceiver
        // with RECEIVER_EXPORTED (flag 2); fall back to the public API.
        try {
            Method m = Context.class.getMethod("registerReceiver",
                    BroadcastReceiver.class, IntentFilter.class, int.class);
            m.invoke(app, receiver, filter, 2);
        } catch (Throwable t) {
            try {
                app.registerReceiver(receiver, filter);
            } catch (Throwable ignored) {
            }
        }
        // v259: read the APP's saved switches so the flags
        // match what the user left them at (defaults are all on).
        FeatureFlags.load(app);
        // v438: read the APP's saved appearance (pop/fan position).
        Appearance.load(app);
        // v504 (2.4.2): read the APP's per-app bubble rules.
        AppRules.load(app);
        // v508: read the APP's scene exception list.
        SceneExceptions.load(app);
        // v535: read the APP's per-app sound rules.
        SoundRules.load(app);
        // v511: read the APP's cached online game list.
        GamePackages.load(app);
        // v525: read the APP's temporary-silence state (a timed
        // silence may still be running across the restart; its
        // end timestamp is all SystemUI needs).
        TempSilence.load(app);
        // v720: 与开关通道收敛——init 的纯 load 读到轻气泡
        // 开时，把 FEATURE_TOGGLE 通道独有的激活
        // （onLightModeChanged）当场补上，不等广播。
        if (FeatureFlags.lightMode) {
            BubbleWindow bw0 = BubbleWindow.getInstance();
            if (bw0 != null) {
                bw0.onLightModeChanged(true);
            }
        }
        // v720: 开机自同步（wei 2026-11-29「重启后变经典、
        // 开一次 App 才恢复」，他猜是启动处理不及时）——
        // 开机头一分钟里镜像文件 / 跨进程 prefs 快照可能
        // 还没就绪，init 这遍 load 可能读到旧值/默认值；
        // 以前只有开 App 时 bootHeal 的重广播能把 SystemUI
        // 拉回真值。这里在进程启动后 20 秒、60 秒各补一
        // 遍与 App 打开时同款的全量重载（reloadSettingsFull，
        // 含激活收敛），让「不开 App 就一直经典」结构上
        // 不可能。tryInit 有 initialized 闸门，每进程只
        // 排一次。
        final android.app.Application selfSyncApp = app;
        android.os.Handler bootHandler = new android.os.Handler(
                android.os.Looper.getMainLooper());
        long[] bootDelays = new long[]{20_000L, 60_000L};
        for (final long delay : bootDelays) {
            bootHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        FileLog.i("Boot self-sync reload");
                        reloadSettingsFull(selfSyncApp);
                    } catch (Throwable ignored) {
                    }
                }
            }, delay);
        }
        log(4, TAG, "flymebobo bubble window ready");
    }

    /** v720: 全量重载 + 应用（ACTION_RELOAD_SETTINGS 广播
     * 与开机自同步共用同一条路，保证两边行为一致）：
     * 重读全部设置，再让 BubbleWindow 按新值重排/重着色，
     * 最后与开关通道收敛——load 读到轻气泡开时补上
     * FEATURE_TOGGLE 独有的 onLightModeChanged 激活。
     * 这一步以前只有拨开关 / 开 App 时 bootHeal 的重广播
     * 才有，纯 load（init / 本广播）从来不跑，是「旗子
     * 是开、激活没跟上」最可能的缺口。 */
    private static void reloadSettingsFull(
            android.app.Application app) {
        if (app == null) {
            return;
        }
        FeatureFlags.load(app);
        Appearance.load(app);
        AppRules.load(app);
        SceneExceptions.load(app);
        SoundRules.load(app);
        GamePackages.load(app);
        // v525: temporary-silence state too,
        // and re-arm its expiry flush.
        TempSilence.load(app);
        BubbleWindow bw = BubbleWindow.getInstance();
        if (bw != null) {
            bw.onAppearanceChanged();
            bw.refreshCapsuleTint();
            bw.onTempSilenceStateChanged();
            // v718: 设置重载顺带清掉过期的概览让位——
            // hidden 边丢失时，重载必须能把呼吸灯救回来。
            bw.onOverviewDownStale("reload");
            // v720: 激活收敛（见方法头注释）。
            if (FeatureFlags.lightMode) {
                bw.onLightModeChanged(true);
            }
        }
    }

    /** v328: true when the package is installed (has an
     * ApplicationInfo), used to validate the real app package
     * parsed out of a push-delegated notification key. */
    private static boolean isInstalledApp(String pkg) {
        if (pkg == null || bubbleReceiverContext == null) {
            return false;
        }
        try {
            bubbleReceiverContext.getPackageManager()
                    .getApplicationInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
