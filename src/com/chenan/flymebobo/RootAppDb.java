package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * v1292: 自动检测所有应用的库 + 深链自动检测
 * （wei 2026-12-17 07:42–07:45 定：通用，不写死
 * 任何 App；起因是补货卡只写「美团外卖该补一单
 * 了」没写买什么——通知里根本没有菜名，菜名在
 * 美团私有订单库里）。
 *
 * 预览：zi-dong-jian-ce-ying-yong-shu-ju-ku-yu-lan
 * （位置已按 wei 07:47 纠正：入口在「我的 › 数
 * 据·安全·关于 › 安全」，与学习与隐私并列；预
 * 览样机写的「管家 › 学习与隐私」已作废）。
 * 两个选项 wei 08:31 定「就按推荐的做」：①新
 * 检测到的应用默认开（v1294 起面板不再提一句）；
 * ②检测频率每天一次，只扫变过的库。
 *
 * 四步（预览原样）：①枚举你装的应用（系统应用
 * 不扫，输入法照样扫）——root 列出你装的 App
 * 的私有目录，找到数据库文件；②看表
 * 结构认类型——先只看表名和列名，不看内容，
 * 只认订单/播放/搜索/收藏/购物车/浏览六类；
 * ③只抽习惯字段——只抽名称+时间+次数，认不出
 * 的表跳过并记诊断、不硬猜，加密的库跳过；
 * ④归进我的喜好，标清来源。
 *
 * 红线（预览七条，一字不改）：私聊不读；密码、
 * 验证码、支付凭证不记；只读不改；本地加密存；
 * 每个应用能单独关；支付类整项跳过；深链只试
 * 安全入口。微信和支付宝整项跳过。
 *
 * 门：root 读取同意（RootLearn.isRootLearnOn）＋
 * 本功能总开关（默认开）＋自我学习总开关；三
 * 道门缺一道不扫。每天最多一轮（日期标记），
 * 只扫变过的库（库 mtime/size 指纹）。所有账
 * 都落本类自己的 prefs（flymebobo_appdb），
 * 不混进别的账。v1294 起面板不再提一句（wei
 * 2026-12-17 09:09 定）：新应用默认开照样，
 * 只是不往面板上写提示。
 *
 * 日志只记数量与表结构（表名/列名），不记词内
 * 容、不记菜名——菜名在我的喜好里验（来源标
 * App 名）、在补货卡上验。
 *
 * v1296：0 条习惯根因（v1295 日志证实）——nsenter
 * 修通后扫到 450 个库，但 450 个全被标「加密」；
 * 50 个包的库全是真加密的可能性极低，疑点是设备
 * 上根本没有 sqlite3 二进制（scanDb/tableCols/
 * readAppDb 全靠它读库；日志里一行 sqlite3 相关
 * 的都没有）。修法：读库改走 Android 自带 SQLite
 * API——先把库拷到自己 cache 里再用 openDatabase
 * 打开（框架自带、永远有），sqlite3 二进制只当备
 * 选（探针确认在才走）；拷失败/打不开且非加密原因
 * 不算加密，只算读失败。指纹也修：find -printf
 * 一次拿路径+大小+mtime（toybox 未必支持，先探），
 * 再回落 stat，再回落 ls -l 解析；find 返回空时打
 * 明原因，不再静默 empty。
 */
public final class RootAppDb {

    private static final String PREFS = "flymebobo_appdb";
    private static final String KEY_ON = "on";
    private static final String KEY_APPS = "apps";
    private static final String KEY_DBSTATE = "dbstate";
    private static final String KEY_LINKS = "deeplinks";
    private static final String KEY_ORDERS = "orders";
    private static final String KEY_APPLIST = "applist";
    private static final String KEY_LAST_SCAN = "lastscan";
    private static final String KEY_LAST_DAY = "lastday";
    private static final String KEY_NEW_APPS = "newapps";
    /** v1324: 打开时探测记录（每包：版本/时间/深链状态/
     * Manifest 声明）。 */
    private static final String KEY_PROBE = "probe1324";
    /** v1324: 正在探的包（pkg#vc），防同一包同版本重复排队。 */
    private static final java.util.Set<String> sProbing =
            new java.util.HashSet<>();

    /** v1294：输入法包名集（InputMethodManager
     * 列出；系统应用里不包括输入法，照样扫）。
     * 系统应用集（listPkgs 一轮 PM 时算出）。 */
    private static Set<String> sImePkgs = null;
    private static Set<String> sSysPkgs = null;

    /** v1296：工具链探针结果（每轮开头探一次）。
     * sqlite3 二进制在不在；find -printf 支不支持；
     * find -printf 拿到的库指纹（路径→mtime_size）。
     * v1297：find 本身能不能列目录（sFindOk）、
     * toybox find 能不能列（sToyboxFindOk）、
     * toybox find -printf 支不支持
     * （sToyboxFindPrintfOk）。 */
    private static boolean sSqlite3Ok = false;
    private static boolean sFindPrintfOk = false;
    private static boolean sFindOk = false;
    private static boolean sToyboxFindOk = false;
    private static boolean sToyboxFindPrintfOk = false;
    private static java.util.Map<String, String> sDbFp =
            new LinkedHashMap<>();
    /** v1296：本轮读库计数（api / sqlite3 / 失败）。 */
    private static int sDbReadApi = 0;
    private static int sDbReadSqlite3 = 0;
    private static int sDbReadFail = 0;
    /** v1298：本轮列库计数（ls -R 递归那路找到
     * 的库文件数/有库的 App 数/是否走过 lsR）。 */
    private static int sDblsFiles = 0;
    private static int sDblsPkgs = 0;
    private static boolean sDblsViaLsR = false;

    /** 整项跳过的包（预览定）：微信主库加密又是
     * 聊天，支付宝是支付数据。不是按名歧视——
     * 这两家的数据类型本身就在红线里。 */
    private static final String PKG_WECHAT =
            "com.tencent.mm";
    private static final String PKG_ALIPAY =
            "com.eg.android.AlipayGphone";
    /** v1297：表名普查只对美团全列（补货卡写菜名
     * 的原始目标就卡在这家订单表的名字上）。 */
    private static final String PKG_MEITUAN =
            "com.sankuai.meituan";
    /** v1332：魅族音乐例外包（wei 2026-12-19 07:07
     * 点头）：用户听歌的 App，QQ音乐魅族版 9.6.1，
     * 预装且从没更新过，按系统应用规则会被跳过；
     * 直接放深链要靠探它拿 Manifest 声明，所以这
     * 一个包按非系统应用算。只这一个包。 */
    private static final String PKG_MEIZU_MUSIC =
            "com.meizu.media.music";

    /** 表名里带这些词的一律不读（聊天/密码/支
     * 付/凭证类），只计数，不取样。 */
    private static final String[] EXCLUDE_TABLE = {
            "message", "msg", "chat", "conversation",
            "sms", "password", "passwd", "pwd", "token",
            "secret", "credential", "auth", "account",
            "pay", "payment", "bank", "card", "cert",
            "keystore", "cookie", "session"
    };

    /** 可学的六类（表名或列名命中即认）。 */
    private static final String KIND_ORDER = "order";
    private static final String KIND_PLAY = "play";
    private static final String KIND_SEARCH = "search";
    private static final String KIND_FAV = "fav";
    private static final String KIND_CART = "cart";
    private static final String KIND_BROWSE = "browse";

    /** 习惯字段列名（按优先序取前三个）。 */
    private static final String[] TEXT_COLS = {
            "food", "dish", "goods", "product", "title",
            "name", "keyword", "query", "shop", "store",
            "item", "place", "url"
    };
    private static final String[] TIME_COLS = {
            "order_time", "buy_time", "last_time",
            "created_at", "update_at", "timestamp",
            "time", "date"
    };
    private static final String[] SHOP_COLS = {
            "shop", "store", "seller", "merchant"
    };

    /** 常见搜索地址格式（scheme 已测到后逐个试，
     * 只试搜索/打开入口，不试下单/支付）。 */
    private static final String[] SEARCH_PATHS = {
            "search?q=", "search?keyword=",
            "search?query=", "search?kw=",
            "search?key="
    };

    private static final int MAX_APPS_PER_ROUND = 150;
    /** v1298：每 App 最多收 20 个库（原来 12；递
     * 归后子目录的库也要进来，顶层 12 个就截断
     * 会把子目录的漏掉）。 */
    private static final int MAX_DBS_PER_APP = 20;
    private static final int MAX_TABLES_PER_DB = 20;
    private static final int MAX_ORDERS = 200;

    private RootAppDb() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    // ---------- 开关 ----------

