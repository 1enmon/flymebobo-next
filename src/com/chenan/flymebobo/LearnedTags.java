package com.chenan.flymebobo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** v1031: 打标自学（wei 点定「跟 AI 学」这条路，
* 与信息卡自学 v643 同口径：不加开关，AI 打标开
* 着就跟着学）——AI 打标成功后，把「应用 + 标题/
* 正文里的特征词 → 标签」沉淀成本地词表
* （learned_tags.json，公共目录，写法与
* LearnedRules 同款：NS/App 进程是唯一写方，
* SystemUI 只读）。同一关联被 AI 独立确认 ≥2 次
* 才转正可用，防一次误标污染；新通知轮到打标时
* 先查本地词表，命中直接本地打标、不再为打标单
* 独发 AI 请求；AI 全关时词表照样命中（本功能
* 的意义所在）。词表只存特征词与标签，不存通知
* 全文；验证码/带码类内容永不沉淀、永不本地打
* 标（调用方与本类双重把关）。
*
* v1032: 标签体系换代——本类加三件：①
* mapLegacyTag 旧 key 映射垫片（NS 解析端与
* 本类命中出口共用）；② 普通（normal）永不
* 沉淀、永不本地产出（learn 拦、match 映射后
* 是普通就当没命中）；③ learned_tags 一次性
* 迁移 migrateIfNeeded（改名/合并按映射改写、
* 拆分类 travel/bill 计数减半待复核、important
* 沉淀丢弃、先备份再改、版本标记只跑一次）。 */
public class LearnedTags {

    /** 转正门槛：同一（应用+特征词→标签）被 AI
    * 独立确认的次数。 */
    public static final int CONFIRM_MIN = 2;
    /** 词表封顶（与信息卡自学 30 条同量级）；超
    * 了按最近确认时间淘汰最老的。 */
    public static final int CAP = 300;
    /** 每条通知最多抽多少个候选特征词。 */
    private static final int MAX_WORDS = 20;

    private static JSONArray cache;
    private static long cacheMtime = -1;

    private static File file() {
        return new File(SettingsStore.DIR_PUBLIC
        + "/learned_tags.json");
    }

    /** 特征词抽取：括号里的词（如品牌名）最
    * 强，其次标题里的中文 2/3 字组与英文词，再
    * 正文补余量。数字压掉、空白归一；只留特征
    * 词本身，不留全文。 */
    public static List<String> featureWords(String title,
    String text) {
        LinkedHashSet<String> out =
        new LinkedHashSet<>();
        collect(title, out);
        if (text!= null) {
            collect(text.length() > 80
            ? text.substring(0, 80): text, out);
        }
        return new ArrayList<>(out);
    }

    private static void collect(String s,
    LinkedHashSet<String> out) {
        if (s == null || out.size() >= MAX_WORDS) {
            return;
        }
        // 括号词：全角方括号/[x]/（x）里的词——
        // 发件人/品牌常藏在这里，判别力最强，先收。
        // （全角方括号用 unicode 转义写，免个别工
        // 具链把字面字符弄丢。）
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char close = 0;
            if (c == '【') {
                close = '】';
            } else if (c == '[') {
                close = ']';
            } else if (c == '（') {
            close = '）';
        }
        if (close!= 0) {
            int j = s.indexOf(close, i + 1);
            if (j > i + 1 && j - i - 1 <= 10) {
                addWord(out, s.substring(i + 1, j));
            }
        }
        if (out.size() >= MAX_WORDS) {
            return;
        }
    }
    // 分段：中文串 / 英文字母串分开走。
    int i = 0;
    int n = s.length();
    while (i < n && out.size() < MAX_WORDS) {
        char c = s.charAt(i);
        if (isCjk(c)) {
            int j = i;
            while (j < n && isCjk(s.charAt(j))) {
                j++;
            }
            addCjkRun(out, s.substring(i, j));
            i = j;
        } else if ((c >= 'a' && c <= 'z')
        || (c >= 'A' && c <= 'Z')) {
            int j = i;
            while (j < n) {
                char d = s.charAt(j);
                if ((d >= 'a' && d <= 'z')
                || (d >= 'A' && d <= 'Z')) {
                    j++;
                } else {
                    break;
                }
            }
            String w = s.substring(i, j)
            .toLowerCase();
            if (w.length() >= 3) {
                addWord(out, w);
            }
            i = j;
        } else {
            i++;
        }
    }
}

