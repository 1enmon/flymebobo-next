package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * v955: 瘦身派发线（sceneengine 进程）——机器人
 * 工具在模块侧的「手」：只响应模块自家派发广播
 * （RobotTool.ACTION_ROBOT_DISPATCH），反射调场
 * 景编辑器同款入口 AppOperationActionAbility
 * .Companion.doAppOperation(标题, 包名, 指令,
 * uid, isTrying=true) 直发，并以 ACK 广播回执受
 * 理结果（目标未解析 / 参数为空 / 已调用 / 调用
 * 抛异常四点，与探针 v0.63 口径一致）。
 *
 * 没有 UI、没有分诊、没有队列：派不派、派什么
 * 全是 Aicy 的 Agent 经 dispatch_task_robot 决
 * 定的，本类只管发（wei 定：模块内部不留派单
 * 台）。指纹与五路防御解析自探针 v0.12 验通版移
 * 植——装机先解析目标，解析不到就不注册接收器。
 *
 * 日志走 module.log（LSPosed 日志，tag
 * flymebobo），前缀 ROBOT-DISPATCH。
 */
public class RobotDispatch {
    /** ACK 广播（本进程 -> Aicy 进程），与
     *  RobotTool.ACTION_ROBOT_ACK 同值。 */
    static final String ACTION_ROBOT_ACK =
            "com.chenan.flymebobo.ROBOT_DISPATCH_ACK";

    private static final String AICY_PKG =
            "com.meizu.voiceassistant";

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;

    private volatile boolean receiverRegistered;
    private volatile Object companion;
    private volatile Method doAppOperation;
    private volatile boolean targetResolved;
    private volatile Context hostCtx;

    public RobotDispatch(XposedModule module,
            Application app, ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
        this.hostCtx = app;
    }

    private void log(String msg) {
        try {
            module.log(4, "flymebobo", msg);
        } catch (Throwable ignored) {
        }
    }

