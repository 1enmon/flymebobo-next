package com.chenan.flymebobo;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * v1023: 「借道体检」的状态簿（预览 borrow-health-
 * preview 定稿，wei 点头）。
 *
 * 分工与 SupplyWitness 同款：NS（App 进程）是唯一
 * 写方——借道真问的成败、唤醒结果、供血/换脑的运
 * 行见证都顺手记一笔（fail-open、绝不拖慢主链）；
 * App 进程（MainActivity 主页摘要卡 + Ai 卡体检
 * 块）只读现成状态显示，不发任何请求。设置页里
 * 的两路探测（借道试问 / Key 测试）只在 App 进程
 * 跑，结果另存 flymebobo_ai prefs（borrowProbe* /
 * keyTest*），不写本文件，免双写互踩。
 *
 * 今日计数：调用总数由页面侧读 PowerStats（同源
 * 口径，不重复造数）；成功/失败拆分以本簿为准——
 * 记账点与 PowerStats.noteAiBorrow 同点（ASK 真
 * 发出后按结果落锤），ok+fail 恒等于已发数。跨日
 * 靠 dayStamp 比对自动归零。
 *
 * v1024 小修：noteLine 同口再摘「Voice token
 * updated」行的 exp 记 tokenExp——证存 Aicy 侧、
 * App 进程 BizTokenStore 读不到，体检证余量以
 * 本簿为准源、BizTokenStore 只作回落。
 */
public final class BorrowHealth {

    private static final String FILE_NAME =
            "borrow_health.txt";

    // 失败原因码（显示侧据此翻人话，见 MainActivity
    // 的 humanBorrowFail）。
    public static final String CODE_TOKEN = "token";
    public static final String CODE_ACCOUNT = "account";
    public static final String CODE_NOCLIENT = "no-client";
    public static final String CODE_WAKE = "wake";
    public static final String CODE_DNS = "dns";
    public static final String CODE_TIMEOUT = "timeout";
    public static final String CODE_QUOTA = "quota";
    public static final String CODE_ANCHOR = "anchor";
    public static final String CODE_HTTP = "http";
    public static final String CODE_UNKNOWN = "unknown";

    // 最近一次无脸唤醒（借道侧口径：真敲过门且有
    // 定论才记；节律挡住的顺手敲不记）。
    long wakeAt;
    boolean wakeOk;
    // 今日借道成败拆分（dayStamp 不是今天时读端视
    // 作 0，写端在落笔前先滚日）。
    String dayStamp = "";
    long dayOk;
    long dayFail;
    // 最近一次借道成功（v1061 借道异常提醒加：成败
    // 时序判定——失败是否「当前」看它有没有被后来的
    // 成功盖过；此前簿里只有计数、无成功时刻）。
    long lastOkAt;
    // 最近一次借道失败（跨日保留，带时刻）。
    long lastFailAt;
    String lastFailCode = "";
    String lastFailDetail = "";
    // Agent 供血最近一次真跑成功（SWAP2 fork OK /
    // free 档 caller 翻转行）、机器人换供血最近一
    // 次动脑定案（PREDICT-SWAP VERIFY-OK）。
    long swapRunAt;
    long brainRunAt;
    // v1024: 最近一次语音证推送/换证成功时的证到
    // 期（秒）。证本体存 Aicy 侧、App 进程读
    // BizTokenStore 读不到（wei 真机截图：体检显
    // 「暂无存证」但借道明明连着）——NS 在
    // 「Voice token updated」日志链落点顺手记下
    // exp，体检证余量优先读这份、没有才回落
    // BizTokenStore.load。
    long tokenExp;

    private BorrowHealth() {
    }

    // ------------------------------------------------
    // 原始 err -> 原因码（NS 记账与设置页借道探测共
    // 用；按现有失败点能分出的粒度，分不出落
    // CODE_HTTP 并留原文给显示侧带出）。
    // ------------------------------------------------

    public static String mapErr(String err) {
        if (err == null || err.trim().isEmpty()) {
            return CODE_UNKNOWN;
        }
        String e = err.trim();
        String low = e.toLowerCase(Locale.ROOT);
        if (low.contains("no-client")) {
            return CODE_NOCLIENT;
        }
        if (e.startsWith("no-")
                || "null-flow".equals(e)) {
            return CODE_ANCHOR;
        }
        if (low.contains("flymeauthtokenunavailable")
                || low.contains("account")) {
            return CODE_ACCOUNT;
        }
        if (low.contains("unknownhost")
                || low.contains("unable to resolve")
                || low.contains("eai_nodata")
                || low.contains("getaddrinfo")
                || low.contains("nodename")) {
            return CODE_DNS;
        }
        if (e.contains("额度")
                || low.contains("quota")
                || low.contains("429")
                || low.contains("rate limit")) {
            return CODE_QUOTA;
        }
        if (low.contains("401")
                || low.contains("unauthorized")
                || low.contains("token")) {
            return CODE_TOKEN;
        }
        if (low.contains("timeout")
                || low.contains("timed out")) {
            return CODE_TIMEOUT;
        }
        return CODE_HTTP;
    }