private static void addCjkRun(
LinkedHashSet<String> out, String run) {
    if (run.length() <= 5) {
        addWord(out, run);
    }
    for (int k = 0; k + 2 <= run.length(); k++) {
        addWord(out, run.substring(k, k + 2));
        if (out.size() >= MAX_WORDS) {
            return;
        }
    }
    for (int k = 0; k + 3 <= run.length(); k++) {
        addWord(out, run.substring(k, k + 3));
        if (out.size() >= MAX_WORDS) {
            return;
        }
    }
}

private static void addWord(LinkedHashSet<String> out,
String w) {
    if (w == null || out.size() >= MAX_WORDS) {
        return;
    }
    w = w.trim();
    if (w.length() < 2 || w.length() > 10) {
        return;
    }
    // 红线词与万能词不进词表：验证码类永不沉
    // 淀；「通知/提醒」这类哪条都有，学了只会
    // 互相污染。
    if (w.contains("验证码") || w.contains("校验码")
    || "通知".equals(w) || "提醒".equals(w)
    || "消息".equals(w) || "点击".equals(w)
    || "查看".equals(w) || "详情".equals(w)) {
        return;
    }
    out.add(w);
}

private static boolean isCjk(char c) {
    return c >= '一' && c <= '鿿';
}

/** v1031: 外卖纠偏（wei 真机实锤：美团「骑手
已成功取到商品」被 AI 打成「快递」）——外卖
平台（美团 com.sankuai.meituan / 饿了么
me.ele，与 NotificationService 的
PKG_MEITUAN/PKG_ELEME 同值）的通知带骑手/
取餐/送餐特征时，express 一律改判 takeout。
沉淀（learn）、命中（match）与 NS 回递三处
共用：旧误标既进不了词表，已沉淀的也翻不
回来。 */
public static String correctTag(String pkg,
String title, String text, String tag) {
    if (!"express".equals(tag) || pkg == null) {
        return tag;
    }
    if (!"com.sankuai.meituan".equals(pkg)
    && !"me.ele".equals(pkg)) {
        return tag;
    }
    String all = (title == null ? "" : title)
    + (text == null ? "" : text);
    if (all.contains("骑手") || all.contains("取餐")
    || all.contains("送餐")
    || all.contains("取到商品")) {
        return "takeout";
    }
    return tag;
}

/** v1032: 旧 key → 新 key 映射垫片（标签体系
* 换代）。存量自定义提示词可能还产旧 key，NS
* 解析端先过这里再验新白名单；本类命中出口也
* 过这里（迁移跑完前 SystemUI 读到的可能是旧
* 表）。映射后仍不在新表内的由调用方归普通。
* none 是旧表的「普通/无标」，一并映射。 */
public static String mapLegacyTag(String tag) {
    if (tag == null) {
        return "normal";
    }
    switch (tag) {
        case "suspect": return "risk";
        case "important": return "normal";
        case "video": return "media";
        case "job": return "work";
        case "none": return "normal";
        default: return tag;
    }
}

private static long cacheAt;

