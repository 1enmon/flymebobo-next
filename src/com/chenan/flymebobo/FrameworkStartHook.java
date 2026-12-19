package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v1333: 系统框架钩——在 system_server 里钩 Activity 启动
 * 的咽喉点，看全 App 调取的链接，全 App 自动学深链，
 * 不再一个 App 一个 App 地钩。
 *
 * 咽喉点（按顺序试，绑上哪个记哪个，哪个都绑不上就
 * 只记一行、什么都不做；Flyme 改过签名也不怕——方法
 * 是按名 + 形状（带 Intent 参数）现场找的，不写死签
 * 名）：
 *  1. com.android.server.wm.ActivityTaskManagerService
 *     .startActivity*（AOSP 11 参那档自 Android 10 起
 *     没变过；IActivityTaskManager.aidl 与 Android 17
 *     的书都对得上；Flyme 12 / Android 16 上以真机绑
 *     定结果为准）。
 *  2. 兜底：com.android.server.wm.ActivityStarter
 *     .execute()（无参；Intent 在 mRequest.intent 里，
 *     调用包在 mRequest.callingPackage 里）。
 *
 * 铁律（system_server 是手机上最不能动的地方）：
 *  - 只看不拦：钩子先放行原调用（chain.proceed()），
 *    再在后面观察；观察里任何一步抛错都只吞掉，绝不
 *    影响原调用的返回值与异常。
 *  - 钩子里不做 IO、不写 prefs、不读库：只做便宜的
 *    字符串判断，命中的才进有界队列（满了就丢，绝不
 *    堵住钩子），由一条后台线程慢慢发广播。
 *  - 钩子本身再加一层 ExceptionMode.PROTECTIVE，框
 *    架层也拦一道。
 *  - 抓到的 URI 先过 UriLearn.scrubUri（凭证类参数、
 *    userinfo、超长一律去掉），再发广播；App 进程收
 *    到后 RootAppDb.learnCapturedUri 还要再过一遍同
 *    样的过滤才记。微信/支付宝/本 App 在钩子里就跳
 *    过（与 RootAppDb.isSkippedPkg 同名单，写死在
 *    这里是为了不在 system_server 里加载 RootAppDb）。
 *  - 同一个包同一条 URI 60 秒内只发一次；队列 64 满
 *    了就丢。
 *
 * 投递：用 ATMS 的 mContext（拿不到就退到
 * ActivityThread.getSystemContext()），发显式广播给
 * OpenProbeReceiver（已导出，与 OpenProbe 同一路）。
 * 作用域没开「系统框架」时 onSystemServerStarting
 * 根本不会调，install 也就不会跑，别的不变；开了才
 * 生效，且要重启手机（system_server 钩子）。
 */
public final class FrameworkStartHook {

    /** App 进程接收侧动作（OpenProbeReceiver 接）。 */
    public static final String ACTION_CAPTURED_URI =
            "com.chenan.flymebobo.FRAMEWORK_CAPTURE";

    private static final String TAG = "flymebobo";

    private static volatile boolean sInstalled = false;
    private static volatile XposedInterface sApi = null;
    /** 绑上的咽喉点（日志用，如 "ATMS.startActivity x2,
     * ActivityStarter.execute"）。 */
    private static volatile String sBound = "";
    /** ATMS 实例（钩子 this），供 resolveContext 取 mContext。 */
    private static volatile Object sLastService = null;
    private static volatile Context sSysCtx = null;
    private static volatile boolean sNoCtxWarned = false;

    /** 抓到的（包，洗过的 URI），钩子 → 发广播线程。 */
    private static final BlockingQueue<String[]> sQueue =
            new ArrayBlockingQueue<String[]>(64);
    /** 去重：包 + URI → 上次发的时间。 */
    private static final Map<String, Long> sSeen =
            new ConcurrentHashMap<String, Long>();
    private static final long DEDUPE_MS = 60 * 1000;

    /** 与 RootAppDb.isSkippedPkg 同名单；写死在这里是
     * 为了不在 system_server 里加载 RootAppDb（那个类
     * 太大，进程里多一个无谓的类加载就是一份风险）。 */
    private static boolean isSkippedPkg(String pkg) {
        if (pkg == null) return true;
        if ("com.tencent.mm".equals(pkg)) return true;
        if ("com.eg.android.AlipayGphone".equals(pkg)) {
            return true;
        }
        return "com.chenan.flymebobo".equals(pkg);
    }

