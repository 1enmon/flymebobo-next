package com.chenan.flymebobo;

import java.lang.reflect.Field;

/**
 * v928: Agent 换供血的配置面（自探针 SwapClient.Config
 * 移植，配置来源换成模块自家通道）：
 *
 * - 开关/模式（agentSwap / agentSwapMode）走
 *   SettingsStore 镜像文件兜底读（Aicy 进程可直读，
 *   与 SystemUI 同路），App 进程还没推送时闸门也
 *   不会认错。
 * - Key/接口地址/模型复用 Ai 卡现有字段（flymebobo_ai
 *   的 aiKey/aiBase/aiModel），由 App 进程（Notifi-
 *   cationService）解密后经 ACTION_AICY_SWAPCFG 广
 *   播整包推送（只在内存里，不落盘、不进镜像——
 *   Key 是 AndroidKeyStore 加密存的，Aicy 进程换个
 *   UID 解不开，只能由 App 进程递明文）。
 * - load() 返回当前快照（推送到达后以推送为准），
 *   每请求调用、零 IO。
 *
 * 默认值口径（wei 2026-12-02 定双通道）：模式默认
 * free（免费优先），总开关默认关（探针口径）。
 *
 * v955: 同包多带一个 robotTool（「Aicy 任务机器
 * 人」开关，键 aicyRobotTool，默认关）——机器人
 * 工具 dispatch_task_robot 的门控第二位（Robot-
 * Tool 的门 = enabled && robotTool），走同一条
 * 镜像兜底 + 整包推送通道。
 *
 * v956: 同包再带任务机器人换供血三位——brainSwap
 * （开关，键 robotBrainSwap，默认关；与 robotTool
 * 互不从属）、brainMode（免费 free / 自费 paid，
 * 键 robotBrainMode，默认 free）、visionModel
 * （自费腿的视觉模型名，NS 按 aiManualModel 优
 * 先、空回退 aiModel 的口径推送——模块内一个视
 * 觉模型口径，不新开第二个模型字段）。决策层在
 * RobotBrain，门 = brainSwap（不再叠 enabled）。
 */
public final class AgentSwapConfig {
    public static final String MODE_KEY = "key";
    public static final String MODE_FREE = "free";

    private AgentSwapConfig() {
    }

    static final class Config {
        boolean enabled;
        boolean robotTool;
        boolean brainSwap;
        String brainMode = "free";
        String visionModel = "";
        String key = "";
        String model = "deepseek-chat";
        String base = "https://api.deepseek.com";
        String mode = MODE_FREE;
        String via = "none";

        boolean freeMode() {
            return MODE_FREE.equals(mode);
        }

        boolean brainPaid() {
            return "paid".equals(brainMode);
        }

        String tuple() {
            return via + "|" + enabled + "|" + model + "|" + base
                    + "|" + key.length() + "|" + mode
                    + "|" + robotTool
                    + "|" + brainSwap + "|" + brainMode
                    + "|" + visionModel;
        }
    }

    private static volatile Config current;
    private static volatile String lastTuple = "";

    // v960: 供血灯的装配见证位——AgentSwap 在 fork
    // hook 与 clean hook 各自装好后各点一次，
    // update() 的 ack 行把结论带回 NS（SupplyWit-
    // ness 摘录落盘、App 侧点灯）。只记结论，不改
    // 任何换供血工作逻辑。
    private static volatile boolean forkHookOk;
    private static volatile boolean cleanHookOk;

    static void noteForkHookOk() {
        forkHookOk = true;
    }

    static void noteCleanHookOk() {
        cleanHookOk = true;
    }

    static boolean hooksOk() {
        return forkHookOk && cleanHookOk;
    }

