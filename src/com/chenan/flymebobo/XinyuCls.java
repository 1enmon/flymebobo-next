package com.chenan.flymebobo;

import android.content.Context;

/** v1248: 心语大类下的九个语音小类（用 AI 的发
 * 声类全归心语，wei 2026-12-14 定）。v1250:
 * 摘要摘出（wei 2026-12-14 19:43 定「摘要是摘
 * 要、不归心语」，做法二各独立）：剩八个语音
 * 小类，SUMMARY 从 IDS/NAMES/OFF_LINES 撤掉，
 * 摘要的 AI 开关 aiCls_summary 改归管家 › 摘要
 * 页；出声开关全部在声音 › 念什么
 * （v1253-voice：本地开关归声音，AI 开关留管
 * 家）。SUMMARY
 * 常量本身保留——只是 aiCls_summary 的键别名，
 * NotificationService 的摘要规则版兜底分支仍
 * 读 XinyuCls.aiOn(ctx, SUMMARY)，键与行为不
 * 动。v1253：早报小类已摘除（wei 2026-12-14
 * 定），剩 7 个语音小类。v1257：12 条并入场景心
 * 语（wei 2026-12-15 定）——巡检/下班＋10 条新
 * 功能页面不展示、只在后台由场景心语 aiCls_scene
 * 统一管理；心语页语音小类剩 5 行（场景心语/今日
 * 闲话/到家问候/恶劣天气/待办 AI 生成档），每行一
 * 个 AI 开关；IDS/NAMES/OFF_LINES 里的 PATROL/
 * OFFWORK 留着（提示词简报键与 offLine 口径仍用）。
 * v1254：出声开关只留
 * 两个总开关（心语发声 voiceXinyu／摘要发声
 * voiceSummary），每小类出声开关已合掉——心语
 * 发声管心语 7 小类＋10 条新功能，摘要发声管
 * 摘要三类；两键同级、各管各的大类，互不隶属、
 * 不互相拦（心语和摘要同级，wei 2026-12-15
 * 补充）。每小类一个 AI 开关（aiCls_<小类>，
 * 默认全开），是 AI 总开关 aiEnabled 之下的二
 * 级开关；出声只剩两个总开关，只管出不出声、
 * 不管生不生成。
 *
 * 关了走哪条路（分析文档 §九，做法 A：待办提
 * 醒按档拆，AI 生成档归心语、固定句档留到时提
 * 醒；到家问候/恶劣天气的本地兜底记为小类内分
 * 支）：
 * 场景心语/今日闲话/巡检/下班——不生成、不念；
 * 到家问候——走固定句「欢迎回家」；
 * 恶劣天气——走判定原句；
 * 待办 AI 生成档——回落到时提醒固定句档。
 * （摘要关了走规则版摘要——这条随类走，见管
 * 家 › 摘要页的 aiCls_summary 行副文案。）
 * 到家问候总开关 voiceHomeHello 与 aiCls_home
 * 是两层：voiceHomeHello 关＝问候管线全停（固
 * 定句也不念）；aiCls_home 关＝只停现编、固定
 * 句照念。不要混成一个。 */
public final class XinyuCls {

    public static final String SCENE = "scene";
    public static final String CHAT = "chat";
    public static final String HOME = "home";
    public static final String PATROL = "patrol";
    public static final String OFFWORK = "offwork";
    public static final String WEATHER = "weather";
    public static final String SUMMARY = "summary";
    public static final String TODOAI = "todoai";

    public static final String[] IDS = {
            SCENE, CHAT, HOME, PATROL, OFFWORK,
            WEATHER, TODOAI};

    public static final String[] NAMES = {
            "场景心语", "今日闲话", "到家问候",
            "巡检提醒", "下班提醒", "恶劣天气",
            "待办提醒 · AI 生成档"};

    /** AI 开关关了走哪条路（开关副文案与面板
     * 兜底共用这一份口径）。 */
    public static final String[] OFF_LINES = {
            "关了不生成、不念",
            "关了不生成、不念",
            "关了走固定句「欢迎回家」",
            "关了不生成、不念",
            "关了不生成、不念",
            "关了走判定原句，照常播报",
            "关了回落到时提醒固定句档，到点照样提醒"};

