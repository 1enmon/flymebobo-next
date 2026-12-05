package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.HandlerThread;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * v955: dispatch_task_robot——把探针 v0.63–v0.66 真机
 * 验通的机器人工具搬进模块（wei 定：探针毕业，模块
 * 是正式落点；Aicy 是唯一入口，模块内不留派单台，
 * Agent 自己经本工具叫任务机器人）。
 *
 * 三部分（口径与探针验通版一致）：
 *
 * 1. 注册（本类，Aicy 主进程）：守护轮询等工具注册
 *    表（agent.core.tool.Z 的字段 b，LinkedHashMap）
 *    有条目后，把一个实现宿主工具接口 U 的 Proxy 以
 *    "dispatch_task_robot" 插入；注册表被重建/键丢
 *    失会自愈重插。v965：新版 Aicy 里 U 已由接口变
 *    成类，Proxy 路线失效——proxy() 按 U 形态分路：
 *    接口走 Proxy、类走实例路线；创建连败有 30s
 *    退避、不再刷屏。v966 紧急修复：v965 的类路线
 *    用 Unsafe 跳过构造裸造 U 实例，字段全空，宿
 *    主执行时踩空字段 NPE 把 Aicy 弄闪退（真机
 *    BubbleNotify_41：registered 75->76 后说完
 *    「买鸡蛋」即崩、重启再登记再崩）。类路线改走
 *    「克隆供体 + 换芯」：逐字段克隆注册表里一个
 *    宿主自有工具实例（字段齐全），再换名/定义/
 *    handler；辨认不出关键字段或自检不过就宁可
 *    不登记（anchor miss 自报），绝不再塞空实例。
 *    注册表定位走本类的瘦身定位器：
 *    AgentSwap 的 Z 构造钩捕获实例（route 4）+
 *    kickSelfLocate 的反射 routes 1–3 兜底，填充进
 *    度由轮询自己看 size（不再钩 LinkedHashMap.put）。
 *
 * 2. 执行：Agent 调用时 InvocationHandler 读
 *    {instruction, app?}，把应用名解析成已装包名，
 *    发模块自家派发广播（ACTION_ROBOT_DISPATCH，
 *    定向 com.flyme.sceneengine）给瘦身派发线
 *    （RobotDispatch），等最多 8 秒 ACK（只等受理、
 *    不等完成），结果以反射构造的宿主 c0{a,b,k}
 *    回给 Agent 循环。
 *
 * 3. 门控：agentSwap 开 && aicyRobotTool 开（配置
 *    经 AICY_SWAPCFG 推送 + 镜像兜底，AgentSwap-
 *    Config 是唯一事实源——与探针 v0.66 的教训对
 *    齐：哪份供血在跑，门就跟哪份，本类只认模块
 *    自家这份）。门关 -> 摘除注册、SwapCore 的双
 *    广告与 MCP 屏蔽一并跳过，Aicy 恢复原装。
 *
 * 广告与屏蔽本体在 SwapCore（序列化出口的 tools
 * 数组注入 + MCP 屏蔽）与本类的 advertiseViaPrompt
 * （fork/flip 点的系统提示词广告）；说明文本
 * DESCRIPTION 一处定义、三处共用（注入定义 /
 * 注册对象 getDescription / U.i() 定义对象）。
 *
 * 日志前缀 ROBOT-TOOL，走 SwapLog（广播回 NS 落
 * FileLog + module.log）。全程 fail-open：任何失
 * 败只打一行日志并降级，绝不许崩 Agent。
 *
 * v992 形状审计补记（Aicy 13.0.87，dexdump +
 * jadx 实锤，与 v963 基线对照）：注册表类 Z ->
 * X（同包同形状：字段 a 日志 / b LinkedHashMap
 * 注册表图 / c LinkedHashSet，无参构造，a()/b()/
 * e() 等方法签名逐项同形），工具接口 U -> T
 * （同形状；U 被洗成数据记录类），Z 本人降为序
 * 列化持有类。旧版断点：kickSelfLocate 在 Z 无
 * 字段 b 时直接 FAILED 返回，把 readB 的实例
 * Map 形状扫描与结构候选捕获全堵死——本版改
 * 判：字段名只作提示，b 消失只跳过 route 1，其
 * 余形状路线（实例 Map 验收 / 候选类静态扫描 /
 * 候选构造捕获）照常接棒；installStructural-
 * Capture 的幂等旗不再在 module/cl 未就位时被
 * 烧掉，AgentSwap route 4 落空时可显式武装。
 *
 * v993 补记（13.0.87 真机复盘，BubbleNotify_90）：
 * v992 其余锚点全通（借道 d7.j 形状腿、识图双
 * 腿、AicyTts、请求层注入 6->7、注册表形状定位
 * tool.X + a0 构造捕获 entries=3），唯一断点在
 * 登记最后一环，三处叠加：(1) 本名 tool.U 在
 * 13.0.87 是 ToolArguments 参数记录类（字段
 * Map+String、(String,Map) 构造、方法面只剩取
 * Map 的 a()），靠 a() 混过 hasToolMethods 被当
 * 成工具类——findDonor 永远等不到它的实例，克
 * 隆腿永卡等待（日志 5 次 anchor miss）；(2) 注
 * 册表值形状解析只认 tool 包前缀接口，T 的实现
 * 类在 domain 包、其包外父接口不带 tool 前缀，
 * 接口兜底同样落空；(3) 没有第二腿与总超时。
 * 本版改判：参数记录形（isArgumentsRecordShape）
 * 拒绝本名 + 接口方法面形状（isToolInterface-
 * Shape，包名无关）兜底解析真工具接口；克隆腿
 * 保留优先，没供体时直造直插第二腿（create-
 * DirectToolInstance：按形状造实现类实例 + 身
 * 份钩绑定 + 全字段回读自检，绑定不上如实降
 * 级）；insertInto 的 registered 改回读验证后
 * 才打（键在 + 同一实例 + size 恰 +1）；等待态
 * 加 10 分钟总超时（FAILED 汇总 + 轮询降到
 * 60s 心跳，新证据 signalRegistrationRetry 复
 * 位重开窗）。
 *
 * v1013 补记（2.5.8 首条，BubbleNotify_11 真机
 * 实锤）：登记/派发/ACK 全通、机器人真干活，但
 * Aicy 恒念假失败话术。断点在回话腿：c0 本名
 * 在 13.0.87 已被 ToolSelectionFunnel 顶名（首
 * 字段 int、无 boolean 字段），resolveC0Class
 * 照名直取从不过形状验收 -> 三路构造（14 参尾
 * mask / 15 参前 mask / Unsafe）对着冒名类全
 * 灭 -> 回 null -> Aicy 按调用失败处理（先重
 * 复调用一次、任务派两遍，再念失败稿）。本版
 * 改判：结果类一切来源先过位置形状验收（首字
 * 段 boolean + 次字段 String），真类靠 tool
 * 包 dex 形状扫描定（13.0.87 实锤为 a0：{a 布
 * 尔, b 正文, c 元数据 Map, ...} 14 属性）；
 * 构造路线改 克隆真结果（捕获钩偷原生工具的
 * 真结果换芯）-> 前导 mask 序列化构造 -> 尾随
 * mask 默认值构造（参数数/mask 按签名现算，
 * 不再写死 14/15 参）-> 主构造智能默认 -> Unsafe
 * 直写；形状类在手时验收不过也交裸实例，绝不
 * 再回 null。另加 3 秒同指令成功保险丝防重复
 * 派发复发（次生灾害，非根因）。
 *
 * v1018 补记（回话腿第二轮，13.0.87 反编译 +
 * classes2.dex 定点验尸）：v1013 真机（v1015
 * 段 23:04）形状扫描命中 a0、假失败稿已去，但
 * 三条正经构造路仍全灭、只剩 Unsafe 裸实例，
 * 模型没读到正文、19 秒后换个说法把工具又调
 * 了一遍。消费方实锤（loop 包 AgentLoop 类 P）：
 * 正文走 a0.c()/字段 b 直读、成功旗走字段 a，
 * 其余经 k()/h() 等 getter 进 loop 的 Tool-
 * Result 事件——该事件构造器对 structuredData
 * （a0.e）/pixelUiActions（a0.n）/metadata/
 * presentation/artifacts 做非空检查，且其
 * hashCode 与 a0 自带序列化器都会解引用 e/n
 * 的内层 Map。a0 的 e/n 是 kotlinx JsonObject
 * （Xh.w），Kotlin 默认值是 L6.b 的空 Json-
 * Object 单例——不在 Xh.w 自身字段里，v1013
 * 的 singletonOf 找不到 -> Unsafe 实例 e/n
 * 恒 null -> 转换处非空检查炸掉、结果被循环
 * 按坏结果处理，模型只好重试。本版改判：
 * (1) 模板加第二来源：钩 a0 自身全部构造器，
 * 宿主在哪造出良构真结果就抄一份（良构门滤
 * 掉咱们自己的裸实例）；(2) 构造路逐条补死
 * 因日志（异常链/回读不符项），SER/DEF 各加
 * 「全提供」变体（智能默认填满），mask 按签
 * 名现算不变；(3) 智能默认与 Unsafe 填充学
 * 会造 JsonObject 形空对象（(Map) 单参构造）
 * 与无参构造对象——e/n 不再为 null；PRI 主
 * 构造因此也第一次真能过非空检查。nullable
 * 的 String 字段（f/g/h/j/l）保持 null：宿主
 * 自己的兜底实例（Q.h「流式输出未产生结果」）
 * 亦然，且 P.s（pixelUiJson 拼装）按 g 是否
 * 为 null 分支，填 "" 反而会把它带进造卡路。
 */
public final class RobotTool {

    static final String TOOL_NAME = "dispatch_task_robot";

    // 分诊是 Aicy 自己的判断——说明划清边界：进第
    // 三方应用界面动手操作（点按/滑动/打字走流程）
    // 才用机器人；手机本身的事（开关/亮度/音量/闹
    // 钟/日历/电话/短信/时间天气/打开应用本身）用
    // 它自己的工具（探针 v0.64 定稿）。
    static final String DESCRIPTION =
            "需要进入某个第三方应用的界面里动手操作时调用本工具，"
            + "把任务交给任务机器人执行：在应用里点按、滑动、"
            + "打字走完一整个流程，例如搜商品、下单、给某人"
            + "发消息、订票、订餐。手机本身的事不要用本工具"
            + "——开关手电筒/蓝牙、调亮度/音量、设闹钟、"
            + "写日历、打电话、发短信、查时间天气、打开某个"
            + "应用本身，那些用你自己的工具直接做。";

    /** 派发广播（Aicy 进程 -> sceneengine 的瘦身
     *  派发线 RobotDispatch）。 */
    static final String ACTION_ROBOT_DISPATCH =
            "com.chenan.flymebobo.ROBOT_DISPATCH";

    /** ACK 广播（sceneengine -> Aicy 进程），与
     *  RobotDispatch.ACTION_ROBOT_ACK 同值。 */
    static final String ACTION_ROBOT_ACK =
            "com.chenan.flymebobo.ROBOT_DISPATCH_ACK";

    private static final String U_CLASS_NAME =
            "com.flyme.agentos.agent.core.tool.U";
    private static final String C0_CLASS_NAME =
            "com.flyme.agentos.agent.core.tool.c0";
    private static final String Z_CLASS_NAME =
            "com.flyme.agentos.agent.core.tool.Z";

    private static final long ACK_TIMEOUT_MS = 8_000L;
    private static final long POLL_MS = 2_500L;

    private static volatile boolean started;
    private static volatile ClassLoader hostCl;
    private static volatile XposedModule moduleRef;
    private static volatile Context appCtx;

    private static volatile Object toolProxy;
    private static volatile Object registeredInto;
    private static int pollCount;

    // v965: U 形态自报（只报一次）+ 工具实例创建
    // 失败的退避记账（连败 4 次起降频 30s、只报
    // 一次汇总，不再每 2.5s 刷屏）。
    private static volatile boolean uFormLogged;
    // v966: 供体字段 dump 只报一次 + Unsafe 单例。
    private static volatile boolean donorDumped;
    private static volatile Object unsafeCached;
    private static volatile Object lastZInstance;
    private static int createFailCount;
    private static long createRetryNotBefore;
    // v995: 只读包装注册表的插入退避——解包也失败
    // 时如实 FAILED 一次后 60s 内 poll 直接跳过
    // insertInto，不再每 2.5s 重试刷屏（v994 真机
    // 实锤）。新证据到达（signalRegistrationRetry）
    // 复位。
    private static volatile long insertFailNotBefore;
    private static volatile boolean insertFailLogged;
    private static final long INSERT_FAIL_BACKOFF_MS =
            60_000L;
    private static final String UNWRAP_PROBE_KEY =
            "__flymebobo_unwrap_probe__";
    // v967: 创建结果三态里的「等待态」标记——注
    // 册表未定位 / 供体未出现 / U 待形状解析都属
    // 等待，不是失败：不记 createFailCount、不触
    // 发 30s 退避（v966 的教训：轮询早期没供体就
    // 把尝试耗尽退避了，注册表随后定位成功也没
    // 人补登）。由 createClassToolInstance /
    // proxy() 在每次尝试时写、proxy() 读。
    private static volatile boolean lastCreatePending;
    // v967: 等待态自报节流（状态变化才再报）+
    // 事件驱动补登唤醒旗。
    private static volatile boolean uMissLogged;
    private static volatile boolean donorWaitLogged;
    private static volatile boolean uNameRejectedLogged;
    private static volatile boolean uArgsNameLogged;
    // v993: 注册等待总超时（自启动起算，见
    // regWaitStartMs）+ 直造直插腿的尝试记账。
    private static volatile long regWaitStartMs;
    private static volatile boolean regTimeoutLogged;
    private static volatile boolean directFailedLogged;
    private static volatile boolean retryNow;
    private static volatile Object surveyForRegistry;
    private static final ToolHandler SHARED_HANDLER =
            new ToolHandler();
    private static final Set<String>
            identityHookedClasses =
            Collections.synchronizedSet(
                    new HashSet<String>());

    private static final AtomicLong taskSeq =
            new AtomicLong();

    private static final ConcurrentHashMap<String,
            AckSlot> pendingAcks =
            new ConcurrentHashMap<>();
    private static volatile boolean ackReceiverReady;

    private static volatile Constructor<?> c0Ctor;
    private static volatile int c0Mask;
    private static volatile int c0Style; // 1=DEF trailing mask, 2=SER leading mask, 3=PRI primary, 4=DEF+marker
    private static volatile Class<?> c0Cls;

    // v1013: 结果类形状解析与克隆模板。c0 本名在
    // 13.0.87 被 ToolSelectionFunnel 顶名（首字段
    // int、无 boolean 字段），旧代码照名直取 ->
    // 三路构造全灭、回 null、Aicy 恒报假失败。改
    // 判：一切来源先过 isResultClassShape（首字段
    // boolean + 次字段 String 的位置形状），本名
    // 只作提示；真类靠 tool 包 dex 形状扫描定。
    private static volatile List<Class<?>>
            resultCandidatesCache;
    private static volatile boolean
            c0ImpostorLogged;
    /** 原生工具真结果对象模板（捕获钩偷到的第
     *  一个），克隆路线换芯用。 */
    private static volatile Object resultTemplate;
    private static volatile boolean
            resultCaptureInstalled;
    // v1018: 模板第二来源——结果类自身构造器捕
    // 获到的良构实例（宿主自产，含错误结果）。
    private static volatile Object
            resultCtorTemplate;
    private static final Set<String>
            resultCtorHookedClasses =
            Collections.synchronizedSet(
                    new HashSet<String>());
    // v1013 次生灾害保险丝：同 pkg+instruction
    // 在 3 秒内重复调用且上次已派发成功 -> 不再
    // 二次派发，回同一份成功结果（根因是回话腿
    // 回 null，已在 buildC0 修；本丝只防复发）。
    private static volatile String fuseKey;
    private static volatile long fuseAt;
    private static volatile String fuseText;

    private static volatile Object definitionCache;

    private static volatile Map<String, String>
            labelToPkg;

    private RobotTool() {
    }

    // --------------------------------------------------
    // 启动（AgentSwap.install，Aicy 主进程）
    // --------------------------------------------------

