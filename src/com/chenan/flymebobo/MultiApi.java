package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * v1200: 多 API 架构（wei 定版）——API 卡片只是
 * 展示与管理（名称/类型/接口地址/Key/增删编辑），
 * 本身不承担选择、不设默认选中；选择全在功能行
 * （心语/摘要/打标/手动识别·文字/手动识别·图片/
 * 语音/超级 Aicy/任务机器人逐行选卡＋模型，全部
 * 自选，未选明示未选，
 * 不偷偷指默认卡）。
 * v1234: 不再有全局免费优先/付费优先开关（wei
 * 定，与设置页重设计预览通道口径一致）——每行
 * 自己选：选系统 AI·免费（Assign.free=true）就
 * 借道先行、失败回落该行保留的付费卡＋模型；
 * 选付费卡就直走付费、不先借道、失败不回借道。
 * 存量一次性迁移（rowFree1234）：普通行按旧全
 * 局 aiChannel、语音行按旧借道优先开关、超级
 * Aicy/任务机器人行按旧供血模式落 free，迁完
 * 摘 aiChannel 键。
 *
 * 存储分册：独立账本 flymebobo_multiapi，不混旧
 * flymebobo_ai 整表回写。Key 经 AiKey 加密落盘，
 * 不进日志、导出不带（ConfigBackup 不收本账本）。
 * 旧自带 Key 配置首次迁移为一张卡＋各功能现选
 * 模型（显式指派，非默认），零丢失；旧键保留作
 * 未迁移调用点（歌词/验证码兜底等）的投影面。
 */
public final class MultiApi {

    public static final String PREFS = "flymebobo_multiapi";

    public static final String TYPE_SILICON = "siliconflow";
    public static final String TYPE_MIMO = "mimo";
    public static final String TYPE_CUSTOM = "custom";

    public static final String FN_XINYU = "xinyu";
    public static final String FN_SUMMARY = "summary";
    public static final String FN_TAG = "tag";
    /** v1200 旧单行键，只作 v1201 拆行迁移源，
     *  不再出现在功能行/调用点。 */
    public static final String FN_MANUAL = "manual";
    /** v1201: 手动识别拆两行（wei 令）——文字行
     *  管选中文字/分享文本（及 OCR 文字，见交付
     *  说明归属表），图片行管识屏圈选/图片。 */
    public static final String FN_MANUAL_TEXT =
            "manual_text";
    public static final String FN_MANUAL_IMAGE =
            "manual_image";
    public static final String FN_VOICE = "voice";
    public static final String FN_AICY = "aicy";
    public static final String FN_ROBOT = "robot";
    /** v1315: 分析专用行——没有专属通道的分析活
     *  （自学习三项、信息核对、验证码 AI 兜底、待办
     *  AI 确认、天气分析）统一走这里；通知润色走摘
     *  要行，不进这里。 */
    public static final String FN_ANALYSIS = "analysis";

    public static final String[] FNS = {
            FN_XINYU, FN_SUMMARY, FN_TAG,
            FN_ANALYSIS,
            FN_MANUAL_TEXT, FN_MANUAL_IMAGE,
            FN_VOICE, FN_AICY, FN_ROBOT};
    public static final String[] FN_NAMES = {
            "心语", "摘要", "打标", "分析", "手动识别·文字",
            "手动识别·图片", "语音", "超级 Aicy",
            "任务机器人"};

    public static final String MIMO_BASE =
            "https://api.xiaomimimo.com/v1";
    public static final String MIMO_BASE_TP =
            "https://token-plan-cn.xiaomimimo.com/v1";
    public static final String MIMO_MODEL =
            "mimo-v2.5-tts";
    public static final String MIMO_DESIGN_MODEL =
            "mimo-v2.5-tts-voicedesign";
    public static final String MIMO_CLONE_MODEL =
            "mimo-v2.5-tts-voiceclone";
    public static final String[] MIMO_VOICES = {
            "冰糖", "茉莉", "苏打", "白桦",
            "Mia", "Chloe", "Milo", "Dean"};
    public static final String[] MIMO_VOICE_NAMES = {
            "冰糖 · 中文女声", "茉莉 · 中文女声",
            "苏打 · 中文男声", "白桦 · 中文男声",
            "Mia · 英文女声", "Chloe · 英文女声",
            "Milo · 英文男声", "Dean · 英文男声"};

    private MultiApi() {
    }

