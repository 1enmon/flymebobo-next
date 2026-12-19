package com.chenan.flymebobo;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.UserDictionary;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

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
 * v1291（wei 2026-12-17 04:19 定窄版、04:34 纠正
 * 加回通用版：他没说只用一个输入法，输入法学习
 * 本来就是通用的——04:21 那句「一个输入法应该就
 * 够了」是我理解错了，他原意是通用读法一个就够、
 * 不必逐家写死）：魅族搜狗的用户词库叫 files/
 * usrdict3（usr 不是 user），v1287–v1290 的 files/
 * *user* glob 一条都匹配不上，learnRound 喂了 0
 * 个词。窄修照做（搜狗标准版和魅族版各加一条
 * *usrdict* glob，再给魅族版加一条 s_frequencies.
 * rec；其余 11 条写死 glob 原样留作兜底），再加
 * 通用两层：系统用户词典（标准接口，不用 root）
 * ＋运行时枚举已装输入法、按模式集读私有词库。
 * dict/ 目录不读——系统词典在里面，会污染学习。
 *
 * v1322（wei 2026-12-19 02:17 定修）：输入法学习
 * 还是 0——v1291 只补了模式，没换读路径；runSu
 * 是 plain su -c，看不见 /data/data。读路径改走
 * nsenter（与 RootAppDb 同一路），nsenter 档下
 * 命令包一层 sh -c（glob 在命名空间里展开）。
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
                // v1291: 魅族搜狗的用户词库叫 files/
                // usrdict3（usr 不是 user），*user*
                // 一条都匹配不上，learnRound 喂了 0
                // 个词。标准版和魅族版各加一条
                // *usrdict*，再给魅族版加词频记录
                // s_frequencies.rec（他 files/ 里实
                // 测有的文件）。
                "/data/data/com.sohu.inputmethod.sogou/"
                        + "files/*usrdict*",
                // v1287: wei 用搜狗输入法魅族版，包名是
                // com.sohu.inputmethod.sogou.meizu，
                // 标准版那行读不到它，单加一行。
                "/data/data/com.sohu.inputmethod.sogou.meizu/"
                        + "files/*user*",
                "/data/data/com.sohu.inputmethod.sogou.meizu/"
                        + "files/*usrdict*",
                "/data/data/com.sohu.inputmethod.sogou.meizu/"
                        + "files/s_frequencies.rec",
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
            String dump = runSuFs("cat " + g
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
     * 系统用户词典：Android 标准接口，不用 root。
     * 读 content://user_dictionary/words（词＋频
     * 次），只返回习惯词（词→次数）。有些输入法
     * （Gboard、AOSP 键盘等）把用户词写在这里，
     * 国产输入法多半不写——这层是通用补充，不替
     * 代私有词库那路。READ_USER_DICTIONARY 是普
     * 通权限，随装即授，不弹框。只读、不写；词频
     * 聚合后返回，原始行不落盘；隐私词由
     * learnFromBehavior 的 isPrivate 再拦一道。
     */
    public static Map<String, Integer> readSystemUserDict(
            Context ctx) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (ctx == null) return out;
        Cursor c = null;
        try {
            Uri uri = UserDictionary.Words.CONTENT_URI;
            c = ctx.getContentResolver().query(uri,
                    new String[]{
                            UserDictionary.Words.WORD,
                            UserDictionary.Words.FREQUENCY},
                    null, null, null);
            if (c == null) return out;
            int wCol = c.getColumnIndex(
                    UserDictionary.Words.WORD);
            int fCol = c.getColumnIndex(
                    UserDictionary.Words.FREQUENCY);
            if (wCol < 0) return out;
            int n = 0;
            while (c.moveToNext()) {
                String w = c.getString(wCol);
                if (w == null || w.length() < 2) continue;
                // 域名/链接本身不学，只学词。
                if (w.contains("://") || w.contains(".com")
                        || w.contains("http")) {
                    continue;
                }
                int f = fCol >= 0 ? c.getInt(fCol) : 1;
                if (f < 1) f = 1;
                Integer old = out.get(w);
                out.put(w, old == null ? f : old + f);
                n++;
                if (n >= 200) break;
            }
            if (!out.isEmpty()) {
                FileLog.i("RootLearn sysdict words="
                        + out.size());
            }
        } catch (Throwable t) {
            FileLog.i("RootLearn sysdict fail " + t);
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return topWords(out, 50);
    }

    /**
     * 运行时枚举输入法：问系统装了哪些输入法，拿
     * 到包名后，对每个包的 files/ 和 databases/
     * 按模式集读私有词库（*user*、*usrdict*、
     * *userdict*、*lexicon*、*frequencies*）。换手
     * 机、换输入法不用再改代码；写死 glob 留作兜
     * 底。dict/ 目录不读——系统词典在里面，会污
     * 染学习。只记路径和字节数，不记词内容。
     */
    public static Map<String, Integer> readImeWordsDynamic(
            Context ctx) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (ctx == null || !isRootLearnOn(ctx)) return out;
        List<String> pkgs = new ArrayList<>();
        try {
            InputMethodManager imm =
                    (InputMethodManager) ctx.getSystemService(
                            Context.INPUT_METHOD_SERVICE);
            if (imm == null) return out;
            for (InputMethodInfo info
                    : imm.getInputMethodList()) {
                if (info == null) continue;
                String pkg = info.getPackageName();
                if (pkg == null || pkg.isEmpty()) continue;
                if (!pkgs.contains(pkg)) pkgs.add(pkg);
            }
        } catch (Throwable t) {
            FileLog.i("RootLearn ime list fail " + t);
            return out;
        }
        String[] patterns = {"*user*", "*usrdict*",
                "*userdict*", "*lexicon*", "*frequencies*"};
        String[] dirs = {"files", "databases"};
        for (String pkg : pkgs) {
            for (String dir : dirs) {
                for (String pat : patterns) {
                    String g = "/data/data/" + pkg + "/"
                            + dir + "/" + pat;
                    String dump = runSuFs("cat " + g
                            + " 2>/dev/null | strings"
                            + " 2>/dev/null | head -n 500");
                    if (dump == null) continue;
                    if (!dump.isEmpty()) {
                        FileLog.i("RootLearn ime glob=" + g
                                + " bytes=" + dump.length());
                    }
                    countHabitWords(dump, out);
                }
            }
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
            String dump = runSuFs("sqlite3 " + db
                    + " \"select title,url from urls"
                    + " order by last_visit_time desc"
                    + " limit 200;\" 2>/dev/null");
            if (dump == null || dump.isEmpty()) {
                dump = runSuFs("strings " + db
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
        // v1296：走 RootAppDb.DbReader（Android API
        // 为主，sqlite3 二进制为备选；v1295 的直跑
        // sqlite3 退掉——设备上未必有 sqlite3）。
        // 打不开返回空串，不抛错。
        RootAppDb.DbReader rd = null;
        try {
            rd = RootAppDb.openDbReader(ctx, pkg,
                    dbRelPath);
            if (rd == null || rd.encrypted) return "";
            String out = rd.query(sql);
            return out == null ? "" : out;
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (rd != null) rd.close();
        }
    }

    /**
     * root 学一轮：输入法词＋系统用户词典词＋浏览
     * 器历史词喂给自我补充（只喂习惯词，原始内容
     * 不进）；每天最多一轮（SelfSupplement.
     * maybeDailyScan 的日期标记复用，不另开账）。
     * 通用两层（系统词典＋运行时枚举）与写死 glob
     * 互为补充：写死那路抓不到的，枚举那路按模式
     * 集再抓一遍；系统词典那路抓标准接口里的词。
     */
    public static void learnRound(Context ctx) {
        if (ctx == null || !isRootLearnOn(ctx)) return;
        if (!SelfSupplement.isOn(ctx)) return;
        try {
            Map<String, Integer> words =
                    new LinkedHashMap<>();
            mergeInto(words, readImeWords(ctx));
            mergeInto(words, readSystemUserDict(ctx));
            mergeInto(words, readImeWordsDynamic(ctx));
            mergeInto(words, readBrowserHistory(ctx));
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

    /** 词频合并：同词次数相加。 */
    private static void mergeInto(
            Map<String, Integer> dst,
            Map<String, Integer> src) {
        for (Map.Entry<String, Integer> e
                : src.entrySet()) {
            Integer old = dst.get(e.getKey());
            dst.put(e.getKey(), old == null
                    ? e.getValue() : old + e.getValue());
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

    // ---- v1322：全局命名空间读（与 RootAppDb 同路） ----
    // App 的 su 留在 App 自己的挂载命名空间里，
    // /data/data 是被过滤过的视图（v1295 已证实：
    // App 的 su ls 只回 2 条）；输入法词库读不到
    // 就是因为这层。v1291 只补了 *usrdict* 模式，
    // 没换读路径；v1295 的 nsenter 修法只进了
    // RootAppDb，没进 RootLearn——本轮 learnRound
    // fed=0 就是这么来的。探针顺序与 RootAppDb.
    // probeNsMode 一致：nsenter → su -mm →
    // /proc/1/root 直读；都失败回落直跑。
    // runSu（plain su -c）不动：RootAppDb 的探针
    // 与 runSuFs 拿它当直跑底座。

    private static String sNsMode = null;
    private static String sNsPrefix = "";

    private static int countLines(String out) {
        if (out == null || out.isEmpty()) return 0;
        int n = 0;
        for (String line : out.split("\n")) {
            if (!line.trim().isEmpty()) n++;
        }
        return n;
    }

    /** v1322：切全局命名空间探针。探针本身走直跑
     * runSu（前缀还没定，不能经 runSuFs）。首轮
     * 读到才探，探完记模式，只打一行探针日志。 */
    private static void probeNsMode() {
        sNsMode = "none";
        sNsPrefix = "";
        boolean ok = false;
        try {
            String where = runSu(
                    "command -v nsenter 2>/dev/null");
            String path = where == null ? ""
                    : where.trim();
            int cnt = -1;
            if (!path.isEmpty()) {
                String out = runSu(
                        "nsenter -t 1 -m -- ls /data/data"
                        + " 2>/dev/null");
                cnt = countLines(out);
                if (cnt >= 50) {
                    sNsMode = "nsenter";
                    // v1298：前缀必须带 "--" 才停住
                    // nsenter 自己的 getopt——没它时，
                    // 被包命令里的 -l/-c 之类会被
                    // nsenter 当成自己的选项吞掉。
                    sNsPrefix = "nsenter -t 1 -m -- ";
                    ok = true;
                } else {
                    String out2 = runSu(
                            "nsenter --mount=/proc/1/ns/mnt"
                            + " -- ls /data/data 2>/dev/null");
                    int cnt2 = countLines(out2);
                    if (cnt2 > cnt) cnt = cnt2;
                    if (cnt2 >= 50) {
                        sNsMode = "nsenter";
                        sNsPrefix = "nsenter"
                                + " --mount=/proc/1/ns/mnt"
                                + " -- ";
                        ok = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!ok) {
            try {
                String out = runSuMm(
                        "ls /data/data 2>/dev/null");
                int cnt = countLines(out);
                if (cnt >= 50) {
                    sNsMode = "mm";
                    ok = true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (!ok) {
            try {
                String out = runSu(
                        "ls /proc/1/root/data/data"
                        + " 2>/dev/null");
                int cnt = countLines(out);
                if (cnt >= 50) {
                    sNsMode = "proc1";
                    ok = true;
                }
            } catch (Throwable ignored) {
            }
        }
        FileLog.i("RootLearn nsenter ok=" + ok
                + " mode=" + sNsMode);
    }

    /** v1322：走全局命名空间的 su（-mm 档；
     * KernelSU 未必支持 -mm，不支持返回 null）。
     * 与 RootAppDb.runSuMm 同口径（10 秒超时）。 */
    private static String runSuMm(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(
                    new String[]{"su", "-mm", "-c", cmd});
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
            reader.join(5000);
            synchronized (bos) {
                return bos.toString("UTF-8").trim();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1322：proc1 档把命令里的 /data/data 换
     * 成 /proc/1/root/data/data；别的档原样。 */
    private static String proc1Path(String cmd) {
        if (cmd == null) return cmd;
        return cmd.replace("/data/data/",
                "/proc/1/root/data/data/");
    }

    /** v1322：文件系统读走当前命名空间模式。
     * nsenter 档下命令包一层 sh -c：glob 必须在
     * 命名空间里展开——外层 shell 展开的话（过
     * 滤过的视图）匹配不上，cat 拿到字面量就空
     * 回。mm / proc1 / none 档不包（mm 整条在全
     * 局命名空间里跑；proc1 的 /proc/1/root 前缀
     * 外层看得见）。不走文件系统的（id 探测）仍
     * 用直跑 runSu，不要经这里。 */
    static String runSuFs(String cmd) {
        if (sNsMode == null) probeNsMode();
        if ("nsenter".equals(sNsMode)) {
            return runSu(sNsPrefix + "sh -c '"
                    + cmd.replace("'", "'\\''") + "'");
        }
        if ("mm".equals(sNsMode)) {
            return runSuMm(cmd);
        }
        if ("proc1".equals(sNsMode)) {
            return runSu(proc1Path(cmd));
        }
        return runSu(cmd);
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
            reader.join(5000);
            synchronized (bos) {
                return bos.toString("UTF-8").trim();
            }
        } catch (Throwable t) {
            return null;
        }
    }
}