    // ------------------------------------------------
    // NS 侧记账（全部 fail-open：任何异常只吞，绝不
    // 冒泡回借道/唤醒主链）。
    // ------------------------------------------------

    private static BorrowHealth nsState;

    private static synchronized BorrowHealth state(
            Context ctx) {
        if (nsState == null) {
            nsState = readFile(ctx);
        }
        return nsState;
    }

    private static String todayStamp() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.ROOT).format(new Date());
    }

    private static void rollDay(BorrowHealth h) {
        String t = todayStamp();
        if (!t.equals(h.dayStamp)) {
            h.dayStamp = t;
            h.dayOk = 0;
            h.dayFail = 0;
        }
    }

    private static String cleanDetail(String d) {
        if (d == null) {
            return "";
        }
        String s = d.replace('\n', ' ')
                .replace('\r', ' ').trim();
        return s.length() > 120
                ? s.substring(0, 120) : s;
    }

    /** 唤醒定论一笔（ok=敲完且就绪 / fail=敲了没起
     *  来或两路全灭）。 */
    public static void noteWake(Context ctx,
            boolean ok) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                h.wakeAt = System.currentTimeMillis();
                h.wakeOk = ok;
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 借道一问成功（与 PowerStats.noteAiBorrow
     *  同一批已发 ASK 的结果侧）。 */
    public static void noteAskOk(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                rollDay(h);
                h.dayOk++;
                h.lastOkAt = System.currentTimeMillis();
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 借道一问失败：计数 + 最近失败原因一起落。 */
    public static void noteAskFail(Context ctx,
            String code, String detail) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                rollDay(h);
                h.dayFail++;
                h.lastFailAt =
                        System.currentTimeMillis();
                h.lastFailCode = code == null
                        ? CODE_UNKNOWN : code;
                h.lastFailDetail = cleanDetail(detail);
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 只更新最近失败原因、不动计数——ASK 没发出去
     *  的早退（ping 不通 + 唤醒也没救回来）不是一
     *  次「调用」（功耗口径同样不记），但用户在体
     *  检里要能看到它为什么没借上。 */
    public static void noteFailReason(Context ctx,
            String code, String detail) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                h.lastFailAt =
                        System.currentTimeMillis();
                h.lastFailCode = code == null
                        ? CODE_UNKNOWN : code;
                h.lastFailDetail = cleanDetail(detail);
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1024: 语音证 exp 一笔（「Voice token
     *  updated」链的 NS 落点调）：只记到期秒数，
     *  证本体永不进本簿。值没变不重复落盘。 */
    public static void noteTokenExp(Context ctx,
            long expSec) {
        if (ctx == null || expSec <= 0) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                if (h.tokenExp == expSec) {
                    return;
                }
                h.tokenExp = expSec;
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 供血/换脑运行见证摘录——与 SupplyWitness
     *  .noteLine 同一喂入口（NS 的 ACTION_AICY_LOG
     *  接收器逐行喂），只摘两类真跑成功的行。 */
    public static void noteLine(Context ctx,
            String msg) {
        if (ctx == null || msg == null) {
            return;
        }
        try {
            // v1024: 语音证推送/换证成功行——摘
            // exp 记进本簿（体检证余量的准源）。
            // 「Voice token ignored…」是过期证被
            // 拒的行，前缀不同、不会误摘。
            if (msg.startsWith("Voice token updated")) {
                int ei = msg.indexOf("exp=");
                if (ei >= 0) {
                    int s = ei + 4;
                    int e = s;
                    while (e < msg.length()
                            && Character.isDigit(
                                    msg.charAt(e))) {
                        e++;
                    }
                    if (e > s) {
                        try {
                            noteTokenExp(ctx,
                                    Long.parseLong(
                                            msg.substring(
                                                    s, e)));
                        } catch (Throwable ignored) {
                        }
                    }
                }
                return;
            }
            boolean swap = msg.startsWith(
                    "SWAP2 chatStream fork OK")
                    || msg.startsWith(
                            "SWAP2 chat fork OK")
                    || msg.startsWith(
                            "SWAP2 free: caller"
                                    + " agent_chat ->");
            boolean brain = !swap && msg.contains(
                    "PREDICT-SWAP")
                    && msg.contains("VERIFY-OK");
            if (!swap && !brain) {
                return;
            }
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                long now = System.currentTimeMillis();
                if (swap) {
                    h.swapRunAt = now;
                } else {
                    h.brainRunAt = now;
                }
                writeFile(ctx, h);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------
    // App 侧读取（每次现读，不缓存——同
    // SupplyWitness 口径，绕跨进程缓存坑）。
    // ------------------------------------------------

    public static BorrowHealth read(Context ctx) {
        try {
            return readFile(ctx);
        } catch (Throwable t) {
            return new BorrowHealth();
        }
    }

    /** 今日成功数（dayStamp 过期视作 0）。 */
    public long todayOk() {
        return todayStamp().equals(dayStamp)
                ? dayOk : 0;
    }

    /** 今日失败数（dayStamp 过期视作 0）。 */
    public long todayFail() {
        return todayStamp().equals(dayStamp)
                ? dayFail : 0;
    }

    private static BorrowHealth readFile(Context ctx) {
        BorrowHealth h = new BorrowHealth();
        if (ctx == null) {
            return h;
        }
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (!f.isFile()) {
            return h;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                try {
                    if ("wakeAt".equals(k)) {
                        h.wakeAt = Long.parseLong(v);
                    } else if ("wakeOk".equals(k)) {
                        h.wakeOk = "1".equals(v);
                    } else if ("dayStamp".equals(k)) {
                        h.dayStamp = v;
                    } else if ("dayOk".equals(k)) {
                        h.dayOk = Long.parseLong(v);
                    } else if ("dayFail".equals(k)) {
                        h.dayFail = Long.parseLong(v);
                    } else if ("lastOkAt".equals(k)) {
                        h.lastOkAt = Long.parseLong(v);
                    } else if ("lastFailAt".equals(k)) {
                        h.lastFailAt = Long.parseLong(v);
                    } else if ("lastFailCode".equals(k)) {
                        h.lastFailCode = v;
                    } else if ("lastFailDetail".equals(k)) {
                        h.lastFailDetail = v;
                    } else if ("swapRunAt".equals(k)) {
                        h.swapRunAt = Long.parseLong(v);
                    } else if ("brainRunAt".equals(k)) {
                        h.brainRunAt = Long.parseLong(v);
                    } else if ("tokenExp".equals(k)) {
                        h.tokenExp = Long.parseLong(v);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return h;
    }

    private static void writeFile(Context ctx,
            BorrowHealth h) {
        File dir = ctx.getFilesDir();
        File tmp = new File(dir, FILE_NAME + ".tmp");
        File dst = new File(dir, FILE_NAME);
        FileWriter fw = null;
        try {
            fw = new FileWriter(tmp);
            fw.write("wakeAt=" + h.wakeAt + "\n");
            fw.write("wakeOk=" + (h.wakeOk ? 1 : 0)
                    + "\n");
            fw.write("dayStamp=" + h.dayStamp + "\n");
            fw.write("dayOk=" + h.dayOk + "\n");
            fw.write("dayFail=" + h.dayFail + "\n");
            fw.write("lastOkAt=" + h.lastOkAt + "\n");
            fw.write("lastFailAt=" + h.lastFailAt + "\n");
            fw.write("lastFailCode=" + h.lastFailCode
                    + "\n");
            fw.write("lastFailDetail="
                    + h.lastFailDetail + "\n");
            fw.write("swapRunAt=" + h.swapRunAt + "\n");
            fw.write("brainRunAt=" + h.brainRunAt
                    + "\n");
            fw.write("tokenExp=" + h.tokenExp + "\n");
            fw.flush();
            fw.close();
            fw = null;
            if (!tmp.renameTo(dst)) {
                FileWriter dw = null;
                try {
                    dw = new FileWriter(dst);
                    dw.write("wakeAt=" + h.wakeAt + "\n");
                    dw.write("wakeOk=" + (h.wakeOk ? 1 : 0)
                            + "\n");
                    dw.write("dayStamp=" + h.dayStamp
                            + "\n");
                    dw.write("dayOk=" + h.dayOk + "\n");
                    dw.write("dayFail=" + h.dayFail
                            + "\n");
                    dw.write("lastOkAt=" + h.lastOkAt
                            + "\n");
                    dw.write("lastFailAt=" + h.lastFailAt
                            + "\n");
                    dw.write("lastFailCode="
                            + h.lastFailCode + "\n");
                    dw.write("lastFailDetail="
                            + h.lastFailDetail + "\n");
                    dw.write("swapRunAt=" + h.swapRunAt
                            + "\n");
                    dw.write("brainRunAt=" + h.brainRunAt
                            + "\n");
                    dw.write("tokenExp=" + h.tokenExp
                            + "\n");
                } finally {
                    if (dw != null) {
                        dw.close();
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (fw != null) {
                try {
                    fw.close();
                } catch (Throwable ignored) {
                }
            }
        }
        // v1061: 借道异常主动提醒的评估钩——本簿的
        // 每个记账点（唤醒/成败/失败原因/证 exp）都
        // 经 writeFile 落盘，这里是唯一收口：账一
        // 变就重评一次异常状态（BorrowAlert 内部
        // fail-open，绝不反拖记账主链）。
        BorrowAlert.afterLedger(ctx);
    }
}
