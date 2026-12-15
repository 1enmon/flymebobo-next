package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import dalvik.system.InMemoryDexClassLoader;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 *
 * v958（2.5.6）：Aicy 升级重洗混淆名后借道断链修复。
 * 旧版在 Aicy 侧的三处定位全认死名字：routing.k 构造钩
 * 截客户端、d7.b0 合成构造拼消息、客户端方法 a + Flow
 * 方法 b 直调收流——新版 Aicy 上全落空（clients 恒空、
 * NS 每次超时回退付费）。本版把 Aicy 侧定位/构造/收流
 * 整体迁到已在现行超级 Aicy 上验通的机器上，口径=
 * 认形状+认字符串、不认类名（类名只作快速路径提示）：
 * - 客户端捕获：绑定（routing.l 同族）物化方法钩 +
 *   绑定表扫描 + 路由器构造钩三条腿按 ModelFunction
 *   枚举值（字段类型认人）分 fn 截获；旧 routing.k
 *   构造钩降为兜底腿；
 * - 请求/消息构造：走 AicyVision 同款主构造路径
 *   （槽位按参数类型定位：caller 枚举槽、float 温度
 *   槽、ThinkingMode 槽），旧合成 mask 构造降为兜底；
 *   消息优先 d7.Z 工厂（借识图同款），旧 b0 合成构造
 *   兜底；
 * - 收流：走 AicyVision 同款 StreamDriver 路径
 *   （assets/stream_driver.bin 定义进宿主 loader +
 *   自有 collector，宿主机造续体），chunk 字段按老
 *   口径读 a=正文 / b=思考 / h·i·j=模型信息，字段名
 *   读不到时退回行为挑选（最长且变化的 String 缓冲）；
 * - 每个关键锚点解析失败打 BORROW anchor miss 自报
 *   行并回 err 给 NS（走既有付费回退），绝不崩宿主。
 * 借道语义一字未动：广播协议、温度 0.1、v809
 * direct ask、NS 侧 15 秒腿与付费回退全在 NS 侧、
 * 本类不碰。
 *
 * v959（2.5.6）：修 v958 最后一处断点（真机日志
 * 28 实锤：锚点全命中、只断收流 setup）——v958
 * 新写的收流 setup 向驱动类反射找无参 getEmit，
 * 与驱动真实 API 对不上（NoSuchMethodException，
 * 自检灯红、文字回退付费；同日志借识图用同一
 * stream_driver.bin 收流正常）。本版把收流整段
 * （FlowShape/resolveFlowShape/findEmit/
 * CollectorHandler/CompletionHandler/
 * streamCollect）换成与 AicyVision 逐字同款的驱
 * 动交互：驱动是单参构造 + flow/collector/
 * collectMethod 三个公开字段，emit 长在
 * FlowCollector 接口上由 collector 代理认口喂
 * sink。setup 失败的自报行写明所查类名+方法名+
 * 签名（BORROW 前缀）。其余 v958 部分一字未动。
 *
 * v992（2.5.6）：超级 Aicy 13.0.87 再洗牌修复
 * （真机日志 BubbleNotify_87 实锤 + 新版 APK 反编
 * 译/dexdump 对照）：请求类 d7.i -> d7.j（同形状
 * 23 参主构造 + mask 合成构造一字未变），d7.i 本
 * 名被洗成序列化持有类——旧 resolveRequestClass
 * 对类名命中不验形状，抱着错类拼构造、主+合成两
 * 腿全落空。本版三处收紧：
 * - 请求类解析：类名命中必须过形状验收（caller
 *   枚举字段 + caller/List 槽构造），不过就当没
 *   命中，落到已捕获客户端形状腿（路由客户端的
 *   流方法首参即请求类）与原始客户端形状腿；
 * - 请求构造新增第一腿「真件克隆」：钩住已解析
 *   请求类的全部构造，截获 Aicy 自己造的真请求
 *   （QUICKPASS_SUMMARY 的优先），Unsafe 裸分配
 *   +逐字段克隆后按类型换 messages/caller/
 *   thinking、清 tools——宿主构造签名再变也不
 *   受影响；克隆不碰宿主原件；
 * - 主构造腿去写死 23 参：按槽位形状选最长可用
 *   构造（mask 合成构造以首参 int 排除），合成
 *   腿不变。消息类 d7.b0 与 d7.Z 工厂本版未动。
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
    // v928: Agent 换供血配置整包推送（App -> Aicy，
    // extras: enabled/mode/key/base/model；Key 只在
    // 内存里过广播，不落盘）与 Aicy 装好后的索取。
    public static final String ACTION_AICY_SWAPCFG =
            "com.chenan.flymebobo.AICY_SWAPCFG";
    public static final String ACTION_AICY_SWAPREQ =
            "com.chenan.flymebobo.AICY_SWAPREQ";
    // v928: 借识图（App -> Aicy 发 id/system/user/
    // img 字节；Aicy -> App 回 id/text 或 err）。
    public static final String ACTION_AICY_VISION_ASK =
            "com.chenan.flymebobo.AICY_VISION_ASK";
    public static final String ACTION_AICY_VISION_REPLY =
            "com.chenan.flymebobo.AICY_VISION_REPLY";
    // v956: 任务机器人换供血的跨进程三件（自探针
    // BRAIN_CFG/ASK/REPLY 移植）：CFG = NS 整包推
    // 送时同发 taskagent 进程的一份（enabled/mode/
    // rec，易失）；ASK = taskagent 决策层递问
    // （step/token/图路径/指令上下文）；REPLY =
    // Aicy 决策层回包（step/token/ok/result|error）。
    public static final String ACTION_BRAIN_CFG =
            "com.chenan.flymebobo.BRAIN_CFG";
    public static final String ACTION_BRAIN_ASK =
            "com.chenan.flymebobo.BRAIN_ASK";
    public static final String ACTION_BRAIN_REPLY =
            "com.chenan.flymebobo.BRAIN_REPLY";
    private static final String ROUTER_CLASS =
            "com.flyme.agentos.llm.impl.routing.k";

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;
    private final Map<String, Object> clients =
            new ConcurrentHashMap<>();
    // v958: 绑定表截获（fn -> routing 绑定对象），ask
    // 时可按需物化客户端；路由器截获（router 腿用）。
    private final Map<String, Object> bindings =
            new ConcurrentHashMap<>();
    private volatile Object router;
    private volatile boolean bindingAnchorLogged;
    private volatile boolean routerAnchorLogged;
    // v992: 真件模板（请求类构造钩截获的宿主真请
    // 求）：quick 槽 = caller 为 QUICKPASS_SUMMARY
    // 的（借道同口径，默认值最贴）；any 槽 = 任一
    // 真件兜底。构造时克隆使用，绝不改宿主原件。
    private volatile Object reqTemplateQuick;
    private volatile Object reqTemplateAny;
    private volatile Class<?> reqTemplateHookedFor;
    private volatile boolean reqTemplateLogged;
    private static volatile Object unsafeCached;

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
        // v958: 捕获腿改多路（见类头注释）——绑定物化
        // / 绑定表 / 路由器三条结构腿为主，旧 routing.k
        // 构造钩降兜底。每条腿独立 fail-open + BORROW
        // 锚点自报，一条断不断其他腿。
        installBindingCaptures();
        installRouterCapture();
        installLegacyImplCapture();
        registerAskReceiver();
        installCatalogExport();
        // v648: OCR 探针钩子撤下（诊断已完结，
        // 不留无谓的拦截面）。
    }

    /** 兜底腿（旧路）：routing.k 构造钩。类名只作提
     *  示——解析不到就打 miss 行收工，不再像旧版那样
     *  让整个 install 失败。截获后 fn 改结构读法。 */
    private void installLegacyImplCapture() {
        try {
            Class<?> kClass = Class.forName(ROUTER_CLASS, false, cl);
            Constructor<?> ctor = kClass.getDeclaredConstructors()[0];
            module.hook(ctor).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain)
                        throws Throwable {
                    Object result = chain.proceed();
                    try {
                        capture(chain.getThisObject(),
                                "legacy-impl-ctor");
                    } catch (Throwable t) {
                        log("capture err " + t);
                    }
                    return result;
                }
            });
            log("BORROW anchor ok: legacy impl class "
                    + ROUTER_CLASS + " (hint leg)");
        } catch (Throwable t) {
            log("BORROW anchor miss: legacy impl class "
                    + ROUTER_CLASS + " (" + rootCause(t)
                    + ") — legacy leg off, binding/router"
                    + " legs carry");
        }
    }

    /** 绑定类解析（与 AgentSwap.installVisionCaptures
     *  同口径）：直名 routing.l 优先，续体 this$0 兜底。 */
    private Class<?> resolveBindingClass() {
        try {
            return Class.forName(
                    "com.flyme.agentos.llm.impl.routing.l",
                    false, cl);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> cont = Class.forName(
                    "com.flyme.agentos.llm.impl.routing"
                            + ".LlmBindings$LlmClientBinding"
                            + "$delegateSlot$2",
                    false, cl);
            Field f0 = cont.getDeclaredField("this$0");
            return f0.getType();
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 主力捕获腿：绑定物化方法钩（返回值即该 fn 的
     *  a7.f 客户端）+ 绑定表方法钩（扫表按 fn 记绑定，
     *  供 ask 时按需物化）。过滤条件与 AgentSwap 的
     *  VISION-BORROW 捕获同口径（已在现行版验通）。 */
    private void installBindingCaptures() {
        Class<?> bindingCls = resolveBindingClass();
        if (bindingCls == null) {
            log("BORROW anchor miss: binding class"
                    + " (routing.l name + delegate this$0"
                    + " both failed) — binding capture legs"
                    + " off");
            return;
        }
        if (!bindingAnchorLogged) {
            bindingAnchorLogged = true;
            log("BORROW anchor ok: binding class = "
                    + bindingCls.getName());
        }
        // 腿 1：物化方法（无参、非 void、返回类型不是
        // a7.h 配置）跑完后按 fn 记客户端 + 记绑定。
        try {
            int hooked = 0;
            for (Method m : bindingCls.getDeclaredMethods()) {
                if (m.getParameterTypes().length != 0
                        || m.getReturnType() == void.class
                        || m.getReturnType().getName()
                                .equals("a7.h")) {
                    continue;
                }
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain.proceed();
                                try {
                                    Object self =
                                            chain.getThisObject();
                                    if (self != null) {
                                        noteBinding(self);
                                        if (out != null) {
                                            capture(out,
                                                    "binding-materialise");
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                hooked++;
            }
            log("BORROW capture hook: binding materialise"
                    + " methods x" + hooked + " on "
                    + bindingCls.getName());
        } catch (Throwable t) {
            log("BORROW anchor miss: binding materialise"
                    + " hook (" + rootCause(t) + ")");
        }
        // 腿 2：绑定表方法（父类链上无参返回 Map）跑完
        // 后扫表，key 枚举名 = fn。
        try {
            Method mapM = null;
            for (Class<?> c = bindingCls.getSuperclass();
                    c != null && mapM == null;
                    c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getParameterTypes().length == 0
                            && Map.class.isAssignableFrom(
                                    m.getReturnType())) {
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
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain.proceed();
                                try {
                                    if (out instanceof Map) {
                                        for (Object e : ((Map<?, ?>) out)
                                                .entrySet()) {
                                            Object k = ((Map.Entry<?, ?>) e)
                                                    .getKey();
                                            Object v = ((Map.Entry<?, ?>) e)
                                                    .getValue();
                                            if (k instanceof Enum
                                                    && v != null) {
                                                bindings.put(
                                                        ((Enum<?>) k).name(),
                                                        v);
                                            }
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                log("BORROW capture hook: bindings map"
                        + " method " + mm.getName() + " on "
                        + mm.getDeclaringClass().getName());
            } else {
                log("BORROW anchor miss: bindings map"
                        + " method on " + bindingCls.getName()
                        + " superclass chain");
            }
        } catch (Throwable t) {
            log("BORROW anchor miss: bindings map hook ("
                    + rootCause(t) + ")");
        }
    }

    /** 路由器构造钩（router 腿的截获点；类名提示，
     *  miss 不致命——ask 时还有其他腿）。 */
    private void installRouterCapture() {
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
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object r = chain.proceed();
                                try {
                                    if (router == null) {
                                        router = chain
                                                .getThisObject();
                                        if (!routerAnchorLogged) {
                                            routerAnchorLogged = true;
                                            log("BORROW capture:"
                                                    + " router="
                                                    + router.getClass()
                                                            .getName());
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                                return r;
                            }
                        });
                hooked++;
            }
            log("BORROW anchor ok: router class = "
                    + routerCls.getName() + " ctor x" + hooked);
        } catch (Throwable t) {
            log("BORROW anchor miss: router class"
                    + " (routing.b name failed: "
                    + rootCause(t) + ") — router leg off");
        }
    }

    private void noteBinding(Object binding) {
        String fn = fnOfBinding(binding);
        if (fn != null && !"?".equals(fn)) {
            bindings.put(fn, binding);
        }
    }

    /** 结构读 fn：绑定对象上找 ModelFunction 类型的
     *  字段（按类型全名认，不认字段字母），读枚举名。 */
    private static String fnOfBinding(Object binding) {
        if (binding == null) {
            return null;
        }
        Class<?> c = binding.getClass();
        while (c != null) {
            for (Field f : c.getDeclaredFields()) {
                if (!"com.flyme.agentos.core.ModelFunction"
                        .equals(f.getType().getName())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(binding);
                    if (v instanceof Enum) {
                        return ((Enum<?>) v).name();
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 结构读客户端的 fn：先看客户端自身有没有
     *  ModelFunction 字段，再看它持有的绑定状字段
     *  （字段值类上有 ModelFunction 字段）。旧版写死
     *  a→a 两跳，新版 Aicy 字段字母已变，故按形状找。 */
    private static String fnOfClient(Object client) {
        String fn = fnOfBinding(client);
        if (fn != null) {
            return fn;
        }
        Class<?> c = client.getClass();
        while (c != null) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType().isPrimitive()
                        || f.getType().getName()
                                .startsWith("java.")) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(client);
                    if (v != null && v != client) {
                        String sub = fnOfBinding(v);
                        if (sub != null) {
                            return sub;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return null;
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

    private void capture(Object client, String via) {
        String fn = "?";
        try {
            String read = fnOfClient(client);
            if (read != null) {
                fn = read;
            }
        } catch (Throwable t) {
            log("fn read err " + t);
        }
        clients.put(fn, client);
        log("capture fn=" + fn + " total=" + clients.size()
                + " via=" + via);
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
            // v958 新发送链（旧链认死方法名 a/b 与类名，
            // 新版 Aicy 上全落空，见类头注释）：
            // 1) 客户端多路解析。
            Object client = resolveChatClient();
            if (client == null) {
                reply(id, null, "no-client");
                return;
            }
            // 2) 请求类 + caller 枚举（结构解析）。
            Class<?> reqCls = resolveRequestClass();
            if (reqCls == null) {
                reply(id, null, "no-request-class");
                return;
            }
            // v992: 真件捕获钩（幂等）——本次 ask 若
            // 还没模板，构造腿照常兜底；宿主后续自
            // 造的真件会被截获，下次 ask 走克隆腿。
            ensureReqTemplateHook(reqCls);
            Class<?> callerCls = resolveCallerClass(reqCls);
            Object caller = callerCls == null ? null
                    : enumByName(callerCls, "QUICKPASS_SUMMARY");
            if (caller == null) {
                log("BORROW anchor miss: caller enum"
                        + " QUICKPASS_SUMMARY (api name +"
                        + " request-field derivation both"
                        + " failed)");
                reply(id, null, "no-caller");
                return;
            }
            log("BORROW anchor ok: caller = QUICKPASS_SUMMARY"
                    + " via " + callerCls.getName());
            // 3) 消息 + 请求构造（主路径 AicyVision 同款，
            //    旧合成构造兜底）。
            List<Object> messages = buildMessages(reqCls,
                    system, user);
            if (messages == null) {
                reply(id, null, "no-message");
                return;
            }
            Object request = buildRequest(reqCls, messages,
                    callerCls, caller, fast);
            if (request == null) {
                reply(id, null, "no-request");
                return;
            }
            // 4) 流式发送 + StreamDriver 收流（借识图
            //    同款，模块代码不自造续体）。
            Method streamM = findStreamMethod(
                    client.getClass(), reqCls);
            if (streamM == null) {
                log("BORROW anchor miss: stream method on "
                        + client.getClass().getName());
                reply(id, null, "no-stream-method");
                return;
            }
            log("BORROW anchor ok: stream method "
                    + streamM.getName() + " on "
                    + client.getClass().getName());
            Object flow;
            try {
                flow = streamM.invoke(client, request);
            } catch (Throwable t) {
                Throwable cause = rootCause(t);
                log("ask fail stream-invoke " + cause);
                reply(id, null, String.valueOf(cause));
                return;
            }
            if (flow == null) {
                reply(id, null, "null-flow");
                return;
            }
            BorrowSink sink = new BorrowSink();
            long t0 = System.currentTimeMillis();
            String sendError = streamCollect(flow, sink);
            long ms = System.currentTimeMillis() - t0;
            if (sendError != null) {
                log("ask err " + sendError);
                reply(id, null, sendError);
                return;
            }
            log("BORROW stream: collected " + sink.chunks
                    + " chunk(s) in " + ms + "ms");
            String content = sink.content();
            log("ask ok len=" + content.length()
                    + " thinkChunks=" + sink.thinkChunks
                    + " fast=" + fast
                    + " model=" + (sink.model != null
                            ? sink.model : "?")
                    + (sink.tier != null
                            ? " tier=" + sink.tier : "")
                    + (sink.degrade != null
                            ? " degrade=" + sink.degrade : ""));
            reply(id, content, null);
        } catch (Throwable t) {
            Throwable cause = rootCause(t);
            log("ask fail " + cause);
            reply(id, null, String.valueOf(cause));
        }
    }

    // ---- v958: 客户端解析（多路，任一命中即用） ----

    private volatile Class<?> msgClsCache;

    /** ask 时的客户端解析顺序（与 AicyVision 的 route
     *  顺序同构）：① 已截获的 CHAT 客户端；② 已截获
     *  的 CHAT 绑定按需物化；③ 路由器按 CHAT key 取
     *  绑定再物化；④ 借识图的 shared 原始客户端
     *  （AgentSwap 在主进程截获，caller 由请求自带）；
     *  ⑤ 任一已截获客户端（旧版兜底口径）。 */
    private Object resolveChatClient() {
        Object client = clients.get("CHAT");
        if (client != null) {
            log("BORROW route: captured-chat client="
                    + client.getClass().getName());
            return client;
        }
        Object binding = bindings.get("CHAT");
        if (binding != null) {
            client = materialiseClient(binding);
            if (client != null) {
                clients.put("CHAT", client);
                log("BORROW route: binding-materialise"
                        + " client="
                        + client.getClass().getName());
                return client;
            }
            log("BORROW anchor miss: CHAT binding"
                    + " materialise (no client-shaped"
                    + " 0-arg method result)");
        }
        if (router != null) {
            client = clientViaRouter(router);
            if (client != null) {
                clients.put("CHAT", client);
                log("BORROW route: router client="
                        + client.getClass().getName());
                return client;
            }
        }
        if (AicyVision.sharedClient != null) {
            log("BORROW route: shared-raw client="
                    + AicyVision.sharedClient.getClass()
                            .getName()
                    + " (caller carried by request)");
            return AicyVision.sharedClient;
        }
        if (!clients.isEmpty()) {
            client = clients.values().iterator().next();
            log("BORROW route: any-captured client="
                    + client.getClass().getName());
            return client;
        }
        log("BORROW anchor miss: chat client (captured/"
                + "binding/router/shared all empty)");
        return null;
    }

    /** 绑定 -> 客户端：遍历无参方法，返回第一个结果
     *  带流式发送方法的（与 AicyVision.materialiseClient
     *  同口径，判据用本类的 findStreamMethod 形状）。 */
    private Object materialiseClient(Object binding) {
        try {
            for (Method m : binding.getClass()
                    .getDeclaredMethods()) {
                if (m.getParameterTypes().length != 0
                        || m.getReturnType() == void.class) {
                    continue;
                }
                Object v = null;
                try {
                    m.setAccessible(true);
                    v = m.invoke(binding);
                } catch (Throwable ignored) {
                }
                if (v != null && findStreamMethod(
                        v.getClass(), null) != null) {
                    return v;
                }
            }
        } catch (Throwable t) {
            log("BORROW binding materialise failed: "
                    + rootCause(t));
        }
        return null;
    }

    /** 路由器腿：构造 CHAT 的绑定 key（key 类按形状
     *  解析，构造签名 (ModelFunction, ModelClientKind)），
     *  先走具体类的 1 参查表方法拿绑定再物化，再走
     *  a7.i 默认 a(key)（类名提示兜底）。 */
    private Object clientViaRouter(Object r) {
        try {
            Class<?> keyCls = resolveKeyClass(r);
            if (keyCls == null) {
                log("BORROW anchor miss: router key class");
                return null;
            }
            Class<?> mfCls = Class.forName(
                    "com.flyme.agentos.core.ModelFunction",
                    false, cl);
            Class<?> kindCls = Class.forName(
                    "com.flyme.agentos.core.ModelClientKind",
                    false, cl);
            Object fn = enumByName(mfCls, "CHAT");
            Object kind = enumByName(kindCls, "LLM");
            if (fn == null || kind == null) {
                log("BORROW anchor miss: router key enums"
                        + " (CHAT/LLM)");
                return null;
            }
            Constructor<?> kc = keyCls.getDeclaredConstructor(
                    mfCls, kindCls);
            kc.setAccessible(true);
            Object key = kc.newInstance(fn, kind);
            for (Method m : r.getClass()
                    .getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1
                        && p[0].isAssignableFrom(keyCls)
                        && m.getReturnType() != void.class) {
                    try {
                        m.setAccessible(true);
                        Object b = m.invoke(r, key);
                        if (b != null) {
                            Object c = materialiseClient(b);
                            if (c != null) {
                                return c;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            try {
                Class<?> iCls = Class.forName("a7.i", false, cl);
                Method a = iCls.getMethod("a",
                        Class.forName("a7.j", false, cl));
                Object c = a.invoke(r, key);
                if (c != null) {
                    return c;
                }
            } catch (Throwable t) {
                log("BORROW router a(key) failed: "
                        + rootCause(t));
            }
        } catch (Throwable t) {
            log("BORROW router leg failed: " + rootCause(t));
        }
        return null;
    }

    /** 绑定 key 类：① 路由器 1 参方法中参数带
     *  (ModelFunction, ModelClientKind) 构造者（形状）；
     *  ② a7.n 类名提示兜底。 */
    private Class<?> resolveKeyClass(Object r) {
        try {
            Class<?> mfCls = Class.forName(
                    "com.flyme.agentos.core.ModelFunction",
                    false, cl);
            Class<?> kindCls = Class.forName(
                    "com.flyme.agentos.core.ModelClientKind",
                    false, cl);
            for (Method m : r.getClass()
                    .getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1) {
                    continue;
                }
                try {
                    p[0].getDeclaredConstructor(mfCls, kindCls);
                    return p[0];
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            return Class.forName("a7.n", false, cl);
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ---- v958: 请求/枚举/消息类解析（结构优先） ----

    /** 请求类解析（v992 形状为主、类名降为提示腿）：
     *  ① d7.i 类名命中必须过形状验收（13.0.87 起
     *  d7.i 被洗成序列化持有类，真请求类漂到
     *  d7.j——不验形状就会抱着错类拼构造）；
     *  ② 已捕获客户端（路由/共享原始）的方法参数
     *  形状（与 AicyVision.requestViaClientShape
     *  同口径）；③ 原始客户端类的方法参数形状。 */
    private Class<?> resolveRequestClass() {
        try {
            Class<?> c = Class.forName("d7.i", false, cl);
            if (isRequestClassShape(c)) {
                log("BORROW anchor ok: request class = "
                        + c.getName()
                        + " via name (shape-verified)");
                return c;
            }
            log("BORROW anchor note: name-hint d7.i"
                    + " loaded but shape rejected (host"
                    + " reused the name) — shape legs"
                    + " carry");
        } catch (Throwable ignored) {
        }
        try {
            for (Object client : clients.values()) {
                Class<?> rc = requestClassViaClientShape(
                        client.getClass());
                if (rc != null) {
                    log("BORROW anchor ok: request class"
                            + " = " + rc.getName()
                            + " via captured-client-shape");
                    return rc;
                }
            }
            if (AicyVision.sharedClient != null) {
                Class<?> rc = requestClassViaClientShape(
                        AicyVision.sharedClient
                                .getClass());
                if (rc != null) {
                    log("BORROW anchor ok: request class"
                            + " = " + rc.getName()
                            + " via shared-client-shape");
                    return rc;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> clientCls = resolveRawClientClass();
            if (clientCls != null) {
                Class<?> rc = requestClassViaClientShape(
                        clientCls);
                if (rc != null) {
                    log("BORROW anchor ok: request class"
                            + " = " + rc.getName()
                            + " via raw-client-shape");
                    return rc;
                }
            }
        } catch (Throwable ignored) {
        }
        log("BORROW anchor miss: request class (name"
                + " shape + client shape both failed)");
        return null;
    }

    /** 请求类形状验收：声明字段里有 caller 枚举
     *  （AGENT_CHAT + QUICKPASS_SUMMARY），且至少
     *  一个构造带 caller 枚举槽 + List 槽。序列化
     *  持有类/Companion 这类同名冒牌货过不了。 */
    private boolean isRequestClassShape(Class<?> c) {
        if (c == null || !SwapCore.hasCallerEnum(c)) {
            return false;
        }
        Class<?> callerCls = null;
        try {
            callerCls = Class.forName(
                    "com.flyme.agentos.llm.api.model"
                            + ".ChatCaller", false, cl);
        } catch (Throwable ignored) {
        }
        for (Constructor<?> ctor
                : c.getDeclaredConstructors()) {
            boolean caller = false, list = false;
            for (Class<?> p : ctor.getParameterTypes()) {
                if (p == callerCls
                        || (p.isEnum()
                                && isCallerEnum(p))) {
                    caller = true;
                }
                if (List.class.isAssignableFrom(p)) {
                    list = true;
                }
            }
            if (caller && list) {
                return true;
            }
        }
        return false;
    }

    /** 参数类型本身就是 caller 枚举：常量集含
     *  AGENT_CHAT + QUICKPASS_SUMMARY。 */
    private boolean isCallerEnum(Class<?> enumCls) {
        boolean agent = false, quick = false;
        try {
            for (Object e : enumCls.getEnumConstants()) {
                String n = ((Enum<?>) e).name();
                if ("AGENT_CHAT".equals(n)) {
                    agent = true;
                }
                if ("QUICKPASS_SUMMARY".equals(n)) {
                    quick = true;
                }
            }
        } catch (Throwable ignored) {
        }
        return agent && quick;
    }

    /** 客户端形状认请求类：类层级方法里参数带
     *  caller 枚举的那个类型（1 参流方法或 2 参
     *  chat 方法，请求恒在首位）。 */
    private Class<?> requestClassViaClientShape(
            Class<?> clientCls) {
        if (clientCls == null) {
            return null;
        }
        for (Class<?> c = clientCls; c != null;
                c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if ((p.length == 1 || p.length == 2)
                        && SwapCore.hasCallerEnum(p[0])) {
                    return p[0];
                }
            }
        }
        return null;
    }

    /** 原始客户端类（openai.j）：直名优先，chatStream
     *  / chat 续体 this$0 兜底（与 AgentSwap Leg 3 同
     *  口径）。 */
    private Class<?> resolveRawClientClass() {
        try {
            return Class.forName(
                    "com.flyme.agentos.llm.impl.openai.j",
                    false, cl);
        } catch (Throwable ignored) {
        }
        String[] contNames = {
                "com.flyme.agentos.llm.impl.openai"
                        + ".OpenAiCompatibleClient$chatStream$1",
                "com.flyme.agentos.llm.impl.openai"
                        + ".OpenAiCompatibleClient$chat$1",
        };
        for (String cn : contNames) {
            try {
                Class<?> cont = Class.forName(cn, false, cl);
                Field f0 = cont.getDeclaredField("this$0");
                return f0.getType();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** caller 枚举类：api 名优先；兜底从请求类的枚举
     *  字段里按常量集（AGENT_CHAT + QUICKPASS_SUMMARY）
     *  认。 */
    private Class<?> resolveCallerClass(Class<?> reqCls) {
        try {
            Class<?> c = Class.forName(
                    "com.flyme.agentos.llm.api.model.ChatCaller",
                    false, cl);
            return c;
        } catch (Throwable ignored) {
        }
        if (reqCls != null) {
            try {
                for (Field f : reqCls.getDeclaredFields()) {
                    Class<?> t = f.getType();
                    if (!t.isEnum()) {
                        continue;
                    }
                    boolean agent = false, quick = false;
                    for (Object e : t.getEnumConstants()) {
                        String n = ((Enum<?>) e).name();
                        if ("AGENT_CHAT".equals(n)) {
                            agent = true;
                        }
                        if ("QUICKPASS_SUMMARY".equals(n)) {
                            quick = true;
                        }
                    }
                    if (agent && quick) {
                        log("BORROW anchor ok: caller enum"
                                + " via request field = "
                                + t.getName());
                        return t;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object enumByName(Class<?> enumCls,
            String name) {
        try {
            for (Object e : enumCls.getEnumConstants()) {
                if (((Enum<?>) e).name().equals(name)) {
                    return e;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 消息类：d7.b0 类名提示优先；兜底在请求类同包
     *  里按构造形状（首参为含 SYSTEM/USER 的枚举、次
     *  参 String）扫 dex 类名认。结果缓存。 */
    private Class<?> resolveMessageClass(Class<?> reqCls) {
        Class<?> cached = msgClsCache;
        if (cached != null) {
            return cached;
        }
        Class<?> found = null;
        try {
            found = Class.forName("d7.b0", false, cl);
            log("BORROW anchor ok: message class = "
                    + found.getName() + " via name");
        } catch (Throwable ignored) {
        }
        if (found == null) {
            try {
                String pkg = reqCls == null
                        || reqCls.getPackage() == null ? null
                        : reqCls.getPackage().getName();
                if (pkg != null) {
                    for (String name : enumerateClassNames()) {
                        if (!name.startsWith(pkg + ".")) {
                            continue;
                        }
                        try {
                            Class<?> c = Class.forName(name,
                                    false, cl);
                            if (hasMessageShape(c)) {
                                found = c;
                                log("BORROW anchor ok: message"
                                        + " class = " + name
                                        + " via package-scan");
                                break;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (found == null) {
            log("BORROW anchor miss: message class (d7.b0"
                    + " name + package scan both failed)");
            return null;
        }
        msgClsCache = found;
        return found;
    }

    private static boolean hasMessageShape(Class<?> c) {
        try {
            for (Constructor<?> ctor
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length >= 2 && pt[0].isEnum()
                        && pt[1] == String.class) {
                    boolean sys = false, usr = false;
                    for (Object e : pt[0].getEnumConstants()) {
                        String n = ((Enum<?>) e).name();
                        if ("SYSTEM".equals(n)) {
                            sys = true;
                        }
                        if ("USER".equals(n)) {
                            usr = true;
                        }
                    }
                    if (sys && usr) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ---- v958: 消息/请求构造 ----

    /** 消息构造：主路径 d7.Z 工厂（借识图同款）；
     *  兜底旧 b0 合成构造（槽位按类型定位）。 */
    private List<Object> buildMessages(Class<?> reqCls,
            String system, String user) {
        Class<?> msgCls = resolveMessageClass(reqCls);
        if (msgCls == null) {
            return null;
        }
        try {
            List<Object> out = new ArrayList<>();
            if (system != null && !system.isEmpty()) {
                out.add(callMsgFactory(msgCls, "d",
                        new Class<?>[]{String.class},
                        new Object[]{system}));
            }
            out.add(callMsgFactory(msgCls, "g",
                    new Class<?>[]{String.class, List.class},
                    new Object[]{user,
                            new ArrayList<Object>()}));
            log("BORROW build messages via=factory count="
                    + out.size());
            return out;
        } catch (Throwable t) {
            log("BORROW build messages factory failed: "
                    + rootCause(t)
                    + " — falling back to ctor");
        }
        try {
            Class<?> roleCls = resolveRoleClass(msgCls);
            if (roleCls == null) {
                log("BORROW anchor miss: message role enum");
                return null;
            }
            List<Object> out = new ArrayList<>();
            if (system != null && !system.isEmpty()) {
                out.add(buildMessageViaCtor(msgCls, roleCls,
                        "SYSTEM", system));
            }
            out.add(buildMessageViaCtor(msgCls, roleCls,
                    "USER", user));
            log("BORROW build messages via=ctor count="
                    + out.size());
            return out;
        } catch (Throwable t) {
            log("BORROW build messages ctor failed: "
                    + rootCause(t));
            return null;
        }
    }

    /** d7.Z 工厂调用（照 AicyVision.callMsgFactory）：
     *  先试消息类上的静态转发，再试 Companion 实例；
     *  companion 字段先按类型全名 d7.Z 认，漂移时退
     *  回「静态字段类型名以 .Z 结尾」的形状认。 */
    private Object callMsgFactory(Class<?> msgCls,
            String name, Class<?>[] sig, Object[] args)
            throws Exception {
        try {
            Method m = msgCls.getMethod(name, sig);
            if (Modifier.isStatic(m.getModifiers())) {
                return m.invoke(null, args);
            }
        } catch (NoSuchMethodException ignored) {
        }
        Field comp = null;
        for (Field f : msgCls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())
                    && f.getType().getName().equals("d7.Z")) {
                comp = f;
                break;
            }
        }
        if (comp == null) {
            for (Field f : msgCls.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())
                        && f.getType().getName()
                                .endsWith(".Z")) {
                    comp = f;
                    break;
                }
            }
        }
        if (comp == null) {
            throw new IllegalStateException(
                    "message companion not found on "
                            + msgCls.getName());
        }
        comp.setAccessible(true);
        Object companion = comp.get(null);
        Method m = companion.getClass().getMethod(name, sig);
        return m.invoke(companion, args);
    }

    /** Role 枚举：api 名优先，消息构造首参类型兜底。 */
    private Class<?> resolveRoleClass(Class<?> msgCls) {
        try {
            return Class.forName(
                    "com.flyme.agentos.llm.api.model"
                            + ".Message$Role",
                    false, cl);
        } catch (Throwable ignored) {
        }
        try {
            for (Constructor<?> ctor
                    : msgCls.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length >= 2 && pt[0].isEnum()
                        && pt[1] == String.class) {
                    return pt[0];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 旧路消息构造：b0 合成构造（默认参数语义，
     *  mask 0b111100 与旧版一致），构造按形状找
     *  （首参 Role、末参 int）。 */
    private Object buildMessageViaCtor(Class<?> msgCls,
            Class<?> roleCls, String roleName, String text)
            throws Exception {
        Object role = enumByName(roleCls, roleName);
        if (role == null) {
            throw new NoSuchFieldException("role " + roleName);
        }
        Constructor<?> ctor = null;
        for (Constructor<?> c : msgCls.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 3 && pt[0] == roleCls
                    && pt[pt.length - 1] == int.class) {
                ctor = c;
                break;
            }
        }
        if (ctor == null) {
            throw new NoSuchMethodException(
                    "message synthetic ctor");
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

    /** 请求构造（v992 三腿）：① 真件克隆（截获的
     *  宿主真请求克隆后换芯，构造签名无关）；
     *  ② 主构造（形状选槽，不写死参数个数）；
     *  ③ 旧合成 mask 构造兜底。 */
    private Object buildRequest(Class<?> reqCls,
            List<Object> messages, Class<?> callerCls,
            Object caller, boolean fast) {
        try {
            Object r = buildRequestFromTemplate(reqCls,
                    messages, callerCls, caller, fast);
            if (r != null) {
                return r;
            }
        } catch (Throwable t) {
            log("BORROW build request template failed: "
                    + rootCause(t)
                    + " — falling back to ctor legs");
        }
        try {
            Object r = buildRequestPrimary(reqCls, messages,
                    callerCls, caller, fast);
            if (r != null) {
                return r;
            }
        } catch (Throwable t) {
            log("BORROW build request primary failed: "
                    + rootCause(t)
                    + " — falling back to synthetic");
        }
        try {
            Object r = buildRequestSynthetic(reqCls, messages,
                    callerCls, caller, fast);
            if (r != null) {
                return r;
            }
        } catch (Throwable t) {
            log("BORROW build request synthetic failed: "
                    + rootCause(t));
        }
        log("BORROW anchor miss: request ctor (template +"
                + " primary + synthetic all failed)");
        return null;
    }

    // ---- v992: 真件模板捕获 + 克隆 ----

    /** 请求类构造钩（每类只装一次）：宿主每造一个
     *  真请求就记下最新实例作模板。纯旁路观察，
     *  proceed 原样返回，失败不影响宿主。 */
    private void ensureReqTemplateHook(
            final Class<?> reqCls) {
        if (reqCls == null
                || reqTemplateHookedFor == reqCls) {
            return;
        }
        synchronized (this) {
            if (reqTemplateHookedFor == reqCls) {
                return;
            }
            reqTemplateHookedFor = reqCls;
        }
        try {
            int n = 0;
            for (Constructor<?> ctor
                    : reqCls.getDeclaredConstructors()) {
                try {
                    module.hook(ctor).intercept(
                            new XposedInterface.Hooker() {
                                @Override
                                public Object intercept(
                                        XposedInterface
                                                .Chain chain)
                                        throws Throwable {
                                    Object r =
                                            chain.proceed();
                                    try {
                                        noteReqTemplate(
                                                chain
                                                        .getThisObject());
                                    } catch (Throwable
                                            ignored) {
                                    }
                                    return r;
                                }
                            });
                    n++;
                } catch (Throwable ignored) {
                }
            }
            log("BORROW template: ctor capture installed"
                    + " x" + n + " on " + reqCls.getName());
        } catch (Throwable t) {
            log("BORROW template: ctor capture failed: "
                    + rootCause(t));
        }
    }

    /** 记模板：caller 是 QUICKPASS_SUMMARY 的进优
     *  选槽（与借道同口径、默认值最贴），其余进
     *  兜底槽。只记引用，不读改宿主对象。 */
    private void noteReqTemplate(Object inst) {
        if (inst == null) {
            return;
        }
        reqTemplateAny = inst;
        try {
            for (Field f : instanceFields(
                    inst.getClass())) {
                if (!f.getType().isEnum()) {
                    continue;
                }
                f.setAccessible(true);
                Object v = f.get(inst);
                if (v instanceof Enum
                        && "QUICKPASS_SUMMARY".equals(
                                ((Enum<?>) v).name())) {
                    reqTemplateQuick = inst;
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        if (!reqTemplateLogged) {
            reqTemplateLogged = true;
            log("BORROW template: genuine request"
                    + " captured on "
                    + inst.getClass().getName()
                    + " (quick="
                    + (reqTemplateQuick == inst) + ")");
        }
    }

    /** 真件克隆腿：Unsafe 裸分配同类实例，逐字段
     *  浅拷贝模板，再按类型换芯——messages 换我
     *  们的、caller 换 QUICKPASS_SUMMARY、tools
     *  清空、thinking 按 fast 换 OFF。字段全按类
     *  型认（caller 枚举型 / List 型 / ThinkingMode
     *  型），不认字段名与位置；宿主原件一字不动。 */
    private Object buildRequestFromTemplate(
            Class<?> reqCls, List<Object> messages,
            Class<?> callerCls, Object caller,
            boolean fast) throws Exception {
        Object tpl = null;
        if (reqTemplateQuick != null
                && reqCls.isInstance(reqTemplateQuick)) {
            tpl = reqTemplateQuick;
        } else if (reqTemplateAny != null
                && reqCls.isInstance(reqTemplateAny)) {
            tpl = reqTemplateAny;
        }
        if (tpl == null) {
            return null;
        }
        Object unsafe = unsafeInstance();
        if (unsafe == null) {
            log("BORROW template: no Unsafe — clone leg"
                    + " unavailable");
            return null;
        }
        Class<?> msgCls = resolveMessageClass(reqCls);
        Object clone = allocateRaw(unsafe, reqCls);
        if (clone == null) {
            return null;
        }
        int copied = copyAllFields(unsafe, tpl, clone);
        Field msgField = null, toolsField = null;
        List<Field> listFields = new ArrayList<>();
        for (Field f : instanceFields(reqCls)) {
            Class<?> t = f.getType();
            if (t == callerCls) {
                writeField(unsafe, clone, f, caller);
            } else if (t.getName()
                    .contains("ThinkingMode")) {
                if (fast) {
                    Object off = resolveThinkingOff(t);
                    if (off != null) {
                        writeField(unsafe, clone, f, off);
                    }
                }
            } else if (List.class.isAssignableFrom(t)) {
                listFields.add(f);
            }
        }
        // messages/tools 两张 List 按内容认：元素是
        // 消息类的那张是 messages；认不出时按声明
        // 顺序第一张 = messages（Kotlin 数据类字段
        // 序 = 构造序，两版实证一致）。
        for (Field f : listFields) {
            Object v = readField(tpl, f);
            if (v instanceof List
                    && !((List<?>) v).isEmpty()
                    && msgCls != null
                    && msgCls.isInstance(
                            ((List<?>) v).get(0))) {
                msgField = f;
            }
        }
        if (msgField == null && !listFields.isEmpty()) {
            msgField = listFields.get(0);
        }
        for (Field f : listFields) {
            if (f != msgField) {
                toolsField = f;
                break;
            }
        }
        if (msgField == null) {
            log("BORROW template: no List field on "
                    + reqCls.getName()
                    + " — clone leg unusable");
            return null;
        }
        writeField(unsafe, clone, msgField, messages);
        if (toolsField != null) {
            writeField(unsafe, clone, toolsField,
                    new ArrayList<Object>());
        }
        log("BORROW build request via=template-clone"
                + " (copied=" + copied + " fields, tpl="
                + (tpl == reqTemplateQuick
                        ? "quickpass" : "any") + ")");
        return clone;
    }

    private static Object unsafeInstance() {
        Object u = unsafeCached;
        if (u != null) {
            return u;
        }
        try {
            Class<?> unsafeCls = Class.forName(
                    "sun.misc.Unsafe");
            Field theUnsafe = unsafeCls
                    .getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            u = theUnsafe.get(null);
            unsafeCached = u;
            return u;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object allocateRaw(Object unsafe,
            Class<?> target) {
        try {
            Method alloc = unsafe.getClass().getMethod(
                    "allocateInstance", Class.class);
            return alloc.invoke(unsafe, target);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 逐字段浅拷贝（走 Unsafe 偏移读写，final 字
     *  段也写得进；与 RobotTool.writeFieldRaw 同
     *  口径）。返回成功拷贝的字段数。 */
    private static int copyAllFields(Object unsafe,
            Object src, Object dst) {
        int copied = 0;
        try {
            Class<?> uc = unsafe.getClass();
            Method offM = uc.getMethod(
                    "objectFieldOffset", Field.class);
            Method getObj = uc.getMethod("getObject",
                    Object.class, long.class);
            Method putObj = uc.getMethod("putObject",
                    Object.class, long.class,
                    Object.class);
            Method getInt = uc.getMethod("getInt",
                    Object.class, long.class);
            Method putInt = uc.getMethod("putInt",
                    Object.class, long.class, int.class);
            Method getLong = uc.getMethod("getLong",
                    Object.class, long.class);
            Method putLong = uc.getMethod("putLong",
                    Object.class, long.class, long.class);
            Method getFloat = uc.getMethod("getFloat",
                    Object.class, long.class);
            Method putFloat = uc.getMethod("putFloat",
                    Object.class, long.class, float.class);
            Method getDouble = uc.getMethod("getDouble",
                    Object.class, long.class);
            Method putDouble = uc.getMethod("putDouble",
                    Object.class, long.class,
                    double.class);
            Method getBool = uc.getMethod("getBoolean",
                    Object.class, long.class);
            Method putBool = uc.getMethod("putBoolean",
                    Object.class, long.class,
                    boolean.class);
            for (Field f : instanceFields(
                    src.getClass())) {
                try {
                    long off = (Long) offM.invoke(unsafe,
                            f);
                    Class<?> t = f.getType();
                    if (t == boolean.class) {
                        putBool.invoke(unsafe, dst, off,
                                getBool.invoke(unsafe, src,
                                        off));
                    } else if (t == int.class) {
                        putInt.invoke(unsafe, dst, off,
                                getInt.invoke(unsafe, src,
                                        off));
                    } else if (t == long.class) {
                        putLong.invoke(unsafe, dst, off,
                                getLong.invoke(unsafe, src,
                                        off));
                    } else if (t == float.class) {
                        putFloat.invoke(unsafe, dst, off,
                                getFloat.invoke(unsafe, src,
                                        off));
                    } else if (t == double.class) {
                        putDouble.invoke(unsafe, dst, off,
                                getDouble.invoke(unsafe, src,
                                        off));
                    } else if (t.isPrimitive()) {
                        // byte/short/char：请求类两版
                        // 均无此型字段，跳过不冒充。
                        continue;
                    } else {
                        putObj.invoke(unsafe, dst, off,
                                getObj.invoke(unsafe, src,
                                        off));
                    }
                    copied++;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return copied;
    }

    /** 写一个字段：反射 set 优先（回读验证），失
     *  败走 Unsafe 偏移写（final 字段靠这条）。 */
    private static void writeField(Object unsafe,
            Object obj, Field f, Object value) {
        try {
            f.setAccessible(true);
            f.set(obj, value);
            if (f.get(obj) == value) {
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Method offM = unsafe.getClass().getMethod(
                    "objectFieldOffset", Field.class);
            long off = (Long) offM.invoke(unsafe, f);
            unsafe.getClass().getMethod("putObject",
                    Object.class, long.class, Object.class)
                    .invoke(unsafe, obj, off, value);
        } catch (Throwable ignored) {
        }
    }

    private static Object readField(Object obj, Field f) {
        try {
            f.setAccessible(true);
            return f.get(obj);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 主构造腿（v992 去写死参数个数）：候选 = 不以
     *  int 开头（排除 mask 合成构造）、带 caller 槽
     *  与 List 槽的构造；优先带 ThinkingMode 槽的，
     *  其次参数最多者（全参主构造恒比 mask-last 短
     *  合成构造长）。槽位按参数类型定位，与旧 23 参
     *  口径逐项一致。 */
    private Object buildRequestPrimary(Class<?> reqCls,
            List<Object> messages, Class<?> callerCls,
            Object caller, boolean fast) throws Exception {
        Constructor<?> best = null;
        Class<?>[] bestP = null;
        int bestCaller = -1, bestTemp = -1, bestThink = -1,
                bestMsg = -1, bestTools = -1, bestBool = -1;
        for (Constructor<?> c : reqCls
                .getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length < 2 || p[0] == int.class) {
                continue;
            }
            int callerIdx = -1, tempIdx = -1, thinkIdx = -1,
                    msgIdx = -1, toolsIdx = -1, boolIdx = -1;
            int listSeen = 0;
            for (int i = 0; i < p.length; i++) {
                if (p[i] == callerCls) {
                    callerIdx = i;
                } else if (p[i] == float.class
                        || p[i] == Float.class) {
                    if (tempIdx < 0) {
                        tempIdx = i;
                    }
                } else if (p[i].getName()
                        .contains("ThinkingMode")) {
                    thinkIdx = i;
                } else if (List.class.isAssignableFrom(p[i])) {
                    if (listSeen == 0) {
                        msgIdx = i;
                    } else if (listSeen == 1) {
                        toolsIdx = i;
                    }
                    listSeen++;
                } else if (p[i] == boolean.class) {
                    boolIdx = i;
                }
            }
            if (callerIdx < 0 || msgIdx < 0) {
                continue;
            }
            boolean better = best == null
                    || (thinkIdx >= 0 && bestThink < 0)
                    || (thinkIdx >= 0) == (bestThink >= 0)
                            && p.length > bestP.length;
            if (better) {
                best = c;
                bestP = p;
                bestCaller = callerIdx;
                bestTemp = tempIdx;
                bestThink = thinkIdx;
                bestMsg = msgIdx;
                bestTools = toolsIdx;
                bestBool = boolIdx;
            }
        }
        if (best == null) {
            return null;
        }
        Class<?>[] p = bestP;
        best.setAccessible(true);
        Object[] a = new Object[p.length];
        a[bestMsg] = messages;
        if (bestTools >= 0) {
            a[bestTools] = Collections.emptyList();
        }
        a[bestCaller] = caller;
        if (bestTemp >= 0) {
            // 借道语义：温度 0.1（旧合成路径靠类
            // 默认，主构造路径必须显式给）。
            a[bestTemp] = Float.valueOf(0.1f);
        }
        Object think = null;
        if (bestThink >= 0) {
            if (fast) {
                think = resolveThinkingOff(p[bestThink]);
                if (think == null) {
                    log("BORROW anchor miss: ThinkingMode"
                            + " OFF constant on "
                            + p[bestThink].getName());
                }
            }
            a[bestThink] = think;
        } else {
            log("BORROW anchor note: primary ctor has"
                    + " no ThinkingMode slot — thinking"
                    + " uncontrolled on this leg");
        }
        if (bestBool >= 0) {
            a[bestBool] = Boolean.FALSE;
        }
        // modalities 槽留 null：CHAT 路由不需要覆盖。
        Object req = best.newInstance(a);
        log("BORROW build request via=primary-ctor"
                + " params=" + p.length
                + " callerIdx=" + bestCaller
                + " tempIdx=" + bestTemp
                + " thinking="
                + (fast ? String.valueOf(think)
                        : "default(null)")
                + " caller=QUICKPASS_SUMMARY temp=0.1");
        return req;
    }

    private Object resolveThinkingOff(Class<?> tmCls) {
        try {
            Class<?> c = tmCls;
            if (c == null || !c.isEnum()) {
                c = Class.forName(
                        "com.flyme.agentos.llm.api.model"
                                + ".ThinkingMode",
                        false, cl);
            }
            for (Object e : c.getEnumConstants()) {
                if (((Enum<?>) e).name()
                        .equalsIgnoreCase("off")) {
                    return e;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private Object buildRequestSynthetic(Class<?> reqCls,
            List<Object> messages, Class<?> callerCls,
            Object caller, boolean fast) throws Exception {
        Constructor<?> ctor = null;
        for (Constructor<?> c : reqCls
                .getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 2 && pt[0] == int.class) {
                ctor = c;
                break;
            }
        }
        if (ctor == null) {
            throw new NoSuchMethodException(
                    "request synthetic ctor");
        }
        ctor.setAccessible(true);
        Class<?>[] pt = ctor.getParameterTypes();
        // 真实参数从下标 1 起，mask 位 = 真实下标；
        // 槽位按类型定位（旧版写死 caller=6/thinking
        // =16，类一漂移就错位）。
        int callerIdx = -1, thinkIdx = -1, msgIdx = -1;
        for (int i = 1; i < pt.length; i++) {
            if (pt[i] == callerCls) {
                callerIdx = i;
            } else if (pt[i].getName()
                    .contains("ThinkingMode")) {
                thinkIdx = i;
            } else if (msgIdx < 0
                    && List.class.isAssignableFrom(pt[i])) {
                msgIdx = i;
            }
        }
        if (callerIdx < 0 || msgIdx < 0) {
            throw new NoSuchMethodException(
                    "synthetic slots (caller/msg) not located");
        }
        Object[] args = new Object[pt.length];
        int mask = (1 << (msgIdx - 1)) | (1 << (callerIdx - 1));
        Object think = null;
        if (fast && thinkIdx >= 0) {
            think = resolveThinkingOff(pt[thinkIdx]);
            if (think != null) {
                mask |= (1 << (thinkIdx - 1));
            }
        }
        args[0] = Integer.valueOf(mask);
        for (int i = 1; i < pt.length; i++) {
            args[i] = defaultFor(pt[i]);
        }
        args[msgIdx] = messages;
        args[callerIdx] = caller;
        if (think != null) {
            args[thinkIdx] = think;
        }
        Object req = ctor.newInstance(args);
        log("BORROW build request via=synthetic-ctor"
                + " callerIdx=" + callerIdx + " msgIdx="
                + msgIdx + " thinkIdx=" + thinkIdx
                + " thinking="
                + (fast ? String.valueOf(think) : "default")
                + " caller=QUICKPASS_SUMMARY");
        return req;
    }

    // ---- v958: 流式发送定位 + StreamDriver 收流 ----
    // 与 AicyVision 同款实现（探针 v0.35 起验通至今）：
    // 发送方法按形状找；collect 由 assets 里的手写
    // StreamDriver（宿主 ContinuationImpl 子类）驱动，
    // 模块代码绝不自造宿主续体。日志前缀 BORROW。

    /** 发送方法：1 参、参数带 caller 枚举（或与已知
     *  请求类同型）、接口/父类上的非 void 方法，返回
     *  类型名含 flow 的优先。 */
    private Method findStreamMethod(Class<?> cls,
            Class<?> reqCls) {
        Method fallback = null;
        for (Class<?> c = cls; c != null;
                c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1
                        || m.getReturnType() == void.class) {
                    continue;
                }
                if (reqCls != null && p[0] != reqCls
                        && !SwapCore.hasCallerEnum(p[0])) {
                    continue;
                }
                if (reqCls == null
                        && !SwapCore.hasCallerEnum(p[0])) {
                    continue;
                }
                if (!m.getDeclaringClass().isInterface()
                        && c != cls) {
                    continue;
                }
                if (m.getReturnType().getName().toLowerCase()
                        .contains("flow")) {
                    return m;
                }
                if (fallback == null) {
                    fallback = m;
                }
            }
            for (Class<?> i : c.getInterfaces()) {
                for (Method m : i.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length != 1
                            || m.getReturnType() == void.class) {
                        continue;
                    }
                    if (reqCls != null && p[0] != reqCls
                            && !SwapCore.hasCallerEnum(p[0])) {
                        continue;
                    }
                    if (reqCls == null
                            && !SwapCore.hasCallerEnum(p[0])) {
                        continue;
                    }
                    if (m.getReturnType().getName().toLowerCase()
                            .contains("flow")) {
                        return m;
                    }
                    if (fallback == null) {
                        fallback = m;
                    }
                }
            }
        }
        return fallback;
    }

    /** 收流汇聚（老借道 collector 语义）：chunk 的
     *  String 字段按字段名分缓冲——a=正文、b=思考、
     *  h=actualModelId、i=degradeReason、j=tierId
     *  （v723 序列化描述符实证）。字段名读不到（类再
     *  漂移）时 content() 退回行为挑选：最长且出现过
     *  变化的缓冲，再退最长缓冲。 */
    private final class BorrowSink {
        int chunks;
        int thinkChunks;
        String model;
        String degrade;
        String tier;
        private final Map<Field, StringBuilder> buffers =
                new LinkedHashMap<>();
        private final Map<Field, String> firstValues =
                new HashMap<>();
        private final Set<Field> varied = new HashSet<>();
        private boolean shapeLogged;
        private String contentCache;

        synchronized void onChunk(Object chunk) {
            chunks++;
            List<Field> fields = instanceFields(
                    chunk.getClass());
            if (!shapeLogged) {
                shapeLogged = true;
                StringBuilder sb = new StringBuilder(
                        "BORROW chunk shape: ");
                sb.append(chunk.getClass().getName());
                for (Field f : fields) {
                    sb.append(' ').append(f.getName())
                            .append(':')
                            .append(f.getType()
                                    .getSimpleName());
                }
                log(sb.length() > 420
                        ? sb.substring(0, 420) : sb.toString());
            }
            for (Field f : fields) {
                if (f.getType() != String.class) {
                    continue;
                }
                String v;
                try {
                    f.setAccessible(true);
                    v = (String) f.get(chunk);
                } catch (Throwable t) {
                    continue;
                }
                if (v == null || v.isEmpty()) {
                    continue;
                }
                StringBuilder sb = buffers.get(f);
                if (sb == null) {
                    sb = new StringBuilder();
                    buffers.put(f, sb);
                }
                sb.append(v);
                if (!firstValues.containsKey(f)) {
                    firstValues.put(f, v);
                } else if (!firstValues.get(f).equals(v)) {
                    varied.add(f);
                }
                String fn = f.getName();
                if ("b".equals(fn)) {
                    thinkChunks++;
                } else if ("h".equals(fn)) {
                    model = v;
                } else if ("i".equals(fn)) {
                    degrade = v;
                } else if ("j".equals(fn)) {
                    tier = v;
                }
            }
        }

        synchronized String content() {
            if (contentCache != null) {
                return contentCache;
            }
            for (Map.Entry<Field, StringBuilder> e
                    : buffers.entrySet()) {
                if ("a".equals(e.getKey().getName())
                        && e.getValue().length() > 0) {
                    contentCache = e.getValue().toString();
                    return contentCache;
                }
            }
            String best = null;
            int bestLen = -1;
            for (Map.Entry<Field, StringBuilder> e
                    : buffers.entrySet()) {
                if (varied.contains(e.getKey())
                        && e.getValue().length() > bestLen) {
                    bestLen = e.getValue().length();
                    best = e.getValue().toString();
                }
            }
            if (best == null) {
                for (Map.Entry<Field, StringBuilder> e
                        : buffers.entrySet()) {
                    if (e.getValue().length() > bestLen) {
                        bestLen = e.getValue().length();
                        best = e.getValue().toString();
                    }
                }
            }
            contentCache = best == null ? "" : best;
            return contentCache;
        }
    }

    private static List<Field> instanceFields(Class<?> cls) {
        List<Field> out = new ArrayList<>();
        for (Class<?> c = cls; c != null
                && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())) {
                    out.add(f);
                }
            }
        }
        return out;
    }

    /** Flow / FlowCollector 一对（v959 起与
     *  AicyVision.FlowShape 逐字同构）：flowIface =
     *  带 collect(collector, cont) 的接口；collectM
     *  = 该 collect 方法；collectorIface = collect
     *  的首参类型；emitM = collector 上带
     *  Continuation 参数的 2 参方法（驱动的
     *  collectMethod 回调进来后，宿主流机器就是
     *  往 collector 代理的这个口喂 chunk）。 */
    private static final class FlowShape {
        Class<?> flowIface;
        Method collectM;
        Class<?> collectorIface;
        Method emitM;
    }

    /** 按形状解析 Flow/FlowCollector 接口（与
     *  AicyVision.resolveFlowShape 逐字同款判据：
     *  collect 须 2 参、返回 Object、两参均为接口；
     *  emit 须 2 参、二参恰为 collect 的续体类型、
     *  返回 Object）。 */
    private static FlowShape resolveFlowShape(
            Class<?> flowCls) {
        Set<Class<?>> ifaces = new LinkedHashSet<>();
        allInterfaces(flowCls, ifaces);
        for (Class<?> iface : ifaces) {
            Method[] methods;
            try {
                methods = iface.getMethods();
            } catch (Throwable t) {
                continue;
            }
            for (Method m : methods) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length != 2
                        || m.getReturnType() != Object.class
                        || !pt[0].isInterface()
                        || !pt[1].isInterface()) {
                    continue;
                }
                Method emit = findEmit(pt[0], pt[1]);
                if (emit == null) {
                    continue;
                }
                FlowShape s = new FlowShape();
                s.flowIface = iface;
                s.collectM = m;
                s.collectorIface = pt[0];
                s.emitM = emit;
                return s;
            }
        }
        return null;
    }

    private static Method findEmit(Class<?> collectorIface,
            Class<?> contType) {
        Method[] methods;
        try {
            methods = collectorIface.getMethods();
        } catch (Throwable t) {
            return null;
        }
        for (Method m : methods) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 2 && pt[1] == contType
                    && m.getReturnType() == Object.class) {
                return m;
            }
        }
        return null;
    }

    /** 在流实例的类层级/接口上按名+签名找到 collect
     *  的真实实现方法（与 AicyVision
     *  .findInstanceMethod(Object, Method) 逐字
     *  同款），供填驱动的 collectMethod 字段。 */
    private static Method findInstanceMethod(Object obj,
            Method ifaceM) {
        String name = ifaceM.getName();
        Class<?>[] pt = ifaceM.getParameterTypes();
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, pt);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
            c = c.getSuperclass();
        }
        Set<Class<?>> ifaces = new LinkedHashSet<>();
        allInterfaces(obj.getClass(), ifaces);
        for (Class<?> i : ifaces) {
            try {
                Method m = i.getMethod(name, pt);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
        }
        try {
            ifaceM.setAccessible(true);
        } catch (Throwable ignored) {
        }
        return ifaceM;
    }

    private static void allInterfaces(Class<?> cls,
            Set<Class<?>> out) {
        for (Class<?> c = cls; c != null;
                c = c.getSuperclass()) {
            collectInterfaces(c, out);
        }
    }

    private static void collectInterfaces(Class<?> cls,
            Set<Class<?>> out) {
        for (Class<?> i : cls.getInterfaces()) {
            if (out.add(i)) {
                collectInterfaces(i, out);
            }
        }
    }

    /** FlowCollector 代理（与 AicyVision
     *  .CollectorHandler 逐字同款）：emit 命中即喂
     *  sink 并同步回宿主 Unit——递进来的续体从不
     *  碰（我们永不挂起）。 */
    private static final class CollectorHandler
            implements InvocationHandler {
        private final BorrowSink sink;
        private final FlowShape shape;
        private final Object unit;

        CollectorHandler(BorrowSink sink, FlowShape shape,
                Object unit) {
            this.sink = sink;
            this.shape = shape;
            this.unit = unit;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) throws Throwable {
            if (isEmit(method)) {
                sink.onChunk(args[0]);
                return unit;
            }
            if ("toString".equals(method.getName())) {
                return "BorrowCollector";
            }
            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(method.getName())) {
                return proxy == (args == null ? null
                        : args[0]);
            }
            return null;
        }

        private boolean isEmit(Method method) {
            Class<?>[] a = method.getParameterTypes();
            Class<?>[] b = shape.emitM.getParameterTypes();
            return a.length == 2 && b.length == 2
                    && a[1] == b[1]
                    && method.getName()
                            .equals(shape.emitM.getName());
        }
    }

    /** 交给流驱动的 completion（与 AicyVision
     *  .CompletionHandler 逐字同款）：纯
     *  kotlin.coroutines.Continuation 接口代理；
     *  getContext 回调用方备好的宿主
     *  EmptyCoroutineContext；首次 resumeWith 记
     *  下原始 outcome（成功即值本身、失败即
     *  Result$Failure）并放下等待方的 latch。 */
    private static final class CompletionHandler
            implements InvocationHandler {
        private final Object emptyCtx;
        private final CountDownLatch done;
        final Object[] outcome = new Object[1];
        private boolean fired;

        CompletionHandler(Object emptyCtx,
                CountDownLatch done) {
            this.emptyCtx = emptyCtx;
            this.done = done;
        }

        @Override
        public Object invoke(Object proxy, Method method,
                Object[] args) {
            String name = method.getName();
            if ("getContext".equals(name)) {
                return emptyCtx;
            }
            if ("resumeWith".equals(name)) {
                synchronized (this) {
                    if (!fired) {
                        fired = true;
                        outcome[0] = args == null ? null
                                : args[0];
                    }
                }
                done.countDown();
                return null;
            }
            if ("toString".equals(name)) {
                return "BorrowStreamCompletion";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == (args == null ? null
                        : args[0]);
            }
            return null;
        }
    }

    private static Class<?> driverClass;
    private static InMemoryDexClassLoader driverLoader;

    private Class<?> loadDriverClass() throws Exception {
        synchronized (AicyBorrow.class) {
            if (driverClass != null) {
                return driverClass;
            }
            byte[] dex = readDriverBytes();
            if (dex == null || dex.length == 0) {
                log("BORROW anchor miss: stream driver"
                        + " asset (stream_driver.bin) unreadable");
                throw new IllegalStateException(
                        "driver asset missing");
            }
            driverLoader = new InMemoryDexClassLoader(
                    java.nio.ByteBuffer.wrap(dex), cl);
            driverClass = driverLoader.loadClass(
                    "com.kai.probe.driver.StreamDriver");
            return driverClass;
        }
    }

    private byte[] readDriverBytes() {
        // 路线 1：PM 查本模块 APK 的 assets。
        try {
            Class<?> at = Class.forName(
                    "android.app.ActivityThread");
            Object app = at.getMethod(
                    "currentApplication").invoke(null);
            if (app instanceof android.content.Context) {
                android.content.Context ctx =
                        (android.content.Context) app;
                android.content.pm.PackageInfo pi = ctx
                        .getPackageManager().getPackageInfo(
                                "com.chenan.flymebobo", 0);
                String apk = pi.applicationInfo.sourceDir;
                try (java.util.zip.ZipFile z =
                        new java.util.zip.ZipFile(apk)) {
                    byte[] b = readZipEntry(z,
                            "assets/stream_driver.bin");
                    if (b != null) {
                        return b;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // 路线 2：自身 CodeSource 的 APK。
        try {
            java.security.CodeSource cs = AicyBorrow.class
                    .getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                File f = new File(cs.getLocation().toURI());
                try (java.util.zip.ZipFile z =
                        new java.util.zip.ZipFile(f)) {
                    return readZipEntry(z,
                            "assets/stream_driver.bin");
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static byte[] readZipEntry(
            java.util.zip.ZipFile z, String name)
            throws Exception {
        java.util.zip.ZipEntry e = z.getEntry(name);
        if (e == null) {
            return null;
        }
        try (java.io.InputStream in = z.getInputStream(e);
                ByteArrayOutputStream bos =
                        new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    /** 驱动流收集（v959 起与 AicyVision.streamCollect
     *  逐字同款的驱动交互）。驱动类 StreamDriver 的
     *  真实 API（driver-src 源码实证）：单参构造
     *  StreamDriver(Continuation)；公开字段 flow /
     *  collector / collectMethod 由模块反射填到模板
     *  实例上；再以 IntrinsicsKt
     *  .createCoroutineUnintercepted(Function2,
     *  Object, Continuation) 三参版造出状态机、在
     *  守护线程里对它 resumeWith(Unit) 推进（Result
     *  在运行时擦除为 Unit 本身，不装箱）。emit 不在
     *  驱动上——它长在 FlowCollector 接口上，宿主流
     *  机器往 collector 代理的 emit 口喂 chunk，
     *  CollectorHandler 按 shape.emitM 认出、同步喂
     *  sink 并回 Unit。v958 误写了驱动上不存在的静态
     *  getEmit()/setEmit(Method) 与双参构造，真机断
     *  在 collect setup 的 NoSuchMethodException
     *  （日志 28）；本版整段换回验通实现。setup 再
     *  失败时，自报行写明所查的类名+方法名+签名。
     *  等待上限照 AicyVision 的 150 秒（NS 侧 15 秒
     *  腿先行回退，此处仅是 Aicy 侧线程卫生上限）。 */
    private String streamCollect(Object flow,
            BorrowSink sink) {
        FlowShape shape = resolveFlowShape(
                flow.getClass());
        if (shape == null) {
            log("BORROW anchor miss: flow shape on "
                    + flow.getClass().getName()
                    + " (looked for: interface with"
                    + " collect(FlowCollector,"
                    + " Continuation): Object and"
                    + " collector emit(Object,"
                    + " Continuation): Object)");
            return "no-flow-shape";
        }
        log("BORROW anchor ok: flow shape flow="
                + shape.flowIface.getName()
                + " collector="
                + shape.collectorIface.getName());
        final Object unit;
        final Object emptyCtx;
        final Class<?> contIface;
        final Class<?> fn2Cls;
        try {
            unit = Class.forName("kotlin.Unit", false, cl)
                    .getField("INSTANCE").get(null);
            emptyCtx = Class.forName(
                    "kotlin.coroutines"
                            + ".EmptyCoroutineContext",
                    false, cl).getField("INSTANCE")
                    .get(null);
            contIface = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            fn2Cls = Class.forName(
                    "kotlin.jvm.functions.Function2",
                    false, cl);
        } catch (Throwable t) {
            log("BORROW anchor miss: host kotlin types"
                    + " (looked for: kotlin.Unit,"
                    + " kotlin.coroutines"
                    + ".EmptyCoroutineContext,"
                    + " kotlin.coroutines.Continuation,"
                    + " kotlin.jvm.functions.Function2"
                    + " via host classloader): "
                    + rootCause(t));
            return "collect setup: host kotlin types: "
                    + rootCause(t);
        }
        final Object collector;
        try {
            collector = Proxy.newProxyInstance(cl,
                    new Class<?>[]{shape.collectorIface},
                    new CollectorHandler(sink, shape,
                            unit));
        } catch (Throwable t) {
            return "collect setup: collector proxy: "
                    + rootCause(t);
        }
        final Class<?> driverCls;
        try {
            driverCls = loadDriverClass();
        } catch (Throwable t) {
            return "collect setup: driver load: "
                    + rootCause(t);
        }
        final CountDownLatch done = new CountDownLatch(1);
        final CompletionHandler completion =
                new CompletionHandler(emptyCtx, done);
        final Object machine;
        final Method resumeWithM;
        try {
            Object completionProxy =
                    Proxy.newProxyInstance(cl,
                            new Class<?>[]{contIface},
                            completion);
            Object template = driverCls
                    .getConstructor(contIface)
                    .newInstance(completionProxy);
            driverCls.getField("flow")
                    .set(template, flow);
            driverCls.getField("collector")
                    .set(template, collector);
            driverCls.getField("collectMethod")
                    .set(template,
                            findInstanceMethod(flow,
                                    shape.collectM));
            Class<?> intrCls = Class.forName(
                    "kotlin.coroutines.intrinsics"
                            + ".IntrinsicsKt",
                    false, cl);
            Method createM = intrCls.getMethod(
                    "createCoroutineUnintercepted",
                    fn2Cls, Object.class, contIface);
            machine = createM.invoke(null, template, unit,
                    completionProxy);
            if (machine == null) {
                return "collect setup:"
                        + " createCoroutineUnintercepted"
                        + " returned null";
            }
            resumeWithM = machine.getClass()
                    .getMethod("resumeWith", Object.class);
        } catch (Throwable t) {
            log("BORROW anchor miss: stream driver setup"
                    + " (looked for:"
                    + " com.kai.probe.driver.StreamDriver"
                    + ".<init>(kotlin.coroutines"
                    + ".Continuation); fields flow /"
                    + " collector / collectMethod;"
                    + " kotlin.coroutines.intrinsics"
                    + ".IntrinsicsKt"
                    + ".createCoroutineUnintercepted"
                    + "(kotlin.jvm.functions.Function2,"
                    + " Object, kotlin.coroutines"
                    + ".Continuation); machine"
                    + ".resumeWith(Object)): "
                    + rootCause(t));
            return "collect setup: " + rootCause(t);
        }
        log("BORROW stream: flow="
                + shape.flowIface.getName()
                + " collector="
                + shape.collectorIface.getName()
                + " — collecting via StreamDriver in"
                + " host loader"
                + " (createCoroutineUnintercepted)");
        final Throwable[] driveError = new Throwable[1];
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    resumeWithM.invoke(machine, unit);
                } catch (Throwable e) {
                    Throwable cause = e instanceof
                            InvocationTargetException
                            ? ((InvocationTargetException) e)
                                    .getCause()
                            : null;
                    driveError[0] = cause != null ? cause
                            : e;
                    done.countDown();
                }
            }
        }, "borrow-stream-drive");
        t.setDaemon(true);
        t.start();
        try {
            if (!done.await(150, TimeUnit.SECONDS)) {
                return "stream did not complete within"
                        + " 150s (chunks so far: "
                        + sink.chunks + ")";
            }
        } catch (InterruptedException e) {
            return "interrupted while collecting";
        }
        if (driveError[0] != null) {
            return "stream failed: "
                    + rootCause(driveError[0]);
        }
        Throwable ex = AgentSwapConfig.resultException(cl,
                completion.outcome[0]);
        if (ex != null) {
            return "stream failed: " + rootCause(ex);
        }
        return null;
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

    // v958: 旧 buildMessage / buildRequest(String, String,
    // Class, boolean) 已删除——消息/请求构造迁到上文
    // buildMessages / buildRequest(Class, List, ...)（主
    // 路径 AicyVision 同款 + 合成构造兜底，槽位按类型
    // 定位）。defaultFor 保留供兜底构造用。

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
            // v1269: 冷启动竞态——宿主还没来得及
            // 写 catalog key 就触发了导出（2026-
            // 12-15 日志 08:15:26 首读 null、0.3
            // 秒后重读即有 6120 字节）。先等 2 秒
            // 重读一次，仍没有才记失败；aicy-
            // catalog 是后台线程，等多久都不挡 UI。
            try {
                Thread.sleep(2000);
            } catch (Throwable ignored) {
            }
            try {
                json = kvGetString(kv, CATALOG_JSON_KEY);
            } catch (Throwable t) {
                catalogFail(why, "kv-read-threw: "
                        + rootCause(t));
                return;
            }
            if (json == null) {
                catalogFail(why, "catalog-json-null "
                        + "(key absent)");
                return;
            }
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
