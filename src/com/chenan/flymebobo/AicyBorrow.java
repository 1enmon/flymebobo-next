package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Aicy 借道（装在超级 Aicy 进程 com.meizu.voiceassistant 里）。
 *
 * 反编译与实测结论（Aicy 13.0.82，日志 80–85 逐步验证）：
 * - LLM 客户端接口 a7.f：a(request) 流式 / c(request, cont) 一次性；
 *   c 的参数是具体类 ContinuationImpl 无法 Proxy，故走流式。
 * - 路由实现 com.flyme.agentos.llm.impl.routing.k implements a7.f，
 *   由绑定 l 创建（l.a = ModelFunction：CHAT/CONTEXT_SUMMARY/...）。
 *   钩 k 的构造截获实例，Aicy 启动即全量捕获。
 * - 请求类真实运行时名 d7.i（ChatRequest，@Serializable 序列化
 *   构造：mask bit 置 1 = 用传入值，messages bit0 必填）；从客户
 *   端 a 方法的参数类型取 Class，不写死类名。
 * - 消息类 d7.b0（Message：role/content/toolCalls/toolCallId/
 *   mediaInputs/reasoningContent，默认参数构造 mask 相反：
 *   bit 置 1 = 取默认）。
 * - 流式块 d7.f（ChatChunk）：字段 a = 正文增量，b = 思考增量
 *   （忽略），d = done。collect/emit 的 Continuation 均为接口，
 *   Proxy 可用（dex 实证）。日志 85 全链路跑通，摘要 JSON 正确。
 *
 * v626 起转服务模式：注册广播接收器，模块 App 进程发
 * ACTION_AICY_ASK（id/system/user），本类在后台线程跑完流式
 * 收集后以 ACTION_AICY_REPLY（id/text 或 err）回包；
 * ACTION_AICY_PING → ACTION_AICY_PONG（id/ok）供存活检测。
 * 日志经 ACTION_AICY_LOG 广播回 SystemUI 落 FileLog（本进程
 * FileLog 不落盘）。
 */
public class AicyBorrow {
    public static final String ACTION_AICY_LOG =
            "com.chenan.flymebobo.AICY_LOG";
    public static final String ACTION_AICY_ASK =
            "com.chenan.flymebobo.AICY_ASK";
    public static final String ACTION_AICY_REPLY =
            "com.chenan.flymebobo.AICY_REPLY";
    public static final String ACTION_AICY_PING =
            "com.chenan.flymebobo.AICY_PING";
    public static final String ACTION_AICY_PONG =
            "com.chenan.flymebobo.AICY_PONG";

    private static final String ROUTER_CLASS =
            "com.flyme.agentos.llm.impl.routing.k";

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;
    private final Map<String, Object> clients =
            new ConcurrentHashMap<>();

    public AicyBorrow(XposedModule module, Application app,
            ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
    }

