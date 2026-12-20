package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** v1329: 歌剧风格体系——归纳、推荐、反馈、最新
 * 歌剧挑选、地图美食挑店、菜名兜底，全是纯静态
 * 方法（Context 版读记忆本/播放记录/订单账，纯
 * 逻辑版不碰 Context，离线测试直接调后者）。
 * 口径（wei 2026-12-19 05:08 点头预览推荐值，
 * 数字是预览外补的、交付说明里写明等他纠）：
 * 听歌 ≥20 首、追剧 ≥5 部才下结论；某风格占比
 * ≥30% 才写「爱听／爱看」；收藏权重 ×3（暂无收
 * 藏来源，先实现、先测、 dormant）；最近 30 天
 * ×2；推荐配比八成主要风格＋两成换口味（每 5
 * 次里 1 次换口味）；歌＋剧合计每天最多主动推
 * 一次。结论进记忆本习惯类（常听：/常看：＋元
 * 数据 style 标记），开关跟场景心语，不另设。 */
public final class StyleReco {

    public static final int MIN_SONGS = 20;
    public static final int MIN_DRAMAS = 5;
    public static final int SHARE_MIN = 30;
    public static final int FAV_WEIGHT = 3;
    public static final int RECENT_DAYS = 30;
    public static final int RECENT_WEIGHT = 2;
    /** 每 5 次推荐里换口味的那一次。 */
    public static final int MIX_EVERY = 5;

    /** v1330: AI 补标一批最多几条（与自学习判定
     * 一批 10 条同口径）。 */
    public static final int AITAG_BATCH = 10;
    /** v1330: AI 补标一批最多几轮（与自学习判定
     * 3 轮同口径）。 */
    public static final int AITAG_ROUNDS = 3;
    /** v1330: 「认不准」缓存有效期（天）：到期后
     * 下次归纳时再问一次。 */
    public static final int AITAG_UNSURE_DAYS = 30;

    public static final String KIND_SONG = "song";
    public static final String KIND_DRAMA = "drama";

    private static final String PREFS = "flymebobo_places";
    private static final String KEY_FB = "styleFb";
    private static final String KEY_PICK_DATE =
            "stylePickDate";
    private static final String KEY_PICK_TOTAL =
            "stylePickTotal";
    private static final String KEY_STOPPED =
            "styleStopped";
    private static final String KEY_LATEST_SONG =
            "styleLatestSongs";
    private static final String KEY_LATEST_DRAMA =
            "styleLatestDramas";
    private static final String KEY_SKIPPED_SONG =
            "styleSkippedSongs";
    private static final String KEY_SKIPPED_DRAMA =
            "styleSkippedDramas";

    /** 听歌十种风格（预览原样，信号词照抄）。 */
    public static final String[][] SONG_STYLES = {
            {"抒情慢歌", "抒情", "慢歌", "情歌", "伤感"},
            {"流行", "流行", "Pop", "POP"},
            {"摇滚", "摇滚", "Rock", "乐队", "live", "Live"},
            {"民谣", "民谣", "Folk", "独立", "吉他弹唱"},
            {"说唱", "说唱", "嘻哈", "Hip-Hop", "HipHop",
                    "Rap", "RAP"},
            {"古风", "古风", "国风", "汉服", "江湖", "长安"},
            {"电子", "电子", "EDM", "DJ", "夜店", "蹦迪",
                    "电音"},
            {"轻音乐", "轻音乐", "纯音乐", "钢琴曲", "助眠",
                    "专注"},
            {"爵士蓝调", "爵士", "Jazz", "蓝调", "Blues",
                    "咖啡馆"},
            {"经典老歌", "经典", "老歌", "怀旧", "8090"},
    };

    /** 追剧十一种类型（预览原样，信号词照抄；
     * 综艺纪录片单独算，不混进追剧结论）。 */
    public static final String[][] DRAMA_TYPES = {
            {"悬疑犯罪", "悬疑", "犯罪", "推理", "探案",
                    "刑侦", "迷案"},
            {"古装武侠", "古装", "武侠", "江湖", "朝堂",
                    "宫廷", "武林"},
            {"都市职场", "都市", "职场", "创业", "律政",
                    "医疗"},
            {"喜剧", "喜剧", "搞笑", "爆笑", "情景喜剧"},
            {"爱情", "爱情", "言情", "甜宠", "恋爱", "偶像"},
            {"动作", "动作", "枪战", "格斗", "冒险"},
            {"科幻", "科幻", "未来", "星际", "末世"},
            {"家庭伦理", "家庭", "伦理", "婆媳", "亲情",
                    "年代"},
            {"战争谍战", "战争", "谍战", "军旅", "抗战",
                    "特工"},
            {"动画动漫", "动画", "动漫", "番剧", "国漫",
                    "日漫"},
            {"综艺纪录片", "综艺", "真人秀", "纪录片"},
    };

    /** 归纳结果（纯逻辑版与 Context 版共用）。 */
    public static final class Induct {
        public String kind = "";
        /** 结论风格（空＝还在学）。 */
        public String topStyle = "";
        public int topShare = 0;
        /** 没过 30% 结论线时的第一名（弱锚点；v1343：
         * 风格在 30% 线上下抖动时——v1342 日志：18:55/
         * 19:00 是空的，19:00:40 又是抒情流行 30%——
         * 推荐提示词里留一个弱锚点，不至于整行消失；
         * 结论仍以 concluded 为准，弱锚点只给推荐用）。 */
        public String weakStyle = "";
        public int weakShare = 0;
        public int topCount = 0;
        /** 第二风格（换口味用）。 */
        public String secondStyle = "";
        public int secondShare = 0;
        /** 已打上风格的样本数。 */
        public int tagged = 0;
        /** 其中靠 AI 补标打上的条数（信号词认不出、
         * AI 补了一个的；展示/日志用）。 */
        public int aiTagged = 0;
        /** 样本总数（含没打上风格的）。 */
        public int total = 0;
        public boolean concluded = false;
        /** 综艺纪录片另计的条数（追剧才用）。 */
        public int varietyCount = 0;
        /** 前三占比行（展示用）。 */
        public List<String> breakdown =
                new ArrayList<>();
        /** 结论依据（展示用）。 */
        public String basis = "";
        /** 还在学的原因（展示用）。 */
        public String learningWhy = "";
    }

