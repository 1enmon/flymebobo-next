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
                {AiPrompts.KEY_MORNING, AiPrompts.MORNING_DEFAULT},
                {AiPrompts.KEY_DIGEST, AiPrompts.DIGEST_DEFAULT},
                {AiPrompts.KEY_WEEKLY, AiPrompts.WEEKLY_DEFAULT},
                {AiPrompts.KEY_NUDGE, AiPrompts.NUDGE_DEFAULT},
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

    /** 一份 prefs → JSONObject（标量逐字带类型；
     * Set 等非标量跳过——这些 prefs 里没有）。 */
    private static JSONObject prefsToJson(SharedPreferences p,
            boolean aiGroup) {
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
     * buildPayloadString）。 */
    public static JSONObject buildPayload(Context ctx) {
        JSONObject root = new JSONObject();
        try {
            root.put("app", APP_TAG);
            root.put("version", FORMAT_VERSION);
            root.put("exportedAt", System.currentTimeMillis());
            JSONObject settings = new JSONObject();
            settings.put("features", prefsToJson(
                    ctx.getSharedPreferences("flymebobo_features",
                            Context.MODE_PRIVATE), false));
            settings.put("ai", prefsToJson(
                    ctx.getSharedPreferences(AiPrompts.PREFS,
                            Context.MODE_PRIVATE), true));
            settings.put("rules", prefsToJson(
                    ctx.getSharedPreferences(AppRules.PREFS,
                            Context.MODE_PRIVATE), false));
            settings.put("scene", prefsToJson(
                    ctx.getSharedPreferences(SceneExceptions.PREFS,
                            Context.MODE_PRIVATE), false));
            settings.put("games", prefsToJson(
                    ctx.getSharedPreferences(GamePackages.PREFS,
                            Context.MODE_PRIVATE), false));
            settings.put("tempsilence", prefsToJson(
                    ctx.getSharedPreferences(TempSilence.PREFS,
                            Context.MODE_PRIVATE), false));
            settings.put("sound", prefsToJson(
                    ctx.getSharedPreferences(SoundRules.PREFS,
                            Context.MODE_PRIVATE), false));
            // v977: morning 组装后剥掉自定义天气接口
            // 地址键——地址里含用户自己的天气 Token、
            // 密文存 prefs，与 aiKey 同级红线：不进备
            // 份导出（自检里另有键名+密文全文双保险）。
            JSONObject morningJson = prefsToJson(
                    ctx.getSharedPreferences(MorningReceiver.PREFS,
                            Context.MODE_PRIVATE), false);
            morningJson.remove(MorningReceiver.PREF_WX_URL);
            settings.put("morning", morningJson);
            root.put("settings", settings);
            JSONObject prompts = new JSONObject();
            for (String[] kv : promptKeysAndDefaults()) {
                prompts.put(kv[0], AiPrompts.get(ctx, kv[0], kv[1]));
            }
            root.put("prompts", prompts);
        } catch (Throwable ignored) {
        }
        return root;
    }

    /** 导出统一出口：组装 → 序列化 → 自检。
     * 自检不过返回 null（调用方报「已中止」）。 */
    public static String buildPayloadString(Context ctx) {
        try {
            String json = buildPayload(ctx).toString();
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