    /** 双记（与 OpenProbeHook.logResult 同款）：LSPosed
     * 日志（api.log）+ logcat（Log.i）+ FileLog 尽力
     * 写——system_server 写 FileLog 的路大概率不通，
     * 写不上也不报错。 */
    private static void logResult(String msg) {
        try {
            FileLog.i(msg);
        } catch (Throwable ignored) {
        }
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
        try {
            XposedInterface api = sApi;
            if (api != null) {
                api.log(4, TAG, msg);
            }
        } catch (Throwable ignored) {
        }
    }

    /** XposedEntry.onSystemServerStarting 与
     * onPackageLoaded("android") 两路都调，幂等。 */
    public static void install(XposedInterface api) {
        if (sInstalled) return;
        sInstalled = true;
        if (api == null) {
            logResult("FrameworkStartHook bind ok=false"
                    + " reason=no-api");
            return;
        }
        sApi = api;
        int atmsBound = 0;
        int starterBound = 0;
        StringBuilder names = new StringBuilder();
        try {
            Class<?> atms = Class.forName(
                    "com.android.server.wm"
                            + ".ActivityTaskManagerService");
            for (Method m : atms.getDeclaredMethods()) {
                if (!m.getName().startsWith("startActivity")) {
                    continue;
                }
                if (!hasIntentParam(m)) continue;
                try {
                    hookMethod(m, false);
                    atmsBound++;
                    if (names.length() > 0) names.append(",");
                    names.append(m.getName());
                } catch (Throwable t) {
                    // 一个重载绑不上不拦别的重载。
                }
            }
        } catch (Throwable t) {
            // 类都不在：Flyme 大改过，下面走兜底。
        }
        if (atmsBound == 0) {
            try {
                Class<?> starter = Class.forName(
                        "com.android.server.wm.ActivityStarter");
                Method exec = starter.getDeclaredMethod(
                        "execute");
                hookMethod(exec, true);
                starterBound = 1;
                if (names.length() > 0) names.append(",");
                names.append("ActivityStarter.execute");
            } catch (Throwable t) {
                // 兜底也不在：只记一行，什么都不做。
            }
        }
        int bound = atmsBound + starterBound;
        sBound = names.toString();
        logResult("FrameworkStartHook bind ok=" + (bound > 0)
                + " atms=" + atmsBound
                + " starter=" + starterBound
                + " methods=" + sBound);
        if (bound > 0) {
            startSenderThread();
        }
    }

