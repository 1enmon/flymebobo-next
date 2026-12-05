package com.chenan.flymebobo;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * flymebobo v1025 — 收纳建议（预览 store-suggest-
 * preview 定稿，wei 点头）。
 *
 * 口径（wei 定死）：本地记每个应用近 7 天的态度
 * 账（到达/点开/划掉，账本在 PowerStats 的按应
 * 用三账里、与排行榜共用一份数据）；某应用近
 * 7 天到达 ≥10 条、点开率（点开/到达）&lt;10%、
 * 当前还不是收纳档、且从未提过、未被拒——生成
 * 建议。落点两个：轻气泡面板里贴该应用通知的
 * 建议行（一提为限）+ 应用规则页行尾角标（同
 * 一建议的安静落点）。纯本地、不经 AI、不出手机。
 *
 * 已提/免提的语义（按预览「提过即不再提」）：
 * · asked（已提）：面板建议行真展示过、或用户
 *   把该应用设成收纳（建议的目的已达成）时落
 *   账；落账后两处都不再出现该应用的建议——
 *   用户日后把应用从收纳改回跟随，也不再提。
 * · ban（免提）：面板行点「不用了」落账，永久
 *   不再提（与 asked 分开存，语义一个是「提过」
 *   一个是「别提了」，效果都是不再出现）。
 * 角标本身不落 asked：它只是设置里的安静落点，
 * 展示条件 = 在候选名单里且不在 asked/ban 里；
 * 面板行展示过（asked 落账）后角标随之消失。
 *
 * 状态文件 store_suggest.txt（asked=...;ban=...
 * 一行），落在 PowerStats 同款三候选目录里：
 * 写方只有 App 进程（NS 收面板广播后落、规则
 * 页直接落），逐处都试写一份（FileLog 多路同
 * 法，防某处后来不可写时读到旧账）；读侧（Sys-
 * temUI 面板 / 规则页）扫三处取第一份读到的。
 * 全程 fail-open：状态读不到就当没提过、写不进
 * 就下次再说，绝不挡主链。
 *
 * 评估节流：每天最多评估一次——进程内静态缓存
 * （日+名单）；名单非空才缓存（空名单不缓存，
 * 下次顺带事件再算，让当天攒够数的应用还能赶
 * 上，不另起定时器）。评估触发点：面板打开
 * （BubbleWindow 顺带算）、规则页加载名单时。
 */
public final class StoreSuggest {

    /** 面板 → NS：建议行已展示，记已提。 */
    public static final String ACTION_ASKED =
            "com.chenan.flymebobo.STORE_SUGGEST_ASKED";
    /** 面板 → NS：用户点了「不用了」，记免提。 */
    public static final String ACTION_BAN =
            "com.chenan.flymebobo.STORE_SUGGEST_BAN";

    public static final String EXTRA_PKG = "pkg";

    private static final String FILE_NAME =
            "store_suggest.txt";

    /** 判定阈值（预览定稿）：近 7 天到达下限。 */
    public static final int MIN_ARRIVED = 10;

    /** 模块自身不给自己提建议。 */
    private static final String SELF_PKG =
            "com.chenan.flymebobo";

    private StoreSuggest() {
    }

    // ================= 状态 =================

    public static final class State {
        public final java.util.Set<String> asked =
                new java.util.HashSet<String>();
        public final java.util.Set<String> ban =
                new java.util.HashSet<String>();
    }

    /** 候选目录（与 PowerStats.storeDirs 同列同
     *  序——账文件一家亲，读侧按这个序取第一份）。 */
    private static String[] storeDirs() {
        return new String[]{
                SettingsStore.DIR_PUBLIC,
                SettingsStore.EXT_DIR,
                "/data/local/tmp",
        };
    }

    private static void logI(String msg) {
        try {
            FileLog.i(msg);
        } catch (Throwable ignored) {
        }
    }

