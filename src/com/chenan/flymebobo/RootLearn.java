package com.chenan.flymebobo;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * v1285: root 读数据学记忆点（wei 2026-12-16
 * 08:02–08:03 定：用 root 直接读，不用无障碍；
 * 无障碍不要，绝不加）。
 *
 * 读三处：输入法词库/学到的词、浏览器历史、各
 * App 数据库。只学习惯相关的词（常搜的、常打
 * 的），不记原始按键内容；私聊不记录；密码、验
 * 证码、证件号、银行卡号等隐私信息不记忆；位置
 * 只记地名、不记不外送坐标。
 *
 * 门：只有首次打开权限页上「root 读取」同意过
 * （prefs flymebobo_firstperm 的 rootLearn=true）
 * 才读；没同意不读。读到的是词频聚合（词→次数），
 * 原始行、原始按键内容一律不落盘；学出的记忆点
 * 走 SelfSupplement（加密存、多次印证才转正）。
 * 任何一步失败只记日志、不影响主功能。
 */
public final class RootLearn {

    private static final String PREFS = "flymebobo_firstperm";
    private static final String KEY_ROOT_LEARN = "rootLearn";

    /** 首次打开权限页同意 root 读取后为 true。 */
    public static boolean isRootLearnOn(Context ctx) {
        if (ctx == null) return false;
        try {
            return ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE)
                    .getBoolean(KEY_ROOT_LEARN, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setRootLearn(Context ctx,
            boolean on) {
        if (ctx == null) return;
        try {
            ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_ROOT_LEARN, on).apply();
        } catch (Throwable ignored) {
        }
    }

    /** su 是否可用（只测 id，不弹框、不改东西）。 */
    public static boolean isRootAvailable() {
        String out = runSu("id");
        return out != null && out.contains("uid=0");
    }

    /**
     * 输入法词库：读各输入法用户词库里学到的词，
     * 只返回出现 ≥3 次的习惯词（词→次数），原始
     * 内容不返回、不落盘。输入法看得到一切（包
     * 括密码、私聊），所以这里只取词频、只留习
     * 惯词，私聊与隐私词由 SelfSupplement.isPrivate
     * 再拦一道。
     */
    public static Map<String, Integer> readImeWords(
            Context ctx) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (ctx == null || !isRootLearnOn(ctx)) return out;
        // 各家输入法用户词库常见位置（su 读；找不
        // 到就跳过，不硬编路径以外的东西）。
        String[] globs = {
                "/data/data/com.sohu.inputmethod.sogou/"
                        + "files/*user*",
                // v1287: wei 用搜狗输入法魅族版，包名是
                // com.sohu.inputmethod.sogou.meizu，
                // 标准版那行读不到它，单加一行。
                "/data/data/com.sohu.inputmethod.sogou.meizu/"
                        + "files/*user*",
                "/data/data/com.iflytek.inputmethod/"
                        + "files/*user*",
                "/data/data/com.baidu.input/files/*user*",
                "/data/data/com.tencent.qqpinyin/"
                        + "files/*user*",
                // v1287: wei 15:54「多加点输入法」，
                // 再扩五家＋一个通用兜底（包名带
                // inputmethod 的全逮住，以后别的厂商
                // 定制版不用再一个个加）。
                "/data/data/com.tencent.wetype/"
                        + "files/*user*",
                "/data/data/com.google.android.inputmethod.latin/"
                        + "files/*user*",
                "/data/data/com.touchtype.swiftkey/"
                        + "files/*user*",
                "/data/data/org.fcitx.fcitx5.android/"
                        + "files/*user*",
                "/data/data/com.sohu.inputmethod.sogou.xiaomi/"
                        + "files/*user*",
                "/data/data/*inputmethod*/files/*user*",
        };
        for (String g : globs) {
            String dump = runSu("cat " + g
                    + " 2>/dev/null | strings"
                    + " 2>/dev/null | head -n 500");
            if (dump == null) continue;
            // v1287: 调试图——只记路径和字节数，
            // 不记词内容，方便以后验是哪家出了词。
            if (!dump.isEmpty()) {
                FileLog.i("RootLearn ime glob=" + g
                        + " bytes=" + dump.length());
            }
            countHabitWords(dump, out);
        }
        return topWords(out, 50);
    }

