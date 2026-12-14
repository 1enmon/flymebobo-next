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
 *
 * v1152: Aicy 音色借道正式纳入借道体系（wei
 * 定，2026-12-04 搁置的音色借道线由 wei 亲口重
 * 开）——语音合成腿（VoiceAnnouncer/AicyDirectTts，
 * 跑在 SystemUI 进程）的每次借道结果经既有
 * ACTION_AICY_LOG 中继回到 NS，由 noteLine 摘
 * 「TTS-LEDGER 」行落进本簿的语音分账（dayTtsOk/
 * dayTtsFail + lastTts* 时序），与文本账同簿不
 * 同列：体检「今日借道」总数 = 文本 + 语音、
 * 成败按类别拆分显示；BorrowAlert 的连败/断开
 * 判定同步读语音分账（判定面覆盖语音腿）。没
 * 拿到证、请求根本没发出的早退只记 lastTtsFail
 * 原因、不计调用（与文本 noteFailReason 同口径）。
 *
 * v1153: 失败记录陈旧清除（wei 真机截图：今日
 * 84 调全成、失败 0，失败框仍挂着旧的「今日免
 * 费额度已用完」）——落账口径收紧：任一通道在
 * 失败记录之后取得成功，即清本通道的最近失败
 * 记录；跨日滚日时两通道旧失败记录一并清。清
 * 除打回执行（BorrowHealth cleared …）。只清
 * 被后续成功证伪的：失败发生在成功之后（还没
 * 恢复）的记录一字不动，正常展示；BorrowAlert
 * 的 failCurrent 本就按成败时序判定，与清除后
 * 口径一致，不受影响。
 */
public final class BorrowHealth {

    private static final String FILE_NAME =
            "borrow_health.txt";