    /** 一条证据：标题、歌手（歌才有）、是否收藏、
     * 是否最近 30 天。 */
    public static final class Evidence {
        public String title = "";
        public String artist = "";
        public boolean fav = false;
        public boolean recent = false;
    }

    /** v1330: 一条 AI 补标记录：style 为空＝AI 认
     * 不准（宁可空着，不硬标）；ts 是补标时间。 */
    public static final class AiTag {
        public String style = "";
        public long ts = 0;
    }

    private StyleReco() {
    }

    // ---------- 打风格（纯逻辑） ----------

    /** 信号词命中：文本里含该词（拉丁词不分大小
     * 写，中文直接含）。返回命中的词长，0＝没中。 */
    private static int signalHit(String text, String word) {
        if (text == null || word == null
                || word.isEmpty()) {
            return 0;
        }
        if (text.contains(word)) {
            return word.length();
        }
        String low = text.toLowerCase(
                java.util.Locale.US);
        String wl = word.toLowerCase(
                java.util.Locale.US);
        if (!wl.equals(word) && low.contains(wl)) {
            return word.length();
        }
        return 0;
    }

    /** 在一张风格表里挑：命中信号词最长的胜出，
     * 同长按表顺序（抒情慢歌在流行前面）。 */
    private static String tagInTable(String text,
            String[][] table) {
        if (text == null || text.isEmpty()) return "";
        String best = "";
        int bestLen = 0;
        for (int i = 0; i < table.length; i++) {
            for (int j = 1; j < table[i].length; j++) {
                int hit = signalHit(text, table[i][j]);
                if (hit > bestLen) {
                    bestLen = hit;
                    best = table[i][0];
                }
            }
        }
        return best;
    }

    /** 歌打风格：歌名＋歌手一起看。抒情慢歌和流行
     * 都中时叠成「抒情流行」（预览：两者叠出来的
     * 结论）；其余单归。认不准的不硬标，返回空。 */
    public static String tagSong(String title,
            String artist) {
        String text = (title == null ? "" : title)
                + " "
                + (artist == null ? "" : artist);
        boolean slow = !tagInTable(text,
                new String[][]{SONG_STYLES[0]}).isEmpty();
        boolean pop = !tagInTable(text,
                new String[][]{SONG_STYLES[1]}).isEmpty();
        if (slow && pop) {
            return "抒情流行";
        }
        if (slow) {
            return "抒情慢歌";
        }
        if (pop) {
            return "流行";
        }
        return tagInTable(text, SONG_STYLES);
    }

    /** 剧打类型：剧名里看信号词。认不准返回空。 */
    public static String tagDrama(String title) {
        return tagInTable(title == null ? "" : title,
                DRAMA_TYPES);
    }

    /** 风格名在不在歌表里（含叠出来的抒情流行）。 */
    public static boolean isSongStyle(String style) {
        if ("抒情流行".equals(style)) return true;
        for (int i = 0; i < SONG_STYLES.length; i++) {
            if (SONG_STYLES[i][0].equals(style)) {
                return true;
            }
        }
        return false;
    }

    /** 类型名在不在剧表里。 */
    public static boolean isDramaType(String style) {
        for (int i = 0; i < DRAMA_TYPES.length; i++) {
            if (DRAMA_TYPES[i][0].equals(style)) {
                return true;
            }
        }
        return false;
    }

    /** 该风格/类型的信号词（最新挑选时验匹配用；
     * 抒情流行取两家信号词的并集）。 */
    public static List<String> signalsFor(String style) {
        List<String> out = new ArrayList<>();
        if ("抒情流行".equals(style)) {
            for (int j = 1; j < SONG_STYLES[0].length; j++) {
                out.add(SONG_STYLES[0][j]);
            }
            for (int j = 1; j < SONG_STYLES[1].length; j++) {
                out.add(SONG_STYLES[1][j]);
            }
            return out;
        }
        for (int i = 0; i < SONG_STYLES.length; i++) {
            if (SONG_STYLES[i][0].equals(style)) {
                for (int j = 1; j < SONG_STYLES[i].length;
                        j++) {
                    out.add(SONG_STYLES[i][j]);
                }
                return out;
            }
        }
        for (int i = 0; i < DRAMA_TYPES.length; i++) {
            if (DRAMA_TYPES[i][0].equals(style)) {
                for (int j = 1; j < DRAMA_TYPES[i].length;
                        j++) {
                    out.add(DRAMA_TYPES[i][j]);
                }
                return out;
            }
        }
        return out;
    }

    /** 文本含不含该风格的任一信号词（最新挑选的
     * 匹配口径）。 */
    public static boolean matchesStyle(String text,
            String style) {
        if (text == null || style == null
                || style.isEmpty()) {
            return false;
        }
        for (String w : signalsFor(style)) {
            if (signalHit(text, w) > 0) return true;
        }
        return false;
    }

    /** 归一化标题（比对用：去书名号/引号/空格，
     * 拉丁小写）。 */
    public static String norm(String s) {
        if (s == null) return "";
        return s.replace("《", "").replace("》", "")
                .replace("「", "").replace("」", "")
                .replace("\"", "").replace("'", "")
                .replace(" ", "").replace("　", "")
                .toLowerCase(java.util.Locale.US).trim();
    }

    // ---------- AI 补标（v1330） ----------
    // 预览归纳第 2 步原文：「库里有流派／分类字段就
    // 直接用；没有的按上面清单的信号词认；还认不出
    // 的，AI 看歌名歌手、剧名简介补标。认不准的不
    // 硬标，宁可空着。」——AI 只补前两层认不出的，
    // 输入只限歌名＋歌手、剧名（简介有就带上，现
    // 在剧证据里没有简介字段，先只传标题）。
    private static final String KEY_AITAGS = "styleAiTags";

    /** AI 补标缓存键：剧只看标题；歌看标题＋歌手
     * （同一歌名不同歌手可能风格不同）。 */
    public static String aiTagKey(String kind,
            String title, String artist) {
        String t = norm(title == null ? "" : title);
        if (KIND_DRAMA.equals(kind)) return "d:" + t;
        String a = norm(artist == null ? "" : artist);
        return a.isEmpty() ? "s:" + t : "s:" + t + "|" + a;
    }