    /**
     * 浏览器历史：读 Chrome/Firefox 历史库里的标题
     * 与域名，只取习惯词频；私聊页面、隐私词不过。
     * sqlite3 在机上才有，缺了就退回 strings 粗取。
     */
    public static Map<String, Integer> readBrowserHistory(
            Context ctx) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (ctx == null || !isRootLearnOn(ctx)) return out;
        String[] dbs = {
                "/data/data/com.android.chrome/app_chrome/"
                        + "Default/History",
                "/data/data/org.mozilla.firefox/files/"
                        + "mozilla/*/places.sqlite",
        };
        for (String db : dbs) {
            String dump = runSu("sqlite3 " + db
                    + " \"select title,url from urls"
                    + " order by last_visit_time desc"
                    + " limit 200;\" 2>/dev/null");
            if (dump == null || dump.isEmpty()) {
                dump = runSu("strings " + db
                        + " 2>/dev/null | head -n 500");
            }
            if (dump == null) continue;
            countHabitWords(dump, out);
        }
        return topWords(out, 50);
    }

    /**
     * 各 App 数据库：按包名读指定库的一条只读查询
     * （调用方给 SQL，只读 select；返回原始文本，
     * 调用方自己过隐私过滤）。su 不可用/库不存在
     * 返回空串，不抛错。
     */
    public static String readAppDb(Context ctx,
            String pkg, String dbRelPath, String sql) {
        if (ctx == null || !isRootLearnOn(ctx)) return "";
        if (pkg == null || dbRelPath == null
                || sql == null) {
            return "";
        }
        String t = sql.trim().toLowerCase(
                java.util.Locale.US);
        if (!t.startsWith("select")) return "";
        String db = "/data/data/" + pkg + "/"
                + dbRelPath;
        String out = runSu("sqlite3 \"" + db + "\" \""
                + sql.replace("\"", "'")
                + "\" 2>/dev/null");
        return out == null ? "" : out;
    }

    /**
     * root 学一轮：输入法词 + 浏览器历史词喂给自
     * 我补充（只喂习惯词，原始内容不进）；每天最
     * 多一轮（SelfSupplement.maybeDailyScan 的日
     * 期标记复用，不另开账）。
     */
    public static void learnRound(Context ctx) {
        if (ctx == null || !isRootLearnOn(ctx)) return;
        if (!SelfSupplement.isOn(ctx)) return;
        try {
            Map<String, Integer> words =
                    new LinkedHashMap<>();
            for (Map.Entry<String, Integer> e
                    : readImeWords(ctx).entrySet()) {
                words.put(e.getKey(), e.getValue());
            }
            for (Map.Entry<String, Integer> e
                    : readBrowserHistory(ctx).entrySet()) {
                Integer old = words.get(e.getKey());
                words.put(e.getKey(), old == null
                        ? e.getValue()
                        : old + e.getValue());
            }
            int fed = 0;
            for (Map.Entry<String, Integer> e
                    : words.entrySet()) {
                if (e.getValue() < 3) continue;
                SelfSupplement.learnFromBehavior(ctx,
                        "search", e.getKey());
                fed++;
                if (fed >= 20) break;
            }
            FileLog.i("RootLearn round fed=" + fed
                    + " words=" + words.size());
        } catch (Throwable t) {
            FileLog.i("RootLearn round fail " + t);
        }
    }

    // ---- 词频聚合（只留习惯词） ----

    private static void countHabitWords(String dump,
            Map<String, Integer> out) {
        if (dump == null) return;
        for (String w : SelfSupplement.habitWords(dump)) {
            if (w.length() < 2) continue;
            // 域名/链接本身不学，只学词。
            if (w.contains("://") || w.contains(".com")
                    || w.contains("http")) {
                continue;
            }
            Integer n = out.get(w);
            out.put(w, n == null ? 1 : n + 1);
        }
    }

    private static Map<String, Integer> topWords(
            Map<String, Integer> in, int max) {
        List<Map.Entry<String, Integer>> list =
                new ArrayList<>(in.entrySet());
        list.sort(new java.util.Comparator<
                Map.Entry<String, Integer>>() {
            @Override
            public int compare(
                    Map.Entry<String, Integer> a,
                    Map.Entry<String, Integer> b) {
                return b.getValue() - a.getValue();
            }
        });
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : list) {
            out.put(e.getKey(), e.getValue());
            if (out.size() >= max) break;
        }
        return out;
    }

    // ---- su 小帮手（口径对齐 AutoSetup：10 秒
    // 超时，超时杀进程按失败处理）。 ----

    static String runSu(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", cmd});
            final InputStream in = p.getInputStream();
            final ByteArrayOutputStream bos =
                    new ByteArrayOutputStream();
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        byte[] buf = new byte[512];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            synchronized (bos) {
                                bos.write(buf, 0, n);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            reader.setDaemon(true);
            reader.start();
            boolean done = p.waitFor(10,
                    TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                return null;
            }
            reader.join(1000);
            synchronized (bos) {
                return bos.toString("UTF-8").trim();
            }
        } catch (Throwable t) {
            return null;
        }
    }
}
