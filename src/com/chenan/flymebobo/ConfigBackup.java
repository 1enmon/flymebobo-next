package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;

/**
 * v843: 配置导入导出（wei 2026-11-30 定，预览
 * pei-zhi-dao-ru-dao-chu-yu-yun-duan-bei-fen 定稿）——
 * 本地导入导出用的 JSON 载荷：
 *
 * {app:"flymebobo", version:1, exportedAt:<ms>,
 *  settings:{features/ai/rules/scene/games/
 *  tempsilence/sound/morning}, prompts:{…}}
 *
 * settings 各组 = 对应 prefs 文件的逐字快照（带类型），
 * 与 SettingsStore 镜像同一批数据源（features /
 * apprules / sceneexc / gamelist / tempsilence /
 * soundrules），外加 flymebobo_ai（AI 设置）与
 * flymebobo_morning（早报时间/城市）。prompts =
 * AiPrompts 全部键的当前生效值（没改过的存默认词，
 * 预览口径）。
 *
 * 硬红线（wei 定：AI Key 不进备份）：
 * - flymebobo_ai 组装时跳过 "aiKey"（AiKey 密文所在
 *   键）与全部提示词键（提示词只走 prompts 组）；
 * - 通知内容、时光机记录、流水、AI 记忆本都不在
 *   任何一组里（它们不在这些 prefs 中）。
 * 写出/上传前还有一道自检（selfCheck）：把序列化
 * 结果重新解析，逐组核对键名里没有 aiKey，并全文
 * 扫描本机存着的 aiKey 密文——命中任何一项直接
 * 中止，宁可不备份也不能把 Key 带出去。自检只做
 * 字符串比对，密文不解密、不落日志。
 *
 * v1151: 导出分段（wei 定）——导出永远先弹逐项
 * 选择（普通设置 / 皮肤与外观 / 敏感段），敏感
 * 段默认不勾；哪怕功能全开（v1358 安全开关取
 * 消），也不构成对导出的任何预授权。敏感段 =
 * 安全区与验证码两功能的开关状态 + 高德 Key 密文
 * （amapKey，此前随 ai 组整组进文件，本版起归
 * 敏感段）。aiKey 与自定义天气接口地址维持硬
 * 排除，勾了敏感段也不进文件。
 */
public final class ConfigBackup {

    public static final String APP_TAG = "flymebobo";
    public static final int FORMAT_VERSION = 1;

    /** AI Key 所在 prefs 键名——载荷里永不许出现。 */
    private static final String AI_KEY_PREF = "aiKey";

    private ConfigBackup() {
    }

    /** 提示词全部键 → 各自默认词（与
     * PromptSettingsActivity 的口径一致；摘要默认词
     * 在 NotificationService）。 */
    public static String[][] promptKeysAndDefaults() {
        return new String[][]{
                {AiPrompts.KEY_SUMMARY,
                        NotificationService.SUMMARY_PROMPT_DEFAULT},
                {AiPrompts.KEY_TAGS, AiPrompts.TAGS_DEFAULT},
                {AiPrompts.KEY_DIGEST, AiPrompts.DIGEST_DEFAULT},
                {AiPrompts.KEY_WEEKLY, AiPrompts.WEEKLY_DEFAULT},
                {AiPrompts.KEY_NUDGE, AiPrompts.NUDGE_DEFAULT},
                {AiPrompts.KEY_XINYU, AiPrompts.XINYU_DEFAULT},
                {AiPrompts.KEY_WORKOFF, AiPrompts.WORKOFF_DEFAULT},
                {AiPrompts.KEY_SEVERE_WX, AiPrompts.SEVERE_WX_DEFAULT},
                {AiPrompts.KEY_HOME_GREET, AiPrompts.HOME_GREET_DEFAULT},
                {AiPrompts.KEY_TODOAI, AiPrompts.TODOAI_DEFAULT},
                {AiPrompts.KEY_WX_ADVICE,
                        AiPrompts.WX_ADVICE_DEFAULT},
                {AiPrompts.KEY_POLISH_REMIND,
                        AiPrompts.POLISH_REMIND_DEFAULT},
                {AiPrompts.KEY_POLISH_NOTIF,
                        AiPrompts.POLISH_NOTIF_DEFAULT},
                {AiPrompts.KEY_TODAY, AiPrompts.TODAY_DEFAULT},
                {AiPrompts.KEY_TODO, AiPrompts.TODO_DEFAULT},
                {AiPrompts.KEY_MEMORY, AiPrompts.MEMORY_DEFAULT},
                {AiPrompts.KEY_INFO, AiPrompts.INFO_DEFAULT},
                {AiPrompts.KEY_MANUAL, AiPrompts.MANUAL_DEFAULT},
                {AiPrompts.KEY_LYRIC, AiPrompts.LYRIC_DEFAULT},
        };
    }