    /** 读状态（任何进程可调，纯文件 IO）：三处扫，
     *  第一份读到的为准；全无/全败返回空状态。 */
    public static State readState() {
        State st = new State();
        for (String d : storeDirs()) {
            try {
                File f = new File(d, FILE_NAME);
                if (!f.isFile()) {
                    continue;
                }
                String text = readAllText(f);
                if (text == null) {
                    continue;
                }
                for (String part
                        : text.trim().split("[;\\n]")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String k = part.substring(0, eq)
                            .trim();
                    String raw = part.substring(eq + 1)
                            .trim();
                    java.util.Set<String> dst =
                            "asked".equals(k) ? st.asked
                                    : "ban".equals(k)
                                            ? st.ban
                                            : null;
                    if (dst == null) {
                        continue;
                    }
                    for (String p : raw.split(",")) {
                        String pp = p.trim();
                        if (!pp.isEmpty()) {
                            dst.add(pp);
                        }
                    }
                }
                return st;
            } catch (Throwable ignored) {
                // 这一处读不到换下一处。
            }
        }
        return st;
    }

    /** 写状态（只应在 App 进程调）：逐处 tmp+
     *  rename 都写一份，某处写不进不连累别处。 */
    private static void writeState(State st) {
        StringBuilder sb = new StringBuilder();
        sb.append("asked=")
                .append(joinSorted(st.asked))
                .append(";ban=")
                .append(joinSorted(st.ban))
                .append('\n');
        byte[] bytes;
        try {
            bytes = sb.toString().getBytes("UTF-8");
        } catch (Throwable t) {
            return;
        }
        for (String d : storeDirs()) {
            try {
                File dir = new File(d);
                if (!dir.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                File tmp = new File(dir,
                        FILE_NAME + ".tmp");
                FileOutputStream out =
                        new FileOutputStream(tmp);
                try {
                    out.write(bytes);
                    out.getFD().sync();
                } finally {
                    out.close();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(new File(dir, FILE_NAME));
            } catch (Throwable ignored) {
                // 这一处写不进换下一处。
            }
        }
    }

    private static String joinSorted(
            java.util.Set<String> set) {
        java.util.List<String> list =
                new java.util.ArrayList<String>(set);
        java.util.Collections.sort(list);
        StringBuilder sb = new StringBuilder();
        for (String p : list) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(p);
        }
        return sb.toString();
    }

    private static String readAllText(File f)
            throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    // ================= 落账（App 进程） =================

    /** 记已提（面板行展示过 / 该应用被设成收纳时
     *  调）。已在账上就静默返回，不重复写盘。 */
    public static void markAsked(Context ctx,
            String pkg) {
        mutate(pkg, true);
    }

    /** 记免提（面板行点「不用了」时调）。 */
    public static void markBan(Context ctx,
            String pkg) {
        mutate(pkg, false);
    }

    private static synchronized void mutate(
            String pkg, boolean asked) {
        if (pkg == null || pkg.isEmpty()) {
            return;
        }
        try {
            State st = readState();
            boolean changed = asked
                    ? st.asked.add(pkg)
                    : st.ban.add(pkg);
            if (changed) {
                writeState(st);
                logI("StoreSuggest "
                        + (asked ? "asked" : "ban")
                        + " pkg=" + pkg);
            }
        } catch (Throwable t) {
            try {
                FileLog.i("StoreSuggest mutate err "
                        + t);
            } catch (Throwable ignored) {
            }
        }
    }

    // ================= 评估 =================

    /** 规则查询口：两个调用方进程各喂各的实现
     *  （SystemUI 喂 AppRules.modeFor、规则页喂
     *  readAll+默认条目回退），判定逻辑只此一份。 */
    public interface ModeLookup {
        int modeFor(String pkg);
    }

    private static String cacheDay;
    private static java.util.List<String> cacheList;

    private static String todayStr() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date());
    }

    /** 候选名单（点开率从低到高、同率到达多的在
     *  前）：进程内按日缓存，非空才缓存（见类头
     *  注）。名单已按 asked/ban 过滤过一次，调用
     *  方展示前仍要用最新状态复核（asked/ban 可
     *  能在缓存后变化）。 */
    public static synchronized java.util.List<String>
            candidates(ModeLookup lookup) {
        String today = todayStr();
        if (cacheList != null
                && today.equals(cacheDay)) {
            return cacheList;
        }
        java.util.List<String> out = compute(lookup);
        if (!out.isEmpty()) {
            cacheDay = today;
            cacheList = out;
        }
        return out;
    }

    /** 真评估：近 7 天（含今日）三账聚合 → 逐条
     *  按口径筛。纯读文件 + 规则查询，fail-open
     *  返回空名单。 */
    public static java.util.List<String> compute(
            ModeLookup lookup) {
        java.util.List<String> out =
                new java.util.ArrayList<String>();
        try {
            PowerStats.Snapshot[] days =
                    PowerStats.readLast7Days(
                            new String[7]);
            PowerStats.Snapshot sum =
                    new PowerStats.Snapshot();
            for (PowerStats.Snapshot s : days) {
                if (s != null) {
                    sum.add(s);
                }
            }
            State st = readState();
            final java.util.Map<String, Long> arrived =
                    sum.apps;
            final java.util.Map<String, Long> opened =
                    sum.appOpened;
            java.util.List<String> pkgs =
                    new java.util.ArrayList<String>(
                            arrived.keySet());
            for (String pkg : pkgs) {
                Long aL = arrived.get(pkg);
                long a = aL == null ? 0L : aL;
                if (a < MIN_ARRIVED) {
                    continue;
                }
                if (SELF_PKG.equals(pkg)
                        || "android".equals(pkg)) {
                    continue;
                }
                if (st.asked.contains(pkg)
                        || st.ban.contains(pkg)) {
                    continue;
                }
                Long oL = opened.get(pkg);
                long o = oL == null ? 0L : oL;
                // 点开率 <10% ⟺ 点开*10 < 到达
                // （整数口径，严格小于）。
                if (o * 10L >= a) {
                    continue;
                }
                int mode = lookup == null
                        ? AppRules.DEFAULT
                        : lookup.modeFor(pkg);
                // 只给还在照常弹的应用提（跟随/
                // 显式弹出）；已收纳/永不弹的不提。
                if (mode != AppRules.DEFAULT
                        && mode != AppRules.POP) {
                    continue;
                }
                out.add(pkg);
            }
            java.util.Collections.sort(out,
                    new java.util.Comparator<String>() {
                        @Override
                        public int compare(String p1,
                                String p2) {
                            long a1 = val(arrived, p1);
                            long a2 = val(arrived, p2);
                            long o1 = val(opened, p1);
                            long o2 = val(opened, p2);
                            // 点开率 = o/a，交叉相乘
                            // 比大小免浮点。
                            long l = o1 * a2;
                            long r = o2 * a1;
                            if (l != r) {
                                return l < r ? -1 : 1;
                            }
                            if (a1 != a2) {
                                return a1 > a2 ? -1 : 1;
                            }
                            return p1.compareTo(p2);
                        }

                        private long val(
                                java.util.Map<String, Long> m,
                                String k) {
                            Long v = m.get(k);
                            return v == null ? 0L : v;
                        }
                    });
        } catch (Throwable t) {
            try {
                FileLog.i("StoreSuggest compute err "
                        + t);
            } catch (Throwable ignored) {
            }
            out.clear();
        }
        return out;
    }

    /** 面板用：挑当前该提的那一个（候选名单第一
     *  个不在最新 asked/ban 里的）。无则 null。 */
    public static String firstCandidate(
            ModeLookup lookup) {
        try {
            java.util.List<String> list =
                    candidates(lookup);
            if (list.isEmpty()) {
                return null;
            }
            State st = readState();
            for (String pkg : list) {
                if (!st.asked.contains(pkg)
                        && !st.ban.contains(pkg)) {
                    return pkg;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 规则页角标用：该应用现在是否挂着建议
     *  （在候选名单里、且不在 asked/ban 里）。 */
    public static boolean badgeFor(String pkg,
            ModeLookup lookup) {
        if (pkg == null) {
            return false;
        }
        try {
            State st = readState();
            if (st.asked.contains(pkg)
                    || st.ban.contains(pkg)) {
                return false;
            }
            return candidates(lookup).contains(pkg);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
