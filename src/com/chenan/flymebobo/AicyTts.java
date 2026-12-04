package com.chenan.flymebobo;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * v995: 语音播报直连腿的凭证钩取（住超级 Aicy 主
 * 进程）——按 aicy-tts-直连接口调研.md §4 的混合
 * 方案：合成接口的鉴权是 BizToken（不透明串、网
 * 关认 token 不认进程），但它由 BizTokenProvider
 * 经 Flyme 账号 token + native HMAC(.so 密钥）换
 * 得，两样都只在 Aicy 进程里。所以本类只做一件事：
 * 钩住 BizTokenProvider，把它现成的 BizToken 抄
 * 出来经广播递给 SystemUI 侧的 VoiceAnnouncer /
 * AicyDirectTts 自己直连合成、自己播放。账号
 * token 与签名全程不出 Aicy 进程，本类不碰。
 *
 * v991–v994 的旧播放借道腿（驱动 TtsPlayback-
 * Manager.enqueue 让 Aicy 亲口念）已证死并整体
 * 删除：enqueue 的 spoke 只是入队回执，音频要穿
 * 播放循环/租约/代次/会话代号/路由五道会话关，
 * 会话外塞条目必被静默吞（调研 §5），不要再修。
 *
 * 锚点全部认形状 + 包名死字符串，不认混淆类名
 * （v958 口径；13.0.87 定点反编译实锤的形状）：
 * - 作用域 = com.flyme.agentos.auth 包；
 * - 缓存条目类 = 恰 3 个实例字段 (String, long,
 *   String) 的类（BizTokenCacheEntry：token /
 *   expiresAtEpochSeconds / flymeTokenFinger-
 *   print，指纹是 64 位 hex、与 token 靠它区分）；
 * - 结果类 = 恰 2 个实例字段 (String, long) 的
 *   类（BizTokenResult：token / expiresAt）；
 * - 提供者类 = 持有 volatile 缓存条目字段的类
 *   （BizTokenProvider 本体）。
 * 捕获三级：① 提供者构造钩记实例；② 提供者的
 * 挂起方法（Object 返回 + 末参 Continuation）全
 * 钩，后置里凡返回值是结果形就抄、并顺手读一遍
 * 缓存字段抄新值（Aicy 自己每次网关请求都调
 * getValidToken，被动捕获即够日常）；③ SystemUI
 * 侧现要（ACTION_TOKEN_REQ）时强推网关缓存，
 * 缓存过期才驱动已证明的读缓存方法（v996 收窄，
 * 详见下方 v996 段）。token 本体永不落日志
 * （只记长度/到期）。
 *
 * v996 接线修正（真机日志 + 定点反编译实锤）：
 * Aicy 里不止一个 BizTokenProvider 实例——配置
 * 按总线分：llm-router（busId=agentos、
 * cacheKey=llm_token，app/phone/tool/K.java）与
 * mcp-gw（busId=SuperAicy、cacheKey=mcp_token /
 * voice_mcp_token，H.java/Z.java）。v995 不分总
 * 线全抄，两枚 BizToken（len=48 与 len=289）交
 * 替推给 SystemUI，TTS 网关只认 mcp-gw 那枚。
 * 本版按提供者实例自带的 BizTokenConfig（字段
 * 形状定位 + 内容分类 baseUrl/busId/cacheKey）
 * 只收 mcp-gw/SuperAicy 总线的证，推送日志带
 * src 方法名 + bus + key 以便对账。另堵三处：
 * 现要应答一律强推（v995 的 lastPushed 去重把
 * SystemUI 重启后的现要应答吞了）；主动驱动只
 * 许用被动捕获已证明「能读出缓存条目」的方法
 * （提供者里混着 clearCache/removeCachedToken
 * 这类单参挂起方法，v995 的盲驱动可能误清
 * Aicy 自己的缓存）；配置锚点万一落空则退回
 * 不分总线全抄（v995 行为）并打日志，不静默。
 *
 * FAIL-OPEN：任何一步失败只记日志，绝不让 Aicy
 * 崩；本类只装主进程。
 *
 * v1004 主动换证（免激活，13.0.87 定点反编译实
 * 锤）：voice_mcp_token 是懒换的——缓存里没新鲜
 * 证时，只有宿主自己调 getValidToken 才会触发交
 * 换，而它只在 Aicy 真走语音时才被调（wei 实测：
 * 光打开 Aicy 不够、得让它说一句话）。换证入口
 * 三条（auth.m = BizTokenProvider，字节码定名）：
 * e(String,cont)=getValidToken 与 c(String,
 * String,cont)=fetchAndCache 都要外部递入 Flyme
 * 账号 token 原串，我们造不出；唯一自带燃料的
 * 是 f(Function2,cont)=getValidTokenWith-
 * AccountRefresh——账号 token 提供者（Function2）
 * 由调用方递入，而它就装在 BizHttpClientFactory
 * （auth.e）的 public 字段里（e 的字段形状：core
 * .network.j / auth.m / auth.i / Function2，与
 * 提供者、配置成套）。宿主插件 BizAuthPlugin 的
 * HttpSend 拦截器正是从工厂配置里取这枚
 * Function2 调 m.f 取证（$2$2 字节码实锤）。本
 * 版照方抓药：钩工厂构造与它的建客户端方法
 * （返回 io.ktor.client.b 的三个），按其自带配
 * 置分类只留网关总线那台，把它的提供者+账号提
 * 供者成套收下；无新鲜证时用既有 CallDriver 驱
 * 动 m.f（与插件逐字同款调用）主动把证换出来
 * 推送（src=proactive）。触发两条：工厂捕获后自
 * 查一次、TOKEN_REQ 现要时缓存过期/缺位升级驱
 * 动。纪律：主动尝试 ≥10 分钟才许再来（两条触
 * 发共用一个时间戳）、同一时刻只跑一趟、失败只
 * 记日志回退原有被动/读缓存路径，绝不挡播报。
 *
 * v1005 免激活真机断点三修 + 续证两件（wei
 * 实测日志 BubbleNotify_8_wl9n 实锤）：冷启动
 * 工厂捕获后 proactive 真跑了，却死在
 * FlymeAuthTokenUnavailable（账号层未就绪），
 * 之后被自己的 10 分钟节律一挡到底、无脸唤醒
 * 成功也不解锁，req 兜底的读缓存方法又从没被
 * 被动捕获教过——直到 wei 手动点一下才全通。
 * ① 节律分账：账号层未就绪不烧 10 分钟预算，
 * 改 45 秒短退避 + 排一次（仅一次）自动补试
 * （why=wake-retry）；SystemUI 唤醒成功后补发
 * 的现要带 wake 标记，解锁立即重试一次；其余
 * 失败维持原纪律。② 读缓存方法按形状自学：
 * auth.m 单参挂起方法共三个（clearCache /
 * readCachedToken / removeCachedToken，两
 * 个销毁性绝不盲驱动），按泛型签名
 * （Continuation<条目类>）或状态机
 * DebugMetadata 原始名定本，唯一命中才采用，
 * 落空维持被动学习。③ 临期续证：网关证剩余
 * <3 天（捕获自查 / 现要 / 6 小时看门任一发
 * 现）顺手 proactive 换新推送（why=
 * expiring），Aicy 平时偶尔活过存货就永远新
 * 鲜。总闸（wei 定）：未接通只尝试一次，短退
 * 避补试只限账号层未就绪且最多一次。
 */
public class AicyTts {

    /** Aicy → SystemUI：推送 BizToken（extras:
     *  token / exp=到期 epoch 秒）。 */
    public static final String ACTION_TOKEN_PUSH =
            "com.chenan.flymebobo.TTS_TOKEN_PUSH";
    /** SystemUI → Aicy：现要一枚新 token。 */
    public static final String ACTION_TOKEN_REQ =
            "com.chenan.flymebobo.TTS_TOKEN_REQ";

    private static final String AUTH_PKG =
            "com.flyme.agentos.auth";
    private static final String DRIVER_CLASS_NAME =
            "com.kai.probe.driver.CallDriver";
    private static final String DRIVER_ASSET =
            "assets/stream_driver.bin";
    private static final long DRIVE_TIMEOUT_MS = 15000;

    private final XposedModule module;
    private final Application app;
    private final ClassLoader cl;

    private volatile Class<?> entryCls;
    private volatile Class<?> resultCls;
    private volatile Class<?> providerCls;
    private volatile Field cacheField;
    // v1004: 配置类定本（原 runScan 局部 cfgCls 提
    // 升）——工厂形状判定要用它认配置字段。
    private volatile Class<?> configCls;
    // v1004: BizHttpClientFactory（auth.e）捕获：
    // 按形状（字段含提供者+配置+Function2、构造
    // 四参含此三者）定位，钩构造与建客户端方法；
    // 网关总线那台的提供者与账号 token 提供者成
    // 套收下（gatewayAcctProvider 就是驱动
    // getValidTokenWithAccountRefresh 的燃料）。
    private volatile Class<?> factoryCls;
    private volatile Field factoryProviderField;
    private volatile Field factoryConfigField;
    private volatile Field factoryAcctField;
    private volatile Object gatewayFactoryProvider;
    private volatile Object gatewayAcctProvider;
    /** getValidTokenWithAccountRefresh 本尊
     *  （形状：(Function2, Continuation) ->
     *  Object 的实例方法，懒解析）。 */
    private volatile Method refreshMethod;
    private final java.util.concurrent.atomic
            .AtomicBoolean proactiveRunning =
            new java.util.concurrent.atomic
                    .AtomicBoolean();
    private volatile long lastProactiveAttemptMs;
    /** 主动换证尝试的最小间隔（两条触发共用）。 */
    private static final long
            PROACTIVE_MIN_INTERVAL_MS =
            10 * 60 * 1000L;
    // v1005: 节律分账——上次主动换证的失败类别
    // （0=无/成功、1=账号层未就绪
    // FlymeAuthTokenUnavailable、2=其他失败）。
    // 账号层未就绪是「已接通、差临门一脚」，不烧
    // 10 分钟预算，改 45 秒短退避且最多自动补一
    // 次（见 scheduleWakeRetry）；其余失败维持
    // 10 分钟纪律。
    private volatile int lastProactiveFailKind;
    private static final long
            ACCT_NOT_READY_BACKOFF_MS = 45_000L;
    /** v1005: SystemUI 侧无脸唤醒成功后补发的现
     *  要带 wake 标记，置此解锁——下一次主动换证
     *  绕过节律一次（消费即清）。 */
    private final java.util.concurrent.atomic
            .AtomicBoolean wakeUnlock =
            new java.util.concurrent.atomic
                    .AtomicBoolean();
    private final java.util.concurrent.atomic
            .AtomicBoolean wakeRetryScheduled =
            new java.util.concurrent.atomic
                    .AtomicBoolean();
    /** v1005: 临期续证阈值——网关证剩余不足 3
     *  天即算临期，顺手主动换新（why=expiring）。 */
    private static final long NEAR_EXPIRY_SEC =
            3L * 24 * 3600;
    private final java.util.concurrent.atomic
            .AtomicBoolean expiringWatcherStarted =
            new java.util.concurrent.atomic
                    .AtomicBoolean();
    // v996: 配置锚点与总线分流——configField 是提
    // 供者身上 BizTokenConfig 形的字段；只认
    // mcp-gw/SuperAicy 总线的实例为
    // gatewayInstance，其余总线跳过。
    private volatile Field configField;
    private volatile Object gatewayInstance;
    private volatile String gatewayBus;
    private volatile String gatewayKey;
    private volatile String lastGatewayToken;
    private volatile long lastGatewayExp;
    /** 被动捕获中已证明能产出结果形证的方法
     *  （只记名归因，不盲驱动——产证方法都要外
     *  部入参，见 handleTokenRequest 注释）。 */
    private final Set<Method> tokenProducers =
            new java.util.concurrent
                    .CopyOnWriteArraySet<>();
    /** 被动捕获中已证明能读出缓存条目形的方法
     *  （现要时唯一许驱动的目标）。 */
    private volatile Method cacheReaderMethod;
    private final Set<String> skipLogged =
            new HashSet<>();
    private final AtomicBoolean scanStarted =
            new AtomicBoolean();
    private static volatile Class<?> driverClass;

    public AicyTts(XposedModule module, Application app,
            ClassLoader cl) {
        this.module = module;
        this.app = app;
        this.cl = cl;
    }

    private void log(String msg) {
        try {
            Intent it = new Intent(
                    AicyBorrow.ACTION_AICY_LOG);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("msg", "AicyTts: " + msg);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        try {
            module.log(4, "flymebobo", "AicyTts: " + msg);
        } catch (Throwable ignored) {
        }
    }

    public void install() {
        String proc = currentProcessName();
        if (proc != null
                && !"com.meizu.voiceassistant".equals(proc)) {
            log("skip non-main process " + proc);
            return;
        }
        registerReqReceiver();
        startScan();
        log("installed (proc=" + proc
                + ", token-capture mode)");
    }

    private static String currentProcessName() {
        try {
            Method m = Class.forName(
                    "android.app.ActivityThread")
                    .getMethod("currentProcessName");
            Object r = m.invoke(null);
            return r == null ? null : r.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 锚点扫描（形状 + 包名，不认混淆名）
    // ------------------------------------------------------------------

    private void startScan() {
        if (!scanStarted.compareAndSet(false, true)) {
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    runScan();
                } catch (Throwable th) {
                    log("scan thread failed: " + th);
                }
            }
        }, "aicy-token-scan");
        t.setDaemon(true);
        t.start();
    }

    private void runScan() throws Exception {
        List<String> names = enumerateClassNames();
        List<Class<?>> loaded = new ArrayList<>();
        for (String n : names) {
            if (!n.startsWith(AUTH_PKG + ".")) {
                continue;
            }
            try {
                loaded.add(Class.forName(n, false, cl));
            } catch (Throwable ignored) {
            }
        }
        if (loaded.isEmpty()) {
            log("TTS-TOKEN anchor auth-package MISS"
                    + " — token capture off");
            return;
        }
        // 第一遍：缓存条目形与结果形的候选。
        List<Class<?>> entryCands = new ArrayList<>();
        List<Class<?>> resultCands = new ArrayList<>();
        for (Class<?> c : loaded) {
            if (c.isInterface()
                    || Modifier.isAbstract(
                            c.getModifiers())) {
                continue;
            }
            List<Field> inst = instanceFields(c);
            if (inst.size() == 3
                    && fieldTypesAre(inst, String.class,
                            long.class, String.class)) {
                entryCands.add(c);
            } else if (inst.size() == 2
                    && fieldTypesAre(inst, String.class,
                            long.class)) {
                resultCands.add(c);
            }
        }
        // 第二遍：提供者 = 持有 volatile 条目字段的
        // 类；它选中的字段类型即条目类的定本。
        Class<?> provider = null;
        Field cField = null;
        Class<?> entry = null;
        for (Class<?> c : loaded) {
            if (c.isInterface()) {
                continue;
            }
            for (Field f : instanceFields(c)) {
                if (!Modifier.isVolatile(
                        f.getModifiers())) {
                    continue;
                }
                if (entryCands.contains(f.getType())) {
                    provider = c;
                    cField = f;
                    entry = f.getType();
                    break;
                }
            }
            if (provider != null) {
                break;
            }
        }
        if (provider == null) {
            log("TTS-TOKEN anchor provider MISS"
                    + " (entry candidates="
                    + entryCands.size()
                    + ") — token capture off");
            return;
        }
        entryCls = entry;
        providerCls = provider;
        cField.setAccessible(true);
        cacheField = cField;
        // v996: 定位提供者的配置字段——多总线分流
        // 全靠它。v997: 形状口径按 13.0.87 反编译
        // 实锤修正——BizTokenConfig（auth.i）是七
        // 字段：String×3（baseUrl/busId/cacheKey）
        // + long（refreshSkewSeconds）+ enum
        // （BizTokenFormat）+ 派生 String（token 交
        // 换 URL）+ Url 对象；v996 按「恰五字段」验
        // 永远不命中（真机 config anchor MISS、被迫
        // 全抄、错种证 401 的源头）。改按核心字段
        // 计数验（String≥3 + long 恰 1 + enum≥1，
        // 派生字段不限），内容分类在 readConfigTag
        // 里兜底把关。
        Field cfgField = null;
        Class<?> cfgCls = null;
        for (Field f : instanceFields(provider)) {
            Class<?> ft = f.getType();
            if (ft.isPrimitive() || ft.isInterface()
                    || Modifier.isAbstract(
                            ft.getModifiers())) {
                continue;
            }
            List<Field> cf = instanceFields(ft);
            if (isConfigShape(cf)) {
                cfgField = f;
                cfgCls = ft;
                break;
            }
        }
        if (cfgField != null) {
            cfgField.setAccessible(true);
            configField = cfgField;
            configCls = cfgCls;
        } else {
            log("TTS-TOKEN config anchor MISS"
                    + " — capture unfiltered"
                    + " (v995 behaviour)");
        }
        // 结果类：候选里挑一个与提供者同包的即可
        // （形状相同的一对 (String,long) 类可能不
        // 止一个——提取时按形状兜底，不靠这一个定
        // 本）。
        if (!resultCands.isEmpty()) {
            resultCls = resultCands.get(0);
        }
        log("TTS-TOKEN anchor ok: provider="
                + provider.getName() + " entry="
                + entry.getName() + " result="
                + (resultCls == null ? "?"
                        : resultCls.getName())
                + " config="
                + (cfgCls == null ? "?"
                        : cfgCls.getName()));
        installCaptureHooks();
        // v1005: 读缓存方法按形状自学（被动学习
        // 冷启动永远等不到，见 resolveCacheReader-
        // ByShape 注释）；失败只记日志。
        try {
            resolveCacheReaderByShape();
        } catch (Throwable t) {
            log("TTS-TOKEN cache-reader resolve"
                    + " failed: " + t);
        }
        // v1004: 工厂锚点（主动换证的燃料来源）——
        // 失败只记日志，被动捕获照常工作。
        try {
            resolveFactory(loaded);
        } catch (Throwable t) {
            log("TTS-TOKEN factory resolve failed: "
                    + t);
        }
    }

    private static List<Field> instanceFields(
            Class<?> c) {
        List<Field> out = new ArrayList<>();
        try {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(
                        f.getModifiers())) {
                    out.add(f);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 字段类型多重集是否恰为给定的三个类型。 */
    private static boolean fieldTypesAre(
            List<Field> fields, Class<?>... types) {
        if (fields.size() != types.length) {
            return false;
        }
        boolean[] used = new boolean[types.length];
        for (Field f : fields) {
            boolean matched = false;
            for (int i = 0; i < types.length; i++) {
                if (!used[i] && f.getType() == types[i]) {
                    used[i] = true;
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return false;
            }
        }
        return true;
    }

    /** BizTokenConfig 形（v997 按实锤修正）：
     *  String ≥3 + long 恰 1 + enum ≥1，其余字段
     *  （派生 String、Url 等）不限——真类 auth.i
     *  共七字段，v996 的恰五字段口径永不命中。 */
    private static boolean isConfigShape(
            List<Field> fields) {
        int strings = 0;
        int longs = 0;
        int enums = 0;
        for (Field f : fields) {
            Class<?> t = f.getType();
            if (t == String.class) {
                strings++;
            } else if (t == long.class) {
                longs++;
            } else if (t.isEnum()) {
                enums++;
            }
        }
        return strings >= 3 && longs == 1
                && enums >= 1;
    }

    /** 配置对象里的 String 按内容分类（不靠字段
     *  声明顺序）：http 开头 = baseUrl、_token 结
     *  尾 = cacheKey、剩下的 = busId。v997：真类
     *  还有第四个 String（派生的 token 交换 URL
     *  = baseUrl + "/business/token"，同为 http
     *  开头）——http 候选里取最短的那个才是
     *  baseUrl 本体。纯函数，JVM harness 直验。
     *  @return {baseUrl, busId, cacheKey}，分不
     *  全返回 null。 */
    static String[] classifyConfigStrings(
            String[] strs) {
        if (strs == null) {
            return null;
        }
        String url = null;
        String bus = null;
        String key = null;
        for (String s : strs) {
            if (s == null) {
                continue;
            }
            if (s.startsWith("http")) {
                if (url == null
                        || s.length() < url.length()) {
                    url = s;
                }
            } else if (s.endsWith("_token")) {
                key = s;
            } else if (bus == null) {
                bus = s;
            }
        }
        if (url == null || bus == null
                || key == null) {
            return null;
        }
        return new String[]{url, bus, key};
    }

    /** TTS 合成网关（mcp-gw.flyme.com）认的证来
     *  自 SuperAicy 总线；llm-router 的 agentos
     *  总线证在它上面不认。纯函数，harness 直验。 */
    static boolean isGatewayTag(String[] tag) {
        if (tag == null) {
            return false;
        }
        return (tag[0] != null && tag[0].contains(
                "mcp-gw.flyme.com"))
                || "SuperAicy".equals(tag[1]);
    }

    /** 读某提供者实例的配置标签 {baseUrl, busId,
     *  cacheKey}；配置锚点缺位/读不到返回 null。 */
    private String[] readConfigTag(Object inst) {
        Field cf = configField;
        if (inst == null || cf == null) {
            return null;
        }
        try {
            Object cfg = cf.get(inst);
            return classifyConfigObject(cfg);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1004: 直接给配置对象分类（工厂捕获时手里
     *  的是配置本体，不是提供者）。 */
    private String[] classifyConfigObject(
            Object cfg) {
        if (cfg == null) {
            return null;
        }
        try {
            List<String> strs = new ArrayList<>();
            for (Field f : instanceFields(
                    cfg.getClass())) {
                if (f.getType() == String.class) {
                    f.setAccessible(true);
                    strs.add((String) f.get(cfg));
                }
            }
            return classifyConfigStrings(
                    strs.toArray(new String[0]));
        } catch (Throwable t) {
            return null;
        }
    }

    /** 提供者实例出现时调用，按其配置标签分流：
     *  网关总线的记为 gatewayInstance 并回 true；
     *  其他总线的跳过并打一次性日志；标签读不到
     *  保守回 false（宁漏推、不推错种）。配置锚
     *  点整体缺位时退回 v995 行为（不分总线全
     *  收），不静默失效。 */
    private boolean onProviderSeen(Object self) {
        if (configField == null) {
            gatewayInstance = self;
            return true;
        }
        String[] tag = readConfigTag(self);
        if (isGatewayTag(tag)) {
            gatewayInstance = self;
            gatewayBus = tag[1];
            gatewayKey = tag[2];
            return true;
        }
        if (tag != null) {
            String k = tag[1] + "/" + tag[2];
            synchronized (skipLogged) {
                if (skipLogged.add(k)) {
                    log("TTS-TOKEN skip non-gateway"
                            + " provider bus=" + tag[1]
                            + " key=" + tag[2]
                            + " (its BizToken is not"
                            + " for the mcp-gw"
                            + " gateway)");
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // v1004: 工厂锚点（BizHttpClientFactory）——按
    // 形状定位、钩构造+建客户端方法、网关那台成套
    // 收下提供者与账号 token 提供者。
    // ------------------------------------------------------------------

    /** 工厂形状：实例字段含提供者类、配置类、
     *  Function2 三者，且有四参构造的参数集合同
     *  时含此三者（auth.e 实锤：(core.network.j,
     *  auth.m, auth.i, Function2)；插件配置类
     *  auth.a 只有 (m, Function2, Url) 且无此构
     *  造，被形状排除）。 */
    private void resolveFactory(
            List<Class<?>> loaded) throws Exception {
        Class<?> fn2 = Class.forName(
                "kotlin.jvm.functions.Function2",
                false, cl);
        Class<?> pc = providerCls;
        Class<?> cc = configCls;
        if (pc == null || cc == null) {
            log("TTS-TOKEN factory anchor skipped"
                    + " (provider/config anchor"
                    + " missing)");
            return;
        }
        Class<?> found = null;
        Field pF = null;
        Field cF = null;
        Field aF = null;
        for (Class<?> c : loaded) {
            if (c.isInterface()
                    || Modifier.isAbstract(
                            c.getModifiers())) {
                continue;
            }
            Field fp = null;
            Field fc = null;
            Field fa = null;
            for (Field f : instanceFields(c)) {
                if (f.getType() == pc) {
                    fp = f;
                } else if (f.getType() == cc) {
                    fc = f;
                } else if (f.getType() == fn2) {
                    fa = f;
                }
            }
            if (fp == null || fc == null
                    || fa == null) {
                continue;
            }
            boolean ctorOk = false;
            for (Constructor<?> ctor : c
                    .getDeclaredConstructors()) {
                Class<?>[] pt =
                        ctor.getParameterTypes();
                if (pt.length != 4) {
                    continue;
                }
                boolean hasP = false;
                boolean hasC = false;
                boolean hasA = false;
                for (Class<?> t : pt) {
                    if (t == pc) {
                        hasP = true;
                    } else if (t == cc) {
                        hasC = true;
                    } else if (t == fn2) {
                        hasA = true;
                    }
                }
                if (hasP && hasC && hasA) {
                    ctorOk = true;
                    break;
                }
            }
            if (!ctorOk) {
                continue;
            }
            found = c;
            pF = fp;
            cF = fc;
            aF = fa;
            break;
        }
        if (found == null) {
            log("TTS-TOKEN factory anchor MISS"
                    + " — proactive exchange off"
                    + " (passive capture only)");
            return;
        }
        pF.setAccessible(true);
        cF.setAccessible(true);
        aF.setAccessible(true);
        factoryCls = found;
        factoryProviderField = pF;
        factoryConfigField = cF;
        factoryAcctField = aF;
        log("TTS-TOKEN factory anchor ok: "
                + found.getName());
        installFactoryHooks(fn2);
    }

    private void installFactoryHooks(Class<?> fn2) {
        int hooks = 0;
        try {
            for (Constructor<?> ctor : factoryCls
                    .getDeclaredConstructors()) {
                module.hook(ctor).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain
                                        .proceed();
                                try {
                                    onFactorySeen(chain
                                            .getThisObject());
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                hooks++;
            }
        } catch (Throwable t) {
            log("TTS-TOKEN factory ctor hook fail: "
                    + t);
        }
        // 建客户端方法（返回 io.ktor.client.b）：
        // 构造若被错过（DI 先于扫描建好），客户端
        // 建出来时照样能逮到工厂本体。
        try {
            Class<?> clientCls = Class.forName(
                    "io.ktor.client.b", false, cl);
            for (Method m : factoryCls
                    .getDeclaredMethods()) {
                if (Modifier.isStatic(
                        m.getModifiers())
                        || m.getReturnType()
                                != clientCls) {
                    continue;
                }
                m.setAccessible(true);
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain
                                        .proceed();
                                try {
                                    onFactorySeen(chain
                                            .getThisObject());
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                hooks++;
            }
        } catch (Throwable t) {
            log("TTS-TOKEN factory method hook"
                    + " fail: " + t);
        }
        log("TTS-TOKEN factory hooks ok (hooked="
                + hooks + ")");
    }

    /** 工厂实例出现时调用：按其自带配置分类，只
     *  收网关总线那台——提供者与账号提供者成套
     *  记下，并顺手把提供者登记进既有捕获口径；
     *  随后后台自查一次缓存，无新鲜证就主动换。 */
    private void onFactorySeen(Object factory) {
        if (factory == null
                || factoryProviderField == null) {
            return;
        }
        try {
            Object provider = factoryProviderField
                    .get(factory);
            Object cfg = factoryConfigField
                    .get(factory);
            Object acct = factoryAcctField
                    .get(factory);
            if (provider == null || cfg == null
                    || acct == null) {
                return;
            }
            String[] tag = classifyConfigObject(cfg);
            if (!isGatewayTag(tag)) {
                if (tag != null) {
                    String k = tag[1] + "/" + tag[2];
                    synchronized (skipLogged) {
                        if (skipLogged.add(
                                "factory:" + k)) {
                            log("TTS-TOKEN skip"
                                    + " non-gateway"
                                    + " factory bus="
                                    + tag[1] + " key="
                                    + tag[2]);
                        }
                    }
                }
                return;
            }
            boolean first = gatewayAcctProvider
                    == null;
            gatewayFactoryProvider = provider;
            gatewayAcctProvider = acct;
            if (gatewayInstance != provider) {
                onProviderSeen(provider);
            }
            if (first) {
                log("TTS-TOKEN factory captured"
                        + " bus=" + tag[1] + " key="
                        + tag[2] + " (proactive"
                        + " exchange armed)");
                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        proactiveCheckAfterCapture();
                    }
                }, "aicy-token-proactive");
                t.setDaemon(true);
                t.start();
                // v1005: 临期看门线（6 小时自查）。
                startExpiringWatcher();
            }
        } catch (Throwable t) {
            log("TTS-TOKEN factory seen failed: "
                    + t);
        }
    }

    /** 工厂捕获后的自查：缓存已有新鲜证就只推一
     *  遍（去重在 pushToken 里），没有/过期才主
     *  动换证。 */
    private void proactiveCheckAfterCapture() {
        try {
            Object inst = gatewayFactoryProvider;
            if (inst == null) {
                return;
            }
            String[] te = readGatewayCache(inst);
            if (te != null) {
                long exp = parseLong(te[1]);
                long nowSec = System
                        .currentTimeMillis() / 1000L;
                if (exp == 0L
                        || exp > nowSec + 120L) {
                    readCacheAndPush(inst,
                            "proactive");
                    log("TTS-TOKEN proactive skip:"
                            + " gateway cache fresh");
                    // v1005: 新鲜但临期（<3 天）顺
                    // 手续一枚，存货永远新鲜。
                    maybeRenewExpiring(exp, "capture");
                    return;
                }
            }
            proactiveExchange("capture", false);
        } catch (Throwable t) {
            log("TTS-TOKEN proactive check failed: "
                    + t);
        }
    }

    /** getValidTokenWithAccountRefresh 按形状解
     *  析（auth.m.f 实锤签名：(Function2,
     *  Continuation) -> Object，全提供者唯一）。 */
    private Method resolveRefreshMethod() {
        Method m = refreshMethod;
        if (m != null) {
            return m;
        }
        try {
            Class<?> fn2 = Class.forName(
                    "kotlin.jvm.functions.Function2",
                    false, cl);
            Class<?> cont = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            for (Method cand : providerCls
                    .getDeclaredMethods()) {
                if (Modifier.isStatic(
                        cand.getModifiers())
                        || cand.getReturnType()
                                != Object.class) {
                    continue;
                }
                Class<?>[] pt =
                        cand.getParameterTypes();
                if (pt.length == 2 && pt[0] == fn2
                        && cont.isAssignableFrom(
                                pt[1])) {
                    cand.setAccessible(true);
                    refreshMethod = cand;
                    return cand;
                }
            }
        } catch (Throwable t) {
            log("TTS-TOKEN refresh method resolve"
                    + " failed: " + t);
        }
        return null;
    }

    /** v1004 主动换证：用工厂自带的账号 token 提
     *  供者驱动提供者的 getValidTokenWith-
     *  AccountRefresh（与宿主插件逐字同款的调
     *  用），逼它把懒换的证当场换出来；换完读缓
     *  存推送（src=proactive）。纪律：≥10 分钟才
     *  许再试（尝试即记账，失败也算）、同一时刻
     *  只跑一趟、失败只记日志回 false 交还原有
     *  路径。@return 是否换到并推出了证。 */
    private boolean proactiveExchange(String why,
            boolean forcePush) {
        if (!proactiveRunning.compareAndSet(false,
                true)) {
            log("TTS-TOKEN proactive busy, skip"
                    + " why=" + why);
            return false;
        }
        try {
            long now = System.currentTimeMillis();
            // v1005 节律分账：wake 解锁最优先（唤
            // 醒成功事件换来的一次立即重试）；账
            // 号层未就绪只退避 45 秒；其余维持
            // 10 分钟。
            boolean unlocked = wakeUnlock
                    .compareAndSet(true, false);
            if (unlocked) {
                log("TTS-TOKEN proactive unlock"
                        + " (wake) why=" + why);
            } else {
                long gateMs = lastProactiveFailKind
                        == 1
                        ? ACCT_NOT_READY_BACKOFF_MS
                        : PROACTIVE_MIN_INTERVAL_MS;
                if (now - lastProactiveAttemptMs
                        < gateMs) {
                    log("TTS-TOKEN proactive skip"
                            + " ("
                            + (lastProactiveFailKind
                                    == 1
                                    ? "acct-not-ready"
                                            + " backoff"
                                    : "rate")
                            + ", last="
                            + ((now
                                    - lastProactiveAttemptMs)
                                    / 1000)
                            + "s ago) why=" + why);
                    return false;
                }
            }
            Object inst = gatewayFactoryProvider;
            if (inst == null) {
                inst = gatewayInstance;
            }
            Object acct = gatewayAcctProvider;
            Method f = resolveRefreshMethod();
            if (inst == null || acct == null
                    || f == null) {
                log("TTS-TOKEN proactive"
                        + " unavailable why=" + why
                        + " (factory/provider/"
                        + "account-provider not"
                        + " captured)");
                return false;
            }
            lastProactiveAttemptMs = now;
            log("TTS-TOKEN proactive exchange start"
                    + " why=" + why + " bus="
                    + gatewayBus + " key="
                    + gatewayKey);
            Object[] outcome = driveSuspend(inst, f,
                    new Object[]{acct});
            if (outcome[1] != null) {
                // v1005: 失败按因分账——账号层未
                // 就绪（冷启动时 Aicy 账号层还没
                // 暖）记 kind=1 并排一次 45 秒后
                // 的自动补试（wake-retry，最多一
                // 次）；其余失败 kind=2，维持
                // 10 分钟节律。
                boolean acctNotReady = String
                        .valueOf(outcome[1]).contains(
                                "FlymeAuthToken"
                                        + "Unavailable");
                lastProactiveFailKind = acctNotReady
                        ? 1 : 2;
                log("TTS-TOKEN proactive exchange"
                        + " err why=" + why + ": "
                        + outcome[1]);
                if (acctNotReady
                        && !"wake-retry".equals(why)) {
                    scheduleWakeRetry();
                }
                return false;
            }
            String[] te = readGatewayCache(inst);
            if (te != null) {
                lastProactiveFailKind = 0;
                pushToken(te[0], parseLong(te[1]),
                        "proactive", forcePush);
                log("TTS-TOKEN proactive exchange"
                        + " ok why=" + why);
                return true;
            }
            if (outcome[0] instanceof String
                    && !((String) outcome[0])
                            .isEmpty()) {
                // 交换回了证但缓存还没落上：直接推
                // 返回值（exp 未知给 0，口径同
                // BizTokenState：让网关 401 来判）。
                lastProactiveFailKind = 0;
                pushToken((String) outcome[0], 0L,
                        "proactive", forcePush);
                log("TTS-TOKEN proactive exchange"
                        + " ok (direct result) why="
                        + why);
                return true;
            }
            lastProactiveFailKind = 2;
            log("TTS-TOKEN proactive exchange"
                    + " produced no token why="
                    + why);
            return false;
        } catch (Throwable t) {
            lastProactiveFailKind = 2;
            log("TTS-TOKEN proactive exchange"
                    + " failed why=" + why + ": " + t);
            return false;
        } finally {
            proactiveRunning.set(false);
        }
    }

    /** v1005: 账号层未就绪时排一次（且仅一次）
     *  45 秒后的自动补试——冷启动时 Aicy 账号层
     *  要几十秒才暖，无脸唤醒拉起它也一样；补试
     *  落在暖机之后，正好接力。补试本身再失败不
     *  续排（why=wake-retry 在 proactiveExchange
     *  里被排除），等下一个自然触发点。 */
    private void scheduleWakeRetry() {
        if (!wakeRetryScheduled.compareAndSet(false,
                true)) {
            return;
        }
        log("TTS-TOKEN proactive retry scheduled"
                + " (account-not-ready, 45s, once)");
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(
                            ACCT_NOT_READY_BACKOFF_MS);
                } catch (InterruptedException e) {
                    wakeRetryScheduled.set(false);
                    return;
                }
                wakeRetryScheduled.set(false);
                // 自置解锁：别让 45 秒闸门的临界
                // 毫秒把这唯一一次补试吞掉。
                wakeUnlock.set(true);
                proactiveExchange("wake-retry", false);
            }
        }, "aicy-token-wake-retry");
        t.setDaemon(true);
        t.start();
    }

    /** v1005: 临期续证——缓存证还有效但剩余不足
     *  3 天时，后台顺手主动换一枚新的（why=
     *  expiring，节律/单飞沿 proactiveExchange
     *  既有纪律，不高频打扰）。Aicy 平时偶尔活
     *  过，存货就永远新鲜。 */
    private void maybeRenewExpiring(long expSec,
            String from) {
        if (expSec == 0L) {
            return;
        }
        long nowSec = System.currentTimeMillis()
                / 1000L;
        if (expSec <= nowSec
                || expSec - nowSec >= NEAR_EXPIRY_SEC) {
            return;
        }
        log("TTS-TOKEN expiring renewal kicked"
                + " from=" + from + " margin="
                + ((expSec - nowSec) / 3600) + "h");
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                proactiveExchange("expiring", false);
            }
        }, "aicy-token-expiring");
        t.setDaemon(true);
        t.start();
    }

    /** v1005: 临期看门——工厂捕获后起一条 6 小
     *  时一轮的自查线（进程活着期间），网关证临
     *  期就顺手续一枚。与 SystemUI 侧每日一查并
     *  存：一个是它活着时的顺手、一个是咱们的日
     *  历，共用 proactiveExchange 的单飞与退避，
     *  不互相打架。 */
    private void startExpiringWatcher() {
        if (!expiringWatcherStarted.compareAndSet(
                false, true)) {
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        Thread.sleep(6L * 3600 * 1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                    try {
                        Object inst =
                                gatewayFactoryProvider;
                        if (inst == null) {
                            inst = gatewayInstance;
                        }
                        if (inst == null) {
                            continue;
                        }
                        String[] te = readGatewayCache(
                                inst);
                        if (te != null) {
                            maybeRenewExpiring(
                                    parseLong(te[1]),
                                    "watcher");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "aicy-token-expiring-watch");
        t.setDaemon(true);
        t.start();
    }

    private List<String> enumerateClassNames()
            throws Exception {
        List<String> out = new ArrayList<>();
        Class<?> bdl = Class.forName(
                "dalvik.system.BaseDexClassLoader",
                false, cl);
        Field pathListF = bdl.getDeclaredField("pathList");
        pathListF.setAccessible(true);
        Object pathList = pathListF.get(cl);
        Field elementsF = pathList.getClass()
                .getDeclaredField("dexElements");
        elementsF.setAccessible(true);
        Object[] elements = (Object[]) elementsF
                .get(pathList);
        for (Object el : elements) {
            if (el == null) {
                continue;
            }
            Field dfF = el.getClass()
                    .getDeclaredField("dexFile");
            dfF.setAccessible(true);
            Object df = dfF.get(el);
            if (df == null) {
                continue;
            }
            Method entriesM = df.getClass()
                    .getMethod("entries");
            @SuppressWarnings("unchecked")
            Enumeration<String> en =
                    (Enumeration<String>) entriesM
                            .invoke(df);
            while (en.hasMoreElements()) {
                out.add(en.nextElement());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 捕获钩（构造记实例 + 挂起方法后置抄 token）
    // ------------------------------------------------------------------

    private void installCaptureHooks() {
        int ctors = 0;
        try {
            for (Constructor<?> ctor : providerCls
                    .getDeclaredConstructors()) {
                module.hook(ctor).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain.proceed();
                                try {
                                    Object self = chain
                                            .getThisObject();
                                    if (self != null
                                            && onProviderSeen(
                                                    self)) {
                                        readCacheAndPush(
                                                self,
                                                "ctor");
                                    }
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                ctors++;
            }
        } catch (Throwable t) {
            log("TTS-TOKEN ctor hook fail: " + t);
        }
        int methods = 0;
        try {
            Class<?> cont = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            for (Method m : providerCls
                    .getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers())
                        || m.getReturnType()
                                != Object.class) {
                    continue;
                }
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 0 || cont == null
                        || !cont.isAssignableFrom(
                                pt[pt.length - 1])) {
                    continue;
                }
                m.setAccessible(true);
                final Method hookedMethod = m;
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface.Chain chain)
                                    throws Throwable {
                                Object out = chain
                                        .proceed();
                                try {
                                    Object self = chain
                                            .getThisObject();
                                    if (self != null
                                            && onProviderSeen(
                                                    self)) {
                                        // 挂起函数的返回值在
                                        // 同步完成时即 out 本
                                        // 人；挂起未完时 out 是
                                        // COROUTINE_SUSPENDED
                                        // 标记、形状不合会被自
                                        // 然跳过（真值随后经缓
                                        // 存字段在下一次钩里抄
                                        // 到）。
                                        String[] te =
                                                extractTokenExp(
                                                        out,
                                                        false);
                                        if (te != null) {
                                            // 能产证的方法
                                            // 记名归因（src
                                            // 带方法名，下
                                            // 次日志可分辨
                                            // 哪条路出的
                                            // 证）。
                                            tokenProducers
                                                    .add(
                                                            hookedMethod);
                                            pushToken(
                                                    te[0],
                                                    parseLong(
                                                            te[1]),
                                                    "method:"
                                                            + hookedMethod
                                                                    .getName(),
                                                    false);
                                        } else {
                                            // 返回缓存条目
                                            // 形的方法（如
                                            // readCached-
                                            // Token）：记下
                                            // 它是现要时唯
                                            // 一可安全驱动
                                            // 的目标。
                                            String[] ee =
                                                    extractTokenExp(
                                                            out,
                                                            true);
                                            if (ee != null) {
                                                cacheReaderMethod =
                                                        hookedMethod;
                                            }
                                        }
                                        readCacheAndPush(
                                                self,
                                                "cache:"
                                                        + hookedMethod
                                                                .getName());
                                    }
                                } catch (Throwable ignored) {
                                }
                                return out;
                            }
                        });
                methods++;
            }
        } catch (Throwable t) {
            log("TTS-TOKEN method hook fail: " + t);
        }
        log("TTS-TOKEN capture hooks ok (ctors="
                + ctors + " + suspend methods="
                + methods + ")");
    }

    // ------------------------------------------------------------------
    // v1005: 读缓存方法按形状自学（13.0.87 反编译
    // 实锤：auth.m 的单参挂起方法共三个——
    // a=clearCache、i=readCachedToken、
    // l=removeCachedToken，其中两个是销毁性的，
    // 绝不许盲驱动）。被动学习只能等宿主自己调
    // 它且同步返回条目形才学得到，冷启动永远等
    // 不到（v1004 真机实锤：req 兜底报「no
    // learned cache-reader method yet」到手动激
    // 活为止）。本版按两条形状判据定本、只许唯
    // 一命中：① 泛型签名——readCachedToken 的
    // Continuation 类型实参是条目类，另两个是
    // kotlin.Unit；② 状态机类的 DebugMetadata
    // ——m 元素保留原始方法名 readCachedToken。
    // 两条都落空就维持被动学习，不硬造。
    // ------------------------------------------------------------------

    private void resolveCacheReaderByShape() {
        if (cacheReaderMethod != null
                || providerCls == null
                || entryCls == null) {
            return;
        }
        try {
            Class<?> cont = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            List<Method> cands = new ArrayList<>();
            for (Method m : providerCls
                    .getDeclaredMethods()) {
                if (Modifier.isStatic(
                        m.getModifiers())
                        || m.getReturnType()
                                != Object.class) {
                    continue;
                }
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && cont
                        .isAssignableFrom(pt[0])) {
                    m.setAccessible(true);
                    cands.add(m);
                }
            }
            if (cands.isEmpty()) {
                log("TTS-TOKEN cache-reader shape:"
                        + " no single-arg suspend"
                        + " candidates");
                return;
            }
            // 判据①：泛型签名（Continuation 的类
            // 型实参 == 条目类；Unit 的两个销毁方
            // 法天然被排除）。
            Method hit = null;
            int hits = 0;
            for (Method m : cands) {
                try {
                    java.lang.reflect.Type[] gt = m
                            .getGenericParameterTypes();
                    if (gt.length == 1 && gt[0]
                            instanceof java.lang
                                    .reflect
                                    .ParameterizedType) {
                        java.lang.reflect.Type[] aa =
                                ((java.lang.reflect
                                        .ParameterizedType)
                                        gt[0])
                                        .getActualTypeArguments();
                        if (aa.length == 1
                                && contArgIsEntry(
                                        aa[0])) {
                            hit = m;
                            hits++;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (hits == 1) {
                cacheReaderMethod = hit;
                log("TTS-TOKEN cache-reader learned"
                        + " by shape: " + hit.getName()
                        + " via generic-signature"
                        + " (Continuation<entry>)");
                return;
            }
            // 判据②：状态机类的 DebugMetadata 原
            // 始方法名（死字符串锚点）。
            hit = null;
            hits = 0;
            for (Method m : cands) {
                try {
                    Class<?> sm = Class.forName(
                            providerCls.getName() + "$"
                                    + m.getName() + "$1",
                            false, cl);
                    for (java.lang.annotation
                            .Annotation an : sm
                                    .getDeclaredAnnotations()) {
                        if (!("kotlin.coroutines.jvm"
                                + ".internal"
                                + ".DebugMetadata")
                                .equals(an.annotationType()
                                        .getName())) {
                            continue;
                        }
                        Method mm = an.annotationType()
                                .getMethod("m");
                        Object v = mm.invoke(an);
                        if ("readCachedToken"
                                .equals(v)) {
                            hit = m;
                            hits++;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (hits == 1) {
                cacheReaderMethod = hit;
                log("TTS-TOKEN cache-reader learned"
                        + " by shape: " + hit.getName()
                        + " via debug-metadata");
                return;
            }
            log("TTS-TOKEN cache-reader shape"
                    + " unresolved (candidates="
                    + cands.size()
                    + ") — passive learning only");
        } catch (Throwable t) {
            log("TTS-TOKEN cache-reader shape"
                    + " resolve failed: " + t);
        }
    }

    /** 泛型实参是否指向条目类（直接类型或
     *  ? super 条目 的通配符下界）。 */
    private boolean contArgIsEntry(
            java.lang.reflect.Type t) {
        if (t == entryCls) {
            return true;
        }
        if (t instanceof java.lang.reflect
                .WildcardType) {
            java.lang.reflect.Type[] lb =
                    ((java.lang.reflect.WildcardType) t)
                            .getLowerBounds();
            return lb.length == 1 && lb[0] == entryCls;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // token 提取 / 推送
    // ------------------------------------------------------------------

    /** 从结果形 (String,long) 或条目形 (String,
     *  long,String) 对象里提取 {token, exp}；形状
     *  不合返回 null。条目形的两个 String 靠「64
     *  位 hex = 指纹」区分（指纹是 SHA-256 hex，
     *  定点反编译实锤）。 */
    private static String[] extractTokenExp(Object o,
            boolean entry) {
        if (o == null) {
            return null;
        }
        try {
            List<Field> inst = instanceFields(
                    o.getClass());
            if (entry) {
                if (inst.size() != 3 || !fieldTypesAre(
                        inst, String.class, long.class,
                        String.class)) {
                    return null;
                }
            } else {
                if (inst.size() != 2 || !fieldTypesAre(
                        inst, String.class,
                        long.class)) {
                    return null;
                }
            }
            String token = null;
            long exp = 0L;
            for (Field f : inst) {
                f.setAccessible(true);
                if (f.getType() == long.class) {
                    exp = f.getLong(o);
                } else if (f.getType() == String.class) {
                    String v = (String) f.get(o);
                    if (v == null) {
                        continue;
                    }
                    if (entry && v.matches(
                            "[0-9a-f]{64}")) {
                        continue; // 指纹，不是 token。
                    }
                    if (token == null) {
                        token = v;
                    }
                }
            }
            if (token == null || token.isEmpty()) {
                return null;
            }
            return new String[]{token,
                    String.valueOf(exp)};
        } catch (Throwable t) {
            return null;
        }
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** 读给定（网关）实例的缓存条目，提取
     *  {token, exp}；读不到返回 null。 */
    private String[] readGatewayCache(Object inst) {
        Field f = cacheField;
        if (inst == null || f == null) {
            return null;
        }
        try {
            Object entry = f.get(inst);
            return extractTokenExp(entry, true);
        } catch (Throwable t) {
            return null;
        }
    }

    private void readCacheAndPush(Object inst,
            String src) {
        String[] te = readGatewayCache(inst);
        if (te != null) {
            pushToken(te[0], parseLong(te[1]), src,
                    false);
        }
    }

    /** @param force 现要应答专用：绕过去重强推
     *  （v995 的去重把 SystemUI 重启后的现要应
     *  答吞了——「推过了」不等于「对方手里有」，
     *  对端状态只有它自己知道）。 */
    private void pushToken(String token, long exp,
            String src, boolean force) {
        if (token == null || token.isEmpty()) {
            return;
        }
        if (!force
                && token.equals(lastGatewayToken)
                && exp == lastGatewayExp) {
            return;
        }
        lastGatewayToken = token;
        lastGatewayExp = exp;
        Intent it = new Intent(ACTION_TOKEN_PUSH);
        // 接收器在 SystemUI（VoiceAnnouncer），按
        // 接收方进程包名投递（v840/v994 口径）。
        it.setPackage("com.android.systemui");
        it.putExtra("token", token);
        it.putExtra("exp", exp);
        try {
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        // token 本体永不落日志：只记来源方法、总
        // 线、cacheKey、长度与到期——真机日志凭
        // bus/key 即可判证种对不对。
        log("TTS-TOKEN pushed src=" + src + " bus="
                + gatewayBus + " key=" + gatewayKey
                + " len=" + token.length()
                + " exp=" + exp
                + (force ? " (forced)" : ""));
    }

    // ------------------------------------------------------------------
    // TOKEN_REQ 服务（强推网关缓存；过期才驱动
    // 已证明的读缓存方法）
    // ------------------------------------------------------------------

    private void registerReqReceiver() {
        try {
            IntentFilter filter = new IntentFilter(
                    ACTION_TOKEN_REQ);
            BroadcastReceiver receiver =
                    new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context,
                                final Intent intent) {
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    handleTokenRequest(
                                            intent);
                                }
                            }, "aicy-token-req").start();
                        }
                    };
            try {
                Method m = Context.class.getMethod(
                        "registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, int.class);
                // 2 = RECEIVER_EXPORTED
                m.invoke(app, receiver, filter,
                        Integer.valueOf(2));
            } catch (Throwable t) {
                app.registerReceiver(receiver, filter);
            }
            log("token-req receiver registered");
        } catch (Throwable t) {
            log("token-req receiver failed " + t);
        }
    }

    private void handleTokenRequest(Intent intent) {
        try {
            // v1005: 无脸唤醒成功后补发的现要带
            // wake 标记——解锁一次主动换证的节律
            // （账号层这会儿多半已暖，临门一脚当
            // 场补上）。
            if (intent != null && intent
                    .getBooleanExtra("wake", false)) {
                wakeUnlock.set(true);
                log("TTS-TOKEN wake unlock armed"
                        + " (req extra)");
            }
            // 只认网关实例（v996 总线分流）：其他总
            // 线的证递过去也用不上。
            Object inst = gatewayInstance;
            if (inst == null) {
                log("TTS-TOKEN req: no gateway"
                        + " provider captured yet");
                return;
            }
            // 先抄网关缓存：有就强推（绕过去重——
            // 对端刚重启时手里是空的，「上次推过」
            // 不作数，02:15:54 实锤）；还新鲜就到
            // 此为止。
            String[] te = readGatewayCache(inst);
            if (te != null) {
                long exp = parseLong(te[1]);
                pushToken(te[0], exp, "req", true);
                long nowSec = System
                        .currentTimeMillis() / 1000L;
                if (exp == 0L
                        || exp > nowSec + 120L) {
                    // v1005: 新鲜但临期顺手续证。
                    maybeRenewExpiring(exp, "req");
                    return;
                }
            }
            // v1004: 缓存过期/缺位先升级主动换证
            // （工厂已捕获时）——驱动宿主自己的
            // getValidTokenWithAccountRefresh 把
            // 懒换的证当场换出来；成功即收工。被
            // 节律挡住/失败才落回下面的读缓存驱
            // 动（原有路径不废）。
            if (gatewayAcctProvider != null
                    && proactiveExchange("req",
                            true)) {
                return;
            }
            // 缓存过期/缺位：只许驱动被动捕获已证
            // 明「能读出缓存条目」的方法（read-
            // CachedToken 形，单参 Continuation）。
            // 产证方法都要外部入参（账号 token /
            // 账号提供者函数），我们造不出、不许盲
            // 驱动——唯一例外是上面的 v1004 主动换
            // 证：递进去的是工厂自带的那枚账号提供
            // 者本体，不是我们造的。更不许盲试其他
            // 单参方法——里面混着 clearCache /
            // removeCachedToken，盲驱动会清掉
            // Aicy 自己的缓存（v995 隐患，本版堵
            // 死）。驱动读缓存方法可逼它把持久化
            // 的最新条目载入内存再抄出来。
            Method reader = cacheReaderMethod;
            if (reader == null
                    || reader.getParameterTypes()
                            .length != 1) {
                log("TTS-TOKEN req: gateway cache"
                        + " stale/absent and no learned"
                        + " cache-reader method yet"
                        + " (passive capture pending)");
                return;
            }
            Object[] outcome = driveSuspend(inst,
                    reader, new Object[0]);
            if (outcome[1] != null) {
                log("TTS-TOKEN drive "
                        + reader.getName() + " err: "
                        + outcome[1]);
                return;
            }
            String[] de = extractTokenExp(outcome[0],
                    true);
            if (de == null) {
                // 读缓存方法也可能直接回结果形。
                de = extractTokenExp(outcome[0],
                        false);
            }
            if (de != null) {
                pushToken(de[0], parseLong(de[1]),
                        "drive:" + reader.getName(),
                        true);
            }
            // 驱动后内存缓存应已刷新，再抄一次兜底。
            readCacheAndPush(inst, "drive-cache");
            if (de == null) {
                log("TTS-TOKEN req: cache-reader"
                        + " produced no token");
            }
        } catch (Throwable t) {
            log("TTS-TOKEN req failed: " + t);
        }
    }

    // ------------------------------------------------------------------
    // CallDriver 驱动（与旧借道腿同款：createCoroutine-
    // Unintercepted + resumeWith(Unit)，完成走
    // Continuation 代理；outcome[0]=返回值本体，
    // outcome[1]=错误串或 null）
    // ------------------------------------------------------------------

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
                return "TokenCallCompletion";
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

    private Object[] driveSuspend(final Object target,
            final Method method, Object[] args) {
        final Object unit;
        final Object emptyCtx;
        final Class<?> contIface;
        final Class<?> fn2Cls;
        try {
            unit = Class.forName("kotlin.Unit", false, cl)
                    .getField("INSTANCE").get(null);
            emptyCtx = Class.forName(
                    "kotlin.coroutines.EmptyCoroutineContext",
                    false, cl).getField("INSTANCE")
                    .get(null);
            contIface = Class.forName(
                    "kotlin.coroutines.Continuation",
                    false, cl);
            fn2Cls = Class.forName(
                    "kotlin.jvm.functions.Function2",
                    false, cl);
        } catch (Throwable t) {
            return new Object[]{null,
                    "kotlin-types:" + t};
        }
        Class<?> driverCls = loadDriverClass();
        if (driverCls == null) {
            return new Object[]{null,
                    "driver-unavailable"};
        }
        final CountDownLatch done = new CountDownLatch(1);
        final CompletionHandler completion =
                new CompletionHandler(emptyCtx, done);
        final Object machine;
        final Method resumeWithM;
        try {
            Object completionProxy = Proxy.newProxyInstance(
                    cl, new Class<?>[]{contIface},
                    completion);
            Object template = driverCls
                    .getConstructor(contIface)
                    .newInstance(completionProxy);
            driverCls.getField("target").set(template,
                    target);
            driverCls.getField("method").set(template,
                    method);
            driverCls.getField("args").set(template,
                    args);
            Class<?> intrCls = Class.forName(
                    "kotlin.coroutines.intrinsics.IntrinsicsKt",
                    false, cl);
            Method createM = intrCls.getMethod(
                    "createCoroutineUnintercepted",
                    fn2Cls, Object.class, contIface);
            machine = createM.invoke(null, template, unit,
                    completionProxy);
            if (machine == null) {
                return new Object[]{null,
                        "create-returned-null"};
            }
            resumeWithM = machine.getClass()
                    .getMethod("resumeWith", Object.class);
        } catch (Throwable t) {
            return new Object[]{null, "setup:" + chain(t)};
        }
        final Throwable[] driveError = new Throwable[1];
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    resumeWithM.invoke(machine, unit);
                } catch (Throwable e) {
                    Throwable cause = e instanceof
                            java.lang.reflect
                                    .InvocationTargetException
                            ? ((java.lang.reflect
                                    .InvocationTargetException) e)
                                    .getCause()
                            : null;
                    driveError[0] = cause != null ? cause
                            : e;
                    done.countDown();
                }
            }
        }, "aicy-token-drive");
        t.setDaemon(true);
        t.start();
        boolean finished;
        try {
            finished = done.await(DRIVE_TIMEOUT_MS,
                    TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            finished = false;
        }
        if (!finished) {
            return new Object[]{null, "timeout"};
        }
        if (driveError[0] != null) {
            return new Object[]{null,
                    "drive:" + chain(driveError[0])};
        }
        Object outcome = completion.outcome[0];
        if (outcome != null && "kotlin.Result$Failure"
                .equals(outcome.getClass().getName())) {
            try {
                Field ef = outcome.getClass()
                        .getDeclaredField("exception");
                ef.setAccessible(true);
                Object ex = ef.get(outcome);
                return new Object[]{null,
                        "call-failed:" + ex};
            } catch (Throwable t2) {
                return new Object[]{null, "call-failed"};
            }
        }
        return new Object[]{outcome, null};
    }

    private Class<?> loadDriverClass() {
        Class<?> cached = driverClass;
        if (cached != null) {
            return cached;
        }
        synchronized (AicyTts.class) {
            if (driverClass != null) {
                return driverClass;
            }
            byte[] bytes = readDriverBytes();
            if (bytes == null) {
                return null;
            }
            try {
                Class<?> idclCls = Class.forName(
                        "dalvik.system.InMemoryDexClassLoader");
                Constructor<?> ctor = idclCls
                        .getConstructor(
                                java.nio.ByteBuffer.class,
                                ClassLoader.class);
                Object loader = ctor.newInstance(
                        java.nio.ByteBuffer.wrap(bytes), cl);
                Class<?> cls = (Class<?>) idclCls
                        .getMethod("loadClass", String.class)
                        .invoke(loader, DRIVER_CLASS_NAME);
                driverClass = cls;
                log("TTS-TOKEN driver defined in host"
                        + " loader: " + cls.getName());
                return cls;
            } catch (Throwable t) {
                log("TTS-TOKEN driver define failed: "
                        + chain(t));
                return null;
            }
        }
    }

    private byte[] readDriverBytes() {
        try {
            Object pm = app.getPackageManager();
            Object ai = pm.getClass().getMethod(
                    "getApplicationInfo", String.class,
                    int.class).invoke(pm,
                            "com.chenan.flymebobo", 0);
            String apk = (String) ai.getClass()
                    .getField("sourceDir").get(ai);
            byte[] b = readZipEntry(apk, DRIVER_ASSET);
            if (b != null) {
                return b;
            }
            log("TTS-TOKEN driver bytes missing in "
                    + apk);
        } catch (Throwable t) {
            log("TTS-TOKEN driver bytes route failed: "
                    + chain(t));
        }
        try {
            java.security.CodeSource cs = AicyTts.class
                    .getProtectionDomain().getCodeSource();
            java.net.URL loc = cs == null ? null
                    : cs.getLocation();
            if (loc != null && "file".equals(
                    loc.getProtocol())) {
                byte[] b = readZipEntry(loc.getPath(),
                        DRIVER_ASSET);
                if (b != null) {
                    return b;
                }
            }
        } catch (Throwable t) {
            log("TTS-TOKEN driver bytes route2 failed: "
                    + chain(t));
        }
        return null;
    }

    private static byte[] readZipEntry(String zipPath,
            String entry) {
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(zipPath);
            java.util.zip.ZipEntry ze = zf.getEntry(entry);
            if (ze == null) {
                return null;
            }
            java.io.InputStream in = zf.getInputStream(ze);
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String chain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        Throwable c = t;
        int depth = 0;
        while (c != null && depth < 5) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            sb.append(c.getClass().getSimpleName())
                    .append(": ").append(c.getMessage());
            c = c.getCause();
            depth++;
        }
        return sb.toString();
    }
}