private static JSONArray load() {
    File f = file();
    long mt = 0;
    try {
        mt = f.exists() ? f.lastModified() : 0;
    } catch (Throwable ignored) {
    }
    long now = System.currentTimeMillis();
    if (cache != null && mt != 0 && mt == cacheMtime) {
        return cache;
    }
    if (cache != null && mt == 0
            && now - cacheAt < 30000) {
        return cache;
    }
    JSONArray arr = new JSONArray();
    // v1204: 裸读被分区存储拦时走 readTextRobust
    // （su cat 兜底）——设置页计数与 NS 沉淀读的
    // 是同一本账，不再读空气。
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

private static boolean save(
        android.content.Context ctx, JSONArray arr) {
    // v1204: 稳健写（普通+su 兜底）+ 具名回执，
    // 写失败不再静默——原裸写被分区存储拦下、
    // catch 吞掉，词表从 v1031 起一直没落过盘。
    boolean ok = SettingsStore.writeTextRobust(ctx,
            file(), arr.toString());
    int active = 0;
    for (int i = 0; i < arr.length(); i++) {
        JSONObject r = arr.optJSONObject(i);
        if (r != null && localReady(r)) {
            active++;
        }
    }
    FileLog.i("LearnedTags save ok=" + ok
            + " total=" + arr.length()
            + " active=" + active);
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
    return ok;
}

/** 学一条 AI 结果（只由 NS 在打标成功后调）：
* 这条通知的每个候选特征词都记一笔——同标签
* 累计确认数；异标签且老关联未转正 → 改记新
* 标签重数；老关联已转正 → 不被一次异标翻
* 盘。验证码/带码内容调用方已拦，本类再拦一
* 道。 */
public static void learn(
android.content.Context ctx, String pkg,
String title, String text, String tag) {
    if (pkg == null || pkg.isEmpty() || tag == null
    || tag.isEmpty() || "none".equals(tag)) {
        return;
    }
    // v1032: 学之前先确保词表迁移跑过（NS 是唯
    // 一写方，迁移也只从写方路径触发；进程内只
    // 查一次）。再过映射垫片兜底（NS 解析端已
    // 映射过，重复映射幂等）；普通永不沉淀——
    // 本地词表学的是「这类通知归哪类」，普通是
    // 「哪类都不沾」，学了会污染一切。
    migrateIfNeeded(ctx);
    tag = mapLegacyTag(tag);
    if ("normal".equals(tag)) {
        return;
    }
    // v1031: 沉淀前先过外卖纠偏——AI 的旧误标
    // （美团骑手类打成 express）不许进词表。
    tag = correctTag(pkg, title, text, tag);
    // v1034: 类型开关——被关类型不再沉淀学习
    // （NS 解析端已把被关类型归普通、到不了这
    // 里；本道是防其他入口的同口径拦截，活值读
    // FeatureFlags.aiTagsDisabled，与 NS 解析端
    // 同一份）。
    if (TagSwitches.isDisabled(
    FeatureFlags.aiTagsDisabled, tag)) {
        return;
    }
    String all = (title == null? "": title)
    + (text == null? "": text);
    if (all.contains("验证码")
    || all.contains("校验码")) {
        return;
    }
    List<String> words = featureWords(title, text);
    if (words.isEmpty()) {
        return;
    }
    try {
        JSONArray arr = load();
        long now = System.currentTimeMillis();
        for (String w: words) {
            JSONObject hit = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r!= null && pkg.equals(
                r.optString("pkg", ""))
                && w.equals(
                r.optString("word",
                ""))) {
                    hit = r;
                    break;
                }
            }
            if (hit == null) {
                JSONObject r = new JSONObject();
                r.put("pkg", pkg);
                r.put("word", w);
                r.put("tag", tag);
                r.put("n", 1);
                r.put("last", now);
                arr.put(r);
            } else if (tag.equals(
            hit.optString("tag", ""))) {
                hit.put("n", hit.optInt("n", 0) + 1);
                hit.put("last", now);
            } else if (hit.optInt("n", 0)
            < CONFIRM_MIN) {
                hit.put("tag", tag);
                hit.put("n", 1);
                hit.put("last", now);
            }
        }
        // 封顶淘汰：按最近确认时间丢最老的。
        while (arr.length() > CAP) {
            int oldest = 0;
            long min = Long.MAX_VALUE;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                long t = r == null? 0
                : r.optLong("last", 0);
                if (t < min) {
                    min = t;
                    oldest = i;
                }
            }
            arr.remove(oldest);
        }
        save(ctx, arr);
    } catch (Throwable ignored) {
    }
}