    private void log(String msg) {
        try {
            Intent it = new Intent(ACTION_AICY_LOG);
            // v840: 回执类广播一律显式投递本模块包
            // （全盘审计高-5）——消费方只有 NS 与
            // MainActivity（同包），隐式发会把 AI
            // 回包正文送给任何注册同 action 的应用。
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("msg", msg);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        try {
            module.log(4, "flymebobo", "AicyBorrow: " + msg);
        } catch (Throwable ignored) {
        }
    }

    public void install() {
        try {
            Class<?> kClass = Class.forName(ROUTER_CLASS, false, cl);
            Constructor<?> ctor = kClass.getDeclaredConstructors()[0];
            module.hook(ctor).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain)
                        throws Throwable {
                    Object result = chain.proceed();
                    try {
                        capture(chain.getThisObject());
                    } catch (Throwable t) {
                        log("capture err " + t);
                    }
                    return result;
                }
            });
            log("hook installed on " + ROUTER_CLASS);
        } catch (Throwable t) {
            log("install failed " + t);
        }
        registerAskReceiver();
        installCatalogExport();
        // v648: OCR 探针钩子撤下（诊断已完结，
        // 不留无谓的拦截面）。
    }

    /** v646: 识屏 OCR 探针（验证包）——在 Aicy 进程
     * 里三处下网，截 ACTION_SEND_CAPTURE_CURRENT
     * _SCREEN 广播的发送/接收，把来源应用 + OCR
     * 全文长度 + 开头一截经日志通道递回 SystemUI：
     * ① ContextWrapper.sendBroadcast（两个重载）
     * ② ContextImpl.sendBroadcast
     * ③ 能力实现自带 receiver 的 onReceive。 */
    private static final String OCR_ACTION =
            "com.meizu.voiceassistant"
                    + ".ACTION_SEND_CAPTURE_CURRENT_SCREEN";

    private void probeLogOcr(String where,
            android.content.Intent it) {
        try {
            String appName = it.getStringExtra("KEY_APP_NAME");
            String ocr = it.getStringExtra("KEY_OCR_DATA");
            String head = "";
            if (ocr != null) {
                head = ocr.replace('\n', ' ')
                        .replace('\r', ' ');
                if (head.length() > 120) {
                    head = head.substring(0, 120);
                }
            }
            log("OcrHook " + where + " app=" + appName
                    + " len=" + (ocr == null ? -1
                            : ocr.length())
                    + " head=" + head);
        } catch (Throwable ignored) {
        }
    }

    private XposedInterface.Hooker ocrSendHooker() {
        return new XposedInterface.Hooker() {
            @Override
            public Object intercept(
                    XposedInterface.Chain chain)
                    throws Throwable {
                try {
                    Object a0 = chain.getArg(0);
                    if (a0 instanceof android.content.Intent) {
                        android.content.Intent it =
                                (android.content.Intent) a0;
                        if (OCR_ACTION.equals(it.getAction())) {
                            probeLogOcr("send", it);
                        }
                    }
                } catch (Throwable ignored) {
                }
                return chain.proceed();
            }
        };
    }

    private void installOcrProbe() {
        try {
            java.lang.reflect.Method sb =
                    android.content.ContextWrapper.class
                            .getDeclaredMethod("sendBroadcast",
                                    android.content.Intent.class);
            module.hook(sb).intercept(ocrSendHooker());
            java.lang.reflect.Method sb2 =
                    android.content.ContextWrapper.class
                            .getDeclaredMethod("sendBroadcast",
                                    android.content.Intent.class,
                                    String.class);
            module.hook(sb2).intercept(ocrSendHooker());
            log("OcrProbe send hook ok (ContextWrapper)");
        } catch (Throwable t) {
            log("OcrProbe send hook fail " + t);
        }
        try {
            Class<?> ci = Class.forName(
                    "android.app.ContextImpl", false, cl);
            java.lang.reflect.Method sb = ci
                    .getDeclaredMethod("sendBroadcast",
                            android.content.Intent.class);
            module.hook(sb).intercept(ocrSendHooker());
            log("OcrProbe send hook ok (ContextImpl)");
        } catch (Throwable t) {
            log("OcrProbe ContextImpl hook fail " + t);
        }
        try {
            Class<?> rc = Class.forName(
                    "com.meizu.picker.currentscreencontentability"
                            + ".CurrentScreenContentAbilityImpl"
                            + "$broadcastReceiver$1",
                    false, cl);
            java.lang.reflect.Method orc = rc
                    .getDeclaredMethod("onReceive",
                            android.content.Context.class,
                            android.content.Intent.class);
            module.hook(orc).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            try {
                                Object a1 = chain.getArg(1);
                                if (a1 instanceof
                                        android.content.Intent) {
                                    probeLogOcr("recv",
                                            (android.content
                                                    .Intent) a1);
                                }
                            } catch (Throwable ignored) {
                            }
                            return chain.proceed();
                        }
                    });
            log("OcrProbe recv hook ok");
        } catch (Throwable t) {
            log("OcrProbe recv hook fail " + t);
        }
    }

    private void capture(Object client) {
        String fn = "?";
        try {
            Field fa = client.getClass().getDeclaredField("a");
            fa.setAccessible(true);
            Object binding = fa.get(client);
            if (binding != null) {
                Field ff = binding.getClass().getDeclaredField("a");
                ff.setAccessible(true);
                Object fnObj = ff.get(binding);
                if (fnObj instanceof Enum) {
                    fn = ((Enum<?>) fnObj).name();
                }
            }
        } catch (Throwable t) {
            log("fn read err " + t);
        }
        clients.put(fn, client);
        log("capture fn=" + fn + " total=" + clients.size());
    }

    // ---- 服务模式：ASK / PING 广播 ----

    private void registerAskReceiver() {
        try {
            IntentFilter filter = new IntentFilter(ACTION_AICY_ASK);
            filter.addAction(ACTION_AICY_PING);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    final String id = intent.getStringExtra("id");
                    if (ACTION_AICY_PING.equals(intent.getAction())) {
                        scheduleCatalogExport("ping");
                        Intent pong = new Intent(ACTION_AICY_PONG);
                        pong.setPackage("com.chenan.flymebobo"); // v840 explicit delivery
                        pong.putExtra("id", id);
                        pong.putExtra("ok", !clients.isEmpty());
                        try {
                            app.sendBroadcast(pong);
                        } catch (Throwable ignored) {
                        }
                        return;
                    }
                    scheduleCatalogExport("ask");
                    // v809: 没截获到 LLM 客户端的实例
                    // （如识屏 picker 短命进程）对 ASK
                    // 闭嘴——不回 no-client 抢答，免得
                    // 毒掉等待方（第一个回包定案时，
                    // 干活实例的真回包还没到）。干活
                    // 的实例自然会回；全员都没客户
                    // 端时等待方超时回退，口径不变。
                    if (clients.isEmpty()) {
                        log("ask ignored (no client here)");
                        return;
                    }
                    final String system =
                            intent.getStringExtra("system");
                    final String user = intent.getStringExtra("user");
                    final boolean fast = intent.getBooleanExtra(
                            "fast", false);
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            handleAsk(id, system, user, fast);
                        }
                    }, "aicy-ask").start();
                }
            };
            try {
                Method m = Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class, IntentFilter.class,
                        int.class);
                // 2 = RECEIVER_EXPORTED
                m.invoke(app, receiver, filter, Integer.valueOf(2));
            } catch (Throwable t) {
                app.registerReceiver(receiver, filter);
            }
            log("ask receiver registered");
        } catch (Throwable t) {
            log("ask receiver failed " + t);
        }
    }

    private void reply(String id, String text, String err) {
        Intent it = new Intent(ACTION_AICY_REPLY);
        it.setPackage("com.chenan.flymebobo"); // v840 explicit delivery
        it.putExtra("id", id);
        if (text != null) {
            it.putExtra("text", text);
        }
        if (err != null) {
            it.putExtra("err", err);
        }
        try {
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    private void handleAsk(String id, String system, String user,
            boolean fast) {
        if (id == null) {
            return;
        }
        try {
            Object client = clients.get("CHAT");
            if (client == null && !clients.isEmpty()) {
                client = clients.values().iterator().next();
            }
            if (client == null) {
                reply(id, null, "no-client");
                return;
            }
            Method a = null;
            for (Method m : client.getClass().getDeclaredMethods()) {
                if ("a".equals(m.getName())
                        && m.getParameterTypes().length == 1) {
                    a = m;
                    break;
                }
            }
            if (a == null) {
                reply(id, null, "no-method-a");
                return;
            }
            a.setAccessible(true);
            Object request = buildRequest(system, user,
                    a.getParameterTypes()[0], fast);
            Object flow = a.invoke(client, request);
            final StringBuilder content = new StringBuilder();
            final int[] thinkChunks = new int[1];
            final CountDownLatch done = new CountDownLatch(1);
            final String[] error = new String[1];
            // v723: 实际模型名收集（chunk 字段 h=actualModelId /
            // i=degradeReason / j=tierId，见 makeCollector）。
            final String[] modelInfo = new String[3];
            Object collector = makeCollector(content, thinkChunks,
                    modelInfo);
            Object continuation =
                    makeContinuation(done, error);
            Method collect = null;
            for (Method m : flow.getClass().getMethods()) {
                if ("b".equals(m.getName())
                        && m.getParameterTypes().length == 2) {
                    collect = m;
                    break;
                }
            }
            if (collect == null) {
                reply(id, null, "no-collect");
                return;
            }
            collect.setAccessible(true);
            collect.invoke(flow, collector, continuation);
            boolean finished = done.await(120, TimeUnit.SECONDS);
            if (!finished) {
                reply(id, null, "timeout");
                return;
            }
            if (error[0] != null) {
                log("ask err " + error[0]);
                reply(id, null, error[0]);
                return;
            }
            log("ask ok len=" + content.length()
                    + " thinkChunks=" + thinkChunks[0]
                    + " fast=" + fast
                    + " model=" + (modelInfo[0] != null
                            ? modelInfo[0] : "?")
                    + (modelInfo[2] != null
                            ? " tier=" + modelInfo[2] : "")
                    + (modelInfo[1] != null
                            ? " degrade=" + modelInfo[1] : ""));
            reply(id, content.toString(), null);
        } catch (Throwable t) {
            Throwable cause = t;
            while (cause.getCause() != null
                    && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            log("ask fail " + cause);
            reply(id, null, String.valueOf(cause));
        }
    }

    // ---- Proxy collector / continuation ----

    private Object makeCollector(final StringBuilder content,
            final int[] thinkChunks, final String[] modelInfo)
            throws Exception {
        Class<?> collectorClass = Class.forName(
                "kotlinx.coroutines.flow.i", false, cl);
        Class<?> unitClass = Class.forName("kotlin.Unit", false, cl);
        final Object unit = unitClass.getField("INSTANCE").get(null);
        InvocationHandler handler = new InvocationHandler() {
            private Field contentField;
            private Field thinkField;
            private Field modelField;
            private Field degradeField;
            private Field tierField;
            private boolean modelFieldsTried;

            @Override
            public Object invoke(Object proxy, Method method,
                    Object[] args) {
                if ("emit".equals(method.getName())
                        && args != null && args.length >= 1
                        && args[0] != null) {
                    try {
                        if (contentField == null) {
                            contentField = args[0].getClass()
                                    .getDeclaredField("a");
                            contentField.setAccessible(true);
                            thinkField = args[0].getClass()
                                    .getDeclaredField("b");
                            thinkField.setAccessible(true);
                        }
                        Object v = contentField.get(args[0]);
                        if (v instanceof String) {
                            content.append((String) v);
                        }
                        Object rv = thinkField.get(args[0]);
                        if (rv instanceof String
                                && !((String) rv).isEmpty()) {
                            thinkChunks[0]++;
                        }
                        // v723: chunk（d7.f / ChatChunk）序列化
                        // 描述符实证的字段序：h=actualModelId、
                        // i=degradeReason、j=tierId（C6331d 描述
                        // 符 10 项与字段 a–j 一一对应）。服务端
                        // 实际用的模型名在 h 里——快速模式下到底
                        // 是深度档模型关思考、轻量档模型还是独立
                        // 通道，看这行日志对目录 modelIds 即可
                        // 定性。取最后一个非空值（通常只在首/尾
                        // chunk 带）。
                        if (!modelFieldsTried) {
                            modelFieldsTried = true;
                            try {
                                modelField = args[0].getClass()
                                        .getDeclaredField("h");
                                modelField.setAccessible(true);
                            } catch (Throwable ignored) {
                            }
                            try {
                                degradeField = args[0].getClass()
                                        .getDeclaredField("i");
                                degradeField.setAccessible(true);
                            } catch (Throwable ignored) {
                            }
                            try {
                                tierField = args[0].getClass()
                                        .getDeclaredField("j");
                                tierField.setAccessible(true);
                            } catch (Throwable ignored) {
                            }
                        }
                        if (modelField != null) {
                            Object mv = modelField.get(args[0]);
                            if (mv instanceof String
                                    && !((String) mv).isEmpty()) {
                                modelInfo[0] = (String) mv;
                            }
                        }
                        if (degradeField != null) {
                            Object dv = degradeField.get(args[0]);
                            if (dv instanceof String
                                    && !((String) dv).isEmpty()) {
                                modelInfo[1] = (String) dv;
                            }
                        }
                        if (tierField != null) {
                            Object tv = tierField.get(args[0]);
                            if (tv instanceof String
                                    && !((String) tv).isEmpty()) {
                                modelInfo[2] = (String) tv;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                return unit;
            }
        };
        return Proxy.newProxyInstance(cl,
                new Class<?>[]{collectorClass}, handler);
    }

    private Object makeContinuation(final CountDownLatch done,
            final String[] error) throws Exception {
        Class<?> contClass = Class.forName(
                "kotlin.coroutines.Continuation", false, cl);
        Class<?> emptyClass = Class.forName(
                "kotlin.coroutines.EmptyCoroutineContext", false, cl);
        final Object emptyContext =
                emptyClass.getField("INSTANCE").get(null);
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method,
                    Object[] args) {
                String name = method.getName();
                if ("getContext".equals(name)) {
                    return emptyContext;
                }
                if ("resumeWith".equals(name)) {
                    Object r = args == null || args.length == 0
                            ? null : args[0];
                    if (r != null && r.getClass().getName().equals(
                            "kotlin.Result$Failure")) {
                        try {
                            Field fe = r.getClass()
                                    .getDeclaredField("exception");
                            fe.setAccessible(true);
                            error[0] = String.valueOf(fe.get(r));
                        } catch (Throwable t) {
                            error[0] = "failure-dump-err";
                        }
                    }
                    done.countDown();
                    return null;
                }
                return null;
            }
        };
        return Proxy.newProxyInstance(cl,
                new Class<?>[]{contClass}, handler);
    }

    private Object coroutineSuspended() {
        try {
            Class<?> kt = Class.forName(
                    "kotlin.coroutines.intrinsics.IntrinsicsKt", false,
                    cl);
            Method m = kt.getMethod("getCOROUTINE_SUSPENDED");
            return m.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- 反射构造请求 ----

    private Object buildMessage(String roleName, String text)
            throws Exception {
        Class<?> roleClass = Class.forName(
                "com.flyme.agentos.llm.api.model.Message$Role", false,
                cl);
        Object role = null;
        for (Object e : roleClass.getEnumConstants()) {
            if (((Enum<?>) e).name().equals(roleName)) {
                role = e;
                break;
            }
        }
        Class<?> b0 = Class.forName("d7.b0", false, cl);
        // b0 合成构造 (Role, String, List, String, List, String,
        // int mask)：默认参数语义，mask 位 2..5 置 1 = 其余取默认，
        // 只给 role 与正文。
        Constructor<?> ctor = null;
        for (Constructor<?> c : b0.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 3 && pt[0] == roleClass
                    && pt[pt.length - 1] == int.class) {
                ctor = c;
                break;
            }
        }
        if (ctor == null) {
            throw new NoSuchMethodException("b0 synthetic ctor");
        }
        ctor.setAccessible(true);
        Class<?>[] pt = ctor.getParameterTypes();
        Object[] args = new Object[pt.length];
        args[0] = role;
        args[1] = text;
        for (int i = 2; i < pt.length - 1; i++) {
            args[i] = defaultFor(pt[i]);
        }
        args[pt.length - 1] = Integer.valueOf(0b111100);
        return ctor.newInstance(args);
    }

    private Object buildRequest(String system, String user,
            Class<?> reqClass, boolean fast)
            throws Exception {
        List<Object> messages = new ArrayList<>();
        if (system != null && !system.isEmpty()) {
            messages.add(buildMessage("SYSTEM", system));
        }
        messages.add(buildMessage("USER", user));
        // ChatRequest 合成构造 (int mask, 23 个真实参数)：
        // @Serializable 序列化语义，bit 置 1 = 用传入值，
        // messages(bit0) 必填。只给 messages 与 caller(bit5)。
        Constructor<?> ctor = null;
        for (Constructor<?> c : reqClass.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 2 && pt[0] == int.class) {
                ctor = c;
                break;
            }
        }
        if (ctor == null) {
            throw new NoSuchMethodException("request synthetic ctor");
        }
        ctor.setAccessible(true);
        Class<?>[] pt = ctor.getParameterTypes();
        Object[] args = new Object[pt.length];
        int mask = (1 << 0) | (1 << 5);
        if (fast) {
            // v627: 快速模式——真实参数 15 = ThinkingMode，
            // 置 bit15 并填 OFF，关掉思考过程提速。
            mask |= (1 << 15);
        }
        args[0] = Integer.valueOf(mask);
        for (int i = 1; i < pt.length; i++) {
            args[i] = defaultFor(pt[i]);
        }
        args[1] = messages;
        Class<?> callerClass = Class.forName(
                "com.flyme.agentos.llm.api.model.ChatCaller", false,
                cl);
        Object caller = null;
        for (Object e : callerClass.getEnumConstants()) {
            if (((Enum<?>) e).name().equals("QUICKPASS_SUMMARY")) {
                caller = e;
                break;
            }
        }
        args[6] = caller;
        if (fast) {
            Class<?> tmClass = Class.forName(
                    "com.flyme.agentos.llm.api.model.ThinkingMode",
                    false, cl);
            Object off = null;
            for (Object e : tmClass.getEnumConstants()) {
                if (((Enum<?>) e).name().equalsIgnoreCase("off")) {
                    off = e;
                    break;
                }
            }
            args[16] = off;
        }
        return ctor.newInstance(args);
    }

    private static Object defaultFor(Class<?> t) {
        if (t == int.class || t == Integer.class) {
            return Integer.valueOf(0);
        }
        if (t == long.class || t == Long.class) {
            return Long.valueOf(0);
        }
        if (t == float.class || t == Float.class) {
            return Float.valueOf(0f);
        }
        if (t == double.class || t == Double.class) {
            return Double.valueOf(0d);
        }
        if (t == boolean.class || t == Boolean.class) {
            return Boolean.FALSE;
        }
        return null;
    }

    // ---- 档位目录导出（只读侦察，不改任何现有行为） ----
    //
    // v722 首版按反编译类名钩 catalog/KeyValueModelCatalogCache
    // 真机失败：零售版该类名不存在（ClassNotFoundException，
    // 样本与零售混淆名不一致），kv 也没截获。
    // v723 换抓法：类名一律不写死——在 Aicy 进程内枚举它
    // 自己 dex 的类名清单（BaseDexClassLoader pathList →
    // dexElements → DexFile.entries），按结构特征认人：
    //  ① core.storage 包里实现存储接口 i 的类 = KV 本体：
    //     钩它的 getString c / putString i——任何调用先把
    //     实例截获下来（之后主动 kvGetString 读目录 key）；
    //     put 的 key 命中目录 key 时 value 就是新目录 JSON，
    //     当场导出；
    //  ② llm.api.model.catalog 包里持有 kv 字段（或构造参数
    //     为 kv）的类 = 目录缓存：钩构造截获 kv，并钩它的
    //     write(entry, cont) 被动截获目录 entry。
    // 任一路拿到 kv 后走既有 kvGetString + exportCatalogJson。
    // 结果经既有日志通道落 FileLog，行首统一
    // 「Aicy catalog tiers: 」（log() 的 msg 以 catalog 开头）。

    private static final String KV_STORE_INTERFACE =
            "com.flyme.agentos.core.storage.i";
    private static final String CATALOG_JSON_KEY =
            "model_catalog_remote_json";

    private volatile Object catalogKv;
    private volatile boolean catalogExported;
    private volatile boolean catalogHooksInstalled;
    private boolean catalogDiscovering;
    private final Object catalogLock = new Object();
    private boolean catalogInFlight;
    private int catalogFailCount;
    private String catalogLastFailReason;

    private void installCatalogExport() {
        startCatalogDiscovery("install");
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!catalogHooksInstalled) {
                    startCatalogDiscovery("startup");
                } else {
                    scheduleCatalogExport("startup");
                }
            }
        }, 8000);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!catalogHooksInstalled) {
                    startCatalogDiscovery("startup2");
                } else {
                    scheduleCatalogExport("startup2");
                }
            }
        }, 35000);
    }

    private void startCatalogDiscovery(final String why) {
        synchronized (catalogLock) {
            if (catalogHooksInstalled || catalogDiscovering) {
                return;
            }
            catalogDiscovering = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    discoverCatalogHooks(why);
                } finally {
                    synchronized (catalogLock) {
                        catalogDiscovering = false;
                    }
                }
            }
        }, "aicy-catalog-discover").start();
    }

    private void discoverCatalogHooks(String why) {
        try {
            List<String> names = enumerateClassNames();
            if (names.isEmpty()) {
                log("catalog export failed (" + why + "):"
                        + " dex-scan-empty (no class names)");
                return;
            }
            Class<?> kvIface = Class.forName(
                    KV_STORE_INTERFACE, false, cl);
            int implHooked = 0;
            int cacheHooked = 0;
            for (String name : names) {
                if (!name.startsWith(
                        "com.flyme.agentos.core.storage.")) {
                    continue;
                }
                try {
                    Class<?> c = Class.forName(name, false, cl);
                    if (c.isInterface()
                            || java.lang.reflect.Modifier
                                    .isAbstract(
                                            c.getModifiers())
                            || !kvIface.isAssignableFrom(c)) {
                        continue;
                    }
                    hookKvImpl(c);
                    implHooked++;
                } catch (Throwable ignored) {
                }
            }
            for (String name : names) {
                if (!name.startsWith("com.flyme.agentos.llm"
                        + ".api.model.catalog.")
                        || name.contains("$")) {
                    continue;
                }
                try {
                    Class<?> c = Class.forName(name, false, cl);
                    if (!holdsKv(c, kvIface)) {
                        continue;
                    }
                    hookCacheClass(c);
                    cacheHooked++;
                } catch (Throwable ignored) {
                }
            }
            if (implHooked + cacheHooked > 0) {
                catalogHooksInstalled = true;
                log("catalog discovery ok (" + why + "):"
                        + " storageImpls=" + implHooked
                        + " caches=" + cacheHooked);
            } else {
                log("catalog export failed (" + why + "):"
                        + " no storage impl / catalog cache"
                        + " class matched in dex scan (classes="
                        + names.size() + ")");
            }
        } catch (Throwable t) {
            log("catalog export failed (" + why + "):"
                    + " discovery: " + rootCause(t));
        }
    }

    /** 枚举 Aicy 自己 dex 里的全部类名（pathList 反射；
     *  失败抛给上层记原因行）。 */
    private List<String> enumerateClassNames() throws Exception {
        List<String> out = new ArrayList<>();
        Class<?> bdl = Class.forName(
                "dalvik.system.BaseDexClassLoader", false, cl);
        Field pathListF = bdl.getDeclaredField("pathList");
        pathListF.setAccessible(true);
        Object pathList = pathListF.get(cl);
        Field elementsF = pathList.getClass()
                .getDeclaredField("dexElements");
        elementsF.setAccessible(true);
        Object[] elements = (Object[]) elementsF.get(pathList);
        for (Object el : elements) {
            if (el == null) {
                continue;
            }
            Field dfF = el.getClass().getDeclaredField("dexFile");
            dfF.setAccessible(true);
            Object df = dfF.get(el);
            if (df == null) {
                continue;
            }
            Method entriesM = df.getClass().getMethod("entries");
            @SuppressWarnings("unchecked")
            java.util.Enumeration<String> en =
                    (java.util.Enumeration<String>)
                            entriesM.invoke(df);
            while (en.hasMoreElements()) {
                out.add(en.nextElement());
            }
        }
        return out;
    }

    private static boolean isContParam(Class<?> t) {
        return t != null && t.getName().startsWith(
                "kotlin.coroutines.")
                && t.getName().contains("Continuation");
    }

    /** 类是否持有 kv：声明字段类型 = kv 接口，或任一构造
     *  参数类型 = kv 接口。 */
    private static boolean holdsKv(Class<?> c, Class<?> kvIface) {
        try {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == kvIface) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            for (Constructor<?> ctor : c.getDeclaredConstructors()) {
                for (Class<?> pt : ctor.getParameterTypes()) {
                    if (pt == kvIface) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 钩 KV 本体：getString c(key, cont) / putString
     *  i(key, value, cont)。任何调用先截获实例；put 命中
     *  目录 key 时 value 即新目录 JSON，当场导出。 */
    private void hookKvImpl(Class<?> impl) {
        for (final Method m : impl.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            final boolean isGet = "c".equals(m.getName())
                    && pt.length == 2 && pt[0] == String.class
                    && isContParam(pt[1]);
            final boolean isPut = "i".equals(m.getName())
                    && pt.length == 3 && pt[0] == String.class
                    && pt[1] == String.class
                    && isContParam(pt[2]);
            if (!isGet && !isPut) {
                continue;
            }
            module.hook(m).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            try {
                                captureKvInstance(
                                        chain.getThisObject(),
                                        isPut ? "kv-put" : "kv-get");
                                if (isPut && CATALOG_JSON_KEY
                                        .equals(chain.getArg(0))) {
                                    Object v = chain.getArg(1);
                                    if (v instanceof String
                                            && ((String) v).trim()
                                                    .startsWith("{")) {
                                        exportCatalogJson(
                                                (String) v,
                                                "kv-put");
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            return chain.proceed();
                        }
                    });
        }
    }

    /** 钩目录缓存类：构造截获 kv；write(entry, cont) 被动
     *  截获目录 entry 里最长的 String 字段（即目录 JSON）。 */
    private void hookCacheClass(Class<?> cacheClass) {
        for (Constructor<?> ctor
                : cacheClass.getDeclaredConstructors()) {
            module.hook(ctor).intercept(
                    new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(
                                XposedInterface.Chain chain)
                                throws Throwable {
                            Object result = chain.proceed();
                            try {
                                captureCatalogKv(
                                        chain.getThisObject());
                            } catch (Throwable t) {
                                log("catalog capture err " + t);
                            }
                            return result;
                        }
                    });
        }
        for (final Method m : cacheClass.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 2 && pt[0] != String.class
                    && isContParam(pt[1])) {
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                try {
                                    Object entry = chain.getArg(0);
                                    String json =
                                            longestStringField(
                                                    entry);
                                    if (json != null && json
                                            .trim()
                                            .startsWith("{")) {
                                        exportCatalogJson(json,
                                                "write-hook");
                                    }
                                } catch (Throwable ignored) {
                                }
                                return chain.proceed();
                            }
                        });
            }
        }
    }

    private void captureKvInstance(Object kv, String via) {
        if (kv == null || catalogKv == kv) {
            return;
        }
        catalogKv = kv;
        log("catalog kv captured via "
                + kv.getClass().getName() + " (" + via + ")");
        scheduleCatalogExport("kv-captured");
    }

    private void captureCatalogKv(Object cache) {
        if (cache == null || catalogKv != null) {
            return;
        }
        Class<?> c = cache.getClass();
        while (c != null) {
            for (Field f : c.getDeclaredFields()) {
                if (KV_STORE_INTERFACE.equals(
                        f.getType().getName())) {
                    try {
                        f.setAccessible(true);
                        Object kv = f.get(cache);
                        if (kv != null) {
                            captureKvInstance(kv, "cache-ctor");
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            c = c.getSuperclass();
        }
    }

    private static String longestStringField(Object obj) {
        if (obj == null) {
            return null;
        }
        String best = null;
        Class<?> c = obj.getClass();
        while (c != null) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == String.class) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (v instanceof String && (best == null
                                || ((String) v).length()
                                        > best.length())) {
                            best = (String) v;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            c = c.getSuperclass();
        }
        return best;
    }

    private void scheduleCatalogExport(final String why) {
        if (catalogExported) {
            return;
        }
        synchronized (catalogLock) {
            if (catalogInFlight) {
                return;
            }
            catalogInFlight = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    attemptCatalogExport(why);
                } finally {
                    synchronized (catalogLock) {
                        catalogInFlight = false;
                    }
                }
            }
        }, "aicy-catalog").start();
    }

    private void attemptCatalogExport(String why) {
        Object kv = catalogKv;
        if (kv == null) {
            catalogFail(why, "kv-not-captured"
                    + " (hooksInstalled=" + catalogHooksInstalled
                    + ", no storage call / cache ctor seen yet)");
            return;
        }
        String json;
        try {
            json = kvGetString(kv, CATALOG_JSON_KEY);
        } catch (Throwable t) {
            catalogFail(why, "kv-read-threw: " + rootCause(t));
            return;
        }
        if (json == null) {
            catalogFail(why, "catalog-json-null (key absent)");
            return;
        }
        if (json.trim().isEmpty()) {
            catalogFail(why, "catalog-json-empty");
            return;
        }
        exportCatalogJson(json, "kv-read/" + why);
    }

    private void catalogFail(String why, String reason) {
        boolean show;
        synchronized (catalogLock) {
            show = !reason.equals(catalogLastFailReason)
                    || catalogFailCount < 3;
            catalogLastFailReason = reason;
            catalogFailCount++;
        }
        if (show) {
            log("catalog export failed (" + why + "): " + reason);
        }
    }

    private static Throwable rootCause(Throwable t) {
        Throwable cause = t;
        while (cause.getCause() != null
                && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    /** 反射调 KV 的 getString c(String, Continuation)：
     *  末参声明为 Continuation 接口，Proxy 续体可过；
     *  同步返回 String（未挂起）或挂起后由 resumeWith 回填。 */
    private String kvGetString(Object kv, String key)
            throws Exception {
        Class<?> contClass = Class.forName(
                "kotlin.coroutines.Continuation", false, cl);
        Method get = null;
        for (Method m : kv.getClass().getMethods()) {
            if (isKvGetString(m)) {
                get = m;
                break;
            }
        }
        if (get == null) {
            for (Method m : kv.getClass().getDeclaredMethods()) {
                if (isKvGetString(m)) {
                    get = m;
                    break;
                }
            }
        }
        if (get == null) {
            Class<?> iface = Class.forName(
                    KV_STORE_INTERFACE, false, cl);
            get = iface.getMethod("c", String.class, contClass);
        }
        get.setAccessible(true);
        Class<?> emptyClass = Class.forName(
                "kotlin.coroutines.EmptyCoroutineContext", false,
                cl);
        final Object emptyContext =
                emptyClass.getField("INSTANCE").get(null);
        final CountDownLatch latch = new CountDownLatch(1);
        final Object[] result = new Object[1];
        final String[] error = new String[1];
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method,
                    Object[] args) {
                String name = method.getName();
                if ("getContext".equals(name)) {
                    return emptyContext;
                }
                if ("resumeWith".equals(name)) {
                    Object r = args == null || args.length == 0
                            ? null : args[0];
                    if (r != null && "kotlin.Result$Failure"
                            .equals(r.getClass().getName())) {
                        try {
                            Field fe = r.getClass()
                                    .getDeclaredField("exception");
                            fe.setAccessible(true);
                            error[0] = String.valueOf(fe.get(r));
                        } catch (Throwable t) {
                            error[0] = "failure-dump-err";
                        }
                    } else {
                        result[0] = r;
                    }
                    latch.countDown();
                }
                return null;
            }
        };
        Object cont = Proxy.newProxyInstance(cl,
                new Class<?>[]{contClass}, handler);
        Object ret = get.invoke(kv, key, cont);
        Object suspended = coroutineSuspended();
        if (ret != null && ret != suspended) {
            return ret instanceof String ? (String) ret : null;
        }
        if (!latch.await(20, TimeUnit.SECONDS)) {
            throw new Exception("kv getString timeout");
        }
        if (error[0] != null) {
            throw new Exception("kv getString: " + error[0]);
        }
        return result[0] instanceof String
                ? (String) result[0] : null;
    }

    private static boolean isKvGetString(Method m) {
        if (!"c".equals(m.getName())) {
            return false;
        }
        Class<?>[] pt = m.getParameterTypes();
        return pt.length == 2 && pt[0] == String.class
                && "kotlin.coroutines.Continuation"
                        .equals(pt[1].getName());
    }

    private void exportCatalogJson(String json, String src) {
        if (catalogExported) {
            return;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONObject content = root;
            Object c = root.opt("content");
            if (c instanceof JSONObject) {
                content = (JSONObject) c;
            } else if (c instanceof String) {
                try {
                    content = new JSONObject((String) c);
                } catch (Throwable ignored) {
                }
            }
            JSONArray scenarios = content.optJSONArray("scenarios");
            if (scenarios == null || scenarios.length() == 0) {
                log("catalog tiers: no scenarios in json"
                        + " src=" + src + ", dumping raw");
                dumpRawCatalog(json, src);
                catalogExported = true;
                return;
            }
            log("catalog tiers: begin src=" + src
                    + " len=" + json.length()
                    + " version=" + root.optString("version", "")
                    + " scenarios=" + scenarios.length());
            int tierTotal = 0;
            for (int i = 0; i < scenarios.length(); i++) {
                JSONObject sc = scenarios.optJSONObject(i);
                if (sc == null) {
                    continue;
                }
                String scenario = sc.optString("scenario",
                        sc.optString("scenario_id", "?"));
                JSONArray tiers = sc.optJSONArray("tiers");
                log("catalog tiers: scenario=" + clean(scenario)
                        + " display="
                        + clean(sc.optString("display_name", ""))
                        + " default_tier_id="
                        + clean(sc.optString("default_tier_id", ""))
                        + " fallback_free_tier_id="
                        + clean(sc.optString(
                                "fallback_free_tier_id", ""))
                        + " user_selectable="
                        + sc.opt("user_selectable")
                        + " tiers="
                        + (tiers == null ? 0 : tiers.length()));
                if (tiers == null) {
                    continue;
                }
                for (int j = 0; j < tiers.length(); j++) {
                    JSONObject t = tiers.optJSONObject(j);
                    if (t == null) {
                        continue;
                    }
                    StringBuilder ids = new StringBuilder();
                    JSONArray mids = t.optJSONArray("model_ids");
                    if (mids != null) {
                        for (int k = 0; k < mids.length(); k++) {
                            if (ids.length() > 0) {
                                ids.append(',');
                            }
                            ids.append(mids.optString(k, ""));
                        }
                    }
                    log("catalog tiers: scenario="
                            + clean(scenario)
                            + " tier_id="
                            + clean(t.optString("tier_id", ""))
                            + " name="
                            + clean(t.optString("name", ""))
                            + " is_default=" + t.opt("is_default")
                            + " status="
                            + clean(t.optString("status", ""))
                            + " model_ids=" + ids);
                    tierTotal++;
                }
            }
            JSONArray models = content.optJSONArray("models");
            if (models != null) {
                int n = Math.min(models.length(), 60);
                for (int k = 0; k < n; k++) {
                    JSONObject md = models.optJSONObject(k);
                    if (md == null) {
                        continue;
                    }
                    String mid = md.optString("model_id", "");
                    if (mid.isEmpty()) {
                        mid = md.optString("id", "");
                    }
                    log("catalog tiers: model id=" + clean(mid)
                            + " name="
                            + clean(md.optString("name", ""))
                            + " mode="
                            + clean(md.optString("mode", "")));
                }
            }
            log("catalog tiers: end tiers=" + tierTotal);
            if (tierTotal == 0) {
                dumpRawCatalog(json, src + "-no-tiers");
            }
            catalogExported = true;
        } catch (Throwable t) {
            log("catalog export failed (" + src + "):"
                    + " json-parse: " + t);
            dumpRawCatalog(json, src);
            catalogExported = true;
        }
    }

    private void dumpRawCatalog(String json, String src) {
        String flat = json.replace('\n', ' ').replace('\r', ' ');
        int chunk = 700;
        int n = (flat.length() + chunk - 1) / chunk;
        log("catalog tiers: raw src=" + src + " len="
                + flat.length() + " chunks=" + n);
        for (int i = 0; i < n; i++) {
            int from = i * chunk;
            int to = Math.min(flat.length(), from + chunk);
            log("catalog tiers: raw[" + i + "] "
                    + flat.substring(from, to));
        }
    }

    private static String clean(String s) {
        return s == null ? ""
                : s.replace('\n', ' ').replace('\r', ' ');
    }
}