    /** 总开关（默认开；关掉整功能停，学到的不动）。 */
    public static boolean isOn(Context ctx) {
        if (ctx == null) return false;
        try {
            return prefs(ctx).getBoolean(KEY_ON, true);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setOn(Context ctx, boolean on) {
        if (ctx == null) return;
        try {
            prefs(ctx).edit().putBoolean(KEY_ON, on)
                    .apply();
            FileLog.i("RootAppDb switch "
                    + (on ? "on" : "off"));
        } catch (Throwable ignored) {
        }
    }

    /** 整项跳过的包（微信/支付宝/自己）。 */
    public static boolean isSkippedPkg(String pkg) {
        if (pkg == null) return true;
        if (PKG_WECHAT.equals(pkg)
                || PKG_ALIPAY.equals(pkg)) {
            return true;
        }
        return "com.chenan.flymebobo".equals(pkg);
    }

    /** 每 App 开关（新发现的默认开；跳过的包恒关）。 */
    public static boolean isAppEnabled(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return false;
        if (isSkippedPkg(pkg)) return false;
        if (isSystemApp(ctx, pkg)) return false;
        try {
            JSONObject apps = new JSONObject(
                    prefs(ctx).getString(KEY_APPS, "{}"));
            if (apps.has(pkg)) {
                return apps.optBoolean(pkg, true);
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static void setAppEnabled(Context ctx,
            String pkg, boolean on) {
        if (ctx == null || pkg == null) return;
        if (isSkippedPkg(pkg)) return;
        if (isSystemApp(ctx, pkg)) return;
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject apps = new JSONObject(
                    p.getString(KEY_APPS, "{}"));
            apps.put(pkg, on);
            p.edit().putString(KEY_APPS,
                    apps.toString()).apply();
            FileLog.i("RootAppDb app switch pkg=" + pkg
                    + " on=" + on);
        } catch (Throwable ignored) {
        }
    }

    /** App 显示名（系统标签；拿不到用包名）。 */
    public static String labelFor(Context ctx,
            String pkg) {
        if (pkg == null) return "";
        try {
            PackageManager pm =
                    ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(
                    pkg, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        String known = RecoCard.appDisplayName(pkg);
        if (known != null && !known.equals(pkg)) {
            return known;
        }
        return pkg;
    }

    // ---------- 扫描一轮 ----------

    /**
     * 扫描一轮（每天最多一轮，force=true 只绕过
     * 日期标记、仍只扫变过的库）。在后台线程跑，
     * 不要在主线程调。任何一步失败只记日志、不
     * 抛错、不影响主功能。
     */
    public static void scanRound(Context ctx,
            boolean force) {
        if (ctx == null) return;
        if (!RootLearn.isRootLearnOn(ctx)
                || !isOn(ctx)
                || !SelfSupplement.isOn(ctx)) {
            return;
        }
        try {
            SharedPreferences p = prefs(ctx);
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            int day = c.get(java.util.Calendar
                    .DAY_OF_YEAR);
            if (!force && p.getInt(KEY_LAST_DAY, -1)
                    == day) {
                return;
            }
            p.edit().putInt(KEY_LAST_DAY, day).apply();
            long start = System.currentTimeMillis();
            sDbFp.clear();
            sDbReadApi = 0;
            sDbReadSqlite3 = 0;
            sDbReadFail = 0;
            sDblsFiles = 0;
            sDblsPkgs = 0;
            sDblsViaLsR = false;
            cleanupAppDbCache(ctx);
            int appsSeen = 0;
            int dbsSeen = 0;
            int learned = 0;
            int orders = 0;
            int linksOk = 0;
            int skippedEnc = 0;
            int skippedUnknown = 0;
            int skippedExcluded = 0;
            int newApps = 0;
            refreshImePkgs(ctx);
            suProbe(ctx);
            probeNsMode(ctx);
            probeToolchain(ctx);
            List<String> pkgs = listPkgs(ctx);
            java.util.Map<String, java.util.List<String>>
                    dbMap = buildDbMap(ctx);
            JSONObject dbState = new JSONObject(
                    p.getString(KEY_DBSTATE, "{}"));
            JSONObject newDbState = new JSONObject();
            JSONArray appList = new JSONArray();
            // v1324: 旧行（关掉的应用要留着，不然开关
            // 没了、再也打不开；以前整轮重建会把关掉
            // 的应用丢掉）。
            java.util.Map<String, JSONObject> oldRows =
                    new java.util.HashMap<>();
            JSONArray oldList = lastAppList(ctx);
            for (int oi = 0; oi < oldList.length(); oi++) {
                JSONObject oo = oldList.optJSONObject(oi);
                if (oo != null) {
                    oldRows.put(oo.optString("pkg", ""), oo);
                }
            }
            for (String pkg : pkgs) {
                if (appsSeen >= MAX_APPS_PER_ROUND) break;
                if (isSkippedPkg(pkg)) continue;
                if (isSystemApp(ctx, pkg)) continue;
                appsSeen++;
                boolean enabled = isAppEnabled(ctx, pkg);
                boolean isNew = isNewApp(ctx, pkg);
                if (isNew && enabled) {
                    newApps++;
                    noteNewApp(ctx, pkg);
                }
                if (!enabled) {
                    JSONObject old = oldRows.get(pkg);
                    JSONObject row = new JSONObject();
                    row.put("pkg", pkg);
                    row.put("label", old == null
                            ? labelFor(ctx, pkg)
                            : old.optString("label",
                                    labelFor(ctx, pkg)));
                    row.put("kind", old == null ? ""
                            : old.optString("kind", ""));
                    row.put("link", old == null ? "未测通"
                            : old.optString("link", "未测通"));
                    row.put("fed", old == null ? 0
                            : old.optInt("fed", 0));
                    row.put("enabled", false);
                    appList.put(row);
                    continue;
                }
                String label = labelFor(ctx, pkg);
                List<String> dbs = null;
                boolean fromList = false;
                if (dbMap != null) {
                    dbs = dbMap.get(pkg);
                }
                if (dbs == null || dbs.isEmpty()) {
                    dbs = listDbs(pkg);
                    fromList = true;
                }
                if (fromList && dbs != null
                        && !dbs.isEmpty()) {
                    sDblsFiles += dbs.size();
                    sDblsPkgs++;
                }
                if (dbs == null || dbs.isEmpty()) {
                    FileLog.i("RootAppDb nodbs pkg="
                            + pkg);
                }
                // v1324: 变库＋Manifest 深链（与打开时探
                // 共用一套 probeDbs / probeDeepLink；
                // dumpsys 读 scheme 那路已撤）。
                DbProbeResult dbRes = probeDbs(ctx, pkg,
                        label, dbs, dbState, newDbState,
                        MAX_APPS_PER_ROUND * 6 - dbsSeen);
                dbsSeen += dbRes.dbsSeen;
                learned += dbRes.learned;
                orders += dbRes.orders;
                skippedEnc += dbRes.skippedEnc;
                skippedUnknown += dbRes.skippedUnknown;
                skippedExcluded += dbRes.skippedExcluded;
                String uri = probeDeepLink(ctx, pkg);
                String linkStatus = (uri != null
                        || hasDeepLink(ctx, pkg))
                        ? "已测通" : "未测通";
                if ("已测通".equals(linkStatus)) {
                    linksOk++;
                }
                JSONObject row = new JSONObject();
                row.put("pkg", pkg);
                row.put("label", label);
                row.put("kind", dbRes.kindFound);
                row.put("link", linkStatus);
                row.put("fed", dbRes.learned);
                row.put("enabled", enabled);
                appList.put(row);
            }
            // v1295：跳过的系统应用整行不显示，
            // 不再往开关列表里追加 sys 行。
            learnFromRealLinks(ctx);
            JSONObject sum = new JSONObject();
            sum.put("ts", System.currentTimeMillis());
            sum.put("apps", appsSeen);
            sum.put("dbs", dbsSeen);
            sum.put("learned", learned);
            sum.put("orders", orders);
            sum.put("links", linksOk);
            sum.put("skipEnc", skippedEnc);
            sum.put("skipUnknown", skippedUnknown);
            sum.put("skipExcluded", skippedExcluded);
            sum.put("newApps", newApps);
            sum.put("readFail", sDbReadFail);
            sum.put("ms",
                    System.currentTimeMillis() - start);
            p.edit()
                    .putString(KEY_DBSTATE,
                            newDbState.toString())
                    .putString(KEY_APPLIST,
                            appList.toString())
                    .putString(KEY_LAST_SCAN,
                            sum.toString())
                    .apply();
            FileLog.i("RootAppDb scan apps=" + appsSeen
                    + " dbs=" + dbsSeen
                    + " learned=" + learned
                    + " orders=" + orders
                    + " links=" + linksOk
                    + " skipEnc=" + skippedEnc
                    + " skipUnknown=" + skippedUnknown
                    + " skipExcluded=" + skippedExcluded
                    + " newApps=" + newApps
                    + " readFail=" + sDbReadFail
                    + " dbreadApi=" + sDbReadApi
                    + " dbreadSqlite3=" + sDbReadSqlite3);
            FileLog.i("RootAppDb dbls via="
                    + (sDblsViaLsR ? "lsR" : "ls")
                    + " files=" + sDblsFiles
                    + " pkgs=" + sDblsPkgs);
        } catch (Throwable t) {
            FileLog.i("RootAppDb scan fail " + t);
        }
    }

    /** 上次扫描汇总（设置页显示；没有返回 null）。 */
    public static JSONObject lastScan(Context ctx) {
        if (ctx == null) return null;
        try {
            String s = prefs(ctx).getString(KEY_LAST_SCAN,
                    "");
            if (s == null || s.isEmpty()) return null;
            return new JSONObject(s);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 上次扫到的 App 列表（设置页每 App 开关用）。 */
    public static JSONArray lastAppList(Context ctx) {
        if (ctx == null) return new JSONArray();
        try {
            return new JSONArray(prefs(ctx).getString(
                    KEY_APPLIST, "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /** 今天新发现的 App（设置页新发现）。 */
    public static JSONArray newAppsToday(Context ctx) {
        if (ctx == null) return new JSONArray();
        try {
            JSONObject o = new JSONObject(prefs(ctx)
                    .getString(KEY_NEW_APPS, "{}"));
            String today = todayStr();
            if (!today.equals(o.optString("day", ""))) {
                return new JSONArray();
            }
            return o.optJSONArray("apps") == null
                    ? new JSONArray()
                    : o.optJSONArray("apps");
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private static String todayStr() {
        return new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date());
    }

    private static boolean isNewApp(Context ctx,
            String pkg) {
        try {
            JSONObject apps = new JSONObject(
                    prefs(ctx).getString(KEY_APPS, "{}"));
            return !apps.has(pkg);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 新应用默认开（选项①）：记进今日新发现账
     * （App 页「新发现」用）。v1294 起面板不再
     * 提一句，不再往面板上写提示。 */
    private static void noteNewApp(Context ctx,
            String pkg) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject o = new JSONObject(
                    p.getString(KEY_NEW_APPS, "{}"));
            String today = todayStr();
            JSONArray apps;
            if (today.equals(o.optString("day", ""))
                    && o.optJSONArray("apps") != null) {
                apps = o.optJSONArray("apps");
            } else {
                o = new JSONObject();
                o.put("day", today);
                apps = new JSONArray();
                o.put("apps", apps);
            }
            String label = labelFor(ctx, pkg);
            for (int i = 0; i < apps.length(); i++) {
                if (pkg.equals(apps.optJSONObject(i)
                        .optString("pkg", ""))) {
                    return;
                }
            }
            JSONObject row = new JSONObject();
            row.put("pkg", pkg);
            row.put("label", label);
            apps.put(row);
            p.edit().putString(KEY_NEW_APPS,
                    o.toString()).apply();
            // v1294：面板不再提一句（wei 2026-12-17
            // 09:09 定）——不再往面板上写提示；
            // 今日新发现账照记（App 页「新发现」用），
            // 新应用默认开照样。
            FileLog.i("RootAppDb new app pkg=" + pkg
                    + " auto-on");
        } catch (Throwable ignored) {
        }
    }

    // ---------- 枚举 ----------

    /** 枚举所有已装 App（v1293 修：两个来源求并集
     * 去重——PackageManager 为主来源（不靠 root、
     * 最稳），root 列 /data/data/ 用来确认私有
     * 目录存在；v1292 只靠 root ls，输出不全时
     * 只剩 1 个包、fallback 又没跑）。 */
    private static List<String> listPkgs(Context ctx) {
        List<String> out = new ArrayList<>();
        int rootN = 0;
        int pmM = 0;
        Set<String> sys = new HashSet<String>();
        // ① PackageManager：主来源，不靠 root。
        try {
            for (ApplicationInfo ai : ctx
                    .getPackageManager()
                    .getInstalledApplications(0)) {
                if (ai == null
                        || ai.packageName == null) {
                    continue;
                }
                pmM++;
                if (!out.contains(ai.packageName)) {
                    out.add(ai.packageName);
                }
                // v1294：系统应用不扫（输入法除外）。
                // 用户自己更新过的系统应用不算系统应用。
                int f = ai.flags;
                boolean isSys = (f & ApplicationInfo
                        .FLAG_SYSTEM) != 0
                        && (f & ApplicationInfo
                        .FLAG_UPDATED_SYSTEM_APP) == 0;
                if (isSys && !isImePkg(ai.packageName)) {
                    sys.add(ai.packageName);
                }
            }
        } catch (Throwable ignored) {
        }
        sSysPkgs = sys;
        // ② root ls /data/data：补私有目录才有的包。
        // v1295：走 runSuFs（全局命名空间），否则
        // App 的 su 命名空间里只看得见 2 条。
        String ls = runSuFs(
                "ls /data/data 2>/dev/null");
        if (ls != null && !ls.isEmpty()) {
            for (String line : ls.split("\n")) {
                String pkg = line.trim();
                if (pkg.isEmpty()
                        || pkg.startsWith(".")) {
                    continue;
                }
                rootN++;
                if (!out.contains(pkg)) out.add(pkg);
            }
        }
        FileLog.i("RootAppDb enum root=" + rootN
                + " pm=" + pmM
                + " total=" + out.size()
                + " sysSkipped=" + sys.size());
        return out;
    }

    /** v1294：输入法包名集（InputMethodManager
     * 列出；拿不到时按包名含 inputmethod 兜底，
     * 不让输入法被当系统应用跳过）。 */
    private static void refreshImePkgs(Context ctx) {
        Set<String> s = new HashSet<String>();
        try {
            InputMethodManager imm =
                    (InputMethodManager) ctx.getSystemService(
                            Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (InputMethodInfo info
                        : imm.getInputMethodList()) {
                    if (info == null) continue;
                    String p = info.getPackageName();
                    if (p != null && !p.isEmpty()) {
                        s.add(p);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (s.isEmpty()) {
            try {
                for (ApplicationInfo ai : ctx
                        .getPackageManager()
                        .getInstalledApplications(0)) {
                    if (ai == null
                            || ai.packageName == null) {
                        continue;
                    }
                    if (ai.packageName.toLowerCase(
                            java.util.Locale.US).contains(
                            "inputmethod")) {
                        s.add(ai.packageName);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        sImePkgs = s;
        FileLog.i("RootAppDb ime pkgs=" + s.size());
    }

    private static boolean isImePkg(String pkg) {
        return pkg != null && sImePkgs != null
                && sImePkgs.contains(pkg);
    }

    /** v1294：是不是系统应用（输入法除外；用户
     * 自己更新过的系统应用不算）。v1332：魅族音乐
     * 例外——预装 9.6.1 从没更新过，按上面规则算
     * 系统应用；但它是用户听歌的 App，直接放深链
     * 要靠探它拿 Manifest 声明，所以这一个包按非
     * 系统应用算（wei 2026-12-19 07:07 点头）。 */
    private static boolean isSystemApp(Context ctx,
            String pkg) {
        if (pkg == null) return false;
        if (PKG_MEIZU_MUSIC.equals(pkg)) return false;
        if (isImePkg(pkg)) return false;
        if (sSysPkgs != null) {
            return sSysPkgs.contains(pkg);
        }
        try {
            ApplicationInfo ai = ctx.getPackageManager()
                    .getApplicationInfo(pkg, 0);
            if (ai == null) return false;
            int f = ai.flags;
            return (f & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (f & ApplicationInfo
                    .FLAG_UPDATED_SYSTEM_APP) == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1294：一轮一次的 su 探针——id 看 su 是不
     * 是真 root，ls -ld 看私有目录看不看得见。
     * 下次日志凭这两行定 dbs=0 是权限还是枚举。 */
    private static void suProbe(Context ctx) {
        try {
            String id = RootLearn.runSu("id");
            FileLog.i("RootAppDb suprobe id="
                    + (id == null ? "null" : id.trim()));
            String ld = RootLearn.runSu(
                    "ls -ld /data/data 2>&1");
            FileLog.i("RootAppDb suprobe lsld="
                    + (ld == null ? "null" : ld.trim()));
        } catch (Throwable ignored) {
        }
    }

    // ---------- v1295：挂载命名空间 ----------

    // 当前文件系统读走哪路：nsenter（进 PID 1 的
    // 挂载命名空间）| mm（su -mm）| proc1
    // （/proc/1/root 直读）| none（直跑，同 v1294）。
    private static String sNsMode = "none";
    private static String sNsPrefix = "";

    /** v1295：切全局命名空间探针。App 的 su 留
     * 在 App 自己的命名空间里，/data/data 是被过
     * 滤过的视图（ls 只回 2 条；终端的 su 看得
     * 见全量）；进 PID 1 的命名空间才能看到全量。
     * 顺序：nsenter → su -mm → /proc/1/root 直读；
     * 都失败回落直跑。每轮开头跑一次，只记数量。 */
    private static void probeNsMode(Context ctx) {
        sNsMode = "none";
        sNsPrefix = "";
        try {
            String where = RootLearn.runSu(
                    "command -v nsenter 2>/dev/null");
            String path = where == null ? ""
                    : where.trim();
            int cnt = -1;
            if (!path.isEmpty()) {
                String out = RootLearn.runSu(
                        "nsenter -t 1 -m -- ls /data/data"
                        + " 2>/dev/null");
                cnt = countLines(out);
                if (cnt >= 50) {
                    sNsMode = "nsenter";
                    // v1298：前缀必须带 "--" 才停住
                    // nsenter 自己的 getopt——没它时，
                    // 被包命令里的 -l/-c/-maxdepth 之
                    // 类会被 nsenter 当成自己的选项吞
                    // 掉（v1297 探针：find 报 Unknown
                    // option 'xdepth'；ls -l / stat
                    // 全空回，指纹因此全失败）。
                    sNsPrefix = "nsenter -t 1 -m -- ";
                    FileLog.i("RootAppDb nsenter ok=true"
                            + " cnt=" + cnt
                            + " path=" + path);
                    FileLog.i("RootAppDb nsmode"
                            + " mode=nsenter");
                    return;
                }
                String out2 = RootLearn.runSu(
                        "nsenter --mount=/proc/1/ns/mnt"
                        + " -- ls /data/data 2>/dev/null");
                int cnt2 = countLines(out2);
                if (cnt2 > cnt) cnt = cnt2;
                if (cnt2 >= 50) {
                    sNsMode = "nsenter";
                    sNsPrefix = "nsenter"
                            + " --mount=/proc/1/ns/mnt -- ";
                    FileLog.i("RootAppDb nsenter ok=true"
                            + " cnt=" + cnt2
                            + " path=" + path);
                    FileLog.i("RootAppDb nsmode"
                            + " mode=nsenter");
                    return;
                }
            }
            FileLog.i("RootAppDb nsenter ok=false"
                    + " cnt=" + cnt
                    + (path.isEmpty() ? ""
                            : " path=" + path));
        } catch (Throwable ignored) {
        }
        try {
            String out = runSuMm(
                    "ls /data/data 2>/dev/null");
            int cnt = countLines(out);
            if (cnt >= 50) {
                sNsMode = "mm";
                FileLog.i("RootAppDb nsmm ok=true"
                        + " cnt=" + cnt);
                FileLog.i("RootAppDb nsmode mode=mm");
                return;
            }
            FileLog.i("RootAppDb nsmm ok=false"
                    + " cnt=" + cnt);
        } catch (Throwable ignored) {
        }
        try {
            String out = RootLearn.runSu(
                    "ls /proc/1/root/data/data"
                    + " 2>/dev/null");
            int cnt = countLines(out);
            if (cnt >= 50) {
                sNsMode = "proc1";
                FileLog.i("RootAppDb proc1 ok=true"
                        + " cnt=" + cnt);
                FileLog.i("RootAppDb nsmode mode=proc1");
                return;
            }
            FileLog.i("RootAppDb proc1 ok=false"
                    + " cnt=" + cnt);
        } catch (Throwable ignored) {
        }
        FileLog.i("RootAppDb nsmode mode=none");
    }

    /** v1296：工具链探针（每轮开头跑一次，只记
     * 结果）。sqlite3 在不在、stat/find 能不能
     * 用、find -printf 支不支持，下份日志凭这几
     * 行定死是不是 sqlite3 缺失。 */
    private static void probeToolchain(Context ctx) {
        sSqlite3Ok = false;
        sFindPrintfOk = false;
        sFindOk = false;
        sToyboxFindOk = false;
        sToyboxFindPrintfOk = false;
        try {
            String which = runSuFs("command -v sqlite3"
                    + " stat find cp chmod 2>/dev/null");
            String ver = runSuFs(
                    "sqlite3 --version 2>/dev/null");
            sSqlite3Ok = ver != null && !ver.isEmpty();
            FileLog.i("RootAppDb sqlite3probe which="
                    + (which == null ? ""
                            : which.trim().replace("\n",
                                    ","))
                    + " ver=" + (ver == null ? ""
                            : ver.trim()));
        } catch (Throwable ignored) {
        }
        try {
            String st = runSuFs("stat -c '%Y %s'"
                    + " /data/data 2>/dev/null");
            String fc = runSuFs("find /data/data"
                    + " -maxdepth 1 -type d 2>/dev/null"
                    + " | wc -l");
            String fp = runSuFs("find /data/data"
                    + " -maxdepth 1 -type d -printf"
                    + " \"%p|%s|%T@\\n\" 2>/dev/null"
                    + " | head -3");
            sFindPrintfOk = fp != null && !fp.isEmpty()
                    && fp.contains("|")
                    && fp.contains("/data/data/");
            try {
                sFindOk = fc != null
                        && Integer.parseInt(
                                fc.trim()) > 0;
            } catch (Throwable ignored) {
                sFindOk = false;
            }
            FileLog.i("RootAppDb toolprobe stat="
                    + (st == null ? "" : st.trim())
                    + " findCnt=" + (fc == null ? ""
                            : fc.trim())
                    + " findprintf="
                    + (sFindPrintfOk ? "ok" : "fail"));
        } catch (Throwable ignored) {
        }
        try {
            // v1297：find 返回 0 的根因探针。raw 不重
            // 定向 stderr（"not found" 这类报错要露
            // 出来）；再试 toybox 多调用二进制直接调
            // find applet；最后看 ls -l 的原始格式
            // （指纹解析假定大小是第 5 字段）。
            String lsFind = runSuFs(
                    "ls /system/bin/find"
                    + " /system/xbin/find /bin/find"
                    + " /system/bin/toybox 2>&1"
                    + " | head -5");
            String rawFind = runSuFs(
                    "find /data/data -maxdepth 1"
                    + " -type d 2>&1 | head -5");
            String tbFind = runSuFs(
                    "toybox find /data/data"
                    + " -maxdepth 1 -type d 2>&1"
                    + " | head -5");
            String tbPrintf = runSuFs(
                    "toybox find /data/data"
                    + " -maxdepth 1 -type d -printf"
                    + " \"%p|%s|%T@\\n\" 2>&1"
                    + " | head -3");
            sToyboxFindOk = tbFind != null
                    && !tbFind.isEmpty()
                    && tbFind.contains("/data/data/");
            sToyboxFindPrintfOk = tbPrintf != null
                    && !tbPrintf.isEmpty()
                    && tbPrintf.contains("|")
                    && tbPrintf.contains("/data/data/");
            FileLog.i("RootAppDb finddiag2 lsfind="
                    + flatLog(lsFind)
                    + " raw=" + flatLog(rawFind)
                    + " toybox=" + flatLog(tbFind)
                    + " toyboxprintf="
                    + (sToyboxFindPrintfOk
                            ? "ok" : "fail"));
            String lsFmt = runSuFs(
                    "ls -l /data/data 2>/dev/null"
                    + " | head -3");
            FileLog.i("RootAppDb lsprobe raw="
                    + flatLog(lsFmt));
        } catch (Throwable ignored) {
        }
    }

    private static void deleteQuietly(File f) {
        if (f == null) return;
        try {
            f.delete();
        } catch (Throwable ignored) {
        }
    }

    /** v1296：每轮开头清掉上轮残留的库拷贝。 */
    private static void cleanupAppDbCache(Context ctx) {
        try {
            File dir = new File(ctx.getCacheDir(),
                    "appdb");
            if (dir.exists() && dir.isDirectory()) {
                File[] fs = dir.listFiles();
                if (fs != null) {
                    for (File f : fs) {
                        deleteQuietly(f);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static int countLines(String out) {
        if (out == null || out.isEmpty()) return 0;
        int n = 0;
        for (String line : out.split("\n")) {
            if (!line.trim().isEmpty()) n++;
        }
        return n;
    }

    /** v1297：表名/列名拼成逗号串（普查日志用）。 */
    private static String joinComma(List<String> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (s == null) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(s);
        }
        return sb.toString();
    }

    /** v1297：多行命令输出压成一行（探针日志用，
     * 换行变分号，空输出变空串）。 */
    private static String flatLog(String out) {
        if (out == null) return "";
        return out.trim().replace("\n", ";");
    }

    /** v1295：走全局命名空间的 su（-mm 档；
     * KernelSU 未必支持 -mm，不支持返回 null）。 */
    private static String runSuMm(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(
                    new String[]{"su", "-mm", "-c", cmd});
            final java.io.InputStream in =
                    p.getInputStream();
            final java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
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
                    java.util.concurrent.TimeUnit.SECONDS);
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

    /** v1295：文件系统读走当前命名空间模式。
     * dumpsys 这类不走文件系统的仍用直跑 runSu，
     * 不要经这里。readAppDb 也经这里。 */
    static String runSuFs(String cmd) {
        if ("nsenter".equals(sNsMode)) {
            return RootLearn.runSu(sNsPrefix + cmd);
        }
        if ("mm".equals(sNsMode)) {
            return runSuMm(cmd);
        }
        if ("proc1".equals(sNsMode)) {
            return RootLearn.runSu(proc1Path(cmd));
        }
        return RootLearn.runSu(cmd);
    }

    /** v1295：proc1 档把命令里的 /data/data 换
     * 成 /proc/1/root/data/data；别的档原样。 */
    private static String proc1Path(String cmd) {
        if (cmd == null) return cmd;
        return cmd.replace("/data/data/",
                "/proc/1/root/data/data/");
    }

    /** v1294：一批找全手机的库——一次 find 调用
     * 代替每 App 两次 ls（300 次 su 调用易抖，
     * 且 ls 回空时无从分辨是空目录还是读不到）。
     * 只收 databases/ 下全部文件＋别处的 *.db 类；
     * -journal/-wal/-shm 跳过；每 App 最多 12 个。
     * v1295：find 走 runSuFs（进全局命名空间），
     * 否则 App 的 su 命名空间里只看得见 2 个包
     * 的库；失败（null/空）返回 null，调用方回落
     * 到每 App ls。
     * v1296：先试 find -printf（路径+大小+mtime
     * 一次拿全，指纹直接进 sDbFp；toybox find 未
     * 必支持，探针先探，不支持回落普通 find）；
     * find 返回空时打明原因（diagnoseFindEmpty），
     * 不再静默 empty。
     * v1297：探针已证明 find 返回 0 时不再白跑
     * （dbmap skipfind，直接回落每 App ls）；
     * toybox 里若有 find applet 就走
     * "toybox find"（含 -printf 档）。 */
    private static java.util.Map<String,
            java.util.List<String>> buildDbMap(
                    Context ctx) {
        try {
            // v1297：按探针选 find 二进制。探针已证
            // 明 find 返回 0 时不再白跑（直接回落每
            // App ls）；toybox 多调用二进制里若有
            // find applet 就走它。
            String findBin = null;
            boolean usePrintf = false;
            if (sFindPrintfOk) {
                findBin = "find";
                usePrintf = true;
            } else if (sToyboxFindPrintfOk) {
                findBin = "toybox find";
                usePrintf = true;
            } else if (sFindOk) {
                findBin = "find";
            } else if (sToyboxFindOk) {
                findBin = "toybox find";
            }
            if (findBin == null) {
                FileLog.i("RootAppDb dbmap skipfind");
                return null;
            }
            if (usePrintf) {
                java.util.Map<String,
                        java.util.List<String>> m =
                        parseFindPrintf(ctx, findBin);
                if (m != null) return m;
            }
            String out = runSuFs(
                    findBin + " /data/data -maxdepth 3"
                    + " -type f"
                    + " \\( -path \"*/databases/*\""
                    + " -o -name \"*.db*\" \\)"
                    + " 2>/dev/null");
            if (out == null) {
                FileLog.i("RootAppDb dbmap fail");
                return null;
            }
            if (out.isEmpty()) {
                FileLog.i("RootAppDb dbmap empty");
                diagnoseFindEmpty();
                return null;
            }
            java.util.Map<String, java.util.List<String>>
                    map = new LinkedHashMap<>();
            int files = 0;
            for (String line : out.split("\n")) {
                String[] pr = splitDbPath(line.trim());
                if (pr == null) continue;
                java.util.List<String> l = map.get(pr[0]);
                if (l == null) {
                    l = new ArrayList<String>();
                    map.put(pr[0], l);
                }
                if (l.size() >= MAX_DBS_PER_APP) continue;
                if (!l.contains(pr[1])) {
                    l.add(pr[1]);
                    files++;
                }
            }
            String via = "none".equals(sNsMode)
                    ? "direct" : sNsMode;
            FileLog.i("RootAppDb dbmap via=" + via
                    + " files=" + files
                    + " pkgs=" + map.size());
            return map;
        } catch (Throwable t) {
            FileLog.i("RootAppDb dbmap fail " + t);
            return null;
        }
    }

    /** find 一行解析成（包，相对路径）；不是库
     * 文件返回 null。proc1 档回的 /proc/1/root
     * 前缀归一回标准路径。 */
    private static String[] splitDbPath(String p) {
        if (p == null) return null;
        // v1295：proc1 档 find 回的是
        // /proc/1/root/data/data/...，归一回标准路径。
        if (p.startsWith("/proc/1/root/data/data/")) {
            p = p.substring("/proc/1/root".length());
        }
        if (!p.startsWith("/data/data/")) {
            return null;
        }
        String rest = p.substring("/data/data/".length());
        int slash = rest.indexOf('/');
        if (slash <= 0) return null;
        String pkg = rest.substring(0, slash);
        String rel = rest.substring(slash + 1);
        String low = rel.toLowerCase(java.util.Locale.US);
        if (low.endsWith("-journal")
                || low.endsWith("-wal")
                || low.endsWith("-shm")) {
            return null;
        }
        // databases/ 下全收（很多库没 .db 后缀，
        // 如 GMS 的 MdpSimBasedDatabase）；别处
        // 只收 *.db 类。
        boolean inDbDir = rel.startsWith("databases/");
        boolean isDbName = low.endsWith(".db")
                || low.endsWith(".sqlite")
                || low.endsWith(".sqlite3");
        if (!inDbDir && !isDbName) return null;
        return new String[]{pkg, rel};
    }

    /** v1296：find -printf 一次拿路径+大小+mtime；
     * 解析不出/行数为 0 返回 null，调用方回落普通
     * find。指纹直接进 sDbFp（路径→mtime_size，
     * 与 stat -c '%Y %s' 同格式）。
     * v1297：findBin 由探针定（"find" 或
     * "toybox find"）。 */
    private static java.util.Map<String,
            java.util.List<String>> parseFindPrintf(
                    Context ctx, String findBin) {
        try {
            String out = runSuFs(
                    findBin + " /data/data -maxdepth 3"
                    + " -type f"
                    + " \\( -path \"*/databases/*\""
                    + " -o -name \"*.db*\" \\)"
                    + " -printf \"%p|%s|%T@\\n\""
                    + " 2>/dev/null");
            if (out == null || out.isEmpty()) {
                return null;
            }
            java.util.Map<String, java.util.List<String>>
                    map = new LinkedHashMap<>();
            int files = 0;
            for (String line : out.split("\n")) {
                String[] parts = line.split("\\|", -1);
                if (parts.length < 3) continue;
                String[] pr = splitDbPath(
                        parts[0].trim());
                if (pr == null) continue;
                java.util.List<String> l =
                        map.get(pr[0]);
                if (l == null) {
                    l = new ArrayList<String>();
                    map.put(pr[0], l);
                }
                if (l.size() >= MAX_DBS_PER_APP) continue;
                if (!l.contains(pr[1])) {
                    l.add(pr[1]);
                    files++;
                    String mt = parts[2].trim();
                    int dot = mt.indexOf('.');
                    if (dot > 0) mt = mt.substring(0, dot);
                    sDbFp.put("/data/data/" + pr[0]
                            + "/" + pr[1],
                            mt + "_" + parts[1].trim());
                }
            }
            if (files == 0) return null;
            String via = "none".equals(sNsMode)
                    ? "direct" : sNsMode;
            FileLog.i("RootAppDb dbmap via=findprintf-"
                    + via + " files=" + files
                    + " pkgs=" + map.size());
            return map;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1296：find 返回空时打明原因（find 在不在、
     * find 本身能不能列目录、不过滤能列几个），
     * 不再静默 empty。 */
    private static void diagnoseFindEmpty() {
        try {
            String which = runSuFs(
                    "command -v find 2>/dev/null");
            String c1 = runSuFs(
                    "find /data/data -maxdepth 1 -type d"
                    + " 2>/dev/null | wc -l");
            String c2 = runSuFs(
                    "find /data/data -maxdepth 3 -type f"
                    + " 2>/dev/null | wc -l");
            FileLog.i("RootAppDb finddiag which="
                    + (which == null ? ""
                            : which.trim())
                    + " maxdepth1="
                    + (c1 == null ? "" : c1.trim())
                    + " allfiles="
                    + (c2 == null ? "" : c2.trim()));
        } catch (Throwable ignored) {
        }
    }

    /** 一个 App 的库文件（databases/ 全列；
     * files/ 只列 *.db 类；跳过 -journal/-wal/-shm）。
     * v1297：列库顺手拿指纹——先试 ls -l（大小＋日
     * 期当指纹，格式 mtime_size；日期拿不到写 0_大
     * 小），解析不出回落 plain ls（指纹走老路）。
     * ls -l 是列库本来就跑的命令族，不新增 su 调用；
     * 指纹进 sDbFp，dbFingerprint 优先取它。
     * v1298：改递归 ls -lR（子目录里的库也要，
     * 深度 ≤3；见 parseLsLongR），解析不出回落
     * 原来的非递归 ls -l 再 plain ls。 */
    private static List<String> listDbs(String pkg) {
        List<String> out = new ArrayList<>();
        listDbsDir(pkg, "databases", true, out);
        listDbsDir(pkg, "files", false, out);
        return out;
    }

    /** v1298：先试递归 ls -lR（子目录里的库也
     * 要；-l 顺手拿指纹）。-lR 在 nsenter 下靠
     * sNsPrefix 里的 "--" 才不被 nsenter 的
     * getopt 吃掉（v1297 前 ls -l / stat / find
     * 的 -x 选项全被 nsenter 吞了，探针与指纹
     * 因此全空）。解析不出回落非递归 ls -l 再
     * plain ls；回落找到了文件才记 lsR fail
     * （目录本身不存在时不记，避免刷屏）。 */
    private static void listDbsDir(String pkg,
            String sub, boolean allFiles,
            List<String> out) {
        String dir = "/data/data/" + pkg + "/" + sub;
        int before = out.size();
        String lr = runSuFs("ls -lR " + dir
                + " 2>/dev/null");
        boolean lrEmpty = lr == null || lr.isEmpty();
        if (!lrEmpty && parseLsLongR(pkg, sub, lr,
                allFiles, out)) {
            sDblsViaLsR = true;
            return;
        }
        if (!lrEmpty) {
            // 有输出但一行都没解析出——记原始格式。
            String[] lines = lr.split("\n");
            StringBuilder raw = new StringBuilder();
            int n = 0;
            for (String l : lines) {
                l = l.trim();
                if (l.isEmpty()) continue;
                if (raw.length() > 0) raw.append(";");
                raw.append(l);
                if (++n >= 2) break;
            }
            FileLog.i("RootAppDb lsparse pkg=" + pkg
                    + " sub=" + sub + " raw=" + raw);
        }
        String ls = runSuFs("ls -l " + dir
                + " 2>/dev/null");
        boolean backOk = ls != null && !ls.isEmpty()
                && parseLsLong(pkg, sub, ls, allFiles,
                        out);
        if (!backOk) {
            String plain = runSuFs("ls " + dir
                    + " 2>/dev/null");
            if (plain != null) {
                for (String f : plain.split("\n")) {
                    f = f.trim();
                    if (f.isEmpty()) continue;
                    if (f.endsWith("-journal")
                            || f.endsWith("-wal")
                            || f.endsWith("-shm")) {
                        continue;
                    }
                    if (!allFiles) {
                        String low = f.toLowerCase(
                                java.util.Locale.US);
                        if (!low.endsWith(".db")
                                && !low.endsWith(".sqlite")
                                && !low.endsWith(".sqlite3")) {
                            continue;
                        }
                    }
                    if (out.size() >= MAX_DBS_PER_APP) {
                        break;
                    }
                    String rel = sub + "/" + f;
                    if (!out.contains(rel)) out.add(rel);
                }
            }
        }
        if (out.size() > before) {
            // 回落找到了文件，说明 ls -R 那路没干活。
            FileLog.i("RootAppDb lsR fail pkg=" + pkg
                    + " sub=" + sub + " why="
                    + (lrEmpty ? "empty" : "parse"));
        }
    }

    /** v1298：ls -lR 递归输出解析。目录头是
     * "路径:" 行（toybox 与 coreutils 都是这
     * 格式）；头之下的条目属该目录。深度从列的
     * 根目录算：根内文件深度 1，下一级子目录内
     * 文件深度 2，以此类推，只取深度 ≤3 的文
     * 件（与原来 find maxdepth 3 同级数）。
     * 目录行（d 开头）不收；指纹与 parseLsLong
     * 同格式进 sDbFp。有一行解析出返回 true；
     * 一行都解析不出返回 false。 */
    private static boolean parseLsLongR(String pkg,
            String sub, String lr, boolean allFiles,
            List<String> out) {
        String base = "/data/data/" + pkg + "/" + sub;
        String curDir = base;
        boolean any = false;
        for (String line : lr.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("total")) {
                continue;
            }
            if (t.endsWith(":") && t.startsWith("/")) {
                String h = t.substring(0,
                        t.length() - 1);
                curDir = h.startsWith(base) ? h : base;
                continue;
            }
            String[] f = t.split("\\s+");
            if (f.length < 5) continue;
            if (f[0].startsWith("d")) continue;
            String name = f[f.length - 1];
            if (name.endsWith("-journal")
                    || name.endsWith("-wal")
                    || name.endsWith("-shm")) {
                continue;
            }
            if (!allFiles) {
                String low = name.toLowerCase(
                        java.util.Locale.US);
                if (!low.endsWith(".db")
                        && !low.endsWith(".sqlite")
                        && !low.endsWith(".sqlite3")) {
                    continue;
                }
            }
            int depth = 1;
            if (curDir.length() > base.length()
                    && curDir.startsWith(base + "/")) {
                String rest = curDir.substring(
                        base.length() + 1);
                int segs = 1;
                for (int i = 0; i < rest.length(); i++) {
                    if (rest.charAt(i) == '/') segs++;
                }
                depth = segs + 1;
            }
            if (depth > 3) continue;
            if (out.size() >= MAX_DBS_PER_APP) break;
            String rel = sub + "/";
            if (curDir.length() > base.length()
                    && curDir.startsWith(base + "/")) {
                rel += curDir.substring(
                        base.length() + 1) + "/";
            }
            rel += name;
            if (out.contains(rel)) continue;
            out.add(rel);
            any = true;
            String fp;
            if (f.length >= 7) {
                StringBuilder mt = new StringBuilder();
                for (int i = 5; i <= f.length - 2; i++) {
                    if (mt.length() > 0) mt.append("_");
                    mt.append(f[i]);
                }
                fp = mt.toString() + "_" + f[4];
            } else {
                fp = "0_" + f[4];
            }
            sDbFp.put("/data/data/" + pkg + "/" + rel,
                    fp);
        }
        return any;
    }

    /** ls -l 目录输出逐行解析：名＋大小＋日期。
     * 大小恒为第 5 字段（f[4]）；日期是大小与文
     * 件名之间的段，拼起来当 mtime。有一行解析
     * 出就返回 true（整目录按 ls -l 走）；一行
     * 都解析不出返回 false（调用方回落 plain ls）。 */
    private static boolean parseLsLong(String pkg,
            String sub, String ls, boolean allFiles,
            List<String> out) {
        boolean any = false;
        for (String line : ls.split("\n")) {
            line = line.trim();
            if (line.isEmpty()
                    || line.startsWith("total")) {
                continue;
            }
            String[] f = line.split("\\s+");
            if (f.length < 5) continue;
            String name = f[f.length - 1];
            if (name.endsWith("-journal")
                    || name.endsWith("-wal")
                    || name.endsWith("-shm")) {
                continue;
            }
            if (!allFiles) {
                String low = name.toLowerCase(
                        java.util.Locale.US);
                if (!low.endsWith(".db")
                        && !low.endsWith(".sqlite")
                        && !low.endsWith(".sqlite3")) {
                    continue;
                }
            }
            if (out.size() >= MAX_DBS_PER_APP) break;
            String rel = sub + "/" + name;
            if (out.contains(rel)) continue;
            out.add(rel);
            any = true;
            String fp;
            if (f.length >= 7) {
                StringBuilder mt = new StringBuilder();
                for (int i = 5; i <= f.length - 2; i++) {
                    if (mt.length() > 0) mt.append("_");
                    mt.append(f[i]);
                }
                fp = mt.toString() + "_" + f[4];
            } else {
                fp = "0_" + f[4];
            }
            sDbFp.put("/data/data/" + pkg + "/" + rel,
                    fp);
        }
        return any;
    }

    /** 库指纹（mtime_size；stat 失败返回 null，
     * 调用方按变过处理）。
     * v1296：先看 find -printf 那轮的结果（sDbFp），
     * 再试 stat，再试 ls -l 解析（大小+日期）；都
     * 不行才返回 null。
     * v1297：sDbFp 也由 listDbs 的 ls -l 顺手填
     * （同格式），所以多数库到这里已有指纹，不
     * 再单独跑 stat/ls -l。 */
    private static String dbFingerprint(String dbPath) {
        String fp = sDbFp.get(dbPath);
        if (fp != null) return fp;
        String out = runSuFs("stat -c '%Y %s' \""
                + dbPath + "\" 2>/dev/null");
        if (out != null && !out.isEmpty()) {
            return out.trim().replace(" ", "_");
        }
        String ls = runSuFs("ls -l \"" + dbPath
                + "\" 2>/dev/null");
        if (ls != null && !ls.isEmpty()) {
            String[] f = ls.trim().split("\\s+");
            if (f.length >= 8) {
                return "ls_" + f[4] + "_" + f[5]
                        + "_" + f[6] + "_" + f[7];
            }
        }
        return null;
    }

    // ---------- 取样与认类 ----------

    private static final class ScanDb {
        boolean encrypted;
        int unknownTables;
        int excludedTables;
        int fed;
        int orders;
        String kind = "";
    }

    /** 一个库：列出表名列名 → 认类 → 只抽习惯
     * 字段；订单类再抓（店、菜、时间）进订单账。
     * v1296：读库走 DbReader（Android API 为主，
     * sqlite3 二进制为备选）；拷失败/打不开且非
     * 加密原因不算加密，只算读失败。 */
    private static ScanDb scanDb(Context ctx, String pkg,
            String label, String dbRel, String dbPath) {
        ScanDb r = new ScanDb();
        DbReader rd = null;
        try {
            rd = DbReader.open(ctx, pkg, dbRel, dbPath);
            if (rd == null) {
                sDbReadFail++;
                return r;
            }
            if (rd.encrypted) {
                // 真加密/损坏库，直接跳过，不破解。
                r.encrypted = true;
                FileLog.i("RootAppDb skip encrypted pkg="
                        + pkg + " db=" + dbRel);
                return r;
            }
            List<String> names = rd.listTables();
            // v1297 表名普查（诊断）：先把系统表滤掉，
            // 剩下的就是本库的真实表。只记表名/列名元
            // 数据，不读、不记任何行内容。
            List<String> realTables = new ArrayList<>();
            for (String t : names) {
                if (t == null) continue;
                t = t.trim();
                if (t.isEmpty()
                        || t.startsWith("sqlite_")
                        || t.startsWith("android_")) {
                    continue;
                }
                realTables.add(t);
            }
            boolean isMeituan =
                    PKG_MEITUAN.equals(pkg);
            if (isMeituan) {
                // 美团全列，不截断；每张表再打一行列名
                // （含被排除的表——订单表名一旦沾上排除
                // 词会被静默排除，普查必须绕开排除）。
                FileLog.i("RootAppDb tables pkg=" + pkg
                        + " db=" + dbRel + " tables="
                        + joinComma(realTables));
                for (String t : realTables) {
                    List<String> c = rd.tableCols(t);
                    FileLog.i("RootAppDb cols pkg=" + pkg
                            + " db=" + dbRel + " table="
                            + t + " cols=" + joinComma(c));
                }
            }
            if (isMeituan
                    && "databases/RKStorage".equals(dbRel)
                    && realTables.contains(
                            "catalystLocalStorage")) {
                // v1298 RKStorage 键名普查：只读键名，
                // 不读值。键名是元数据，与表名普查同
                // 一口径；订单数据若以 JSON 存在某键
                // 下，键名会露出来，下一版再按键读值。
                String total = rd.query("SELECT COUNT(*)"
                        + " FROM catalystLocalStorage");
                String keys = rd.query("SELECT key FROM"
                        + " catalystLocalStorage"
                        + " LIMIT 200");
                List<String> kl = new ArrayList<>();
                if (keys != null) {
                    for (String k : keys.split("\n")) {
                        k = k.trim().replace(",", "_");
                        if (!k.isEmpty()) kl.add(k);
                    }
                }
                FileLog.i("RootAppDb kvkeys pkg=" + pkg
                        + " db=" + dbRel
                        + " keys=" + joinComma(kl)
                        + " keysTotal="
                        + (total == null ? ""
                                : total.trim()));
            }
            if (isMeituan
                    && "databases/aidata_persona"
                            .equals(dbRel)
                    && realTables.contains("persona")) {
                // v1298：只看美团自己算的喜好特征是
                // 哪些 label，不读 feature_value。
                String labs = rd.query("SELECT DISTINCT"
                        + " label_id FROM persona");
                List<String> ll = new ArrayList<>();
                if (labs != null) {
                    for (String l : labs.split("\n")) {
                        l = l.trim();
                        if (!l.isEmpty()) ll.add(l);
                    }
                }
                FileLog.i("RootAppDb personalabels pkg="
                        + pkg + " labels=" + joinComma(ll));
            }
            int checked = 0;
            int recognized = 0;
            for (String t : realTables) {
                if (checked >= MAX_TABLES_PER_DB) break;
                checked++;
                String low = t.toLowerCase(
                        java.util.Locale.US);
                if (isExcludedTable(low)) {
                    r.excludedTables++;
                    continue;
                }
                List<String> cols = rd.tableCols(t);
                String kind = classifyTable(low, cols);
                if (kind == null) {
                    r.unknownTables++;
                    continue;
                }
                recognized++;
                if (r.kind.isEmpty()) r.kind = kind;
                int fed = extractFromTable(ctx, pkg,
                        label, dbPath, t, cols, kind, r,
                        rd);
                r.fed += fed;
            }
            if (!isMeituan && recognized == 0
                    && !realTables.isEmpty()) {
                // 别的包：一张都没认出的库才打表名行
                // （最多 30 个），下份日志能看到全手机
                // 被漏掉的表名，方便以后补认类规则。
                // 已认出表的库不打，避免日志爆炸。
                int n = Math.min(30, realTables.size());
                FileLog.i("RootAppDb tables pkg=" + pkg
                        + " db=" + dbRel + " tables="
                        + joinComma(
                                realTables.subList(0, n)));
            }
        } catch (Throwable t) {
            FileLog.i("RootAppDb scanDb fail pkg=" + pkg
                    + " " + t);
        } finally {
            if (rd != null) rd.close();
        }
        return r;
    }

    private static boolean isExcludedTable(String low) {
        for (String k : EXCLUDE_TABLE) {
            if (low.contains(k)) return true;
        }
        return false;
    }

    /** v1296：读库器。Android 自带 SQLite API 为主
     * （先把库文件拷到自己 cache 里再用 openDatabase
     * 打开，框架自带、永远有）；设备 sqlite3 二进
     * 制为备选（探针确认在才走）。拷失败/打不开且
     * 非加密原因不算加密，只算读失败。 */
    static final class DbReader {
        boolean encrypted;
        private final String mode;
        private final String pkg;
        private final String dbRel;
        private final String dbPath;
        private SQLiteDatabase db;
        private File tmp;
        private File tmpWal;
        private File tmpShm;

        private DbReader(String mode, String pkg,
                String dbRel, String dbPath) {
            this.mode = mode;
            this.pkg = pkg;
            this.dbRel = dbRel;
            this.dbPath = dbPath;
        }

        /** 打开一个库：API 路优先，sqlite3 路备选；
         * 都打不开返回 null（调用方记读失败）；
         * 真加密/损坏返回 encrypted=true 的 reader。 */
        static DbReader open(Context ctx, String pkg,
                String dbRel, String dbPath) {
            DbReader r = tryApi(ctx, pkg, dbRel, dbPath);
            if (r != null) return r;
            if (sSqlite3Ok) {
                String t = runSuFs("sqlite3 \""
                        + dbPath + "\" \".tables\""
                        + " 2>/dev/null");
                if (t != null && !t.isEmpty()) {
                    FileLog.i("RootAppDb dbread"
                            + " via=sqlite3 pkg=" + pkg
                            + " db=" + dbRel);
                    sDbReadSqlite3++;
                    return new DbReader("sqlite3", pkg,
                            dbRel, dbPath);
                }
            }
            return null;
        }

        private static DbReader tryApi(Context ctx,
                String pkg, String dbRel, String dbPath) {
            File tmp = null;
            File tmpWal = null;
            File tmpShm = null;
            SQLiteDatabase d = null;
            try {
                File dir = new File(ctx.getCacheDir(),
                        "appdb");
                if (!dir.exists()) dir.mkdirs();
                String safe = (pkg + "_" + dbRel)
                        .replace("/", "_")
                        .replace(" ", "_");
                tmp = new File(dir, safe);
                tmpWal = new File(dir, safe + "-wal");
                tmpShm = new File(dir, safe + "-shm");
                String cp = "cp \"" + dbPath + "\" \""
                        + tmp.getAbsolutePath() + "\""
                        + " 2>/dev/null; cp \"" + dbPath
                        + "-wal\" \""
                        + tmpWal.getAbsolutePath() + "\""
                        + " 2>/dev/null; cp \"" + dbPath
                        + "-shm\" \""
                        + tmpShm.getAbsolutePath() + "\""
                        + " 2>/dev/null; chmod 644 \""
                        + tmp.getAbsolutePath() + "\""
                        + " 2>/dev/null";
                runSuFs(cp);
                if (tmp.length() <= 0) {
                    FileLog.i("RootAppDb dbread fail"
                            + " pkg=" + pkg + " db="
                            + dbRel + " why=copy");
                    deleteQuietly(tmp);
                    deleteQuietly(tmpWal);
                    deleteQuietly(tmpShm);
                    return null;
                }
                if (tmp.length() > 32L * 1024 * 1024) {
                    FileLog.i("RootAppDb dbread fail"
                            + " pkg=" + pkg + " db="
                            + dbRel + " why=big");
                    deleteQuietly(tmp);
                    deleteQuietly(tmpWal);
                    deleteQuietly(tmpShm);
                    return null;
                }
                d = SQLiteDatabase.openDatabase(
                        tmp.getAbsolutePath(), null,
                        SQLiteDatabase.OPEN_READONLY);
                DbReader r = new DbReader("api", pkg,
                        dbRel, dbPath);
                r.db = d;
                r.tmp = tmp;
                r.tmpWal = tmpWal.exists() ? tmpWal : null;
                r.tmpShm = tmpShm.exists() ? tmpShm : null;
                FileLog.i("RootAppDb dbread via=api"
                        + " pkg=" + pkg + " db=" + dbRel);
                sDbReadApi++;
                return r;
            } catch (Throwable t) {
                if (d != null) {
                    try {
                        d.close();
                    } catch (Throwable ignored) {
                    }
                }
                deleteQuietly(tmp);
                deleteQuietly(tmpWal);
                deleteQuietly(tmpShm);
                String m = t.getMessage() == null ? ""
                        : t.getMessage().toLowerCase(
                                java.util.Locale.US);
                if (m.contains("encrypt")
                        || m.contains("not a database")
                        || m.contains("malformed")
                        || t instanceof android.database
                                .sqlite
                                .SQLiteDatabaseCorruptException) {
                    DbReader r = new DbReader("api",
                            pkg, dbRel, dbPath);
                    r.encrypted = true;
                    return r;
                }
                FileLog.i("RootAppDb dbread fail pkg="
                        + pkg + " db=" + dbRel
                        + " why=open");
                return null;
            }
        }

        /** 表名（不过滤 sqlite_/android_ 前缀，
         * 调用方按老口径滤）。 */
        List<String> listTables() {
            List<String> out = new ArrayList<>();
            if ("sqlite3".equals(mode)) {
                String t = runSuFs("sqlite3 \""
                        + dbPath + "\" \".tables\""
                        + " 2>/dev/null");
                if (t == null) return out;
                for (String n : t.split("\\s+")) {
                    if (n != null
                            && !n.trim().isEmpty()) {
                        out.add(n.trim());
                    }
                }
                return out;
            }
            Cursor c = null;
            try {
                c = db.rawQuery("SELECT name FROM"
                        + " sqlite_master WHERE"
                        + " type='table'", null);
                while (c.moveToNext()) {
                    String n = c.getString(0);
                    if (n != null && !n.isEmpty()) {
                        out.add(n);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            return out;
        }

        /** 表的列名（PRAGMA table_info，只读结构）。 */
        List<String> tableCols(String table) {
            List<String> out = new ArrayList<>();
            if ("sqlite3".equals(mode)) {
                String dump = runSuFs("sqlite3 \""
                        + dbPath + "\" \"PRAGMA"
                        + " table_info(" + table + ");\""
                        + " 2>/dev/null");
                if (dump == null) return out;
                for (String line : dump.split("\n")) {
                    String[] p = line.split("\\|", -1);
                    if (p.length >= 2
                            && !p[1].trim().isEmpty()) {
                        out.add(p[1].trim());
                    }
                }
                return out;
            }
            Cursor c = null;
            try {
                String safe = table.replace("\"",
                        "\"\"");
                c = db.rawQuery("PRAGMA table_info(\""
                        + safe + "\")", null);
                while (c.moveToNext()) {
                    String n = c.getString(1);
                    if (n != null && !n.isEmpty()) {
                        out.add(n);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            return out;
        }

        /** 一条只读查询（调用方给 select；返回
         * 原始文本，列间 |、行间换行）。 */
        String query(String sql) {
            if ("sqlite3".equals(mode)) {
                String out = runSuFs("sqlite3 \""
                        + dbPath + "\" \""
                        + sql.replace("\"", "'")
                        + "\" 2>/dev/null");
                return out == null ? "" : out;
            }
            Cursor c = null;
            try {
                c = db.rawQuery(sql, null);
                StringBuilder sb = new StringBuilder();
                int n = c.getColumnCount();
                boolean firstRow = true;
                while (c.moveToNext()) {
                    if (!firstRow) sb.append("\n");
                    firstRow = false;
                    for (int i = 0; i < n; i++) {
                        if (i > 0) sb.append("|");
                        String v = c.getString(i);
                        if (v != null) sb.append(v);
                    }
                }
                return sb.toString();
            } catch (Throwable t) {
                return "";
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        void close() {
            if (db != null) {
                try {
                    db.close();
                } catch (Throwable ignored) {
                }
                db = null;
            }
            deleteQuietly(tmp);
            deleteQuietly(tmpWal);
            deleteQuietly(tmpShm);
            tmp = null;
            tmpWal = null;
            tmpShm = null;
        }
    }

    /** v1296：给 RootLearn.readAppDb 用的一次性读库。 */
    static DbReader openDbReader(Context ctx, String pkg,
            String dbRel) {
        String dbPath = "/data/data/" + pkg + "/"
                + dbRel;
        return DbReader.open(ctx, pkg, dbRel, dbPath);
    }

    /** 认类：表名优先，列名佐证；认不出返回 null
     * （跳过并记诊断，不硬猜）。 */
    private static String classifyTable(String low,
            List<String> cols) {
        String colJoined = "";
        for (String c : cols) {
            colJoined += " " + c.toLowerCase(
                    java.util.Locale.US);
        }
        boolean hasGoods = colJoined.contains("good")
                || colJoined.contains("food")
                || colJoined.contains("dish")
                || colJoined.contains("product")
                || colJoined.contains("item");
        boolean hasPrice = colJoined.contains("price")
                || colJoined.contains("amount")
                || colJoined.contains("money");
        boolean hasTime = colJoined.contains("time")
                || colJoined.contains("date");
        boolean hasTitle = colJoined.contains("title")
                || colJoined.contains("name");
        boolean hasUrl = colJoined.contains("url");
        boolean hasKeyword = colJoined.contains("keyword")
                || colJoined.contains("query");
        if (low.contains("order") || low.contains("订单")
                || low.contains("purchase")
                || low.contains("trade") || low.contains("交易")
                || (hasGoods && hasPrice && hasTime)) {
            return KIND_ORDER;
        }
        if (low.contains("play") || low.contains("播放")
                || (low.contains("history") && hasTitle)) {
            return KIND_PLAY;
        }
        if (low.contains("search") || low.contains("搜索")
                || hasKeyword) {
            return KIND_SEARCH;
        }
        if (low.contains("favorite") || low.contains("fav")
                || low.contains("collect")
                || low.contains("收藏")
                || low.contains("bookmark")) {
            return KIND_FAV;
        }
        if (low.contains("cart") || low.contains("购物车")) {
            return KIND_CART;
        }
        if (low.contains("history") || low.contains("浏览")
                || hasUrl) {
            return KIND_BROWSE;
        }
        return null;
    }

    /** 从一张认出的表里抽习惯字段（名称＋时间＋
     * 次数）；订单类再抓（店、菜、时间）进订单账。 */
    private static int extractFromTable(Context ctx,
            String pkg, String label, String dbPath,
            String table, List<String> cols, String kind,
            ScanDb r, DbReader rd) {
        try {
            List<String> textCols = new ArrayList<>();
            for (String want : TEXT_COLS) {
                for (String c : cols) {
                    String cl = c.toLowerCase(
                            java.util.Locale.US);
                    if (cl.contains(want)
                            && !textCols.contains(c)) {
                        textCols.add(c);
                    }
                }
                if (textCols.size() >= 3) break;
            }
            if (textCols.isEmpty()) return 0;
            String timeCol = null;
            for (String want : TIME_COLS) {
                for (String c : cols) {
                    if (c.equalsIgnoreCase(want)) {
                        timeCol = c;
                        break;
                    }
                }
                if (timeCol != null) break;
            }
            StringBuilder sql = new StringBuilder(
                    "select ");
            for (int i = 0; i < textCols.size(); i++) {
                if (i > 0) sql.append(",");
                sql.append("\"").append(textCols.get(i))
                        .append("\"");
            }
            if (timeCol != null) {
                sql.append(",\"").append(timeCol)
                        .append("\"");
            }
            sql.append(" from \"").append(table)
                    .append("\"");
            if (timeCol != null) {
                sql.append(" order by \"").append(timeCol)
                        .append("\" desc");
            }
            sql.append(" limit 20;");
            String dump = rd.query(sql.toString());
            if (dump == null || dump.isEmpty()) return 0;
            Map<String, Integer> words =
                    new LinkedHashMap<>();
            for (String line : dump.split("\n")) {
                if (line == null) continue;
                String[] parts = line.split("\\|", -1);
                for (int i = 0; i < textCols.size()
                        && i < parts.length; i++) {
                    String v = parts[i] == null ? ""
                            : parts[i].trim();
                    if (v.isEmpty()) continue;
                    for (String w
                            : SelfSupplement.habitWords(v)) {
                        if (w.length() < 2) continue;
                        if (w.contains("://")
                                || w.contains(".com")
                                || w.contains("http")) {
                            continue;
                        }
                        Integer n = words.get(w);
                        words.put(w, n == null ? 1 : n + 1);
                    }
                }
            }
            int fed = 0;
            List<Map.Entry<String, Integer>> list =
                    new ArrayList<>(words.entrySet());
            list.sort(new java.util.Comparator<
                    Map.Entry<String, Integer>>() {
                @Override
                public int compare(
                        Map.Entry<String, Integer> a,
                        Map.Entry<String, Integer> b) {
                    return b.getValue() - a.getValue();
                }
            });
            for (Map.Entry<String, Integer> e : list) {
                if (e.getValue() < 3) continue;
                SelfSupplement.learnFromBehavior(ctx,
                        label, e.getKey());
                fed++;
                if (fed >= 10) break;
            }
            if (fed > 0) {
                FileLog.i("RootAppDb fed pkg=" + pkg
                        + " kind=" + kind + " table="
                        + table + " words=" + fed);
            }
            if (KIND_ORDER.equals(kind)) {
                r.orders += captureOrders(ctx, pkg,
                        dbPath, table, cols, timeCol, rd);
            }
            return fed;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 订单类：抓（店、菜、时间）三元组进订单账
     * （补货提醒写菜名的料；只存三元组，不存全行）。 */
    private static int captureOrders(Context ctx,
            String pkg, String dbPath, String table,
            List<String> cols, String timeCol,
            DbReader rd) {
        try {
            String shopCol = null;
            String goodsCol = null;
            for (String c : cols) {
                String cl = c.toLowerCase(
                        java.util.Locale.US);
                if (shopCol == null) {
                    for (String w : SHOP_COLS) {
                        if (cl.contains(w)) {
                            shopCol = c;
                            break;
                        }
                    }
                }
                if (goodsCol == null) {
                    for (String w : new String[]{
                            "food", "dish", "goods",
                            "product", "item", "name",
                            "title"}) {
                        if (cl.contains(w)) {
                            goodsCol = c;
                            break;
                        }
                    }
                }
            }
            if (goodsCol == null) return 0;
            StringBuilder sql = new StringBuilder(
                    "select ");
            if (shopCol != null) {
                sql.append("\"").append(shopCol)
                        .append("\",");
            }
            sql.append("\"").append(goodsCol)
                    .append("\"");
            if (timeCol != null) {
                sql.append(",\"").append(timeCol)
                        .append("\"");
            }
            sql.append(" from \"").append(table)
                    .append("\"");
            if (timeCol != null) {
                sql.append(" order by \"").append(timeCol)
                        .append("\" desc");
            }
            sql.append(" limit 50;");
            String dump = rd.query(sql.toString());
            if (dump == null || dump.isEmpty()) return 0;
            SharedPreferences p = prefs(ctx);
            JSONArray orders = new JSONArray(
                    p.getString(KEY_ORDERS, "[]"));
            int added = 0;
            String label = labelFor(ctx, pkg);
            for (String line : dump.split("\n")) {
                if (line == null) continue;
                String[] parts = line.split("\\|", -1);
                int idx = 0;
                String shop = label;
                if (shopCol != null) {
                    if (parts.length < 1) continue;
                    String s = parts[0].trim();
                    if (!s.isEmpty()) shop = s;
                    idx = 1;
                }
                if (parts.length <= idx) continue;
                String dish = parts[idx].trim();
                if (dish.isEmpty() || dish.length() < 2
                        || dish.length() > 12) {
                    continue;
                }
                if (SelfSupplement.isPrivate(null, dish)) {
                    continue;
                }
                long ts = System.currentTimeMillis();
                if (timeCol != null
                        && parts.length > idx + 1) {
                    try {
                        long v = Long.parseLong(
                                parts[idx + 1].trim());
                        if (v > 1000000000L
                                && v < 4102444800L) {
                            ts = v * 1000L;
                        } else if (v > 1000000000000L
                                && v < 4102444800000L) {
                            ts = v;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                boolean dup = false;
                for (int i = 0; i < orders.length(); i++) {
                    JSONObject o = orders.optJSONObject(i);
                    if (o == null) continue;
                    if (pkg.equals(o.optString("pkg", ""))
                            && shop.equals(o.optString(
                                    "shop", ""))
                            && dish.equals(o.optString(
                                    "dish", ""))) {
                        dup = true;
                        break;
                    }
                }
                if (dup) continue;
                JSONObject o = new JSONObject();
                o.put("pkg", pkg);
                o.put("shop", shop);
                o.put("dish", dish);
                o.put("ts", ts);
                orders.put(o);
                added++;
            }
            while (orders.length() > MAX_ORDERS) {
                orders.remove(0);
            }
            if (added > 0) {
                p.edit().putString(KEY_ORDERS,
                        orders.toString()).apply();
                FileLog.i("RootAppDb orders pkg=" + pkg
                        + " table=" + table
                        + " added=" + added);
            }
            return added;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 补货提醒用：某家店最近一次买的菜（订单账
     * 里按店名匹配，取时间最新的一条）。 */
    public static String latestDishForShop(Context ctx,
            String shopKey, String where) {
        if (ctx == null) return null;
        try {
            JSONArray orders = new JSONArray(prefs(ctx)
                    .getString(KEY_ORDERS, "[]"));
            String best = null;
            long bestTs = 0;
            for (int i = 0; i < orders.length(); i++) {
                JSONObject o = orders.optJSONObject(i);
                if (o == null) continue;
                String shop = o.optString("shop", "");
                if (shop.isEmpty()) continue;
                boolean match = (shopKey != null
                        && shopKey.contains(shop))
                        || (where != null
                                && where.contains(shop));
                if (!match) continue;
                long ts = o.optLong("ts", 0);
                if (ts >= bestTs) {
                    bestTs = ts;
                    best = o.optString("dish", "");
                }
            }
            return (best == null || best.isEmpty())
                    ? null : best;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1329: 订单账里全部菜名（去重，供菜名兜底
     * 与地图挑店用——店名里藏着菜名时认出来）。 */
    public static java.util.List<String> allDishWords(
            Context ctx) {
        java.util.List<String> out =
                new java.util.ArrayList<>();
        if (ctx == null) return out;
        try {
            JSONArray orders = new JSONArray(prefs(ctx)
                    .getString(KEY_ORDERS, "[]"));
            for (int i = 0; i < orders.length(); i++) {
                JSONObject o = orders.optJSONObject(i);
                if (o == null) continue;
                String d = o.optString("dish", "").trim();
                if (!d.isEmpty() && !out.contains(d)) {
                    out.add(d);
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    // ---------- 深链自动检测 ----------

    /** 已测通的深链模板（{q} 占位关键词）。 */
    public static String detectedSearchUri(Context ctx,
            String pkg, String keyword) {
        if (ctx == null || pkg == null
                || keyword == null) {
            return null;
        }
        try {
            JSONObject links = new JSONObject(prefs(ctx)
                    .getString(KEY_LINKS, "{}"));
            JSONObject o = links.optJSONObject(pkg);
            if (o == null) return null;
            String tpl = o.optString("uri", "");
            if (tpl.isEmpty()
                    || !tpl.contains("{q}")) {
                return null;
            }
            String q = java.net.URLEncoder.encode(
                    keyword.trim(), "UTF-8");
            return tpl.replace("{q}", q);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean hasDeepLink(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return false;
        try {
            JSONObject links = new JSONObject(prefs(ctx)
                    .getString(KEY_LINKS, "{}"));
            return links.has(pkg);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1337: 存深链模板（带 Manifest 声明与来源）。
     * from: manifest（打开时探到）/ link（记忆本真链接）。
     * v1337 改并入旧条目再写（原来整条 new 掉）：声明列
     * 表 declared / 直放模板 playUri 等字段与搜索模板
     * 同住一册，探针重存搜索模板时不许把它们清掉。 */
    private static void saveDeepLinkEx(Context ctx,
            String pkg, String scheme, String uriTpl,
            String host, String path, String from, long vc) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject links = new JSONObject(
                    p.getString(KEY_LINKS, "{}"));
            JSONObject o = links.optJSONObject(pkg);
            if (o == null) o = new JSONObject();
            o.put("scheme", scheme);
            o.put("uri", uriTpl);
            o.put("ts", System.currentTimeMillis());
            if (host != null) o.put("host", host);
            if (path != null) o.put("path", path);
            if (from != null) o.put("from", from);
            if (vc >= 0) o.put("vc", vc);
            links.put(pkg, o);
            p.edit().putString(KEY_LINKS,
                    links.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1337: 往某包的深链条目里并入几个字段（旧字
     * 段保留；条目不存在就新建）。搜索模板、声明列
     * 表、直放模板三类字段同住一册，互不覆盖。 */
    private static void mergeDeepLinkEntry(Context ctx,
            String pkg, JSONObject patch) {
        if (ctx == null || pkg == null || patch == null) {
            return;
        }
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject links = new JSONObject(
                    p.getString(KEY_LINKS, "{}"));
            JSONObject o = links.optJSONObject(pkg);
            if (o == null) o = new JSONObject();
            java.util.Iterator<String> it = patch.keys();
            while (it.hasNext()) {
                String k = it.next();
                o.put(k, patch.opt(k));
            }
            links.put(pkg, o);
            p.edit().putString(KEY_LINKS,
                    links.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1337: 存某包的 Manifest 声明列表（供直放模
     * 板挑选/AI 分类用；declaredVc 记下当时的版本，
     * 版本变了声明可能变，读侧凭它判旧）。 */
    public static void saveDeclaredLinks(Context ctx,
            String pkg,
            java.util.List<MediaPlay.Declared> list,
            long vc) {
        if (ctx == null || pkg == null || list == null) {
            return;
        }
        try {
            JSONObject patch = new JSONObject();
            patch.put("declared",
                    MediaPlay.declaredToJson(list));
            if (vc >= 0) patch.put("declaredVc", vc);
            mergeDeepLinkEntry(ctx, pkg, patch);
        } catch (Throwable ignored) {
        }
    }

    /** v1337: 取某包的 Manifest 声明列表。存过的且
     * 版本对得上就直接用；没有、版本变了、或读不到
     * 存的，就现读一次 Manifest（与探针同一条读法）
     * 并存下来；现读也失败时回落到存过的旧列表（有
     * 总比没有强），都没有回空列表。 */
    public static java.util.List<MediaPlay.Declared>
            declaredLinks(Context ctx, String pkg) {
        java.util.List<MediaPlay.Declared> out =
                new java.util.ArrayList<>();
        if (ctx == null || pkg == null) return out;
        long vc = versionCodeOf(ctx, pkg);
        try {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e != null) {
                String stored = e.optString("declared", "");
                long storedVc = e.optLong("declaredVc", -1);
                if (!stored.isEmpty() && storedVc == vc) {
                    out = MediaPlay.declaredFromJson(
                            stored);
                    if (!out.isEmpty()) return out;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            byte[] manifest = readManifestBytes(ctx, pkg);
            if (manifest != null) {
                java.util.List<AxmlParser.Filter> filters =
                        AxmlParser.parseManifest(manifest);
                if (filters != null) {
                    out = MediaPlay.declaredFromFilters(
                            filters);
                    if (!out.isEmpty()) {
                        saveDeclaredLinks(ctx, pkg, out, vc);
                        return out;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e != null) {
                out = MediaPlay.declaredFromJson(
                        e.optString("declared", ""));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1337: 取某包存好的直放模板（{playUri,
     * playIdKind, playSrc}；没有、或版本变了（模板
     * 是旧版 Manifest 上认的）回 null，调用方重新
     * 认）。 */
    public static String[] playTemplate(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return null;
        try {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e == null) return null;
            String uri = e.optString("playUri", "").trim();
            if (uri.isEmpty()
                    || !uri.contains("{id}")) {
                return null;
            }
            long vc = versionCodeOf(ctx, pkg);
            long storedVc = e.optLong("playVc", -1);
            if (storedVc >= 0 && storedVc != vc) {
                return null;
            }
            return new String[]{uri,
                    e.optString("playIdKind", ""),
                    e.optString("playSrc", "")};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1337: 存某包的直放模板（AI/直接挑认出的那
     * 条，{id} 占位；playVc 记版本，版本变了作废重
     * 认；不碰搜索模板与声明列表）。 */
    public static void savePlayTemplate(Context ctx,
            String pkg, String playUri, String idKind,
            String src) {
        if (ctx == null || pkg == null || playUri == null) {
            return;
        }
        playUri = playUri.trim();
        if (playUri.isEmpty()
                || !playUri.contains("{id}")) {
            return;
        }
        try {
            JSONObject patch = new JSONObject();
            patch.put("playUri", playUri);
            patch.put("playIdKind",
                    idKind == null ? "" : idKind);
            patch.put("playSrc", src == null ? "" : src);
            patch.put("playVc", versionCodeOf(ctx, pkg));
            mergeDeepLinkEntry(ctx, pkg, patch);
            FileLog.i("RootAppDb playTpl pkg=" + pkg
                    + " src=" + src + " idKind=" + idKind
                    + " tpl=" + playUri);
        } catch (Throwable ignored) {
        }
    }

    /** v1337: AI 分类认出的搜索模板，只在该包还没
     * 有探针存过的搜索模板时补一条（探针已存的为
     * 准，永不覆盖；补之前先验解析——没人接手的
     * 不存）。from 记 ai-classify，不算手动教。 */
    public static void saveSearchTemplateIfAbsent(
            Context ctx, String pkg, String tpl) {
        if (ctx == null || pkg == null || tpl == null) {
            return;
        }
        tpl = tpl.trim();
        if (tpl.isEmpty() || !tpl.contains("{q}")) return;
        try {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e != null
                    && !e.optString("uri", "").isEmpty()) {
                return;
            }
            String probe = tpl.replace("{q}",
                    java.net.URLEncoder.encode("测试",
                            "UTF-8"));
            if (!RecoCard.uriResolves(ctx, probe)) return;
            int cut = tpl.indexOf("://");
            if (cut <= 0) return;
            String scheme = tpl.substring(0, cut);
            saveDeepLinkEx(ctx, pkg, scheme, tpl, null,
                    null, "ai-classify", versionCodeOf(ctx,
                    pkg));
            FileLog.i("RootAppDb searchTpl ai-fill pkg="
                    + pkg + " tpl=" + tpl);
        } catch (Throwable ignored) {
        }
    }

    private static void saveDeepLink(Context ctx,
            String pkg, String scheme, String uriTpl) {
        saveDeepLinkEx(ctx, pkg, scheme, uriTpl,
                null, null, "link", -1);
    }

    /** v1326: 这包的深链模板是不是手动教的（探测
     * 守卫用：手动教的永不被探测覆盖）。 */
    public static boolean isManualDeepLink(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return false;
        try {
            JSONObject e = deepLinkEntry(ctx, pkg);
            return e != null
                    && "manual".equals(e.optString("from", ""));
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1326: 手动教深链的地址拼法（与预览
     * shou-dong-jiao-shen-lian-yu-lan 的 compose()
     * 同款）：scheme://host/path，host 空时 path
     * 去掉开头的 /；末尾接 {q} 占位。 */
    public static String composeManualTemplate(String scheme,
            String host, String path) {
        if (scheme == null) return "";
        scheme = scheme.trim().toLowerCase(
                java.util.Locale.US);
        if (scheme.isEmpty()) return "";
        if (host == null) host = "";
        if (path == null) path = "";
        host = host.trim();
        path = path.trim();
        String rest;
        if (!host.isEmpty()) {
            rest = host + (path.startsWith("/")
                    ? path : "/" + path);
        } else {
            rest = path.startsWith("/")
                    ? path.substring(1) : path;
        }
        return scheme + "://" + rest + "{q}";
    }

    /** v1326: 手动教表单的校验（与预览 validate()
     * 同款）：scheme 必填、不带空格冒号斜杠；
     * path 必填。返回错误文案，合法返回 null。 */
    public static String validateManual(String scheme,
            String host, String path) {
        if (scheme == null || scheme.trim().isEmpty()) {
            return "scheme 没填——开头那段是必填的，空着存不了。";
        }
        String s = scheme.trim();
        if (s.contains(":") || s.contains("/")
                || s.matches(".*\\s.*")) {
            return "scheme 里别带空格、冒号和斜杠，只填 :// 前面那截，比如 imeituan。";
        }
        if (path == null || path.trim().isEmpty()) {
            return "path 没填——搜索页那截得写上，搜索词才有地方接。";
        }
        return null;
    }

    /** v1326: 手动教一个深链（预览
     * shou-dong-jiao-shen-lian-yu-lan）：先过
     * uriResolves 验「有没有人接这个地址」，scheme
     * 不是真的就验不过、不保存、保持未测通；验过
     * 才存成模板，from="manual"。手动教的可以盖掉
     * 探测到的（用户亲手教的优先），但探测永远盖
     * 不掉手动教的（见 probeDeepLink /
     * learnFromRealLinks 的守卫）。 */
    public static boolean saveManualDeepLink(Context ctx,
            String pkg, String scheme, String host,
            String path) {
        if (ctx == null || pkg == null) return false;
        String err = validateManual(scheme, host, path);
        if (err != null) {
            FileLog.i("RootAppDb manual deeplink reject"
                    + " pkg=" + pkg + " err=" + err);
            return false;
        }
        String tpl = composeManualTemplate(scheme, host, path);
        String probe;
        try {
            probe = tpl.replace("{q}",
                    java.net.URLEncoder.encode(
                            "测试", "UTF-8"));
        } catch (Throwable t) {
            return false;
        }
        if (!RecoCard.uriResolves(ctx, probe)) {
            FileLog.i("RootAppDb manual deeplink reject"
                    + " pkg=" + pkg + " scheme=" + scheme
                    + " unresolved");
            return false;
        }
        saveDeepLinkEx(ctx, pkg,
                scheme.trim().toLowerCase(
                        java.util.Locale.US),
                tpl, host == null ? null : host.trim(),
                path == null ? null : path.trim(),
                "manual", versionCodeOf(ctx, pkg));
        FileLog.i("RootAppDb manual deeplink pkg=" + pkg
                + " scheme=" + scheme + " ok=true");
        return true;
    }

    /** v1326: 删掉手动教的深链（行回到未测通；
     * 探测记录本身不动，删完行按原探测状态显示）。 */
    public static boolean deleteDeepLink(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return false;
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject links = new JSONObject(
                    p.getString(KEY_LINKS, "{}"));
            if (!links.has(pkg)) return false;
            links.remove(pkg);
            p.edit().putString(KEY_LINKS,
                    links.toString()).apply();
            FileLog.i("RootAppDb manual deeplink delete"
                    + " pkg=" + pkg);
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ---------- v1324: 打开 App 时探测 ----------

    /** v1324: 打开 App 时的探测入口（OpenProbeReceiver
     * 调）。重活全进后台线程，主线程只排队。门与
     * scanRound 同款（root 同意＋总开关＋学习开关）；
     * 微信/支付宝/系统应用/关掉的应用不探。 */
    public static void probeOnOpen(final Context ctx,
            final String pkg) {
        if (ctx == null || pkg == null) return;
        final Context appCtx =
                ctx.getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    probeOnOpenInner(appCtx, pkg);
                } catch (Throwable ignored) {
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static void probeOnOpenInner(Context ctx,
            String pkg) {
        if (!RootLearn.isRootLearnOn(ctx)
                || !isOn(ctx)
                || !SelfSupplement.isOn(ctx)) {
            // v1332：跳过记原因——无声返回在日志里
            // 查不出是哪道门拦的（魅族音乐 06:57:54
            // 那次就是）。每道门一行 skip。
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=switches-off rootLearn="
                    + RootLearn.isRootLearnOn(ctx)
                    + " master=" + isOn(ctx)
                    + " self=" + SelfSupplement.isOn(ctx));
            return;
        }
        if (isSkippedPkg(pkg)) {
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=skipped-pkg");
            return;
        }
        if (isSystemApp(ctx, pkg)) {
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=system-app");
            return;
        }
        if (!isAppEnabled(ctx, pkg)) {
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=app-disabled");
            return;
        }
        long vc = versionCodeOf(ctx, pkg);
        if (vc < 0) {
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=no-version");
            return;
        }
        // 同一版本 5 分钟内探过就不再探（深链那档同
        // 版本只探一次，库那档靠指纹跳过没变的）。
        JSONObject rec = probeRecord(ctx, pkg);
        if (rec != null && rec.optLong("vc", -1) == vc
                && System.currentTimeMillis()
                        - rec.optLong("ts", 0)
                        < 5 * 60 * 1000) {
            FileLog.i("RootAppDb probe skip pkg=" + pkg
                    + " reason=recent-probe");
            return;
        }
        String key = pkg + "#" + vc;
        synchronized (sProbing) {
            if (!sProbing.add(key)) {
                FileLog.i("RootAppDb probe skip pkg=" + pkg
                        + " reason=already-probing");
                return;
            }
        }
        long start = System.currentTimeMillis();
        try {
            if (isNewApp(ctx, pkg)) {
                noteNewApp(ctx, pkg);
            }
            String label = labelFor(ctx, pkg);
            String uri = probeDeepLink(ctx, pkg);
            // v1326: 打开时探也从真实链接学（Gap A）——
            // learnFromRealLinks 原来只在手动整轮里调，
            // 打开时探那路没调它；没声明深链的 App 靠
            // 这条从用户真点开过的链接学模板。学到的
            // 模板进下面 linkStatus 的判定。
            learnFromRealLinks(ctx);
            String linkStatus = (uri != null
                    || hasDeepLink(ctx, pkg))
                    ? "已测通" : "未测通";
            SharedPreferences p = prefs(ctx);
            JSONObject dbState = new JSONObject(
                    p.getString(KEY_DBSTATE, "{}"));
            JSONObject newDbState = new JSONObject(
                    dbState.toString());
            List<String> dbs = listDbs(pkg);
            if (dbs == null || dbs.isEmpty()) {
                FileLog.i("RootAppDb nodbs pkg=" + pkg);
            }
            int readFailBefore = sDbReadFail;
            DbProbeResult dbRes = probeDbs(ctx, pkg, label,
                    dbs, dbState, newDbState,
                    MAX_APPS_PER_ROUND * 6);
            int readFailDelta =
                    sDbReadFail - readFailBefore;
            updateAppRow(ctx, pkg, label, dbRes.kindFound,
                    linkStatus, dbRes.learned, true);
            updateProbeSummary(ctx, dbRes,
                    readFailDelta,
                    System.currentTimeMillis() - start);
            p.edit().putString(KEY_DBSTATE,
                    newDbState.toString()).apply();
            FileLog.i("RootAppDb probe pkg=" + pkg
                    + " vc=" + vc + " link=" + linkStatus
                    + " learned=" + dbRes.learned
                    + " dbs=" + dbRes.dbsSeen
                    + " ms="
                    + (System.currentTimeMillis() - start));
        } catch (Throwable t) {
            FileLog.i("RootAppDb probe fail pkg=" + pkg
                    + " " + t);
        } finally {
            synchronized (sProbing) {
                sProbing.remove(key);
            }
        }
    }

    /** v1324: Manifest 读深链（替代 dumpsys）：读 APK 的
     * AndroidManifest.xml，拿全量 VIEW intent-filter，
     * 先按声明的 host+path 组搜索地址验，验通的存模板；
     * 没声明可用 host+path 的 scheme 走旧 5 格式兜底。
     * 同一版本只探一次（probe 记录里有同 vc 的结果就
     * 直接返回）。Manifest 读不到不落失败记录（下次打
     * 开再试，瞬时失败不锁死）。返回测通的模板（{q}
     * 占位），没测通返回 null。 */
    private static String probeDeepLink(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return null;
        long vc = versionCodeOf(ctx, pkg);
        boolean canRecord = vc >= 0;
        // v1326: 手动教的模板永不被探测覆盖——直接
        // 返回已存的手动模板，不再试、不再记。
        if (isManualDeepLink(ctx, pkg)) {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e != null) {
                String uri = e.optString("uri", "");
                if (!uri.isEmpty()) return uri;
            }
        }
        // v1336: 只有「ok」且存着模板的记录才短路；
        // "none"/"fail" 一律重探——v1334 的错记
        // "none" 否则永远拦住修复后的解析器（同版本
        // 只探一次的旧门：QQ音乐 vc=12202000 已有错
        // 记，v1335 下探针一次都没轮到它）。5 分钟
        // 节流在 probeOnOpenInner 里，不动。
        JSONObject rec = probeRecord(ctx, pkg);
        if (canRecord && rec != null
                && rec.optLong("vc", -1) == vc
                && "ok".equals(rec.optString("link", ""))) {
            JSONObject e = deepLinkEntry(ctx, pkg);
            if (e != null) {
                String uri = e.optString("uri", "");
                if (!uri.isEmpty()) return uri;
            }
        }
        List<String> schemes = new ArrayList<>();
        String firstHost = null;
        String firstPath = null;
        boolean hasCustomScheme = false;
        boolean manifestRead = false;
        byte[] manifest = readManifestBytes(ctx, pkg);
        List<AxmlParser.Filter> filters = null;
        if (manifest != null) {
            manifestRead = true;
            filters = AxmlParser.parseManifest(manifest);
        }
        // v1337: 读到 Manifest 就把声明列表存下来（直放
        // 模板挑选/AI 分类用；与搜索模板同册，互不覆盖。
        // 「ok」短路的包走不到这里，读声明时由
        // declaredLinks() 现读现存）。
        if (filters != null) {
            saveDeclaredLinks(ctx, pkg,
                    MediaPlay.declaredFromFilters(filters),
                    vc);
        }
        if (filters != null) {
            for (AxmlParser.Filter f : filters) {
                for (AxmlParser.Data d : f.datas) {
                    if (d.scheme == null
                            || !isCustomScheme(d.scheme)) {
                        continue;
                    }
                    hasCustomScheme = true;
                    String scheme = d.scheme.trim()
                            .toLowerCase(
                                    java.util.Locale.US);
                    if (!schemes.contains(scheme)) {
                        schemes.add(scheme);
                    }
                    String path = pickPath(d);
                    if (firstHost == null
                            && d.host != null) {
                        firstHost = d.host;
                    }
                    if (firstPath == null
                            && path != null) {
                        firstPath = path;
                    }
                    for (ProbeCand cand
                            : candidatesFor(d)) {
                        String probe = encQ(cand.uriTpl);
                        if (probe == null) continue;
                        if (RecoCard.uriResolves(
                                ctx, probe)) {
                            // v1326: 手动教的守卫——探测
                            // 永不盖掉手动教的模板（上面
                            // 的 early return 已拦住，这里
                            // 再守一次，防并发后写覆盖）。
                            if (isManualDeepLink(ctx, pkg)) {
                                FileLog.i("RootAppDb deeplink"
                                        + " skip manual pkg="
                                        + pkg);
                                JSONObject e =
                                        deepLinkEntry(ctx, pkg);
                                if (e != null) {
                                    String u = e.optString(
                                            "uri", "");
                                    if (!u.isEmpty()) {
                                        return u;
                                    }
                                }
                            } else {
                                saveDeepLinkEx(ctx, pkg, scheme,
                                        cand.uriTpl, cand.host,
                                        cand.path, "manifest",
                                        vc);
                                if (canRecord) {
                                    saveProbeRecord(ctx, pkg,
                                            vc, "ok", scheme,
                                            cand.host, cand.path,
                                            "");
                                }
                                FileLog.i("RootAppDb deeplink"
                                        + " pkg=" + pkg
                                        + " scheme=" + scheme
                                        + " path=" + cand.path
                                        + " ok=true");
                                return cand.uriTpl;
                            }
                        }
                    }
                }
            }
        }
        for (String scheme : schemes) {
            String uri = testSearchUri(ctx, pkg, scheme);
            if (uri != null) {
                // v1326: 手动教的守卫（同上）。
                if (isManualDeepLink(ctx, pkg)) {
                    FileLog.i("RootAppDb deeplink skip manual"
                            + " pkg=" + pkg);
                    JSONObject e = deepLinkEntry(ctx, pkg);
                    if (e != null) {
                        String u = e.optString("uri", "");
                        if (!u.isEmpty()) return u;
                    }
                } else {
                    saveDeepLinkEx(ctx, pkg, scheme, uri,
                            null, null, "manifest", vc);
                    if (canRecord) {
                        saveProbeRecord(ctx, pkg, vc, "ok",
                                scheme, null, null, "");
                    }
                    return uri;
                }
            }
        }
        if (canRecord && manifestRead) {
            saveProbeRecord(ctx, pkg, vc,
                    hasCustomScheme ? "fail" : "none",
                    schemes.isEmpty() ? null
                            : schemes.get(0),
                    firstHost, firstPath,
                    hasCustomScheme ? "unverified"
                            : "no-scheme");
        }
        return null;
    }

    /** v1324: 某一个 App 的变库扫描（scanRound 的每 App
     * 一段抽出来，打开时探与手动整轮共用）。只扫指纹变
     * 过的库；dbsBudget 是本轮剩余库数上限（v1298：
     * 每轮最多 900 个库，递归后库总数会超过 450，不
     * 放宽就永远只扫前 450 个）。 */
    private static final class DbProbeResult {
        int dbsSeen;
        int learned;
        int orders;
        int skippedEnc;
        int skippedUnknown;
        int skippedExcluded;
        String kindFound = "";
    }

    private static DbProbeResult probeDbs(Context ctx,
            String pkg, String label, List<String> dbs,
            JSONObject dbState, JSONObject newDbState,
            int dbsBudget) {
        DbProbeResult r = new DbProbeResult();
        if (dbs == null) return r;
        for (String db : dbs) {
            if (r.dbsSeen >= dbsBudget) break;
            String dbPath = "/data/data/" + pkg + "/" + db;
            String fp = dbFingerprint(dbPath);
            if (fp == null) {
                FileLog.i("RootAppDb nofp pkg=" + pkg
                        + " db=" + db);
            }
            String oldFp = dbState.optString(dbPath, "");
            try {
                newDbState.put(dbPath,
                        fp == null ? "" : fp);
            } catch (Throwable ignored) {
            }
            if (fp != null && fp.equals(oldFp)) {
                continue;
            }
            r.dbsSeen++;
            ScanDb sr = scanDb(ctx, pkg, label, db, dbPath);
            if (sr == null) continue;
            if (sr.encrypted) r.skippedEnc++;
            r.skippedUnknown += sr.unknownTables;
            r.skippedExcluded += sr.excludedTables;
            r.learned += sr.fed;
            r.orders += sr.orders;
            if (!sr.kind.isEmpty()
                    && r.kindFound.isEmpty()) {
                r.kindFound = sr.kind;
            }
        }
        return r;
    }

    /** v1324: 一条 Manifest data 声明组出的搜索地址候选
     * （先声明的 host+path，再 host+5 格式；只有 scheme
     * 的那档不在这里，probeDeepLink 里走旧 testSearchUri）。
     * path 为 "/" 太泛，不组「host/?q=」那条，落到
     * host+5 格式那档。 */
    private static final class ProbeCand {
        String uriTpl;
        String host;
        String path;
    }

    private static List<ProbeCand> candidatesFor(
            AxmlParser.Data d) {
        List<ProbeCand> out = new ArrayList<>();
        if (d == null || d.scheme == null) return out;
        String scheme = d.scheme.trim().toLowerCase(
                java.util.Locale.US);
        if (!isCustomScheme(scheme)) return out;
        String path = pickPath(d);
        if (path != null && !path.startsWith("/")) {
            path = "/" + path;
        }
        java.util.Set<String> seen =
                new java.util.HashSet<>();
        String[] params = {"q", "keyword", "query", "kw",
                "key"};
        if (path != null && !"/".equals(path)
                && !path.isEmpty()) {
            String base = scheme + "://"
                    + (d.host != null && !d.host.isEmpty()
                            ? d.host : "")
                    + path;
            for (String pm : params) {
                String uri = base + "?" + pm + "={q}";
                if (!seen.add(uri)) continue;
                ProbeCand c = new ProbeCand();
                c.uriTpl = uri;
                c.host = d.host;
                c.path = path;
                out.add(c);
            }
        } else if (d.host != null && !d.host.isEmpty()) {
            for (String sp : SEARCH_PATHS) {
                String uri = scheme + "://" + d.host + "/"
                        + sp + "{q}";
                if (!seen.add(uri)) continue;
                ProbeCand c = new ProbeCand();
                c.uriTpl = uri;
                c.host = d.host;
                int qm = sp.indexOf('?');
                c.path = qm > 0 ? sp.substring(0, qm) : sp;
                out.add(c);
            }
        }
        return out;
    }

    /** v1324: data 声明里拿一条能组地址的 path：path 优先，
     * 其次 pathPrefix；pathPattern 只认末尾 ".*" 这种，
     * 去掉后当 path 用，别的正则不猜。 */
    private static String pickPath(AxmlParser.Data d) {
        if (d == null) return null;
        if (d.path != null && !d.path.isEmpty()) {
            return d.path;
        }
        if (d.pathPrefix != null
                && !d.pathPrefix.isEmpty()) {
            return d.pathPrefix;
        }
        if (d.pathPattern != null
                && !d.pathPattern.isEmpty()) {
            String p = d.pathPattern;
            if (p.endsWith(".*")) {
                String base = p.substring(0,
                        p.length() - 2);
                if (!base.isEmpty()
                        && base.indexOf('*') < 0
                        && base.indexOf('[') < 0
                        && base.indexOf('(') < 0
                        && base.indexOf('\\') < 0) {
                    return base;
                }
            }
        }
        return null;
    }

    /** v1324: 自定义 scheme（http/https/content/file/
     * tel/sms/mailto 不要，与旧 dumpsys 那路同款排除集）。 */
    private static boolean isCustomScheme(String s) {
        if (s == null) return false;
        String low = s.trim().toLowerCase(
                java.util.Locale.US);
        if (low.isEmpty()) return false;
        return !"http".equals(low) && !"https".equals(low)
                && !"content".equals(low)
                && !"file".equals(low) && !"tel".equals(low)
                && !"sms".equals(low)
                && !"mailto".equals(low);
    }

    /** v1324: 模板里的 {q} 换成「测试」做 uriResolves 探针。 */
    private static String encQ(String uriTpl) {
        if (uriTpl == null) return null;
        try {
            String q = java.net.URLEncoder.encode(
                    "测试", "UTF-8");
            return uriTpl.replace("{q}", q);
        } catch (Throwable t) {
            return uriTpl.replace("{q}", "test");
        }
    }

    /** v1324: 某包的版本号（反射读 getLongVersionCode，
     * 老 API 回落 versionCode；读不到返回 -1）。 */
    private static long versionCodeOf(Context ctx,
            String pkg) {
        try {
            android.content.pm.PackageInfo pi = ctx
                    .getPackageManager()
                    .getPackageInfo(pkg, 0);
            try {
                java.lang.reflect.Method m = pi.getClass()
                        .getMethod("getLongVersionCode");
                Object v = m.invoke(pi);
                if (v instanceof Number) {
                    return ((Number) v).longValue();
                }
            } catch (Throwable ignored) {
            }
            return pi.versionCode;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1324: 读某 App 的 AndroidManifest.xml（二进制）。
     * 先直接读 APK（base.apk 一般全局可读），读不到再
     * 用 root 经 nsenter 拷一份到自己 cache 里读。 */
    private static byte[] readManifestBytes(Context ctx,
            String pkg) {
        try {
            android.content.pm.ApplicationInfo ai = ctx
                    .getPackageManager()
                    .getApplicationInfo(pkg, 0);
            String apk = ai.sourceDir;
            if (apk == null || apk.isEmpty()) return null;
            byte[] b = AxmlParser.readZipEntry(apk,
                    "AndroidManifest.xml");
            if (b != null) return b;
            String tmp = ctx.getCacheDir().getAbsolutePath()
                    + "/openprobe-" + pkg + ".apk";
            runSuFs("cp '" + apk.replace("'", "'\\''")
                    + "' '" + tmp + "' 2>/dev/null");
            b = AxmlParser.readZipEntry(tmp,
                    "AndroidManifest.xml");
            try {
                new java.io.File(tmp).delete();
            } catch (Throwable ignored) {
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void saveProbeRecord(Context ctx,
            String pkg, long vc, String link, String scheme,
            String host, String path, String reason) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject probe = new JSONObject(
                    p.getString(KEY_PROBE, "{}"));
            JSONObject o = new JSONObject();
            o.put("vc", vc);
            o.put("ts", System.currentTimeMillis());
            o.put("link", link);
            if (scheme != null) o.put("scheme", scheme);
            if (host != null) o.put("host", host);
            if (path != null) o.put("path", path);
            if (reason != null && !reason.isEmpty()) {
                o.put("reason", reason);
            }
            probe.put(pkg, o);
            p.edit().putString(KEY_PROBE,
                    probe.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject probeRecord(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return null;
        try {
            JSONObject probe = new JSONObject(prefs(ctx)
                    .getString(KEY_PROBE, "{}"));
            return probe.optJSONObject(pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1324: 全部打开时探记录（搜索深链区用）。 */
    public static JSONArray probeRecords(Context ctx) {
        JSONArray out = new JSONArray();
        if (ctx == null) return out;
        try {
            JSONObject probe = new JSONObject(prefs(ctx)
                    .getString(KEY_PROBE, "{}"));
            java.util.Iterator<String> it = probe.keys();
            while (it.hasNext()) {
                String pkg = it.next();
                JSONObject o = probe.optJSONObject(pkg);
                if (o == null) continue;
                JSONObject row = new JSONObject(
                        o.toString());
                row.put("pkg", pkg);
                out.put(row);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1324: 某包已存的深链模板整条（含 host/path/from）。 */
    public static JSONObject deepLinkEntry(Context ctx,
            String pkg) {
        if (ctx == null || pkg == null) return null;
        try {
            JSONObject links = new JSONObject(prefs(ctx)
                    .getString(KEY_LINKS, "{}"));
            return links.optJSONObject(pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1324: 已存深链模板的包名（搜索深链区用）。 */
    public static JSONArray deepLinkPkgs(Context ctx) {
        JSONArray out = new JSONArray();
        if (ctx == null) return out;
        try {
            JSONObject links = new JSONObject(prefs(ctx)
                    .getString(KEY_LINKS, "{}"));
            java.util.Iterator<String> it = links.keys();
            while (it.hasNext()) {
                out.put(it.next());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1324: 更新每 App 开关列表里某一行的探到的状态
     * （深链/类型/学到条数），行不存在就补一行。 */
    private static void updateAppRow(Context ctx, String pkg,
            String label, String kind, String link,
            int fed, boolean enabled) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONArray list = new JSONArray(
                    p.getString(KEY_APPLIST, "[]"));
            boolean found = false;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null) continue;
                if (!pkg.equals(o.optString("pkg", ""))) {
                    continue;
                }
                o.put("label", label);
                if (kind != null && !kind.isEmpty()) {
                    o.put("kind", kind);
                }
                o.put("link", link);
                o.put("fed", fed);
                o.put("enabled", enabled);
                found = true;
                break;
            }
            if (!found) {
                JSONObject row = new JSONObject();
                row.put("pkg", pkg);
                row.put("label", label);
                row.put("kind", kind == null ? "" : kind);
                row.put("link", link);
                row.put("fed", fed);
                row.put("enabled", enabled);
                list.put(row);
            }
            p.edit().putString(KEY_APPLIST,
                    list.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1324: 打开时探的累计汇总（上次检测行＋诊断读它）：
     * ts=最近一次探的时间；apps=已探过的包数；learned/
     * dbs/orders/skip* 累计；links=当前已测通深链数。 */
    private static void updateProbeSummary(Context ctx,
            DbProbeResult dbRes,
            int readFailDelta, long ms) {
        try {
            SharedPreferences p = prefs(ctx);
            JSONObject sum = lastScan(ctx);
            if (sum == null) sum = new JSONObject();
            sum.put("ts", System.currentTimeMillis());
            int apps = 0;
            try {
                JSONObject probe = new JSONObject(
                        p.getString(KEY_PROBE, "{}"));
                apps = probe.length();
            } catch (Throwable ignored) {
            }
            sum.put("apps", apps);
            sum.put("dbs", sum.optInt("dbs", 0)
                    + dbRes.dbsSeen);
            sum.put("learned", sum.optInt("learned", 0)
                    + dbRes.learned);
            sum.put("orders", sum.optInt("orders", 0)
                    + dbRes.orders);
            int links = 0;
            try {
                JSONObject linksMap = new JSONObject(
                        p.getString(KEY_LINKS, "{}"));
                links = linksMap.length();
            } catch (Throwable ignored) {
            }
            sum.put("links", links);
            sum.put("skipEnc", sum.optInt("skipEnc", 0)
                    + dbRes.skippedEnc);
            sum.put("skipUnknown", sum.optInt("skipUnknown", 0)
                    + dbRes.skippedUnknown);
            sum.put("skipExcluded",
                    sum.optInt("skipExcluded", 0)
                            + dbRes.skippedExcluded);
            sum.put("newApps", newAppsToday(ctx).length());
            sum.put("readFail", sum.optInt("readFail", 0)
                    + readFailDelta);
            sum.put("ms", ms);
            p.edit().putString(KEY_LAST_SCAN,
                    sum.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    // v1324: dumpsys 读 scheme 那路已撤（改读 Manifest，
    // 见 probeDeepLink / AxmlParser）。

    /** 常见搜索格式逐个试（只查认不认，不拉起），
     * 测通的第一个存成模板返回。 */
    private static String testSearchUri(Context ctx,
            String pkg, String scheme) {
        try {
            for (String path : SEARCH_PATHS) {
                String uri = scheme + "://" + path
                        + "{q}";
                String probe = uri.replace("{q}",
                        java.net.URLEncoder.encode(
                                "测试", "UTF-8"));
                if (RecoCard.uriResolves(ctx, probe)) {
                    FileLog.i("RootAppDb deeplink pkg="
                            + pkg + " scheme=" + scheme
                            + " path=" + path + " ok=true");
                    return uri;
                }
            }
            FileLog.i("RootAppDb deeplink pkg=" + pkg
                    + " scheme=" + scheme + " ok=false");
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 记忆本里的真实链接最准：从记下的链接里学
     * 出搜索格式（path 含 search 或 query 带
     * q/keyword/query/kw 的，值换成 {q} 存模板）。
     */
    private static void learnFromRealLinks(Context ctx) {
        try {
            JSONArray links = RecoCard.recordedLinks(ctx);
            if (links == null) return;
            for (int i = 0; i < links.length(); i++) {
                JSONObject o = links.optJSONObject(i);
                if (o == null) continue;
                String url = o.optString("url", "");
                String pkg = o.optString("pkg", "");
                if (url.isEmpty() || pkg.isEmpty()) continue;
                // v1349: 封面地址重认（扣链接待办）——
                // 这条链接记下时还没待办（或待办后记
                // 的），现在有活的待办就按剧名重记一
                // 遍；平台从地址本身认（账里记的 pkg
                // 可能是浏览器），没有待办照旧走模板
                // 推导。
                MediaPlay.MediaId cm =
                        MediaPlay.extractIdFromUrl(url);
                if (cm != null) {
                    String pkg2 =
                            WebIdLookup.pkgForCoverUrl(url);
                    if (pkg2 != null && !pkg2.isEmpty()) {
                        String[] need = MediaPlay
                                .takeLinkNeed(ctx, pkg2);
                        if (need != null) {
                            RecoCard.saveLink(ctx, need[1],
                                    need[0], pkg2, url);
                            FileLog.i("MediaPlay link "
                                    + "learned pkg=" + pkg2
                                    + " title=" + need[1]);
                            continue;
                        }
                    }
                }
                // v1326: 手动教的守卫先查——已存手动模
                // 板的包一律跳过并记一行；放 hasDeepLink
                // 后面就永远走不到（手动档一定有模板）。
                if (isManualDeepLink(ctx, pkg)) {
                    FileLog.i("RootAppDb deeplink skip manual"
                            + " pkg=" + pkg);
                    continue;
                }
                if (hasDeepLink(ctx, pkg)) continue;
                String tpl = searchTemplateFromUrl(url);
                if (tpl == null) continue;
                String scheme = schemeOf(url);
                if (scheme == null) continue;
                saveDeepLink(ctx, pkg, scheme, tpl);
                FileLog.i("RootAppDb deeplink from link"
                        + " pkg=" + pkg + " scheme="
                        + scheme);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1333: 隐私过滤（委托到 UriLearn；钩子侧已洗
     * 过一次，这里是第二道，防别的发送方）。 */
    public static String scrubUriForRecord(String uri) {
        return UriLearn.scrubUri(uri);
    }

    /** v1333: 系统框架钩抓到的调取（App 进程接收侧
     * 入口，与 probeOnOpen 同款：只起后台线程，主线
     * 程不做任何 IO）。学两样：① 这一个东西的真链接
     * （RecoCard 那本账，下回推同一个直接进）；② 没
     * 模板的包顺带学搜索模板（与 learnFromRealLinks
     * 同一套推导）。手动教的包永不覆盖；已有模板的
     * 包只记真链接，不重学模板。 */
    public static void learnCapturedUri(final Context ctx,
            final String pkg, final String uri) {
        if (ctx == null || pkg == null || uri == null) return;
        final Context appCtx =
                ctx.getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    learnCapturedUriInner(appCtx, pkg, uri);
                } catch (Throwable ignored) {
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static void learnCapturedUriInner(Context ctx,
            String pkg, String uri) {
        if (ctx == null || pkg == null || pkg.isEmpty()
                || uri == null || uri.isEmpty()) {
            return;
        }
        if (isSkippedPkg(pkg)) {
            FileLog.i("FrameworkCapture skip pkg=" + pkg
                    + " reason=skipped-pkg");
            return;
        }
        // v1349: 封面地址先认（扣链接待办）——调用包
        // 可能是浏览器（系统应用），但地址本身说明平台；
        // 有活的待办就按剧名把地址记下来，跳过后面系
        // 统应用那道门（只这条路 bypass，别的仍拦）。
        String clean = scrubUriForRecord(uri);
        if (clean == null) {
            FileLog.i("FrameworkCapture skip pkg=" + pkg
                    + " reason=scrubbed");
            return;
        }
        MediaPlay.MediaId cm =
                MediaPlay.extractIdFromUrl(clean);
        if (cm != null) {
            String pkg2 =
                    WebIdLookup.pkgForCoverUrl(clean);
            if (pkg2 != null && !pkg2.isEmpty()) {
                String[] need =
                        MediaPlay.takeLinkNeed(ctx, pkg2);
                if (need != null) {
                    RecoCard.saveLink(ctx, need[1],
                            need[0], pkg2, clean);
                    FileLog.i("MediaPlay link learned pkg="
                            + pkg2 + " title=" + need[1]);
                    return;
                }
            }
        }
        if (isSystemApp(ctx, pkg)) {
            FileLog.i("FrameworkCapture skip pkg=" + pkg
                    + " reason=system-app");
            return;
        }
        // ① 这一个东西的真链接（名字/类从链接本身取）。
        String name = UriLearn.displayName(clean);
        if (name != null && !name.isEmpty()) {
            RecoCard.saveLink(ctx, name,
                    UriLearn.kindFor(clean), pkg, clean);
        }
        // ② 搜索模板：手动教的永不覆盖；已有模板的不
        // 重学（与 learnFromRealLinks 同口径）。
        if (isManualDeepLink(ctx, pkg)) {
            FileLog.i("FrameworkCapture skip pkg=" + pkg
                    + " reason=manual");
            return;
        }
        if (hasDeepLink(ctx, pkg)) {
            FileLog.i("FrameworkCapture learned pkg=" + pkg
                    + " exact-only");
            return;
        }
        String tpl = searchTemplateFromUrl(clean);
        if (tpl == null) {
            FileLog.i("FrameworkCapture learned pkg=" + pkg
                    + " exact-only");
            return;
        }
        String scheme = schemeOf(clean);
        if (scheme == null) {
            FileLog.i("FrameworkCapture learned pkg=" + pkg
                    + " exact-only");
            return;
        }
        saveDeepLink(ctx, pkg, scheme, tpl);
        FileLog.i("FrameworkCapture deeplink pkg=" + pkg
                + " scheme=" + scheme + " tpl=" + tpl);
    }

    /** v1333: 委托到 UriLearn（与 learnFromRealLinks 原
     * 来那套一字不差，只剩一份实现）。 */
    private static String schemeOf(String url) {
        return UriLearn.schemeOf(url);
    }

    /** 真链接 → 搜索模板（v1333：委托到 UriLearn，与
     * 原来一字不差；只认含 search 的 path 或带
     * q/keyword/query/kw 参数的，值换 {q}）。 */
    private static String searchTemplateFromUrl(
            String url) {
        return UriLearn.searchTemplateFromUrl(url);
    }
}