    private static boolean isPromptKey(String key) {
        for (String[] kv : promptKeysAndDefaults()) {
            if (kv[0].equals(key)) {
                return true;
            }
        }
        return false;
    }

    // v1151: 导出分段（wei 定：永远逐项由用户自
    // 己选，功能全开也不预授权导出；v1358 安全开
    // 关取消）——普通设置 / 皮肤与外观 / 敏感段三段，
    // 敏感段默认不勾、用户亲手勾了才进文件。
    // 皮肤与外观段（features 组内）：选皮三件 +
    // 面板样式打包串 + 旧白模式键，外加含 Skin
    // 的键名兜底。
    private static boolean isAppearanceKey(String k) {
        return "commonSkin".equals(k)
                || "festSkinManual".equals(k)
                || "festSkinManualDay".equals(k)
                || "festSkinDismissed".equals(k)
                || "lightPanelWhite".equals(k)
                || "lightPanelStyle".equals(k)
                || k.contains("Skin");
    }

    // 敏感段·开关状态（features 组内）：两功能开
    // 关本身。v1153: 安全区九逐项键退役（合并为
    // 安全开关一个），分类表同步摘除——旧备份文
    // 件里若带九键，导入后无人消费、自然失效。
    // v1358: 安全开关取消（wei 2026-12-23），本
    // 处安全开关一键摘除——旧备份文件里若带该键，
    // 导入后无人消费、自然失效。
    private static boolean isSensitiveFeatureKey(String k) {
        return "aiVcodeFallback".equals(k)
                || "voiceVcodeSpeak".equals(k);
    }

    // 敏感段·钥匙（ai 组内）：高德 Key 密文键——
    // v1150 前一直随 ai 组整组进文件，v1151 起归
    // 敏感段，未勾敏感段就不出文件。AI Key
    //（aiKey）与自定义天气接口地址仍是硬排除，
    // 勾了敏感段也不进（既定红线不随分段变）。
    private static final String AMAP_KEY_PREF = "amapKey";