    /** 信号词认不出的，查 AI 补标缓存（只认表里
     * 的风格名，不在表里的当没标）。 */
    public static String aiTagFor(String kind,
            String title, String artist,
            Map<String, AiTag> aiTags) {
        if (aiTags == null) return "";
        AiTag t = aiTags.get(aiTagKey(kind, title,
                artist));
        if (t == null || t.style == null
                || t.style.isEmpty()) {
            return "";
        }
        boolean ok = KIND_DRAMA.equals(kind)
                ? isDramaType(t.style)
                : isSongStyle(t.style);
        return ok ? t.style : "";
    }

    /** 歌打风格三层：信号词先，认不出再看 AI 补
     * 标缓存；再没有返回空（不硬标）。 */
    public static String tagSongWithAi(String title,
            String artist, Map<String, AiTag> aiTags) {
        String s = tagSong(title, artist);
        if (!s.isEmpty()) return s;
        return aiTagFor(KIND_SONG, title, artist, aiTags);
    }

    /** 剧打类型三层：信号词先，认不出再看 AI 补
     * 标缓存；再没有返回空（不硬标）。 */
    public static String tagDramaWithAi(String title,
            Map<String, AiTag> aiTags) {
        String s = tagDrama(title);
        if (!s.isEmpty()) return s;
        return aiTagFor(KIND_DRAMA, title, "", aiTags);
    }

