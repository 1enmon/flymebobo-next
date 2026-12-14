package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v1227 面板问答卡通用机制（wei 定：就放行程卡
 * 那边——信息卡下方临时卡，占竖屏 5 条中 1 条，
 * 答完消失，不新增第五类常驻卡）。
 *
 * 总原则（wei 2026-12-12 连定）：有问题就问，
 * 没问题主动学习；实在是拿不定再来问。先主动
 * 学习、自己判，证据够就转正记牢，只有实在拿
 * 不定（证据矛盾 / 长期暂定不转正 / 两种可能
 * 势均力敌）才出卡问 wei，能自己定的不问。
 * 问题排队一张张问（一次一张、答完下一张），
 * 每日上限只排队不压没（超限的留到明天继续
 * 问），上限可调（默认 2，设置→心语里改）。
 *
 * 存储分册：问答状态（冷却/划掉次数/每日计数/
 * 上限）独占 flymebobo_panelask 一册；答复落账
 * 各归其账——关系走 XinyuPeopleTodo、标签走
 * LearnedTags 词表、常去地走 flymebobo_places
 * manualFreqPlaces + AiMemory places、常点走
 * AiMemory habits，本类不混写别册的整表。 */
public final class PanelAsk {

    public static final String PREFS =
            "flymebobo_panelask";
    public static final int CAP_DEFAULT = 2;
    public static final int CAP_UNLIMITED = -1;

    private PanelAsk() {
    }

    public static final class Candidate {
        public String id;
        public String kind; // relation/tag/place/shop
        public String title;
        public String body;
        public String evidence = "";
        public final List<String> optLabels =
                new ArrayList<>();
        public final List<String> optValues =
                new ArrayList<>();
        // 落账载荷
        public String name = "";
        public String pkg = "";
        public String word = "";
        public String tagA = "";
        public String tagB = "";
        public String text = "";
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    public static int dailyCap(Context ctx) {
        try {
            return prefs(ctx).getInt("dailyCap",
                    CAP_DEFAULT);
        } catch (Throwable t) {
            return CAP_DEFAULT;
        }
    }

    public static void setDailyCap(Context ctx, int cap) {
        prefs(ctx).edit().putInt("dailyCap", cap).apply();
        FileLog.i("PanelAsk dailyCap=" + cap);
    }