    // v1254: 10 条新功能场景（wei 2026-12-14 定
    // 「全部都加」）——id/名独立成表，不进 IDS
    // （7 小类计数与 OFF_LINES 不动）。v1257: 12
    // 条并入场景心语（wei 2026-12-15 定）——心语
    // 页新功能区 10 行 AI 开关与巡检/下班两行已
    // 撤，12 条页面不展示、只在后台由场景心语
    // aiCls_scene 统一管理（分流见 Notification-
    // Service.handleScenePrep；12 条的 aiCls_<id>
    // 旧键留作迁移兼容、无人再读）；简报键、取数
    // 口、场景分流都留着，走场景心语那条线。
    // 出声走心语发声（voiceXinyu）一扇门，不另
    // 设每条出声开关。AI 开关关了不生成不念；
    // 「心语发声」关了只拦出声不拦生成、药丸照
    // 闪；AI 总开关关了 12 条跟着全停；场景／免
    // 打扰／安静时段照旧拦时机。
    public static final String NEW_LISTEN = "listen";
    public static final String NEW_RESTOCK = "restock";
    public static final String NEW_GOWORK = "go-work";
    public static final String NEW_MEDS = "meds";
    public static final String NEW_WEEKEND = "weekend";
    public static final String NEW_PAYDAY = "payday";
    public static final String NEW_SHOP_ARRIVE = "shop-arrive";
    public static final String NEW_SIT_LONG = "sit-long";
    public static final String NEW_SHOP_VISIT = "shop-visit";
    public static final String NEW_RELAY = "relay";
    // v1329: 追剧推荐（歌剧风格体系·剧那路）。
    public static final String NEW_DRAMA = "drama";

    public static final String[] NEW_IDS = {
            NEW_LISTEN, NEW_RESTOCK, NEW_GOWORK,
            NEW_MEDS, NEW_WEEKEND, NEW_PAYDAY,
            NEW_SHOP_ARRIVE, NEW_SIT_LONG,
            NEW_SHOP_VISIT, NEW_RELAY, NEW_DRAMA};

    public static final String[] NEW_NAMES = {
            "常听推荐", "补货提醒", "出门前通勤提醒",
            "吃药喝水提醒", "周末休闲推荐", "发薪日提醒",
            "商家到达转告", "久坐提醒",
            "常去的店到店提醒", "提醒别人复述", "追剧推荐"};

    public static boolean isNewFeature(String scene) {
        if (scene == null) {
            return false;
        }
        for (String id : NEW_IDS) {
            if (id.equals(scene)) {
                return true;
            }
        }
        return false;
    }

    public static String newNameOf(String scene) {
        for (int i = 0; i < NEW_IDS.length; i++) {
            if (NEW_IDS[i].equals(scene)) {
                return NEW_NAMES[i];
            }
        }
        return scene;
    }

    private XinyuCls() {
    }

    public static String aiKey(String clsId) {
        return "aiCls_" + clsId;
    }

    public static String nameOf(String clsId) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(clsId)) return NAMES[i];
        }
        return clsId;
    }

    public static String offLineOf(String clsId) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(clsId)) return OFF_LINES[i];
        }
        return "";
    }

    /** 某小类 AI 开关开着（默认全开）。 */
    public static boolean aiOn(Context ctx, String clsId) {
        try {
            return ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE)
                    .getBoolean(aiKey(clsId), true);
        } catch (Throwable t) {
            return true;
        }
    }

    /** v1268: AI 总开关是否开着（默认开；aiEnabled，
     * 与 FeatureFlags.aiEnabled 同键同口径）。 */
    public static boolean masterOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE)
                    .getBoolean("aiEnabled", true);
        } catch (Throwable t) {
            return true;
        }
    }

    /** v1268: 播报润色门——AI 总开关开着、且场景心语
     * AI 开关（aiCls_scene）开着，才把播报先交给心
     * 语写一句；任一关着都念本地版。不新增开关。 */
    public static boolean polishOn(Context ctx) {
        return masterOn(ctx) && aiOn(ctx, SCENE);
    }

    // v1249: speakOn() 已删——全树无人调用（真正读
    // voiceCls 的是 FeatureFlags.voiceCls_* 字段）。
    // v1251: aiGenOn() 已删——同样零调用的死代码。
    // v1254: voiceKey() 已删——同样零调用（每小类
    // 出声开关已合进心语发声／摘要发声两键，旧键
    // 字面量只剩迁移代码）。
}