    private static boolean hasIntentParam(Method m) {
        try {
            Class<?>[] ps = m.getParameterTypes();
            for (Class<?> p : ps) {
                if (p == null) continue;
                if ("android.content.Intent".equals(
                        p.getName())) {
                    return true;
                }
                if ("[Landroid.content.Intent;".equals(
                        p.getName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void hookMethod(final Method m,
            final boolean isStarter) throws Throwable {
        sApi.hook(m)
                .setExceptionMode(
                        XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        // 原调用先走，返回值与异常原样
                        // 透传；观察只在后面做，绝不拦。
                        Object result = chain.proceed();
                        try {
                            if (isStarter) {
                                observeStarter(
                                        chain.getThisObject());
                            } else {
                                observe(chain.getThisObject(),
                                        chain.getArgs());
                            }
                        } catch (Throwable ignored) {
                        }
                        return result;
                    }
                });
    }

    /** ATMS.startActivity* 钩子的观察：args[1] 是
     * callingPackage（各重载都一样）；Intent 参数里找
     * data URI；Intent[]（startActivities）逐个找。 */
    static void observe(Object thisObj, List<Object> args) {
        try {
            if (thisObj != null) sLastService = thisObj;
            if (args == null) return;
            String pkg = null;
            if (args.size() > 1
                    && args.get(1) instanceof String) {
                pkg = (String) args.get(1);
            }
            if (pkg == null || pkg.isEmpty()) return;
            if (isSkippedPkg(pkg)) return;
            if (pkg.startsWith("com.android.")
                    || "android".equals(pkg)) {
                return;
            }
            List<String> uris = new ArrayList<String>();
            for (Object a : args) {
                if (a == null) continue;
                if (a instanceof Intent) {
                    String u = dataString((Intent) a);
                    if (u != null) uris.add(u);
                } else if (a instanceof Intent[]) {
                    for (Intent it : (Intent[]) a) {
                        if (it == null) continue;
                        String u = dataString(it);
                        if (u != null) uris.add(u);
                    }
                }
            }
            for (String uri : uris) {
                offer(pkg, uri);
            }
        } catch (Throwable ignored) {
        }
    }

    /** ActivityStarter.execute() 兜底的观察：Intent 与
     * 调用包都在 mRequest 字段里。 */
    static void observeStarter(Object thisObj) {
        try {
            if (thisObj == null) return;
            sLastService = thisObj;
            Object req = field(thisObj, "mRequest");
            if (req == null) return;
            Object intentObj = field(req, "intent");
            Object pkgObj = field(req, "callingPackage");
            String pkg = pkgObj instanceof String
                    ? (String) pkgObj : null;
            if (pkg == null || pkg.isEmpty()) return;
            if (isSkippedPkg(pkg)) return;
            if (pkg.startsWith("com.android.")
                    || "android".equals(pkg)) {
                return;
            }
            if (!(intentObj instanceof Intent)) return;
            String uri = dataString((Intent) intentObj);
            if (uri == null) return;
            offer(pkg, uri);
        } catch (Throwable ignored) {
        }
    }

    private static String dataString(Intent it) {
        try {
            String s = it.getDataString();
            if (s != null && !s.isEmpty()) return s;
            android.net.Uri d = it.getData();
            return d == null ? null : d.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 钩子里最后一道：洗过、去重、进队列（满了就丢）。 */
    private static void offer(String pkg, String uri) {
        try {
            if (!UriLearn.isInterestingUri(uri)) return;
            String clean = UriLearn.scrubUri(uri);
            if (clean == null) return;
            String key = pkg + "\n" + clean;
            long now = System.currentTimeMillis();
            Long last = sSeen.get(key);
            if (last != null && now - last < DEDUPE_MS) {
                return;
            }
            if (sSeen.size() > 512) {
                sSeen.clear();
            }
            sSeen.put(key, now);
            sQueue.offer(new String[]{pkg, clean});
        } catch (Throwable ignored) {
        }
    }

    private static void startSenderThread() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                for (;;) {
                    try {
                        String[] item = sQueue.take();
                        sendCapture(item[0], item[1]);
                    } catch (Throwable ignored) {
                        // 队列线程绝不停，吞掉继续等。
                    }
                }
            }
        }, "flymebobo-fwcap");
        t.setDaemon(true);
        t.start();
    }

    private static void sendCapture(String pkg, String uri) {
        try {
            Context ctx = resolveContext();
            if (ctx == null) {
                if (!sNoCtxWarned) {
                    sNoCtxWarned = true;
                    logResult("FrameworkStartHook no-context,"
                            + " captures dropped");
                }
                return;
            }
            Intent it = new Intent(ACTION_CAPTURED_URI);
            it.setClassName("com.chenan.flymebobo",
                    "com.chenan.flymebobo.OpenProbeReceiver");
            it.putExtra("pkg", pkg);
            it.putExtra("uri", uri);
            ctx.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** system_server 里的 Context：先 ATMS.mContext，
     * 拿不到退到 ActivityThread.getSystemContext()。 */
    private static Context resolveContext() {
        if (sSysCtx != null) return sSysCtx;
        try {
            Object svc = sLastService;
            if (svc != null) {
                Object atms = svc;
                String cn = svc.getClass().getName();
                if (!cn.endsWith(
                        "ActivityTaskManagerService")) {
                    Object m = field(svc, "mService");
                    if (m != null) atms = m;
                }
                Object c = field(atms, "mContext");
                if (c instanceof Context) {
                    sSysCtx = (Context) c;
                    return sSysCtx;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> at = Class.forName(
                    "android.app.ActivityThread");
            Method cur = at.getMethod(
                    "currentActivityThread");
            Object thread = cur.invoke(null);
            if (thread != null) {
                Method gsc = at.getMethod(
                        "getSystemContext");
                Object c = gsc.invoke(thread);
                if (c instanceof Context) {
                    sSysCtx = (Context) c;
                    return sSysCtx;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object field(Object o, String name) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- 单测口子（只给离线测试用） ----------

    /** 排空已抓到的（包，URI），供测试断言。 */
    static List<String[]> drainCapturesForTest() {
        List<String[]> out = new ArrayList<String[]>();
        sQueue.drainTo(out);
        return out;
    }

    /** 清掉队列与去重表，供测试复位。 */
    static void resetForTest() {
        sQueue.clear();
        sSeen.clear();
        sNoCtxWarned = false;
    }

    static String boundForTest() {
        return sBound;
    }
}