/** 本地查标：候选词里命中转正关联（n≥2）就
* 返回标签——多词命中时取确认数最高者、同数
* 取最近确认者。无命中返回 null。 */
public static String match(String pkg, String title,
String text) {
    if (pkg == null || pkg.isEmpty()) {
        return null;
    }
    List<String> words = featureWords(title, text);
    if (words.isEmpty()) {
        return null;
    }
    JSONArray arr = load();
    String bestTag = null;
    int bestN = -1;
    long bestLast = -1;
    for (int i = 0; i < arr.length(); i++) {
        JSONObject r = arr.optJSONObject(i);
        if (r == null ||!pkg.equals(
        r.optString("pkg", ""))) {
            continue;
        }
        int n = r.optInt("n", 0);
        if (n < CONFIRM_MIN) {
            continue;
        }
        if (!words.contains(r.optString("word", ""))) {
            continue;
        }
        long last = r.optLong("last", 0);
        if (n > bestN || (n == bestN
        && last > bestLast)) {
            bestN = n;
            bestLast = last;
            bestTag = r.optString("tag", "");
        }
    }
    if (bestTag == null || bestTag.isEmpty()) {
        return null;
    }
    // v1032: 命中出口先过映射垫片——迁移还没跑
    // （NS 未启动）时读到的旧表，旧 key 在这里
    // 翻成新 key；映射成普通的（旧 important 沉
    // 淀）当没命中：本地词表永不产出普通。
    bestTag = mapLegacyTag(bestTag);
    if ("normal".equals(bestTag)) {
        return null;
    }
    // v1031: 命中出口再过一遍外卖纠偏——纠偏上
    // 线前沉淀的旧误标（express）在这里翻正。
    String hit = correctTag(pkg, title, text, bestTag);
    // v1034: 类型开关——命中被关类型视为未命中
    // （词表条目本身不动，开关重开即恢复命中；
    // 活值读 FeatureFlags.aiTagsDisabled，
    // SystemUI 侧由 load/广播维护）。
    if (TagSwitches.isDisabled(
    FeatureFlags.aiTagsDisabled, hit)) {
        return null;
    }
    return hit;
}


    /** v1220 打标重新设计：准确度门——条目准确度
    * = 确认 n / (n + 纠正 bad)；≥95% 且 n≥2 才
    * 完全交本地单独定标，低于门槛本地不出标、
    * 交 AI 复核（调用方 tagsBlob 自然包含该条），
    * 不误标。bad 来自用户纠正与 AI 复核改判。 */
    public static final double ACC_GATE = 0.95;

    public static double accuracyOf(JSONObject r) {
        int n = r.optInt("n", 0);
        int bad = r.optInt("bad", 0);
        return (n + bad) <= 0 ? 0 : (double) n / (n + bad);
    }

    public static boolean localReady(JSONObject r) {
        return r.optInt("n", 0) >= CONFIRM_MIN
                && accuracyOf(r) >= ACC_GATE;
    }

    /** 多标签沉淀：一条通知可同时涉及多类（如
    * 快递+账单），每类各记一笔；同词已有转正
    * 条目不在本次标签集内 = AI 改判，记 bad
    * 拉低其准确度，跌破 95% 自动降回学习中。 */
    public static void learnMulti(
            android.content.Context ctx, String pkg,
            String title, String text,
            java.util.List<String> tags) {
        if (tags == null || tags.isEmpty()) return;
        java.util.LinkedHashSet<String> set =
                new java.util.LinkedHashSet<>();
        for (String tg : tags) {
            String m = mapLegacyTag(tg);
            m = correctTag(pkg, title, text, m);
            if (!"normal".equals(m)
                    && !TagSwitches.isDisabled(
                            FeatureFlags.aiTagsDisabled, m)) {
                set.add(m);
            }
        }
        if (set.isEmpty()) return;
        // AI 改判记 bad（只记已转正条目，学习中
        // 条目走 learn 的改记逻辑）。
        try {
            java.util.List<String> words =
                    featureWords(title, text);
            JSONArray arr = load();
            boolean dirty = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null || !pkg.equals(
                        r.optString("pkg", ""))) continue;
                if (!words.contains(
                        r.optString("word", ""))) continue;
                if (r.optInt("n", 0) >= CONFIRM_MIN
                        && !set.contains(
                                r.optString("tag", ""))) {
                    r.put("bad", r.optInt("bad", 0) + 1);
                    dirty = true;
                }
            }
            if (dirty) save(ctx, arr);
        } catch (Throwable ignored) {}
        for (String tg : set) {
            learn(ctx, pkg, title, text, tg);
        }
    }

    /** 多标签本地命中：候选（n≥2）里任一条准确
    * 度 <95% → 整条交 AI 复核返回空；全过门才
    * 本地定标，distinct 标签按确认数降序全量
    * 返回、不设枚数上限（显示层折 +N）。 */
    public static java.util.List<String> matchMulti(
            String pkg, String title, String text) {
        java.util.List<String> out =
                new java.util.ArrayList<>();
        if (pkg == null || pkg.isEmpty()) return out;
        java.util.List<String> words =
                featureWords(title, text);
        if (words.isEmpty()) return out;
        JSONArray arr = load();
        java.util.Map<String, Integer> best =
                new java.util.HashMap<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r == null || !pkg.equals(
                    r.optString("pkg", ""))) continue;
            if (!words.contains(
                    r.optString("word", ""))) continue;
            if (r.optInt("n", 0) < CONFIRM_MIN) continue;
            if (!localReady(r)) {
                // 低于 95%：不本地定标，交 AI 复核。
                return new java.util.ArrayList<>();
            }
            String tag = mapLegacyTag(
                    r.optString("tag", ""));
            if ("normal".equals(tag)) continue;
            tag = correctTag(pkg, title, text, tag);
            if (TagSwitches.isDisabled(
                    FeatureFlags.aiTagsDisabled, tag)) {
                continue;
            }
            Integer cur = best.get(tag);
            int n = r.optInt("n", 0);
            if (cur == null || n > cur) best.put(tag, n);
        }
        java.util.List<java.util.Map.Entry<String, Integer>>
                es = new java.util.ArrayList<>(
                        best.entrySet());
        java.util.Collections.sort(es,
                new java.util.Comparator<
                        java.util.Map.Entry<String, Integer>>() {
                    @Override public int compare(
                            java.util.Map.Entry<String, Integer> a,
                            java.util.Map.Entry<String, Integer> b) {
                        return b.getValue() - a.getValue();
                    }
                });
        for (java.util.Map.Entry<String, Integer> e : es) {
            out.add(e.getKey());
        }
        return out;
    }

    /** 用户纠正回流（长按改标）：旧标记 bad、新
    * 标按用户确认沉淀（n 至少转正、bad 清零的
    * 词条由 learnMulti 正常累计）。 */
    public static void correctByUser(
            android.content.Context ctx, String pkg,
            String title, String text,
            java.util.List<String> newTags) {
        learnMulti(ctx, pkg, title, text, newTags);
        FileLog.i("LearnedTags user correct pkg=" + pkg
                + " tags=" + newTags);
    }

    /** 词表详情页数据：全部条目快照（副本）。 */
    public static java.util.List<JSONObject> entries() {
        java.util.List<JSONObject> out =
                new java.util.ArrayList<>();
        JSONArray arr = load();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r != null) {
                try {
                    out.add(new JSONObject(r.toString()));
                } catch (Throwable ignored) {}
            }
        }
        return out;
    }

    /** 词表页删一条。 */
    public static boolean removeEntry(
            android.content.Context ctx, String pkg,
            String word, String tag) {
        try {
            JSONArray arr = load();
            JSONArray out = new JSONArray();
            boolean hit = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r != null && pkg.equals(
                        r.optString("pkg", ""))
                        && word.equals(
                                r.optString("word", ""))
                        && tag.equals(
                                r.optString("tag", ""))) {
                    hit = true;
                    continue;
                }
                out.put(r);
            }
            if (hit) save(ctx, out);
            return hit;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 词表页纠正一条：改标签，用户确认即转正、
    * bad 清零（准确度重新累计）。 */
    public static boolean retagEntry(
            android.content.Context ctx, String pkg,
            String word, String oldTag, String newTag) {
        try {
            JSONArray arr = load();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r != null && pkg.equals(
                        r.optString("pkg", ""))
                        && word.equals(
                                r.optString("word", ""))
                        && oldTag.equals(
                                r.optString("tag", ""))) {
                    r.put("tag", newTag);
                    r.put("n", Math.max(CONFIRM_MIN,
                            r.optInt("n", 0)));
                    r.put("bad", 0);
                    r.put("last",
                            System.currentTimeMillis());
                    save(ctx, arr);
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

/** v1032 词表迁移版本标记（learned_tags_mig
* .txt 的内容），达到即不再重复迁移。 */
private static final int MIG_VERSION = 1032;
private static boolean migChecked;

private static File migFile() {
    return new File(SettingsStore.DIR_PUBLIC
    + "/learned_tags_mig.txt");
}

/** v1032: learned_tags 一次性迁移（照预览第
* 五节口径）：改名/合并（suspect→risk、
* video→media、job→work）按映射改写、计数
* 不动；拆分类（旧 travel、bill 一分为二无
* 法自动判）计数减半待复核——减半后不足 1 的
* 本就是未转正噪声、直接丢，被减半的记录打
* m1032 记号防重复减半；important（已取消、
* 无处映射）与 none 沉淀丢弃；新增标
* （ticket/money/shop/system）零沉淀冷启动，
* 本迁移不造数据。只动 key 与计数，特征词
* 不动。先把原文件备份成 learned_tags.json
* .bak1032（已有备份不覆盖）再改写：变换全
* 在内存里组好新表、成功才落盘，最后写版本
* 标记——任何一步抛错都保持原表可用（命中/
* 解析两端还有映射垫片兜底）。只由写方触发
* （NS 的 onCreate 与 learn）；SystemUI 只读
* 不迁。 */
public static synchronized void migrateIfNeeded(
        android.content.Context ctx) {
    if (migChecked) {
        return;
    }
    migChecked = true;
    try {
        String migS = SettingsStore.readTextRobust(
                migFile().getAbsolutePath());
        if (migS != null && !migS.trim().isEmpty()
                && Integer.parseInt(migS.trim())
                >= MIG_VERSION) {
            return;
        }
        File f = file();
        if (f.exists()) {
            File bak = new File(SettingsStore.DIR_PUBLIC
            + "/learned_tags.json.bak1032");
            if (!bak.exists()) {
                String orig = SettingsStore
                        .readTextRobust(
                        f.getAbsolutePath());
                if (orig != null && !orig.isEmpty()) {
                    SettingsStore.writeTextRobust(ctx,
                            bak, orig);
                }
            }
            JSONArray arr = load();
            JSONArray out = new JSONArray();
            int renamed = 0, halved = 0, dropped = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null) {
                    continue;
                }
                String tag = r.optString("tag", "");
                if (tag.isEmpty()
                || "important".equals(tag)
                || "none".equals(tag)) {
                    dropped++;
                    continue;
                }
                String nt = mapLegacyTag(tag);
                if ("normal".equals(nt)) {
                    dropped++;
                    continue;
                }
                int n = r.optInt("n", 0);
                if (("travel".equals(tag)
                || "bill".equals(tag))
                && !r.has("m1032")) {
                    n = n / 2;
                    halved++;
                    if (n < 1) {
                        dropped++;
                        continue;
                    }
                    r.put("m1032", MIG_VERSION);
                }
                if (!nt.equals(tag)) {
                    renamed++;
                }
                r.put("tag", nt);
                r.put("n", n);
                out.put(r);
            }
            save(ctx, out);
            FileLog.i("LearnedTags migrate v1032:"
            + " kept=" + out.length()
            + " renamed=" + renamed
            + " halved=" + halved
            + " dropped=" + dropped);
        }
        SettingsStore.writeTextRobust(ctx, migFile(),
                String.valueOf(MIG_VERSION));
    } catch (Throwable ignored) {
    }
}

