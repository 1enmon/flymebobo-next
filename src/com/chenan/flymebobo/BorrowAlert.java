package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * v1061: 借道异常主动提醒（预览 borrow-alert-preview
 * 定稿，wei 点选 2.5.9 四件之二）——借道体检的延伸：
 * 证临期/过期、借道断开、连续失败被检出时，呼吸灯
 * 琥珀双闪一轮（约 10 秒）+ 面板顶部留一行告知条，
 * 恢复后自动撤，不再等摘要失效才被发现。
 *
 * 同源纪律：判定只读 BorrowHealth 那一本账（证余量
 * 的回落口径与 MainActivity 体检页一致——簿里
 * tokenExp 优先、没有才回落 BizTokenStore），本类
 * 不发任何请求、不耗借道额度。
 *
 * 分工：评估在 App 进程本类——NS 每次给体检簿记账
 * 都经 BorrowHealth.writeFile，本类挂在那里的钩子
 * （afterLedger）顺手重评；MainActivity 的体检刷新
 * 总口与「立即体检」收尾也调 evaluate。边沿判定与
 * 防扰记账（同一异常 24 小时最多闪 2 轮、临期每张
 * 证只闪 1 轮、点开看过体检详情后降为只留条、断开
 * 要连续 2 次失败证据才算、连败串计数）落本类自有
 * 小账 borrow_alert.txt，本类是唯一写方。结论经
 * NotificationService.ACTION_BORROW_ALERT 广播给
 * SystemUI，BubbleWindow 只管显示（告知条 + 闪）；
 * 闪的本地门（免打扰全停 / 场景中只留条出场补闪 /
 * 夜间只留条 / 音乐流转不插队 / 锁屏等解锁）在
 * BubbleWindow 侧判。
 *
 * 预览待定点取的推荐默认（wei 未逐项答，回报里已
 * 列明）：临期阈值剩 3 天（与体检页 tokenWarn 的
 * daysLeft<3 同口径）；异常闪固定琥珀色、只换节
 * 奏；夜间默认只留条不闪（另有「夜间也闪灯」开
 * 关，默认关）；告知条只留面板，不同步主页体检
 * 摘要卡。
 */
public final class BorrowAlert {

    // 异常级别（红条取最重的一个）。
    public static final int LV_NONE = 0;
    public static final int LV_EXPIRING = 1;
    public static final int LV_FAILING = 2;
    public static final int LV_DOWN = 3;
    public static final int LV_EXPIRED = 4;

    private static final String FILE_NAME =
            "borrow_alert.txt";
    private static final long DAY_MS = 86400000L;
    // 临期阈值：剩余 ≤3 天（按秒判，与体检页
    // daysLeft=floor(margin/86400)<3 等价）。
    private static final long EXPIRING_SEC = 3L * 86400L;

    // ---- 防扰记账（borrow_alert.txt，本类唯一写方）
    String curKey = "";      // 当前对外告警键 red|expDays
    String seenKey = "";     // 已看过体检详情的键（降为只留条）
    long flashWindowStart;   // 红条 24h 闪轮计数窗起点
    int flashRounds;         // 窗内红条已闪轮数（上限 2）
    long expFlashedExp;      // 已闪过临期的证 exp（每证只闪 1 轮）
    long downEpisode;        // 断开确认所依据的失败证据时刻
    int downCount;           // 断开连续确认次数（≥2 才算断）
    int failStreak;          // 最近连败串长
    String streakDay = "";   // 连串所属日期
    long lastDayOk;          // 上次评估时的今日成功数
    long lastDayFail;        // 上次评估时的今日失败数
    String sentSig = "";     // 上次广播的显示签名（没变不重发）

    private BorrowAlert() {
    }

    private static BorrowAlert state;

    private static synchronized BorrowAlert state(
            Context ctx) {
        if (state == null) {
            state = readFile(ctx);
        }
        return state;
    }

    // ------------------------------------------------
    // 评估总口（全部 fail-open：异常只吞，绝不冒泡
    // 回记账/刷新主链）。
    // ------------------------------------------------

    /** BorrowHealth.writeFile 钩子：账一变就重评。 */
    public static void afterLedger(Context ctx) {
        evaluate(ctx);
    }