    public void install() {
        String abilityCn = "com.flyme.sceneengine"
                + ".abilityimpl.ability.robot"
                + ".AppOperationActionAbility";
        Class<?> abilityCls;
        try {
            abilityCls = Class.forName(abilityCn,
                    false, cl);
        } catch (Throwable t) {
            log("ROBOT-DISPATCH MISS"
                    + " AppOperationActionAbility: " + t);
            return;
        }
        if (!resolveTarget(abilityCls)) {
            log("ROBOT-DISPATCH MISS self-dispatch"
                    + " (dispatch target unresolved;"
                    + " see the resolve lines above)");
            return;
        }
        targetResolved = true;
        log("ROBOT-DISPATCH install: dispatch target"
                + " resolved");
        // 接收器注册：Application.onCreate 捕获 +
        // 已有 Application 立即注册（同 XposedEntry
        // 的 Aicy 套路：进程可能已经跑起来了）。
        try {
            Method onCreate = Application.class
                    .getMethod("onCreate");
            module.hook(onCreate).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            Object r = chain.proceed();
                            try {
                                Object self = chain
                                        .getThisObject();
                                if (self instanceof
                                        Context) {
                                    ensureRegistered(
                                            (Context) self,
                                            "Application"
                                                    + ".onCreate"
                                                    + " capture");
                                }
                            } catch (Throwable ignored) {
                            }
                            return r;
                        }
                    });
            log("ROBOT-DISPATCH install:"
                    + " Application.onCreate capture OK");
        } catch (Throwable t) {
            log("ROBOT-DISPATCH MISS receiver"
                    + " registration hook: " + t);
        }
        ensureRegistered(app,
                "install-time Application");
    }

    private void ensureRegistered(Context ctx,
            String via) {
        if (receiverRegistered) {
            return;
        }
        synchronized (this) {
            if (receiverRegistered) {
                return;
            }
            try {
                Context app = ctx;
                try {
                    Context ac = ctx
                            .getApplicationContext();
                    if (ac != null) {
                        app = ac;
                    }
                } catch (Throwable ignored) {
                }
                hostCtx = app;
                BroadcastReceiver receiver =
                        new BroadcastReceiver() {
                    @Override
                    public void onReceive(
                            Context context,
                            Intent intent) {
                        handleDispatch(intent);
                    }
                };
                IntentFilter filter = new IntentFilter(
                        RobotTool.ACTION_ROBOT_DISPATCH);
                boolean ok = false;
                try {
                    // 发送方是 Aicy 进程（不同 uid），
                    // 接收器必须 exported。
                    Method m = Context.class.getMethod(
                            "registerReceiver",
                            BroadcastReceiver.class,
                            IntentFilter.class,
                            int.class);
                    // 2 = RECEIVER_EXPORTED
                    m.invoke(app, receiver, filter,
                            Integer.valueOf(2));
                    ok = true;
                } catch (Throwable t) {
                    try {
                        app.registerReceiver(receiver,
                                filter);
                        ok = true;
                    } catch (Throwable t2) {
                        log("ROBOT-DISPATCH"
                                + " registerReceiver"
                                + " failed: " + t2);
                    }
                }
                if (ok) {
                    receiverRegistered = true;
                    log("ROBOT-DISPATCH receiver"
                            + " registered in"
                            + " sceneengine (action="
                            + RobotTool
                                    .ACTION_ROBOT_DISPATCH
                            + ", via=" + via + ")");
                }
            } catch (Throwable t) {
                log("ROBOT-DISPATCH registerReceiver"
                        + " failed (via=" + via + "): "
                        + t);
            }
        }
    }

    /** ACK 回执：带 task_id 的派发才回（四点口径
     *  同探针）。定向 Aicy 包。 */
    private void sendAck(String taskId, boolean ok,
            String msg) {
        if (taskId == null || taskId.length() == 0) {
            return;
        }
        try {
            Context c = hostCtx;
            if (c == null) {
                log("ROBOT-DISPATCH ack skipped (no"
                        + " host ctx) task_id=" + taskId);
                return;
            }
            Intent ack = new Intent(ACTION_ROBOT_ACK);
            ack.setPackage(AICY_PKG);
            ack.putExtra("task_id", taskId);
            ack.putExtra("ok", ok);
            ack.putExtra("msg", msg);
            c.sendBroadcast(ack);
            log("ROBOT-DISPATCH ack sent task_id="
                    + taskId + " ok=" + ok + " msg="
                    + trunc(msg, 120));
        } catch (Throwable t) {
            log("ROBOT-DISPATCH ack failed task_id="
                    + taskId + ": " + t);
        }
    }

    private void handleDispatch(final Intent intent) {
        final String instruction = intent != null
                ? intent.getStringExtra("instruction")
                : null;
        final String pkg = intent != null
                ? intent.getStringExtra("package_name")
                : null;
        final String title = intent != null
                ? intent.getStringExtra("title") : null;
        final String taskId = intent != null
                ? intent.getStringExtra("task_id")
                : null;
        log("ROBOT-DISPATCH recv instruction="
                + trunc(instruction, 300)
                + " package_name=" + trunc(pkg, 200)
                + " title=" + trunc(title, 200)
                + " task_id=" + trunc(taskId, 80));
        final Method m = doAppOperation;
        final Object comp = companion;
        // companion 可为 null（route 1 的静态入口以
        // null 为接收者）——解析成功标志才是真闸门。
        if (m == null || !targetResolved) {
            log("ROBOT-DISPATCH abort: dispatch"
                    + " target not resolved"
                    + " (fingerprint missed at install)");
            sendAck(taskId, false,
                    "sceneengine dispatch target"
                            + " unresolved");
            return;
        }
        if (pkg == null || pkg.length() == 0
                || instruction == null
                || instruction.length() == 0) {
            log("ROBOT-DISPATCH abort: package_name"
                    + " or instruction empty");
            sendAck(taskId, false,
                    "package_name or instruction empty");
            return;
        }
        final String safeTitle = title != null
                ? title : "";
        new Thread(new Runnable() {
            @Override
            public void run() {
                // uid 与编辑器同款（目标应用的
                // ApplicationInfo.uid）；doAppOpera-
                // tion 收到 null 会自己再解析。
                Integer uid = null;
                Context c = hostCtx;
                if (c != null) {
                    try {
                        uid = c.getPackageManager()
                                .getPackageUid(pkg, 0);
                    } catch (Throwable t) {
                        log("ROBOT-DISPATCH uid"
                                + " resolve failed for "
                                + pkg + ": " + t
                                + " (passing null;"
                                + " doAppOperation"
                                + " retries itself)");
                    }
                }
                try {
                    log("ROBOT-DISPATCH invoke"
                            + " doAppOperation(title="
                            + trunc(safeTitle, 200)
                            + ", pkg=" + pkg
                            + ", query="
                            + trunc(instruction, 300)
                            + ", uid=" + uid
                            + ", isTrying=true)");
                    m.invoke(comp, safeTitle, pkg,
                            instruction, uid,
                            Boolean.TRUE);
                    log("ROBOT-DISPATCH invoke returned"
                            + " (callAbility is async)");
                    sendAck(taskId, true, "invoked");
                } catch (Throwable t) {
                    Throwable cause = t;
                    if (t instanceof
                            InvocationTargetException
                            && ((InvocationTargetException) t)
                                    .getCause() != null) {
                        cause = ((InvocationTargetException) t)
                                .getCause();
                    }
                    log("ROBOT-DISPATCH invoke FAILED: "
                            + cause);
                    sendAck(taskId, false,
                            "doAppOperation invoke"
                                    + " failed: "
                                    + cause);
                }
            }
        }, "robot-dispatch").start();
    }

    // --------------------------------------------------
    // 目标解析（探针 v0.12 五路防御口径）：编辑器
    // 的派发入口在 Kotlin companion 里，源码形状是
    // doAppOperation(String, String, String,
    // Integer, boolean)——装机版的类布局至少在
    // companion 字段名上与源码不同，任何单一反射
    // 猜测都不信，五路依次试、每路留痕。
    // --------------------------------------------------

    private boolean resolveTarget(Class<?> abilityCls) {
        // Route 1：外层类上的 @JvmStatic 静态方法。
        try {
            Method m = abilityCls.getDeclaredMethod(
                    "doAppOperation", String.class,
                    String.class, String.class,
                    Integer.class, boolean.class);
            if (Modifier.isStatic(m.getModifiers())) {
                m.setAccessible(true);
                companion = null;
                doAppOperation = m;
                log("ROBOT-DISPATCH resolve: route 1"
                        + " HIT (@JvmStatic static on"
                        + " outer class): " + m);
                return true;
            }
            log("ROBOT-DISPATCH resolve: route 1 found"
                    + " a non-static doAppOperation on"
                    + " the outer class, cannot use it"
                    + " directly: " + m);
        } catch (Throwable t) {
            log("ROBOT-DISPATCH resolve: route 1 miss"
                    + " (no 5-arg doAppOperation"
                    + " declared on the outer class: "
                    + t + ")");
        }

        // 定位 Companion 类（声明嵌套类优先，二进
        // 制名兜底）。
        Class<?> companionCls = null;
        for (Class<?> dc
                : abilityCls.getDeclaredClasses()) {
            if ("Companion".equals(dc.getSimpleName())) {
                companionCls = dc;
                break;
            }
        }
        if (companionCls == null) {
            try {
                companionCls = Class.forName(
                        abilityCls.getName()
                                + "$Companion",
                        false, cl);
            } catch (Throwable t) {
                log("ROBOT-DISPATCH resolve: Companion"
                        + " class lookup by name failed:"
                        + " " + t);
            }
        }
        if (companionCls == null) {
            log("ROBOT-DISPATCH resolve: no Companion"
                    + " class on "
                    + abilityCls.getName());
            return false;
        }
        log("ROBOT-DISPATCH resolve: Companion class = "
                + companionCls.getName());

        Object holder = null;
        int hitRoute = 0;

        // Route 2：外层类名为 "Companion" 的静态
        // 字段（标准 Kotlin 布局）。
        try {
            Field f = abilityCls.getDeclaredField(
                    "Companion");
            if (Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                Object v = f.get(null);
                if (v != null) {
                    holder = v;
                    hitRoute = 2;
                } else {
                    log("ROBOT-DISPATCH resolve:"
                            + " route 2 field value is"
                            + " null");
                }
            } else {
                log("ROBOT-DISPATCH resolve: route 2"
                        + " field is not static");
            }
        } catch (Throwable t) {
            log("ROBOT-DISPATCH resolve: route 2 miss:"
                    + " " + t);
        }

        // Route 3：外层类任意类型为 Companion 类的
        // 静态字段（字段名无关）。
        if (holder == null) {
            try {
                int statics = 0;
                for (Field f
                        : abilityCls.getDeclaredFields()) {
                    if (!Modifier.isStatic(
                            f.getModifiers())) {
                        continue;
                    }
                    statics++;
                    if (f.getType() != companionCls) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v != null) {
                        holder = v;
                        hitRoute = 3;
                        break;
                    }
                }
                if (holder == null) {
                    log("ROBOT-DISPATCH resolve: route"
                            + " 3 miss (scanned "
                            + statics + " static fields,"
                            + " none held a Companion"
                            + " instance)");
                }
            } catch (Throwable t) {
                log("ROBOT-DISPATCH resolve: route 3"
                        + " failed: " + t);
            }
        }

        // Route 4：Companion 类自己的静态 INSTANCE
        // 字段（object 式布局）。
        if (holder == null) {
            try {
                Field f = companionCls
                        .getDeclaredField("INSTANCE");
                if (Modifier.isStatic(
                        f.getModifiers())) {
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v != null) {
                        holder = v;
                        hitRoute = 4;
                    } else {
                        log("ROBOT-DISPATCH resolve:"
                                + " route 4 field value"
                                + " is null");
                    }
                } else {
                    log("ROBOT-DISPATCH resolve: route"
                            + " 4 field is not static");
                }
            } catch (Throwable t) {
                log("ROBOT-DISPATCH resolve: route 4"
                        + " miss: " + t);
            }
        }

        // Route 5：无参构造新建一个 Companion
        // （Kotlin companion 声明了私有无参构造）。
        if (holder == null) {
            try {
                Constructor<?> ctor = companionCls
                        .getDeclaredConstructor();
                ctor.setAccessible(true);
                holder = ctor.newInstance();
                hitRoute = 5;
            } catch (Throwable t) {
                log("ROBOT-DISPATCH resolve: route 5"
                        + " miss: " + t);
            }
        }

        if (holder == null) {
            log("ROBOT-DISPATCH resolve: all holder"
                    + " routes missed");
            return false;
        }
        log("ROBOT-DISPATCH resolve: holder via route "
                + hitRoute + ": "
                + holder.getClass().getName());

        Method m = findDoAppOperation(
                holder.getClass());
        if (m == null) {
            return false;
        }
        companion = holder;
        doAppOperation = m;
        log("ROBOT-DISPATCH resolve: target ready"
                + " (holder via route " + hitRoute
                + "): " + m);
        return true;
    }

    /** 在持有者类上按源码确切签名找
     *  doAppOperation（公开优先、声明兜底）；全失
     *  败时把同名候选全打进日志，装机版的真实签名
     *  无论如何都有据可查。 */
    private Method findDoAppOperation(
            Class<?> holderCls) {
        try {
            Method m = holderCls.getMethod(
                    "doAppOperation", String.class,
                    String.class, String.class,
                    Integer.class, boolean.class);
            log("ROBOT-DISPATCH method: " + m);
            return m;
        } catch (Throwable t) {
            log("ROBOT-DISPATCH method: getMethod"
                    + " missed (" + t
                    + "), trying declared");
        }
        try {
            Method m = holderCls.getDeclaredMethod(
                    "doAppOperation", String.class,
                    String.class, String.class,
                    Integer.class, boolean.class);
            m.setAccessible(true);
            log("ROBOT-DISPATCH method (declared): "
                    + m);
            return m;
        } catch (Throwable t) {
            log("ROBOT-DISPATCH method: declared"
                    + " lookup missed (" + t + ")");
        }
        StringBuilder sb = new StringBuilder();
        for (Method mm : holderCls.getDeclaredMethods()) {
            if (mm.getName().contains(
                    "doAppOperation")) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append(mm);
            }
        }
        log("ROBOT-DISPATCH method MISS on "
                + holderCls.getName() + ": no"
                + " (String,String,String,Integer,"
                + "boolean) doAppOperation; candidates:"
                + " " + (sb.length() > 0
                        ? sb.toString() : "(none)"));
        return null;
    }

    private static String trunc(String s, int n) {
        if (s == null) {
            return "null";
        }
        return s.length() <= n ? s
                : s.substring(0, n) + "…";
    }
}