/** 已转正（可直接用）的关联条数——设置页
* 「已学 N 条」显这个数。 */
public static int activeCount() {
    JSONArray arr = load();
    int c = 0;
    for (int i = 0; i < arr.length(); i++) {
        JSONObject r = arr.optJSONObject(i);
        if (r != null && localReady(r)) {
            c++;
        }
    }
    return c;
}

/** 词表总条数（含未转正的）。 */
public static int totalCount() {
    return load().length();
}

/** 清空词表（设置页「清空」钮）：删文件，本
* 进程缓存同步作废；其他进程下次读时按文件
* 不存在/改时间自动失效（与 LearnedRules 同
* 法）。 */
public static void clear(
        android.content.Context ctx) {
    boolean ok = false;
    try {
        File f = file();
        ok = !f.exists() || f.delete();
    } catch (Throwable ignored) {
    }
    if (!ok && ctx != null) {
        try {
            Process p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c",
                    "rm -f " + file()
                    .getAbsolutePath()});
            ok = p.waitFor(10,
                    java.util.concurrent.TimeUnit
                    .SECONDS)
                    && p.exitValue() == 0;
        } catch (Throwable ignored) {
        }
    }
    FileLog.i("LearnedTags clear ok=" + ok);
    cache = null;
    cacheMtime = -1;
    cacheAt = 0;
}
}