    public static void evaluate(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowAlert.class) {
                evaluateInner(ctx);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void evaluateInner(Context ctx) {
        BorrowAlert st = state(ctx);
        long now = System.currentTimeMillis();
        SharedPreferences fp = ctx.getSharedPreferences(
                "flymebobo_features", Context.MODE_PRIVATE);
        boolean on = fp.getBoolean("borrowAlert", true);
        BorrowHealth h = BorrowHealth.read(ctx);

        // ---- 证余量（与体检页同口径：tokenExp 优
        // 先、BizTokenStore 回落） ----
        boolean marginKnown = false;
        long marginSec = 0;
        long expSec = 0;
        if (h.tokenExp > 0) {
            expSec = h.tokenExp;
            marginSec = expSec - now / 1000;
            marginKnown = true;
        } else {
            try {
                String[] tk = BizTokenStore.load(ctx);
                if (tk != null) {
                    long e = Long.parseLong(tk[1].trim());
                    long m = BizTokenStore.marginSec(
                            e, now / 1000);
                    if (m != Long.MAX_VALUE) {
                        marginKnown = true;
                        marginSec = m;
                        expSec = e;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // ---- 条件判定（只读账，不发请求） ----
        boolean failCurrent = h.lastFailAt > 0
                && h.lastFailAt > h.lastOkAt;
        boolean expired = (marginKnown && marginSec <= 0)
                || (failCurrent && BorrowHealth.CODE_TOKEN
                        .equals(h.lastFailCode));
        int expDays = -1;
        if (marginKnown && marginSec > 0
                && marginSec <= EXPIRING_SEC) {
            expDays = (int) (marginSec / 86400L);
        }
        // 断开：唤醒失败证据（最近唤醒判失败、或最近
        // 失败原因就是唤醒）且未被后来的成功盖过；
        // 每换一个新的失败证据时刻计一次确认，连续
        // 2 次才算断（预览：隔一次重试再确认，防误报）。
        boolean wakeFail = (h.wakeAt > 0 && !h.wakeOk
                && h.wakeAt > h.lastOkAt)
                || (failCurrent && BorrowHealth.CODE_WAKE
                        .equals(h.lastFailCode));
        if (!wakeFail) {
            st.downCount = 0;
            st.downEpisode = 0;
        } else {
            long episode = Math.max(h.wakeAt, h.lastFailAt);
            if (episode != st.downEpisode) {
                st.downEpisode = episode;
                st.downCount++;
            }
        }
        boolean down = wakeFail && st.downCount >= 2;
        // 连败串：今日计数增量 + 成败时序合成（成功
        // 一来串清零；失败增量逐笔累进串里）。
        String today = new SimpleDateFormat("yyyy-MM-dd",
                Locale.ROOT).format(new Date(now));
        if (!today.equals(st.streakDay)) {
            st.streakDay = today;
            st.failStreak = 0;
            st.lastDayOk = 0;
            st.lastDayFail = 0;
        }
        long dOk = h.todayOk();
        long dFail = h.todayFail();
        if (h.lastOkAt >= h.lastFailAt) {
            st.failStreak = 0;
        } else if (dFail > st.lastDayFail) {
            st.failStreak += (int) (dFail - st.lastDayFail);
        }
        st.lastDayOk = dOk;
        st.lastDayFail = dFail;
        boolean failing = dFail >= 5 && st.failStreak >= 3
                && failCurrent;

        int red = LV_NONE;
        if (expired) {
            red = LV_EXPIRED;
        } else if (down) {
            red = LV_DOWN;
        } else if (failing) {
            red = LV_FAILING;
        }
        // 已过期就不再单挂临期条（过期条已覆盖）。
        int exp = (red == LV_EXPIRED) ? -1 : expDays;

        String key = red + "|" + exp;
        boolean keyChanged = !key.equals(st.curKey);

        // ---- 文案（与体检同源：显示侧照单全收） ----
        String redTitle = "";
        String redSub = "";
        if (red == LV_EXPIRED) {
            redTitle = "借道已断开（证已过期）";
            redSub = timeHM(h.lastFailAt > 0
                    ? h.lastFailAt : now)
                    + " 起借道出问题："
                    + (marginKnown && marginSec <= 0
                            ? "证已过期"
                            : reasonPhrase(h.lastFailCode))
                    + "。" + fallbackPhrase(ctx);
        } else if (red == LV_DOWN) {
            redTitle = "借道已断开";
            redSub = "唤醒 Aicy 连续失败，借道暂时借不上。"
                    + fallbackPhrase(ctx);
        } else if (red == LV_FAILING) {
            redTitle = "借道连续失败";
            redSub = "今天借道已失败 " + dFail
                    + " 次，最近几次都没借上。"
                    + fallbackPhrase(ctx);
        }
        String expTitle = "";
        String expSub = "";
        if (exp >= 0) {
            expTitle = exp >= 1
                    ? "借道证还剩 " + exp + " 天，快过期了"
                    : "借道证今天内到期";
            expSub = "过期后摘要/打标会回退到自带 Key；"
                    + "打开一次 Aicy 通常就能续上。";
            if (dOk > 0 && !failCurrent) {
                expSub += "今天借道还正常。";
            }
        }

        // ---- 闪的资格（边沿触发 + 防扰账） ----
        boolean flash = false;
        if (on && keyChanged
                && (red != LV_NONE || exp >= 0)
                && !key.equals(st.seenKey)) {
            if (now - st.flashWindowStart > DAY_MS) {
                st.flashWindowStart = now;
                st.flashRounds = 0;
            }
            if (red != LV_NONE) {
                if (st.flashRounds < 2) {
                    flash = true;
                    st.flashRounds++;
                }
            } else if (expSec > 0
                    && expSec != st.expFlashedExp) {
                // 临期：每张证只闪一轮，不重复催。
                flash = true;
                st.expFlashedExp = expSec;
            }
        }
        if (keyChanged) {
            FileLog.i("BorrowAlert edge key=" + key
                    + " red=" + red + " exp=" + exp
                    + " flash=" + flash);
            if (red == LV_NONE && exp < 0) {
                FileLog.i("BorrowAlert clear");
                // 恢复后旧「已看过」作废，下次再犯
                // 重新按新边沿走。
                st.seenKey = "";
            }
        }
        st.curKey = key;
        writeFile(ctx, st);

        // ---- 广播结论给 SystemUI（显示没变不重发，
        // 带闪的必发） ----
        int outRed = on ? red : LV_NONE;
        int outExp = on ? exp : -1;
        String sig = outRed + "|" + outExp + "|"
                + (outRed != LV_NONE ? redTitle : "")
                + "|" + (outExp >= 0 ? expTitle : "")
                + "|" + flash;
        if (flash || !sig.equals(st.sentSig)) {
            st.sentSig = sig;
            writeFile(ctx, st);
            Intent i = new Intent(
                    NotificationService.ACTION_BORROW_ALERT);
            i.setPackage("com.android.systemui");
            i.putExtra("red", outRed);
            i.putExtra("redTitle", redTitle);
            i.putExtra("redSub", redSub);
            i.putExtra("expDays", outExp);
            i.putExtra("expTitle", expTitle);
            i.putExtra("expSub", expSub);
            i.putExtra("flash", flash);
            i.putExtra("key", key);
            try {
                ctx.sendBroadcast(i);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 点开看过体检详情（主页摘要卡/面板告知条跳转
     *  与「立即体检」都经 jumpToHealthDetail）：当前
     *  异常降为只留条、不再闪；状态本身不变，告知条
     *  照留到恢复。 */
    public static void markSeen(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            synchronized (BorrowAlert.class) {
                BorrowAlert st = state(ctx);
                if (st.curKey == null
                        || st.curKey.isEmpty()
                        || "0|-1".equals(st.curKey)
                        || st.curKey.equals(st.seenKey)) {
                    return;
                }
                st.seenKey = st.curKey;
                writeFile(ctx, st);
                FileLog.i("BorrowAlert seen key="
                        + st.seenKey);
                // 强制重发一遍当前状态（flash=false），
                // 让 SystemUI 把待闪撤掉。
                st.sentSig = "";
                writeFile(ctx, st);
            }
            evaluate(ctx);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------
    // 文案小件
    // ------------------------------------------------

    private static String timeHM(long ms) {
        return new SimpleDateFormat("HH:mm",
                Locale.CHINA).format(new Date(ms));
    }

    private static String reasonPhrase(String code) {
        if (BorrowHealth.CODE_TOKEN.equals(code)) {
            return "证已失效";
        }
        if (BorrowHealth.CODE_ACCOUNT.equals(code)) {
            return "账号未就绪";
        }
        if (BorrowHealth.CODE_NOCLIENT.equals(code)) {
            return "借道组件未就绪";
        }
        if (BorrowHealth.CODE_WAKE.equals(code)) {
            return "唤醒 Aicy 失败";
        }
        if (BorrowHealth.CODE_DNS.equals(code)) {
            return "网络解析失败";
        }
        if (BorrowHealth.CODE_TIMEOUT.equals(code)) {
            return "借道无响应";
        }
        if (BorrowHealth.CODE_QUOTA.equals(code)) {
            return "今日额度已用完";
        }
        if (BorrowHealth.CODE_ANCHOR.equals(code)) {
            return "借道组件异常";
        }
        if (BorrowHealth.CODE_HTTP.equals(code)) {
            return "借道请求失败";
        }
        return "原因未知";
    }

    /** 回退话术：有没有自带 Key 顶着，说实话。 */
    private static String fallbackPhrase(Context ctx) {
        try {
            SharedPreferences aiP = ctx.getSharedPreferences(
                    "flymebobo_ai", Context.MODE_PRIVATE);
            String k = aiP.getString("aiKey", "");
            String b = aiP.getString("aiBase", "");
            String m = aiP.getString("aiModel", "");
            boolean configured = k != null
                    && !k.trim().isEmpty()
                    && b != null && !b.trim().isEmpty()
                    && m != null && !m.trim().isEmpty();
            if (configured) {
                return "AI 已自动回退自带 Key 在顶着。"
                        + "点开看怎么恢复。";
            }
        } catch (Throwable ignored) {
        }
        return "还没配自带 Key，摘要/打标会暂停。"
                + "点开看怎么恢复。";
    }

    // ------------------------------------------------
    // 小账落盘（与 BorrowHealth 同款：临时文件 +
    // rename，失败回落直写；全部 fail-open）。
    // ------------------------------------------------

    private static BorrowAlert readFile(Context ctx) {
        BorrowAlert s = new BorrowAlert();
        if (ctx == null) {
            return s;
        }
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (!f.isFile()) {
            return s;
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
                    if ("curKey".equals(k)) {
                        s.curKey = v;
                    } else if ("seenKey".equals(k)) {
                        s.seenKey = v;
                    } else if ("flashWindowStart".equals(k)) {
                        s.flashWindowStart =
                                Long.parseLong(v);
                    } else if ("flashRounds".equals(k)) {
                        s.flashRounds =
                                Integer.parseInt(v);
                    } else if ("expFlashedExp".equals(k)) {
                        s.expFlashedExp =
                                Long.parseLong(v);
                    } else if ("downEpisode".equals(k)) {
                        s.downEpisode = Long.parseLong(v);
                    } else if ("downCount".equals(k)) {
                        s.downCount = Integer.parseInt(v);
                    } else if ("failStreak".equals(k)) {
                        s.failStreak =
                                Integer.parseInt(v);
                    } else if ("streakDay".equals(k)) {
                        s.streakDay = v;
                    } else if ("lastDayOk".equals(k)) {
                        s.lastDayOk = Long.parseLong(v);
                    } else if ("lastDayFail".equals(k)) {
                        s.lastDayFail = Long.parseLong(v);
                    } else if ("sentSig".equals(k)) {
                        s.sentSig = v;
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
        return s;
    }

    private static void writeFile(Context ctx,
            BorrowAlert s) {
        try {
            StringBuilder b = new StringBuilder();
            b.append("curKey=").append(s.curKey)
                    .append('\n');
            b.append("seenKey=").append(s.seenKey)
                    .append('\n');
            b.append("flashWindowStart=")
                    .append(s.flashWindowStart).append('\n');
            b.append("flashRounds=").append(s.flashRounds)
                    .append('\n');
            b.append("expFlashedExp=")
                    .append(s.expFlashedExp).append('\n');
            b.append("downEpisode=").append(s.downEpisode)
                    .append('\n');
            b.append("downCount=").append(s.downCount)
                    .append('\n');
            b.append("failStreak=").append(s.failStreak)
                    .append('\n');
            b.append("streakDay=").append(s.streakDay)
                    .append('\n');
            b.append("lastDayOk=").append(s.lastDayOk)
                    .append('\n');
            b.append("lastDayFail=").append(s.lastDayFail)
                    .append('\n');
            b.append("sentSig=").append(s.sentSig)
                    .append('\n');
            String body = b.toString();
            File dir = ctx.getFilesDir();
            File tmp = new File(dir, FILE_NAME + ".tmp");
            File dst = new File(dir, FILE_NAME);
            FileWriter fw = new FileWriter(tmp);
            try {
                fw.write(body);
                fw.flush();
            } finally {
                fw.close();
            }
            if (!tmp.renameTo(dst)) {
                FileWriter dw = new FileWriter(dst);
                try {
                    dw.write(body);
                } finally {
                    dw.close();
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