    /** 解析 AI 补标回包：{"tags":[{"key":"...","style":
     * "流行"|""}]}，容忍前后杂字；只认表里的风格
     * 名（抒情流行也认），不在表里的直接丢掉；认
     * 不准（style 空）记空；缺 key 的跳过。返回
     * key → style（空＝认不准）。 */
    public static Map<String, String> parseAiTags(
            String kind, String out) {
        Map<String, String> res = new LinkedHashMap<>();
        if (out == null) return res;
        try {
            int l = out.indexOf('{');
            int r = out.lastIndexOf('}');
            if (l < 0 || r <= l) return res;
            JSONObject j = new JSONObject(
                    out.substring(l, r + 1));
            JSONArray arr = j.optJSONArray("tags");
            if (arr == null) return res;
            boolean drama = KIND_DRAMA.equals(kind);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String key = o.optString("key", "").trim();
                if (key.isEmpty()) continue;
                String style = o.optString("style", "")
                        .trim();
                if (style.isEmpty()) {
                    res.put(key, "");
                    continue;
                }
                boolean ok = drama
                        ? isDramaType(style)
                        : isSongStyle(style);
                if (ok) res.put(key, style);
            }
        } catch (Throwable ignored) {
        }
        return res;
    }

    /** 读 AI 补标缓存（flymebobo_places，JSON 对象
     * {key: {"style": "...", "ts": 123}}）。 */
    public static Map<String, AiTag> loadAiTags(
            Context ctx) {
        Map<String, AiTag> out = new LinkedHashMap<>();
        if (ctx == null) return out;
        try {
            JSONObject o = new JSONObject(prefs(ctx)
                    .getString(KEY_AITAGS, "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject v = o.optJSONObject(k);
                if (v == null) continue;
                AiTag t = new AiTag();
                t.style = v.optString("style", "");
                t.ts = v.optLong("ts", 0);
                out.put(k, t);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 写 AI 补标缓存（整表回写，与风格反馈账同
     * 一个 prefs 文件、不同 key——分册口径：这本
     * 账只 StyleReco 写）。 */
    public static void saveAiTags(Context ctx,
            Map<String, AiTag> tags) {
        if (ctx == null || tags == null) return;
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, AiTag> e
                    : tags.entrySet()) {
                AiTag t = e.getValue();
                if (t == null) continue;
                JSONObject v = new JSONObject();
                v.put("style", t.style == null
                        ? "" : t.style);
                v.put("ts", t.ts);
                o.put(e.getKey(), v);
            }
            prefs(ctx).edit().putString(KEY_AITAGS,
                    o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 归纳里信号词认不出、缓存里也没有（或「认
     * 不准」已过期）的条目——AI 补标要问的。去重
     * 后返回 {key, title, artist}（剧 artist 为
     * 空）。已标好的、「认不准」未过期的不问。 */
    public static List<String[]> untaggedForAi(
            String kind, List<Evidence> items,
            Map<String, AiTag> cache) {
        List<String[]> out = new ArrayList<>();
        if (items == null) return out;
        Set<String> seen = new HashSet<>();
        long now = System.currentTimeMillis();
        long unsureTtl = (long) AITAG_UNSURE_DAYS
                * 86400000L;
        boolean drama = KIND_DRAMA.equals(kind);
        for (Evidence e : items) {
            if (e == null || e.title == null
                    || e.title.trim().isEmpty()) {
                continue;
            }
            String sig = drama
                    ? tagDrama(e.title)
                    : tagSong(e.title, e.artist);
            if (!sig.isEmpty()) continue;
            String key = aiTagKey(kind, e.title, e.artist);
            if (!seen.add(key)) continue;
            AiTag t = cache == null
                    ? null : cache.get(key);
            if (t != null) {
                if (t.style != null
                        && !t.style.isEmpty()) {
                    continue;
                }
                if (now - t.ts < unsureTtl) continue;
            }
            out.add(new String[]{key, e.title.trim(),
                    drama ? "" : (e.artist == null
                            ? "" : e.artist.trim())});
        }
        return out;
    }

    /** 还有没有 AI 补标要问的（信号词认不出、缓
     * 存里没有或「认不准」已过期）。 */
    public static boolean needsAiTag(Context ctx,
            String kind) {
        if (ctx == null) return false;
        try {
            List<Evidence> items =
                    KIND_DRAMA.equals(kind)
                            ? dramaEvidence(ctx)
                            : songEvidence(ctx);
            return !untaggedForAi(kind, items,
                    loadAiTags(ctx)).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- 权重与占比（纯逻辑） ----------

    /** 一条证据的权重：收藏 ×3，最近 30 天 ×2，
     * 再乘反馈因子（1+赞）/（1+踩）。 */
    public static double weightOf(Evidence e,
            double feedbackFactor) {
        double w = 1.0;
        if (e.fav) w *= FAV_WEIGHT;
        if (e.recent) w *= RECENT_WEIGHT;
        return w * feedbackFactor;
    }

    /** 反馈因子：某风格被赞 up 次、踩 down 次。 */
    public static double feedbackFactor(int up,
            int down) {
        return (1.0 + up) / (1.0 + down);
    }

    /** 按证据算占比：tag 好的才进分母。打标走三
     * 层（信号词先、AI 补标缓存后，见 tagSongWithAi
     * ／tagDramaWithAi；aiTags 为空时只走信号词，
     * 与 v1329 行为一致）。返回 Induct（结论/第二
     * 名/前三/还在学原因）。综艺纪录片（追剧）单
     * 独计数，不进结论分母。 */
    public static Induct induce(String kind,
            List<Evidence> items,
            Map<String, int[]> feedback,
            Map<String, AiTag> aiTags) {
        Induct r = new Induct();
        r.kind = kind;
        boolean drama = KIND_DRAMA.equals(kind);
        int min = drama ? MIN_DRAMAS : MIN_SONGS;
        Map<String, Double> wsum = new HashMap<>();
        Map<String, Integer> cnt = new HashMap<>();
        double totalW = 0;
        int variety = 0;
        for (Evidence e : items) {
            if (e == null || e.title == null
                    || e.title.trim().isEmpty()) {
                continue;
            }
            r.total++;
            String sig = drama
                    ? tagDrama(e.title)
                    : tagSong(e.title, e.artist);
            String style = sig;
            if (style.isEmpty() && aiTags != null) {
                style = aiTagFor(kind, e.title, e.artist,
                        aiTags);
                if (!style.isEmpty()) r.aiTagged++;
            }
            if (style.isEmpty()) continue;
            if (drama && "综艺纪录片".equals(style)) {
                variety++;
                continue;
            }
            int[] fb = feedback == null ? null
                    : feedback.get(style);
            int up = fb == null ? 0 : fb[0];
            int down = fb == null ? 0 : fb[1];
            double w = weightOf(e,
                    feedbackFactor(up, down));
            Double old = wsum.get(style);
            wsum.put(style, (old == null ? 0 : old) + w);
            Integer c = cnt.get(style);
            cnt.put(style, (c == null ? 0 : c) + 1);
            totalW += w;
            r.tagged++;
        }
        r.varietyCount = variety;
        if (r.tagged < min) {
            r.learningWhy = (drama ? "已看 " : "已听 ")
                    + r.tagged + (drama ? " 部" : " 首")
                    + "，还差 " + (min - r.tagged)
                    + (drama ? " 部" : " 首") + "才下结论";
            return r;
        }
        // 按权重排，前两名 + 前三占比行。
        List<Map.Entry<String, Double>> sorted =
                new ArrayList<>(wsum.entrySet());
        for (int i = 0; i < sorted.size(); i++) {
            for (int j = i + 1; j < sorted.size(); j++) {
                if (sorted.get(j).getValue()
                        > sorted.get(i).getValue()) {
                    Map.Entry<String, Double> t =
                            sorted.get(i);
                    sorted.set(i, sorted.get(j));
                    sorted.set(j, t);
                }
            }
        }
        for (int i = 0; i < sorted.size() && i < 3; i++) {
            int share = totalW <= 0 ? 0 : (int) Math.round(
                    sorted.get(i).getValue() / totalW
                            * 100);
            r.breakdown.add(sorted.get(i).getKey()
                    + " " + share + "%");
        }
        if (sorted.isEmpty()) {
            r.learningWhy = "打上风格的样本是 0";
            return r;
        }
        r.topStyle = sorted.get(0).getKey();
        r.topShare = totalW <= 0 ? 0 : (int) Math.round(
                sorted.get(0).getValue() / totalW * 100);
        Integer tc = cnt.get(r.topStyle);
        r.topCount = tc == null ? 0 : tc;
        if (sorted.size() > 1) {
            r.secondStyle = sorted.get(1).getKey();
            r.secondShare = totalW <= 0 ? 0
                    : (int) Math.round(sorted.get(1)
                            .getValue() / totalW * 100);
        }
        if (r.topShare < SHARE_MIN) {
            r.learningWhy = "听得最散，最高的"
                    + r.topStyle + "只占 " + r.topShare
                    + "%，未过 " + SHARE_MIN + "%";
            // v1343: 没过线也把第一名留下来当弱锚点
            // （推荐提示词用）；结论仍是不下（concluded
            // 假），topStyle/topShare 照旧清空，别的
            // 调用方只认 concluded，不受影响。
            r.weakStyle = r.topStyle;
            r.weakShare = r.topShare;
            r.topStyle = "";
            r.topShare = 0;
            return r;
        }
        r.concluded = true;
        r.basis = (drama ? "常看 " : "最近 ")
                + r.tagged + (drama ? " 部里 " : " 首里 ")
                + r.topStyle + " " + r.topCount
                + (drama ? " 部（" : " 首（")
                + r.topShare + "%)";
        return r;
    }

    /** 只走信号词的归纳（aiTags 为空；v1329 行
     * 为，老调用方不变）。 */
    public static Induct induce(String kind,
            List<Evidence> items,
            Map<String, int[]> feedback) {
        return induce(kind, items, feedback, null);
    }

    // ---------- 偏好 state（flymebobo_places） ----------

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    private static String today() {
        return new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date(
                        System.currentTimeMillis()));
    }

    /** 反馈账：风格 → {赞，踩}。 */
    public static Map<String, int[]> feedbackMap(
            Context ctx) {
        Map<String, int[]> out = new HashMap<>();
        try {
            JSONObject o = new JSONObject(prefs(ctx)
                    .getString(KEY_FB, "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject v = o.optJSONObject(k);
                if (v == null) continue;
                out.put(k, new int[]{v.optInt("up", 0),
                        v.optInt("down", 0)});
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 点了「放/打开看看」＝接受（赞），点了「不感
     * 兴趣」＝踩。空风格不记。 */
    public static void noteFeedback(Context ctx,
            String style, boolean up) {
        if (ctx == null || style == null
                || style.isEmpty()) {
            return;
        }
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject o = new JSONObject(p.getString(
                    KEY_FB, "{}"));
            JSONObject v = o.optJSONObject(style);
            if (v == null) v = new JSONObject();
            if (up) {
                v.put("up", v.optInt("up", 0) + 1);
            } else {
                v.put("down", v.optInt("down", 0) + 1);
            }
            o.put(style, v);
            p.edit().putString(KEY_FB, o.toString())
                    .apply();
            FileLog.i("StyleReco feedback style=" + style
                    + " up=" + up);
        } catch (Throwable ignored) {
        }
    }

    /** 删掉的风格结论（删了不再按它推、也不再重
     * 新归纳出来）。 */
    public static boolean isStyleStopped(Context ctx,
            String style) {
        if (ctx == null || style == null) return false;
        try {
            Set<String> s = prefs(ctx).getStringSet(
                    KEY_STOPPED, null);
            return s != null && s.contains(style);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setStyleStopped(Context ctx,
            String style, boolean stopped) {
        if (ctx == null || style == null
                || style.isEmpty()) {
            return;
        }
        try {
            SharedPreferences p = prefs(ctx);
            Set<String> cur = p.getStringSet(
                    KEY_STOPPED, null);
            Set<String> next = new HashSet<>();
            if (cur != null) next.addAll(cur);
            if (stopped) {
                next.add(style);
            } else {
                next.remove(style);
            }
            p.edit().putStringSet(KEY_STOPPED, next)
                    .apply();
            FileLog.i("StyleReco stopped style=" + style
                    + " stopped=" + stopped);
        } catch (Throwable ignored) {
        }
    }

    /** 今天歌＋剧合计已经主动推过一次没有。 */
    public static boolean pickedToday(Context ctx) {
        if (ctx == null) return false;
        return today().equals(prefs(ctx).getString(
                KEY_PICK_DATE, ""));
    }

    /** 占今天那一次推荐名额（歌＋剧合计一天一
     * 次）。返回要用的风格：平时用结论第一名，
     * 每 5 次里 1 次换口味（第二名，没有第二名
     * 时仍用第一名）。今天已占过、或该类没有结
     * 论，返回空。 */
    public static String tryClaimDailyPick(Context ctx,
            String kind, Induct in) {
        if (ctx == null || in == null
                || !in.concluded
                || in.topStyle == null
                || in.topStyle.isEmpty()) {
            return null;
        }
        if (isStyleStopped(ctx, in.topStyle)) {
            return null;
        }
        try {
            SharedPreferences p = prefs(ctx);
            if (today().equals(p.getString(
                    KEY_PICK_DATE, ""))) {
                return null;
            }
            int total = p.getInt(KEY_PICK_TOTAL, 0) + 1;
            String use = in.topStyle;
            if (total % MIX_EVERY == 0
                    && in.secondStyle != null
                    && !in.secondStyle.isEmpty()
                    && !isStyleStopped(ctx,
                            in.secondStyle)) {
                use = in.secondStyle;
            }
            p.edit().putString(KEY_PICK_DATE, today())
                    .putInt(KEY_PICK_TOTAL, total)
                    .apply();
            FileLog.i("StyleReco claim kind=" + kind
                    + " style=" + use + " total=" + total);
            return use;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- 证据收集（Context） ----------

    private static boolean withinDays(long ts,
            int days) {
        if (ts <= 0) return false;
        return System.currentTimeMillis() - ts
                <= (long) days * 86400000L;
    }

    /** 歌证据：播放记录（歌名＋歌手）＋已转正的
     * 常听习惯（标题去前缀）。结论条目本身跳过
     * （元数据有 style 标记的），免得自己喂自己。 */
    public static List<Evidence> songEvidence(
            Context ctx) {
        List<Evidence> out = new ArrayList<>();
        try {
            long cutoff = System.currentTimeMillis()
                    - (long) RECENT_DAYS * 86400000L;
            java.text.SimpleDateFormat df =
                    new java.text.SimpleDateFormat(
                            "yyyy-MM-dd",
                            java.util.Locale.US);
            for (String[] row
                    : MemoryFacts.playedSongs(ctx)) {
                if (row == null || row.length < 2
                        || row[1] == null
                        || row[1].trim().isEmpty()) {
                    continue;
                }
                Evidence e = new Evidence();
                e.title = row[1].trim();
                e.artist = row.length > 2 && row[2] != null
                        ? row[2].trim() : "";
                try {
                    e.recent = row.length > 0
                            && row[0] != null
                            && df.parse(row[0]).getTime()
                                    >= cutoff;
                } catch (Throwable ignored) {
                    e.recent = false;
                }
                out.add(e);
            }
        } catch (Throwable ignored) {
        }
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()
                                || !MemorySub.H_LISTEN
                                        .equals(MemorySub
                                                .subOf("habits",
                                                        h,
                                                        null,
                                                        null))) {
                            continue;
                        }
                        if (XinyuEnh.isStyleEntry(ctx,
                                "habits", text)) {
                            continue;
                        }
                        String bare = XinyuEnh
                                .habitBareName(text);
                        if (bare.isEmpty()
                                || bare.startsWith("爱听")) {
                            continue;
                        }
                        Evidence e = new Evidence();
                        e.title = bare;
                        JSONObject m = XinyuEnh.metaOf(
                                ctx, "habits", text);
                        e.recent = m != null
                                && withinDays(m.optLong(
                                        "ts", 0),
                                        RECENT_DAYS);
                        out.add(e);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 剧证据：已转正的常看习惯（标题去前缀）。
     * 结论条目本身跳过。 */
    public static List<Evidence> dramaEvidence(
            Context ctx) {
        List<Evidence> out = new ArrayList<>();
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()
                                || !MemorySub.H_WATCH
                                        .equals(MemorySub
                                                .subOf("habits",
                                                        h,
                                                        null,
                                                        null))) {
                            continue;
                        }
                        if (XinyuEnh.isStyleEntry(ctx,
                                "habits", text)) {
                            continue;
                        }
                        String bare = XinyuEnh
                                .habitBareName(text);
                        if (bare.isEmpty()
                                || bare.startsWith("爱看")) {
                            continue;
                        }
                        Evidence e = new Evidence();
                        e.title = bare;
                        JSONObject m = XinyuEnh.metaOf(
                                ctx, "habits", text);
                        e.recent = m != null
                                && withinDays(m.optLong(
                                        "ts", 0),
                                        RECENT_DAYS);
                        out.add(e);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1340: 已转正的常听/常看标题（干净真名）：只读
     * 记忆本里已转正的习惯条目（H_LISTEN/H_WATCH），
     * 标题去小类前缀；结论条目本身跳过；爱听/爱看
     * 前缀的跳过。播放记录不进这里（脏标题的来源，
     * 署名行与歌词句都从那里漏进来）。去重、上限
     * 30 条；诊断随机推荐的提示词拿这份干净单子当
     * 锚点。 */
    public static List<String> confirmedHabitTitles(
            Context ctx, boolean drama) {
        List<String> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem == null) return out;
            JSONArray habits = mem.optJSONArray("habits");
            if (habits == null) return out;
            String wantSub = drama ? MemorySub.H_WATCH
                    : MemorySub.H_LISTEN;
            String skipPrefix = drama ? "爱看" : "爱听";
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < habits.length()
                    && out.size() < 30; i++) {
                JSONObject h = habits.optJSONObject(i);
                if (h == null
                        || !MemorySub.isConfirmed(h)) {
                    continue;
                }
                String text = h.optString("text", "");
                if (text.isEmpty()
                        || !wantSub.equals(MemorySub.subOf(
                                "habits", h, null, null))) {
                    continue;
                }
                if (XinyuEnh.isStyleEntry(ctx,
                        "habits", text)) {
                    continue;
                }
                String bare = XinyuEnh.habitBareName(text);
                if (bare.isEmpty()
                        || bare.startsWith(skipPrefix)) {
                    continue;
                }
                String n = XinyuEnh.normTitle(bare);
                if (n.isEmpty() || !seen.add(n)) continue;
                out.add(bare);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 归纳并写结论：结论进记忆本习惯类（常听：
     * /常看：＋ style 元数据），旧结论换了就删，
     * 停推的风格不写，还在学就不写结论（旧结论
     * 留着不动，等样本够了再换）。 */
    public static Induct induct(Context ctx,
            String kind) {
        boolean drama = KIND_DRAMA.equals(kind);
        List<Evidence> items = drama
                ? dramaEvidence(ctx) : songEvidence(ctx);
        Induct r = induce(kind, items,
                feedbackMap(ctx), loadAiTags(ctx));
        String sub = drama ? MemorySub.H_WATCH
                : MemorySub.H_LISTEN;
        try {
            if (r.concluded
                    && !isStyleStopped(ctx, r.topStyle)) {
                String title = XinyuEnh
                        .canonicalHabitTitle(r.topStyle,
                                sub);
                XinyuEnh.addMemoryEvidence(ctx,
                        "habits", r.topStyle, sub, "娱乐",
                        "风格归纳", "style");
                XinyuEnh.setStyleMeta(ctx, "habits",
                        title, r.topStyle, kind,
                        r.topShare, r.basis,
                        r.tagged);
                removeOtherStyleConclusions(ctx, kind,
                        r.topStyle);
                FileLog.i("StyleReco induct kind=" + kind
                        + " style=" + r.topStyle
                        + " share=" + r.topShare
                        + " tagged=" + r.tagged
                        + " aiTagged=" + r.aiTagged);
            } else if (!r.concluded) {
                FileLog.i("StyleReco induct kind=" + kind
                        + " learning tagged=" + r.tagged
                        + " aiTagged=" + r.aiTagged
                        + " why=" + r.learningWhy);
            }
        } catch (Throwable ignored) {
        }
        return r;
    }

    /** 删掉该类里除了 keepStyle 之外的风格结论
     * 条目（结论换了时旧的下架）。 */
    private static void removeOtherStyleConclusions(
            Context ctx, String kind, String keepStyle) {
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem == null) return;
            JSONArray habits = mem.optJSONArray("habits");
            if (habits == null) return;
            JSONObject meta = XinyuEnh.memMeta(ctx);
            boolean changed = false;
            JSONArray next = new JSONArray();
            for (int i = 0; i < habits.length(); i++) {
                JSONObject h = habits.optJSONObject(i);
                if (h == null) continue;
                String text = h.optString("text", "");
                JSONObject m = meta.optJSONObject(
                        XinyuEnh.memId("habits", text));
                String st = m == null ? ""
                        : m.optString("style", "");
                String sk = m == null ? ""
                        : m.optString("styleKind", "");
                if (!st.isEmpty() && kind.equals(sk)
                        && !st.equals(keepStyle)) {
                    meta.remove(XinyuEnh.memId(
                            "habits", text));
                    changed = true;
                    continue;
                }
                next.put(h);
            }
            if (changed) {
                mem.put("habits", next);
                AiMemory.save(ctx, mem);
                XinyuEnh.saveMemMetaPublic(ctx, meta);
                FileLog.i("StyleReco induct kind=" + kind
                        + " removed stale conclusion");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 读存量结论（喜好页展示用）：返回 {style,
     * share, basis}，没有返回 null。 */
    public static String[] storedConclusion(Context ctx,
            String kind) {
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem == null) return null;
            JSONArray habits = mem.optJSONArray("habits");
            if (habits == null) return null;
            JSONObject meta = XinyuEnh.memMeta(ctx);
            for (int i = 0; i < habits.length(); i++) {
                JSONObject h = habits.optJSONObject(i);
                if (h == null) continue;
                String text = h.optString("text", "");
                JSONObject m = meta.optJSONObject(
                        XinyuEnh.memId("habits", text));
                if (m == null) continue;
                String st = m.optString("style", "");
                String sk = m.optString("styleKind", "");
                if (!st.isEmpty() && kind.equals(sk)) {
                    return new String[]{st,
                            String.valueOf(m.optInt(
                                    "styleShare", 0)),
                            m.optString("styleBasis", "")};
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 删一条风格结论（喜好页「删」）：条目＋元数
     * 据一起删，并记进停推集（删了不再按它推、
     * 不再重新归纳出来）。 */
    public static void deleteStyleConclusion(Context ctx,
            String kind, String style) {
        if (ctx == null || style == null
                || style.isEmpty()) {
            return;
        }
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null) continue;
                        String text = h.optString(
                                "text", "");
                        JSONObject m = XinyuEnh.metaOf(
                                ctx, "habits", text);
                        String st = m == null ? ""
                                : m.optString("style", "");
                        String sk = m == null ? ""
                                : m.optString("styleKind",
                                        "");
                        if (st.equals(style)
                                && kind.equals(sk)) {
                            XinyuEnh.removeMeta(ctx,
                                    "habits", text);
                            continue;
                        }
                        next.put(h);
                    }
                    mem.put("habits", next);
                    AiMemory.save(ctx, mem);
                }
            }
            setStyleStopped(ctx, style, true);
            FileLog.i("StyleReco delete kind=" + kind
                    + " style=" + style);
        } catch (Throwable ignored) {
        }
    }

    // ---------- 听过/看过集合（Context） ----------

    /** 听过的歌名集合（归一化）：播放记录＋常听
     * 习惯。最新挑选的「没听过」判断只认这个。 */
    public static Set<String> heardSongs(Context ctx) {
        Set<String> out = new HashSet<>();
        try {
            for (String[] row
                    : MemoryFacts.playedSongs(ctx)) {
                if (row != null && row.length > 1
                        && row[1] != null) {
                    out.add(norm(row[1]));
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()
                                || !MemorySub.H_LISTEN
                                        .equals(MemorySub
                                                .subOf("habits",
                                                        h,
                                                        null,
                                                        null))) {
                            continue;
                        }
                        out.add(norm(XinyuEnh
                                .habitBareName(text)));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 看过的剧名集合（归一化）：常看习惯。 */
    public static Set<String> watchedDramas(
            Context ctx) {
        Set<String> out = new HashSet<>();
        try {
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()
                                || !MemorySub.H_WATCH
                                        .equals(MemorySub
                                                .subOf("habits",
                                                        h,
                                                        null,
                                                        null))) {
                            continue;
                        }
                        out.add(norm(XinyuEnh
                                .habitBareName(text)));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---------- 最新挑选（纯逻辑＋持久化） ----------

    /** 从一段新鲜事文本里抽「[新歌] 标题｜摘要」
     * 行里的《歌名》（纯逻辑）。 */
    public static List<String> freshSongTitles(
            String freshText) {
        return freshTitles(freshText, "[新歌]");
    }

    /** 从一段新鲜事文本里抽「[影视] 标题｜摘要」
     * 行里的《剧名》（纯逻辑）。 */
    public static List<String> freshDramaTitles(
            String freshText) {
        return freshTitles(freshText, "[影视]");
    }

    private static List<String> freshTitles(
            String freshText, String tag) {
        List<String> out = new ArrayList<>();
        if (freshText == null || freshText.isEmpty()) {
            return out;
        }
        for (String line : freshText.split("\n")) {
            if (line == null) continue;
            String t = line.trim();
            if (!t.startsWith(tag)) continue;
            int a = t.indexOf('《');
            int b = a >= 0 ? t.indexOf('》', a + 1) : -1;
            if (a < 0 || b <= a + 1) continue;
            String name = t.substring(a + 1, b).trim();
            if (!name.isEmpty() && !out.contains(name)) {
                out.add(name);
            }
        }
        return out;
    }

    /** 在最新列表里挑：按风格信号词匹配、没听过/
     * 没看过、今天没跳过的，第一条。没有返回空
     * （不编）。 */
    public static String pickLatest(String kind,
            String style, List<String> candidates,
            Set<String> known, Set<String> skipped) {
        if (style == null || style.isEmpty()
                || candidates == null) {
            return "";
        }
        for (String c : candidates) {
            if (c == null || c.isEmpty()) continue;
            if (!matchesStyle(c, style)
                    && !c.contains(style)) {
                continue;
            }
            String n = norm(c);
            if (known != null && known.contains(n)) {
                continue;
            }
            if (skipped != null && skipped.contains(n)) {
                continue;
            }
            return c;
        }
        return "";
    }

    /** 记下今天的最新候选清单（供「换一首/换一部」
     * 用；只记标题，不记摘要）。 */
    public static void recordLatestList(Context ctx,
            String kind, List<String> titles) {
        if (ctx == null || titles == null) return;
        try {
            JSONArray a = new JSONArray();
            for (String t : titles) {
                if (t != null && !t.isEmpty()) a.put(t);
            }
            prefs(ctx).edit().putString(
                    KIND_DRAMA.equals(kind)
                            ? KEY_LATEST_DRAMA
                            : KEY_LATEST_SONG,
                    a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static List<String> latestList(Context ctx,
            String kind) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(ctx)
                    .getString(KIND_DRAMA.equals(kind)
                            ? KEY_LATEST_DRAMA
                            : KEY_LATEST_SONG, "[]"));
            for (int i = 0; i < a.length(); i++) {
                Object v = a.opt(i);
                String t = v == null ? ""
                        : String.valueOf(v);
                if (!t.isEmpty()) out.add(t);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static Set<String> skippedSet(Context ctx,
            String kind) {
        Set<String> out = new HashSet<>();
        try {
            Set<String> s = prefs(ctx).getStringSet(
                    KIND_DRAMA.equals(kind)
                            ? KEY_SKIPPED_DRAMA
                            : KEY_SKIPPED_SONG, null);
            if (s != null) out.addAll(s);
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 记下今天跳过的标题（点了「换一首/换一部」
     * 的那首/那部）。 */
    public static void noteSkipped(Context ctx,
            String kind, String title) {
        if (ctx == null || title == null
                || title.isEmpty()) {
            return;
        }
        try {
            SharedPreferences p = prefs(ctx);
            String key = KIND_DRAMA.equals(kind)
                    ? KEY_SKIPPED_DRAMA
                    : KEY_SKIPPED_SONG;
            Set<String> cur = p.getStringSet(key, null);
            Set<String> next = new HashSet<>();
            if (cur != null) next.addAll(cur);
            next.add(norm(title));
            p.edit().putStringSet(key, next).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 换一首/换一部：从今天的最新清单里找下一
     * 个同风格、没听过/没看过、没跳过的。没有返
     * 回空（不编、不硬换）。 */
    public static String nextPick(Context ctx,
            String kind, String style,
            String currentName) {
        if (ctx == null || style == null
                || style.isEmpty()) {
            return "";
        }
        Set<String> known = KIND_DRAMA.equals(kind)
                ? watchedDramas(ctx) : heardSongs(ctx);
        Set<String> skipped = skippedSet(ctx, kind);
        if (currentName != null
                && !currentName.isEmpty()) {
            skipped.add(norm(currentName));
        }
        List<String> cands = latestList(ctx, kind);
        String pick = pickLatest(kind, style, cands,
                known, skipped);
        if (!pick.isEmpty()) {
            FileLog.i("StyleReco next kind=" + kind
                    + " style=" + style + " pick=" + pick);
        }
        return pick;
    }

    // ---------- 菜名兜底（纯逻辑＋Context） ----------

    /** 菜名在店名里：返回店名里含的最长菜名（≥2
     * 字），没有返回空（不编）。 */
    public static String dishWordInText(String shopName,
            List<String> dishWords) {
        if (shopName == null || dishWords == null) {
            return null;
        }
        String best = null;
        for (String w : dishWords) {
            if (w == null) continue;
            String t = w.trim();
            if (t.length() < 2) continue;
            if (shopName.contains(t)
                    && (best == null
                            || t.length() > best.length())) {
                best = t;
            }
        }
        return best;
    }

    /** 菜名兜底：订单账里没这家店最近的菜时，看
     * 菜名是不是就藏在店名里（老街砂锅米线→砂锅米线）。菜名来源：订单账全部菜名＋已
     * 转正的常点习惯标题。没有返回空。 */
    public static String dishForShop(Context ctx,
            String shopName) {
        if (ctx == null || shopName == null
                || shopName.isEmpty()) {
            return null;
        }
        try {
            List<String> words = new ArrayList<>();
            words.addAll(RootAppDb.allDishWords(ctx));
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()
                                || !MemorySub.H_ORDER
                                        .equals(MemorySub
                                                .subOf("habits",
                                                        h,
                                                        null,
                                                        null))) {
                            continue;
                        }
                        String bare = XinyuEnh
                                .habitBareName(text);
                        if (!bare.isEmpty()) {
                            words.add(bare);
                        }
                    }
                }
            }
            String dish = dishWordInText(shopName, words);
            if (dish != null) {
                FileLog.i("StyleReco dish fallback shop="
                        + shopName + " dish=" + dish);
            }
            return dish;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- 地图美食挑店 ----------

    /** 地图美食挑店结果。 */
    public static final class FoodPick {
        public String name = "";
        public String cat = "";
        public int dist = 0;
        public double rating = 0;
        public String matchWord = "";
    }

    /** 解析 poiAround 的文案（「附近有：名（类，
     * 距离 米[，评分 x]）；…。」），按他的口味
     * 挑一家：店名或类目含菜名/店名才算匹配；没
     * 有匹配的返回 null（不硬推）。 */
    public static FoodPick pickFoodPoi(String poiText,
            List<String> dishWords,
            List<String> shopWords) {
        if (poiText == null || poiText.isEmpty()) {
            return null;
        }
        // 文案头「附近有：」不是店名，先去掉（调
        // 用方也可能带「公司附近有：」前缀）。
        String text = poiText;
        int colon = text.indexOf('：');
        if (colon >= 0 && colon <= 8) {
            text = text.substring(colon + 1);
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "([^（；：]+)（([^，]+)，([0-9]+)"
                                + " 米(?:，评分 ([0-9.]+))?）")
                        .matcher(text);
        FoodPick best = null;
        double bestScore = 0;
        while (m.find()) {
            String name = m.group(1).trim();
            String cat = m.group(2).trim();
            int dist = 0;
            try {
                dist = Integer.parseInt(m.group(3));
            } catch (Throwable ignored) {
            }
            double rating = 0;
            if (m.group(4) != null) {
                try {
                    rating = Double.parseDouble(
                            m.group(4));
                } catch (Throwable ignored) {
                }
            }
            String match = null;
            int matchScore = 0;
            String d = dishWordInText(name, dishWords);
            if (d == null) {
                d = dishWordInText(cat, dishWords);
            }
            if (d != null) {
                match = d;
                matchScore = 100;
            } else {
                String s = dishWordInText(name, shopWords);
                if (s != null) {
                    match = s;
                    matchScore = 80;
                }
            }
            if (match == null) continue;
            double score = matchScore + rating * 10
                    - dist / 100.0;
            if (best == null || score > bestScore) {
                bestScore = score;
                best = new FoodPick();
                best.name = name;
                best.cat = cat;
                best.dist = dist;
                best.rating = rating;
                best.matchWord = match;
            }
        }
        return best;
    }

    /** 饭点挑店用的口味词：菜名（订单账＋常点标
     * 题里藏的菜名）与店名（常点/常买习惯标题）。 */
    public static String[][] foodWords(Context ctx) {
        List<String> dishes = new ArrayList<>();
        List<String> shops = new ArrayList<>();
        try {
            dishes.addAll(RootAppDb.allDishWords(ctx));
            JSONObject mem = AiMemory.load(ctx);
            if (mem != null) {
                JSONArray habits =
                        mem.optJSONArray("habits");
                if (habits != null) {
                    for (int i = 0; i < habits.length();
                            i++) {
                        JSONObject h =
                                habits.optJSONObject(i);
                        if (h == null
                                || !MemorySub.isConfirmed(
                                        h)) {
                            continue;
                        }
                        String text = h.optString(
                                "text", "");
                        if (text.isEmpty()) continue;
                        String sub = MemorySub.subOf(
                                "habits", h, null, null);
                        String bare = XinyuEnh
                                .habitBareName(text);
                        if (bare.isEmpty()) continue;
                        if (MemorySub.H_ORDER.equals(sub)
                                || MemorySub.H_BUY
                                        .equals(sub)) {
                            shops.add(bare);
                            if (MemorySub.H_ORDER
                                    .equals(sub)) {
                                dishes.add(bare);
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return new String[][]{
                dishes.toArray(new String[0]),
                shops.toArray(new String[0])};
    }
}