    public static final class Card {
        public String id = "";
        public String name = "";
        public String type = TYPE_CUSTOM;
        public String base = "";
        public String keyEnc = "";

        public String key() {
            String k = AiKey.decrypt(keyEnc);
            return k == null ? "" : k.trim();
        }

        /** tp- 前缀 Key 走 Token Plan 域名（地址
         *  未手改时自动识别，wei 预览定版）。 */
        public String effectiveBase() {
            String b = base == null ? "" : base.trim();
            if (TYPE_MIMO.equals(type)
                    && key().startsWith("tp-")
                    && (b.isEmpty()
                            || MIMO_BASE.equals(b))) {
                return MIMO_BASE_TP;
            }
            return b;
        }
    }

    public static final class Assign {
        /** v1234: 本行选了系统 AI·免费。cardId/
         *  model/voice 仍保留该行付费配置作回落。 */
        public boolean free = false;
        public String cardId = "";
        public String model = "";
        public String voice = "";
        /** 一句话设计音色描述（语音行小米用）。 */
        public String voiceDesc = "";
    }

    public static final class Resolved {
        public Card card;
        public String model = "";
        public String voice = "";
        public String voiceDesc = "";

        public boolean ready() {
            return card != null
                    && !card.key().isEmpty()
                    && !card.effectiveBase().isEmpty();
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, 0);
    }

    // ---- 迁移（首次：旧自带 Key → 卡＋显式指派） ----

