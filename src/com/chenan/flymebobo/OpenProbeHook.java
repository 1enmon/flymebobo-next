package com.chenan.flymebobo;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * v1324: 打开 App 时探测（钩启动，实时触发）。SystemUI 进程里
 * 向 ActivityTaskManager 注册 TaskStackListener，抓
 * onTaskMovedToFront / onTaskCreated 的包名，发显式广播给
 * App 进程的 OpenProbeReceiver（App 侧后台线程做 Manifest
 * 读＋变库扫描，绝不拦打开的 App）。
 *
 * 注册走反射（ITaskStackListener / registerTaskStackListener
 * 是 @hide，不在公开 SDK 里），编译不依赖隐藏 API。
 * 服务端要 MANAGE_ACTIVITY_STACKS 或 recents 身份才许注册
 * （AOSP 强制）；Flyme 上 SystemUI 有没有这个权限，须真机
 * 看日志：注册成功记「OpenProbe listener ok=true」，失败
 * 记 ok=false + 原因，不影响气泡主链；失败时探针不触发，
 * 日志里能看到，不静默。
 *
 * v1331: 注册失败在真机上一次没见过日志——不是没失败，
 * 是失败那行只写 FileLog，而 SystemUI 写 FileLog 的四条
 * 路在这台机上全不通（v1192 已记：SELinux 挡共享文件
 * 路；证据：SystemUI 侧不带 (app) 的「Crash sentinel
 * installed」在所有日志里一次都没出现过）。所以注册结果
 * 改双记：FileLog 照写，再写一行 android.util.Log，进
 * logcat，LSPosed 日志页能直接看到。另加 SceneRelay 触
 * 发（见 fireProbe）：TaskStackListener 在 Flyme 的
 * SystemUI 上注册不上，探针改走 ImmersiveSceneGuard 每
 * 800ms 取顶扫描的包名变化——钩那路留着（万一哪天能注
 * 册），两路共用同一个 fireProbe、同一份 10 秒去重。
 */
public final class OpenProbeHook {

    private static volatile boolean sInstalled = false;
    private static volatile String sLastPkg = null;
    private static volatile long sLastMs = 0;

    /** v1331: 注册结果双记——FileLog 照写，再写一行
     * android.util.Log 进 logcat（LSPosed 日志页能直接
     * 看到）。FileLog 在 SystemUI 进程里结构性缺席，
     * 只写它等于不记。 */
    private static void logResult(String msg) {
        FileLog.i(msg);
        try {
            Log.i("flymebobo", msg);
        } catch (Throwable ignored) {
        }
    }

    public static void install(final Application app) {
        if (sInstalled) return;
        sInstalled = true;
        try {
            Class<?> atmClass = Class.forName(
                    "android.app.ActivityTaskManager");
            Method getService =
                    atmClass.getMethod("getService");
            final Object atm = getService.invoke(null);
            if (atm == null) {
                logResult("OpenProbe listener ok=false"
                        + " reason=no-service");
                return;
            }
            Class<?> listenerIface = Class.forName(
                    "android.app.ITaskStackListener");
            Object proxy = Proxy.newProxyInstance(
                    OpenProbeHook.class.getClassLoader(),
                    new Class<?>[]{listenerIface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy,
                                Method method, Object[] args) {
                            try {
                                String name =
                                        method.getName();
                                String pkg = null;
                                if ("onTaskMovedToFront"
                                        .equals(name)
                                        && args != null
                                        && args.length >= 1) {
                                    pkg = pkgFromTaskInfo(
                                            args[0]);
                                } else if ("onTaskCreated"
                                        .equals(name)
                                        && args != null
                                        && args.length >= 2) {
                                    pkg = pkgFromComponent(
                                            args[1]);
                                }
                                if (pkg != null) {
                                    fireProbe(app, pkg);
                                }
                            } catch (Throwable ignored) {
                            }
                            if (method.getReturnType()
                                    == boolean.class) {
                                return Boolean.FALSE;
                            }
                            if (method.getReturnType()
                                    == int.class) {
                                return Integer.valueOf(0);
                            }
                            return null;
                        }
                    });
            Class<?> iatmClass = Class.forName(
                    "android.app.IActivityTaskManager");
            Method reg = iatmClass.getMethod(
                    "registerTaskStackListener",
                    listenerIface);
            reg.invoke(atm, proxy);
            logResult("OpenProbe listener ok=true");
        } catch (Throwable t) {
            logResult("OpenProbe listener ok=false reason="
                    + t);
        }
    }

    /** RunningTaskInfo.topActivity（API 29+ 的
     * onTaskMovedToFront 参数）→ 包名。 */
    private static String pkgFromTaskInfo(Object taskInfo) {
        if (taskInfo == null) return null;
        try {
            java.lang.reflect.Field f = taskInfo.getClass()
                    .getField("topActivity");
            return pkgFromComponent(f.get(taskInfo));
        } catch (Throwable t) {
            return null;
        }
    }

    /** ComponentName → 包名（onTaskCreated 的第 2 个参数）。 */
    private static String pkgFromComponent(Object cn) {
        if (cn == null) return null;
        try {
            Method m = cn.getClass()
                    .getMethod("getPackageName");
            Object r = m.invoke(cn);
            return r == null ? null : String.valueOf(r);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1331: 发一次打开时探广播——钩与 SceneRelay 共用
     * 的唯一入口。同一包 10 秒内只发一次（两路共用同一
     * 份去重，钩哪天能注册了也不会和 SceneRelay 重发）；
     * 跳过本 App；探针重活在 App 进程后台线程跑
     * （probeOnOpen），这里只发广播、不拦打开的 App。 */
    public static void fireProbe(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty()) return;
        if ("com.chenan.flymebobo".equals(pkg)) return;
        long now = System.currentTimeMillis();
        if (pkg.equals(sLastPkg)
                && now - sLastMs < 10000) {
            return;
        }
        sLastPkg = pkg;
        sLastMs = now;
        try {
            Intent it = new Intent(
                    OpenProbeReceiver.ACTION_OPEN_PROBE);
            it.setClassName("com.chenan.flymebobo",
                    "com.chenan.flymebobo.OpenProbeReceiver");
            it.putExtra("pkg", pkg);
            ctx.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }
}
