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
import java.lang.reflect.Method;

/**
 * v928: Agent 换供血 + 借识图的安装器（Aicy 主进程
 * com.meizu.voiceassistant only，自 TaskAgentProbe
 * v0.35 的 ProbeEntry 安装段移植）：
 *
 * - 换供血（SwapCore/ToolFix）：在原生 OpenAiCompat-
 *   ibleClient 的 chatStream/chat 上按 caller 分叉
 *   AGENT_CHAT；免费模式翻 caller 走原路、自带 Key
 *   模式分叉到分身客户端；序列化出口清洗 + 身份句
 *   替换。借道（QUICKPASS_SUMMARY）与未知来源一律
 *   透传——与 AicyBorrow 共存方式：同进程、不同钩
 *   子面（借道钩 routing.k 构造捕获 + 自己组请求直
 *   调；换供血钩 openai.j 的方法与序列化出口），
 *   借道的请求在分叉分类里被栈帧/caller 双判为
 *   borrow、原样放行，本版不动借道一行。
 * - 借识图（AicyVision）：被动捕获 IMAGE_ANALYSIS
 *   绑定客户端；ACTION_AICY_VISION_ASK 广播进来后
 *   按识图工具原路发 VISION_ANALYZE 流式请求，回
 *   ACTION_AICY_VISION_REPLY 给 NS。
 * - 机器人工具（v955，RobotTool）：把
 *   dispatch_task_robot 注册进 Aicy 的工具表，
 *   定义经 SwapCore 的序列化出口注入 + fork 点提
 *   示词广告双挂，执行走 sceneengine 的瘦身派发
 *   线（RobotDispatch）；门控 = 供血开 && 「Aicy
 *   任务机器人」开关开（配置同包推送，多带
 *   robotTool 一位）。
 * - 机器人换供血决策层（v956，RobotBrain）：接
 *   taskagent 的 BRAIN_ASK 广播，按「任务机器人
 *   换供血」开关与免费/自费档（配置同包推送，多
 *   带 brainSwap/brainMode/visionModel 三位）问
 *   借识图或自带 Key 视觉模型要每步动作，回
 *   BRAIN_REPLY；taskagent 侧的替换钩在
 *   PredictBrain。
 * - 配置：ACTION_AICY_SWAPCFG 整包推送（AgentSwap-
 *   Config），装完发一次 ACTION_AICY_SWAPREQ 索取。
 *
 * 子进程（识屏 picker 等）不装：Agent 与识图绑定
 * 都在主进程，子进程装了只会抢答/噪声（探针口径）。
 */
public class AgentSwap {
    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;
    private volatile java.util.Set<String> dexNameCache;

    public AgentSwap(XposedModule module, Application app,
            ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
    }

    private static String processName() {
        try {
            Object name = Class.forName(
                    "android.app.ActivityThread")
                    .getMethod("currentProcessName")
                    .invoke(null);
            return name == null ? null : name.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public void install() {
        String proc = processName();
        if (!"com.meizu.voiceassistant".equals(proc)) {
            try {
                module.log(4, "flymebobo",
                        "AgentSwap skipped in process " + proc
                                + " (main Aicy process only)");
            } catch (Throwable ignored) {
            }
            return;
        }
        SwapLog.init(module, app);
        registerConfigReceiver();
        installSwap2();
        installVisionCaptures();
        registerVisionReceiver();
        registerBrainReceiver();
        // v955: 机器人工具 dispatch_task_robot（探
        // 针 v0.66 验通后搬入）：注册轮询 + 注册表
        // 定位（Z 构造捕获装钩、反射兜底起线程）。
        // 门控在 RobotTool 内（供血开 && 机器人开
        // 关开），两关没开时轮询只摘不插、无副作用。
        try {
            RobotTool.ensureStarted(cl, module, app);
            installRobotRegistryCapture();
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL start failed: " + t);
        }
        // 装完向 App 进程索取一次配置（NS 未起时靠它
        // 启动/设置变更时的推送补上，闸门另有镜像兜底）。
        try {
            Intent req = new Intent(
                    AicyBorrow.ACTION_AICY_SWAPREQ);
            req.setPackage("com.chenan.flymebobo");
            app.sendBroadcast(req);
            SwapLog.i("SWAP2 config request sent");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 config request failed: " + t);
        }
        SwapLog.i("AgentSwap install done (v928)");
    }

    // ------------------------------------------------------------------
    // 配置接收（App 进程整包推送）
    // ------------------------------------------------------------------

    private void registerConfigReceiver() {
        try {
            IntentFilter filter = new IntentFilter(
                    AicyBorrow.ACTION_AICY_SWAPCFG);
            BroadcastReceiver receiver =
                    new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context,
                                Intent intent) {
                            if (intent == null) {
                                return;
                            }
                            try {
                                AgentSwapConfig.update(
                                        intent.getBooleanExtra(
                                                "enabled",
                                                false),
                                        intent.getStringExtra(
                                                "mode"),
                                        intent.getStringExtra(
                                                "key"),
                                        intent.getStringExtra(
                                                "base"),
                                        intent.getStringExtra(
                                                "model"),
                                        intent.getBooleanExtra(
                                                "robotTool",
                                                false),
                                        intent.getBooleanExtra(
                                                "brainSwap",
                                                false),
                                        intent.getStringExtra(
                                                "brainMode"),
                                        intent.getStringExtra(
                                                "visionModel"));
                            } catch (Throwable t) {
                                SwapLog.i("SWAP2 config"
                                        + " update failed: "
                                        + t);
                            }
                        }
                    };
            registerExported(app, receiver, filter);
            SwapLog.i("SWAP2 config receiver registered");
        } catch (Throwable t) {
            SwapLog.i("SWAP2 config receiver failed: " + t);
        }
    }