    public static synchronized void ensureMigrated(
            Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            if (p.getBoolean("migrated", false)) {
                splitManual1201(ctx, p);
                migrateRowFree1234(ctx, p);
                migrateAnalysis1315(ctx, p);
                return;
            }
            SharedPreferences ai = ctx
                    .getSharedPreferences(
                            "flymebobo_ai", 0);
            String base = ai.getString("aiBase", "");
            String keyEnc = ai.getString("aiKey", "");
            boolean silicon = base != null
                    && base.contains("siliconflow");
            List<Card> cards = new ArrayList<Card>();
            Card c1 = new Card();
            c1.id = "card1";
            c1.name = silicon ? "硅基流动" : "自带 Key";
            c1.type = silicon ? TYPE_SILICON
                    : TYPE_CUSTOM;
            c1.base = base == null ? "" : base;
            c1.keyEnc = keyEnc == null ? "" : keyEnc;
            cards.add(c1);
            Card c2 = new Card();
            c2.id = "card2";
            c2.name = "小米 MiMo";
            c2.type = TYPE_MIMO;
            c2.base = MIMO_BASE;
            cards.add(c2);
            Card c3 = new Card();
            c3.id = "card3";
            c3.name = "自定义";
            c3.type = TYPE_CUSTOM;
            cards.add(c3);

            // v1234: 新迁移即按行落 free（口径同
            // migrateRowFree1234），不留全局优先。
            boolean legacyFree = "aicy".equals(
                    ai.getString("aiChannel", "aicy"));
            android.content.SharedPreferences feats =
                    ctx.getSharedPreferences(
                            "flymebobo_features", 0);
            boolean voiceFree = feats.getBoolean(
                    "voiceBorrow", true);
            boolean aicyFree = !"key".equals(
                    feats.getString("agentSwapMode",
                            "free"));
            boolean robotFree = !"paid".equals(
                    feats.getString("robotBrainMode",
                            "free"));
            String model = ai.getString("aiModel", "");
            String fast = ai.getString("aiModelFast", "");
            String manual = ai.getString(
                    "aiManualModel", "");
            JSONObject assign = new JSONObject();
            putAssign(assign, FN_XINYU, c1.id, model,
                    "", "", legacyFree);
            putAssign(assign, FN_SUMMARY, c1.id, model,
                    "", "", legacyFree);
            putAssign(assign, FN_TAG, c1.id,
                    fast == null || fast.trim().isEmpty()
                            ? model : fast, "", "", legacyFree);
            // v1315: 分析行与摘要行同卡同模型起步（免费
            // 优先），用户可在通道组单独换卡/换模型。
            putAssign(assign, FN_ANALYSIS, c1.id, model,
                    "", "", legacyFree);
            // v1201: 更早旧配置（自带 Key 卡手动识别
            // 模型）迁移同样落文字、图片两行，零丢失。
            String manualModel = manual == null
                    || manual.trim().isEmpty()
                    ? model : manual;
            putAssign(assign, FN_MANUAL_TEXT, c1.id,
                    manualModel, "", "", legacyFree);
            putAssign(assign, FN_MANUAL_IMAGE, c1.id,
                    manualModel, "", "", legacyFree);
            putAssign(assign, FN_VOICE, c1.id,
                    ai.getString("aiTtsModel",
                            OwnKeyTts.MODEL_DEFAULT),
                    ai.getString("aiTtsVoice", ""), "",
                    voiceFree);
            putAssign(assign, FN_AICY, c1.id, model,
                    "", "", aicyFree);
            putAssign(assign, FN_ROBOT, c1.id,
                    manual == null
                            || manual.trim().isEmpty()
                            ? model : manual, "", "", robotFree);
            p.edit()
                    .putString("cards", cardsToJson(cards))
                    .putString("assign",
                            assign.toString())
                    .putBoolean("migrated", true)
                    .putBoolean("split1201", true)
                    .putBoolean("rowFree1234", true)
                    .apply();
            ai.edit().remove("aiChannel").apply();
            FileLog.i("MultiApi migrated cards=3"
                    + " base=" + (silicon
                            ? "siliconflow" : "custom"));
        } catch (Throwable t) {
            FileLog.i("MultiApi migrate fail " + t);
        }
    }

    /** v1201 拆行迁移：v1200 原「手动识别」指派
     *  同时落到文字、图片两行，零丢失；已有的新
     *  行不覆盖（只补缺），迁完摘旧键防串。 */
    private static void splitManual1201(Context ctx,
            SharedPreferences p) {
        try {
            if (p.getBoolean("split1201", false)) {
                return;
            }
            JSONObject all = new JSONObject(
                    p.getString("assign", "{}"));
            JSONObject old = all.optJSONObject(FN_MANUAL);
            if (old != null) {
                if (all.optJSONObject(FN_MANUAL_TEXT)
                        == null) {
                    all.put(FN_MANUAL_TEXT,
                            new JSONObject(old.toString()));
                }
                if (all.optJSONObject(FN_MANUAL_IMAGE)
                        == null) {
                    all.put(FN_MANUAL_IMAGE,
                            new JSONObject(old.toString()));
                }
                all.remove(FN_MANUAL);
            }
            p.edit().putString("assign", all.toString())
                    .putBoolean("split1201", true)
                    .apply();
            FileLog.i("MultiApi split1201 manual->"
                    + "manual_text+manual_image"
                    + " hadOld=" + (old != null));
        } catch (Throwable t) {
            FileLog.i("MultiApi split1201 fail " + t);
        }
    }

    /** v1234 一次性迁移：旧全局优先/语音借道优先/
     *  供血模式 -> 每行 free。已落 free 的行不覆盖
     *  （只在 rowFree1234 未置位时跑一次）；迁完摘
     *  aiChannel，语音/供血镜像键同步为行选择的
     *  内部镜像（SystemUI/Aicy 进程仍读它们）。 */
    private static void migrateRowFree1234(
            Context ctx, SharedPreferences p) {
        try {
            if (p.getBoolean("rowFree1234", false)) {
                return;
            }
            SharedPreferences ai = ctx
                    .getSharedPreferences(
                            "flymebobo_ai", 0);
            SharedPreferences feats = ctx
                    .getSharedPreferences(
                            "flymebobo_features", 0);
            boolean legacyFree = "aicy".equals(
                    ai.getString("aiChannel", "aicy"));
            JSONObject all = new JSONObject(
                    p.getString("assign", "{}"));
            for (String fn : FNS) {
                JSONObject o = all.optJSONObject(fn);
                if (o == null) {
                    o = new JSONObject();
                    all.put(fn, o);
                }
                if (!o.has("free")) {
                    boolean f = legacyFree;
                    if (FN_VOICE.equals(fn)) {
                        f = feats.getBoolean(
                                "voiceBorrow", true);
                    } else if (FN_AICY.equals(fn)) {
                        f = !"key".equals(feats
                                .getString(
                                        "agentSwapMode",
                                        "free"));
                    } else if (FN_ROBOT.equals(fn)) {
                        f = !"paid".equals(feats
                                .getString(
                                        "robotBrainMode",
                                        "free"));
                    }
                    o.put("free", f);
                }
            }
            p.edit().putString("assign", all.toString())
                    .putBoolean("rowFree1234", true)
                    .apply();
            ai.edit().remove("aiChannel").apply();
            syncRowMirrors(ctx);
            FileLog.i("MultiApi rowFree1234 migrated"
                    + " legacyFree=" + legacyFree);
        } catch (Throwable t) {
            FileLog.i("MultiApi rowFree1234 fail " + t);
        }
    }

    /** v1315 分析行一次性迁移：已迁移过的设备在
     *  ensureMigrated 早返路里补一行。摘要行在就跟摘
     *  要行同卡同模型（免费优先），摘要行也没有就落
     *  空卡、free=true（resolve 为空时调用方走 legacy
     *  回落）；已有分析行的不覆盖（用户自己选过的不
     *  动）。只跑一次，落旗 analysisRow1315。 */
    private static void migrateAnalysis1315(
            Context ctx, SharedPreferences p) {
        try {
            if (p.getBoolean("analysisRow1315", false)) {
                return;
            }
            JSONObject all = new JSONObject(
                    p.getString("assign", "{}"));
            if (all.optJSONObject(FN_ANALYSIS) == null) {
                JSONObject sum =
                        all.optJSONObject(FN_SUMMARY);
                JSONObject o = new JSONObject();
                if (sum != null) {
                    o = new JSONObject(sum.toString());
                } else {
                    o.put("card", "");
                    o.put("model", "");
                }
                o.put("free", true);
                all.put(FN_ANALYSIS, o);
                p.edit().putString("assign",
                        all.toString()).apply();
                FileLog.i("MultiApi analysis1315 added"
                        + " fromSummary=" + (sum != null));
            }
            p.edit().putBoolean("analysisRow1315", true)
                    .apply();
        } catch (Throwable t) {
            FileLog.i("MultiApi analysis1315 fail " + t);
        }
    }

    /** v1234: 行选择 -> 旧镜像键（voiceBorrow =
     *  语音行选免费；agentSwapMode/robotBrainMode
     *  = 超级 Aicy/任务机器人行选免费/付费）。
     *  镜像只供 SystemUI/Aicy 进程读，不再有 UI
     *  开关写它们。 */
    public static void syncRowMirrors(Context ctx) {
        try {
            boolean voiceFree = assign(ctx, FN_VOICE)
                    .free;
            boolean aicyFree = assign(ctx, FN_AICY)
                    .free;
            boolean robotFree = assign(ctx, FN_ROBOT)
                    .free;
            ctx.getSharedPreferences(
                    "flymebobo_features", 0).edit()
                    .putBoolean("voiceBorrow", voiceFree)
                    .putString("agentSwapMode",
                            aicyFree ? "free" : "key")
                    .putString("robotBrainMode",
                            robotFree ? "free" : "paid")
                    .commit();
            SettingsStore.saveAll(ctx);
            android.content.Intent i =
                    new android.content.Intent(
                            "com.chenan.flymebobo"
                                    + ".FEATURE_TOGGLE");
            i.putExtra("key", "voiceBorrow");
            i.putExtra("enabled", voiceFree);
            ctx.sendBroadcast(i);
        } catch (Throwable t) {
            FileLog.i("MultiApi syncRowMirrors fail "
                    + t);
        }
    }

    /** v1234: 本行是否选了系统 AI·免费。 */
    public static boolean isFree(Context ctx,
            String fn) {
        return assign(ctx, fn).free;
    }

    /** 任一行选了免费（借道异常提醒/风险文案用）。 */
    public static boolean anyFree(Context ctx) {
        for (String fn : FNS) {
            if (isFree(ctx, fn)) {
                return true;
            }
        }
        return false;
    }

    /** 任一行选了付费卡（体检「当前走这条」用）。 */
    public static boolean anyPaid(Context ctx) {
        for (String fn : FNS) {
            Assign a = assign(ctx, fn);
            if (!a.free && a.cardId != null
                    && !a.cardId.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void putAssign(JSONObject o,
            String fn, String cardId, String model,
            String voice, String desc) throws Exception {
        putAssign(o, fn, cardId, model, voice, desc,
                false);
    }

    private static void putAssign(JSONObject o,
            String fn, String cardId, String model,
            String voice, String desc, boolean free)
            throws Exception {
        JSONObject a = new JSONObject();
        a.put("card", cardId == null ? "" : cardId);
        a.put("model", model == null ? "" : model);
        a.put("voice", voice == null ? "" : voice);
        a.put("desc", desc == null ? "" : desc);
        a.put("free", free);
        o.put(fn, a);
    }

    // ---- 卡片读写 ----

    public static List<Card> cards(Context ctx) {
        ensureMigrated(ctx);
        List<Card> out = new ArrayList<Card>();
        try {
            JSONArray arr = new JSONArray(prefs(ctx)
                    .getString("cards", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Card c = new Card();
                c.id = o.optString("id", "");
                c.name = o.optString("name", "");
                c.type = o.optString("type",
                        TYPE_CUSTOM);
                c.base = o.optString("base", "");
                c.keyEnc = o.optString("key", "");
                out.add(c);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String cardsToJson(List<Card> cards)
            throws Exception {
        JSONArray arr = new JSONArray();
        for (Card c : cards) {
            JSONObject o = new JSONObject();
            o.put("id", c.id);
            o.put("name", c.name);
            o.put("type", c.type);
            o.put("base", c.base);
            o.put("key", c.keyEnc);
            arr.put(o);
        }
        return arr.toString();
    }

    public static void saveCards(Context ctx,
            List<Card> cards) {
        try {
            prefs(ctx).edit()
                    .putString("cards",
                            cardsToJson(cards))
                    .apply();
        } catch (Throwable t) {
            FileLog.i("MultiApi saveCards fail " + t);
        }
        project(ctx);
    }

    public static Card cardById(Context ctx,
            String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (Card c : cards(ctx)) {
            if (id.equals(c.id)) {
                return c;
            }
        }
        return null;
    }

    // ---- 功能指派读写 ----

    public static Assign assign(Context ctx, String fn) {
        ensureMigrated(ctx);
        Assign a = new Assign();
        try {
            JSONObject all = new JSONObject(prefs(ctx)
                    .getString("assign", "{}"));
            JSONObject o = all.optJSONObject(fn);
            if (o != null) {
                a.cardId = o.optString("card", "");
                a.model = o.optString("model", "");
                a.voice = o.optString("voice", "");
                a.voiceDesc = o.optString("desc", "");
                a.free = o.optBoolean("free", false);
            }
        } catch (Throwable ignored) {
        }
        return a;
    }

    public static void saveAssign(Context ctx,
            String fn, Assign a) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject all = new JSONObject(
                    p.getString("assign", "{}"));
            putAssign(all, fn, a.cardId, a.model,
                    a.voice, a.voiceDesc, a.free);
            p.edit().putString("assign",
                    all.toString()).apply();
            FileLog.i("MultiApi assign fn=" + fn
                    + " free=" + a.free
                    + " card=" + a.cardId
                    + " model=" + a.model);
        } catch (Throwable t) {
            FileLog.i("MultiApi saveAssign fail " + t);
        }
        project(ctx);
        if (FN_VOICE.equals(fn)
                || FN_AICY.equals(fn)
                || FN_ROBOT.equals(fn)) {
            syncRowMirrors(ctx);
        }
    }

    /** 解析功能当前设置：未选回 null（明示未选，
     *  不指默认卡）。 */
    public static Resolved resolve(Context ctx,
            String fn) {
        Assign a = assign(ctx, fn);
        Card c = cardById(ctx, a.cardId);
        if (c == null) {
            return null;
        }
        Resolved r = new Resolved();
        r.card = c;
        r.model = a.model == null ? ""
                : a.model.trim();
        r.voice = a.voice == null ? ""
                : a.voice.trim();
        r.voiceDesc = a.voiceDesc == null ? ""
                : a.voiceDesc.trim();
        return r;
    }

    // ---- 我的音色（设计音色双存：描述＋样本） ----

    /** 行格式 JSON 数组：{name,desc,sampleB64}。
     *  样本为生成音频的 base64（复用优先走
     *  voiceclone，样本缺失回描述现生成）。 */
    public static JSONArray myVoices(Context ctx) {
        try {
            return new JSONArray(prefs(ctx)
                    .getString("myVoices", "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static void saveMyVoice(Context ctx,
            String name, String desc, String sampleB64) {
        try {
            JSONArray arr = myVoices(ctx);
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("desc", desc);
            o.put("sample", sampleB64 == null
                    ? "" : sampleB64);
            arr.put(o);
            prefs(ctx).edit().putString("myVoices",
                    arr.toString()).apply();
        } catch (Throwable t) {
            FileLog.i("MultiApi saveMyVoice fail " + t);
        }
    }

    // ---- 投影：旧键面（未迁移调用点继续可用） ----

    /** 把摘要/打标/识别/语音指派投影回旧
     *  flymebobo_ai 键；语音镜像同步。投影只写
     *  旧键、不反读，多 API 账本是源头。 */
    public static void project(Context ctx) {
        try {
            SharedPreferences ai = ctx
                    .getSharedPreferences(
                            "flymebobo_ai", 0);
            SharedPreferences.Editor e = ai.edit();
            Resolved sum = resolve(ctx, FN_SUMMARY);
            if (sum != null) {
                e.putString("aiBase",
                        sum.card.effectiveBase());
                e.putString("aiKey", sum.card.keyEnc);
                if (!sum.model.isEmpty()) {
                    e.putString("aiModel", sum.model);
                }
            }
            Resolved tag = resolve(ctx, FN_TAG);
            if (tag != null) {
                e.putString("aiModelFast", tag.model);
            }
            // v1201: aiManualModel 历史语义只服务图
            // 片链，投影源改图片行；文字行不投影旧键
            // （调用点直读指派，不许串）。
            Resolved man = resolve(ctx, FN_MANUAL_IMAGE);
            if (man != null) {
                e.putString("aiManualModel", man.model);
            }
            Resolved voi = resolve(ctx, FN_VOICE);
            if (voi != null) {
                e.putString("aiTtsModel", voi.model);
                e.putString("aiTtsVoice", voi.voice);
            }
            e.apply();
            OwnKeyTtsBridge.syncMirror(ctx, "multiapi");
        } catch (Throwable t) {
            FileLog.i("MultiApi project fail " + t);
        }
    }

    /** v1201 推荐模型（wei 令恢复）：按功能＋卡
     *  类型给，推荐只是置顶标注，全部自选与手填
     *  不变，/models 全量清单仍可展开选。小米卡
     *  非语音行无已知文本模型名，返回空（UI 明示
     *  并给展开/手填，不编造模型名）。 */
    public static String[] recommended(String fn,
            String cardType) {
        if (TYPE_MIMO.equals(cardType)) {
            if (FN_VOICE.equals(fn)) {
                return new String[]{MIMO_MODEL,
                        MIMO_DESIGN_MODEL,
                        MIMO_CLONE_MODEL};
            }
            return new String[0];
        }
        if (TYPE_SILICON.equals(cardType)) {
            if (FN_VOICE.equals(fn)) {
                return OwnKeyTts.MODEL_PRESETS.clone();
            }
            if (FN_TAG.equals(fn)
                    || FN_MANUAL_IMAGE.equals(fn)
                    || FN_ROBOT.equals(fn)) {
                return new String[]{
                        "Qwen/Qwen3-VL-8B-Instruct"};
            }
            if (FN_MANUAL_TEXT.equals(fn)) {
                return new String[]{
                        "Qwen/Qwen2.5-32B-Instruct",
                        "LoRA/Qwen/Qwen2.5-32B-Instruct"};
            }
            // 心语/摘要/超级 Aicy
            return new String[]{
                    "LoRA/Qwen/Qwen2.5-32B-Instruct",
                    "Qwen/Qwen2.5-32B-Instruct"};
        }
        // 自定义卡：通用推荐名（该接口未必有此模型，
        // 展开全量/手填照常）
        if (FN_VOICE.equals(fn)) {
            return new String[]{
                    OwnKeyTts.MODEL_COSY, "tts-1"};
        }
        if (FN_MANUAL_IMAGE.equals(fn)
                || FN_ROBOT.equals(fn)) {
            return new String[]{"gpt-4o",
                    "Qwen/Qwen3-VL-8B-Instruct"};
        }
        if (FN_TAG.equals(fn)) {
            return new String[]{"gpt-4o-mini",
                    "deepseek-chat"};
        }
        return new String[]{"deepseek-chat",
                "gpt-4o-mini",
                "Qwen/Qwen2.5-32B-Instruct"};
    }

    public static String typeName(String type) {
        if (TYPE_SILICON.equals(type)) {
            return "硅基流动";
        }
        if (TYPE_MIMO.equals(type)) {
            return "小米 MiMo";
        }
        return "自定义 OpenAI 兼容";
    }

    public static boolean isMimoVoice(String v) {
        if (v == null) {
            return false;
        }
        for (String id : MIMO_VOICES) {
            if (id.equals(v)) {
                return true;
            }
        }
        return false;
    }
}
