package com.chenan.flymebobo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/** v643: 信息卡自学（wei 定：不加开关，开 AI 就默
 * 认学；只属于轻气泡，经典那边不碰）——AI 兜底认出
 * 本地没认出的票/单/账单后，把「这个应用 + 这种标
 * 题长相 → 这种卡」记成本地规则（learned_rules
 * .json，公共目录，SystemUI 可读）。下次同形状直
 * 接按种类走本地解析出卡，不再麻烦 AI。 */
public class LearnedRules {

    private static JSONArray cache;
    private static long cacheMtime = -1;

    private static File file() {
        return new File(SettingsStore.DIR_PUBLIC
                + "/learned_rules.json");
    }

    /** 标题形状：数字串压成 #、空白归一，让「11月
     * 账单」和「12月账单」长一个样。 */
    public static String shapeOf(String title) {
        if (title == null) {
            return "";
        }
        String t = title.trim().replaceAll("\\d+", "#");
        t = t.replaceAll("\\s+", " ");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

private static long cacheAt;

    private static JSONArray load() {
        // v1204: 与 LearnedTags 同病同治——裸读/裸写
        // 公共目录被分区存储拦，改稳健读（su 兜底）。
        File f = file();
        long mt = 0;
        try {
            mt = f.exists() ? f.lastModified() : 0;
        } catch (Throwable ignored) {
        }
        long now = System.currentTimeMillis();
        if (cache != null && mt != 0
                && mt == cacheMtime) {
            return cache;
        }
        if (cache != null && mt == 0
                && now - cacheAt < 30000) {
            return cache;
        }
        JSONArray arr = new JSONArray();
        String s = SettingsStore.readTextRobust(
                f.getAbsolutePath());
        try {
            if (s != null && !s.trim().isEmpty()) {
                arr = new JSONArray(s);
            }
        } catch (Throwable ignored) {
        }
        cache = arr;
        cacheMtime = mt;
        cacheAt = now;
        return arr;
    }

    /** 命中返回种类（train/flight/courier/bill）。 */
    public static String matchKind(String pkg,
            String title) {
        if (pkg == null || title == null) {
            return null;
        }
        String shape = shapeOf(title);
        if (shape.isEmpty()) {
            return null;
        }
        JSONArray arr = load();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r != null && pkg.equals(
                    r.optString("pkg", ""))
                    && shape.equals(
                            r.optString("shape", ""))) {
                String kind = r.optString("kind", "");
                return kind.isEmpty() ? null : kind;
            }
        }
        return null;
    }

    public static int count() {
        return load().length();
    }

    /** 学一条：同应用同形状不重复记；上限 30 条，
     * 满了丢最老的。 */
    public static void learn(
            android.content.Context ctx, String pkg,
            String title, String kind) {
        if (pkg == null || pkg.isEmpty() || kind == null
                || kind.isEmpty()
                || "none".equals(kind)) {
            return;
        }
        String shape = shapeOf(title);
        if (shape.isEmpty()) {
            return;
        }
        try {
            JSONArray arr = load();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r != null && pkg.equals(
                        r.optString("pkg", ""))
                        && shape.equals(
                                r.optString("shape", ""))) {
                    return;
                }
            }
            JSONObject r = new JSONObject();
            r.put("pkg", pkg);
            r.put("shape", shape);
            r.put("kind", kind);
            arr.put(r);
            while (arr.length() > 30) {
                arr.remove(0);
            }
            boolean ok = SettingsStore.writeTextRobust(
                    ctx, file(), arr.toString());
            FileLog.i("LearnedRules save ok=" + ok
                    + " total=" + arr.length());
            if (ok) {
                cache = arr;
                try {
                    cacheMtime = file().lastModified();
                } catch (Throwable ignored) {
                    cacheMtime = 0;
                }
                cacheAt = System.currentTimeMillis();
            } else {
                cache = null;
                cacheMtime = -1;
                cacheAt = 0;
            }
        } catch (Throwable ignored) {
        }
    }
}