    private static void registerExported(Context ctx,
            BroadcastReceiver receiver, IntentFilter filter) {
        try {
            Method m = Context.class.getMethod(
                    "registerReceiver",
                    BroadcastReceiver.class,
                    IntentFilter.class, int.class);
            // 2 = RECEIVER_EXPORTED
            m.invoke(ctx, receiver, filter,
                    Integer.valueOf(2));
        } catch (Throwable t) {
            ctx.registerReceiver(receiver, filter);
        }
    }

    // ------------------------------------------------------------------
    // 借识图触发（NS 广播 -> AicyVision -> 回执广播）
    // ------------------------------------------------------------------

    private void registerVisionReceiver() {
        try {
            IntentFilter filter = new IntentFilter(
                    AicyBorrow.ACTION_AICY_VISION_ASK);
            BroadcastReceiver receiver =
                    new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context,
                                final Intent intent) {
                            if (intent == null) {
                                return;
                            }
                            final String id = intent
                                    .getStringExtra("id");
                            if (id == null) {
                                return;
                            }
                            final String system = intent
                                    .getStringExtra("system");
                            final String user = intent
                                    .getStringExtra("user");
                            final byte[] img = intent
                                    .getByteArrayExtra(
                                            "img");
                            SwapLog.i("VISION-BORROW recv"
                                    + " (ask from NS) id="
                                    + id + " imgBytes="
                                    + (img == null ? -1
                                            : img.length));
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    handleVisionAsk(id,
                                            system, user,
                                            img);
                                }
                            }, "aicy-vision-borrow").start();
                        }
                    };
            registerExported(app, receiver, filter);
            SwapLog.i("VISION-BORROW receiver registered");
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW receiver failed: " + t);
        }
    }

    // ------------------------------------------------------------------
    // v956: 机器人换供血的决策层触发（taskagent 广播
    // BRAIN_ASK -> RobotBrain -> BRAIN_REPLY 回包；
    // 自探针 installBrainSwap 的接收器移植，决策本
    // 体在 RobotBrain，配置读 AgentSwapConfig 整包
    // 推送，无独立 BRAIN_CFG 接收——本进程的配置通
    // 道就是 SWAPCFG）。
    // ------------------------------------------------------------------

    private void registerBrainReceiver() {
        try {
            IntentFilter filter = new IntentFilter(
                    AicyBorrow.ACTION_BRAIN_ASK);
            BroadcastReceiver receiver =
                    new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context,
                                Intent intent) {
                            if (intent == null) {
                                return;
                            }
                            final int step = intent
                                    .getIntExtra("step", -1);
                            final long token = intent
                                    .getLongExtra("token", 0L);
                            final String imagePath = intent
                                    .getStringExtra(
                                            "image_path");
                            final String instruction = intent
                                    .getStringExtra(
                                            "instruction");
                            final String taskTitle = intent
                                    .getStringExtra(
                                            "task_title");
                            final String appName = intent
                                    .getStringExtra(
                                            "app_name");
                            final String pkgName = intent
                                    .getStringExtra(
                                            "package_name");
                            final String sessionId = intent
                                    .getStringExtra(
                                            "session_id");
                            final Context replyCtx = context;
                            SwapLog.i("PREDICT-BRAIN ask"
                                    + " received: step="
                                    + step + " image="
                                    + imagePath
                                    + " instruction=\""
                                    + instruction + "\"");
                            Thread t = new Thread(
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            RobotBrain
                                                    .handleAsk(
                                                            cl,
                                                            replyCtx,
                                                            step,
                                                            token,
                                                            imagePath,
                                                            instruction,
                                                            taskTitle,
                                                            appName,
                                                            pkgName,
                                                            sessionId);
                                        }
                                    }, "robot-brain-ask");
                            t.setDaemon(true);
                            t.start();
                        }
                    };
            registerExported(app, receiver, filter);
            SwapLog.i("PREDICT-BRAIN receiver registered");
        } catch (Throwable t) {
            SwapLog.i("PREDICT-BRAIN receiver failed: "
                    + t);
        }
    }

    // ------------------------------------------------------------------
    // v955: 机器人工具的注册表定位装机（自探针
    // ProbeEntry.installToolRegistryHook +
    // kickToolRegistryLocate 移植）：route 4 = 钩
    // Z 的全部声明构造器，宿主每建一个 Z 实例就把
    // 它交给 RobotTool.noteZInstance 读 b；routes
    // 1–3 是纯反射兜底，读 Z 静态字段可能触发其
    // <clinit>（构建约 75 个工具对象），放工作线
    // 程上跑。装钩本身不初始化 Z。
    // ------------------------------------------------------------------

    private void installRobotRegistryCapture() {
        try {
            Class<?> z = Class.forName(
                    "com.flyme.agentos.agent.core.tool.Z",
                    false, cl);
            int n = 0;
            for (Constructor<?> ctor
                    : z.getDeclaredConstructors()) {
                try {
                    module.hook(ctor).intercept(
                            new XposedInterface.Hooker() {
                                @Override
                                public Object intercept(
                                        XposedInterface.Chain chain)
                                        throws Throwable {
                                    Object r = chain.proceed();
                                    try {
                                        RobotTool
                                                .noteZInstance(
                                                        chain
                                                                .getThisObject());
                                    } catch (Throwable ignored) {
                                    }
                                    return r;
                                }
                            });
                    n++;
                } catch (Throwable t) {
                    SwapLog.i("ROBOT-TOOL registry: Z"
                            + " ctor hook failed for "
                            + ctor + ": " + t);
                }
            }
            if (n > 0) {
                SwapLog.i("ROBOT-TOOL registry: Z ctor"
                        + " capture installed (" + n + ")");
            } else {
                // v992: 13.0.87 起 Z 被洗成序列化持
                // 有类（无可钩构造）——这不是故障，
                // 是注册表搬家（真身在同包其他类，
                // 形状未变）。route 4 关，显式武装
                // 结构候选捕获接棒。
                SwapLog.i("ROBOT-TOOL registry: Z has"
                        + " no hookable constructors"
                        + " (host reshaped it) — route 4"
                        + " off, structural candidate"
                        + " capture armed");
                RobotTool.armStructuralCapture();
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL registry: Z ctor hook"
                    + " install failed (class load): "
                    + t);
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    RobotTool.kickSelfLocate(cl,
                            "AgentSwap install");
                } catch (Throwable ignored) {
                }
            }
        }, "robottool-locate");
        t.setDaemon(true);
        t.start();
    }

    private void handleVisionAsk(String id, String system,
            String user, byte[] img) {
        if (img == null || img.length == 0) {
            visionReply(id, null, "no-bytes");
            return;
        }
        String dataUrl = "data:image/jpeg;base64,"
                + android.util.Base64.encodeToString(img,
                        android.util.Base64.NO_WRAP);
        try {
            AicyVision.run(cl, system, user, dataUrl,
                    new AicyVision.Callback() {
                        @Override
                        public void onOk(String content) {
                            visionReply(id, content, null);
                        }

                        @Override
                        public void onFail(String stage,
                                String why) {
                            visionReply(id, null,
                                    stage + ": " + why);
                        }
                    });
        } catch (Throwable t) {
            visionReply(id, null, "run: " + t);
        }
    }

    private void visionReply(String id, String text,
            String err) {
        try {
            Intent it = new Intent(
                    AicyBorrow.ACTION_AICY_VISION_REPLY);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("id", id);
            if (text != null) {
                it.putExtra("text", text);
            }
            if (err != null) {
                String e = err.length() > 300
                        ? err.substring(0, 300) : err;
                it.putExtra("err", e);
            }
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // 换供血钩子（自探针 ProbeEntry.installSwap2 移植）：
    // 原生客户端的 chatStream / chat 按 caller 分叉，
    // close 时退休分身，路由解析只观察不改写。
    // v1360：客户类与 chatStream 方法按形状找，不按
    // 混淆名找——Aicy 每版都改名（13.0.82 请求 d7.i、
    // 13.0.87 请求 d7.j、13.0.97 客户类 j→k 且请求
    // d7.j），写死名字每版都失效；直取名拿到的类没
    // 有候选方法时不直接退，走 continuation 兜底再找。
    // ------------------------------------------------------------------

    // v1360：chatStream 候选方法，按 (a) d7.i 快路 →
    // (b) 形状（1 参、返回含 flow、参数是非 JDK 类）
    // → (c) 参数带 caller 枚举的顺序找；都没有返回
    // null。纯逻辑，供 Test1360 直接验。
    static Method pickChatStreamMethod(Class<?> client) {
        if (client == null) {
            return null;
        }
        Method anyStreamM = null;
        for (Method m : client.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1
                    && m.getReturnType() != void.class
                    && !m.getReturnType().isPrimitive()
                    && p[0].getName().equals("d7.i")) {
                if (m.getReturnType().getName()
                        .contains("flow")) {
                    return m;
                } else if (anyStreamM == null) {
                    anyStreamM = m;
                }
            }
        }
        if (anyStreamM != null) {
            return anyStreamM;
        }
        for (Method m : client.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1
                    && m.getReturnType() != void.class
                    && !m.getReturnType().isPrimitive()
                    && m.getReturnType().getName()
                            .toLowerCase(java.util.Locale.ROOT)
                            .contains("flow")
                    && !p[0].isPrimitive()
                    && !p[0].getName().startsWith("java.")) {
                return m;
            }
        }
        for (Method m : client.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1
                    && m.getReturnType() != void.class
                    && !m.getReturnType().isPrimitive()
                    && !p[0].isPrimitive()
                    && SwapCore.hasCallerEnum(p[0])) {
                return m;
            }
        }
        return null;
    }

    // v1360：0 参 void close 方法；没有返回 null。
    static Method findCloseMethod(Class<?> client) {
        if (client == null) {
            return null;
        }
        for (Method m : client.getDeclaredMethods()) {
            if (m.getParameterTypes().length == 0
                    && m.getReturnType() == void.class
                    && "close".equals(m.getName())) {
                return m;
            }
        }
        return null;
    }

    // v1360：MISS 诊断用的方法表——每个声明方法的
    // 「名(参数类型)返回类型」，分号隔开。纯逻辑，
    // 供 Test1360 直接验。
    static String describeClientMethods(Class<?> client) {
        if (client == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder();
        for (Method m : client.getDeclaredMethods()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(m.getName()).append("(");
            Class<?>[] p = m.getParameterTypes();
            for (int i = 0; i < p.length; i++) {
                if (i > 0) {
                    sb.append(",");
                }
                sb.append(p[i].getName());
            }
            sb.append(")").append(m.getReturnType().getName());
        }
        return sb.toString();
    }

    // v1360：本机 Aicy（com.meizu.voiceassistant）的
    // 版本「versionName/versionCode」，拿不到返回
    // "unknown"。只供 MISS 诊断行用。
    private String aicyVersionString() {
        try {
            android.content.pm.PackageInfo pi = app
                    .getPackageManager()
                    .getPackageInfo(
                            "com.meizu.voiceassistant", 0);
            if (pi != null) {
                return pi.versionName + "/" + pi.versionCode;
            }
        } catch (Throwable ignored) {
        }
        return "unknown";
    }

    private void installSwap2() {
        try {
            Class<?> client = null;
            String via = null;
            Method chatStreamM = null;
            Throwable directErr = null;
            try {
                client = Class.forName(
                        "com.flyme.agentos.llm.impl.openai.j",
                        false, cl);
                via = "direct name";
                chatStreamM = pickChatStreamMethod(client);
            } catch (Throwable t) {
                directErr = t;
            }
            if (chatStreamM == null) {
                String[] contNames = {
                        "com.flyme.agentos.llm.impl.openai"
                                + ".OpenAiCompatibleClient"
                                + "$chatStream$1",
                        "com.flyme.agentos.llm.impl.openai"
                                + ".OpenAiCompatibleClient"
                                + "$executeChatStream$1",
                        "com.flyme.agentos.llm.impl.openai"
                                + ".OpenAiCompatibleClient$chat$1",
                };
                for (String cn : contNames) {
                    try {
                        Class<?> cont = Class.forName(cn,
                                false, cl);
                        Field f0 = cont.getDeclaredField(
                                "this$0");
                        client = f0.getType();
                        via = cn + " this$0";
                        chatStreamM =
                                pickChatStreamMethod(client);
                        if (chatStreamM != null) {
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (chatStreamM == null) {
                if (client == null) {
                    SwapLog.i("SWAP2 MISS"
                            + " OpenAiCompatibleClient"
                            + " (direct name failed: " + directErr
                            + "; continuation this$0 routes"
                            + " all failed)");
                } else {
                    SwapLog.i("SWAP2 MISS chatStream method on "
                            + client.getName()
                            + " (no 1-arg request method returning"
                            + " an object; methods: "
                            + describeClientMethods(client)
                            + "; aicy=" + aicyVersionString()
                            + ")");
                }
                return;
            }
            Class<?> contCls = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            Method chatM = null;
            Method closeM = findCloseMethod(client);
            Class<?> reqCls =
                    chatStreamM.getParameterTypes()[0];
            for (Method m : client.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 2 && p[0] == reqCls
                        && p[1] == contCls) {
                    chatM = m;
                    break;
                }
            }
            SwapLog.i("SWAP2 INSTALL"
                    + " OpenAiCompatibleClient: "
                    + client.getName() + " via " + via
                    + " reqClass=" + reqCls.getName()
                    + " chatStream=" + chatStreamM.getName()
                    + " chat=" + (chatM == null ? "?"
                            : chatM.getName())
                    + " close=" + (closeM == null ? "?"
                            : closeM.getName()));
            final Method fsm = chatStreamM;
            module.hook(fsm).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            try {
                                Object forked = SwapCore
                                        .forkChatStream(cl,
                                                module,
                                                chain
                                                        .getThisObject(),
                                                chain.getArg(0),
                                                fsm);
                                if (forked != null) {
                                    return forked;
                                }
                            } catch (Throwable t) {
                                SwapLog.i("SWAP2 chatStream"
                                        + " hooker error: " + t
                                        + " -> fail-open"
                                        + " original");
                            }
                            return chain.proceed();
                        }
                    });
            SwapLog.i("SWAP2 INSTALL chatStream fork hook:"
                    + " OK");
            // v960: 供血灯装配见证（ack 行携带）。
            AgentSwapConfig.noteForkHookOk();
            if (chatM != null) {
                final Method cm = chatM;
                module.hook(cm).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain
                                            chain)
                                    throws Throwable {
                                try {
                                    Object[] r = SwapCore
                                            .forkChat(cl,
                                                    module,
                                                    chain
                                                            .getThisObject(),
                                                    chain
                                                            .getArg(0),
                                                    chain
                                                            .getArg(1),
                                                    cm);
                                    if (r != null) {
                                        return r[0];
                                    }
                                } catch (Throwable t) {
                                    SwapLog.i("SWAP2 chat"
                                            + " hooker error: "
                                            + t
                                            + " -> fail-open"
                                            + " original");
                                }
                                return chain.proceed();
                            }
                        });
                SwapLog.i("SWAP2 INSTALL chat fork hook: OK");
            }
            if (closeM != null) {
                module.hook(closeM).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain
                                            chain)
                                    throws Throwable {
                                Object r = chain.proceed();
                                try {
                                    SwapCore.onOriginalClosed(
                                            chain
                                                    .getThisObject());
                                } catch (Throwable ignored) {
                                }
                                return r;
                            }
                        });
                SwapLog.i("SWAP2 INSTALL close hook: OK");
            }
            // 路由观察（只记日志，不改写——CHAT 绑定与
            // 借道共用，改写会把借道也带走）。
            try {
                Method res = SwapCore.resolveResolutionMethod(
                        cl, client);
                if (res != null) {
                    module.hook(res).intercept(
                            new XposedInterface.Hooker() {
                                @Override
                                public Object intercept(
                                        XposedInterface.Chain
                                                chain)
                                        throws Throwable {
                                    Object out =
                                            chain.proceed();
                                    try {
                                        SwapCore
                                                .observeResolution(
                                                        chain
                                                                .getArg(0),
                                                        out);
                                    } catch (Throwable
                                            ignored) {
                                    }
                                    return out;
                                }
                            });
                    SwapLog.i("SWAP2 INSTALL observatory"
                            + " hook: OK");
                }
            } catch (Throwable t) {
                SwapLog.i("SWAP2 MISS observatory install: "
                        + t + " (swap itself unaffected)");
            }
            installSwap2Clean(client, reqCls);
        } catch (Throwable t) {
            SwapLog.i("SWAP2 MISS install failed: " + t);
        }
    }

    // ------------------------------------------------------------------
    // 序列化出口清洗（自探针 ProbeEntry.installSwap2Clean
    // 移植）：全部聊天请求只经一个序列化方法出门，按
    // 结构定位它并钩住；SwapCore.cleanGate 逐请求裁决
    // （换供血开 + AGENT_CHAT 才洗），免费模式走
    // identityOnlyGate 只换身份句，多模态请求只观察
    // 落盘。定位不到 -> MISS 行 + 全部直通。
    // ------------------------------------------------------------------

    private static final class SerCand {
        Method m;
        int osIdx;
        int reqIdx;
    }

    private void installSwap2Clean(Class<?> clientCls,
            final Class<?> reqCls) {
        try {
            java.util.List<SerCand> cands =
                    new java.util.ArrayList<>();
            String[] direct = {"H9.c", "D9.c"};
            for (String dn : direct) {
                Class<?> c = tryLoadClass(dn);
                if (c != null) {
                    collectSerializer(c, reqCls, false,
                            cands);
                }
            }
            collectSerializer(clientCls, reqCls, false,
                    cands);
            collectSerializer(reqCls, reqCls, false,
                    cands);
            if (!cands.isEmpty()) {
                hookSerializers(cands, "direct");
                return;
            }
            SwapLog.i("SWAP2 clean: direct candidates"
                    + " missed, scanning dex in background");
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        scanSerializers(reqCls);
                    } catch (Throwable th) {
                        SwapLog.i("SWAP2 MISS clean"
                                + " serializer (scan crashed: "
                                + th + ") -> no request"
                                + " cleaning, all passthrough");
                    }
                }
            }, "swap2-clean-scan");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            SwapLog.i("SWAP2 MISS clean install failed: " + t
                    + " -> no request cleaning");
        }
    }

    private void scanSerializers(Class<?> reqCls) {
        java.util.List<String> ordered =
                new java.util.ArrayList<>(dexClassNames());
        ordered.sort(new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int pa = serializerPhase(a);
                int pb = serializerPhase(b);
                if (pa != pb) {
                    return pa - pb;
                }
                return a.length() - b.length();
            }
        });
        long deadline = System.currentTimeMillis()
                + 120_000L;
        java.util.List<SerCand> found =
                new java.util.ArrayList<>();
        for (boolean broad : new boolean[]{false, true}) {
            int scanned = 0;
            for (String name : ordered) {
                if (scanned % 256 == 0
                        && System.currentTimeMillis()
                                > deadline) {
                    SwapLog.i("SWAP2 clean scan: deadline"
                            + " hit (broad=" + broad
                            + ", scanned=" + scanned + ")");
                    break;
                }
                scanned++;
                Class<?> c = tryLoadClass(name);
                if (c == null) {
                    continue;
                }
                collectSerializer(c, reqCls, broad, found);
            }
            SwapLog.i("SWAP2 clean scan pass (broad=" + broad
                    + "): scanned=" + scanned
                    + " candidates=" + found.size());
            if (!found.isEmpty()) {
                break;
            }
        }
        if (found.isEmpty()) {
            SwapLog.i("SWAP2 MISS clean serializer (no"
                    + " (OutputStream, request, boolean)"
                    + " writer found in dex) -> no request"
                    + " cleaning, all passthrough");
            return;
        }
        hookSerializers(found, "dex scan");
    }

    private static int serializerPhase(String name) {
        if (name.length() <= 12) {
            return 0;
        }
        if (name.contains("flyme")
                || name.contains("agentos")
                || name.contains("meizu")) {
            return 1;
        }
        return 2;
    }

    private void collectSerializer(Class<?> c,
            Class<?> reqCls, boolean broad,
            java.util.List<SerCand> out) {
        if (c == null) {
            return;
        }
        Method[] ms;
        try {
            ms = c.getDeclaredMethods();
        } catch (Throwable t) {
            return;
        }
        for (Method m : ms) {
            if (m.isSynthetic() || m.isBridge()) {
                continue;
            }
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 3) {
                continue;
            }
            int os = -1, rq = -1, bo = -1;
            int osN = 0, rqN = 0, boN = 0;
            for (int i = 0; i < 3; i++) {
                if (java.io.OutputStream.class
                        .isAssignableFrom(p[i])) {
                    os = i;
                    osN++;
                } else if (p[i] == reqCls
                        || (broad && !p[i].isPrimitive()
                                && SwapCore.hasCallerEnum(
                                        p[i]))) {
                    rq = i;
                    rqN++;
                } else if (p[i] == boolean.class
                        || p[i] == Boolean.class) {
                    bo = i;
                    boN++;
                }
            }
            if (osN != 1 || rqN != 1 || boN != 1) {
                continue;
            }
            boolean dup = false;
            for (SerCand sc : out) {
                if (sc.m.equals(m)) {
                    dup = true;
                    break;
                }
            }
            if (dup) {
                continue;
            }
            SerCand sc = new SerCand();
            sc.m = m;
            sc.osIdx = os;
            sc.reqIdx = rq;
            out.add(sc);
            SwapLog.i("SWAP2 clean candidate: "
                    + c.getName() + "." + m.getName()
                    + " returns "
                    + m.getReturnType().getSimpleName()
                    + " (stream arg " + os + ", request arg "
                    + rq + ", broad=" + broad + ")");
        }
    }

    private void hookSerializers(
            java.util.List<SerCand> cands, String via) {
        int hooked = 0;
        for (SerCand sc : cands) {
            if (hooked >= 4) {
                SwapLog.i("SWAP2 clean: candidate not hooked"
                        + " (cap 4): " + sc.m);
                continue;
            }
            try {
                hookSerializer(sc);
                hooked++;
            } catch (Throwable t) {
                SwapLog.i("SWAP2 clean hook failed for "
                        + sc.m + ": " + t);
            }
        }
        if (hooked == 0) {
            SwapLog.i("SWAP2 MISS clean serializer"
                    + " (candidates via " + via
                    + " but no hook installed) -> no request"
                    + " cleaning");
        }
    }

    private void hookSerializer(final SerCand sc) {
        sc.m.setAccessible(true);
        module.hook(sc.m).intercept(
                new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(
                            XposedInterface.Chain chain)
                            throws Throwable {
                        Object req = null;
                        try {
                            req = chain.getArg(sc.reqIdx);
                        } catch (Throwable ignored) {
                        }
                        boolean fullClean = SwapCore
                                .cleanGate(module, req);
                        boolean idOnly = !fullClean
                                && SwapCore.identityOnlyGate(
                                        module, req);
                        String mmKind = (!fullClean
                                && !idOnly)
                                ? SwapCore.mmKindOf(req)
                                : null;
                        if (!fullClean && !idOnly
                                && mmKind == null) {
                            return chain.proceed();
                        }
                        Object osArg;
                        try {
                            osArg = chain.getArg(sc.osIdx);
                        } catch (Throwable t) {
                            return chain.proceed();
                        }
                        if (!(osArg
                                instanceof
                                java.io.OutputStream)) {
                            return chain.proceed();
                        }
                        SwapCore.CleanBufferStream wrap =
                                new SwapCore.CleanBufferStream(
                                        (java.io.OutputStream)
                                                osArg);
                        wrap.identityOnly = idOnly;
                        if (mmKind != null) {
                            wrap.mmObserve = true;
                            wrap.mmKind = mmKind;
                        }
                        Object[] args =
                                chain.getArgs().toArray();
                        args[sc.osIdx] = wrap;
                        Object r;
                        try {
                            r = chain.proceed(args);
                        } catch (Throwable t) {
                            SwapCore.abortClean(wrap);
                            throw t;
                        }
                        SwapCore.finishClean(wrap, module);
                        return r;
                    }
                });
        SwapLog.i("SWAP2 INSTALL clean hook: "
                + sc.m.getDeclaringClass().getName() + "."
                + sc.m.getName() + " (stream arg " + sc.osIdx
                + ", request arg " + sc.reqIdx + ")");
        // v960: 供血灯装配见证（ack 行携带）。
        AgentSwapConfig.noteCleanHookOk();
    }

    // ------------------------------------------------------------------
    // 借识图被动捕获（自探针 ProbeEntry.installVision-
    // Captures 移植）：路由器构造 / 绑定表 / 绑定物化 /
    // 原始客户端 chat 四条腿，只记不拦。
    // ------------------------------------------------------------------

    private void installVisionCaptures() {
        // Leg 1: 路由器（routing.b）构造。
        try {
            Class<?> routerCls = Class.forName(
                    "com.flyme.agentos.llm.impl.routing.b",
                    false, cl);
            int hooked = 0;
            for (Constructor<?> ctor
                    : routerCls.getDeclaredConstructors()) {
                module.hook(ctor).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain
                                            chain)
                                    throws Throwable {
                                Object r = chain.proceed();
                                try {
                                    AicyVision.noteRouter(
                                            chain
                                                    .getThisObject());
                                } catch (Throwable ignored) {
                                }
                                return r;
                            }
                        });
                hooked++;
            }
            SwapLog.i("VISION-BORROW capture hook: router"
                    + " ctor x" + hooked + " on "
                    + routerCls.getName());
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW MISS router ctor"
                    + " capture: " + t
                    + " (binding/client legs may still"
                    + " serve)");
        }

        // 绑定类（routing.l）：直名优先，续体 this$0 兜底。
        Class<?> bindingCls = null;
        try {
            bindingCls = Class.forName(
                    "com.flyme.agentos.llm.impl.routing.l",
                    false, cl);
        } catch (Throwable ignored) {
        }
        if (bindingCls == null) {
            try {
                Class<?> cont = Class.forName(
                        "com.flyme.agentos.llm.impl.routing"
                                + ".LlmBindings$LlmClientBinding"
                                + "$delegateSlot$2",
                        false, cl);
                Field f0 = cont.getDeclaredField("this$0");
                bindingCls = f0.getType();
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW MISS binding class"
                        + " resolution: " + t);
            }
        }

        if (bindingCls != null) {
            // Leg 2a: 绑定表方法（无参返回 Map）跑完后
            // 扫表找 IMAGE_ANALYSIS 绑定。
            try {
                Method mapM = null;
                for (Class<?> c = bindingCls.getSuperclass();
                        c != null && mapM == null;
                        c = c.getSuperclass()) {
                    for (Method m : c.getDeclaredMethods()) {
                        if (m.getParameterTypes().length == 0
                                && java.util.Map.class
                                        .isAssignableFrom(
                                                m
                                                        .getReturnType())) {
                            mapM = m;
                            break;
                        }
                    }
                }
                if (mapM != null) {
                    final Method mm = mapM;
                    module.hook(mm).intercept(
                            new XposedInterface.Hooker() {
                                @Override
                                public Object intercept(
                                        XposedInterface.Chain
                                                chain)
                                        throws Throwable {
                                    Object out =
                                            chain.proceed();
                                    try {
                                        if (out
                                                instanceof
                                                java.util.Map) {
                                            for (Object e
                                                    : ((java.util
                                                            .Map<?, ?>)
                                                                    out)
                                                            .entrySet()) {
                                                Object k =
                                                        ((java.util
                                                                .Map
                                                                .Entry<
                                                                        ?,
                                                                        ?>)
                                                                        e)
                                                                .getKey();
                                                if (k
                                                        instanceof
                                                        Enum
                                                        && "IMAGE_ANALYSIS"
                                                                .equals(
                                                                        ((Enum<?>)
                                                                                k)
                                                                                .name())) {
                                                    AicyVision
                                                            .noteBinding(
                                                                    ((java
                                                                            .util
                                                                            .Map
                                                                            .Entry<
                                                                                    ?,
                                                                                    ?>)
                                                                                    e)
                                                                                            .getValue());
                                                }
                                            }
                                        }
                                    } catch (Throwable
                                            ignored) {
                                    }
                                    return out;
                                }
                            });
                    SwapLog.i("VISION-BORROW capture hook:"
                            + " bindings map method "
                            + mm.getName() + " on "
                            + mm.getDeclaringClass().getName());
                } else {
                    SwapLog.i("VISION-BORROW MISS bindings"
                            + " map method on "
                            + bindingCls.getName()
                            + " superclass chain");
                }
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW MISS bindings map"
                        + " capture: " + t);
            }

            // Leg 2b: 绑定自身的客户端物化方法。
            try {
                int hooked = 0;
                for (Method m
                        : bindingCls.getDeclaredMethods()) {
                    if (m.getParameterTypes().length != 0
                            || m.getReturnType() == void.class
                            || m.getReturnType()
                                    .getName()
                                    .equals("a7.h")) {
                        continue;
                    }
                    final Method mm = m;
                    module.hook(mm).intercept(
                            new XposedInterface.Hooker() {
                                @Override
                                public Object intercept(
                                        XposedInterface.Chain
                                                chain)
                                        throws Throwable {
                                    Object out =
                                            chain.proceed();
                                    try {
                                        Object self = chain
                                                .getThisObject();
                                        if (self != null
                                                && isImageAnalysisBinding(
                                                        self)) {
                                            AicyVision
                                                    .noteBinding(
                                                            self);
                                            if (out != null) {
                                                AicyVision
                                                        .noteClient(
                                                                out);
                                            }
                                        }
                                    } catch (Throwable
                                            ignored) {
                                    }
                                    return out;
                                }
                            });
                    hooked++;
                }
                SwapLog.i("VISION-BORROW capture hook:"
                        + " binding materialise methods x"
                        + hooked + " on "
                        + bindingCls.getName());
            } catch (Throwable t) {
                SwapLog.i("VISION-BORROW MISS binding"
                        + " materialise capture: " + t);
            }
        }

        // Leg 3: 原始客户端（openai.j）的 chat 方法——
        // 兜底腿，截获最后一个实例。
        try {
            Class<?> clientCls = null;
            try {
                clientCls = Class.forName(
                        "com.flyme.agentos.llm.impl.openai.j",
                        false, cl);
            } catch (Throwable t) {
                String[] contNames = {
                        "com.flyme.agentos.llm.impl.openai"
                                + ".OpenAiCompatibleClient"
                                + "$chatStream$1",
                        "com.flyme.agentos.llm.impl.openai"
                                + ".OpenAiCompatibleClient$chat$1",
                };
                for (String cn : contNames) {
                    try {
                        Class<?> cont = Class.forName(cn,
                                false, cl);
                        Field f0 = cont.getDeclaredField(
                                "this$0");
                        clientCls = f0.getType();
                        break;
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (clientCls == null) {
                SwapLog.i("VISION-BORROW MISS raw client"
                        + " class (fallback leg retired:"
                        + " no raw client class by name or"
                        + " continuation this$0)");
                return;
            }
            Class<?> contCls = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            // v992: 谓词放宽到宿主真实形状——两版
            // openai.j 的 chat 方法描述符末参都是
            // ContinuationImpl（Continuation 的实现
            // 类）而非 Continuation 本体，旧版写死
            // p[1] == Continuation 恒不命中（v986 起
            // 真机日志每版必 MISS）；改可赋值判定 +
            // 类层级/接口遍历（与 AicyVision.
            // findChatMethod 同口径）。
            Method chatM = null;
            for (Class<?> c = clientCls; c != null
                    && chatM == null;
                    c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 2
                            && contCls.isAssignableFrom(
                                    p[1])
                            && SwapCore.hasCallerEnum(
                                    p[0])) {
                        chatM = m;
                        break;
                    }
                }
            }
            if (chatM == null) {
                SwapLog.i("VISION-BORROW MISS raw client"
                        + " chat method on "
                        + clientCls.getName()
                        + " (no (request, Continuation*)"
                        + " shaped method in hierarchy —"
                        + " fallback leg retired)");
                return;
            }
            module.hook(chatM).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            try {
                                AicyVision.noteSharedClient(
                                        chain.getThisObject());
                            } catch (Throwable ignored) {
                            }
                            return chain.proceed();
                        }
                    });
            SwapLog.i("VISION-BORROW capture hook: raw"
                    + " client chat " + chatM.getName()
                    + "(" + chatM.getParameterTypes()[0]
                            .getSimpleName()
                    + ", "
                    + chatM.getParameterTypes()[1]
                            .getSimpleName()
                    + ") on " + clientCls.getName()
                    + " (fallback leg, v992"
                    + " continuation-assignable match)");
        } catch (Throwable t) {
            SwapLog.i("VISION-BORROW MISS raw client"
                    + " capture: " + t);
        }
    }

    private static boolean isImageAnalysisBinding(
            Object binding) {
        try {
            for (Field f : binding.getClass()
                    .getDeclaredFields()) {
                if (!f.getType().getName().equals(
                        "com.flyme.agentos.core"
                                + ".ModelFunction")) {
                    continue;
                }
                f.setAccessible(true);
                Object v = f.get(binding);
                return v instanceof Enum
                        && "IMAGE_ANALYSIS".equals(
                                ((Enum<?>) v).name());
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 辅助（自探针 ProbeEntry 移植）
    // ------------------------------------------------------------------

    private Class<?> tryLoadClass(String name) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findFieldUp(Class<?> c,
            String name) throws NoSuchFieldException {
        Class<?> cur = c;
        while (cur != null) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                cur = cur.getSuperclass();
            }
        }
        throw new NoSuchFieldException(
                name + " in " + c.getName());
    }

    /** 宿主 dex 类名全集（pathList -> dexElements ->
     *  dexFile.entries），序列化器后台扫描用。 */
    private java.util.Set<String> dexClassNames() {
        java.util.Set<String> cached = dexNameCache;
        if (cached != null) {
            return cached;
        }
        java.util.Set<String> names =
                new java.util.TreeSet<>();
        try {
            Field pathListF = findFieldUp(
                    cl.getClass(), "pathList");
            Object pathList = pathListF.get(cl);
            Field dexElementsF = findFieldUp(
                    pathList.getClass(), "dexElements");
            Object[] elements =
                    (Object[]) dexElementsF.get(pathList);
            for (Object el : elements) {
                if (el == null) {
                    continue;
                }
                Field dexFileF = findFieldUp(
                        el.getClass(), "dexFile");
                Object df = dexFileF.get(el);
                if (df == null) {
                    continue;
                }
                Method entriesM =
                        df.getClass().getMethod("entries");
                @SuppressWarnings("unchecked")
                java.util.Enumeration<String> en =
                        (java.util.Enumeration<String>)
                                entriesM.invoke(df);
                while (en.hasMoreElements()) {
                    names.add(en.nextElement());
                }
            }
        } catch (Throwable t) {
            SwapLog.i("SWAP2 dex scan failed: " + t);
            return names;
        }
        dexNameCache = names;
        SwapLog.i("SWAP2 dex scan: " + names.size()
                + " class names");
        return names;
    }
}