    static void ensureStarted(ClassLoader cl,
            XposedModule module, Context ctx) {
        if (ctx == null) {
            return;
        }
        hostCl = cl;
        moduleRef = module;
        Context app = ctx;
        try {
            Context ac = ctx.getApplicationContext();
            if (ac != null) {
                app = ac;
            }
        } catch (Throwable ignored) {
        }
        appCtx = app;
        if (started) {
            return;
        }
        started = true;
        ensureAckReceiver();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                pollLoop();
            }
        }, "robottool-register");
        t.setDaemon(true);
        t.start();
        SwapLog.i("ROBOT-TOOL start: registration"
                + " poller running (tool=" + TOOL_NAME
                + ")");
    }

    // --------------------------------------------------
    // 门控：AgentSwapConfig 是唯一事实源——供血总
    // 开关 && 「Aicy 任务机器人」开关，两者皆开才
    // 放行（注册/双广告/MCP 屏蔽共用）。判定缓存
    // 2 秒；（src, 两开关, mode）元组变化时打一行
    // cfg 见证行。
    // --------------------------------------------------

    static final class Gate {
        final boolean enabled;
        final String mode; // "free" | "key"
        final String src;  // config via: push|mirror|none

        Gate(boolean enabled, String mode, String src) {
            this.enabled = enabled;
            this.mode = mode;
            this.src = src;
        }
    }

    private static final long GATE_TTL_MS = 2_000L;
    private static volatile Gate gateCache;
    private static volatile long gateCacheAtMs;
    private static volatile String gateReportedKey;

    static Gate agentSwapGate() {
        long now = System.currentTimeMillis();
        Gate g = gateCache;
        if (g != null
                && now - gateCacheAtMs < GATE_TTL_MS) {
            return g;
        }
        synchronized (RobotTool.class) {
            g = gateCache;
            if (g != null && System.currentTimeMillis()
                    - gateCacheAtMs < GATE_TTL_MS) {
                return g;
            }
            AgentSwapConfig.Config cfg =
                    AgentSwapConfig.load();
            boolean on = cfg != null && cfg.enabled
                    && cfg.robotTool;
            Gate fresh = new Gate(on,
                    cfg != null && !cfg.freeMode()
                            ? "key" : "free",
                    cfg != null ? cfg.via : "none");
            String key = fresh.src + "|"
                    + (cfg != null && cfg.enabled)
                    + "|" + (cfg != null && cfg.robotTool)
                    + "|" + fresh.mode;
            if (!key.equals(gateReportedKey)) {
                gateReportedKey = key;
                SwapLog.i("ROBOT-TOOL cfg src="
                        + fresh.src + " agentSwap="
                        + (cfg != null && cfg.enabled
                                ? "on" : "off")
                        + " robotTool="
                        + (cfg != null && cfg.robotTool
                                ? "on" : "off")
                        + " mode=" + fresh.mode);
            }
            gateCache = fresh;
            gateCacheAtMs = System.currentTimeMillis();
            return fresh;
        }
    }

    private static boolean gateOn() {
        return agentSwapGate().enabled;
    }

    // --------------------------------------------------
    // 注册表瘦身定位（自探针 ToolDirect 的 routes
    // 1–4 精简移植）：Z 构造钩（AgentSwap 装）捕获
    // 实例 -> noteZInstance 读其 b 并设为监视目标；
    // kickSelfLocate 是纯反射兜底（静态 b / Kotlin
    // object / 静态持有者与工厂）。监视目标 b 就是
    // 注册表本体（宿主原地填充），轮询看 size 即可，
    // 不需要探针的 LinkedHashMap.put 填充监视。
    // --------------------------------------------------

    private static volatile Object watchedZ;
    private static volatile Object watchedB;
    private static volatile Map<?, ?> selfRegistry;
    private static boolean zStaticTableDumped;

    /** 当前最可信的注册表：监视中的 b（Z 实例出
     *  生时读到的那张图，宿主原地填充）优先，其次
     *  已定位的目录图。 */
    static Object populationTarget() {
        Object b = watchedB;
        Map<?, ?> sr = selfRegistry;
        if (b instanceof Map && sr != null) {
            // v967: 两张图都在手时取当前条目多的
            // 那张——监视目标会被后构造的候选小图
            // 顶掉（v966 真机：a0 的图刚挂上就被
            // W 的 size=1 小图换走），真注册表在
            // 原地图里继续长，盯错图就永远插不进。
            return ((Map<?, ?>) b).size() >= sr.size()
                    ? b : sr;
        }
        if (b instanceof Map) {
            return b;
        }
        return sr;
    }

    static Map<?, ?> selfRegistry() {
        Map<?, ?> reg = selfRegistry;
        if (reg != null) {
            return reg;
        }
        Object b = watchedB;
        if (b instanceof Map) {
            return asRegistryMap(b);
        }
        return null;
    }

    /** AgentSwap 的 Z 构造钩入口：每个新建 Z 实例
     *  都过一遍——读其 b 设为监视目标；b 已成目录
     *  形则顺手定为 selfRegistry。 */
    static void noteZInstance(Object inst) {
        if (inst == null) {
            return;
        }
        // v965: 留下最近一个 Z 实例，poll 里重试读
        // b——新版 Aicy 的 Z 可能构造完才懒填 b，
        // 捕获瞬间读不到不等于永远读不到（readB 本
        // 身已有 Map 字段形状扫描兜底）。
        lastZInstance = inst;
        Object b = readB(inst);
        if (b instanceof Map) {
            adoptZ(inst, b,
                    "Z constructor capture");
        } else if (b == null) {
            SwapLog.i("ROBOT-TOOL registry: Z instance"
                    + " captured but field b unreadable");
        }
    }

    private static void adoptZ(Object inst, Object b,
            String via) {
        watchedZ = inst;
        if (b != watchedB) {
            watchedB = b;
            SwapLog.i("ROBOT-TOOL registry: watch"
                    + " armed on Z.b instance (size="
                    + ((Map<?, ?>) b).size() + ")");
            signalRegistrationRetry();
        }
        Map<?, ?> reg = asRegistryMap(b);
        if (reg != null && selfRegistry == null) {
            setSelfRegistry(reg, via);
        }
    }

    /** v965: poll 里的 Z.b 静默重试（捕获瞬间 b 还
     *  没填好时，隔轮再读；成功才出声）。 */
    private static void retryZInstance() {
        Object inst = lastZInstance;
        if (inst == null || selfRegistry != null) {
            return;
        }
        Object b = readB(inst);
        if (b instanceof Map) {
            adoptZ(inst, b,
                    "Z constructor capture"
                            + " (poll retry)");
        }
    }

    // --------------------------------------------------
    // v963 结构定位（注册表类改名/挪包兜底）：dex 扫
    // com.flyme.agentos.agent.core.tool 包（可读包名）
    // 里声明了 Map 字段的类 = 注册表候选；钩其构造，
    // 实例按 Map 字段形状验收（noteRegistryCandidate）。
    // Z 本名仍可加载时 AgentSwap 的 Z 构造钩是主路，
    // 本路只补 Z 本人以外的候选与 Z 加载失败的情形。
    // --------------------------------------------------

    private static final String TOOL_PKG =
            "com.flyme.agentos.agent.core.tool";
    private static volatile List<Class<?>> candidateCache;
    private static volatile boolean structuralCaptureDone;
    private static volatile boolean lazyNoteLogged;
    private static volatile boolean bGoneLogged;

    /** v992: 供 AgentSwap 在 route 4（Z 构造钩）
     *  落空时显式武装结构候选捕获；与
     *  kickSelfLocate 内的武装共用同一幂等旗。 */
    static void armStructuralCapture() {
        installStructuralCapture();
    }

    private static List<String> enumerateClassNames(
            ClassLoader cl) throws Exception {
        List<String> out = new ArrayList<>();
        Class<?> bdl = Class.forName(
                "dalvik.system.BaseDexClassLoader",
                false, cl);
        Field pathListF = bdl.getDeclaredField(
                "pathList");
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
            Field dfF = el.getClass().getDeclaredField(
                    "dexFile");
            dfF.setAccessible(true);
            Object df = dfF.get(el);
            if (df == null) {
                continue;
            }
            Method entriesM = df.getClass().getMethod(
                    "entries");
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

    private static boolean declaresBoolString(
            Class<?> c) {
        boolean b = false;
        boolean s = false;
        for (Class<?> k = c; k != null
                && k != Object.class;
                k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (f.getType() == boolean.class) {
                    b = true;
                }
                if (f.getType() == String.class) {
                    s = true;
                }
            }
        }
        return b && s;
    }

    private static boolean hasDefinitionCtorShape(
            Class<?> rt) {
        if (rt == null || rt.isPrimitive()
                || Map.class.isAssignableFrom(rt)
                || java.util.Collection.class
                        .isAssignableFrom(rt)) {
            return false;
        }
        for (Constructor<?> c
                : rt.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 10
                    && pt[1] == String.class
                    && pt[2] == String.class) {
                return true;
            }
        }
        return false;
    }

    private static boolean declaresMapField(Class<?> c) {
        for (Class<?> k = c; k != null
                && k != Object.class;
                k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Map.class.isAssignableFrom(
                        f.getType())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Class<?>> registryCandidates(
            ClassLoader cl) {
        List<Class<?>> cached = candidateCache;
        if (cached != null) {
            return cached;
        }
        List<Class<?>> out = new ArrayList<>();
        try {
            for (String name : enumerateClassNames(cl)) {
                if (!name.startsWith(TOOL_PKG + ".")
                        || name.indexOf('.', TOOL_PKG
                                .length() + 1) >= 0
                        || name.contains("$")) {
                    continue;
                }
                try {
                    Class<?> c = Class.forName(name,
                            false, cl);
                    if (!c.isInterface()
                            && !Modifier.isAbstract(
                                    c.getModifiers())
                            && !C0_CLASS_NAME.equals(name)
                            && declaresMapField(c)) {
                        out.add(c);
                    }
                } catch (Throwable ignored) {
                }
                if (out.size() >= 16) {
                    break;
                }
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL registry: candidate"
                    + " dex scan failed: " + chain(t));
        }
        candidateCache = out;
        SwapLog.i("ROBOT-TOOL registry: structural"
                + " candidates=" + out.size() + " in "
                + TOOL_PKG);
        return out;
    }

    /** 候选类构造捕获的入口：扫实例全部 Map 字段，
     *  注册表形验收（与 noteZInstance 同门槛）。 */
    static void noteRegistryCandidate(Object inst) {
        if (inst == null) {
            return;
        }
        Object single = null;
        int maps = 0;
        for (Field f : instanceFields(
                inst.getClass())) {
            try {
                f.setAccessible(true);
                Object v = f.get(inst);
                if (!(v instanceof Map)) {
                    continue;
                }
                maps++;
                single = v;
                Map<?, ?> reg = asRegistryMap(v);
                if (reg != null) {
                    watchedZ = inst;
                    if (v != watchedB) {
                        watchedB = v;
                    }
                    if (selfRegistry == null) {
                        setSelfRegistry(reg,
                                "candidate ctor capture"
                                        + " (shape) on "
                                        + inst.getClass()
                                                .getName());
                    }
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        if (maps == 1 && single instanceof Map
                && single instanceof
                        java.util.LinkedHashMap
                && single != watchedB) {
            // v967: 防监视目标抖动——已盯着一张图
            // 时，不许被后构造的更小的候选图顶掉
            // （真注册表在原图里原地长条目，顶掉
            // 就再也看不见它长满）。
            if (watchedB instanceof Map
                    && ((Map<?, ?>) single).size()
                            < ((Map<?, ?>) watchedB)
                                    .size()) {
                return;
            }
            watchedZ = inst;
            watchedB = single;
            SwapLog.i("ROBOT-TOOL registry: watch armed"
                    + " on candidate Map field (size="
                    + ((Map<?, ?>) single).size()
                    + ") via shape on "
                    + inst.getClass().getName());
            signalRegistrationRetry();
        }
    }

    private static void installStructuralCapture() {
        if (structuralCaptureDone) {
            return;
        }
        final XposedModule module = moduleRef;
        final ClassLoader cl = hostCl;
        if (module == null || cl == null) {
            // v992: module/cl 未就位时不烧幂等旗
            // ——早到的调用（如 AgentSwap route 4
            // 落空时的显式武装）不能把这条腿永久
            // 关掉，等就位后自然补装。
            return;
        }
        structuralCaptureDone = true;
        int hooked = 0;
        for (final Class<?> cand
                : registryCandidates(cl)) {
            if (Z_CLASS_NAME.equals(cand.getName())) {
                continue;
            }
            for (Constructor<?> ctor
                    : cand.getDeclaredConstructors()) {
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
                                        noteRegistryCandidate(
                                                chain
                                                        .getThisObject());
                                    } catch (Throwable ignored) {
                                    }
                                    return r;
                                }
                            });
                    hooked++;
                } catch (Throwable ignored) {
                }
            }
        }
        SwapLog.i("ROBOT-TOOL registry: structural"
                + " ctor capture installed (" + hooked
                + " ctors)");
    }

    private static Object readB(Object inst) {
        if (inst == null) {
            return null;
        }
        Field b = findField(inst.getClass(), "b");
        if (b != null) {
            try {
                b.setAccessible(true);
                Object v = b.get(inst);
                if (v instanceof Map) {
                    return v;
                }
            } catch (Throwable ignored) {
            }
        }
        // v963 结构兜底：字段名 b 漂移时，按形状扫实
        // 例的 Map 字段——注册表形（asRegistryMap）
        // 优先，其次最大的 Map。b 还在且是 Map 时
        // 上面已返回，行为与旧版一致。
        Object shaped = null;
        Object largest = null;
        for (Field f : instanceFields(inst.getClass())) {
            try {
                f.setAccessible(true);
                Object v = f.get(inst);
                if (!(v instanceof Map)) {
                    continue;
                }
                if (asRegistryMap(v) != null) {
                    shaped = v;
                    break;
                }
                if (largest == null
                        || ((Map<?, ?>) v).size()
                                > ((Map<?, ?>) largest)
                                        .size()) {
                    largest = v;
                }
            } catch (Throwable ignored) {
            }
        }
        Object out = shaped != null ? shaped : largest;
        if (out != null) {
            SwapLog.i("ROBOT-TOOL registry: readB via"
                    + " Map-field scan (field name b"
                    + " unavailable/not a Map) on "
                    + inst.getClass().getName());
        }
        return out;
    }

    private static Map<?, ?> asRegistryMap(Object v) {
        if (!(v instanceof Map)) {
            return null;
        }
        Map<?, ?> map = (Map<?, ?>) v;
        if (map.size() < 3) {
            return null;
        }
        int shaped = 0;
        for (Object k : map.keySet()) {
            if (k instanceof String
                    && isToolNameShape((String) k)) {
                shaped++;
            }
        }
        if (shaped < 3 || shaped * 2 < map.size()) {
            return null;
        }
        return map;
    }

    private static boolean setSelfRegistry(
            Map<?, ?> map, String via) {
        selfRegistry = map;
        SwapLog.i("ROBOT-TOOL registry: located via "
                + via + " entries=" + map.size());
        // v967: 注册表落位 = 登记前提刚齐，立刻补
        // 一次尝试（清退避 + 唤醒轮询），不等 30s
        // 退避自然过期。
        signalRegistrationRetry();
        return true;
    }

    static boolean isToolNameShape(String s) {
        if (s == null || s.length() < 2
                || s.length() > 48) {
            return false;
        }
        char c0 = s.charAt(0);
        if (c0 < 'a' || c0 > 'z') {
            return false;
        }
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(c >= 'a' && c <= 'z'
                    || c >= '0' && c <= '9'
                    || c == '_' || c == '-'
                    || c == '.')) {
                return false;
            }
        }
        return true;
    }

    /** 纯反射定位（routes 1–3）：静态 b / Kotlin
     *  object 静态字段 / 静态持有者与无参工厂。读
     *  Z 的静态字段可能触发其 <clinit>（构建约 75
     *  个工具对象），只许在工作线程上调（AgentSwap
     *  装机时起线程）。定位成功返回 true。 */
    static boolean kickSelfLocate(ClassLoader cl,
            String why) {
        if (selfRegistry != null) {
            return true;
        }
        Class<?> z;
        try {
            z = Class.forName(Z_CLASS_NAME, false, cl);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL registry: FAILED"
                    + " self-locate (" + why + "): class "
                    + Z_CLASS_NAME + " not loadable: "
                    + chain(t));
            // v963 结构兜底：Z 本名没了 -> 在候选类
            // 上跑同口径静态路线（静态 Map 字段验收
            // / 自类型静态字段 -> 实例 Map 扫描），
            // 并补装候选构造捕获。
            for (Class<?> cand : registryCandidates(
                    cl)) {
                if (locateStaticsOn(cand)) {
                    return true;
                }
            }
            installStructuralCapture();
            return false;
        }
        Field b = findField(z, "b");
        // v992: Z 的字段 b 消失 != 定位失败。13.0.87
        // 起 Z 被洗成序列化持有类、注册表搬到同包
        // 另一类（真机 + 反编译实锤：同包 X 类同形
        // 状同字段名）——旧版在这里直接 FAILED 返回，
        // 把后面的结构路线全堵死。本版改判：b 没了
        // 只跳过 route 1（静态 b 本人），routes 2-3
        // 的实例 Map 形状扫描（readB 按形状认图，
        // 不认字段名）照常跑，末尾再补候选类静态
        // 扫描 + 结构捕获武装。
        boolean bGone = b == null;
        if (bGone && !bGoneLogged) {
            bGoneLogged = true;
            SwapLog.i("ROBOT-TOOL registry: self-locate"
                    + " (" + why + "): Z has no field b"
                    + " (host renamed/reshaped the"
                    + " registry) — shape routes take"
                    + " over, not a failure");
        }
        // Route 1: b 本身是静态字段。
        if (!bGone && Modifier.isStatic(b.getModifiers())) {
            try {
                b.setAccessible(true);
                Object rawB = b.get(null);
                if (rawB instanceof Map) {
                    watchedB = rawB;
                }
                Map<?, ?> map = asRegistryMap(rawB);
                if (map != null) {
                    return setSelfRegistry(map,
                            "route 1: static field Z.b");
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL registry: route 1"
                        + " (static Z.b) failed: "
                        + chain(t));
            }
        }
        // Route 2: Kotlin object——Z 自身类型的静态
        // 字段（INSTANCE 等）-> 读其 b。
        for (Field f : z.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())
                    || f.getType() != z) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object inst = f.get(null);
                if (inst != null
                        && takeBFromInstance(inst,
                                "route 2: Kotlin object "
                                        + f.getName()
                                        + " -> b")) {
                    return true;
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL registry: route 2"
                        + " (" + f.getName() + ") failed: "
                        + chain(t));
            }
        }
        // Route 3: 静态持有者 / 无参静态工厂。
        for (Field f : z.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            Object v;
            try {
                f.setAccessible(true);
                v = f.get(null);
            } catch (Throwable t) {
                continue;
            }
            if (v == null) {
                continue;
            }
            if (z.isInstance(v)
                    && takeBFromInstance(v,
                            "route 3: static holder "
                                    + f.getName()
                                    + " -> b")) {
                return true;
            }
            if (!v.getClass().getName()
                    .startsWith("java.")
                    && !(v instanceof Map)
                    && !(v instanceof
                            java.util.Collection)) {
                for (Field hf : instanceFields(
                        v.getClass())) {
                    if (hf.getType() != z
                            && !z.isAssignableFrom(
                                    hf.getType())) {
                        continue;
                    }
                    try {
                        hf.setAccessible(true);
                        Object inst = hf.get(v);
                        if (inst != null
                                && takeBFromInstance(inst,
                                        "route 3: static"
                                                + " holder "
                                                + f.getName()
                                                + "."
                                                + hf.getName()
                                                + " -> b")) {
                            return true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        for (Method m : z.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())
                    || m.getParameterTypes().length != 0
                    || !z.isAssignableFrom(
                            m.getReturnType())) {
                continue;
            }
            try {
                m.setAccessible(true);
                Object inst = m.invoke(null);
                if (inst != null
                        && takeBFromInstance(inst,
                                "route 3: static factory "
                                        + m.getName()
                                        + "() -> b")) {
                    return true;
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL registry: route 3"
                        + " factory " + m.getName()
                        + "() failed: " + chain(t));
            }
        }
        SwapLog.i("ROBOT-TOOL registry: self-locate"
                + " routes 1-3 missed (" + why
                + ") — Z constructor capture is armed;"
                + " waiting for the host to create a Z"
                + " instance");
        // v992: 注册表搬家时真身是同包候选类——在
        // 候选类上补跑一轮静态结构路线（静态 Map
        // 形状验收 / 自类型静态字段），命中即收工；
        // 静态够不着的靠下面的构造捕获等实例。
        for (Class<?> cand : registryCandidates(cl)) {
            if (locateStaticsOn(cand)) {
                return true;
            }
        }
        // v963: routes 1-3 全靠静态可达性，真机全
        // 版本实证 Z 无静态字段、三路恒 miss；补装
        // 结构候选构造捕获（防 Z 改名），并一次性
        // 说明懒建情形，避免把「宿主还没建注册表」
        // 误读成「定位坏了」。
        installStructuralCapture();
        if (!lazyNoteLogged) {
            lazyNoteLogged = true;
            SwapLog.i("ROBOT-TOOL registry: note —"
                    + " routes 1-3 need statics; the"
                    + " registry is instance-only, so"
                    + " registration completes when"
                    + " the host constructs it (ctor"
                    + " capture: Z name + structural"
                    + " candidates)");
        }
        dumpZStaticTable(z);
        return false;
    }

    /** v963: 在任意候选类上跑静态结构路线：静态
     *  Map 字段过 asRegistryMap 验收，或自类型静态
     *  字段（Kotlin object）-> takeBFromInstance。 */
    private static boolean locateStaticsOn(Class<?> cand) {
        for (Field f : cand.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object v = f.get(null);
                if (v == null) {
                    continue;
                }
                Map<?, ?> reg = asRegistryMap(v);
                if (reg != null) {
                    return setSelfRegistry(reg,
                            "structural statics on "
                                    + cand.getName()
                                    + " field "
                                    + f.getName());
                }
                if (f.getType() == cand
                        && takeBFromInstance(v,
                                "structural statics:"
                                        + " object "
                                        + cand.getName()
                                        + "."
                                        + f.getName())) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static boolean takeBFromInstance(
            Object inst, String via) {
        if (inst == null) {
            return false;
        }
        watchedZ = inst;
        Object b = readB(inst);
        if (b instanceof Map && b != watchedB) {
            watchedB = b;
        }
        Map<?, ?> map = asRegistryMap(b);
        if (map != null) {
            return setSelfRegistry(map, via);
        }
        return false;
    }

    private static void dumpZStaticTable(Class<?> z) {
        synchronized (RobotTool.class) {
            if (zStaticTableDumped) {
                return;
            }
            zStaticTableDumped = true;
        }
        SwapLog.i("ROBOT-TOOL registry: Z static field"
                + " table (archive — Z=" + z.getName()
                + ")");
        for (Field f : z.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            String val;
            try {
                f.setAccessible(true);
                Object v = f.get(null);
                val = v instanceof Map
                        ? "Map(size="
                                + ((Map<?, ?>) v).size()
                                + ")"
                        : String.valueOf(v);
            } catch (Throwable t) {
                val = "<read failed: " + chain(t) + ">";
            }
            SwapLog.i("ROBOT-TOOL registry: Z static "
                    + f.getName() + ": "
                    + f.getType().getName() + " = " + val);
        }
    }

    private static List<Field> instanceFields(
            Class<?> cls) {
        List<Field> out = new ArrayList<>();
        for (Class<?> c = cls; c != null
                && c != Object.class;
                c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(
                        f.getModifiers())) {
                    out.add(f);
                }
            }
        }
        return out;
    }

    private static Field findField(Class<?> cls,
            String name) {
        for (Class<?> c = cls; c != null
                && c != Object.class;
                c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    static String chain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null;
                c = c.getCause()) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(c.getClass().getSimpleName())
                    .append(": ")
                    .append(c.getMessage());
            if (c.getCause() == c) {
                break;
            }
        }
        return sb.toString();
    }

    // --------------------------------------------------
    // MCP 屏蔽识别（SwapCore.shieldMcpTools 用，探针
    // v0.64 口径）：能进换供血模型的只有两类工具——
    // Aicy 自家本地工具 + 本工具；原生 MCP 连接器工
    // 具从请求里摘掉。识别顺序：
    //  1. 保留优先红线：本地 75 工具目录名单内、本
    //     工具，永不判 MCP；
    //  2. 运行时真值：Aicy 的 mcp_store.db
    //     （mcp_runtime_tools.tools_json 里的名字 +
    //     mcp_slug 前缀变体），进程内直读、缓存 60
    //     秒、fail-open（读失败 -> 空集）；
    //  3. 兜底：已知连接器 slug 前缀（amap /
    //     chelaile / mcp）+ 分隔符边界。
    // 没被正面认出是 MCP 的一律保留——宁可漏屏蔽，
    // 不可误删本地工具（wei 红线）。
    // --------------------------------------------------

    private static final Set<String> LOCAL_TOOL_NAMES =
            buildLocalToolNames();

    private static Set<String> buildLocalToolNames() {
        String[] names = {
                "ac_control", "airplane_mode",
                "alarm_clock", "app_task_control",
                "bluetooth", "brightness", "calculate",
                "calendar", "call_agent", "clipboard",
                "contacts", "create_memory",
                "delete_memory", "dial_phone",
                "download_file", "edit_image",
                "edit_memory", "export_memory",
                "eye_protect_mode", "feedback_guidance",
                "file_find_copy_paste", "flashlight",
                "focus_mode", "gallery_search",
                "generate_image", "generate_video",
                "get_time", "get_weather", "hangup_phone",
                "hass_automation", "hass_execute_scene",
                "image_adjust", "image_analyze",
                "inspect_screen", "install_app",
                "invoke_tool", "launch_app", "location",
                "location_service", "media_control",
                "mobile_data", "nfc", "notepaper",
                "notepaper_todo", "notification",
                "open_deeplink", "poi_detail",
                "poi_resolve", "power", "power_save_mode",
                "query_memory", "read_tool_result",
                "read_web_page",
                "restaurant_reservation_card",
                "reverse_geocode", "ring_mode",
                "save_screenshot", "scheduled_task",
                "search_tool", "security_manage",
                "set_stock_alert", "skill_read_image",
                "skill_runtime", "sms",
                "social_note_analyse", "timer",
                "ui_night_mode", "user_help",
                "vehicle_execute_scene", "video_analyse",
                "volume", "weather_refresh", "web_search",
                "wifi", "wifi_hotspot",
        };
        HashSet<String> out = new HashSet<>();
        Collections.addAll(out, names);
        return Collections.unmodifiableSet(out);
    }

    private static final long MCP_TTL_MS = 60_000L;
    private static volatile Set<String> mcpNamesCache;
    private static volatile Set<String> mcpSlugsCache;
    private static volatile long mcpCacheAtMs;

    /** 只有被正面认出是 MCP 连接器工具才返回
     *  true；保留优先检查先于一切信号。 */
    static boolean isMcpTool(String name) {
        if (name == null || name.length() == 0) {
            return false;
        }
        if (TOOL_NAME.equals(name)
                || LOCAL_TOOL_NAMES.contains(name)) {
            return false;
        }
        refreshMcpCacheIfStale();
        Set<String> names = mcpNamesCache;
        if (names != null && names.contains(name)) {
            return true;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        Set<String> slugs = mcpSlugsCache;
        if (slugs != null) {
            for (String slug : slugs) {
                if (slug != null
                        && slug.length() > 0
                        && hasSlugPrefix(lower,
                                slug.toLowerCase(
                                        Locale.ROOT))) {
                    return true;
                }
            }
        }
        return hasSlugPrefix(lower, "amap")
                || hasSlugPrefix(lower, "chelaile")
                || hasSlugPrefix(lower, "mcp");
    }

    /** slug 前缀须带分隔符边界，只是字母打头相同
     *  的名字不被误扫。 */
    private static boolean hasSlugPrefix(String lowerName,
            String slug) {
        if (!lowerName.startsWith(slug)) {
            return false;
        }
        if (lowerName.length() == slug.length()) {
            return true;
        }
        char c = lowerName.charAt(slug.length());
        return c == '_' || c == '-' || c == '.';
    }

    private static void refreshMcpCacheIfStale() {
        long now = System.currentTimeMillis();
        if (mcpCacheAtMs != 0
                && now - mcpCacheAtMs < MCP_TTL_MS) {
            return;
        }
        synchronized (RobotTool.class) {
            if (mcpCacheAtMs != 0
                    && System.currentTimeMillis()
                            - mcpCacheAtMs < MCP_TTL_MS) {
                return;
            }
            // 先盖戳：读失败也不许每个工具每次请求
            // 都重试。
            mcpCacheAtMs = System.currentTimeMillis();
            Context ctx = appCtx;
            if (ctx == null) {
                return;
            }
            SQLiteDatabase db = null;
            Cursor c = null;
            try {
                File dbFile = ctx.getDatabasePath(
                        "mcp_store.db");
                if (dbFile == null || !dbFile.exists()) {
                    return;
                }
                db = SQLiteDatabase.openDatabase(
                        dbFile.getAbsolutePath(), null,
                        SQLiteDatabase.OPEN_READONLY);
                c = db.rawQuery("SELECT mcp_slug,"
                        + " tools_json FROM"
                        + " mcp_runtime_tools", null);
                HashSet<String> names = new HashSet<>();
                HashSet<String> slugs = new HashSet<>();
                while (c.moveToNext()) {
                    String slug = c.getString(0);
                    if (slug != null
                            && slug.length() > 0) {
                        slugs.add(slug);
                    }
                    collectToolNames(c.getString(1),
                            names);
                }
                mcpNamesCache = names;
                mcpSlugsCache = slugs;
                SwapLog.i("ROBOT-TOOL shield: mcp"
                        + " runtime set loaded: "
                        + names.size()
                        + " tool names, slugs=" + slugs);
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL shield: mcp"
                        + " runtime set load failed"
                        + " (prefix fallback only): " + t);
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignored) {
                    }
                }
                if (db != null) {
                    try {
                        db.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    /** 一个 mcp_runtime_tools 行的 tools_json 里的
     *  工具名：定义数组，元素或 {"name":...}（MCP
     *  形）或 {"function":{"name":...}}（OpenAI
     *  形）。解析不了就不贡献。 */
    private static void collectToolNames(String toolsJson,
            Set<String> out) {
        if (toolsJson == null) {
            return;
        }
        try {
            JSONArray arr = new JSONArray(toolsJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String nm = o.optString("name", "");
                if (nm.length() == 0) {
                    JSONObject fn =
                            o.optJSONObject("function");
                    if (fn != null) {
                        nm = fn.optString("name", "");
                    }
                }
                if (nm.length() > 0) {
                    out.add(nm);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // --------------------------------------------------
    // 注册轮询（门开才插、门关即摘；注册表重建后
    // 自愈重插）
    // --------------------------------------------------

    private static void pollLoop() {
        while (true) {
            try {
                pollOnce();
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL poll error: " + t);
            }
            // v967: 切片睡——signalRegistrationRetry
            // 置 retryNow 时立刻醒来补一轮（事件驱
            // 动补登），不等满 POLL_MS。
            // v993: 已过等待总超时（regGaveUp）时改
            // 睡低频心跳 POLL_SLOW_MS，不再 2.5s 空
            // 转；retryNow 仍可立刻唤醒（新证据复
            // 位 regGaveUp 后自然回到快节奏）。
            try {
                long budget = regGaveUp
                        ? POLL_SLOW_MS : POLL_MS;
                long slept = 0;
                while (slept < budget && !retryNow) {
                    Thread.sleep(250L);
                    slept += 250L;
                }
                retryNow = false;
            } catch (InterruptedException ie) {
                return;
            }
        }
    }

    /** v967: 新证据到达（注册表定位成功 / 监视目
     *  标换到新图）时调用——清掉创建失败退避、复
     *  位等待态自报节流、唤醒轮询立刻补一次登记
     *  尝试。此前 v966 的断点正是：退避先于注册表
     *  定位触发，定位成功后没有任何补登触发点。 */
    private static void signalRegistrationRetry() {
        createRetryNotBefore = 0L;
        createFailCount = 0;
        uMissLogged = false;
        donorWaitLogged = false;
        // v993: 新证据到达 = 等待窗重新开一扇（直
        // 造腿的失败自报也复位，允许它在新证据下
        // 再试并再报）。
        regWaitStartMs = 0L;
        regGaveUp = false;
        directFailedLogged = false;
        // v995: 插入退避一并复位，新证据下立刻再试。
        insertFailNotBefore = 0L;
        insertFailLogged = false;
        retryNow = true;
    }

    /** v993: 注册等待总超时——自启动（首轮 poll）
     *  起 10 分钟内没登记成功（门开 + 注册表已定
     *  位 + 仍未 present），报一条 FAILED 汇总并
     *  把轮询降到低频心跳（60s 一轮，只维持门关
     *  摘除与迟到登记的可能），不再以 2.5s 节奏无
     *  限轮询空转。新证据到达（signalRegistration-
     *  Retry）会复位计时重新给一窗。 */
    private static final long REG_WAIT_TIMEOUT_MS =
            10 * 60_000L;
    private static final long POLL_SLOW_MS = 60_000L;
    private static volatile boolean regGaveUp;

    private static void pollOnce() {
        boolean want = gateOn();
        Map<?, ?> reg = null;
        Object raw = populationTarget();
        if (raw instanceof Map) {
            reg = (Map<?, ?>) raw;
        }
        if (reg == null) {
            reg = selfRegistry();
        }
        if (reg != null && want
                && !reg.containsKey(TOOL_NAME)) {
            long now = System.currentTimeMillis();
            if (regWaitStartMs == 0L) {
                regWaitStartMs = now;
            } else if (!regGaveUp
                    && now - regWaitStartMs
                            > REG_WAIT_TIMEOUT_MS) {
                regGaveUp = true;
                if (!regTimeoutLogged) {
                    regTimeoutLogged = true;
                    SwapLog.i("ROBOT-TOOL registry:"
                            + " FAILED to register "
                            + TOOL_NAME + " within "
                            + (REG_WAIT_TIMEOUT_MS
                                    / 60_000L)
                            + " min (both clone and"
                            + " direct routes"
                            + " exhausted — see anchor"
                            + " lines above); polling"
                            + " drops to a slow"
                            + " heartbeat, registration"
                            + " is retried only on new"
                            + " registry evidence");
                }
            }
        }
        if (reg == null) {
            // v965: 先给捕获到的 Z 实例一次重试读 b
            // 的机会（懒填 b 的情形），再走节流定位。
            retryZInstance();
            reg = selfRegistry();
            if (reg != null) {
                return;
            }
            // 节流：冷进程（Aicy 从没打开过）不许每
            // 轮都重跑定位。
            if (want && (++pollCount % 6) == 0) {
                kickSelfLocate(hostCl,
                        "robottool poll");
            }
            return;
        }
        boolean present;
        try {
            present = reg.containsKey(TOOL_NAME);
        } catch (Throwable t) {
            return;
        }
        if (want) {
            if (reg.size() <= 0) {
                // 注册表真正灌满条目后才插。
                return;
            }
            if (!present) {
                insertInto(reg);
            }
        } else {
            if (present) {
                try {
                    // v995: 注册表可能是只读包装，
                    // 摘除同样走解包路线（removeFrom）。
                    removeFrom(reg, TOOL_NAME);
                    registeredInto = null;
                    SwapLog.i("ROBOT-TOOL unregistered:"
                            + " gate is off, removed "
                            + TOOL_NAME
                            + " from registry (Aicy"
                            + " stock again)");
                } catch (Throwable t) {
                    SwapLog.i("ROBOT-TOOL unregister"
                            + " failed: " + t);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void insertInto(Map<?, ?> reg) {
        // v995: 上一轮解包失败的退避期内直接跳过
        // ——poll 每 2.5s 一轮，不许每轮重试 + 刷
        // 屏（v994 真机 register failed 每 2.5s 一
        // 条的实锤）。新证据到达会复位退避。
        if (System.currentTimeMillis()
                < insertFailNotBefore) {
            return;
        }
        Map<?, ?> written = null;
        try {
            Object proxy = proxy();
            if (proxy == null) {
                return;
            }
            int before = reg.size();
            synchronized (reg) {
                if (reg.containsKey(TOOL_NAME)) {
                    return;
                }
                written = putInto(reg, TOOL_NAME, proxy);
            }
            // v993: registered 只在回读验证通过后
            // 才许打——put 后重读这张图：键在、值
            // 是刚放的那个实例、size 恰好 +1，三
            // 样全对才算登记成功（wei 刚被 Aicy 原
            // 生的「假成功」坑过，这条日志必须是实
            // 锤）。回读不过：尽力把键摘掉防半成品
            // 占位，并如实自报 register failed。
            // v995: 回读走 reg 的宿主视图（只读包
            // 装的读操作本来就通、且宿主看的是它）
            // ——写到后备图的东西必须从这张视图里
            // 读得回来才算数。
            Object back;
            int after;
            synchronized (reg) {
                back = reg.get(TOOL_NAME);
                after = reg.size();
            }
            if (back != proxy
                    || after != before + 1) {
                try {
                    if (reg.get(TOOL_NAME) == proxy) {
                        removeFrom(reg, TOOL_NAME);
                    }
                } catch (Throwable ignored) {
                }
                SwapLog.i("ROBOT-TOOL register failed:"
                        + " readback mismatch after put"
                        + " (key present="
                        + (back != null)
                        + ", same instance="
                        + (back == proxy)
                        + ", size " + before + "->"
                        + after + "); not registered");
                return;
            }
            registeredInto = reg;
            installResultCapture(reg);
            insertFailLogged = false;
            SwapLog.i("ROBOT-TOOL registered: "
                    + TOOL_NAME + " inserted into"
                    + " registry (size " + before
                    + "->" + after
                    + ", readback verified"
                    + (written != null && written != reg
                            ? ", via unwrapped backing"
                                    + " map" : "")
                    + ")");
        } catch (UnsupportedOperationException uoe) {
            // v995: 直写撞只读、解包也没找到可写后
            // 备——如实 FAILED 一次并退避 60s，退避
            // 期内 poll 跳过本函数（低频心跳由退避
            // 实现，不再 2.5s 刷屏）。
            insertFailNotBefore =
                    System.currentTimeMillis()
                            + INSERT_FAIL_BACKOFF_MS;
            if (!insertFailLogged) {
                insertFailLogged = true;
                SwapLog.i("ROBOT-TOOL register failed:"
                        + " registry map is read-only"
                        + " and unwrap found no writable"
                        + " backing (" + uoe
                        + "); backing off "
                        + (INSERT_FAIL_BACKOFF_MS / 1000L)
                        + "s between retries");
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL register failed: " + t);
        }
    }

    /** v995: 向注册表写一个键：先直写 reg；撞
     *  UnsupportedOperationException（只读包装，
     *  v994 真机实锤）则反射解包出可写后备 Map 写
     *  它。返回真正写到的那张图；解包不到可写后备
     *  时把 UOE 原样上抛。调用方须已 synchronized
     *  (reg)。 */
    @SuppressWarnings("unchecked")
    private static Map<?, ?> putInto(Map<?, ?> reg,
            String key, Object value) {
        try {
            ((Map<Object, Object>) reg).put(key, value);
            return reg;
        } catch (UnsupportedOperationException uoe) {
            Map<?, ?> backing = unwrapWritableMap(reg);
            if (backing == null || backing == reg) {
                throw uoe;
            }
            synchronized (backing) {
                ((Map<Object, Object>) backing)
                        .put(key, value);
            }
            return backing;
        }
    }

    /** v995: 从注册表摘一个键：直摘撞只读包装时
     *  同样解包到后备图摘。失败抛回调用方。 */
    @SuppressWarnings("unchecked")
    private static void removeFrom(Map<?, ?> reg,
            String key) {
        try {
            synchronized (reg) {
                ((Map<?, ?>) reg).remove(key);
            }
        } catch (UnsupportedOperationException uoe) {
            Map<?, ?> backing = unwrapWritableMap(reg);
            if (backing == null || backing == reg) {
                throw uoe;
            }
            synchronized (backing) {
                ((Map<?, ?>) backing).remove(key);
            }
        }
    }

    /** v995: 从只读包装图里反射解包出可写的后备
     *  Map：从 reg 出发沿「值本身是 Map 的实例字
     *  段」广度优先找候选（Collections$Unmodifiable-
     *  Map 的 m 字段、Kotlin 只读包装的后备字段都
     *  是这个形状），逐个用探针键试写验证可写性
     *  （写后立刻摘除并还原，不留痕）。深度上限
     *  3 层；找不到返回 null。包级可见供 JVM
     *  harness 直调。 */
    @SuppressWarnings("unchecked")
    static Map<?, ?> unwrapWritableMap(Map<?, ?> reg) {
        if (reg == null) {
            return null;
        }
        java.util.ArrayDeque<Object> queue =
                new java.util.ArrayDeque<>();
        java.util.Set<Object> seen = Collections
                .newSetFromMap(
                        new java.util.IdentityHashMap<>());
        queue.add(reg);
        seen.add(reg);
        int depth = 0;
        while (!queue.isEmpty() && depth < 3) {
            int levelSize = queue.size();
            for (int i = 0; i < levelSize; i++) {
                Object o = queue.poll();
                if (o == null) {
                    continue;
                }
                for (Class<?> k = o.getClass();
                        k != null && k != Object.class;
                        k = k.getSuperclass()) {
                    Field[] fields;
                    try {
                        fields = k.getDeclaredFields();
                    } catch (Throwable t) {
                        continue;
                    }
                    for (Field f : fields) {
                        if (Modifier.isStatic(
                                f.getModifiers())
                                || f.getType()
                                        .isPrimitive()) {
                            continue;
                        }
                        Object v;
                        try {
                            f.setAccessible(true);
                            v = f.get(o);
                        } catch (Throwable t) {
                            continue;
                        }
                        if (v instanceof Map
                                && seen.add(v)) {
                            Map<?, ?> cand =
                                    (Map<?, ?>) v;
                            if (probeWritable(cand)) {
                                return cand;
                            }
                            queue.add(cand);
                        }
                    }
                }
            }
            depth++;
        }
        return null;
    }

    /** 探针试写：往候选图写一个自有探针键、读回
     *  验证、立刻摘除（若探针键意外已有值则还原）
     *  ——全程只证明可写性，不留痕。 */
    @SuppressWarnings("unchecked")
    private static boolean probeWritable(
            Map<?, ?> cand) {
        try {
            synchronized (cand) {
                Map<Object, Object> m =
                        (Map<Object, Object>) cand;
                Object old = m.put(UNWRAP_PROBE_KEY,
                        UNWRAP_PROBE_KEY);
                boolean ok = UNWRAP_PROBE_KEY
                        .equals(m.get(UNWRAP_PROBE_KEY));
                m.remove(UNWRAP_PROBE_KEY);
                if (old != null) {
                    m.put(UNWRAP_PROBE_KEY, old);
                }
                return ok;
            }
        } catch (Throwable t) {
            return false;
        }
    }

    // --------------------------------------------------
    // v963: U / c0 结构解析（本名提示优先，漂移时按
    // 形状定）。U 兜底：已定位注册表里任一工具实例
    // 实现的、位于 tool 包的接口（优先声明了 Map 参
    // 方法的那个）。c0 兜底：执行分发时记下的返回
    // 类型（noteResultClass），再退到 U 的 Map 参方
    // 法返回类型。
    // --------------------------------------------------

    private static volatile Class<?> uClsCache;
    private static volatile Class<?> resultClsSeen;

    static void noteResultClass(Class<?> rt) {
        // v1013: 挂起函数的声明返回类型恒是
        // Object——不过形状验收的一律不记，免得
        // 把 resultClsSeen 毒成 Object 类。
        if (rt != null && resultClsSeen == null
                && isResultClassShape(rt)) {
            resultClsSeen = rt;
        }
    }

    /** v1013: 工具结果类的形状验收（位置形状）：
     *  具体类、实例字段按声明序首个是 boolean
     *  （成功旗）、次个是 String（正文），且至少
     *  有一条 (boolean,String,...) 或
     *  (int,boolean,String,...) 构造器。顶了 c0
     *  本名的 ToolSelectionFunnel（首字段 int、
     *  无 boolean 字段）在此被拒。 */
    private static boolean isResultClassShape(
            Class<?> c) {
        try {
            if (c == null || c.isInterface()
                    || c.isEnum() || c.isPrimitive()
                    || c.isArray()
                    || Modifier.isAbstract(
                            c.getModifiers())) {
                return false;
            }
            List<Field> fs = instanceFields(c);
            if (fs.size() < 2
                    || fs.get(0).getType()
                            != boolean.class
                    || fs.get(1).getType()
                            != String.class) {
                return false;
            }
            for (Constructor<?> ct
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt =
                        ct.getParameterTypes();
                if (pt.length >= 2
                        && pt[0] == boolean.class
                        && pt[1] == String.class) {
                    return true;
                }
                if (pt.length >= 3
                        && pt[0] == int.class
                        && pt[1] == boolean.class
                        && pt[2] == String.class) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<Class<?>> allInterfaces(
            Class<?> c) {
        List<Class<?>> out = new ArrayList<>();
        for (Class<?> k = c; k != null;
                k = k.getSuperclass()) {
            for (Class<?> i : k.getInterfaces()) {
                if (!out.contains(i)) {
                    out.add(i);
                }
                for (Class<?> p : i.getInterfaces()) {
                    if (!out.contains(p)) {
                        out.add(p);
                    }
                }
            }
        }
        return out;
    }

    /** v967: 类（含父类链，Object 除外）是否声明
     *  了 equals/hashCode/toString 以外的方法。
     *  工具类型必然有定义/执行方法；只有数据字段
     *  的记录类没有——本名校验靠它分辨「本名还是
     *  那个工具类型」与「字母被洗牌复用了」。 */
    private static boolean hasToolMethods(
            Class<?> c) {
        for (Class<?> k = c; k != null
                && k != Object.class;
                k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                String n = m.getName();
                if (!"equals".equals(n)
                        && !"hashCode".equals(n)
                        && !"toString".equals(n)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** v967: 当前已知的注册表候选图（监视中的图
     *  / 已定位的目录图，去重）。U 形状解析与找
     *  供体都扫这组图，不再只盯一张。 */
    private static List<Map<?, ?>> registryMaps() {
        List<Map<?, ?>> out = new ArrayList<>();
        Object t = populationTarget();
        if (t instanceof Map) {
            out.add((Map<?, ?>) t);
        }
        Map<?, ?> sr = selfRegistry;
        if (sr != null && !out.contains(sr)) {
            out.add(sr);
        }
        return out;
    }

    /** v967: 每张新落位的注册表只自报一次其值类
     *  清单（类名 + tool 包接口）——形状解析万一
     *  还找不到 U，这份清单就是下一轮对账的实
     *  锤（值到底是什么类、实现了什么）。 */
    private static void surveyRegistryValues(
            Map<?, ?> reg) {
        if (reg == null || surveyForRegistry == reg) {
            return;
        }
        surveyForRegistry = reg;
        try {
            List<String> seen = new ArrayList<>();
            for (Object v : reg.values()) {
                if (v == null) {
                    continue;
                }
                String cn = v.getClass().getName();
                if (seen.contains(cn)) {
                    continue;
                }
                seen.add(cn);
                StringBuilder sb = new StringBuilder(
                        "ROBOT-TOOL anchor: registry"
                                + " value class " + cn
                                + " tool-ifaces=[");
                boolean first = true;
                for (Class<?> i : allInterfaces(
                        v.getClass())) {
                    if (!i.getName().startsWith(
                            TOOL_PKG + ".")) {
                        continue;
                    }
                    if (!first) {
                        sb.append(", ");
                    }
                    first = false;
                    sb.append(i.getSimpleName());
                }
                sb.append("]");
                SwapLog.i(sb.toString());
                if (seen.size() >= 6) {
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Class<?> resolveUClass() {
        Class<?> cached = uClsCache;
        if (cached != null) {
            return cached;
        }
        try {
            Class<?> u = Class.forName(U_CLASS_NAME,
                    false, hostCl);
            if (u.isInterface()
                    || (hasToolMethods(u)
                            && !isArgumentsRecordShape(u))) {
                uClsCache = u;
                return u;
            }
            if (!u.isInterface()
                    && isArgumentsRecordShape(u)
                    && !uArgsNameLogged) {
                // v993: 13.0.87 的 tool.U 是
                // ToolArguments 数据记录类（字段
                // Map+String、(String,Map) 构造、
                // 方法面只剩一个取 Map 的 a()）——
                // 它靠 a() 混过了 hasToolMethods，
                // 被当成工具类后 findDonor 永远等
                // 不到「U 的实例」当供体，登记永
                // 卡等待态（v992 真机实锤 5 次
                // anchor miss）。这类参数记录不是
                // 工具类型：拒绝本名，落到注册表
                // 值形状解析（真工具接口）。
                uArgsNameLogged = true;
                SwapLog.i("ROBOT-TOOL anchor: U name"
                        + " hit " + u.getName()
                        + " is an arguments record"
                        + " (Map+String fields,"
                        + " (String,Map) ctor) — not"
                        + " the tool type; resolving"
                        + " U from registry value"
                        + " shape instead");
            }
            // v967: 本名命中但形态不对——新版
            // Aicy 里 tool.U 这个字母已被混淆洗
            // 牌复用成一个 final 数据类（字段
            // String,int,int,int,Integer,boolean，
            // 声明方法只有 equals/hashCode/
            // toString；v966 anchor 真机实锤）。
            // 它没有工具方法、没有 handler/定义
            // 字段，不是工具类型；照旧收下它，
            // findDonor 永远找不到供体（注册表
            // 里的真工具不是它的实例），登记就
            // 永远卡在「没供体」。拒绝本名命中，
            // 落到下面的注册表值形状解析。注意
            // 也绝不能拿它走真构造直造塞进注册
            // 表——那是把非工具对象冒充工具，
            // 与 v965 裸实例同类 hazard。
            if (!uNameRejectedLogged) {
                uNameRejectedLogged = true;
                SwapLog.i("ROBOT-TOOL anchor: U name"
                        + " hit " + u.getName()
                        + " is a methodless data"
                        + " class (obfuscation name"
                        + " reuse); resolving U from"
                        + " registry value shape"
                        + " instead");
            }
        } catch (Throwable ignored) {
        }
        Class<?> best = null;
        Class<?> ifaceCand = null;
        for (Map<?, ?> reg : registryMaps()) {
            surveyRegistryValues(reg);
            for (Object v : reg.values()) {
                if (v == null) {
                    continue;
                }
                for (Class<?> i : allInterfaces(
                        v.getClass())) {
                    if (!i.getName().startsWith(
                            TOOL_PKG + ".")) {
                        continue;
                    }
                    if (best == null) {
                        best = i;
                    }
                    for (Method m
                            : i.getDeclaredMethods()) {
                        for (Class<?> p
                                : m.getParameterTypes()) {
                            if (Map.class
                                    .isAssignableFrom(p)) {
                                uClsCache = i;
                                SwapLog.i("ROBOT-TOOL"
                                        + " anchor ok: U"
                                        + " class = "
                                        + i.getName()
                                        + " via registry"
                                        + " value shape");
                                return i;
                            }
                        }
                    }
                }
                // v993: 值类实现的接口可能漂移出
                // tool 包（13.0.87 实锤：T 的实现
                // 类在 domain 包、接口只剩 T 本人，
                // T 的包外父接口不在 tool 包前缀
                // 内），上面的前缀扫描会全落空。
                // 兜底：值类实现了一个「方法面与已
                // 知工具接口特征同形」的接口（抽
                // 象方法集含 getName/getDescription
                // 无参 String + 一个 (Map, Continu-
                // ation) 协程执行方法）也认——认的
                // 是方法面形状，不是包名。
                if (ifaceCand == null) {
                    for (Class<?> i : allInterfaces(
                            v.getClass())) {
                        if (isToolInterfaceShape(i)) {
                            ifaceCand = i;
                            break;
                        }
                    }
                }
            }
        }
        if (ifaceCand != null) {
            uClsCache = ifaceCand;
            SwapLog.i("ROBOT-TOOL anchor ok: U class = "
                    + ifaceCand.getName()
                    + " via registry value interface"
                    + " shape (package drift)");
            return ifaceCand;
        }
        if (best != null) {
            uClsCache = best;
            SwapLog.i("ROBOT-TOOL anchor ok: U"
                    + " class = " + best.getName()
                    + " via registry value shape"
                    + " (no Map-arg method)");
            return best;
        }
        if (!uMissLogged) {
            uMissLogged = true;
            SwapLog.i("ROBOT-TOOL anchor miss: U"
                    + " class (name + registry shape"
                    + " both failed; waiting state —"
                    + " retries when the registry"
                    + " lands)");
        }
        return null;
    }

    /** v993: 工具接口的方法面形状（与 T 13.0.87
     *  实形对账）：getName / getDescription 两个无
     *  参 String 抽象（或默认）方法 + 至少一个带
     *  (Map, Continuation) 参数的执行方法。包名无
     *  关——接口被洗出 tool 包也认得出。 */
    private static boolean isToolInterfaceShape(
            Class<?> i) {
        if (i == null || !i.isInterface()) {
            return false;
        }
        boolean name = false;
        boolean desc = false;
        boolean exec = false;
        try {
            for (Method m : i.getMethods()) {
                String n = m.getName();
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 0
                        && m.getReturnType()
                                == String.class) {
                    if ("getName".equals(n)) {
                        name = true;
                    } else if ("getDescription"
                            .equals(n)) {
                        desc = true;
                    }
                }
                if (pt.length >= 2
                        && Map.class.isAssignableFrom(
                                pt[0])
                        && pt[pt.length - 1].getName()
                                .startsWith(
                                        "kotlin.coroutines")) {
                    exec = true;
                }
            }
        } catch (Throwable ignored) {
        }
        return name && desc && exec;
    }

    /** v993: 参数记录类形状（13.0.87 的 tool.U /
     *  ToolArguments 实形）：恰有两个实例字段
     *  （一个 Map、一个 String）、恰有一个双参构
     *  造 (String, Map)、声明方法除 equals/
     *  hashCode/toString 外最多一个且其返回 Map。
     *  命中即「不是工具类型」——工具类型必有执行
     *  方法面（名字/说明/执行），参数记录只有数
     *  据。与 v965/v967 的裸实例红线同源：绝不拿
     *  数据记录冒充工具塞进注册表。 */
    private static boolean isArgumentsRecordShape(
            Class<?> c) {
        try {
            if (c.isInterface()
                    || Modifier.isAbstract(
                            c.getModifiers())) {
                return false;
            }
            List<Field> fs = instanceFields(c);
            if (fs.size() != 2) {
                return false;
            }
            boolean hasMap = false;
            boolean hasStr = false;
            for (Field f : fs) {
                if (Map.class.isAssignableFrom(
                        f.getType())) {
                    hasMap = true;
                } else if (f.getType()
                        == String.class) {
                    hasStr = true;
                } else {
                    return false;
                }
            }
            if (!hasMap || !hasStr) {
                return false;
            }
            boolean ctorOk = false;
            for (Constructor<?> ctor
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt =
                        ctor.getParameterTypes();
                if (pt.length == 2
                        && pt[0] == String.class
                        && Map.class.isAssignableFrom(
                                pt[1])) {
                    ctorOk = true;
                }
            }
            if (!ctorOk) {
                return false;
            }
            int extra = 0;
            for (Class<?> k = c; k != null
                    && k != Object.class;
                    k = k.getSuperclass()) {
                for (Method m
                        : k.getDeclaredMethods()) {
                    String n = m.getName();
                    if ("equals".equals(n)
                            || "hashCode".equals(n)
                            || "toString".equals(n)) {
                        continue;
                    }
                    extra++;
                    if (!Map.class.isAssignableFrom(
                            m.getReturnType())) {
                        return false;
                    }
                }
            }
            return extra <= 1;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Class<?> resolveC0Class() {
        List<Class<?>> cands = resultCandidates();
        return cands.isEmpty() ? null : cands.get(0);
    }

    /** v1013: 结果类候选列（全部过形状验收，按
     *  可信度排序，buildC0 逐个试构造）：
     *  1) 执行分发时记下的返回类型（已形状门）；
     *  2) c0 本名——过形状才认，不过形状就是顶
     *     名的冒名类（如 13.0.87 的 ToolSelection-
     *     Funnel），打一行 impostor 自报后跳过；
     *  3) tool 包 dex 形状扫描（改名免疫）：位置
     *     形状命中者里，第三字段是 Map（元数据槽）
     *     的优先、带前导 mask 序列化构造的次之；
     *  4) U 的 Map 参方法返回类型（形状验收后）。 */
    private static List<Class<?>> resultCandidates() {
        List<Class<?>> cached = resultCandidatesCache;
        if (cached != null) {
            return cached;
        }
        List<Class<?>> out = new ArrayList<>();
        try {
            Class<?> seen = resultClsSeen;
            if (seen != null
                    && isResultClassShape(seen)
                    && !out.contains(seen)) {
                out.add(seen);
                SwapLog.i("ROBOT-TOOL anchor ok:"
                        + " result class = "
                        + seen.getName()
                        + " via handler return type");
            }
            try {
                Class<?> named = Class.forName(
                        C0_CLASS_NAME, false, hostCl);
                if (isResultClassShape(named)) {
                    if (!out.contains(named)) {
                        out.add(named);
                    }
                } else if (!c0ImpostorLogged) {
                    c0ImpostorLogged = true;
                    SwapLog.i("ROBOT-TOOL anchor:"
                            + " c0 name hit "
                            + named.getName()
                            + " fails result shape"
                            + " (impostor / renamed"
                            + " occupant) — shape"
                            + " routes take over");
                }
            } catch (Throwable ignored) {
            }
            List<Class<?>> scanned =
                    new ArrayList<>();
            try {
                for (String name
                        : enumerateClassNames(
                                hostCl)) {
                    if (!name.startsWith(TOOL_PKG
                                    + ".")
                            || name.indexOf('.',
                                    TOOL_PKG.length()
                                            + 1) >= 0
                            || name.contains("$")) {
                        continue;
                    }
                    try {
                        Class<?> c = Class.forName(
                                name, false, hostCl);
                        if (isResultClassShape(c)) {
                            scanned.add(c);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL result scan"
                        + " failed: " + chain(t));
            }
            scanned.sort((x, y) -> Integer.compare(
                    resultRank(y), resultRank(x)));
            for (Class<?> c : scanned) {
                if (!out.contains(c)) {
                    out.add(c);
                }
            }
            if (!scanned.isEmpty()) {
                StringBuilder sb =
                        new StringBuilder();
                for (Class<?> c : scanned) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append(c.getName());
                }
                SwapLog.i("ROBOT-TOOL anchor:"
                        + " result shape scan in "
                        + TOOL_PKG + " -> ["
                        + sb + "]");
            }
            Class<?> u = resolveUClass();
            if (u != null) {
                for (Method m
                        : u.getDeclaredMethods()) {
                    boolean hasMap = false;
                    for (Class<?> p
                            : m.getParameterTypes()) {
                        if (Map.class.isAssignableFrom(
                                p)) {
                            hasMap = true;
                        }
                    }
                    Class<?> rt = m.getReturnType();
                    if (hasMap
                            && isResultClassShape(
                                    rt)
                            && !out.contains(rt)) {
                        out.add(rt);
                        SwapLog.i("ROBOT-TOOL anchor"
                                + " ok: result class"
                                + " = " + rt.getName()
                                + " via U Map-arg"
                                + " method return");
                    }
                }
            }
            if (out.isEmpty()) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " result class (name +"
                        + " shape scan both failed)");
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL result candidates"
                    + " error: " + chain(t));
        }
        // v1018: 候选类一到位就武装其自身构造器
        // 捕获（模板第二来源）——宿主自产结果越
        // 早出现，克隆路越早有模板可用。
        if (!out.isEmpty()) {
            for (Class<?> c : out) {
                installResultCtorCapture(c);
            }
        }
        // 空结果不缓存：宿主类加载器/dex 证据未
        // 到齐时扫出的空列不能把后续执行毒死，
        // 下次调用重扫。
        if (!out.isEmpty()) {
            resultCandidatesCache = out;
        }
        return out;
    }

    /** v1018: 模板来源第二路——钩结果类自己的
     *  全部构造器：宿主在哪造出真结果（原生工
     *  具返回、流式兜底错误结果、循环内部拼装）
     *  就抄一份当克隆模板。只收「良构」实例
     *  （isWellFormedResult）——咱们自己的
     *  Unsafe 裸实例关键字段为 null，天然被滤
     *  掉，不会拿次品当模板。 */
    private static void installResultCtorCapture(
            final Class<?> cls) {
        if (cls == null
                || resultCtorTemplate != null
                || !resultCtorHookedClasses.add(
                        cls.getName())) {
            return;
        }
        final XposedModule module = moduleRef;
        if (module == null) {
            resultCtorHookedClasses.remove(
                    cls.getName());
            return;
        }
        int n = 0;
        for (Constructor<?> ctor
                : cls.getDeclaredConstructors()) {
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
                                    Object self = chain
                                            .getThisObject();
                                    if (self != null
                                            && resultCtorTemplate
                                                    == null
                                            && isWellFormedResult(
                                                    self)) {
                                        resultCtorTemplate =
                                                self;
                                        SwapLog.i(
                                                "ROBOT-TOOL"
                                                + " result"
                                                + " ctor"
                                                + " template"
                                                + " captured:"
                                                + " "
                                                + cls.getName()
                                                + " (clone"
                                                + " route"
                                                + " armed)");
                                    }
                                } catch (Throwable ignored) {
                                }
                                return r;
                            }
                        });
                n++;
            } catch (Throwable ignored) {
            }
        }
        if (n > 0) {
            SwapLog.i("ROBOT-TOOL result ctor"
                    + " capture: hooks installed on "
                    + n + " ctors of "
                    + cls.getName());
        }
    }

    /** 良构门：非空契约字段必须齐全——集合/
     *  枚举/JsonObject 形（带 (Map) 单参构造的
     *  对象）字段非 null、正文（次字段）是
     *  String。原语与可空对象（String/ui 槽/
     *  Object 槽）不设门。 */
    private static boolean isWellFormedResult(
            Object inst) {
        try {
            List<Field> fs = instanceFields(
                    inst.getClass());
            if (fs.size() < 2) {
                return false;
            }
            for (int i = 0; i < fs.size(); i++) {
                Field f = fs.get(i);
                Class<?> t = f.getType();
                if (t.isPrimitive()) {
                    continue;
                }
                f.setAccessible(true);
                Object v = f.get(inst);
                if (i == 1) {
                    if (!(v instanceof String)) {
                        return false;
                    }
                    continue;
                }
                if (Map.class.isAssignableFrom(t)
                        || List.class
                                .isAssignableFrom(t)
                        || Set.class
                                .isAssignableFrom(t)
                        || t.isEnum()
                        || hasMapCtor(t)) {
                    if (v == null) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 类型是否有 (Map) 单参构造——kotlinx
     *  JsonObject 形对象的指纹（Xh.w(Map)）。 */
    private static boolean hasMapCtor(Class<?> t) {
        try {
            for (Constructor<?> c
                    : t.getDeclaredConstructors()) {
                Class<?>[] pt =
                        c.getParameterTypes();
                if (pt.length == 1
                        && pt[0].isAssignableFrom(
                                HashMap.class)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** v1013: 克隆模板捕获——在注册表里原生工
     *  具的执行方法（c/2 参、b/3 参，末参是
     *  Continuation）上挂观察钩：原样放行，若
     *  返回值是形状合格的真结果对象就留作模板
     *  （只留第一个）。挂不上/偷不到都不影响构
     *  造器路线——克隆只是最优先的一条。 */
    private static void installResultCapture(
            Map<?, ?> reg) {
        if (resultCaptureInstalled
                || resultTemplate != null) {
            return;
        }
        final XposedModule module = moduleRef;
        if (module == null || reg == null) {
            return;
        }
        try {
            List<Object> values;
            synchronized (reg) {
                values = new ArrayList<>(
                        reg.values());
            }
            Set<Class<?>> seen = new HashSet<>();
            int n = 0;
            for (Object v : values) {
                if (v == null || v == toolProxy) {
                    continue;
                }
                Class<?> cls = v.getClass();
                if (cls.getName().contains("$Proxy")
                        || !seen.add(cls)) {
                    continue;
                }
                for (final Method m
                        : cls.getDeclaredMethods()) {
                    String mn = m.getName();
                    Class<?>[] pt =
                            m.getParameterTypes();
                    boolean execShape =
                            (("c".equals(mn)
                                    && pt.length == 2)
                            || ("b".equals(mn)
                                    && pt.length == 3))
                            && pt.length > 0
                            && "kotlin.coroutines.Continuation"
                                    .equals(pt[pt.length
                                            - 1].getName());
                    if (!execShape) {
                        continue;
                    }
                    try {
                        module.hook(m).intercept(
                                new XposedInterface
                                        .Hooker() {
                                    @Override
                                    public Object intercept(
                                            XposedInterface
                                                    .Chain chain)
                                            throws Throwable {
                                        Object r =
                                                chain.proceed();
                                        if (r != null
                                                && resultTemplate
                                                        == null
                                                && isResultClassShape(
                                                        r.getClass())) {
                                            resultTemplate =
                                                    r;
                                            SwapLog.i(
                                                    "ROBOT-TOOL"
                                                    + " result"
                                                    + " template"
                                                    + " captured:"
                                                    + " "
                                                    + r.getClass()
                                                            .getName()
                                                    + " (clone"
                                                    + " route"
                                                    + " armed)");
                                        }
                                        return r;
                                    }
                                });
                        n++;
                    } catch (Throwable ignored) {
                    }
                }
            }
            resultCaptureInstalled = true;
            SwapLog.i("ROBOT-TOOL result capture:"
                    + " hooks installed on " + n
                    + " native exec methods");
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL result capture"
                    + " install failed: "
                    + chain(t));
        }
    }

    /** 形状扫描候选的排序分：第三字段 Map（元
     *  数据槽）+2、带前导 mask 序列化构造 +1。 */
    private static int resultRank(Class<?> c) {
        int rank = 0;
        try {
            List<Field> fs = instanceFields(c);
            if (fs.size() >= 3
                    && Map.class.isAssignableFrom(
                            fs.get(2).getType())) {
                rank += 2;
            }
            for (Constructor<?> ct
                    : c.getDeclaredConstructors()) {
                Class<?>[] pt = ct.getParameterTypes();
                if (pt.length >= 3
                        && pt[0] == int.class
                        && pt[1] == boolean.class
                        && pt[2] == String.class) {
                    rank += 1;
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        return rank;
    }

    private static Object proxy() {
        if (toolProxy != null) {
            return toolProxy;
        }
        long now = System.currentTimeMillis();
        if (now < createRetryNotBefore) {
            return null;
        }
        try {
            Class<?> u = resolveUClass();
            if (u == null) {
                // v967: U 还没解析出来 = 证据未到
                // （注册表未定位、本名被洗牌复用待
                // 形状解析），是等待态不是失败——
                // 不记账、不退避；注册表一落位，
                // signalRegistrationRetry 会立刻唤
                // 醒补登。
                lastCreatePending = true;
                return null;
            }
            lastCreatePending = false;
            logUFormOnce(u);
            Object p;
            if (u.isInterface()) {
                p = Proxy.newProxyInstance(hostCl,
                        new Class<?>[]{u},
                        new ToolHandler());
                SwapLog.i("ROBOT-TOOL proxy created:"
                        + " implements " + u.getName()
                        + " via java Proxy (U is"
                        + " interface)");
            } else {
                // v965/v966: 新版 Aicy 里 U 已不是
                // 接口（真机实锤 IllegalArgument-
                // Exception: U is not an interface），
                // java Proxy 这条路死了，改走类路线
                // （v966 起 = 克隆供体 + 换芯，见
                // createClassToolInstance）。
                p = createClassToolInstance(u);
                if (p == null) {
                    if (lastCreatePending) {
                        // v967: 等待态（没供体）不
                        // 记账、不退避，保持轮询节
                        // 奏等注册表/供体到位。
                        return null;
                    }
                    noteCreateFailure("class route"
                            + " exhausted (see anchor"
                            + " lines above)", now);
                    return null;
                }
            }
            toolProxy = p;
            if (createFailCount > 0) {
                SwapLog.i("ROBOT-TOOL proxy create"
                        + " recovered after "
                        + createFailCount
                        + " failure(s)");
            }
            createFailCount = 0;
            createRetryNotBefore = 0L;
            return p;
        } catch (Throwable t) {
            noteCreateFailure(String.valueOf(t), now);
            return null;
        }
    }

    /** v965: 创建失败记账——前 3 次逐条报，第 4 次
     *  报一条汇总后降频到 30s 一试、其间不再逐条
     *  刷屏；成功即清零（见 proxy()）。注册表已定
     *  位后 insertInto 每轮 poll 都会再试，30s 节
     *  奏下仍会一直试到成功。 */
    private static void noteCreateFailure(
            String reason, long now) {
        createFailCount++;
        if (createFailCount <= 3) {
            SwapLog.i("ROBOT-TOOL proxy create"
                    + " failed: " + reason);
        } else if (createFailCount == 4) {
            SwapLog.i("ROBOT-TOOL proxy create:"
                    + " backing off after repeated"
                    + " failures (last: " + reason
                    + "); retrying every 30s until"
                    + " the tool lands, further"
                    + " failures stay silent");
        }
        if (createFailCount >= 4) {
            createRetryNotBefore = now + 30_000L;
        }
    }

    /** v965: U 的实际形态只自报一次（接口/抽象/
     *  具体类、父类、构造个数、方法清单），下次宿
     *  主再改形态时日志里能直接对账选了哪条路线。 */
    private static void logUFormOnce(Class<?> u) {
        if (uFormLogged) {
            return;
        }
        uFormLogged = true;
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("ROBOT-TOOL anchor: U form = ")
                    .append(u.isInterface()
                            ? "interface" : "class")
                    .append(" abstract=")
                    .append(Modifier.isAbstract(
                            u.getModifiers()))
                    .append(" final=")
                    .append(Modifier.isFinal(
                            u.getModifiers()))
                    .append(" super=")
                    .append(u.getSuperclass() == null
                            ? "-"
                            : u.getSuperclass()
                                    .getName())
                    .append(" ctors=[");
            Constructor<?>[] ctors =
                    u.getDeclaredConstructors();
            for (int i = 0; i < ctors.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(ctors[i]
                        .getParameterTypes().length)
                        .append("arg");
            }
            sb.append("] methods=[");
            Method[] ms = u.getDeclaredMethods();
            for (int i = 0; i < ms.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(ms[i].getName())
                        .append('/')
                        .append(ms[i]
                                .getParameterTypes()
                                .length);
                if (Modifier.isAbstract(
                        ms[i].getModifiers())) {
                    sb.append('A');
                }
            }
            sb.append("]");
            SwapLog.i(sb.toString());
            dumpUStructure(u);
        } catch (Throwable ignored) {
        }
    }

    /** v966: U 结构自报补全（logUFormOnce 之后调
     *  一次）——全部字段（名:类型(final)）+ 最宽构
     *  造的形参类型清单。克隆路线靠这份清单对账。 */
    private static void dumpUStructure(Class<?> u) {
        try {
            StringBuilder fb = new StringBuilder(
                    "ROBOT-TOOL anchor: U fields = [");
            List<Field> fs = instanceFields(u);
            for (int i = 0; i < fs.size(); i++) {
                Field f = fs.get(i);
                if (i > 0) {
                    fb.append(", ");
                }
                fb.append(f.getName()).append(':')
                        .append(f.getType()
                                .getSimpleName());
                if (Modifier.isFinal(
                        f.getModifiers())) {
                    fb.append("(final)");
                }
            }
            fb.append("]");
            SwapLog.i(fb.toString());
            Constructor<?> widest = null;
            for (Constructor<?> c
                    : u.getDeclaredConstructors()) {
                if (widest == null
                        || c.getParameterTypes().length
                                > widest
                                        .getParameterTypes()
                                        .length) {
                    widest = c;
                }
            }
            if (widest != null) {
                Class<?>[] pt =
                        widest.getParameterTypes();
                StringBuilder cb = new StringBuilder(
                        "ROBOT-TOOL anchor: U ctor("
                                + pt.length
                                + ") params = [");
                for (int i = 0; i < pt.length; i++) {
                    if (i > 0) {
                        cb.append(", ");
                    }
                    cb.append(pt[i].getName());
                }
                cb.append("]");
                SwapLog.i(cb.toString());
            }
        } catch (Throwable ignored) {
        }
    }

    /** 在已定位注册表里找一个宿主自有工具实例当
     *  克隆供体：值非空、键不是本工具、类是 U 或其
     *  子类。返回 {实例, 注册表键} 或 null。 */
    private static Object[] findDonor(Class<?> u) {
        // v967: 已知注册表图全扫（监视图 + 目录
        // 图），不再只盯一张——供体在哪张图里都行。
        for (Map<?, ?> reg : registryMaps()) {
            try {
                for (Map.Entry<?, ?> e
                        : reg.entrySet()) {
                    if (TOOL_NAME.equals(e.getKey())) {
                        continue;
                    }
                    Object v = e.getValue();
                    if (v != null && u.isAssignableFrom(
                            v.getClass())) {
                        return new Object[]{v,
                                String.valueOf(
                                        e.getKey())};
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object readField(Object obj,
            Field f) {
        try {
            f.setAccessible(true);
            return f.get(obj);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v966: 供体字段值形态自报（只报一次）——哪
     *  个字段是工具名（值 == 注册表键）、哪个是定
     *  义、哪个像 handler（接口型/SAM/lambda），
     *  全靠这份 dump 对账。 */
    private static void dumpDonorOnce(Object donor,
            String donorKey) {
        if (donorDumped) {
            return;
        }
        donorDumped = true;
        try {
            SwapLog.i("ROBOT-TOOL anchor: donor key="
                    + donorKey + " class="
                    + donor.getClass().getName());
            for (Field f : instanceFields(
                    donor.getClass())) {
                SwapLog.i("ROBOT-TOOL anchor: donor"
                        + " field " + f.getName()
                        + ":" + f.getType().getName()
                        + " = " + describeValue(
                                readField(donor, f), f));
            }
        } catch (Throwable ignored) {
        }
    }

    private static String describeValue(Object v,
            Field f) {
        if (v == null) {
            return "null";
        }
        if (v instanceof String) {
            return "String \"" + trunc((String) v, 60)
                    + "\"";
        }
        if (v instanceof Map) {
            return v.getClass().getSimpleName()
                    + "(map size="
                    + ((Map<?, ?>) v).size() + ")";
        }
        if (v instanceof java.util.Collection) {
            return v.getClass().getSimpleName()
                    + "(size="
                    + ((java.util.Collection<?>) v)
                            .size() + ")";
        }
        Class<?> vc = v.getClass();
        String extra = "";
        if (f != null && f.getType().isInterface()) {
            extra = " [field type is interface"
                    + samInfo(f.getType()) + "]";
        } else if (vc.isSynthetic()
                || vc.getName().contains("$$Lambda")
                || vc.getName().contains("-$$")) {
            extra = " [lambda/synthetic impl]";
        }
        return vc.getName() + extra;
    }

    private static String samInfo(Class<?> iface) {
        int abs = 0;
        String sig = "";
        try {
            for (Method m : iface.getMethods()) {
                if (Modifier.isAbstract(
                        m.getModifiers())) {
                    abs++;
                    if (sig.isEmpty()) {
                        sig = m.getName() + "/"
                                + m.getParameterTypes()
                                        .length
                                + "->"
                                + m.getReturnType()
                                        .getSimpleName();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return abs == 1 ? ", SAM " + sig
                : ", abstract methods=" + abs;
    }

    private static boolean containsStringValue(
            Object obj, String s) {
        if (obj == null || s == null) {
            return false;
        }
        for (Field f : instanceFields(
                obj.getClass())) {
            if (f.getType() == String.class
                    && s.equals(readField(obj, f))) {
                return true;
            }
        }
        return false;
    }

    /** Unsafe 单例（allocateInstance / 字段偏移写
     *  入共用）。拿不到就 null，全程 fail-open。 */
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

    /** 不跑构造造裸实例（字段随后逐个填满才允
     *  许见人——裸实例本身绝不外泄）。 */
    private static Object allocateRaw(Class<?> target) {
        Object unsafe = unsafeInstance();
        if (unsafe == null) {
            SwapLog.i("ROBOT-TOOL allocateRaw: no"
                    + " Unsafe available for "
                    + target.getName());
            return null;
        }
        try {
            Method alloc = unsafe.getClass().getMethod(
                    "allocateInstance", Class.class);
            return alloc.invoke(unsafe, target);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL allocateRaw failed"
                    + " on " + target.getName() + ": "
                    + t);
            return null;
        }
    }

    /** 写字段：先反射 set（回读验证），不行再走
     *  Unsafe 偏移写（final 字段靠这条）。 */
    private static void writeFieldRaw(Object obj,
            Field f, Object value) {
        try {
            f.setAccessible(true);
            f.set(obj, value);
            Object back = readField(obj, f);
            if (back == value
                    || (value != null
                            && value.equals(back))) {
                return;
            }
        } catch (Throwable ignored) {
        }
        Object unsafe = unsafeInstance();
        if (unsafe == null) {
            return;
        }
        try {
            Method offM = unsafe.getClass().getMethod(
                    "objectFieldOffset", Field.class);
            long off = (Long) offM.invoke(unsafe, f);
            Class<?> t = f.getType();
            Class<?> uc = unsafe.getClass();
            if (t == boolean.class) {
                uc.getMethod("putBoolean", Object.class,
                        long.class, boolean.class)
                        .invoke(unsafe, obj, off,
                                (Boolean) value);
            } else if (t == int.class) {
                uc.getMethod("putInt", Object.class,
                        long.class, int.class)
                        .invoke(unsafe, obj, off,
                                (Integer) value);
            } else if (t == long.class) {
                uc.getMethod("putLong", Object.class,
                        long.class, long.class)
                        .invoke(unsafe, obj, off,
                                (Long) value);
            } else if (t == double.class) {
                uc.getMethod("putDouble", Object.class,
                        long.class, double.class)
                        .invoke(unsafe, obj, off,
                                (Double) value);
            } else if (t == float.class) {
                uc.getMethod("putFloat", Object.class,
                        long.class, float.class)
                        .invoke(unsafe, obj, off,
                                (Float) value);
            } else if (t == short.class) {
                uc.getMethod("putShort", Object.class,
                        long.class, short.class)
                        .invoke(unsafe, obj, off,
                                (Short) value);
            } else if (t == byte.class) {
                uc.getMethod("putByte", Object.class,
                        long.class, byte.class)
                        .invoke(unsafe, obj, off,
                                (Byte) value);
            } else if (t == char.class) {
                uc.getMethod("putChar", Object.class,
                        long.class, char.class)
                        .invoke(unsafe, obj, off,
                                (Character) value);
            } else {
                uc.getMethod("putObject", Object.class,
                        long.class, Object.class)
                        .invoke(unsafe, obj, off, value);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 浅克隆：裸分配 + 逐字段拷贝（字段值形态与
     *  原件完全一致，无空字段）。 */
    private static Object cloneShallow(Object src) {
        Object dst = allocateRaw(src.getClass());
        if (dst == null) {
            return null;
        }
        for (Field f : instanceFields(
                src.getClass())) {
            writeFieldRaw(dst, f, readField(src, f));
        }
        return dst;
    }

    /** v966 类路线（取代 v965 的裸造实例）：以注
     *  册表里一个宿主自有工具实例为供体，逐字段
     *  克隆出字段齐全的副本，再换芯——工具名、说
     *  明、定义对象、执行 handler 换成我们的。
     *  任一关键字段（名/handler）辨认失败、或克
     *  隆后自检不过，宁可不登记（anchor miss 自
     *  报卡点），绝不把空字段实例塞进注册表——
     *  v965 的 Unsafe 裸实例就是这样把 Aicy 在执
     *  行时踩 NPE 弄闪退的（真机 BubbleNotify_41：
     *  registered 75->76 后说完「买鸡蛋」即崩）。 */
    /** v993 第二腿：直造直插——不依赖克隆宿主实
     *  例，按形状直接造一个「宿主工具实现类」的实
     *  例并绑定我们的执行分发。背景：13.0.87 起
     *  注册表迟迟没有可克隆的实例（v992 真机：注
     *  册流程永卡克隆等待态），而工具实现类的形状
     *  是现成的（实现工具接口的具体类，宿主自己就
     *  是 new (String, Map) 之类构造造出来的——
     *  工具定义数据类的 (String, Map) 构造与字段
     *  [Map, String] 是同一套宿主惯例）。
     *
     *  造法（三选一，按证据强度排序）：
     *   A. 优先用宿主自己的无参/少参构造真构造；
     *   B. 构造签名带 (String, Map) 时真构造
     *      （名 + 定义 Map，定义 Map 的内容对齐宿
     *      主工具定义惯例：name/description/
     *      parameters，执行不依赖它——真定义走请
     *      求注入，见 ToolHandler.definition 注释
     *      与 buildC0 同源口径）；
     *   C. 构造都不可用时裸分配 + 逐字段填安全默
     *      认（String 字段填工具名、Map 字段填定
     *      义 Map、其余引用字段留 null 前先过自
     *      检——与 v965 裸实例的区别：本腿造的是
     *      「接口实现类」且每个字段都按类型填满
     *      或经自检确认宿主工具同字段可为 null，
     *      再加身份钩绑定 + 全字段回读自检，全过
     *      才许见人）。
     *  绑定：执行体沿用既有机制——installIdentity-
     *  Hooks 把该实现类全部可钩实例方法挂上身份分
     *  发（this == 本实例才走 SHARED_HANDLER，其
     *  余实例原样放行），与克隆腿的 handler 类钩同
     *  一套。钩不上（0 个方法）= 绑定失败，如实返
     *  回 null 并打 anchor miss，绝不假装注册。
     *  名字回读：getName 形方法经身份钩由
     *  SHARED_HANDLER 回答 TOOL_NAME；实例自身若
     *  有 String 字段恰是宿主工具名槽（构造时已按
     *  名填入），双保险。 */
    private static Object createDirectToolInstance(
            Class<?> u) {
        Class<?> impl = pickDirectImplClass(u);
        if (impl == null) {
            if (!directFailedLogged) {
                directFailedLogged = true;
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " direct route — no concrete"
                        + " host tool impl class in"
                        + " the registry to construct"
                        + " (interface " + u.getName()
                        + "); not registering");
            }
            return null;
        }
        try {
            Object inst = constructDirectInstance(
                    impl);
            if (inst == null) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " direct route cannot"
                        + " construct " + impl.getName()
                        + " (no usable ctor and raw"
                        + " allocation unavailable);"
                        + " not registering");
                return null;
            }
            int hooks = installIdentityHooks(impl,
                    inst);
            if (hooks <= 0) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " direct route binding failed"
                        + " — no hookable instance"
                        + " methods on " + impl.getName()
                        + " to bind our dispatch;"
                        + " not registering");
                return null;
            }
            String bad = selfCheckDirect(inst);
            if (bad != null) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " direct route self-check"
                        + " failed at " + bad
                        + "; not registering");
                return null;
            }
            SwapLog.i("ROBOT-TOOL tool instance"
                    + " created via direct route:"
                    + " impl=" + impl.getName()
                    + " identity hooks x" + hooks
                    + " (no donor to clone — direct"
                    + " construct + bind)");
            return inst;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL anchor miss: direct"
                    + " route error: " + t
                    + "; not registering");
            return null;
        }
    }

    /** v993: 直造腿的实例类选取——注册表值里实现
     *  工具接口 u 的具体类，按「宿主填充顺序」取第
     *  一个可造的（非抽象、有任一构造或可裸分
     *  配）。找不到值时退到 u 本人（u 是具体类且非
     *  参数记录形时）。 */
    private static Class<?> pickDirectImplClass(
            Class<?> u) {
        for (Map<?, ?> reg : registryMaps()) {
            try {
                for (Object v : reg.values()) {
                    if (v == null) {
                        continue;
                    }
                    Class<?> vc = v.getClass();
                    if (u.isAssignableFrom(vc)
                            && !vc.isInterface()
                            && !Modifier.isAbstract(
                                    vc.getModifiers())) {
                        return vc;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (!u.isInterface()
                && !Modifier.isAbstract(
                        u.getModifiers())
                && !isArgumentsRecordShape(u)) {
            return u;
        }
        return null;
    }

    /** v993: 直造一个 impl 实例。优先真构造：
     *  (String, Map) 构造 -> 名 + 定义 Map；
     *  无参构造 -> 直接造。都不可用才裸分配并逐
     *  字段按类型填满（见 fillDirectFields）。 */
    private static Object constructDirectInstance(
            Class<?> impl) {
        Map<String, Object> def = directDefinitionMap();
        for (Constructor<?> ctor
                : impl.getDeclaredConstructors()) {
            Class<?>[] pt = ctor.getParameterTypes();
            if (pt.length == 2
                    && pt[0] == String.class
                    && Map.class.isAssignableFrom(
                            pt[1])) {
                try {
                    ctor.setAccessible(true);
                    return ctor.newInstance(TOOL_NAME,
                            def);
                } catch (Throwable ignored) {
                }
            }
        }
        for (Constructor<?> ctor
                : impl.getDeclaredConstructors()) {
            if (ctor.getParameterTypes().length
                    == 0) {
                try {
                    ctor.setAccessible(true);
                    return ctor.newInstance();
                } catch (Throwable ignored) {
                }
            }
        }
        Object raw = allocateRaw(impl);
        if (raw == null) {
            return null;
        }
        fillDirectFields(raw, def);
        return raw;
    }

    /** v993: 工具定义 Map（直造腿给 (String, Map)
     *  构造与 Map 字段的入参）。键名对齐宿主/模型
     *  侧工具定义惯例；执行与真定义不依赖这张图
     *  （真定义走请求层注入），它只保证实例字段形
     *  态完整、宿主按定义 Map 读工具时不空转。 */
    private static Map<String, Object>
            directDefinitionMap() {
        Map<String, Object> def =
                new LinkedHashMap<>();
        def.put("name", TOOL_NAME);
        def.put("description", DESCRIPTION);
        Map<String, Object> params =
                new LinkedHashMap<>();
        params.put("type", "object");
        Map<String, Object> props =
                new LinkedHashMap<>();
        Map<String, Object> ins =
                new LinkedHashMap<>();
        ins.put("type", "string");
        ins.put("description",
                "要让任务机器人在目标应用里完成的"
                + "完整任务，一整句话说清。");
        props.put("instruction", ins);
        Map<String, Object> app =
                new LinkedHashMap<>();
        app.put("type", "string");
        app.put("description",
                "要在哪个应用里操作（应用名）。");
        props.put("app", app);
        params.put("properties", props);
        def.put("parameters", params);
        return def;
    }

    /** v993: 裸分配实例的逐字段填充——每个实例字
     *  段按类型给「宿主工具同类字段会有的值」：
     *  String -> 工具名（名槽）或说明（其余按位
     *  置尽力）、Map -> 定义 Map、List/Set -> 空
     *  集合、boolean -> false、数值 -> 0、其余引
     *  用型 -> null（自检会核：宿主真工具同名字段
     *  为 null 才放行）。 */
    private static void fillDirectFields(Object inst,
            Map<String, Object> def) {
        boolean nameUsed = false;
        for (Field f : instanceFields(
                inst.getClass())) {
            Class<?> t = f.getType();
            Object v;
            if (t == String.class) {
                v = nameUsed ? DESCRIPTION
                        : TOOL_NAME;
                nameUsed = true;
            } else if (Map.class.isAssignableFrom(t)) {
                v = def;
            } else if (List.class.isAssignableFrom(t)) {
                v = new ArrayList<>();
            } else if (java.util.Set.class
                    .isAssignableFrom(t)) {
                v = new java.util.LinkedHashSet<>();
            } else if (t == boolean.class) {
                v = Boolean.FALSE;
            } else if (t == int.class) {
                v = 0;
            } else if (t == long.class) {
                v = 0L;
            } else if (t == double.class) {
                v = 0d;
            } else if (t == float.class) {
                v = 0f;
            } else {
                v = null;
            }
            if (v != null) {
                writeFieldRaw(inst, f, v);
            }
        }
    }

    /** v993: 直造实例登记前自检（与克隆腿同一红
     *  线：登记成功 != 可用）：字段回读——构造/填
     *  充时给了非空值的字段，实例上不许回读为
     *  null；String 字段里必须有一个恰等于工具
     *  名（名槽在位）。全过返回 null，否则返回卡
     *  点说明。 */
    private static String selfCheckDirect(
            Object inst) {
        boolean nameSeen = false;
        for (Field f : instanceFields(
                inst.getClass())) {
            Object v = readField(inst, f);
            if (f.getType() == String.class
                    && TOOL_NAME.equals(v)) {
                nameSeen = true;
            }
            if (Map.class.isAssignableFrom(
                    f.getType()) && v == null) {
                return "Map field " + f.getName()
                        + " readback null";
            }
        }
        if (!nameSeen) {
            // 名可能只活在定义 Map 里（构造把名存
            // 进 Map 字段而非 String 字段）——定义
            // Map 在位且含工具名也算名槽在位。
            for (Field f : instanceFields(
                    inst.getClass())) {
                Object v = readField(inst, f);
                if (v instanceof Map
                        && TOOL_NAME.equals(
                                ((Map<?, ?>) v)
                                        .get("name"))) {
                    nameSeen = true;
                    break;
                }
            }
        }
        if (!nameSeen) {
            return "tool name not readable on the"
                    + " instance (no String field and"
                    + " no definition Map carries it)";
        }
        return null;
    }

    private static Object createClassToolInstance(
            Class<?> u) {
        Object[] d = findDonor(u);
        if (d == null) {
            // v967: 没供体 = 等待态（注册表未定位、
            // 或真工具还没灌进注册表），不是失败：
            // 置 lastCreatePending 让 proxy() 不记
            // 账、不退避，保持 2.5s 轮询节奏等供体
            // 出现；自报只在状态变化时打一次
            // （donorWaitLogged，注册表落位时由
            // signalRegistrationRetry 复位）。v966
            // 就是把这条当失败连记 4 次、抢在注册
            // 表定位（03:36:05）之前（03:35:52）
            // 退避到了 30s，定位后又没人补登。
            // v993: 克隆腿没供体时先走第二腿（直
            // 造直插）——v992 的死局正是注册表里
            // 迟迟没有「U 的实例」可克隆（解析出
            // 的 U 一度还是参数记录类），克隆腿永
            // 卡等待。直造腿按形状造实现类实例 +
            // 身份钩绑定，成了就不必等供体。
            Object direct = createDirectToolInstance(
                    u);
            if (direct != null) {
                lastCreatePending = false;
                return direct;
            }
            lastCreatePending = true;
            if (!donorWaitLogged) {
                donorWaitLogged = true;
                SwapLog.i("ROBOT-TOOL anchor miss: U"
                        + " is a class but no host"
                        + " tool instance is in the"
                        + " registry to clone yet;"
                        + " waiting state, not a"
                        + " failure");
            }
            return null;
        }
        lastCreatePending = false;
        Object donor = d[0];
        String donorKey = (String) d[1];
        dumpDonorOnce(donor, donorKey);
        try {
            return buildCloneTool(donor, donorKey);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL anchor miss: clone"
                    + " route error: " + t
                    + "; not registering");
            return null;
        }
    }

    private static Object buildCloneTool(Object donor,
            String donorKey) {
        List<Field> fields = instanceFields(
                donor.getClass());

        // ---- 辨认字段（全在供体真值上认） ----
        Field nameField = null;
        Field descField = null;
        Field defField = null;
        Field handlerField = null;
        Object defValue = null;
        // 名（形态 A）：值恰等于供体注册表键的
        // String 字段——键就是宿主给工具的身份证。
        for (Field f : fields) {
            if (f.getType() == String.class
                    && donorKey.equals(
                            readField(donor, f))) {
                nameField = f;
                break;
            }
        }
        // 定义对象（形态 B）：某个对象字段里装着
        // 工具名（名在定义对象内层）。
        for (Field f : fields) {
            Class<?> t = f.getType();
            if (t.isPrimitive() || t == String.class
                    || t.isEnum() || t.isArray()
                    || Map.class.isAssignableFrom(t)
                    || java.util.Collection.class
                            .isAssignableFrom(t)) {
                continue;
            }
            Object v = readField(donor, f);
            if (v != null && containsStringValue(v,
                    donorKey)) {
                defField = f;
                defValue = v;
                break;
            }
        }
        if (nameField == null && defField == null) {
            SwapLog.i("ROBOT-TOOL anchor miss: clone"
                    + " route stuck at NAME field —"
                    + " no String field equals donor"
                    + " key \"" + donorKey + "\" and"
                    + " no object field contains it"
                    + " (see donor field dump above);"
                    + " not registering");
            return null;
        }
        // 说明：名之外的最长 String 字段（尽力而
        // 为，认不出不致命——真定义走请求注入）。
        if (nameField != null) {
            int best = -1;
            for (Field f : fields) {
                if (f == nameField
                        || f.getType() != String.class) {
                    continue;
                }
                Object v = readField(donor, f);
                if (v instanceof String
                        && ((String) v).length()
                                > best) {
                    best = ((String) v).length();
                    descField = f;
                }
            }
        }
        // handler 候选：未被认领的对象型字段里，
        // 类型是接口 / Function 型 / 抽象类 / 宿
        // 主 tool 包类，或值是 lambda 合成类。
        List<Field> handlerCands = new ArrayList<>();
        List<Field> restObjects = new ArrayList<>();
        for (Field f : fields) {
            if (f == nameField || f == descField
                    || f == defField) {
                continue;
            }
            Class<?> t = f.getType();
            if (t.isPrimitive() || t == String.class
                    || t.isEnum() || t.isArray()
                    || Map.class.isAssignableFrom(t)
                    || java.util.Collection.class
                            .isAssignableFrom(t)) {
                continue;
            }
            restObjects.add(f);
            Object v = readField(donor, f);
            boolean hit = t.isInterface()
                    || t.getName().startsWith(
                            "kotlin.jvm.functions.")
                    || t.getName().contains("Function")
                    || Modifier.isAbstract(
                            t.getModifiers())
                    || t.getName().startsWith(TOOL_PKG)
                    || (v != null
                            && (v.getClass()
                                    .isSynthetic()
                                    || v.getClass()
                                            .getName()
                                            .contains(
                                                    "$$Lambda")
                                    || v.getClass()
                                            .getName()
                                            .startsWith(
                                                    TOOL_PKG)));
            if (hit) {
                handlerCands.add(f);
            }
        }
        boolean handlerGuessed = false;
        if (handlerCands.isEmpty()
                && restObjects.size() == 1) {
            handlerCands.add(restObjects.get(0));
            handlerGuessed = true;
        }
        if (handlerCands.isEmpty()) {
            SwapLog.i("ROBOT-TOOL anchor miss: clone"
                    + " route stuck at HANDLER field"
                    + " — no interface/lambda/host-"
                    + " package object field on the"
                    + " donor (see donor field dump"
                    + " above); not registering");
            return null;
        }
        // 优先 SAM 接口型，其次任意接口型。
        Field samPick = null;
        Field ifacePick = null;
        for (Field f : handlerCands) {
            if (!f.getType().isInterface()) {
                continue;
            }
            if (ifacePick == null) {
                ifacePick = f;
            }
            int abs = 0;
            for (Method m : f.getType()
                    .getMethods()) {
                if (Modifier.isAbstract(
                        m.getModifiers())) {
                    abs++;
                }
            }
            if (abs == 1) {
                samPick = f;
                break;
            }
        }
        handlerField = samPick != null ? samPick
                : (ifacePick != null ? ifacePick
                        : handlerCands.get(0));

        // ---- 克隆供体（逐字段拷贝，无空字段） ----
        Object clone = allocateRaw(donor.getClass());
        if (clone == null) {
            SwapLog.i("ROBOT-TOOL anchor miss: clone"
                    + " route cannot allocate a clone"
                    + " of " + donor.getClass()
                            .getName()
                    + "; not registering");
            return null;
        }
        for (Field f : fields) {
            writeFieldRaw(clone, f,
                    readField(donor, f));
        }

        // ---- 换芯 1：handler ----
        Object donorHandler = readField(donor,
                handlerField);
        Object ourHandler;
        String handlerVia;
        if (handlerField.getType().isInterface()) {
            try {
                ourHandler = Proxy.newProxyInstance(
                        hostCl,
                        new Class<?>[]{
                                handlerField.getType()},
                        new HandlerDispatch());
                handlerVia = "proxy of "
                        + handlerField.getType()
                                .getName();
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " clone route stuck at"
                        + " HANDLER field — cannot"
                        + " proxy handler interface "
                        + handlerField.getType()
                                .getName() + ": " + t
                        + "; not registering");
                return null;
            }
        } else {
            Class<?> hc = donorHandler != null
                    ? donorHandler.getClass()
                    : handlerField.getType();
            if (donorHandler == null
                    && Modifier.isAbstract(
                            hc.getModifiers())) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " clone route stuck at"
                        + " HANDLER field — field type "
                        + hc.getName() + " is abstract"
                        + " and the donor's value is"
                        + " null, no concrete handler"
                        + " class to clone; not"
                        + " registering");
                return null;
            }
            ourHandler = allocateRaw(hc);
            if (ourHandler == null) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " clone route stuck at"
                        + " HANDLER field — cannot"
                        + " allocate handler class "
                        + hc.getName()
                        + "; not registering");
                return null;
            }
            int hooks = installIdentityHooks(hc,
                    ourHandler);
            if (hooks <= 0) {
                SwapLog.i("ROBOT-TOOL anchor miss:"
                        + " clone route stuck at"
                        + " HANDLER field — handler"
                        + " class " + hc.getName()
                        + " has no hookable instance"
                        + " methods; not registering");
                return null;
            }
            handlerVia = "identity hooks x" + hooks
                    + " on " + hc.getName();
        }
        if (handlerGuessed) {
            handlerVia += " (sole remaining object"
                    + " field — guessed)";
        }
        writeFieldRaw(clone, handlerField, ourHandler);

        // ---- 换芯 2：名/说明/定义 ----
        if (nameField != null) {
            writeFieldRaw(clone, nameField, TOOL_NAME);
            if (descField != null) {
                writeFieldRaw(clone, descField,
                        DESCRIPTION);
            }
        }
        String defNote = "-";
        if (defField != null && defValue != null) {
            Object defClone = cloneShallow(defValue);
            if (defClone != null) {
                rewriteDefStrings(defClone);
                writeFieldRaw(clone, defField,
                        defClone);
                defNote = defField.getName()
                        + " (cloned + name/desc"
                        + " rewritten)";
            } else {
                defNote = defField.getName()
                        + " (clone failed — donor def"
                        + " object kept; model-facing"
                        + " definition still comes"
                        + " from request injection)";
            }
        }

        // ---- 登记前自检（核心字段任一不过就不
        // 插入——v965 的教训：登记成功 != 可用） ----
        String bad = selfCheckClone(donor, clone,
                fields, nameField, defField,
                handlerField, ourHandler);
        if (bad != null) {
            SwapLog.i("ROBOT-TOOL anchor miss: clone"
                    + " self-check failed at " + bad
                    + "; not registering");
            return null;
        }
        SwapLog.i("ROBOT-TOOL tool instance created"
                + " via clone route: donor=" + donorKey
                + "/" + donor.getClass().getSimpleName()
                + " nameField="
                + (nameField == null ? "(in def)"
                        : nameField.getName())
                + " defField=" + defNote
                + " handlerField="
                + handlerField.getName() + ":"
                + handlerField.getType().getSimpleName()
                + " via " + handlerVia
                + " fields=" + fields.size());
        return clone;
    }

    /** 克隆自检：供体非空的字段克隆后不许为空；
     *  名回读必须是本工具名；handler 回读必须是
     *  我们换上的那个对象。任一不过返回卡点说
     *  明，全过返回 null。 */
    private static String selfCheckClone(Object donor,
            Object clone, List<Field> fields,
            Field nameField, Field defField,
            Field handlerField, Object ourHandler) {
        for (Field f : fields) {
            Object dv = readField(donor, f);
            if (dv != null
                    && readField(clone, f) == null) {
                return "field " + f.getName()
                        + " (donor non-null, clone"
                        + " null)";
            }
        }
        if (nameField != null
                && !TOOL_NAME.equals(
                        readField(clone, nameField))) {
            return "name field " + nameField.getName()
                    + " readback";
        }
        if (readField(clone, handlerField)
                != ourHandler) {
            return "handler field "
                    + handlerField.getName()
                    + " readback";
        }
        if (nameField == null && defField != null) {
            Object def = readField(clone, defField);
            if (def == null || !containsStringValue(
                    def, TOOL_NAME)) {
                return "definition name readback"
                        + " (field "
                        + defField.getName() + ")";
            }
        }
        return null;
    }

    /** v966: handler 字段是接口时的执行分发——
     *  方法被宿主调用时：带 Map 参 -> 既有执行链
     *  execute()（JSON 字符串参尝试解析成 Map）；
     *  无参且返回定义形 -> definition()；其余按
     *  返回类型给安全默认值。全程记一行调用自报，
     *  宿主到底怎么调它，日志说了算。 */
    private static final class HandlerDispatch
            implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method m,
                Object[] args) throws Throwable {
            String name = m.getName();
            Class<?> rt = m.getReturnType();
            if ("toString".equals(name)) {
                return "RobotToolHandler{"
                        + TOOL_NAME + "}";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return args != null && args.length == 1
                        && args[0] == proxy;
            }
            SwapLog.i("ROBOT-TOOL handler-field call: "
                    + m.getDeclaringClass()
                            .getSimpleName()
                    + "." + name + "/"
                    + (args == null ? 0 : args.length)
                    + " -> "
                    + (rt == null ? "?"
                            : rt.getSimpleName()));
            try {
                if (args != null) {
                    for (Object a : args) {
                        Map<String, Object> map = null;
                        if (a instanceof Map) {
                            map = asMap(a);
                        } else if (a instanceof String
                                && ((String) a).trim()
                                        .startsWith("{")) {
                            map = parseJsonArgs(
                                    (String) a);
                        }
                        if (map != null) {
                            Object r = execute(map);
                            return coerceHandlerResult(
                                    r, rt);
                        }
                    }
                }
                if ((args == null || args.length == 0)
                        && rt != null
                        && !rt.isPrimitive()
                        && rt != String.class
                        && hasDefinitionCtorShape(rt)) {
                    Object def = definition();
                    if (def != null) {
                        return def;
                    }
                }
                if (rt == String.class) {
                    return TOOL_NAME;
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL handler-field"
                        + " error on " + name + ": " + t);
                try {
                    return coerceHandlerResult(
                            buildC0(false,
                                    "dispatch_task_robot"
                                    + " 执行异常：" + t),
                            rt);
                } catch (Throwable ignored) {
                }
            }
            return defaultFor(rt);
        }
    }

    private static Map<String, Object> parseJsonArgs(
            String s) {
        try {
            JSONObject o = new JSONObject(s);
            Map<String, Object> out = new HashMap<>();
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = o.opt(k);
                if (v != null) {
                    out.put(k, v);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** execute() 产出的结果对象按 handler 方法的
     *  返回类型收口：同型直回；要 String 就抽结
     *  果文本字段；其余给安全默认值。 */
    private static Object coerceHandlerResult(
            Object r, Class<?> rt) {
        if (rt == null || rt == void.class
                || rt == Void.class) {
            return null;
        }
        if (r != null && rt.isInstance(r)) {
            return r;
        }
        if (rt == String.class) {
            return r == null ? null
                    : extractResultText(r);
        }
        if (r != null) {
            SwapLog.i("ROBOT-TOOL handler-field:"
                    + " result type "
                    + r.getClass().getName()
                    + " does not match SAM return "
                    + rt.getName()
                    + ", returning default");
        }
        return defaultFor(rt);
    }

    private static String extractResultText(
            Object resultObj) {
        try {
            Field b = findField(
                    resultObj.getClass(), "b");
            if (b != null
                    && b.getType() == String.class) {
                Object v = readField(resultObj, b);
                if (v instanceof String) {
                    return (String) v;
                }
            }
            for (Field f : instanceFields(
                    resultObj.getClass())) {
                if (f.getType() == String.class) {
                    Object v = readField(resultObj, f);
                    if (v instanceof String) {
                        return (String) v;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return String.valueOf(resultObj);
    }

    /** v965 身份钩：把目标类层级（供体类 -> ... ->
     *  U）每个可钩的实例方法都挂上分发——this 是
     *  我们的工具实例时走既有 ToolHandler（名字分
     *  发 + v963 签名形状分发，一字未改），其余实
     *  例（供体类本尊的工具们）原样放行。每类只装
     *  一次；我们的实例终身只有一个（toolProxy 缓
     *  存），钩里捕获的就是它。 */
    private static int installIdentityHooks(
            final Class<?> target,
            final Object inst) {
        if (!identityHookedClasses.add(
                target.getName())) {
            return 0;
        }
        final XposedModule module = moduleRef;
        if (module == null) {
            return 0;
        }
        Map<String, Method> bySig =
                new LinkedHashMap<>();
        for (Class<?> k = target; k != null
                && k != Object.class;
                k = k.getSuperclass()) {
            for (Method m
                    : k.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (Modifier.isStatic(mod)
                        || Modifier.isAbstract(mod)
                        || Modifier.isFinal(mod)
                        || Modifier.isNative(mod)
                        || m.isSynthetic()
                        || m.isBridge()) {
                    continue;
                }
                String sig = m.getName() + Arrays
                        .toString(
                                m.getParameterTypes());
                if (!bySig.containsKey(sig)) {
                    bySig.put(sig, m);
                }
            }
        }
        int hooked = 0;
        for (final Method m : bySig.values()) {
            try {
                module.hook(m).intercept(
                        new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(
                                    XposedInterface
                                            .Chain chain)
                                    throws Throwable {
                                if (chain
                                        .getThisObject()
                                        == inst) {
                                    try {
                                        return SHARED_HANDLER
                                                .invoke(
                                                        inst,
                                                        m,
                                                        chain.getArgs()
                                                                .toArray());
                                    } catch (
                                            Throwable t) {
                                        SwapLog.i(
                                                "ROBOT-TOOL"
                                                        + " class-route"
                                                        + " handler"
                                                        + " error on "
                                                        + m.getName()
                                                        + ": "
                                                        + t);
                                        return defaultFor(
                                                m.getReturnType());
                                    }
                                }
                                return chain.proceed();
                            }
                        });
                hooked++;
            } catch (Throwable ignored) {
            }
        }
        return hooked;
    }

    // --------------------------------------------------
    // 工具对象（U 接口的 Proxy）
    // --------------------------------------------------

    private static final class ToolHandler
            implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method m,
                Object[] args) throws Throwable {
            String name = m.getName();
            Class<?> rt = m.getReturnType();
            try {
                if ("b".equals(name)
                        && args != null
                        && args.length == 3) {
                    noteResultClass(rt);
                    return execute(asMap(args[1]));
                }
                if ("c".equals(name)
                        && args != null
                        && args.length == 2) {
                    noteResultClass(rt);
                    return execute(asMap(args[0]));
                }
                if ("getName".equals(name)) {
                    return TOOL_NAME;
                }
                if ("getDescription".equals(name)) {
                    return DESCRIPTION;
                }
                if ("i".equals(name)
                        && (args == null
                                || args.length == 0)) {
                    return definition();
                }
                if ("a".equals(name)) {
                    return "";
                }
                if ("g".equals(name)) {
                    return DESCRIPTION;
                }
                if ("toString".equals(name)) {
                    return "RobotToolProxy{"
                            + TOOL_NAME + "}";
                }
                if ("hashCode".equals(name)) {
                    return System.identityHashCode(
                            proxy);
                }
                if ("equals".equals(name)) {
                    return args != null
                            && args.length == 1
                            && args[0] == proxy;
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL handler error on "
                        + name + ": " + t);
                if ("b".equals(name) || "c".equals(name)) {
                    return buildC0(false,
                            "dispatch_task_robot 执行"
                            + "异常：" + t);
                }
            }
            // v963 形状分发兜底：U 的方法名漂移、名
            // 字全没对上时，按签名认——带 Map 参且
            // 返回结果形（声明 boolean+String 字段
            // 的类）的是执行；无参且返回定义形（>=
            // 10 参 mask 构造、2/3 参 String）的
            // 是定义。其余仍走 defaultFor。
            try {
                if (args != null && rt != null
                        && !rt.isPrimitive()
                        && rt != String.class
                        && rt != void.class
                        && !Map.class.isAssignableFrom(rt)
                        && !java.util.Collection.class
                                .isAssignableFrom(rt)
                        && declaresBoolString(rt)) {
                    for (Object a : args) {
                        if (a instanceof Map) {
                            noteResultClass(rt);
                            SwapLog.i("ROBOT-TOOL"
                                    + " handler: execute"
                                    + " via signature"
                                    + " shape (method "
                                    + name + ")");
                            return execute(asMap(a));
                        }
                    }
                }
                if ((args == null || args.length == 0)
                        && rt != null
                        && !rt.isPrimitive()
                        && rt != String.class
                        && hasDefinitionCtorShape(rt)) {
                    SwapLog.i("ROBOT-TOOL handler:"
                            + " definition via"
                            + " signature shape (method "
                            + name + ")");
                    return definition();
                }
            } catch (Throwable t) {
                SwapLog.i("ROBOT-TOOL handler shape"
                        + " dispatch error on " + name
                        + ": " + t);
                return buildC0(false,
                        "dispatch_task_robot 执行异常："
                        + t);
            }
            return defaultFor(rt);
        }
    }

    private static Object defaultFor(Class<?> rt) {
        if (rt == void.class || rt == Void.class) {
            return null;
        }
        if (rt == boolean.class
                || rt == Boolean.class) {
            return Boolean.FALSE;
        }
        if (rt == String.class
                || CharSequence.class
                        .isAssignableFrom(rt)) {
            return null;
        }
        if (List.class.isAssignableFrom(rt)) {
            return Collections.emptyList();
        }
        if (java.util.Set.class.isAssignableFrom(rt)) {
            return Collections.emptySet();
        }
        if (Map.class.isAssignableFrom(rt)) {
            return Collections.emptyMap();
        }
        if (rt.isPrimitive()) {
            return 0;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(
            Object o) {
        if (o instanceof Map) {
            return (Map<String, Object>) o;
        }
        return new HashMap<>();
    }

    // --------------------------------------------------
    // 执行：解析应用 -> 派发广播 -> 等 ACK
    // --------------------------------------------------

    private static final class AckSlot {
        final CountDownLatch latch =
                new CountDownLatch(1);
        volatile Boolean ok;
        volatile String msg;
    }

    private static void ensureAckReceiver() {
        if (ackReceiverReady || appCtx == null) {
            return;
        }
        try {
            HandlerThread ht = new HandlerThread(
                    "robottool-ack");
            ht.start();
            Handler handler = new Handler(
                    ht.getLooper());
            BroadcastReceiver receiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context c,
                        Intent intent) {
                    if (!ACTION_ROBOT_ACK.equals(
                            intent.getAction())) {
                        return;
                    }
                    String taskId = intent
                            .getStringExtra("task_id");
                    if (taskId == null) {
                        return;
                    }
                    AckSlot slot = pendingAcks
                            .get(taskId);
                    if (slot == null) {
                        return;
                    }
                    slot.ok = intent.getBooleanExtra(
                            "ok", false);
                    slot.msg = intent.getStringExtra(
                            "msg");
                    slot.latch.countDown();
                }
            };
            IntentFilter filter =
                    new IntentFilter(ACTION_ROBOT_ACK);
            boolean ok = false;
            try {
                // 带 handler 的 flags 变体：ACK 必须能
                // 在工具线程阻塞等锁时送达（探针
                // v0.62 主线程教训）。
                appCtx.registerReceiver(receiver,
                        filter, null, handler,
                        Context.RECEIVER_EXPORTED);
                ok = true;
            } catch (Throwable t) {
                try {
                    appCtx.registerReceiver(receiver,
                            filter, null, handler);
                    ok = true;
                } catch (Throwable t2) {
                    SwapLog.i("ROBOT-TOOL ack receiver"
                            + " register failed: "
                            + t2);
                }
            }
            ackReceiverReady = ok;
            if (ok) {
                SwapLog.i("ROBOT-TOOL ack receiver"
                        + " registered (action="
                        + ACTION_ROBOT_ACK
                        + ", on HandlerThread)");
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL ack receiver setup"
                    + " failed: " + t);
        }
    }

    static Object execute(Map<String, Object> args) {
        String instruction = strArg(args,
                "instruction", "task", "query");
        String app = strArg(args, "app", "app_name",
                "package", "package_name");
        SwapLog.i("ROBOT-TOOL call: instruction="
                + trunc(instruction, 200)
                + " app=" + trunc(app, 80)
                + " args=" + trunc(String.valueOf(
                        args), 300));
        try {
            if (instruction == null
                    || instruction.length() == 0) {
                return result(false,
                        "派发失败：instruction 为空。"
                        + "请把要让机器人在应用里完成"
                        + "的完整任务写进 instruction"
                        + " 后重试。");
            }
            Context ctx = appCtx;
            if (ctx == null) {
                return result(false,
                        "派发失败：模块尚未拿到 Aicy"
                        + " 的应用上下文，无法发送派发"
                        + "广播。");
            }
            String[] resolved = resolveApp(ctx, app,
                    instruction);
            String pkg = resolved[0];
            String label = resolved[1];
            if (pkg == null) {
                return result(false,
                        "派发失败：没能确定要操作"
                        + "的应用（app="
                        + (app == null ? "空" : app)
                        + "）。请在 app 里写明应用名"
                        + "，或让用户先确认要在哪个"
                        + "应用里操作。");
            }
            // v1013 保险丝（防次生灾害复发，非根
            // 因修复——根因在 buildC0 回 null）：
            // 同 pkg+instruction 在 3 秒内重复调
            // 用、且上次已受理成功，多半是上游没
            // 认到上次结果在重试；不再二次派发，
            // 回同一份成功结果。上次失败的不拦，
            // 正当重试照常放行。
            String fKey = pkg + "\n" + instruction;
            if (fKey.equals(fuseKey)
                    && System.currentTimeMillis()
                            - fuseAt < 3_000L
                    && fuseText != null) {
                SwapLog.i("ROBOT-TOOL fuse:"
                        + " duplicate call within"
                        + " 3s suppressed (already"
                        + " dispatched ok): "
                        + trunc(instruction, 120));
                return result(true, fuseText);
            }
            ensureAckReceiver();
            String taskId = "rt"
                    + System.currentTimeMillis()
                    + "-" + taskSeq.incrementAndGet();
            AckSlot slot = new AckSlot();
            pendingAcks.put(taskId, slot);
            try {
                Intent intent = new Intent(
                        ACTION_ROBOT_DISPATCH);
                intent.setPackage(
                        "com.flyme.sceneengine");
                intent.putExtra("instruction",
                        instruction);
                intent.putExtra("package_name", pkg);
                intent.putExtra("title",
                        label != null ? label : "");
                intent.putExtra("task_id", taskId);
                ctx.sendBroadcast(intent);
                SwapLog.i("ROBOT-TOOL dispatch sent:"
                        + " task_id=" + taskId
                        + " pkg=" + pkg
                        + " (waiting ACK up to 8s)");
                boolean arrived = slot.latch.await(
                        ACK_TIMEOUT_MS,
                        TimeUnit.MILLISECONDS);
                if (!arrived) {
                    return result(false,
                            "派发失败：8 秒内没有收到"
                            + "场景引擎的派发回执——"
                            + "场景引擎可能未运行或"
                            + "模块未驻留，请提示用户"
                            + "检查后再试。");
                }
                if (Boolean.TRUE.equals(slot.ok)) {
                    String okText =
                            "已交给任务机器人执行："
                            + instruction
                            + "（机器人窗口会显示"
                            + "进度）";
                    fuseKey = fKey;
                    fuseAt = System
                            .currentTimeMillis();
                    fuseText = okText;
                    return result(true, okText);
                }
                return result(false,
                        "派发失败：场景引擎拒绝了"
                        + "这次派发（"
                        + (slot.msg == null
                                ? "无说明" : slot.msg)
                        + "）。");
            } finally {
                pendingAcks.remove(taskId);
            }
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL execute error: " + t);
            return result(false,
                    "派发异常：" + t);
        }
    }

    private static Object result(boolean ok,
            String text) {
        SwapLog.i("ROBOT-TOOL result: ok=" + ok
                + " text=" + trunc(text, 200));
        Object c0 = buildC0(ok, text);
        if (c0 == null) {
            // v1013 后 buildC0 已内置「绝不回
            // null」防线（形状类在手必交裸实例）；
            // 走到这里说明结果类根本没解析出来。
            // 仍然不许把异常抛进 Agent 循环——回
            // null 总比崩掉强，真相在 ROBOT-TOOL
            // 日志行里。
            SwapLog.i("ROBOT-TOOL result: c0 build"
                    + " FAILED, returning null");
        }
        return c0;
    }

    private static String strArg(
            Map<String, Object> args,
            String... keys) {
        if (args == null) {
            return null;
        }
        for (String k : keys) {
            Object v = args.get(k);
            if (v instanceof String
                    && ((String) v).trim().length()
                            > 0) {
                return ((String) v).trim();
            }
        }
        return null;
    }

    // --------------------------------------------------
    // 应用名 -> 包名解析
    // --------------------------------------------------

    /** 常见别名表，使用前一律经 PackageManager
     *  核实已装。 */
    private static final String[][] ALIASES = {
            {"淘宝", "com.taobao.taobao"},
            {"天猫", "com.tmall.wireless"},
            {"微信", "com.tencent.mm"},
            {"QQ", "com.tencent.mobileqq"},
            {"支付宝", "com.eg.android.AlipayGphone"},
            {"美团", "com.sankuai.meituan"},
            {"京东", "com.jingdong.app.mall"},
            {"拼多多", "com.xunmeng.pinduoduo"},
            {"抖音", "com.ss.android.ugc.aweme"},
            {"高德地图", "com.autonavi.minimap"},
            {"百度地图", "com.baidu.BaiduMap"},
            {"饿了么", "me.ele"},
            {"滴滴", "com.sdu.didi.psnger"},
            {"小红书", "com.xingin.xhs"},
            {"哔哩哔哩", "tv.danmaku.bili"},
            {"微博", "com.sina.weibo"},
    };

    /** 返回 {包名, 显示名} 或 {null, null}。 */
    private static String[] resolveApp(Context ctx,
            String app, String instruction) {
        PackageManager pm;
        try {
            pm = ctx.getPackageManager();
        } catch (Throwable t) {
            return new String[]{null, null};
        }
        if (pm == null) {
            return new String[]{null, null};
        }
        // 1. app 本身就是包名。
        if (app != null && app.contains(".")) {
            if (isInstalled(pm, app)) {
                return new String[]{app, appLabel(pm,
                        app)};
            }
        }
        // 2. 别名表对 app 串。
        if (app != null) {
            for (String[] a : ALIASES) {
                if (app.equals(a[0])
                        || app.contains(a[0])) {
                    if (isInstalled(pm, a[1])) {
                        return new String[]{a[1],
                                a[0]};
                    }
                }
            }
        }
        // 3. 已装应用显示名对 app 串匹配。
        Map<String, String> labels = labelMap(pm);
        if (app != null && labels != null) {
            String hit = matchLabel(labels, app);
            if (hit != null) {
                return new String[]{hit,
                        app};
            }
        }
        // 4. 在 instruction 里扫应用名/别名（最长
        //    优先）。
        if (instruction != null) {
            String bestPkg = null;
            String bestName = null;
            int bestLen = 1;
            for (String[] a : ALIASES) {
                if (instruction.contains(a[0])
                        && a[0].length() > bestLen
                        && isInstalled(pm, a[1])) {
                    bestPkg = a[1];
                    bestName = a[0];
                    bestLen = a[0].length();
                }
            }
            if (labels != null) {
                for (Map.Entry<String, String> e
                        : labels.entrySet()) {
                    String lab = e.getKey();
                    if (lab.length() > bestLen
                            && instruction
                                    .contains(lab)) {
                        bestPkg = e.getValue();
                        bestName = lab;
                        bestLen = lab.length();
                    }
                }
            }
            if (bestPkg != null) {
                return new String[]{bestPkg, bestName};
            }
        }
        return new String[]{null, null};
    }

    private static boolean isInstalled(
            PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String appLabel(PackageManager pm,
            String pkg) {
        try {
            ApplicationInfo ai =
                    pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(
                    ai);
            return l != null ? l.toString() : pkg;
        } catch (Throwable t) {
            return pkg;
        }
    }

    private static Map<String, String> labelMap(
            PackageManager pm) {
        Map<String, String> cached = labelToPkg;
        if (cached != null) {
            return cached;
        }
        try {
            Map<String, String> map =
                    new LinkedHashMap<>();
            List<ApplicationInfo> apps =
                    pm.getInstalledApplications(0);
            for (ApplicationInfo ai : apps) {
                try {
                    if (ai.packageName == null) {
                        continue;
                    }
                    CharSequence l =
                            pm.getApplicationLabel(ai);
                    if (l == null) {
                        continue;
                    }
                    String lab = l.toString().trim();
                    if (lab.length() >= 2
                            && !map.containsKey(lab)) {
                        map.put(lab, ai.packageName);
                    }
                } catch (Throwable ignored) {
                }
            }
            labelToPkg = map;
            return map;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL label map build"
                    + " failed: " + t);
            return null;
        }
    }

    private static String matchLabel(
            Map<String, String> labels, String app) {
        String exact = labels.get(app);
        if (exact != null) {
            return exact;
        }
        String best = null;
        int bestLen = 0;
        for (Map.Entry<String, String> e
                : labels.entrySet()) {
            String lab = e.getKey();
            if ((lab.contains(app)
                    || app.contains(lab))
                    && lab.length() > bestLen) {
                best = e.getValue();
                bestLen = lab.length();
            }
        }
        return best;
    }

    // --------------------------------------------------
    // c0 构造（反射，多路线 + 回读验证）
    // --------------------------------------------------

    private static Object buildC0(boolean ok,
            String text) {
        try {
            // v1013 路线 CLONE（最优先）：克隆捕获
            // 到的原生真结果对象，逐字段照抄、只
            // 换首 boolean（成功旗）与首 String
            // （正文）两芯——字段布局与默认值都
            // 是宿主自己产出的，不存在形状猜测。
            Object tpl = resultTemplate;
            if (tpl != null) {
                Object r = cloneResult(tpl, ok,
                        text);
                if (r != null && verifyC0(r, ok,
                        text)) {
                    c0Cls = tpl.getClass();
                    SwapLog.i("ROBOT-TOOL c0: clone"
                            + " route ok ("
                            + c0Cls.getName() + ")");
                    return r;
                }
                if (r != null) {
                    SwapLog.i("ROBOT-TOOL c0: clone"
                            + " route (exec template)"
                            + " verify failed: "
                            + verifyC0Why(r, ok,
                                    text));
                }
            }
            // v1018: 模板第二来源——结果类自身构
            // 造器捕获到的宿主自产实例（本会话没
            // 有原生工具先跑过时，克隆路靠它）。
            Object ctpl = resultCtorTemplate;
            if (ctpl != null && ctpl != tpl) {
                Object r = cloneResult(ctpl, ok,
                        text);
                if (r != null && verifyC0(r, ok,
                        text)) {
                    c0Cls = ctpl.getClass();
                    SwapLog.i("ROBOT-TOOL c0: clone"
                            + " route ok (ctor"
                            + " template, "
                            + c0Cls.getName() + ")");
                    return r;
                }
                if (r != null) {
                    SwapLog.i("ROBOT-TOOL c0: clone"
                            + " route (ctor template)"
                            + " verify failed: "
                            + verifyC0Why(r, ok,
                                    text));
                }
            }
            if (c0Ctor != null && c0Cls != null) {
                Object r = instantiate(c0Ctor,
                        c0Style, c0Mask, ok, text,
                        "cached");
                if (r != null && verifyC0(r, ok,
                        text)) {
                    return r;
                }
                if (r != null) {
                    SwapLog.i("ROBOT-TOOL c0: cached"
                            + " route verify failed: "
                            + verifyC0Why(r, ok,
                                    text));
                }
                c0Ctor = null; // 缓存路线失效
            }
            List<Class<?>> cands =
                    resultCandidates();
            for (Class<?> cls : cands) {
                Object r = buildForClass(cls, ok,
                        text);
                if (r != null) {
                    c0Cls = cls;
                    return r;
                }
            }
            // 最后防线（v1013 红线）：形状类在手
            // 时，哪怕回读验收不过，也交一个已按
            // 位置写好成功旗+正文的 Unsafe 裸实
            // 例——绝不再回 null。v1012 的教训：
            // 回 null 被 Aicy 读成工具调用失败，
            // 活干了却恒念「没能启动」。
            if (!cands.isEmpty()) {
                Object r = unsafeC0(cands.get(0),
                        ok, text);
                if (r != null) {
                    SwapLog.i("ROBOT-TOOL c0:"
                            + " DEGRADED — returning"
                            + " unverified unsafe"
                            + " instance of "
                            + cands.get(0).getName()
                            + " (never null)");
                    return r;
                }
            }
            SwapLog.i("ROBOT-TOOL c0: ALL"
                    + " construction routes failed"
                    + " (no result class resolved)");
            return null;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL c0 build error: "
                    + t);
            return null;
        }
    }

    /** 单个候选类内的构造路线：SER 前导 mask
     *  序列化构造 -> DEF 尾随 mask 默认值构造
     *  -> PRI 主构造 -> Unsafe 直写。每条过回
     *  读验收；v1018 起每条路的死因都打日志
     *  （构造异常链 / 回读哪项不符），不再盲构
     *  造。SER/DEF 各有两变体：只给两芯（类自
     *  填默认）与全提供（智能默认填满）。 */
    private static Object buildForClass(Class<?> cls,
            boolean ok, String text) {
        for (Constructor<?> c
                : cls.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 3
                    && pt[0] == int.class
                    && pt[1] == boolean.class
                    && pt[2] == String.class) {
                Object r = tryRoute(cls, c, 2, 3,
                        ok, text, "ser-min",
                        "leading-mask"
                                + " (serialization)"
                                + " ctor");
                if (r != null) {
                    return r;
                }
                // 全提供变体：mask 按属性数全置
                // 位（SER 语义：置位=用传入值），
                // 每参智能默认填满——宿主若把必
                // 需位扩了（min 变体死在缺字段检
                // 查），这条绕得过。
                int props = pt.length - 1;
                int allMask = props >= 31 ? -1
                        : (1 << props) - 1;
                r = tryRoute(cls, c, 5, allMask, ok,
                        text, "ser-full",
                        "leading-mask"
                                + " (serialization,"
                                + " all-provided) ctor");
                if (r != null) {
                    return r;
                }
            }
        }
        for (Constructor<?> c
                : cls.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length < 3
                    || pt[0] != boolean.class
                    || pt[1] != String.class) {
                continue;
            }
            boolean marker = pt[pt.length - 1]
                    .getName().equals(
                            "kotlin.jvm.internal"
                                    + ".DefaultConstructorMarker");
            boolean maskLast = !marker
                    && pt[pt.length - 1] == int.class;
            boolean maskSecond = marker
                    && pt[pt.length - 2] == int.class;
            if (!maskLast && !maskSecond) {
                continue;
            }
            int props = pt.length - 1
                    - (marker ? 1 : 0);
            if (props < 2 || props > 30) {
                continue;
            }
            int mask = ((1 << props) - 1) & ~3;
            Object r = tryRoute(cls, c,
                    marker ? 4 : 1, mask, ok, text,
                    "def-defaults",
                    "trailing-mask (defaults)"
                            + " ctor");
            if (r != null) {
                return r;
            }
            // 全提供变体：mask=0（DEF 语义：置
            // 位=用类默认，清位=用传入值），每
            // 参智能默认填满。
            r = tryRoute(cls, c, marker ? 7 : 6, 0,
                    ok, text, "def-full",
                    "trailing-mask (all-provided)"
                            + " ctor");
            if (r != null) {
                return r;
            }
        }
        Constructor<?> best = null;
        for (Constructor<?> c
                : cls.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length >= 2
                    && pt[0] == boolean.class
                    && pt[1] == String.class
                    && pt[pt.length - 1] != int.class
                    && !pt[pt.length - 1].getName()
                            .equals("kotlin.jvm"
                                    + ".internal"
                                    + ".DefaultConstructorMarker")) {
                if (best == null
                        || pt.length > best
                                .getParameterTypes()
                                .length) {
                    best = c;
                }
            }
        }
        if (best != null) {
            Object r = tryRoute(cls, best, 3, 0, ok,
                    text, "primary", "primary ctor");
            if (r != null) {
                return r;
            }
        }
        Object r = unsafeC0(cls, ok, text);
        if (r != null) {
            String why = verifyC0Why(r, ok, text);
            if (why == null) {
                SwapLog.i("ROBOT-TOOL c0: unsafe"
                        + " allocate route used ("
                        + cls.getName() + ")");
                return r;
            }
            SwapLog.i("ROBOT-TOOL c0 route unsafe"
                    + " verify failed ("
                    + cls.getName() + "): " + why);
        }
        return null;
    }

    /** 一条构造路的统一试跑：构造（死因在
     *  instantiate 里打）-> 回读验收（不符项在
     *  这里打）-> 命中就锁定缓存。 */
    private static Object tryRoute(Class<?> cls,
            Constructor<?> c, int style, int mask,
            boolean ok, String text, String route,
            String lockWhat) {
        Object r = instantiate(c, style, mask, ok,
                text, route);
        if (r == null) {
            return null;
        }
        String why = verifyC0Why(r, ok, text);
        if (why != null) {
            SwapLog.i("ROBOT-TOOL c0 route " + route
                    + " verify failed ("
                    + cls.getName() + "): " + why);
            return null;
        }
        if (lockWhat != null) {
            lockCtor(cls, c, style, mask, lockWhat);
        }
        return r;
    }

    private static void lockCtor(Class<?> cls,
            Constructor<?> c, int style, int mask,
            String what) {
        c0Cls = cls;
        c0Ctor = c;
        c0Style = style;
        c0Mask = mask;
        SwapLog.i("ROBOT-TOOL c0: " + what
                + " locked (" + cls.getName()
                + ", mask=" + mask + ")");
    }

    /** 克隆真结果模板：Unsafe 裸分配 + 逐字段
     *  照抄，首 boolean/首 String 两芯换成咱们
     *  的成功旗与正文。 */
    private static Object cloneResult(Object tpl,
            boolean ok, String text) {
        try {
            Class<?> unsafeCls = Class.forName(
                    "sun.misc.Unsafe");
            Field theUnsafe = unsafeCls
                    .getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Method alloc = unsafeCls.getMethod(
                    "allocateInstance", Class.class);
            Object inst = alloc.invoke(unsafe,
                    tpl.getClass());
            boolean doneB = false;
            boolean doneS = false;
            for (Field f : instanceFields(
                    tpl.getClass())) {
                try {
                    f.setAccessible(true);
                    if (!doneB && f.getType()
                            == boolean.class) {
                        f.setBoolean(inst, ok);
                        doneB = true;
                    } else if (!doneS
                            && f.getType()
                                    == String.class) {
                        f.set(inst, text);
                        doneS = true;
                    } else {
                        f.set(inst, f.get(tpl));
                    }
                } catch (Throwable ignored) {
                }
            }
            return inst;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL c0 clone route"
                    + " failed: " + t);
            return null;
        }
    }

    /** 构造一发。style：1=DEF 尾 mask、2=SER
     *  前 mask、3=PRI 主构造、4=DEF+marker、
     *  5=SER 全提供、6=DEF 全提供、7=DEF+
     *  marker 全提供。全提供与主构造走智能默
     *  认填满，其余走朴素默认（值会被 mask 默
     *  认覆盖，多半用不上）。v1018：构造异常
     *  不再静默吞——按路线名打死因（异常链）。 */
    private static Object instantiate(Constructor<?> c,
            int style, int mask, boolean ok,
            String text, String route) {
        try {
            c.setAccessible(true);
            Class<?>[] pt = c.getParameterTypes();
            Object[] args = new Object[pt.length];
            boolean smart = style == 3 || style == 5
                    || style == 6 || style == 7;
            for (int i = 0; i < pt.length; i++) {
                args[i] = smart
                        ? smartDefault(pt[i])
                        : defaultForParam(pt[i]);
            }
            if (style == 2 || style == 5) {
                args[0] = mask;
                args[1] = ok;
                args[2] = text;
            } else if (style == 4 || style == 7) {
                args[0] = ok;
                args[1] = text;
                args[pt.length - 2] = mask;
                args[pt.length - 1] = null;
            } else {
                args[0] = ok;
                args[1] = text;
                if (style == 1 || style == 6) {
                    args[pt.length - 1] = mask;
                }
            }
            return c.newInstance(args);
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL c0 route " + route
                    + " ctor died: " + chain(t));
            return null;
        }
    }

    /** 主构造/全提供路线（style 3/5/6/7）的
     *  参数默认值：集合给空集合、枚举给首常
     *  量、JsonObject 形对象给空对象（见
     *  emptyObjectFor）、已知单例给单例，可空
     *  的 String/ui 槽给 null。v1018 前 Json-
     *  Object 形只能靠 singletonOf——而 a0 的
     *  空 JsonObject 单例挂在 L6.b 名下、不在
     *  Xh.w 自身，恒找不到 -> PRI 路恒死于非
     *  空检查；本版补 (Map) 构造直造。 */
    private static Object smartDefault(
            Class<?> t) {
        if (t == boolean.class || t.isPrimitive()) {
            return defaultForParam(t);
        }
        if (t == String.class
                || CharSequence.class
                        .isAssignableFrom(t)) {
            return null;
        }
        Object v = emptyObjectFor(t);
        return v != null ? v : singletonOf(t);
    }

    /** 按类型造一个「空的真对象」。
     *  v1048 方向修正（本版总根）：旧版判据是
     *  「Map.isAssignableFrom(t)」——Xh.w 自身
     *  实现了 Map 接口，这条对它恒真，于是填充
     *  器给 Xh.w 类型的参数/字段递了个裸
     *  HashMap：newInstance 与 Field.set 都按
     *  「值必须是 Xh.w 本尊」当场拒绝（a0 五路
     *  构造全死于 argument has type Xh.w, got
     *  HashMap；Unsafe 路的两只 Xh.w 字段同理
     *  恒填不上、恒为 null）。(Map) 构造直造分
     *  支 v1018 就写了，却被排在 Map 分支后面、
     *  永远轮不到。修正后的口径：只有「HashMap
     *  能合法填进 t」（t 是 Map/HashMap/抽象
     *  Map/Object 等父类型）才给 HashMap；t 是
     *  具体类时一律造 t 本尊的真实例
     *  （constructRealInstance）。List/Set 同
     *  理（ArrayList/HashSet 只给方向对得上的
     *  槽）。 */
    private static Object emptyObjectFor(
            Class<?> t) {
        if (t == String.class) {
            return null;
        }
        if (t.isAssignableFrom(HashMap.class)) {
            return new HashMap<>();
        }
        if (t.isAssignableFrom(ArrayList.class)) {
            return new ArrayList<>();
        }
        if (t.isAssignableFrom(HashSet.class)) {
            return new HashSet<>();
        }
        if (t.isEnum()) {
            Object[] cs = t.getEnumConstants();
            return cs != null && cs.length > 0
                    ? cs[0] : null;
        }
        return constructRealInstance(t);
    }

    /** 造一个「类型 t 本尊」的空实例（具体宿
     *  主类专用，如 Xh.w）：(Map) 构造 -> 同型
     *  静态单例 -> 无参构造 -> (Collection)
     *  构造，逐级退；造出即打一条形状侦察日
     *  志（每类一次）。接口/抽象类不造，返回
     *  null 交上层按 mask 口径处理。 */
    private static Object constructRealInstance(
            Class<?> t) {
        if (t.isInterface()
                || Modifier.isAbstract(
                        t.getModifiers())
                || t.isPrimitive() || t.isArray()) {
            return null;
        }
        Object v = null;
        String via = null;
        if (hasMapCtor(t)) {
            try {
                for (Constructor<?> c
                        : t.getDeclaredConstructors()) {
                    Class<?>[] pt =
                            c.getParameterTypes();
                    if (pt.length == 1
                            && pt[0].isAssignableFrom(
                                    HashMap.class)) {
                        c.setAccessible(true);
                        v = c.newInstance(
                                new HashMap<>());
                        via = "(Map) ctor";
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (v == null) {
            v = singletonOf(t);
            if (v != null) {
                via = "static singleton";
            }
        }
        if (v == null) {
            try {
                Constructor<?> c =
                        t.getDeclaredConstructor();
                c.setAccessible(true);
                v = c.newInstance();
                via = "no-arg ctor";
            } catch (Throwable ignored) {
            }
        }
        if (v == null) {
            try {
                for (Constructor<?> c
                        : t.getDeclaredConstructors()) {
                    Class<?>[] pt =
                            c.getParameterTypes();
                    if (pt.length == 1
                            && pt[0].isAssignableFrom(
                                    ArrayList.class)) {
                        c.setAccessible(true);
                        v = c.newInstance(
                                new ArrayList<>());
                        via = "(Collection) ctor";
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (v != null) {
            probeShapeOnce(t, via);
        }
        return v;
    }

    private static final ConcurrentHashMap<
            Class<?>, Boolean> shapeProbed =
            new ConcurrentHashMap<>();

    /** 宿主类形状侦察（每类一次）：构造器签名
     *  与字段表打进日志——填充器造的真实例是
     *  不是对的形状、宿主下次改版漂移了哪儿，
     *  日志里有据可查。只记形状，不按名取类
     *  （形状锚口径）。 */
    private static void probeShapeOnce(Class<?> t,
            String via) {
        try {
            if (shapeProbed.putIfAbsent(t,
                    Boolean.TRUE) != null) {
                return;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("ROBOT-TOOL filler: real"
                    + " instance of ")
                    .append(t.getName())
                    .append(" via ").append(via)
                    .append("; shape ctors=[");
            boolean first = true;
            for (Constructor<?> c
                    : t.getDeclaredConstructors()) {
                if (!first) {
                    sb.append(" | ");
                }
                first = false;
                sb.append("(");
                Class<?>[] pt =
                        c.getParameterTypes();
                for (int i = 0; i < pt.length;
                        i++) {
                    if (i > 0) {
                        sb.append(",");
                    }
                    sb.append(pt[i]
                            .getSimpleName());
                }
                sb.append(")");
            }
            sb.append("] fields=[");
            first = true;
            for (Field f
                    : t.getDeclaredFields()) {
                if (Modifier.isStatic(
                        f.getModifiers())) {
                    continue;
                }
                if (!first) {
                    sb.append(" | ");
                }
                first = false;
                sb.append(f.getName()).append(":")
                        .append(f.getType()
                                .getSimpleName());
            }
            sb.append("]");
            SwapLog.i(sb.toString());
        } catch (Throwable ignored) {
        }
    }

    /** 类型自带的同型静态单例（类自己声明的
     *  static final SELF 式字段）。 */
    private static Object singletonOf(Class<?> t) {
        try {
            for (Field f : t.getDeclaredFields()) {
                if (Modifier.isStatic(
                                f.getModifiers())
                        && f.getType() == t) {
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v != null) {
                        return v;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object defaultForParam(
            Class<?> t) {
        if (t == boolean.class) {
            return Boolean.FALSE;
        }
        if (t.isPrimitive()) {
            return 0;
        }
        if (Map.class.isAssignableFrom(t)
                || List.class.isAssignableFrom(t)
                || Set.class.isAssignableFrom(t)
                || t.isEnum()) {
            // v1048: 与 smartDefault 同口径走
            // emptyObjectFor（方向修正版）——
            // JDK 空集合只给方向对得上的槽，
            // 具体宿主类（如 Xh.w）给真实例；
            // mask 路线的该槽多半被类默认覆
            // 盖，但反射调用先验类型，类型不
            // 合法整条构造当场死（v1018 五路
            // 全灭的死法）。造不出返回 null，
            // 对被 mask 掉的槽合法。
            return emptyObjectFor(t);
        }
        return null;
    }

    private static Object unsafeC0(Class<?> cls,
            boolean ok, String text) {
        try {
            Class<?> unsafeCls = Class.forName(
                    "sun.misc.Unsafe");
            Field theUnsafe = unsafeCls
                    .getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Method alloc = unsafeCls.getMethod(
                    "allocateInstance", Class.class);
            Object inst = alloc.invoke(unsafe, cls);
            // v1048: 全程记账——每个字段最终是什
            // 么状态（写入 OK / 本就非空 / 垫了什
            // 么 / 失败何因）逐项进 fill report，
            // 不再有静默吞异常的填充。垫值统一走
            // 方向修正版 emptyObjectFor：集合只给
            // 方向对得上的槽，Xh.w 等宿主类造真
            // 实例（旧版给 Xh.w 字段递 HashMap 被
            // Field.set 当场拒绝、e/n 恒 null 的
            // 老账就断在这条扫尾里）。
            StringBuilder report =
                    new StringBuilder();
            fillLogged(inst, "a", ok, report);
            fillLogged(inst, "b", text, report);
            // v963 形状兜底：名字没对上时按字段
            // 类型直写（第一个 boolean / 第一个
            // String），成败同样记账。
            if (!verifyC0(inst, ok, text)) {
                boolean doneB = false;
                boolean doneS = false;
                for (Field f : instanceFields(
                        inst.getClass())) {
                    if (doneB && doneS) {
                        break;
                    }
                    String tag = "shape:"
                            + f.getName() + "("
                            + f.getType()
                                    .getSimpleName()
                            + ")";
                    try {
                        f.setAccessible(true);
                        if (!doneB && f.getType()
                                == boolean.class) {
                            f.setBoolean(inst, ok);
                            doneB = true;
                            report.append(tag)
                                    .append("=OK;");
                        } else if (!doneS
                                && f.getType()
                                        == String.class) {
                            f.set(inst, text);
                            doneS = true;
                            report.append(tag)
                                    .append("=OK;");
                        }
                    } catch (Throwable t) {
                        report.append(tag)
                                .append("=FAIL:")
                                .append(t.getClass()
                                        .getSimpleName())
                                .append(";");
                    }
                }
            }
            // 全字段扫尾：在场非空记 KEPT；null
            // 的按类型垫空真对象（集合/枚举/宿
            // 主类）；String/Object 保持 null——
            // 非正文 String 在宿主自产实例里本
            // 就是 null（可空），且 pixelUi 拼装
            // 按其中一个是否为 null 分支，垫 ""
            // 反而带偏（v1018 口径不变）。
            for (Field f : instanceFields(
                    inst.getClass())) {
                String tag = f.getName() + "("
                        + f.getType()
                                .getSimpleName()
                        + ")";
                try {
                    f.setAccessible(true);
                    Class<?> ft = f.getType();
                    if (ft.isPrimitive()) {
                        report.append(tag)
                                .append("=")
                                .append(f.get(inst))
                                .append(";");
                        continue;
                    }
                    if (f.get(inst) != null) {
                        report.append(tag)
                                .append("=KEPT;");
                        continue;
                    }
                    if (ft == String.class
                            || ft == Object.class
                            || CharSequence.class
                                    .isAssignableFrom(
                                            ft)) {
                        report.append(tag)
                                .append("=NULL(kept);");
                        continue;
                    }
                    Object pad = emptyObjectFor(
                            ft);
                    if (pad == null) {
                        report.append(tag)
                                .append("=NULL(nopad);");
                        continue;
                    }
                    f.set(inst, pad);
                    report.append(tag)
                            .append("=FILLED ")
                            .append(pad.getClass()
                                    .getSimpleName())
                            .append(";");
                } catch (Throwable t) {
                    report.append(tag)
                            .append("=FAIL:")
                            .append(t.getClass()
                                    .getSimpleName())
                            .append(";");
                }
            }
            SwapLog.i("ROBOT-TOOL c0 unsafe fill"
                    + " report (" + cls.getName()
                    + "): " + report);
            String why = verifyC0Why(inst, ok,
                    text);
            SwapLog.i("ROBOT-TOOL c0 unsafe"
                    + " verify after fill: "
                    + (why == null ? "PASS" : why));
            return inst;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL c0 unsafe route"
                    + " failed: " + t);
            return null;
        }
    }

    /** Unsafe 路按名写一芯并记账：字段在不在、
     *  写没写上、回读对不对，都进 fill report
     *  （取代旧 setFieldByName/fillIfNull 的静
     *  默吞异常）。 */
    private static void fillLogged(Object inst,
            String name, Object value,
            StringBuilder report) {
        Field f = findField(inst.getClass(), name);
        if (f == null) {
            report.append(name).append("=MISS;");
            return;
        }
        String tag = name + "("
                + f.getType().getSimpleName()
                + ")";
        try {
            f.setAccessible(true);
            if (value instanceof Boolean) {
                f.setBoolean(inst,
                        (Boolean) value);
            } else {
                f.set(inst, value);
            }
            Object back = f.get(inst);
            boolean good = value == null
                    ? back == null
                    : value.equals(back);
            report.append(tag).append(good
                    ? "=OK;" : "=MISMATCH;");
        } catch (Throwable t) {
            report.append(tag).append("=FAIL:")
                    .append(t.getClass()
                            .getSimpleName())
                    .append(";");
        }
    }

    private static boolean verifyC0(Object r,
            boolean ok, String text) {
        return verifyC0Why(r, ok, text) == null;
    }

    /** v1018: 回读验收的带因版——过返回 null，
     *  不过返回具体哪项不符（成功旗/正文回读
     *  值），供各构造路打死因日志。逻辑与旧
     *  verifyC0 一字不差：先按名 a/b，再按声
     *  明序首 boolean/首 String 形状兜底。 */
    private static String verifyC0Why(Object r,
            boolean ok, String text) {
        try {
            Field a = findField(r.getClass(), "a");
            Field b = findField(r.getClass(), "b");
            if (a != null && b != null
                    && a.getType() == boolean.class
                    && b.getType() == String.class) {
                a.setAccessible(true);
                b.setAccessible(true);
                if (a.getBoolean(r) != ok) {
                    return "success flag readback "
                            + a.getBoolean(r)
                            + " != " + ok;
                }
                Object bv = b.get(r);
                if (!text.equals(bv)) {
                    return "content readback <"
                            + bv + "> != text";
                }
                return null;
            }
            // v963 形状兜底：字段名漂移时按声明顺序
            // 取第一个 boolean 字段与第一个 String
            // 字段（Kotlin 主构造属性的背字段顺序）。
            Field fb = null;
            Field fs = null;
            for (Field f : instanceFields(
                    r.getClass())) {
                if (fb == null
                        && f.getType() == boolean.class) {
                    fb = f;
                }
                if (fs == null
                        && f.getType() == String.class) {
                    fs = f;
                }
                if (fb != null && fs != null) {
                    break;
                }
            }
            if (fb == null || fs == null) {
                return "no boolean/String field"
                        + " pair to read back";
            }
            fb.setAccessible(true);
            fs.setAccessible(true);
            if (fb.getBoolean(r) != ok) {
                return "success flag readback "
                        + fb.getBoolean(r)
                        + " != " + ok + " (shape)";
            }
            Object bv = fs.get(r);
            if (!text.equals(bv)) {
                return "content readback <" + bv
                        + "> != text (shape)";
            }
            return null;
        } catch (Throwable t) {
            return "verify error: " + chain(t);
        }
    }

    // --------------------------------------------------
    // U.i() 的定义对象（尽力而为）
    // --------------------------------------------------

    private static Object definition() {
        if (definitionCache != null) {
            return definitionCache;
        }
        Object def = buildDefinition();
        if (def != null) {
            definitionCache = def;
            SwapLog.i("ROBOT-TOOL definition built for"
                    + " i(): " + def.getClass()
                            .getName());
        }
        return def;
    }

    private static Object buildDefinition() {
        try {
            Class<?> u = resolveUClass();
            if (u == null) {
                return null;
            }
            Method iMethod = null;
            for (Method m : u.getDeclaredMethods()) {
                if ("i".equals(m.getName())
                        && m.getParameterTypes().length
                                == 0) {
                    iMethod = m;
                    break;
                }
            }
            if (iMethod == null) {
                // v963 形状兜底：无参、返回类型带定
                // 义构造形状（>=10 参、2/3 参为
                // String 的 mask 构造）。
                for (Method m : u.getDeclaredMethods()) {
                    if (m.getParameterTypes().length
                            != 0) {
                        continue;
                    }
                    Class<?> rt = m.getReturnType();
                    if (rt == null || rt.isPrimitive()
                            || rt == String.class) {
                        continue;
                    }
                    for (Constructor<?> c
                            : rt.getDeclaredConstructors()) {
                        Class<?>[] pt =
                                c.getParameterTypes();
                        if (pt.length >= 10
                                && pt[1] == String.class
                                && pt[2] == String.class) {
                            iMethod = m;
                            break;
                        }
                    }
                    if (iMethod != null) {
                        break;
                    }
                }
            }
            if (iMethod == null) {
                return null;
            }
            Class<?> defCls = iMethod.getReturnType();
            // 序列化 mask 构造器：(int, String,
            // String, ...)，bit 置位 = 值在场；
            // mask=3 -> name 与 description 由我
            // 们给，其余走构造器自带默认。
            for (Constructor<?> c
                    : defCls.getDeclaredConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length >= 10
                        && pt[0] == int.class
                        && pt[1] == String.class
                        && pt[2] == String.class) {
                    try {
                        c.setAccessible(true);
                        Object[] args =
                                new Object[pt.length];
                        for (int i = 0; i < pt.length;
                                i++) {
                            args[i] = defaultForParam(
                                    pt[i]);
                        }
                        args[0] = 3;
                        args[1] = TOOL_NAME;
                        args[2] = DESCRIPTION;
                        Object def = c.newInstance(
                                args);
                        Field a = findField(
                                defCls, "a");
                        if (a != null) {
                            a.setAccessible(true);
                            if (TOOL_NAME.equals(
                                    a.get(def))) {
                                return def;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            // 兜底：克隆一个同伴工具的定义，改写它
            // 的 name/description 字符串字段。
            Object peer = peerDefinition(defCls);
            if (peer != null) {
                rewriteDefStrings(peer);
                return peer;
            }
            return null;
        } catch (Throwable t) {
            SwapLog.i("ROBOT-TOOL definition build"
                    + " failed: " + t);
            return null;
        }
    }

    private static Object peerDefinition(
            Class<?> defCls) {
        try {
            Map<?, ?> reg = selfRegistry();
            if (reg == null) {
                Object raw = populationTarget();
                if (raw instanceof Map) {
                    reg = (Map<?, ?>) raw;
                }
            }
            if (reg == null) {
                return null;
            }
            for (Map.Entry<?, ?> e : reg.entrySet()) {
                if (TOOL_NAME.equals(e.getKey())) {
                    continue;
                }
                Object tool = e.getValue();
                if (tool == null) {
                    continue;
                }
                try {
                    Method i = null;
                    for (Method m : tool.getClass()
                            .getMethods()) {
                        if ("i".equals(m.getName())
                                && m.getParameterTypes()
                                        .length == 0
                                && defCls
                                        .isAssignableFrom(
                                                m
                                                .getReturnType())) {
                            i = m;
                            break;
                        }
                    }
                    if (i == null) {
                        continue;
                    }
                    i.setAccessible(true);
                    Object def = i.invoke(tool);
                    if (def != null) {
                        return def;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 就地改写克隆来的定义：等于同伴自己名字的
     *  字符串字段（或第一个字符串字段）换成本工
     *  具名；最长的另一个字符串字段换成说明。尽
     *  力而为——final 字段拒写就保留同伴文本（模
     *  型看不见这个对象，真正的定义走请求注入）。 */
    private static void rewriteDefStrings(
            Object def) {
        try {
            Field nameField = null;
            Field descField = null;
            int descLen = -1;
            for (Class<?> c = def.getClass();
                    c != null && c != Object.class;
                    c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() != String.class) {
                        continue;
                    }
                    try {
                        f.setAccessible(true);
                        String v = (String) f.get(
                                def);
                        if (v == null) {
                            continue;
                        }
                        if (descField == null
                                || v.length()
                                        > descLen) {
                            descField = f;
                            descLen = v.length();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            // name 槽：优先与 desc 不同的短 snake_
            // case 字符串字段。
            for (Class<?> c = def.getClass();
                    c != null && c != Object.class;
                    c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() != String.class
                            || f == descField) {
                        continue;
                    }
                    try {
                        f.setAccessible(true);
                        String v = (String) f.get(
                                def);
                        if (v != null
                                && v.matches(
                                        "[a-z][a-z0-9_]*")) {
                            nameField = f;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (nameField != null) {
                    break;
                }
            }
            if (nameField != null) {
                nameField.set(def, TOOL_NAME);
            }
            if (descField != null) {
                descField.set(def, DESCRIPTION);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String trunc(String s, int n) {
        if (s == null) {
            return "null";
        }
        return s.length() <= n ? s
                : s.substring(0, n) + "…";
    }

// --------------------------------------------------
// 提示词广告（探针 v0.65 口径）：第二条告诉模
// 型「手存在」的通道，落在 SwapCore 的 fork 点
// （free 翻转点 + key 分叉点）对请求对象动手。
// 两种广告、两种模式都挂——序列化出口的 tools
// 数组注入照旧（free 走 identityOnly 分支、
// key 走 finishClean 主路，能火哪边算哪边），
// 本广告骑 fork 点（free 模式下真机证明必火的
// 那道缝）。
//
// 追加落在 SYSTEM 消息的文本上，在请求的
// messages 列表里结构化定位：元素带
// Message$Role 枚举字段的 List 字段；role 读
// 作 SYSTEM 的元素（兜底：文本含 Aicy 身份句
// 的元素）；其文本是含身份句的 String 字段，
// 否则最长的 String 字段。
//
// 应用三级、逐级回读验证：(1) 用宿主 d7.Z 工
// 厂 d(String) 重建消息换进列表；(2) 原消息文
// 本字段原地 set；(3) 复制列表换元素后回写请
// 求的 messages 字段。去重靠 AD_MARKER——与数
// 组注入自己的去重各自独立。门控与数组注入同
// 一道（SwapCore 只对它分类为 AGENT_CHAT 的请
// 求调本方法）。Fail-open：任何失败请求原样。
//
// 注（执行侧假设）：本方法不改变 invoke_tool
// 的执行方式——工具对象在注册表里（探针真机
// 验过 75->76），Agent 循环按名对注册表解析
// invoke_tool。真机日志判读：模型发出了
// invoke_tool{dispatch_task_robot} 却没有紧
// 跟的 "ROBOT-TOOL call:" 行，就是循环内查表
// 没认注册表里这条，届时再议。
// --------------------------------------------------

/** 追加到 system 消息的广告（wei 定稿）：手存
* 在、经 invoke_tool 点名调用、应用内流程必
* 须用它（不许说做不到、不许先走技能发现）；
* 手机本身的事用它自己的工具。 */
static final String AD_TEXT =
"你可通过 invoke_tool 调用 "
+ "dispatch_task_robot（参数：instruction "
+ "必填——自包含的完整任务描述；app 可选"
+ "——应用名）。当任务需要进入某个第三方"
+ "应用的界面动手操作（点按、滑动、打字走完"
+ "流程，如搜商品下单、给某人发消息、订票"
+ "订餐）时，必须调用它，不要回答做不到，"
+ "也不要先走技能发现/安装技能。手机本身的"
+ "事（开关手电蓝牙、亮度音量、闹钟日历、"
+ "打电话发短信、查时间天气、打开某个应用"
+ "本身）用你自己的工具，不要用它。";

/** 去重标记：广告的开头一段。system 文本里
* 已有 -> 已广告过，跳过。 */
private static final String AD_MARKER =
"你可通过 invoke_tool 调用 "
+ "dispatch_task_robot";

/** Aicy 身份句（与 SwapCore.IDENTITY_SENTENCE
* 同字面）——只用于结构化定位 system 消息的
* 文本字段，本类从不改写它。 */
private static final String IDENTITY_SENTENCE =
"你是 Flyme AIOS 手机智能助手，"
+ "由魅族 Flyme 团队打造。你深度集成在 "
+ "Flyme AIOS 手机操作系统中，是用户的"
+ "系统级 AI 伙伴。";

private static final String ROLE_CLASS_NAME =
"com.flyme.agentos.llm.api.model."
+ "Message$Role";

private static final ConcurrentHashMap<Class<?>,
Field> MSG_LIST_FIELD_CACHE =
new ConcurrentHashMap<>();
private static final ConcurrentHashMap<Class<?>,
Field> MSG_ROLE_FIELD_CACHE =
new ConcurrentHashMap<>();

/** SwapCore fork 点的入口。where = "free-flip"
* | "key-fork"。永不抛异常。 */
static void advertiseViaPrompt(Object module,
Object request, String where) {
try {
if (request == null) {
return;
}
if (!gateOn()) {
SwapLog.i("ROBOT-TOOL advertise skipped"
+ " at " + where + ": agentSwap"
+ " gate is off");
return;
}
Field listField =
resolveMessagesField(request);
if (listField == null) {
SwapLog.i("ROBOT-TOOL advertise FAIL at "
+ where + ": no messages list"
+ " field on "
+ request.getClass().getName()
+ " -> request untouched"
+ " (fail-open)");
return;
}
Object lv = listField.get(request);
if (!(lv instanceof List)) {
SwapLog.i("ROBOT-TOOL advertise FAIL at "
+ where + ": messages field is"
+ " not a List -> request"
+ " untouched (fail-open)");
return;
}
@SuppressWarnings("unchecked")
List<Object> messages =
(List<Object>) lv;
ClassLoader cl = request.getClass()
.getClassLoader();
Class<?> roleCls = null;
try {
roleCls = Class.forName(
ROLE_CLASS_NAME, false, cl);
} catch (Throwable ignored) {
}
int sysIdx = -1;
Object sysMsg = null;
Field textField = null;
String oldText = null;
for (int i = 0; i < messages.size(); i++) {
Object m = messages.get(i);
if (m == null) {
continue;
}
Object[] hit = systemTextOf(m, roleCls);
if (hit!= null) {
sysIdx = i;
sysMsg = m;
textField = (Field) hit[0];
oldText = (String) hit[1];
break;
}
}
if (sysMsg == null || oldText == null) {
SwapLog.i("ROBOT-TOOL advertise FAIL at "
+ where + ": no system message"
+ " found in request (messages="
+ messages.size()
+ ") -> request untouched"
+ " (fail-open)");
return;
}
if (oldText.contains(AD_MARKER)) {
SwapLog.i("ROBOT-TOOL advertise: already"
+ " advertised at " + where
+ " (marker present, skip)");
return;
}
String newText = oldText + "\n" + AD_TEXT;
// (1) 宿主工厂重建 + 换进列表。
Object rebuilt = null;
try {
rebuilt = buildSystemMessage(
sysMsg.getClass(), newText);
} catch (Throwable ignored) {
}
if (rebuilt!= null) {
boolean swapped = false;
try {
messages.set(sysIdx, rebuilt);
swapped = true;
} catch (Throwable ignored) {
}
if (swapped && newText.equals(
textOf(messages.get(sysIdx)))) {
SwapLog.i("ROBOT-TOOL advertised via"
+ " prompt at " + where
+ " (system msg len "
+ oldText.length() + "->"
+ newText.length()
+ ") strategy=rebuild");
return;
}
}
// (2) 文本字段原地 set。
try {
textField.set(sysMsg, newText);
if (newText.equals(
textField.get(sysMsg))) {
SwapLog.i("ROBOT-TOOL advertised via"
+ " prompt at " + where
+ " (system msg len "
+ oldText.length() + "->"
+ newText.length()
+ ") strategy=inplace");
return;
}
} catch (Throwable ignored) {
}
// (3) 复制列表换元素，回写请求的
// messages 字段。
if (rebuilt!= null) {
try {
ArrayList<Object> copy =
new ArrayList<>(messages);
copy.set(sysIdx, rebuilt);
listField.set(request, copy);
Object back =
listField.get(request);
if (back instanceof List
&& newText.equals(textOf(
((List<?>) back)
.get(sysIdx)))) {
SwapLog.i("ROBOT-TOOL advertised"
+ " via prompt at "
+ where
+ " (system msg len "
+ oldText.length() + "->"
+ newText.length()
+ ") strategy=listcopy");
return;
}
} catch (Throwable ignored) {
}
}
SwapLog.i("ROBOT-TOOL advertise FAIL at "
+ where + ": append could not be"
+ " applied/verified (rebuild="
+ (rebuilt!= null)
+ ") -> request untouched"
+ " (fail-open)");
} catch (Throwable t) {
SwapLog.i("ROBOT-TOOL advertise FAIL at "
+ where + ": " + t
+ " -> request untouched (fail-open)");
}
}

/** 请求的 messages List 字段：首个非空元素带
* Message$Role 类型字段的非静态 List 字段；
* 兜底为第一个非空 List 字段。按类缓存。 */
private static Field resolveMessagesField(
Object request) {
Class<?> rc = request.getClass();
Field cached = MSG_LIST_FIELD_CACHE.get(rc);
if (cached!= null) {
return cached;
}
Field fallback = null;
for (Field f: rc.getDeclaredFields()) {
if (Modifier.isStatic(f.getModifiers())
||!List.class.isAssignableFrom(
f.getType())) {
continue;
}
try {
f.setAccessible(true);
Object v = f.get(request);
if (!(v instanceof List)
|| ((List<?>) v).isEmpty()) {
continue;
}
if (fallback == null) {
fallback = f;
}
for (Object e: (List<?>) v) {
if (e!= null
&& roleFieldOf(
e.getClass(),
null)!= null) {
MSG_LIST_FIELD_CACHE.put(rc, f);
return f;
}
if (e!= null) {
break;
}
}
} catch (Throwable ignored) {
}
}
if (fallback!= null) {
MSG_LIST_FIELD_CACHE.put(rc, fallback);
}
return fallback;
}

/** 元素的 role 字段（Message$Role 枚举类型，
* roleCls 在手时按类匹配，否则按类型名）。按
* 消息类缓存。 */
private static Field roleFieldOf(Class<?> msgCls,
Class<?> roleCls) {
Field cached = MSG_ROLE_FIELD_CACHE.get(msgCls);
if (cached!= null) {
return cached;
}
for (Field f: msgCls.getDeclaredFields()) {
if (Modifier.isStatic(f.getModifiers())) {
continue;
}
boolean match = roleCls!= null
? f.getType() == roleCls
: ROLE_CLASS_NAME.equals(
f.getType().getName());
if (match) {
f.setAccessible(true);
MSG_ROLE_FIELD_CACHE.put(msgCls, f);
return f;
}
}
return null;
}

/** msg 若是（或结构上像）system 消息，返回
* {文本字段, 文本}，否则 null。role 能干净读
* 出时 SYSTEM 说了算；读不出时只有身份句能
* 代言「system」。文本是含身份句的 String 字
* 段，否则最长的 String 字段。 */
private static Object[] systemTextOf(Object msg,
Class<?> roleCls) {
try {
Boolean isSystem = null;
Field rf = roleFieldOf(msg.getClass(),
roleCls);
if (rf!= null) {
Object rv = rf.get(msg);
if (rv instanceof Enum) {
isSystem = "SYSTEM".equals(
((Enum<?>) rv).name());
}
}
if (Boolean.FALSE.equals(isSystem)) {
return null;
}
Field identityField = null;
String identityText = null;
Field longestField = null;
String longestText = null;
for (Field f: msg.getClass()
.getDeclaredFields()) {
if (Modifier.isStatic(f.getModifiers())
|| f.getType()!= String.class) {
continue;
}
try {
f.setAccessible(true);
String v = (String) f.get(msg);
if (v == null) {
continue;
}
if (v.contains(IDENTITY_SENTENCE)) {
identityField = f;
identityText = v;
}
if (longestText == null
|| v.length()
> longestText
.length()) {
longestField = f;
longestText = v;
}
} catch (Throwable ignored) {
}
}
if (Boolean.TRUE.equals(isSystem)) {
if (longestField!= null) {
return new Object[]{longestField,
longestText};
}
return null;
}
// role 读不出：只有身份句能代言。
if (identityField!= null) {
return new Object[]{identityField,
identityText};
}
return null;
} catch (Throwable t) {
return null;
}
}

/** （可能重建过的）消息的 system 文本：含广
* 告标记的 String 字段，否则最长的。回读验
* 证用。 */
private static String textOf(Object msg) {
if (msg == null) {
return null;
}
try {
String longest = null;
for (Field f: msg.getClass()
.getDeclaredFields()) {
if (Modifier.isStatic(f.getModifiers())
|| f.getType()!= String.class) {
continue;
}
try {
f.setAccessible(true);
String v = (String) f.get(msg);
if (v == null) {
continue;
}
if (v.contains(AD_MARKER)) {
return v;
}
if (longest == null
|| v.length()
> longest.length()) {
longest = v;
}
} catch (Throwable ignored) {
}
}
return longest;
} catch (Throwable t) {
return null;
}
}

/** 用宿主自己的消息工厂 d(String) 建一条新
* system 消息——先试消息类上的静态转发，再试
* d7.Z Companion 实例（与 AicyVision 的工厂
* 调用同款）。失败返回 null。 */
private static Object buildSystemMessage(
Class<?> msgCls, String text) {
try {
Method m = msgCls.getMethod("d",
String.class);
if (Modifier.isStatic(m.getModifiers())) {
return m.invoke(null, text);
}
} catch (NoSuchMethodException ignored) {
} catch (Throwable t) {
return null;
}
try {
// v963: 静态转发改名时按签名扫 (String) ->
// 消息类 的静态方法。
for (Method cm: msgCls.getDeclaredMethods()) {
if (Modifier.isStatic(cm.getModifiers())
&& cm.getReturnType() == msgCls
&& cm.getParameterTypes().length == 1
&& cm.getParameterTypes()[0]
== String.class) {
cm.setAccessible(true);
return cm.invoke(null, text);
}
}
} catch (Throwable ignored) {
}
try {
Field comp = null;
for (Field f: msgCls.getDeclaredFields()) {
if (Modifier.isStatic(f.getModifiers())
&& "d7.Z".equals(
f.getType().getName())) {
comp = f;
break;
}
}
if (comp == null) {
// v963 形状兜底（照 AicyBorrow.callMsgFactory
// 口径）：静态字段类型名以 .Z 结尾，或其类型
// 声明了 (String) -> 消息类 的工厂方法。
for (Field f: msgCls.getDeclaredFields()) {
if (!Modifier.isStatic(f.getModifiers())) {
continue;
}
Class<?> ft = f.getType();
if (ft.getName().endsWith(".Z")) {
comp = f;
break;
}
try {
for (Method cm: ft.getDeclaredMethods()) {
if (cm.getReturnType() == msgCls
&& cm.getParameterTypes().length
== 1
&& cm.getParameterTypes()[0]
== String.class) {
comp = f;
break;
}
}
} catch (Throwable ignored) {
}
if (comp != null) {
break;
}
}
}
if (comp == null) {
return null;
}
comp.setAccessible(true);
Object companion = comp.get(null);
// 工厂方法：先按签名 (String) -> 消息类 找
// （名字 d 只作优先），找不到再按名 d。
Method m = null;
for (Method cm: companion.getClass()
.getDeclaredMethods()) {
if (cm.getReturnType() == msgCls
&& cm.getParameterTypes().length == 1
&& cm.getParameterTypes()[0]
== String.class
&& (m == null
|| "d".equals(cm.getName()))) {
m = cm;
if ("d".equals(cm.getName())) {
break;
}
}
}
if (m == null) {
m = companion.getClass().getMethod(
"d", String.class);
}
m.setAccessible(true);
return m.invoke(companion, text);
} catch (Throwable t) {
return null;
}
}
}