    private static JSONObject state(Context ctx) {
        try {
            return new JSONObject(prefs(ctx).getString(
                    "state", "{}"));
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static void saveState(Context ctx,
            JSONObject s) {
        prefs(ctx).edit().putString("state",
                s.toString()).apply();
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(
                        new java.util.Date());
    }

    private static JSONArray shownToday(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!today().equals(p.getString("shownDate", ""))) {
            return new JSONArray();
        }
        try {
            return new JSONArray(p.getString(
                    "shownIds", "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /** 卡真正在面板里露面时记每日计数（同一题
     * 当天重复露面只算一次）。 */
    public static void markShown(Context ctx, String id) {
        try {
            JSONArray a = shownToday(ctx);
            for (int i = 0; i < a.length(); i++) {
                if (id.equals(a.optString(i))) return;
            }
            a.put(id);
            prefs(ctx).edit()
                    .putString("shownDate", today())
                    .putString("shownIds", a.toString())
                    .apply();
            JSONObject s = state(ctx);
            JSONObject e = s.optJSONObject(id);
            if (e == null) e = new JSONObject();
            if (e.optLong("firstShownTs", 0) <= 0) {
                e.put("firstShownTs",
                        System.currentTimeMillis());
                s.put(id, e);
                saveState(ctx, s);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean gated(Context ctx, String id) {
        JSONObject e = state(ctx).optJSONObject(id);
        if (e == null) return false;
        if (e.optBoolean("blocked", false)) return true;
        long now = System.currentTimeMillis();
        if (now < e.optLong("cooldownUntil", 0)) {
            return true;
        }
        // v1243（wei 补定：常驻到答完为止）：「露面满
        // 3 天没答就撤下冷却 7 天」整段撤掉——未答的卡
        // 不再因放着没答被自动藏起，只答完/划掉/稍后
        // 再说（用户亲手动作）才离场。
        return false;
    }

    private static boolean capReached(Context ctx,
            String id) {
        int cap = dailyCap(ctx);
        if (cap == CAP_UNLIMITED) return false;
        JSONArray a = shownToday(ctx);
        for (int i = 0; i < a.length(); i++) {
            if (id.equals(a.optString(i))) return false;
        }
        return a.length() >= cap;
    }

    private static boolean shownTodayContains(Context ctx,
            String id) {
        JSONArray a = shownToday(ctx);
        for (int i = 0; i < a.length(); i++) {
            if (id.equals(a.optString(i))) return true;
        }
        return false;
    }

    /** 队首候选：一次一张。每日上限到了就排队
     * 到明天，不压没。
     * v1243（wei 补定：问答卡常驻到答完为止）：
     * 已露面未答的题常驻——它今天已经露过面，
     * 不占新题名额，每次开面板都照常返回；新题
     * 且当日新露面名额满了才排队明天，但不再整
     * 队堵死——继续往后找已露面未答的老题，老题
     * 在就先问老题。根因：旧口径里 capReached 按
     * 「当天已露面题数」算、且一满就整队 return
     * null，队首一换题（新证据进来）露面计数很
     * 快占满 2 个名额，未答的卡反而再也排不上，
     * 面板看不见、总览却还显示待回答。 */
    public static Candidate candidate(Context ctx) {
        try {
            SharedPreferences feats =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            if (!feats.getBoolean("aiTodayLine", true)) {
                return null;
            }
            List<Candidate> q = new ArrayList<>();
            Candidate c = tagCandidate(ctx);
            if (c != null) q.add(c);
            c = relationCandidate(ctx);
            if (c != null) q.add(c);
            c = memoryCandidate(ctx, "places", "place");
            if (c != null) q.add(c);
            c = memoryCandidate(ctx, "habits", "shop");
            if (c != null) q.add(c);
            for (Candidate x : q) {
                if (gated(ctx, x.id)) continue;
                // 已露面未答：常驻，不占新名额。
                if (shownTodayContains(ctx, x.id)) {
                    return x;
                }
                // 新题且名额满了：留到明天，继续找老题。
                if (capReached(ctx, x.id)) continue;
                return x;
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- 关系 ----------
    private static Candidate relationCandidate(
            Context ctx) {
        XinyuPeopleTodo.AskCandidate r =
                XinyuPeopleTodo.relationAskCandidate(ctx);
        if (r == null) return null;
        Candidate c = new Candidate();
        c.kind = "relation";
        c.id = "relation:" + r.name;
        c.name = r.name;
        c.title = "心语 · 想跟你确认";
        if ("conflict".equals(r.kind)
                && r.altRelations.size() >= 2) {
            c.body = "「" + r.name + "」我一会儿记成"
                    + r.altRelations.get(0)
                    + "、一会儿记成"
                    + r.altRelations.get(1)
                    + "，实在判不准——他是你的？";
            for (String rel : r.altRelations) {
                if (!c.optValues.contains(rel)) {
                    c.optLabels.add(rel);
                    c.optValues.add(rel);
                }
            }
        } else if (!r.relation.isEmpty()) {
            c.body = "「" + r.name + "」我记着像是你的"
                    + r.relation
                    + "，观察很久还没确认——对吗？";
            c.optLabels.add("是" + r.relation);
            c.optValues.add(r.relation);
        } else {
            c.body = "「" + r.name + "」常联系你，"
                    + "我观察很久还是不知道他是你的谁？";
        }
        for (String rel : XinyuPeopleTodo.RELATION_OPTS) {
            if (c.optValues.size() >= 4) break;
            if (!c.optValues.contains(rel)) {
                c.optLabels.add(rel);
                c.optValues.add(rel);
            }
        }
        c.optLabels.add("不记他");
        c.optValues.add("__block__");
        if (r.count > 0) {
            c.evidence = "出现 " + r.count
                    + " 次 · 没确认前我只叫名字、不装熟";
        }
        return c;
    }

    // ---------- 标签 ----------
    /** 实在拿不定才问：同应用同特征词两类标签
     * 都被确认过、都被纠正过、准确度都跌破 95%
     * 且确认数势均力敌。两类都过门是合法多标签，
     * 自己学不问。 */
    private static Candidate tagCandidate(Context ctx) {
        Map<String, List<JSONObject>> byWord =
                new HashMap<>();
        for (JSONObject r : LearnedTags.entries()) {
            if (r.optInt("n", 0)
                    < LearnedTags.CONFIRM_MIN) continue;
            if (r.optInt("bad", 0) < 1) continue;
            if (LearnedTags.localReady(r)) continue;
            String k = r.optString("pkg", "") + "\n"
                    + r.optString("word", "");
            List<JSONObject> l = byWord.get(k);
            if (l == null) {
                l = new ArrayList<>();
                byWord.put(k, l);
            }
            l.add(r);
        }
        for (List<JSONObject> l : byWord.values()) {
            if (l.size() < 2) continue;
            JSONObject a = l.get(0);
            JSONObject b = l.get(1);
            int na = a.optInt("n", 0);
            int nb = b.optInt("n", 0);
            int lo = Math.min(na, nb);
            int hi = Math.max(na, nb);
            if (hi <= 0 || (double) lo / hi < 0.5) {
                continue; // 一边明显占优，自己判
            }
            Candidate c = new Candidate();
            c.kind = "tag";
            c.pkg = a.optString("pkg", "");
            c.word = a.optString("word", "");
            c.tagA = a.optString("tag", "");
            c.tagB = b.optString("tag", "");
            c.id = "tag:" + c.pkg + ":" + c.word;
            c.title = "心语 · 想跟你确认";
            c.body = "带「" + c.word + "」的通知，我一会"
                    + "儿打成" + tagLabel(c.tagA)
                    + "、一会儿打成" + tagLabel(c.tagB)
                    + "，实在拿不定——算哪类？";
            c.evidence = tagLabel(c.tagA) + "确认 " + na
                    + " 次 · " + tagLabel(c.tagB)
                    + "确认 " + nb + " 次，都被纠正过";
            c.optLabels.add(tagLabel(c.tagA));
            c.optValues.add(c.tagA);
            c.optLabels.add(tagLabel(c.tagB));
            c.optValues.add(c.tagB);
            c.optLabels.add("都不是");
            c.optValues.add("__none__");
            return c;
        }
        return null;
    }

    public static String tagLabel(String key) {
        for (int i = 0; i < TagSwitches.KEYS.length; i++) {
            if (TagSwitches.KEYS[i].equals(key)) {
                return TagSwitches.LABELS[i];
            }
        }
        return key;
    }

    // ---------- 常去地 / 常点店 ----------
    /** 长期暂定不转正才问：条目暂定观察中、记下
     * 已满 14 天还没攒够证据转正。证据够的早已
     * 自动转正，不问。 */
    private static Candidate memoryCandidate(Context ctx,
            String group, String kind) {
        JSONObject mem = AiMemory.load(ctx);
        JSONArray a = mem.optJSONArray(group);
        if (a == null) return null;
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) continue;
            String text = e.optString("text", "");
            if (text.isEmpty()) continue;
            if (!XinyuEnh.isTentative(ctx, group, text)) {
                continue;
            }
            long since = parseDay(e.optString("since", ""));
            if (since <= 0
                    || now - since < 14L * 86400000L) {
                continue;
            }
            if ("place".equals(kind)) {
                if (text.contains("手动登记")
                        || text.startsWith("家")
                        || text.startsWith("工作")) {
                    continue;
                }
            } else {
                if (!text.contains("常点")) continue;
            }
            Candidate c = new Candidate();
            c.kind = kind;
            c.text = text;
            c.id = kind + ":" + text;
            c.title = "心语 · 想跟你确认";
            if ("place".equals(kind)) {
                c.name = placeName(text);
                c.body = "「" + c.name
                        + "」我观察很久还没拿准——"
                        + "这是你常去的地方吗？";
                c.optLabels.add("是常去地");
                c.optValues.add("__yes__");
                c.optLabels.add("不是");
                c.optValues.add("__no__");
            } else {
                c.name = shopName(text);
                c.body = "「" + c.name
                        + "」我观察很久还没拿准——"
                        + "这家算你常点的吗？";
                c.optLabels.add("是常点");
                c.optValues.add("__yes__");
                c.optLabels.add("不算");
                c.optValues.add("__no__");
            }
            c.evidence = "暂定观察中 · "
                    + e.optString("since", "") + " 记下";
            return c;
        }
        return null;
    }

    private static long parseDay(String s) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd",
                    Locale.US).parse(s).getTime();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String placeName(String text) {
        String t = text.trim();
        t = t.replaceFirst("^常去地[:：]", "");
        t = t.replaceFirst("^常去[:：]", "");
        int p = t.indexOf('（');
        if (p > 0) t = t.substring(0, p);
        return t.trim();
    }

    private static String shopName(String text) {
        String t = text.trim();
        t = t.replaceFirst("^常点", "");
        int p = t.indexOf('（');
        if (p > 0) t = t.substring(0, p);
        return t.trim();
    }

    // ---------- 答复落账 ----------
    /** act: choose（value 为选项值）/ dismiss
     * （划掉，进冷却，划两次永久不再问同题）/
     * snooze（稍后再说，冷却 7 天再排队）。 */
    public static void answer(Context ctx, Candidate c,
            String act, String value) {
        if (c == null || c.id == null) return;
        try {
            JSONObject s = state(ctx);
            JSONObject e = s.optJSONObject(c.id);
            if (e == null) e = new JSONObject();
            long now = System.currentTimeMillis();
            if ("dismiss".equals(act)) {
                int n = e.optInt("dismissCount", 0) + 1;
                e.put("dismissCount", n);
                e.put("firstShownTs", 0);
                if (n >= 2) {
                    e.put("blocked", true);
                } else {
                    e.put("cooldownUntil",
                            now + 7L * 86400000L);
                }
                s.put(c.id, e);
                saveState(ctx, s);
                FileLog.i("PanelAsk dismiss kind="
                        + c.kind + " n=" + n);
                return;
            }
            if ("snooze".equals(act)) {
                e.put("cooldownUntil",
                        now + 7L * 86400000L);
                e.put("firstShownTs", 0);
                s.put(c.id, e);
                saveState(ctx, s);
                FileLog.i("PanelAsk snooze kind=" + c.kind);
                return;
            }
            // choose：答完记牢，此题不再问
            e.put("blocked", true);
            e.put("answeredTs", now);
            s.put(c.id, e);
            saveState(ctx, s);
            applyChoice(ctx, c, value == null ? "" : value);
            FileLog.i("PanelAsk answered kind=" + c.kind);
        } catch (Throwable t) {
            FileLog.i("PanelAsk answer fail " + t);
        }
    }

    private static void applyChoice(Context ctx,
            Candidate c, String value) {
        if ("relation".equals(c.kind)) {
            if ("__block__".equals(value)) {
                XinyuPeopleTodo.relationAskAnswer(ctx,
                        c.name, "block", "");
            } else {
                XinyuPeopleTodo.relationAskAnswer(ctx,
                        c.name, "teach", value);
            }
        } else if ("tag".equals(c.kind)) {
            if ("__none__".equals(value)) {
                LearnedTags.removeEntry(ctx, c.pkg,
                        c.word, c.tagA);
                LearnedTags.removeEntry(ctx, c.pkg,
                        c.word, c.tagB);
            } else {
                String other = value.equals(c.tagA)
                        ? c.tagB : c.tagA;
                LearnedTags.retagEntry(ctx, c.pkg, c.word,
                        value, value);
                LearnedTags.removeEntry(ctx, c.pkg,
                        c.word, other);
            }
        } else if ("place".equals(c.kind)) {
            if ("__yes__".equals(value)) {
                XinyuEnh.markTaught(ctx, "places", c.text);
                addManualFreqPlace(ctx, c.name);
            } else {
                removeMemoryEntry(ctx, "places", c.text);
                XinyuEnh.deleteMemMark(ctx, "places",
                        c.text);
            }
        } else if ("shop".equals(c.kind)) {
            if ("__yes__".equals(value)) {
                XinyuEnh.markTaught(ctx, "habits", c.text);
            } else {
                removeMemoryEntry(ctx, "habits", c.text);
                XinyuEnh.deleteMemMark(ctx, "habits",
                        c.text);
            }
        }
    }

    private static void addManualFreqPlace(Context ctx,
            String name) {
        if (name == null || name.isEmpty()) return;
        try {
            SharedPreferences p =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            JSONArray a;
            try {
                a = new JSONArray(p.getString(
                        "manualFreqPlaces", "[]"));
            } catch (Throwable t) {
                a = new JSONArray();
            }
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && name.equals(
                        o.optString("name"))) {
                    return;
                }
            }
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("ts", System.currentTimeMillis());
            a.put(o);
            p.edit().putString("manualFreqPlaces",
                    a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static void removeMemoryEntry(Context ctx,
            String group, String text) {
        try {
            JSONObject mem = AiMemory.load(ctx);
            JSONArray a = mem.optJSONArray(group);
            if (a == null) return;
            JSONArray kept = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                JSONObject e = a.optJSONObject(i);
                if (e != null && !text.equals(
                        e.optString("text", ""))) {
                    kept.put(e);
                }
            }
            mem.put(group, kept);
            AiMemory.save(ctx, mem);
        } catch (Throwable ignored) {
        }
    }
}
