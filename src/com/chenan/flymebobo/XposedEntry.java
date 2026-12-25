package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
            hookAppOnCreate();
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
        } else if ("com.flyme.sceneengine".equals(pkg)) {
            // v955: 瘦身派发线（RobotDispatch）——机器
            // 人工具 dispatch_task_robot 的执行手，只
            // 在场景引擎进程里装一个模块自家广播的极
            // 简接收器，收到就调 AppOperationAction-
            // Ability.Companion.doAppOperation 直发。
            // 无 UI、无分诊、无队列（决策全在 Aicy）。
            log(4, TAG, "flymebobo 2.0 loaded in sceneengine");
            sceneClassLoader = param.getDefaultClassLoader();
            hookAppOnCreateSceneengine();
        } else if ("com.flyme.ai.taskagent".equals(pkg)) {
            // v956: 任务机器人换供血的执行器侧
            // （PredictBrain）——模块首次进驻机器人
            // 进程，只装 predict 替换钩 + 可选录像
            // （默认关）；决策层在 Aicy 进程的
            // RobotBrain，本进程只递问 + 原地改写回读
            // 校验，任何失败 fail-open 原样放行原装
            // predict。
            log(4, TAG, "flymebobo 2.0 loaded in taskagent");
            taskagentClassLoader = param.getDefaultClassLoader();
            hookAppOnCreateTaskagent();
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
        } else if ("android".equals(pkg)) {
            // v1333: 系统框架钩（system_server 的
            // startActivity）——onSystemServerStarting 是正
            // 路；这里是兜底（个别 LSPosed 版本先调
            // onPackageLoaded）。FrameworkStartHook 自带
            // 幂等，两路谁先到都只装一次。
            try {
                FrameworkStartHook.install(this);
            } catch (Throwable t) {
                log(6, TAG, "flymebobo framework hook error", t);
            }
        }
    }

    /** v1333: 系统框架钩的正路——LSPosed 在系统框架作
     * 用域开着时，system_server 启动时调这里（比
     * onPackageLoaded("android") 更早、更稳）。作用域
     * 没开时根本不会调，install 也就不会跑。 */
    @Override
    public void onSystemServerStarting(
            XposedModuleInterface.SystemServerStartingParam param) {
        try {
            FrameworkStartHook.install(this);
        } catch (Throwable t) {
            log(6, TAG, "flymebobo framework hook error", t);
        }
    }

    // v334: QQ音乐 Flyme 版免费听。跟 Amap 一个套路：hook
    // Application.onCreate + 立即从当前 Application 初始化（进程
    // 可能已经跑起来了，onCreate 早过了）。
    private static volatile boolean qqFreeInitialized = false;
    // v620: Aicy 借道（同 QQ 套路：onCreate 钩子 + 立即初始化）。
    private static volatile boolean aicyInitialized = false;
    private static ClassLoader aicyClassLoader;
    // v1364: 微信记账钩子整件撤掉（v1363 勾账单/聊天
    // 记录那条线 wei 2026-12-24 18:55 叫停；记账只
    // 走通知，不再进微信进程）。
    // v955: 瘦身派发线（同套路）。
    private static volatile boolean sceneInitialized = false;
    private static ClassLoader sceneClassLoader;
    // v956: 机器人换供血执行器侧（同套路）。
    private static volatile boolean taskagentInitialized = false;
    private static ClassLoader taskagentClassLoader;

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
        // v991: 语音播报借道腿——Aicy 自己的云端 TTS
        // 播放管线借给轻气泡播报用（类内自判主进程、
        // 锚点认形状，失败回包让 SystemUI 回退系统
        // TTS，见 AicyTts / VoiceAnnouncer）。
        try {
            new AicyTts(this, app, aicyClassLoader).install();
        } catch (Throwable t) {
            log(6, TAG, "AicyTts install failed", t);
        }
        // v928: Agent 换供血 + 借识图（探针 v0.35 验通
        // 后移植；只装 Aicy 主进程，类内自判进程名）。
        try {
            new AgentSwap(this, app, aicyClassLoader)
                    .install();
        } catch (Throwable t) {
            log(6, TAG, "AgentSwap install failed", t);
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

    // v955: 瘦身派发线装机（同 Aicy 套路：onCreate
    // 钩子 + 立即初始化）。
    private void hookAppOnCreateSceneengine() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    Object thiz = chain.getThisObject();
                    if (thiz instanceof Application) {
                        tryInitSceneengine((Application) thiz);
                    }
                    return result;
                }
            });
            tryInitSceneengineNow();
        } catch (Throwable t) {
            log(6, TAG, "sceneengine onCreate hook failed", t);
        }
    }

    private void tryInitSceneengine(Application app) {
        if (sceneInitialized) {
            return;
        }
        sceneInitialized = true;
        try {
            new RobotDispatch(this, app, sceneClassLoader)
                    .install();
        } catch (Throwable t) {
            log(6, TAG, "RobotDispatch install failed", t);
        }
    }

    private void tryInitSceneengineNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                tryInitSceneengine((Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    // v956: 机器人换供血执行器侧装机（同 Aicy 套
    // 路：onCreate 钩子 + 立即初始化）。PredictBrain
    // 类内自判主进程（机器人本体可能分主/辅进程，
    // 只认主进程）。
    private void hookAppOnCreateTaskagent() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    Object thiz = chain.getThisObject();
                    if (thiz instanceof Application) {
                        tryInitTaskagent((Application) thiz);
                    }
                    return result;
                }
            });
            tryInitTaskagentNow();
        } catch (Throwable t) {
            log(6, TAG, "taskagent onCreate hook failed", t);
        }
    }

    private void tryInitTaskagent(Application app) {
        if (taskagentInitialized) {
            return;
        }
        taskagentInitialized = true;
        try {
            new PredictBrain(this, app, taskagentClassLoader)
                    .install();
        } catch (Throwable t) {
            log(6, TAG, "PredictBrain install failed", t);
        }
    }

    private void tryInitTaskagentNow() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                tryInitTaskagent((Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    // v693: 启动器概览探针（同 Aicy 套路：onCreate 钩
    // 子 + 立即初始化）。
    private static volatile boolean launcherInitialized = false;
    private static ClassLoader launcherClassLoader;
    private static Application launcherApp;
    // v1101: 探针状态留底（供状态查询直读）——最近
    // 一次探针回调报的显隐（边沿派生，null = 还没
    // 报过）与最近碰过的 RecentsView 实例弱引用
    // （实例方法钩子的 thisObject）。查询回话时先
    // 读实例实时可见性（边丢了它也是对的），实例
    // 不在才退回留底值，两样都没有就不回话。
    private static volatile Boolean launcherOverviewState;
    private static volatile
            java.lang.ref.WeakReference<Object>
                    launcherRecentsViewRef;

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
                            // v1101: 留实例弱引用供状态直读。
                            stashRecentsView(chain.getThisObject());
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
                            // v1101: 留实例弱引用供状态直读。
                            stashRecentsView(chain.getThisObject());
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
                            // v1101: 留实例弱引用供状态直读。
                            stashRecentsView(thiz);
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
        // v1101: 状态查询接收器（场景引擎问、探针
        // 答）——与探针同装，失败只丢这条腿。
        registerOverviewQueryReceiver(app);
        // v1102: 状态机切换面发现+钩挂（新主信号
        // 源）——全程 fail-open，钩不到不影响上面
        // 四探针与查询腿的既有行为。
        tryHookOverviewStateMachine(cl);
    }

    /** v1101: 留 RecentsView 实例弱引用（类名核对
     * 后才留，子类/同名异物不认）。 */
    private static void stashRecentsView(Object thiz) {
        try {
            if (thiz != null && thiz.getClass().getName()
                    .equals("com.android.quickstep.views"
                            + ".RecentsView")) {
                launcherRecentsViewRef =
                        new java.lang.ref.WeakReference<>(
                                thiz);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1101: 状态查询接收器——场景引擎在「顶层是
     * 启动器、在场未判退」时广播来问（ACTION_OVER-
     * VIEW_QUERY），本接收器读 RecentsView 当前状
     * 态回话。注册口径与 SystemUI 侧的大接收器一
     * 致（隐藏 3 参 + RECEIVER_EXPORTED，广播来自
     * 另一进程）。 */
    private static void registerOverviewQueryReceiver(
            final Application app) {
        try {
            android.content.BroadcastReceiver qr =
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(
                                android.content.Context context,
                                android.content.Intent intent) {
                            answerOverviewStateQuery();
                        }
                    };
            IntentFilter filter = new IntentFilter(
                    NotificationService.ACTION_OVERVIEW_QUERY);
            try {
                Method m = Context.class.getMethod(
                        "registerReceiver",
                        android.content.BroadcastReceiver.class,
                        IntentFilter.class, int.class);
                m.invoke(app, qr, filter, 2);
            } catch (Throwable t) {
                app.registerReceiver(qr, filter);
            }
            FileLog.i("OverviewLauncherHook: query receiver on");
        } catch (Throwable t) {
            FileLog.i("OverviewLauncherHook: query receiver"
                    + " failed: " + t);
        }
    }

    /** v1101: 答查询——先读 RecentsView 实例的实时
     * 可见性（visibility + isShown，边沿丢了它也
     * 是现行状态）；实例不在（弱引用已回收/还没碰
     * 过）才退回边沿留底值；两样都没有就不回话
     * （场景引擎那边读不到就不下结论，fail-open）。
     * 回话走 ACTION_OVERVIEW 带 state_reply=true，
     * 与边沿广播分开，日志留一行供对账。 */
    private static void answerOverviewStateQuery() {
        try {
            // v1102: 状态机发现中继一次性补发——发现
            // 时那一发广播 NS 未必在听（监听服务连接
            // 时序不定），查询能流过来说明守卫活着、
            // 跨进程链路通，借这次往返把发现结果再送
            // 一遍，提高 wei 导出日志里能看到
            // 「OverviewSM relay」的命中率。
            if (!overviewSmRelayResent
                    && overviewSmArmedSummary != null) {
                overviewSmRelayResent = true;
                sendOverviewSmDiscoveryRelay();
            }
            Boolean state = null;
            java.lang.ref.WeakReference<Object> ref =
                    launcherRecentsViewRef;
            Object v = ref == null ? null : ref.get();
            if (v instanceof android.view.View) {
                android.view.View rv = (android.view.View) v;
                state = rv.getVisibility()
                                == android.view.View.VISIBLE
                        && rv.isShown();
            }
            if (state == null) {
                state = launcherOverviewState;
            }
            if (state == null) {
                FileLog.i("OverviewLauncherHook: state query"
                        + " -> unknown (no reply)");
                return;
            }
            Application app = launcherApp;
            if (app == null) {
                return;
            }
            android.content.Intent intent =
                    new android.content.Intent(
                            NotificationService.ACTION_OVERVIEW);
            intent.putExtra("shown", state.booleanValue());
            intent.putExtra("state_reply", true);
            app.sendBroadcast(intent);
            FileLog.i("OverviewLauncherHook: state query -> "
                    + state);
        } catch (Throwable ignored) {
        }
    }

    private static void sendOverviewBroadcast(boolean shown) {
        // v1101: 边沿同时留底，供状态查询在实例读不
        // 到时退回这个最近已知值。
        launcherOverviewState = shown;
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

    // ---------------------------------------------------------------
    // v1102: 启动器状态机钩子（overview 恢复换方法——
    // wei 2026-12-07 01:22 验 v1101 判「还是不行，
    // 换方法吧」）。思路：Flyme 桌面是 Quickstep 系，
    // 桌面/最近任务是同一个 Launcher 状态机里的两个
    // 状态（NORMAL ↔ OVERVIEW），状态切换是启动器
    // 自己的核心事件、即时且确切——钩住状态机切换
    // 面，就不必再靠 RecentsView 可见性猜进出。
    //
    // 发现纪律（与全模块锚点纪律一致）：类名/方法名
    // 只作候选提示，命中必须过形状验证；全程
    // FAIL-OPEN——任一面钩不到就跳过，全落空时
    // v1101 的腿（探针边+状态直读+应用对账+息屏）
    // 原样兜底，不许比 v1101 更差。
    //
    // 候选面：
    //  A. 状态类（常量持有类）：候选名 LauncherState
    //     一族。形状验证 = 本类有 ≥3 个 public static
    //     自引用常量字段（NORMAL/OVERVIEW/ALL_APPS
    //     这类单例），且其中有名为 OVERVIEW 的（死
    //     字符串锚）——拿到 OVERVIEW 单例实例作身份
    //     比对基准，并留全部常量字段供反查原始名。
    //  B. 状态管理器切换面：候选名 StateManager /
    //     BaseStateManager / QuickstepStateManager。
    //     形状验证 = 声明方法里名为 goToState（提示）
    //     且首参类型是状态型（可接 A 的状态类、类名
    //     带 State、非 Object）的方法——沿继承链收
    //     齐重载逐个钩。钩子里读首参（目标状态），
    //     与 OVERVIEW 单例身份比对定进出，原始名靠
    //     A 的常量字段反查（身份命中哪个字段就是
    //     哪个名，反查不到退回简单类名）。
    //  C. RecentsView 概览回调面：沿 RecentsView 继
    //     承链扫名字带 Overview 且带 Shown/Hidden、
    //     返回 void 的方法（onOverviewShown /
    //     onOverviewHidden 一类），命中即钩，原始
    //     名记方法名。
    // 任一面命中即用（可多面并存，边在场景引擎侧幂
    // 等合流）；命中清单经 ACTION_OVERVIEW_RELAY
    // 中继给 App 进程落「OverviewSM relay armed=…」
    // （本进程 FileLog 在导出日志里缺席，见 NS 侧
    // 常量注释）。
    private static volatile boolean overviewSmHookTried;
    /** OVERVIEW 常量单例（身份比对基准）。 */
    private static volatile Object overviewSmOverviewInstance;
    /** 状态类全部自引用常量字段（反查原始名）。 */
    private static volatile Field[] overviewSmStateFields;
    /** 发现结果摘要（statemanager xN / recentscb
     * xN / none），供中继与补发。 */
    private static volatile String overviewSmArmedSummary;
    /** 发现中继补发标记（见 answerOverviewState-
     * Query 里的补发说明）。 */
    private static volatile boolean overviewSmRelayResent;

    private void tryHookOverviewStateMachine(
            ClassLoader cl) {
        if (overviewSmHookTried) {
            return;
        }
        overviewSmHookTried = true;
        List<String> armed = new ArrayList<>();
        try {
            // ---- A. 状态类发现（形状锚） ----
            Class<?> stateCls = null;
            Object overviewInst = null;
            List<Field> constFields = null;
            String[] stateCandidates = {
                    "com.android.launcher3.LauncherState",
                    "com.android.launcher3.statemanager"
                            + ".LauncherState",
                    "com.android.quickstep.LauncherState",
            };
            for (String name : stateCandidates) {
                try {
                    Class<?> c = Class.forName(name,
                            false, cl);
                    List<Field> self = new ArrayList<>();
                    Object ov = null;
                    for (Field f : c.getFields()) {
                        if (!Modifier.isStatic(
                                f.getModifiers())) {
                            continue;
                        }
                        Class<?> ft = f.getType();
                        // 自引用常量：字段类型与状态类
                        // 本身互为可赋值（实际即同类；
                        // 宽松写法容忍 Flyme 把常量声
                        // 明在基类/子类上的变形）。
                        if (!c.isAssignableFrom(ft)
                                && !ft.isAssignableFrom(c)) {
                            continue;
                        }
                        self.add(f);
                        if ("OVERVIEW".equals(f.getName())) {
                            try {
                                ov = f.get(null);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    if (self.size() >= 3 && ov != null) {
                        stateCls = c;
                        overviewInst = ov;
                        constFields = self;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (stateCls != null) {
                overviewSmOverviewInstance = overviewInst;
                overviewSmStateFields = constFields
                        .toArray(new Field[0]);
                // ---- B. 状态管理器 goToState 面 ----
                String[] mgrCandidates = {
                        "com.android.launcher3.statemanager"
                                + ".StateManager",
                        "com.android.launcher3.statemanager"
                                + ".BaseStateManager",
                        "com.android.launcher3.uioverrides"
                                + ".QuickstepStateManager",
                };
                int hooked = 0;
                Set<Method> seen = new HashSet<>();
                for (String mn : mgrCandidates) {
                    try {
                        Class<?> mc = Class.forName(mn,
                                false, cl);
                        for (Class<?> k = mc;
                                k != null
                                        && k != Object.class;
                                k = k.getSuperclass()) {
                            for (Method m
                                    : k.getDeclaredMethods()) {
                                if (!"goToState".equals(
                                        m.getName())) {
                                    continue;
                                }
                                Class<?>[] ps =
                                        m.getParameterTypes();
                                if (ps.length < 1) {
                                    continue;
                                }
                                Class<?> p0 = ps[0];
                                // 形状验证：首参是状态型
                                // （泛型擦除后多为状态基
                                // 类）——能接状态类、类名
                                // 带 State、且非 Object。
                                if (p0 == Object.class
                                        || !p0
                                                .isAssignableFrom(
                                                        stateCls)
                                        || !p0.getName()
                                                .contains(
                                                        "State")) {
                                    continue;
                                }
                                if (!seen.add(m)) {
                                    continue;
                                }
                                hook(m).intercept(
                                        new XposedInterface
                                                .Hooker() {
                                            @Override
                                            public Object intercept(
                                                    XposedInterface
                                                            .Chain chain)
                                                    throws Throwable {
                                                Object r = chain
                                                        .proceed();
                                                try {
                                                    onOverviewSmState(
                                                            chain.getArg(
                                                                    0));
                                                } catch (
                                                        Throwable ignored) {
                                                }
                                                return r;
                                            }
                                        });
                                hooked++;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (hooked > 0) {
                    armed.add("statemanager x" + hooked);
                }
            }
            // ---- C. RecentsView 概览回调面 ----
            try {
                Class<?> rv = Class.forName(
                        "com.android.quickstep.views"
                                + ".RecentsView",
                        false, cl);
                int hooked = 0;
                Set<Method> seen = new HashSet<>();
                for (Class<?> k = rv;
                        k != null && k != Object.class;
                        k = k.getSuperclass()) {
                    for (Method m : k.getDeclaredMethods()) {
                        String n = m.getName();
                        boolean shownCb = n.contains("Overview")
                                && n.contains("Shown");
                        boolean hiddenCb = n.contains("Overview")
                                && n.contains("Hidden");
                        if (!shownCb && !hiddenCb) {
                            continue;
                        }
                        if (m.getReturnType() != void.class) {
                            continue;
                        }
                        if (!seen.add(m)) {
                            continue;
                        }
                        final boolean shown = shownCb;
                        final String raw = n;
                        hook(m).intercept(
                                new XposedInterface.Hooker() {
                                    @Override
                                    public Object intercept(
                                            XposedInterface.Chain chain)
                                            throws Throwable {
                                        Object r = chain.proceed();
                                        try {
                                            sendOverviewSmBroadcast(
                                                    shown, raw);
                                        } catch (Throwable ignored) {
                                        }
                                        return r;
                                    }
                                });
                        hooked++;
                    }
                }
                if (hooked > 0) {
                    armed.add("recentscb x" + hooked);
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
        overviewSmArmedSummary = armed.isEmpty()
                ? "none"
                : String.join(" ", armed);
        FileLog.i("OverviewSM hook: armed="
                + overviewSmArmedSummary);
        sendOverviewSmDiscoveryRelay();
    }

    /** v1102: 状态机切换命中——目标状态与 OVERVIEW
     * 单例身份比对定进出；原始状态名靠常量字段反
     * 查（命中的字段名即原始名，如 NORMAL /
     * OVERVIEW / ALL_APPS），反查不到退回目标的简
     * 单类名。 */
    private static void onOverviewSmState(Object target) {
        try {
            if (target == null) {
                return;
            }
            boolean toOv = target
                    == overviewSmOverviewInstance;
            String raw = overviewSmStateName(target);
            if (raw == null) {
                raw = toOv ? "OVERVIEW"
                        : target.getClass().getSimpleName();
            }
            sendOverviewSmBroadcast(toOv, raw);
        } catch (Throwable ignored) {
        }
    }

    /** v1102: 在状态类常量字段里按身份反查原始名。 */
    private static String overviewSmStateName(
            Object target) {
        Field[] fs = overviewSmStateFields;
        if (fs != null) {
            for (Field f : fs) {
                try {
                    if (f.get(null) == target) {
                        return f.getName();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    /** v1102: 状态机边广播——沿用 ACTION_OVERVIEW
     * 通道，带 sm=true 与原始状态名（state），与探
     * 针边沿（无 sm）/状态回执（state_reply）三分。
     * 边同时更新 v1101 的探针留底（它就是一条确切
     * 的概览显隐信号，留底只会更准）。 */
    private static void sendOverviewSmBroadcast(
            boolean shown, String rawState) {
        launcherOverviewState = shown;
        try {
            Application app = launcherApp;
            if (app == null) {
                return;
            }
            android.content.Intent intent =
                    new android.content.Intent(
                            NotificationService.ACTION_OVERVIEW);
            intent.putExtra("shown", shown);
            intent.putExtra("sm", true);
            if (rawState != null) {
                intent.putExtra("state", rawState);
            }
            app.sendBroadcast(intent);
            FileLog.i("OverviewSM edge shown=" + shown
                    + " state=" + rawState);
        } catch (Throwable ignored) {
        }
    }

    /** v1102: 状态机发现结果中继——本进程的
     * FileLog 在导出日志里缺席，改广播给 App 进程
     * 落「OverviewSM relay armed=…」。发现时先发
     * 一发；NS 那时未必在听（监听服务后连），故
     * answerOverviewStateQuery 里还有一次补发
     * （查询能流过来说明守卫活着、链路通，补发命
     * 中率最高）。 */
    private static void sendOverviewSmDiscoveryRelay() {
        try {
            Application app = launcherApp;
            if (app == null) {
                return;
            }
            android.content.Intent intent =
                    new android.content.Intent(
                            NotificationService
                                    .ACTION_OVERVIEW_RELAY);
            intent.setPackage("com.chenan.flymebobo");
            intent.putExtra("kind", "sm");
            intent.putExtra("armed",
                    overviewSmArmedSummary != null
                            ? overviewSmArmedSummary
                            : "unknown");
            app.sendBroadcast(intent);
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

    private void hookAppOnCreate() {
        try {
            Method onCreate = Application.class.getMethod("onCreate");
            hook(onCreate).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object thisObj = chain.getThisObject();
                        if (thisObj instanceof Application) {
                            tryInit((Application) thisObj);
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
        // v909: 记忆本数据源——应用使用情况在本进程
        // 以 SystemUI 特权身份采集（绕开 App 侧的使
        // 用情况访问授权），结果落 /sdcard 文件供 NS
        // prep 读取。失败静默，不影响气泡主链。
        try {
            UsageFacts.kick(app);
        } catch (Throwable ignored) {
        }
        // v1324: 打开 App 时探测深链＋变库（钩启动，
        // 实时触发；TaskStackListener 抓前台包名）。
        try {
            OpenProbeHook.install(app);
        } catch (Throwable t) {
            log(6, TAG, "OpenProbeHook install failed", t);
        }
        IntentFilter filter = new IntentFilter(NotificationService.ACTION_NOTIFY);
        filter.addAction(NotificationService.ACTION_LYRIC);
        filter.addAction(NotificationService.ACTION_DOWNLOAD);
        filter.addAction(NotificationService.ACTION_DOWNLOAD_REMOVE);
        filter.addAction(NotificationService.ACTION_MUSIC_GONE);
        // v1081: 局域网同步远端事件（NS 引擎 → 面板）。
        filter.addAction(NotificationService.ACTION_LANSYNC_REMOTE);
        filter.addAction(NotificationService.ACTION_MUSIC_PROGRESS);
        filter.addAction(NotificationService.ACTION_FEATURE_TOGGLE);
        filter.addAction(VoiceAnnouncer.ACTION_VOICE_TEST);
        // v1154: 自带 Key 通道音色试听（音色名单页发
        // 来，转 VoiceAnnouncer 直走自带 Key 腿）。
        filter.addAction(
                VoiceAnnouncer.ACTION_OWNKEY_TTS_TEST);
        // v1156: 主设备借道抓取服务（App 进程
        // PrimaryTts 替副设备合成时发来，转
        // VoiceAnnouncer 只合成不播放、PCM 落盘
        // 回执）。
        filter.addAction(
                VoiceAnnouncer.ACTION_PRIMARY_TTS_ASK);
        // v1138: 到家提醒边沿检查（App 进程位置采样
        // 节拍戳来，转 VoiceAnnouncer 查到家翻转）。
        filter.addAction(
                VoiceAnnouncer.ACTION_HOME_REMIND_CHECK);
        // v1174: 测试到家提醒（MainActivity 按钮发
        // 来）——与真实边沿同在本侧交付（播报一
        // 个道：交付只在 SystemUI 进程发生）。
        filter.addAction(
                VoiceAnnouncer.ACTION_HOME_REMIND_TEST);
        // v1178: 发声通道全盘测试（MainActivity
        // 「发声测试」各钮发来）——转 BubbleWindow
        // 按通道走各自生产入口，出声仍只在本进程。
        filter.addAction(
                VoiceAnnouncer
                        .ACTION_VOICE_CHANNEL_TEST);
        filter.addAction(NotificationService.ACTION_AI_RESULT);
        // v1096: 验证码 AI 兜底结果（NS 执行完回
        // BW 落码，onVcodeAiResult）。
        filter.addAction(NotificationService.ACTION_VCODE_AI_RESULT);
        // v1304: 码/号 AI 校对结果（NS 校对完回 BW
        // 落纠正/撤卡，onInfoProofreadResult）。
        filter.addAction(NotificationService.ACTION_INFO_PROOFREAD_RESULT);
        filter.addAction(
                NotificationService.ACTION_TAG_TABLE_CLEAR);
        // v1061: 借道异常主动提醒（BorrowAlert 评估
        // 后推来的级别/文案/闪请）——转 BubbleWindow
        // 显示告知条 + 异常闪。
        filter.addAction(
                NotificationService.ACTION_BORROW_ALERT);
        filter.addAction(NotificationService.ACTION_OVERVIEW);
        filter.addAction(
                NotificationService.ACTION_AI_INFO_RESULT);
        filter.addAction(
                NotificationService.ACTION_MANUAL_RESULT);
        // v914: 手动识别腿信号（来源标换标用）。
        filter.addAction(
                NotificationService.ACTION_MANUAL_LEG);
        filter.addAction(
                NotificationService.ACTION_MANUAL_TEXT);
        filter.addAction(
                NotificationService.ACTION_CLIPBOARD_TEXT);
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
        filter.addAction(
                MorningReceiver.ACTION_DIGEST_REPORT);
        // v1246: 待办变了就重刷面板（本地识别到即挂、
        // AI 确认后即留/即撤的即时性就靠这一跳）。
        filter.addAction(
                MorningReceiver.ACTION_TODO_CHANGED);
        // v1367: 推荐卡队变了就重刷面板（补批新卡到了
        // 当场换，不等下次开面板）。
        filter.addAction(
                MorningReceiver.ACTION_RECO_CHANGED);
        filter.addAction(MorningReceiver.ACTION_NUDGE);
        // v1141: 下班提前提醒（只闪不语音）。
        filter.addAction(MorningReceiver.ACTION_WORKOFF);
        // v1143: 心语引擎场景闪送 + 陌生来电黄页。
        filter.addAction(MorningReceiver.ACTION_SCENE);
        // v1257: 票务倒数播报（只念不闪）。
        filter.addAction(
                MorningReceiver.ACTION_TICKET_COUNTDOWN);
        // v1268: 通知播报润色回程（NS 写的润色句或
        // 本地句，BubbleWindow.onNotifPolished 收）。
        filter.addAction(
                MorningReceiver.ACTION_NOTIF_POLISHED);
        // v1262: 天气预报播报（只念不闪，走
        // NODE_MORNING）。
        filter.addAction(
                MorningReceiver.ACTION_WX_FORECAST);
        filter.addAction(MorningReceiver.ACTION_CALLERID);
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
        filter.addAction(NotificationService.ACTION_LIGHT_PANEL_OPEN);
        filter.addAction(NotificationService.ACTION_APP_RULES);
        filter.addAction(NotificationService.ACTION_SCENE_EXC);
        filter.addAction(NotificationService.ACTION_SOUND_RULES);
        filter.addAction(NotificationService.ACTION_GAME_LIST);
        // v471: 打开 App 时恢复本地备份后推一次全量重载（见
        // ACTION_RELOAD_SETTINGS）。
        filter.addAction(NotificationService.ACTION_RELOAD_SETTINGS);
        // v427: push-cancel diagnostic from the listener service
        // (see ACTION_CANCEL_DIAG) — log it in SystemUI so it
        // lands in the log the user sends.
        filter.addAction(NotificationService.ACTION_CANCEL_DIAG);
        // v620: Aicy 进程的侦察日志（其 FileLog 不落盘）。
        filter.addAction(AicyBorrow.ACTION_AICY_LOG);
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
                        // v564: unlocked — the light dot may
                        // show again too.
                        bw.refreshLightDot();
                    }
                    // v1005: 每日一查 BizToken 存货
                    // （内部按日期去重，一天一次；
                    // 语音关或存货新鲜只记一行）。
                    VoiceAnnouncer
                            .onUserPresentDailyCheck(
                                    context);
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
                // v914: 手动识别腿信号——忙碌药丸来源
                // 标即时挂/换（借道转付费时换标）。
                if (NotificationService.ACTION_MANUAL_LEG
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onManualLeg(
                                intent.getStringExtra("reqId"),
                                intent.getStringExtra("leg"));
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
                // v1291: 剪切板识别——App 回前台读到
                // 剪切板内容发来；本地预检同一套（信
                // 息卡＋取码），认出才走 onScreenOcrText
                // 落卡，没认出静默丢弃（不弹药丸、不托
                // AI，避免每次回前台都认一次）。
                if (NotificationService.ACTION_CLIPBOARD_TEXT
                        .equals(intent.getAction())) {
                    BubbleWindow bw =
                            BubbleWindow.getInstance();
                    if (bw != null) {
                        String t = intent.getStringExtra(
                                "text");
                        if (t != null && !t.trim().isEmpty()) {
                            boolean hit = false;
                            try {
                                if (InfoParse.tryParse(
                                        "screen", "", t,
                                        System.currentTimeMillis())
                                        != null) {
                                    hit = true;
                                }
                            } catch (Throwable ignored) {
                            }
                            if (!hit) {
                                try {
                                    if (BubbleWindow
                                            .extractCode("", t)
                                            != null) {
                                        hit = true;
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                            if (hit) {
                                bw.onScreenOcrText(
                                        "clipboard", t);
                            }
                        }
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
                if (NotificationService.ACTION_LIGHT_PANEL_OPEN
                        .equals(intent.getAction())) {
                    BubbleWindow.getInstance()
                            .lightOpenPanelFromApp(
                                    intent.getBooleanExtra(
                                            "recall", false));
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
                    // v564: 轻气泡设计模式翻动——SystemUI 侧
                    // 立即换挡（开：小签按栈刷新；关：面板与
                    // 小签立即收、音乐状态清）。
                    if ("lightMode".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLightModeChanged(FeatureFlags.lightMode);
                        }
                    }
                    // v1243: 实时天气背景开关翻动——面板
                    // 侧已与 App 解绑（wei 定）：广播只
                    // 改静态活值（药丸等消费点），面板开
                    // 着不再当场重建；面板下次打开时重读
                    // 存档快照再画。onInfoWxBgChanged 保留
                    // 备用，不再由广播触发。
                    if ("infoWxBg".equals(fkey)) {
                        FileLog.i("Light infoWxBg -> "
                                + (fenabled ? "on" : "off")
                                + " (panel re-reads on next"
                                + " open, v1243)");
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
                    // v596: 常亮开关翻动——refresh 里按常显
                    // 口径重判小签显隐（v597 定正：常亮 =
                    // 一直显示，呼吸不变）。
                    if ("lightDotSteady".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.refreshLightDot();
                        }
                    }
                    // v876: 呼吸灯形态翻动（细边 ⇄ 小签）
                    // ——FeatureFlags.set 已在上面统一置
                    // 位，这里喊 BubbleWindow 当场重排：
                    // 签尺寸/圆角/药丸间距/触摸扩区在
                    // applyLightDotPos 里按 lightSlimDot
                    // 分流、光晕在 syncLightGlow 里同口
                    // 径，refresh 一把全换，不用重启。
                    if ("lightSlimDot".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.refreshLightDot();
                        }
                    }
                    // v998: 场景中隐藏呼吸灯开关翻动——
                    // BubbleWindow 当场处理：关时正藏着
                    // 就恢复，开时正在场景中就藏下。
                    if ("sceneHideDot".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onSceneHideDotChanged(fenabled);
                        }
                    }
                    // v1087: 耳机门翻动——面板底条出口
                    // 片随门出现/消失（面板开着当场重
                    // 建底条；关着下次打开按新值建）。
                    if ("voiceHeadphoneOnly".equals(fkey)) {
                        BubbleWindow bw = BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onVoiceHeadphoneOnlyChanged();
                        }
                    }
                    // v1091: 出口手动选择是字符串——
                    // 面板出口片点按 / NS 落盘 / 设置页
                    // 清零都借 FEATURE_TOGGLE 带 pos
                    // extra（同 lightDotPos 通道）：
                    // SystemUI 当场落值 + 重建底条，
                    // 出口片图标随手动/自动态翻面。
                    if ("voiceOutletManual".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.voiceOutletManual =
                                    FeatureFlags
                                            .parseVoiceOutletManual(pos);
                            FileLog.i("Light voiceOutletManual -> "
                                    + (FeatureFlags.voiceOutletManual.isEmpty()
                                            ? "auto" : FeatureFlags.voiceOutletManual));
                            BubbleWindow bw = BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onVoiceHeadphoneOnlyChanged();
                            }
                        }
                    }
                    // v883: 呼吸灯光效开关翻动——
                    // FeatureFlags.set 已置位 lightTabGlow，
                    // refresh 里 syncLightGlow 按它重判小
                    // 签光晕窗口的去留，当场生效。
                    if ("lightTabGlow".equals(fkey)) {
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
                                // v820: 位置直达落位，不等
                                // refresh 顺路（见 Bubble
                                // Window.applyLightDotPosLive）。
                                bw.applyLightDotPosLive(
                                        "pos-slider");
                            }
                        }
                    }
                    // v1081: 节日皮肤【临时调试】override
                    // 分支已随选择器正式撤除（wei 令）——
                    // festSkinOverride 键自此无写方无读
                    // 方，收藏页是唯一选皮入口。
                    // v1073: 节日皮肤【撤下标记】——用户
                    // 切黑白撤下当前这节皮肤时由设置页
                    // 写入（字符串键、pos 通道同上）：
                    // SystemUI 当场重挂（皮肤撤下、普通
                    // 皮肤按新深浅模式回来）。
                    if ("festSkinDismissed".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.festSkinDismissed =
                                    pos;
                            FileLog.i("FestSkin dismissed -> "
                                    + pos);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onFestSkinChanged();
                            }
                        }
                    }
                    // v1080: 节日皮肤【手动启用】——收藏
                    // 页点「使用」/切黑白撤下时由 App 侧
                    // 写入（字符串键、pos 通道同上）：
                    // SystemUI 当场重挂（手动皮上身/撤
                    // 下）。启用日键紧随其后同路一发，
                    // 两键都到齐才重挂一次即可——id 键
                    // 先到时按旧日戳算也无妨（同一毫秒
                    // 内日键跟到、再重挂一次收敛）。
                    if ("festSkinManual".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.festSkinManual =
                                    FeatureFlags
                                            .parseFestSkinManual(
                                                    pos);
                            FileLog.i("FestSkin manual -> "
                                    + FeatureFlags
                                            .festSkinManual);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onFestSkinChanged();
                            }
                        }
                    }
                    if ("festSkinManualDay".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.festSkinManualDay =
                                    pos;
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onFestSkinChanged();
                            }
                        }
                    }
                    // v1124: 通用皮肤【选中款】——通用
                    // 页点选/退出时由 App 侧写入（字符
                    // 串键、pos 通道同上）：SystemUI 当
                    // 场重挂（通用皮上身/撤下，节日皮
                    // 在场时仍由其优先，见 FestSkin
                    // .effective）。
                    if ("commonSkin".equals(fkey)) {
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            // v1125: 走统一写入——选中款
                            // 落字段的同时按其 lightSide
                            // 回填深浅派生缓存（黑/白模
                            // 式取消后，深浅只认选中款）；
                            // 深浅真翻面时再补一发主题重
                            // 画（等价 v1124 选款页另发
                            // lightPanelWhite 广播的效
                            // 果，该广播已随分段取消）。
                            boolean wasWhite =
                                    FeatureFlags.panelWhite();
                            FeatureFlags
                                    .applyCommonSkinSelection(
                                            pos);
                            FileLog.i("CommonSkin -> "
                                    + FeatureFlags
                                            .commonSkin);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                if (wasWhite
                                        != FeatureFlags
                                                .panelWhite()) {
                                    bw.onLightPanelThemeChanged();
                                }
                                bw.onFestSkinChanged();
                            }
                        }
                    }
                    // v815: 横屏呼吸灯高度是字符串——设
                    // 置页横屏滑杆借这条广播带 yfrac
                    // extra，SystemUI 当场换位（镜像文
                    // 件已由设置页 saveAll 落盘，重启后
                    // FeatureFlags 照常读到）。
                    if ("lightDotYLand".equals(fkey)) {
                        String yf = intent
                                .getStringExtra("yfrac");
                        if (yf != null) {
                            FeatureFlags.lightDotYLand = yf;
                            FileLog.i("Light dot land -> "
                                    + yf);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.refreshLightDot();
                                // v820: 位置直达落位——旧链
                                // 只有 refresh 顺路重排，wei
                                // 实测拖完要等通知才挪位。
                                bw.applyLightDotPosLive(
                                        "land-slider");
                            }
                        }
                    }
                    // v873: 弹出通知跟随呼吸灯翻动——Feature
                    // Flags.set 已在上面统一置位，这里只喊
                    // BubbleWindow 当场按新口径重落位（药
                    // 丸正亮着也立即换锚：跟随开贴回呼吸
                    // 灯、关回独立位置）。
                    if ("pillFollowDot".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.applyLightDotPosLive(
                                    "pill-follow");
                        }
                    }
                    // v873: 弹出通知独立位置是字符串——设
                    // 置页滑杆借这条广播带 yfrac extra，
                    // SystemUI 当场换位（镜像文件已由设
                    // 置页 saveAll 落盘，重启后 Feature
                    // Flags 照常读到；同 lightDotYLand 口径）。
                    if ("lightPillY".equals(fkey)) {
                        String yf = intent
                                .getStringExtra("yfrac");
                        if (yf != null) {
                            FeatureFlags.lightPillY = yf;
                            FileLog.i("Light pillY -> "
                                    + yf);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.applyLightDotPosLive(
                                        "pill-slider");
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
                    // v877: 到达药丸「气泡显示」三档——与
                    // aiSummaryShow 同通道（字符串走 show
                    // extra），SystemUI 即时换档：切走一
                    // 直显示停续闪、切到不显示当场收到达
                    // 闪（见 BubbleWindow.onPillShow
                    // Changed）。
                    if ("pillShow".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.pillShow =
                                    FeatureFlags
                                            .parsePillShow(
                                                    show);
                            FileLog.i("Light pillShow -> "
                                    + FeatureFlags.pillShow);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onPillShowChanged();
                            }
                        }
                    }
                    // v911: 角标样式二选一——与 pillShow
                    // 同通道（字符串走 show extra），
                    // SystemUI 即时换样式：数字（原版小
                    // 一号）/ 红点（v869），当场重画角标
                    // （见 BubbleWindow.onBadgeStyle
                    // Changed）。
                    if ("badgeStyle".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.badgeStyle =
                                    FeatureFlags
                                            .parseBadgeStyle(
                                                    show);
                            FileLog.i("Light badgeStyle -> "
                                    + FeatureFlags
                                            .badgeStyle);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onBadgeStyleChanged();
                            }
                        }
                    }
                    // v928: Agent 供血模式二选一——同
                    // 通道（字符串走 show extra），只更
                    // 新镜像状态（真正的供血在 Aicy 进
                    // 程，配置由 NS 整包推送，不经这里）。
                    if ("agentSwapMode".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.agentSwapMode =
                                    FeatureFlags
                                            .parseAgentSwapMode(
                                                    show);
                            FileLog.i("Light agentSwapMode"
                                    + " -> " + FeatureFlags
                                            .agentSwapMode);
                        }
                    }
                    // v1034: 标签类型开关被关集是逗号串
                    // ——同通道（show extra 带整串），
                    // SystemUI 侧当场换值，LearnedTags
                    // .match 下一条本地查标即按新集裁
                    // 决（落盘/镜像走 load 同口径）。
                    if ("aiTagsDisabled".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.aiTagsDisabled =
                                    TagSwitches.normalize(
                                            show);
                            FileLog.i("Light aiTagsDisabled"
                                    + " -> "
                                    + (FeatureFlags
                                            .aiTagsDisabled
                                            .isEmpty()
                                            ? "(none)"
                                            : FeatureFlags
                                                    .aiTagsDisabled));
                        }
                    }
                    // 标签位置两档——同通道（show
                    // extra 带 after/bottom），
                    // SystemUI 侧当场换值并喊
                    // BubbleWindow 按新档重建通知行
                    // （onTagPosChanged，与大卡模式
                    // 翻动同口径；落盘/镜像走 load
                    // 同口径）。
                    if ("aiTagPos".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.aiTagPos =
                                    FeatureFlags
                                            .parseAiTagPos(
                                                    show);
                            FileLog.i("Light aiTagPos"
                                    + " -> " + FeatureFlags
                                            .aiTagPos);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onTagPosChanged();
                            }
                        }
                    }
                    // v1039: 标签样式三档——同 aiTagPos
                    // 通道（show extra 带 sat/light/
                    // outline），SystemUI 侧当场换值并
                    // 喊 BubbleWindow 按新档重建通知行
                    // （onTagStyleChanged，与标签位置
                    // 翻动同口径；落盘/镜像走 load 同
                    // 口径）。
                    if ("aiTagStyle".equals(fkey)) {
                        String show = intent.getStringExtra(
                                "show");
                        if (show != null) {
                            FeatureFlags.aiTagStyle =
                                    FeatureFlags
                                            .parseAiTagStyle(
                                                    show);
                            FileLog.i("Light aiTagStyle"
                                    + " -> " + FeatureFlags
                                            .aiTagStyle);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onTagStyleChanged();
                            }
                        }
                    }
                    // v877: 通知叠加翻动——FeatureFlags
                    // .set 已在上面统一置位，这里只喊
                    // BubbleWindow：关掉时槽与排队当场
                    // 全收。
                    if ("pillStack".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onPillStackChanged(fenabled);
                        }
                    }
                    // v1026: 连发合并翻动——FeatureFlags
                    // .set 已统一置位，这里只喊
                    // BubbleWindow：面板开着当场折/展
                    // 开，汇总药丸在脸时关掉当场还原。
                    if ("impSort".equals(fkey)
                            || "impBadgesDisabled"
                                    .equals(fkey)
                            || "impClear".equals(fkey)) {
                        String show = intent
                                .getStringExtra("show");
                        if ("impBadgesDisabled"
                                .equals(fkey)
                                && show != null) {
                            FeatureFlags
                                    .impBadgesDisabled =
                                    show;
                        }
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            if ("impClear".equals(fkey)) {
                                bw.clearImpCorrections();
                            } else {
                                bw.onImpSortChanged();
                            }
                        }
                    }
                    if ("burstMerge".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onBurstMergeChanged(fenabled);
                        }
                    }
                    // v900: 通知卡大卡模式翻动——
                    // FeatureFlags.set 已统一置位，这里
                    // 只喊 BubbleWindow：面板开着就当场
                    // 按新模式重建通知行（关掉同理回普通
                    // 行），不用等下次开面板。
                    if ("lightNotifBigCard".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onNotifBigCardChanged(fenabled);
                        }
                    }
                    // v879: 飘音符两开关翻动——
                    // FeatureFlags.set 已统一置位，这里
                    // 只喊 BubbleWindow 当场启停飘层。
                    if ("musicFloatCard".equals(fkey)
                            || "musicFloatAll".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onMusicFloatChanged();
                        }
                    }
                    // v886: 歌词药丸飘音符翻动——
                    // FeatureFlags.set 已统一置位，这里
                    // 只喊 BubbleWindow 当场启停药丸飘层。
                    if ("lyricPillFloat".equals(fkey)) {
                        BubbleWindow bw =
                                BubbleWindow.getInstance();
                        if (bw != null) {
                            bw.onLyricPillFloatChanged();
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
                    // v969: 呼吸周期是数字字符串——设置页
                    // 滑杆借这条广播带 period extra，SystemUI
                    // 当场给呼吸动画改半程时长（流转一圈时
                    // 长按周期现算、自动等比跟随）。
                    if ("lightBreathPeriodMs".equals(fkey)) {
                        String per = intent.getStringExtra(
                                "period");
                        if (per != null) {
                            FeatureFlags.lightBreathPeriodMs =
                                    FeatureFlags
                                            .parseLightBreathPeriodMs(
                                                    per);
                            FileLog.i("Light breathPeriod -> "
                                    + FeatureFlags
                                            .lightBreathPeriodMs);
                            BubbleWindow bw =
                                    BubbleWindow.getInstance();
                            if (bw != null) {
                                bw.onLightBreathPeriodChanged();
                            }
                        }
                    }
                    // v1000: 语音语速/音调是数字字符串——
                    // 设置页滑杆借这条广播带 rate/pitch
                    // extra，SystemUI 侧当场换值，
                    // VoiceAnnouncer 下一条播报即按新倍
                    // 率发声（落盘/镜像走 load 同口径）。
                    if ("voiceRate".equals(fkey)) {
                        String rate = intent.getStringExtra(
                                "rate");
                        if (rate != null) {
                            FeatureFlags.voiceRate =
                                    FeatureFlags
                                            .parseVoiceRate(
                                                    rate);
                            FileLog.i("Voice rate -> "
                                    + FeatureFlags
                                            .voiceRate);
                        }
                    }
                    if ("voicePitch".equals(fkey)) {
                        String pitch = intent
                                .getStringExtra("pitch");
                        if (pitch != null) {
                            FeatureFlags.voicePitch =
                                    FeatureFlags
                                            .parseVoicePitch(
                                                    pitch);
                            FileLog.i("Voice pitch -> "
                                    + FeatureFlags
                                            .voicePitch);
                        }
                    }
                    // v1002: 音色是 speaker ID 字符串——
                    // 设置页单选借这条广播带 speaker
                    // extra，SystemUI 侧当场换值，
                    // AicyDirectTts 下一条发声即按新
                    // 音色拼请求（落盘/镜像走 load 同
                    // 口径；候选表外的值在 parse 处回
                    // 默认微微）。
                    if ("voiceSpeaker".equals(fkey)) {
                        String speaker = intent
                                .getStringExtra("speaker");
                        if (speaker != null) {
                            FeatureFlags.voiceSpeaker =
                                    FeatureFlags
                                            .parseVoiceSpeaker(
                                                    speaker);
                            FileLog.i("Voice speaker -> "
                                    + FeatureFlags
                                            .voiceSpeaker);
                        }
                    }
                    // v1011: 普通通知播报详细程度是档
                    // 位字符串——设置页 chips 借这条广
                    // 播带 detail extra，SystemUI 侧当
                    // 场换值，speakArrival 下一条组词
                    // 即按新档位（落盘/镜像走 load 同
                    // 口径；档位外的值在 parse 处回
                    // full）。
                    if ("voiceNormalDetail".equals(fkey)) {
                        String detail = intent
                                .getStringExtra("detail");
                        if (detail != null) {
                            FeatureFlags.voiceNormalDetail =
                                    FeatureFlags
                                            .parseVoiceNormalDetail(
                                                    detail);
                            FileLog.i("Voice normal"
                                    + " detail -> "
                                    + FeatureFlags
                                            .voiceNormalDetail);
                        }
                    }
                    // v1029: 指定耳机是名字+地址字符串
                    // ——选择页借这条广播带 addr/name
                    // extra，SystemUI 侧当场换值，
                    // VoiceAnnouncer 下一条播报判定即
                    // 按新指定（addr 空 = 任何耳机；落
                    // 盘/镜像走 load 同口径）。
                    if ("voiceHeadphoneDevice".equals(fkey)) {
                        String addr = intent
                                .getStringExtra("addr");
                        String name = intent
                                .getStringExtra("name");
                        FeatureFlags.voiceHeadphoneAddr =
                                addr == null ? "" : addr;
                        FeatureFlags.voiceHeadphoneName =
                                name == null ? "" : name;
                        FileLog.i("Voice headphone"
                                + " device -> "
                                + (FeatureFlags
                                        .voiceHeadphoneAddr
                                        .isEmpty()
                                        ? "any"
                                        : FeatureFlags
                                                .voiceHeadphoneName
                                                + " ("
                                                + FeatureFlags
                                                        .voiceHeadphoneAddr
                                                + ")"));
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
                            // v1105: 面板正开着时当场按新
                            // 外观重挂（透明度/尺寸/圆角拖
                            // 完即见效，不等下次开面板；
                            // onFestSkinChanged 内部只在面
                            // 板开着时才重挂、关着零动作）。
                            BubbleWindow bwStyle =
                                    BubbleWindow.getInstance();
                            if (bwStyle != null) {
                                bwStyle.onFestSkinChanged();
                            }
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
                    // v478: 反方向的钟——开关翻动。开着：正在放音乐
                    // 就亮跑马灯；关着：灯灭（正在跑也灭）。
                    if ("musicLed".equals(fkey)) {
                        BubbleWindow.getInstance().setMusicLed(fenabled);
                    }
                    return;
                }
                // v471: 打开 App 时恢复本地备份后推一次全量重载（用户
                // 2026-11-23 “改成打开自动加载一次”）。重读
                // FeatureFlags（文件优先，没文件读
                // prefs——App 刚把文件值写进 prefs，所以一定读到
                // 恢复后的值），开关和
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
                    String mpkg = intent.getStringExtra("pkg");
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onLightMusicGone(mkey, mpkg);
                    }
                    return;
                }
                // v994: 语音播报试听（设置页点「试听」发
                // 来）——转 VoiceAnnouncer 用当前通道念
                // 固定测试句，全程日志经中继落导出文件，
                // 方便与真机对账。
                if (VoiceAnnouncer.ACTION_VOICE_TEST.equals(
                        intent.getAction())) {
                    VoiceAnnouncer.speakTest(context);
                    return;
                }
                // v1154: 自带 Key 通道音色试听——转
                // VoiceAnnouncer 直走自带 Key 腿念测
                // 试句（选通道音色时听的就是这条腿）。
                if (VoiceAnnouncer
                        .ACTION_OWNKEY_TTS_TEST.equals(
                        intent.getAction())) {
                    // v1155: 逐行试听可带 voice（听指
                    // 定音色）与 testId（页面等结果回
                    // 执）；老路（选音色顺带试听）不
                    // 带、行为不变。
                    VoiceAnnouncer.speakOwnKeyTest(
                            context,
                            intent.getStringExtra(
                                    "voice"),
                            intent.getLongExtra(
                                    "testId", 0L));
                    return;
                }
                // v1156: 主设备借道抓取——转 Voice-
                // Announcer 替副设备合成（不播放、
                // PCM 落盘回执 App 进程）。
                if (VoiceAnnouncer
                        .ACTION_PRIMARY_TTS_ASK.equals(
                        intent.getAction())) {
                    VoiceAnnouncer.servePrimaryCapture(
                            context, intent);
                    return;
                }
                // v1138: 到家提醒边沿检查（位置采样节
                // 拍从 App 进程戳过来）——转 Voice-
                // Announcer 查到家翻转，判定/防抖/出
                // 声都在那一侧收口。
                if (VoiceAnnouncer
                        .ACTION_HOME_REMIND_CHECK.equals(
                        intent.getAction())) {
                    VoiceAnnouncer
                            .checkHomeArriveRemind(context);
                    return;
                }
                // v1174: 测试到家提醒——转 Voice-
                // Announcer 在本（SystemUI）进程交
                // 付，与真实边沿同一条链（App 进程
                // 直调版拿不到借道令牌，已废）。
                if (VoiceAnnouncer
                        .ACTION_HOME_REMIND_TEST.equals(
                        intent.getAction())) {
                    // v1178: 发声测试版可带 tag（结果
                    // 回设置页反馈行）；老路不带、行
                    // 为不变。
                    // v1210: NS 现编回执带
                    // greetPrepDone——转 afterPrep
                    // 交付（念心语句/固定句明说）。
                    if (intent.getBooleanExtra(
                            "greetPrepDone",
                            false)) {
                        VoiceAnnouncer
                                .testHomeRemindAfterPrep(
                                        context,
                                        intent
                                        .getStringExtra(
                                                "tag"),
                                        intent
                                        .getLongExtra(
                                                "testToken",
                                                0L),
                                        intent
                                        .getBooleanExtra(
                                                "greetOk",
                                                false),
                                        intent
                                        .getStringExtra(
                                                "greetReason"),
                                        intent
                                        .getStringExtra(
                                                "greetText"),
                                        intent
                                        .getStringExtra(
                                                "greetForm"),
                                        intent
                                        .getLongExtra(
                                                "greetAt",
                                                0L));
                    } else {
                        // v1260: 诊断测试开关 extra 透传
                        // （解除拦截/关闭去重）。
                        VoiceAnnouncer
                                .testHomeRemind(context,
                                        intent
                                        .getStringExtra(
                                                "tag"),
                                        intent.getBooleanExtra(
                                                MorningReceiver
                                                        .EXTRA_DIAG_BYPASS,
                                                false),
                                        intent.getBooleanExtra(
                                                MorningReceiver
                                                        .EXTRA_DIAG_NODEDUP,
                                                false));
                    }
                    return;
                }
                // v1178: 发声通道全盘测试——转
                // BubbleWindow 分发到各通道自己的
                // 生产入口（挂测试 tag 回结果）。
                // v1260: 诊断测试开关 extra 透传。
                if (VoiceAnnouncer
                        .ACTION_VOICE_CHANNEL_TEST
                        .equals(intent.getAction())) {
                    BubbleWindow.runChannelTest(
                            context,
                            intent.getStringExtra(
                                    "ch"),
                            intent.getBooleanExtra(
                                    MorningReceiver
                                            .EXTRA_DIAG_BYPASS,
                                    false),
                            intent.getBooleanExtra(
                                    MorningReceiver
                                            .EXTRA_DIAG_NODEDUP,
                                    false));
                    return;
                }
                // v1096: 验证码 AI 兜底结果 → BW 回
                // 填落码（日志不落码明文，两侧同口径）。
                if (NotificationService.ACTION_VCODE_AI_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onVcodeAiResult(
                                intent.getStringExtra("key"),
                                intent.getStringExtra("code"));
                    }
                    return;
                }
                // v1304: 码/号 AI 校对结果 → BW 落纠
                // 正/撤卡（日志不落码/号明文，两侧同
                // 口径）。
                if (NotificationService.ACTION_INFO_PROOFREAD_RESULT
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onInfoProofreadResult(
                                intent.getStringExtra("key"),
                                intent.getStringExtra("result"));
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
                                intent.getIntExtra("seq", 0),
                                intent.getStringExtra(
                                        "summarySrc"));
                    }
                    return;
                }
                // v1031: 打标自学词表被设置页清空——
                // BubbleWindow 把本地来源标签当场摘掉。
                if (NotificationService.ACTION_TAG_TABLE_CLEAR
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onLocalTagsCleared();
                    }
                    return;
                }
                // v1061: 借道异常主动提醒——BorrowAlert
                // 的评估结论（级别/文案/是否闪一轮）转
                // BubbleWindow 显示（面板告知条 + 呼吸
                // 灯琥珀双闪）。
                if (NotificationService.ACTION_BORROW_ALERT
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onBorrowAlert(
                                intent.getIntExtra("red", 0),
                                intent.getStringExtra("redTitle"),
                                intent.getStringExtra("redSub"),
                                intent.getIntExtra("expDays", -1),
                                intent.getStringExtra("expTitle"),
                                intent.getStringExtra("expSub"),
                                intent.getBooleanExtra(
                                        "flash", false),
                                intent.getStringExtra("key"));
                    }
                    return;
                }
                // v693: 概览显隐（启动器进程探针广播回
                // 来）。v1100: 边只转交 BubbleWindow →
                // 场景引擎记账（旧让位状态机已退役），
                // 藏/恢复由 overview 场景进出统一管。
                // v1101: 带 state_reply 的是状态查询回执
                // （探针直读 RecentsView 当前可见性），
                // 走状态腿不走边沿腿，两者别混。
                // v1102: 带 sm=true 的是启动器状态机边
                // （状态机切换面钩子报来的确切事件 +
                // 原始状态名），走最高优先级的状态机
                // 入口（出场零防抖），与边沿/回执再分
                // 开一路。
                if (NotificationService.ACTION_OVERVIEW.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        boolean shown = intent.getBooleanExtra(
                                "shown", false);
                        if (intent.getBooleanExtra("sm",
                                false)) {
                            bw.onOverviewSmEdge(shown,
                                    intent.getStringExtra(
                                            "state"));
                        } else if (intent.getBooleanExtra(
                                "state_reply", false)) {
                            bw.onOverviewStateReply(shown);
                        } else {
                            bw.onOverviewEdge(shown);
                        }
                    }
                    return;
                }
                // v1246: 昨日线报告只剩周结——落
                // weekly_speak.txt 供 App 内读，面板
                // 不再落卡；昨日回顾整条已取消。
                // v1262: 昨日回顾生成恢复——digestText
                // 落 yesterday_speak.txt 供 App 内首
                // 页周结卡读；只生成＋落账，面板不落
                // 卡、不播报（见 onDigestReport）。
                if (MorningReceiver.ACTION_DIGEST_REPORT
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onDigestReport(
                                intent.getStringExtra("dateStr"),
                                intent.getStringExtra(
                                        "weeklyHead"),
                                intent.getStringExtra(
                                        "weeklyText"),
                                intent.getStringExtra(
                                        "weeklyStats"),
                                intent.getBooleanExtra(
                                        "digestTest",
                                        false),
                                intent.getBooleanExtra(
                                        "digestSilent",
                                        false),
                                intent.getStringExtra(
                                        "digestText"),
                                intent.getBooleanExtra(
                                        "digestFail",
                                        false));
                    }
                    return;
                }
                // v1246: 待办变了——重刷面板展示位。
                if (MorningReceiver.ACTION_TODO_CHANGED
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onTodoChanged();
                    }
                    return;
                }
                // v1367: 推荐卡队变了——重刷面板（补批新
                // 卡到了当场换，不等下次开面板）。
                if (MorningReceiver.ACTION_RECO_CHANGED
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onRecoChanged();
                    }
                    return;
                }
                // v640: AI 管家傍晚主动提醒——边缘药
                // 丸闪一句话（优先级低于摘要、高于早报）。
                if (MorningReceiver.ACTION_NUDGE.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        // v1178: 心语测试的生成结果带
                        // testTag 回来时走测试版入口
                        // （出声挂 tag 回反馈行）；生
                        // 产路不带、行为不变。
                        // v1260: 诊断测试开关——带解除
                        // 拦截 extra 时出声漏斗的临时
                        // 静默门跟着放行。
                        boolean bypass = intent
                                .getBooleanExtra(
                                        MorningReceiver
                                                .EXTRA_DIAG_BYPASS,
                                        false);
                        if (bypass) {
                            VoiceAnnouncer
                                    .beginTestBypass();
                        }
                        try {
                            bw.onButlerNudge(
                                    intent.getStringExtra("text"),
                                    intent.getStringExtra(
                                            "testTag"));
                        } finally {
                            if (bypass) {
                                VoiceAnnouncer
                                        .endTestBypass();
                            }
                        }
                    }
                    return;
                }
                // v1141: 下班提前提醒——同主动提醒的
                // 闪送通道，只闪不语音。
                if (MorningReceiver.ACTION_WORKOFF.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onWorkOffNudge(
                                intent.getStringExtra("text"));
                    }
                    return;
                }
                // v1143: 心语引擎场景开口——闪送通
                // 道（kind 区分场景/本地句/urgent）。
                // v1260: 诊断「立即检测」的手动测试带
                // testTag（30 秒同文去重对测试跳过，
                // 与其余测试同口径）与解除拦截 extra
                // （出声漏斗的临时静默门跟着放行）；
                // 生产路两 extra 都不带、行为不变。
                if (MorningReceiver.ACTION_SCENE.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        String testTag = intent
                                .getStringExtra("testTag");
                        boolean bypass = intent
                                .getBooleanExtra(
                                        MorningReceiver
                                                .EXTRA_DIAG_BYPASS,
                                        false);
                        if (testTag != null) {
                            VoiceAnnouncer
                                    .beginTestTag(testTag);
                        }
                        if (bypass) {
                            VoiceAnnouncer
                                    .beginTestBypass();
                        }
                        try {
                            bw.onSceneNudge(
                                    intent.getStringExtra("text"),
                                    intent.getStringExtra("kind"),
                                    intent.getStringExtra("xid"),
                                    intent.getStringExtra("todoId"),
                                    intent.getStringExtra("todoWhy"),
                                    intent.getBooleanExtra(
                                            "aiGen", false));
                        } finally {
                            if (testTag != null) {
                                VoiceAnnouncer.endTestTag();
                            }
                            if (bypass) {
                                VoiceAnnouncer
                                        .endTestBypass();
                            }
                        }
                    }
                    return;
                }
                // v1257: 票务倒数播报——只念不闪（不
                // 走 ACTION_SCENE 的闪送链，见 Bubble-
                // Window.speakTicketCountdown）。
                if (MorningReceiver.ACTION_TICKET_COUNTDOWN
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.speakTicketCountdown(
                                intent.getStringExtra("text"));
                    }
                    return;
                }
                // v1268: 通知播报润色回程——NS 写的润色
                // 句（或本地句）到了就念，迟到回包由
                // BubbleWindow 的待回表丢弃。
                if (MorningReceiver.ACTION_NOTIF_POLISHED
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onNotifPolished(
                                intent.getStringExtra("reqId"),
                                intent.getStringExtra("text"),
                                intent.getBooleanExtra(
                                        "polished", false));
                    }
                    return;
                }
                // v1262: 天气预报播报——只念不闪（不
                // 走 ACTION_SCENE 的闪送链，见 Bubble-
                // Window.speakMorningForecast）。
                if (MorningReceiver.ACTION_WX_FORECAST
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.speakMorningForecast(
                                intent.getStringExtra("text"),
                                intent.getStringExtra(
                                        "testTag"));
                    }
                    return;
                }
                // v1143: 陌生来电黄页提醒（闪+播报）。
                if (MorningReceiver.ACTION_CALLERID.equals(
                        intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        bw.onCallerId(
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
                                intent.getStringExtra("cur"),
                                intent.getStringExtra("code"),
                                intent.getIntExtra("sr", -1),
                                intent.getIntExtra("ss", -1),
                                intent.getStringExtra(
                                        "skycon"),
                                intent.getStringExtra(
                                        "conflict"));
                    }
                    return;
                }
                // v735: 今日一句生成结果回送。
                if (MorningReceiver.ACTION_TODAY_LINE
                        .equals(intent.getAction())) {
                    BubbleWindow bw = BubbleWindow.getInstance();
                    if (bw != null) {
                        // v1178: 今日心语测试的生成结
                        // 果带 testTag 时走测试版入口
                        // （静默出口回反馈行）；生产
                        // 路不带、行为不变。
                        // v1260: 诊断测试开关——带解除
                        // 拦截 extra 时出声漏斗的临时
                        // 静默门跟着放行。
                        boolean bypass = intent
                                .getBooleanExtra(
                                        MorningReceiver
                                                .EXTRA_DIAG_BYPASS,
                                        false);
                        if (bypass) {
                            VoiceAnnouncer
                                    .beginTestBypass();
                        }
                        try {
                            bw.onTodayLine(
                                    intent.getBooleanExtra("ok",
                                            false),
                                    intent.getStringExtra("text"),
                                    intent.getBooleanExtra(
                                            "fromSummary", false),
                                    intent.getStringExtra("src"),
                                    intent.getStringExtra(
                                            "testTag"));
                        } finally {
                            if (bypass) {
                                VoiceAnnouncer
                                        .endTestBypass();
                            }
                        }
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
                // v1081: 局域网同步远端事件 → 面板（镜
                // 像行投递/状态变更/清行；落地全在
                // BubbleWindow.onLanSyncRemote）。
                if (NotificationService.ACTION_LANSYNC_REMOTE
                        .equals(intent.getAction())) {
                    BubbleWindow.getInstance().onLanSyncRemote(
                            intent.getStringExtra("kind"),
                            intent.getStringExtra("target"),
                            intent.getStringExtra("dev"),
                            intent.getStringExtra("name"),
                            intent.getStringExtra("key"),
                            intent.getStringExtra("pkg"),
                            intent.getStringExtra("title"),
                            intent.getStringExtra("text"),
                            intent.getLongExtra("postTime", 0L),
                            intent.getIntExtra("state", 0));
                    return;
                }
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
                // 用）：声音 Uri 只在这条真会被 NS 撤除时带。
                // v841: origCancelled 改恒带——它是 NS 裁决
                // 本身（KeepDecision 唯一公式、裁决点现读），
                // 广播路以这份为准；「保留原通知」时为
                // false——原通知还在，系统自己会响（v830
                // 口径，见 NotificationService 侧注释）。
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
        AppRules.load(app);
        SceneExceptions.load(app);
        SoundRules.load(app);
        GamePackages.load(app);
        // v525: temporary-silence state too,
        // and re-arm its expiry flush.
        TempSilence.load(app);
        BubbleWindow bw = BubbleWindow.getInstance();
        if (bw != null) {
            bw.onTempSilenceStateChanged();
            // v1100: 旧 v718「重载顺带清概览让位」已退
            // 役——overview 归场景引擎持有，重载不清它；
            // 紧随其后的 onLightModeChanged 自带 refresh
            // 按现行标记重判。
            // v720: 激活收敛（见方法头注释）。
            if (FeatureFlags.lightMode) {
                bw.onLightModeChanged(true);
            }
            // v1076: 全量重载顺带收敛节日皮肤——
            // load 已把 festSkinDismissed /
            // festSkinManual 读成新值，但皮肤的
            // 撤/换此前只靠 onLightModeChanged 顺
            // 带，面板开着时不保证当场生效；这里
            // 显式补发一记（与 FEATURE_TOGGLE 的
            // festSkin* 分支同落点），开着的面板
            // 立即换/撤皮。
            bw.onFestSkinChanged();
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