    /** 一份 prefs → JSONObject（标量逐字带类型；
     * Set 等非标量跳过——这些 prefs 里没有）。
     * v1151: groupKind 0=features / 1=ai / 2=其他，
     * 按三段勾选过滤（其他组整组归普通设置段，
     * 由 buildPayload 决定放不放）。 */
    private static JSONObject prefsToJson(SharedPreferences p,
            boolean aiGroup, int groupKind,
            boolean general, boolean appearance,
            boolean sensitive) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                String k = e.getKey();
                Object v = e.getValue();
                if (k == null || v == null) {
                    continue;
                }
                if (aiGroup) {
                    // 硬红线：Key 与提示词不进 settings.ai
                    //（提示词走 prompts 组）。
                    if (AI_KEY_PREF.equals(k) || isPromptKey(k)) {
                        continue;
                    }
                    // v1151: 高德 Key 密文归敏感段。
                    if (AMAP_KEY_PREF.equals(k)) {
                        if (!sensitive) {
                            continue;
                        }
                    } else if ("aiTtsClones".equals(k)
                            || "aiTtsVoice".equals(k)) {
                        // v1154: 克隆名单与通道音色归
                        // 敏感段——克隆 uri 是用户平台
                        // 账号侧的音色标识（离开账号配
                        // 同一把 Key 才可用，Key 本体
                        // 永不进文件），不随普通设置默
                        // 认勾选出文件；未勾敏感段时导
                        // 入侧也无从恢复，名单回空。
                        if (!sensitive) {
                            continue;
                        }
                    } else if (!general) {
                        continue;
                    }
                }
                if (groupKind == 0) {
                    if (isAppearanceKey(k)) {
                        if (!appearance) {
                            continue;
                        }
                    } else if (isSensitiveFeatureKey(k)) {
                        if (!sensitive) {
                            continue;
                        }
                    } else if (!general) {
                        continue;
                    }
                }
                if (v instanceof Boolean || v instanceof Integer
                        || v instanceof Long || v instanceof Float
                        || v instanceof Double
                        || v instanceof String) {
                    o.put(k, v);
                }
            }
        } catch (Throwable ignored) {
        }
        return o;
    }

    /** 组装完整载荷（未过自检——外部一律走
     * buildPayloadString）。无参版 = 普通设置 +
     * 皮肤与外观、不含敏感段（v1151 的安全缺省）。 */
    public static JSONObject buildPayload(Context ctx) {
        return buildPayload(ctx, true, true, false);
    }

    /** v1151: 按段组装——general 段含 rules /
     * scene / games / tempsilence / sound /
     * morning / prompts 与 features、ai 两组的普
     * 通键；appearance 只影响 features 组的外观
     * 键；sensitive 只影响 features 组的敏感开关
     * 状态与 ai 组的高德 Key 密文。文件里落一份
     * sections 标记，写明本份文件含哪几段。 */
    public static JSONObject buildPayload(Context ctx,
            boolean general, boolean appearance,
            boolean sensitive) {
        JSONObject root = new JSONObject();
        try {
            root.put("app", APP_TAG);
            root.put("version", FORMAT_VERSION);
            root.put("exportedAt", System.currentTimeMillis());
            JSONObject sections = new JSONObject();
            sections.put("general", general);
            sections.put("appearance", appearance);
            sections.put("sensitive", sensitive);
            root.put("sections", sections);
            JSONObject settings = new JSONObject();
            settings.put("features", prefsToJson(
                    ctx.getSharedPreferences("flymebobo_features",
                            Context.MODE_PRIVATE), false, 0,
                    general, appearance, sensitive));
            settings.put("ai", prefsToJson(
                    ctx.getSharedPreferences(AiPrompts.PREFS,
                            Context.MODE_PRIVATE), true, 1,
                    general, appearance, sensitive));
            if (general) {
                settings.put("rules", prefsToJson(
                        ctx.getSharedPreferences(AppRules.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true));
                settings.put("scene", prefsToJson(
                        ctx.getSharedPreferences(
                                SceneExceptions.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true));
                settings.put("games", prefsToJson(
                        ctx.getSharedPreferences(
                                GamePackages.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true));
                settings.put("tempsilence", prefsToJson(
                        ctx.getSharedPreferences(
                                TempSilence.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true));
                settings.put("sound", prefsToJson(
                        ctx.getSharedPreferences(
                                SoundRules.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true));
                // v977: morning 组装后剥掉自定义天气
                // 接口地址键——地址里含用户自己的天气
                // Token、密文存 prefs，与 aiKey 同级红
                // 线：不进备份导出（自检里另有键名+密
                // 文全文双保险）。v1151 分段不改此条。
                JSONObject morningJson = prefsToJson(
                        ctx.getSharedPreferences(
                                MorningReceiver.PREFS,
                                Context.MODE_PRIVATE), false, 2,
                        true, true, true);
                morningJson.remove(MorningReceiver.PREF_WX_URL);
                settings.put("morning", morningJson);
            }
            root.put("settings", settings);
            if (general) {
                JSONObject prompts = new JSONObject();
                for (String[] kv : promptKeysAndDefaults()) {
                    prompts.put(kv[0], AiPrompts.get(ctx,
                            kv[0], kv[1]));
                }
                root.put("prompts", prompts);
            }
        } catch (Throwable ignored) {
        }
        return root;
    }

    /** 导出统一出口：组装 → 序列化 → 自检。
     * 自检不过返回 null（调用方报「已中止」）。
     * 无参版不含敏感段（见 buildPayload）。 */
    public static String buildPayloadString(Context ctx) {
        return buildPayloadString(ctx, true, true, false);
    }

    /** v1151: 按段导出统一出口（段勾选由调用方
     * 的逐项选择对话框给）。 */
    public static String buildPayloadString(Context ctx,
            boolean general, boolean appearance,
            boolean sensitive) {
        try {
            String json = buildPayload(ctx, general,
                    appearance, sensitive).toString();
            if (!selfCheck(ctx, json)) {
                try {
                    FileLog.i("ConfigBackup self-check FAILED,"
                            + " export aborted");
                } catch (Throwable ignored) {
                }
                return null;
            }
            return json;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 自检：① 重新解析后逐组键名核对——任何一组里
     * 出现 aiKey 键即不合格；② 全文扫描本机存着的
     * aiKey 密文（只比对、不解密、不打印）。 */
    public static boolean selfCheck(Context ctx, String json) {
        if (json == null || json.isEmpty()) {
            return false;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONObject settings = root.optJSONObject("settings");
            if (settings != null) {
                Iterator<String> groups = settings.keys();
                while (groups.hasNext()) {
                    JSONObject g = settings.optJSONObject(
                            groups.next());
                    if (g == null) {
                        continue;
                    }
                    if (g.has(AI_KEY_PREF)) {
                        return false;
                    }
                    // v977: 自定义天气接口地址键同理，
                    // 任何一组里出现即不合格。
                    if (g.has(MorningReceiver.PREF_WX_URL)) {
                        return false;
                    }
                }
            }
            JSONObject prompts = root.optJSONObject("prompts");
            if (prompts != null && prompts.has(AI_KEY_PREF)) {
                return false;
            }
            String stored = "";
            try {
                stored = ctx.getSharedPreferences(AiPrompts.PREFS,
                        Context.MODE_PRIVATE)
                        .getString(AI_KEY_PREF, "");
            } catch (Throwable ignored) {
            }
            if (stored != null && stored.length() >= 8
                    && json.contains(stored)) {
                return false;
            }
            // v977: 自定义天气接口地址的密文同理全文
            // 扫描（只比对、不解密、不打印）。
            String wxStored = "";
            try {
                wxStored = ctx.getSharedPreferences(
                        MorningReceiver.PREFS,
                        Context.MODE_PRIVATE)
                        .getString(
                                MorningReceiver.PREF_WX_URL,
                                "");
            } catch (Throwable ignored) {
            }
            if (wxStored != null && wxStored.length() >= 8
                    && json.contains(wxStored)) {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 校验外来文件：不是轻气泡的备份 / 版本不对 /
     * 结构坏了，返回一句人话原因；合格返回 null。 */
    public static String validateError(JSONObject root) {
        if (root == null) {
            return "文件读不出来或不是 JSON";
        }
        if (!APP_TAG.equals(root.optString("app", ""))) {
            return "这不是轻气泡导出的配置文件";
        }
        if (root.optInt("version", -1) != FORMAT_VERSION) {
            return "备份版本不对，这份文件用不了";
        }
        if (root.optJSONObject("settings") == null
                && root.optJSONObject("prompts") == null) {
            return "文件里没有可恢复的设置";
        }
        return null;
    }

    /** 把一组 JSON 逐字写回 prefs（按 JSON 类型分型
     * 落盘，与设置页写的是同一批 prefs 文件）。
     * aiGroup=true 时死活不写 aiKey——外来文件就算
     * 塞了这个键也丢掉，本机 Key 纹丝不动。 */
    private static void jsonToPrefs(SharedPreferences p,
            JSONObject o, boolean aiGroup) {
        if (o == null) {
            return;
        }
        try {
            SharedPreferences.Editor ed = p.edit();
            Iterator<String> keys = o.keys();
            boolean any = false;
            while (keys.hasNext()) {
                String k = keys.next();
                if (aiGroup && AI_KEY_PREF.equals(k)) {
                    continue;
                }
                Object v = o.opt(k);
                if (v == null || v == JSONObject.NULL) {
                    continue;
                }
                if (v instanceof Boolean) {
                    ed.putBoolean(k, (Boolean) v);
                } else if (v instanceof Integer) {
                    ed.putInt(k, (Integer) v);
                } else if (v instanceof Long) {
                    ed.putLong(k, (Long) v);
                } else if (v instanceof Double) {
                    ed.putFloat(k, ((Double) v).floatValue());
                } else if (v instanceof String) {
                    ed.putString(k, (String) v);
                } else {
                    continue;
                }
                any = true;
            }
            if (any) {
                ed.commit();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 应用一份载荷（本地导入）：
     * 各组写回原 prefs → 提示词写回 flymebobo_ai →
     * SettingsStore.saveAll 重写镜像 → 发
     * ACTION_RELOAD_SETTINGS 让 SystemUI/NS 按平日
     * 通道重载 → 早报按新时间重排闹钟。全程不碰
     * aiKey（构造 + jsonToPrefs 双保险）。 */
    public static boolean applyPayload(Context ctx,
            JSONObject root) {
        if (validateError(root) != null) {
            return false;
        }
        try {
            JSONObject settings = root.optJSONObject("settings");
            if (settings != null) {
                jsonToPrefs(ctx.getSharedPreferences(
                        "flymebobo_features",
                        Context.MODE_PRIVATE),
                        settings.optJSONObject("features"), false);
                jsonToPrefs(ctx.getSharedPreferences(
                        AiPrompts.PREFS, Context.MODE_PRIVATE),
                        settings.optJSONObject("ai"), true);
                jsonToPrefs(ctx.getSharedPreferences(
                        AppRules.PREFS, Context.MODE_PRIVATE),
                        settings.optJSONObject("rules"), false);
                jsonToPrefs(ctx.getSharedPreferences(
                        SceneExceptions.PREFS,
                        Context.MODE_PRIVATE),
                        settings.optJSONObject("scene"), false);
                jsonToPrefs(ctx.getSharedPreferences(
                        GamePackages.PREFS, Context.MODE_PRIVATE),
                        settings.optJSONObject("games"), false);
                jsonToPrefs(ctx.getSharedPreferences(
                        TempSilence.PREFS, Context.MODE_PRIVATE),
                        settings.optJSONObject("tempsilence"),
                        false);
                jsonToPrefs(ctx.getSharedPreferences(
                        SoundRules.PREFS, Context.MODE_PRIVATE),
                        settings.optJSONObject("sound"), false);
                // v977: 导入同理剥掉自定义天气接口地址
                // 键——外来文件就算塞了也丢掉，本机地址
                // 纹丝不动（与 aiKey 的双保险同口径）。
                JSONObject morningIn =
                        settings.optJSONObject("morning");
                if (morningIn != null) {
                    morningIn.remove(
                            MorningReceiver.PREF_WX_URL);
                }
                jsonToPrefs(ctx.getSharedPreferences(
                        MorningReceiver.PREFS,
                        Context.MODE_PRIVATE),
                        morningIn, false);
            }
            JSONObject prompts = root.optJSONObject("prompts");
            if (prompts != null) {
                // 只收已知提示词键，外来多余键不落盘。
                SharedPreferences ai = ctx.getSharedPreferences(
                        AiPrompts.PREFS, Context.MODE_PRIVATE);
                SharedPreferences.Editor ed = ai.edit();
                boolean any = false;
                for (String[] kv : promptKeysAndDefaults()) {
                    String v = prompts.optString(kv[0], null);
                    if (v != null) {
                        ed.putString(kv[0], v);
                        any = true;
                    }
                }
                if (any) {
                    ed.commit();
                }
            }
            try {
                MorningReceiver.reschedule(ctx);
            } catch (Throwable ignored) {
            }
            SettingsStore.saveAll(ctx);
            try {
                ctx.sendBroadcast(new Intent(
                        NotificationService
                                .ACTION_RELOAD_SETTINGS));
            } catch (Throwable ignored) {
            }
            try {
                FileLog.i("ConfigBackup applied ok");
            } catch (Throwable ignored) {
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

}