    /** 当前配置快照。首次调用时用镜像文件兜底值建
     *  底（只有开关/模式，Key 等推送）。 */
    static Config load() {
        Config c = current;
        if (c != null) {
            return c;
        }
        synchronized (AgentSwapConfig.class) {
            if (current == null) {
                Config m = new Config();
                m.via = "mirror";
                try {
                    Boolean en = SettingsStore.fileFeature(
                            "agentSwap");
                    m.enabled = en != null && en.booleanValue();
                } catch (Throwable ignored) {
                }
                try {
                    String mode = SettingsStore
                            .fileFeatureString("agentSwapMode");
                    m.mode = MODE_KEY.equals(mode)
                            ? MODE_KEY : MODE_FREE;
                } catch (Throwable ignored) {
                }
                try {
                    Boolean rt = SettingsStore.fileFeature(
                            "aicyRobotTool");
                    m.robotTool = rt != null
                            && rt.booleanValue();
                } catch (Throwable ignored) {
                }
                try {
                    Boolean bs = SettingsStore.fileFeature(
                            "robotBrainSwap");
                    m.brainSwap = bs != null
                            && bs.booleanValue();
                } catch (Throwable ignored) {
                }
                try {
                    String bm = SettingsStore
                            .fileFeatureString(
                                    "robotBrainMode");
                    m.brainMode = "paid".equals(bm)
                            ? "paid" : "free";
                } catch (Throwable ignored) {
                }
                current = m;
                lastTuple = m.tuple();
                SwapLog.i("SWAP2 config via=mirror enabled="
                        + m.enabled + " mode=" + m.mode
                        + " robotTool=" + m.robotTool
                        + " brainSwap=" + m.brainSwap
                        + " brainMode=" + m.brainMode
                        + " (key/base/model await push)");
            }
            return current;
        }
    }

    /** App 进程整包推送到达（ACTION_AICY_SWAPCFG）。 */
    static void update(boolean enabled, String mode,
            String key, String base, String model,
            boolean robotTool) {
        update(enabled, mode, key, base, model,
                robotTool, false, "free", "");
    }

    /** v956: 整包推送（含机器人换供血三位）。 */
    static void update(boolean enabled, String mode,
            String key, String base, String model,
            boolean robotTool, boolean brainSwap,
            String brainMode, String visionModel) {
        Config c = new Config();
        c.via = "push";
        c.enabled = enabled;
        c.robotTool = robotTool;
        c.brainSwap = brainSwap;
        c.brainMode = "paid".equals(brainMode)
                ? "paid" : "free";
        c.visionModel = visionModel == null ? ""
                : visionModel.trim();
        c.mode = MODE_KEY.equals(mode) ? MODE_KEY : MODE_FREE;
        c.key = key == null ? "" : key;
        c.base = base == null || base.trim().isEmpty()
                ? "https://api.deepseek.com" : base.trim();
        c.model = model == null || model.trim().isEmpty()
                ? "deepseek-chat" : model.trim();
        current = c;
        // v960: 每次推送都回一声 ack（不去重，与下
        // 面的变化日志分开）——供血灯靠它判活：进
        // 程在、配置已应用、钩子装配结论都在这一
        // 行里，NS 侧 SupplyWitness 摘录落盘。
        SwapLog.i("SWAP2 config ack enabled=" + c.enabled
                + " hooks=" + (hooksOk() ? "ok" : "miss")
                + " brainSwap=" + c.brainSwap);
        String t = c.tuple();
        if (!t.equals(lastTuple)) {
            lastTuple = t;
            SwapLog.i("SWAP2 config via=push enabled="
                    + c.enabled + " mode=" + c.mode
                    + " model=" + c.model
                    + " baseHost=" + hostOf(c.base)
                    + " keyLen=" + c.key.length()
                    + " robotTool=" + c.robotTool
                    + " brainSwap=" + c.brainSwap
                    + " brainMode=" + c.brainMode
                    + " visionModel=" + c.visionModel);
        }
    }

    private static String hostOf(String url) {
        try {
            String h = new java.net.URL(url).getHost();
            return h == null ? "?" : h;
        } catch (Throwable t) {
            return "?";
        }
    }

    /** 自探针 SwapClient 移植：从装箱的 kotlin.Result
     *  里掏出 Throwable（值在时返回 null）。AicyVision
     *  收流解包用。 */
    static Throwable resultException(ClassLoader cl,
            Object boxed) {
        if (boxed == null) {
            return null;
        }
        try {
            Class<?> r = Class.forName("kotlin.Result",
                    false, cl);
            for (String name : new String[]{
                    "exceptionOrNull-impl",
                    "getExceptionOrNull"}) {
                try {
                    Object ex = r.getMethod(name,
                            Object.class).invoke(null, boxed);
                    return ex instanceof Throwable
                            ? (Throwable) ex : null;
                } catch (NoSuchMethodException ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        if (boxed.getClass().getName().equals(
                "kotlin.Result$Failure")) {
            Object ex = fld(boxed, "exception");
            return ex instanceof Throwable
                    ? (Throwable) ex : null;
        }
        return null;
    }

    private static Object fld(Object o, String name) {
        if (o == null) {
            return null;
        }
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) {
            return null;
        }
    }
}