    // 失败原因码（显示侧据此翻人话，见 MainActivity
    // 的 humanBorrowFail）。
    public static final String CODE_TOKEN = "token";
    // v1174: 「没拿到证」独立码——本地根本没证、
    // 请求没发出去（noreq），与服务端真回 401 的
    // CODE_TOKEN（证过期/失效）分开：此前两者共
    // 用 CODE_TOKEN，体检把「证副本不在位」误标
    // 「证过期」（真机同屏自相矛盾：证余量还剩
    // 29 天、失败框却写证过期）。存量已记的旧
    // token 记录不迁移：下一次成功即按 v1153 口
    // 径清掉，新记录起用本码。
    public static final String CODE_NOTOKEN =
            "notoken";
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
    // v1152: 语音分账（Aicy 音色借道）——与文本账
    // 同一 dayStamp 滚日；今日借道总数含语音、成
    // 败按类别拆分以本列为准。
    long dayTtsOk;
    long dayTtsFail;
    long lastTtsOkAt;
    long lastTtsFailAt;
    String lastTtsFailCode = "";
    String lastTtsFailDetail = "";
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
        // v1174: 本地无证（证为空、请求根本没发
        // 出去）先于泛 "no-" 锚点判定摘出——旧口
        // 径这类串要么落 ANCHOR、要么因含 "token"
        // 落 CODE_TOKEN 被译成「证过期」，都是误
        // 标。真 401/unauthorized 不带这些字样，
        // 仍走下方 CODE_TOKEN。
        if (low.contains("empty token")
                || low.contains("no-token")
                || low.contains("no token")
                || low.contains("notoken")) {
            return CODE_NOTOKEN;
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
            h.dayTtsOk = 0;
            h.dayTtsFail = 0;
            // v1153: 跨日时两通道的旧失败记录一并
            // 清——昨天的失败不许在今天借道全成时
            // 还挂在体检失败框里。
            clearTextFail(h, "day-roll");
            clearTtsFail(h, "day-roll");
        }
    }

    /** v1153: 清文本通道的最近失败记录并打回执
     *  行；记录本为空时静默（不打空回执）。只由
     *  「失败已被后续成功证伪」与「跨日滚日」两
     *  处调，失败在成功之后（未恢复）的记录不会
     *  走到这里。 */
    private static void clearTextFail(BorrowHealth h,
            String why) {
        if (h.lastFailAt <= 0
                && (h.lastFailCode == null
                        || h.lastFailCode.isEmpty())) {
            return;
        }
        String code = h.lastFailCode;
        h.lastFailAt = 0;
        h.lastFailCode = "";
        h.lastFailDetail = "";
        try {
            FileLog.i("BorrowHealth cleared text fail"
                    + " reason code=" + code
                    + " why=" + why);
        } catch (Throwable ignored) {
        }
    }

    /** v1153: 清语音通道的最近失败记录（口径同
     *  clearTextFail）。 */
    private static void clearTtsFail(BorrowHealth h,
            String why) {
        if (h.lastTtsFailAt <= 0
                && (h.lastTtsFailCode == null
                        || h.lastTtsFailCode.isEmpty())) {
            return;
        }
        String code = h.lastTtsFailCode;
        h.lastTtsFailAt = 0;
        h.lastTtsFailCode = "";
        h.lastTtsFailDetail = "";
        try {
            FileLog.i("BorrowHealth cleared tts fail"
                    + " reason code=" + code
                    + " why=" + why);
        } catch (Throwable ignored) {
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
                // v1153: 本次成功晚于最近失败 = 那笔
                // 失败已被证伪，清掉记录，免得体检失
                // 败框挂着已恢复的旧原因（如「额度已
                // 用完」在恢复后还摆着）。
                if (h.lastFailAt > 0
                        && h.lastFailAt < h.lastOkAt) {
                    clearTextFail(h, "success-after");
                }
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

    // ------------------------------------------------
    // v1152: 语音分账记账（只由 noteLine 摘
    // 「TTS-LEDGER 」行后调用——写方仍是 NS 本进
    // 程，SystemUI 侧只发日志行、不碰本文件）。
    // countCall=false = 请求没发出去的早退（没证），
    // 只更新最近失败原因、不计调用（文本
    // noteFailReason 同口径）。
    // ------------------------------------------------

    private static void noteTts(Context ctx,
            boolean ok, boolean countCall,
            String code, String detail) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowHealth.class) {
                BorrowHealth h = state(ctx);
                long now = System.currentTimeMillis();
                if (ok) {
                    if (countCall) {
                        rollDay(h);
                        h.dayTtsOk++;
                    }
                    h.lastTtsOkAt = now;
                    // v1153: 同文本口径——语音成功晚
                    // 于最近语音失败即清那笔失败记录。
                    if (h.lastTtsFailAt > 0
                            && h.lastTtsFailAt < now) {
                        clearTtsFail(h,
                                "success-after");
                    }
                } else if (countCall) {
                    rollDay(h);
                    h.dayTtsFail++;
                    h.lastTtsFailAt = now;
                    h.lastTtsFailCode = code == null
                            ? CODE_UNKNOWN : code;
                    h.lastTtsFailDetail =
                            cleanDetail(detail);
                } else {
                    h.lastTtsFailAt = now;
                    h.lastTtsFailCode = code == null
                            ? CODE_UNKNOWN : code;
                    h.lastTtsFailDetail =
                            cleanDetail(detail);
                }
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
            // v1152: 语音借道结果行（VoiceAnnouncer
            // 经同一中继发来）——摘进语音分账。形状：
            // 「TTS-LEDGER ok」/「TTS-LEDGER fail
            // code=<码> detail=<原文>」/「TTS-LEDGER
            // noreq code=<码> detail=<原文>」（noreq
            // = 没证早退、只记原因不计调用）。
            if (msg.startsWith("TTS-LEDGER ")) {
                String rest = msg.substring(
                        "TTS-LEDGER ".length()).trim();
                if (rest.equals("ok")) {
                    noteTts(ctx, true, true, "", "");
                } else if (rest.startsWith("fail ")
                        || rest.startsWith("noreq ")) {
                    boolean count = rest.startsWith(
                            "fail ");
                    String body = rest.substring(
                            rest.indexOf(' ') + 1);
                    String code = CODE_UNKNOWN;
                    String detail = "";
                    int ci = body.indexOf("code=");
                    int di = body.indexOf(" detail=");
                    if (ci >= 0) {
                        int cs = ci + 5;
                        int ce = di >= 0 ? di
                                : body.length();
                        if (ce > cs) {
                            code = body.substring(
                                    cs, ce).trim();
                        }
                    }
                    if (di >= 0) {
                        detail = body.substring(
                                di + 8);
                    }
                    noteTts(ctx, false, count,
                            code, detail);
                }
                return;
            }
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

    /** v1152: 今日语音借道成功数。 */
    public long todayTtsOk() {
        return todayStamp().equals(dayStamp)
                ? dayTtsOk : 0;
    }

    /** v1152: 今日语音借道失败数。 */
    public long todayTtsFail() {
        return todayStamp().equals(dayStamp)
                ? dayTtsFail : 0;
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
                    } else if ("dayTtsOk".equals(k)) {
                        h.dayTtsOk = Long.parseLong(v);
                    } else if ("dayTtsFail".equals(k)) {
                        h.dayTtsFail = Long.parseLong(v);
                    } else if ("lastTtsOkAt".equals(k)) {
                        h.lastTtsOkAt = Long.parseLong(v);
                    } else if ("lastTtsFailAt".equals(k)) {
                        h.lastTtsFailAt = Long.parseLong(v);
                    } else if ("lastTtsFailCode".equals(k)) {
                        h.lastTtsFailCode = v;
                    } else if ("lastTtsFailDetail".equals(k)) {
                        h.lastTtsFailDetail = v;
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
            fw.write("dayTtsOk=" + h.dayTtsOk + "\n");
            fw.write("dayTtsFail=" + h.dayTtsFail + "\n");
            fw.write("lastTtsOkAt=" + h.lastTtsOkAt + "\n");
            fw.write("lastTtsFailAt=" + h.lastTtsFailAt + "\n");
            fw.write("lastTtsFailCode=" + h.lastTtsFailCode
                    + "\n");
            fw.write("lastTtsFailDetail="
                    + h.lastTtsFailDetail + "\n");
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
                    dw.write("dayTtsOk=" + h.dayTtsOk
                            + "\n");
                    dw.write("dayTtsFail=" + h.dayTtsFail
                            + "\n");
                    dw.write("lastTtsOkAt=" + h.lastTtsOkAt
                            + "\n");
                    dw.write("lastTtsFailAt="
                            + h.lastTtsFailAt + "\n");
                    dw.write("lastTtsFailCode="
                            + h.lastTtsFailCode + "\n");
                    dw.write("lastTtsFailDetail="
                            + h.lastTtsFailDetail + "\n");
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
