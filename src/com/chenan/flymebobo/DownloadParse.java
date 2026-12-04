package com.chenan.flymebobo;

import android.app.Notification;
import android.os.Bundle;
import android.widget.RemoteViews;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v986(P1): 下载「解析」唯一实现——纯静态函数类，NS
 * 与 SystemUI 钩子共用一份（同 KeepDecision 的既有
 * 模式）。此前解析簇散在 NotificationService 里（五
 * 个函数、正则全部调用时现编译、无输入上限、无缓存，
 * 且 normalizeDownload 的剥前缀循环漏写推进、标题以
 * 「正在下载/下载/正在安装/安装」开头即主线程死循环
 * ——2026-12-03 晚 NS 假死的根因）。本类四件套：
 *
 * ① 全部正则改静态预编译常量（旧实现单帧约 8–12 次
 *    Pattern.compile）。
 * ② 入口先把标题/正文截断到 512 字符再进任何扫描，
 *    单帧成本有界。
 * ③ normalize 单趟直写：前缀剥离是一次 if/else 链，
 *    没有循环——死循环不是被修好，是结构上不存在。
 * ④ 按通知 key 缓存上一帧的文本解析成品（标题/正文
 *    哈希未变即复用），未变帧只重算进度数字。
 *
 * 本类不得引用 DownloadSignal / DownloadTracker /
 * 任何 UI 类（重构规矩：依赖单向，纯函数层不反调）。
 */
public final class DownloadParse {

    private DownloadParse() {
    }

    /** 输入上限：标题/正文先截到 512 字符再解析。 */
    public static final int TEXT_CAP = 512;

    // ---- 静态预编译正则（旧实现全部调用时现编译） ----
    private static final Pattern PAT_SIZE_PAIR = Pattern.compile(
            "([0-9]+(?:\\.[0-9]+)?\\s*[KMGT]B?)\\s*/\\s*"
                    + "([0-9]+(?:\\.[0-9]+)?\\s*[KMGT]B?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_SPEED = Pattern.compile(
            "([0-9]+(?:\\.[0-9]+)?)\\s*([KMGT]?B)/s",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_ETA = Pattern.compile(
            "(?:剩余时间|还剩)\\s*([0-9]+)\\s*秒");
    private static final Pattern PAT_PERCENT = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*%");
    private static final Pattern PAT_PERCENT_PAIR = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:MB|KB|GB|B)?\\s*/\\s*"
                    + "(\\d+(?:\\.\\d+)?)\\s*(?:MB|KB|GB|B)?");
    private static final Pattern PAT_SUFFIX_GB = Pattern.compile("(GB|G)$");
    private static final Pattern PAT_SUFFIX_MB = Pattern.compile("(MB|M)$");
    private static final Pattern PAT_SUFFIX_KB = Pattern.compile("(KB|K)$");
    private static final Pattern PAT_TRAILING_PCT = Pattern.compile("\\s+[0-9]+%$");

    public static String cap(String s) {
        return (s != null && s.length() > TEXT_CAP)
                ? s.substring(0, TEXT_CAP) : s;
    }

    // ================= 文本帧缓存（按 key） =================

    /** 一帧里全部「由文本决定」的解析成品。 */
    public static final class TextFrame {
        public final long[] downloadedTotal;
        public final long speed;
        public final long eta;
        /** 只由文案得出的百分比（百分号 / 大小对），-1 为无。 */
        public final int textPct;
        /** 文案信号命中种类数（大小对计 2，其余各 1）。 */
        public final int textHits;

        TextFrame(long[] downloadedTotal, long speed, long eta,
                int textPct, int textHits) {
            this.downloadedTotal = downloadedTotal;
            this.speed = speed;
            this.eta = eta;
            this.textPct = textPct;
            this.textHits = textHits;
        }
    }

    private static final int CACHE_MAX = 16;

    /** key -> {titleHash, textHash, infoHash, subHash, TextFrame} */
    private static final LinkedHashMap<String, Object[]> TEXT_CACHE =
            new LinkedHashMap<String, Object[]>(CACHE_MAX, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Object[]> eldest) {
                    return size() > CACHE_MAX;
                }
            };

    /**
     * 取一帧的文本解析成品：同 key 且标题/正文/infoText/
     * subText 哈希全未变时直接复用上一帧（下载高频投递
     * 里标题与大部分文案是不变的，变的只是进度数字——
     * 进度数字走 readPct 每帧现算，不在本缓存内）。
     * key 为 null 时不缓存、直接算。
     */
    public static TextFrame textFrame(String key, String title,
            String text, String infoText, String subText) {
        title = cap(title);
        text = cap(text);
        infoText = cap(infoText);
        subText = cap(subText);
        if (key != null) {
            int th = title == null ? 0 : title.hashCode();
            int xh = text == null ? 0 : text.hashCode();
            int ih = infoText == null ? 0 : infoText.hashCode();
            int sh = subText == null ? 0 : subText.hashCode();
            synchronized (TEXT_CACHE) {
                Object[] hit = TEXT_CACHE.get(key);
                if (hit != null
                        && (Integer) hit[0] == th
                        && (Integer) hit[1] == xh
                        && (Integer) hit[2] == ih
                        && (Integer) hit[3] == sh) {
                    return (TextFrame) hit[4];
                }
            }
            TextFrame frame = computeTextFrame(title, text,
                    infoText, subText);
            synchronized (TEXT_CACHE) {
                TEXT_CACHE.put(key, new Object[]{th, xh, ih, sh, frame});
            }
            return frame;
        }
        return computeTextFrame(title, text, infoText, subText);
    }

    private static TextFrame computeTextFrame(String title, String text,
            String infoText, String subText) {
        long[] total = parseDownloadedTotal(text, infoText);
        if (total == null) {
            total = parseDownloadedTotal(title, null);
        }
        return new TextFrame(total, parseSpeed(text),
                parseEta(text, subText), textPct(title, text),
                textHits(title, text));
    }

    // ================= 百分比 =================

    /**
     * 融合百分比（旧 NotificationService.readDownloadPct
     * 的原样口径）：extras 进度 → RemoteViews 进度 →
     * 正文/标题百分号 → 标题/正文大小对，取最大，封顶
     * 100；全无返回 -1。
     */
    public static int readPct(Notification notification,
            String title, String text) {
        if (notification == null) {
            return -1;
        }
        title = cap(title);
        text = cap(text);
        int pct = -1;
        Bundle bundle = notification.extras;
        if (bundle != null) {
            int cur = bundle.getInt("android.progress", 0);
            int max = bundle.getInt("android.progressMax", 0);
            if (max > 0) {
                pct = (cur * 100) / max;
            }
        }
        int[] rv = remoteViewsProgress(notification);
        if (rv != null && rv[1] > 0) {
            int rvp = (rv[0] * 100) / rv[1];
            if (rvp > pct) {
                pct = rvp;
            }
        }
        int tp = percentIn(text);
        if (tp < 0) {
            tp = percentIn(title);
        }
        if (tp > pct) {
            pct = tp;
        }
        if (pct < 0) {
            pct = sizePairPct(title);
        }
        if (pct < 0) {
            pct = sizePairPct(text);
        }
        if (pct < 0) {
            return -1;
        }
        return pct > 100 ? 100 : pct;
    }

    /** 只由文案得出的百分比（百分号优先、大小对兜底）。 */
    public static int textPct(String title, String text) {
        title = cap(title);
        text = cap(text);
        int tp = percentIn(text);
        if (tp < 0) {
            tp = percentIn(title);
        }
        int sp = sizePairPct(title);
        if (sp < 0) {
            sp = sizePairPct(text);
        }
        return Math.max(tp, sp);
    }

    /**
     * 文案信号命中计数（供 DownloadSignal 的三级信号
     * 分组判定）：大小对自带「已下载/总量」两个量、计
     * 2；百分号、速度、剩余时间各计 1。>=2 视为文案
     * 信号成组。
     */
    public static int textHits(String title, String text) {
        title = cap(title);
        text = cap(text);
        int hits = 0;
        if (sizePairPct(title) >= 0 || sizePairPct(text) >= 0) {
            hits += 2;
        }
        if (percentIn(title) >= 0 || percentIn(text) >= 0) {
            hits += 1;
        }
        if (parseSpeed(text) >= 0 || parseSpeed(title) >= 0) {
            hits += 1;
        }
        if (hasEtaText(title) || hasEtaText(text)) {
            hits += 1;
        }
        return hits;
    }

    private static boolean hasEtaText(String s) {
        return s != null && PAT_ETA.matcher(s).find();
    }

    /** 百分号百分比；无百分号时退到「数字/数字」松对。 */
    private static int percentIn(String s) {
        if (s == null || s.isEmpty()) {
            return -1;
        }
        try {
            Matcher m = PAT_PERCENT.matcher(s);
            if (m.find()) {
                float f = Float.parseFloat(m.group(1));
                if (f >= 0.0f && f <= 100.0f) {
                    return Math.round(f);
                }
            }
            Matcher m2 = PAT_PERCENT_PAIR.matcher(s);
            if (!m2.find()) {
                return -1;
            }
            float a = Float.parseFloat(m2.group(1));
            float b = Float.parseFloat(m2.group(2));
            if (b <= 0.0f || a < 0.0f || a > b) {
                return -1;
            }
            return Math.round((a * 100.0f) / b);
        } catch (Throwable th) {
            return -1;
        }
    }

    /** 大小对百分比（两侧都必须带单位，防日期裸斜杠）。 */
    public static int sizePairPct(String s) {
        if (s == null) {
            return -1;
        }
        Matcher m = PAT_SIZE_PAIR.matcher(cap(s));
        if (!m.find()) {
            return -1;
        }
        long a = parseSizeToBytes(m.group(1));
        long b = parseSizeToBytes(m.group(2));
        if (a < 0 || b <= 0) {
            return -1;
        }
        int pct = (int) ((a * 100) / b);
        return pct > 100 ? 100 : pct;
    }

    // ================= 字节 / 速度 / ETA =================

    /**
     * 「已下载/总量」字节对（旧 parseDownloadedTotal
     * 原样口径）：先看 infoText 式 a/b，再看正文的
     * 「已下载 X，共 Y」，最后正文大小对正则。
     */
    public static long[] parseDownloadedTotal(String str, String str2) {
        str = cap(str);
        str2 = cap(str2);
        if (str2 != null) {
            String trim = str2.trim();
            int indexOf = trim.indexOf(47);
            if (indexOf > 0 && indexOf < trim.length() - 1) {
                long a = parseSizeToBytes(trim.substring(0, indexOf).trim());
                long b = parseSizeToBytes(trim.substring(indexOf + 1).trim());
                if (a >= 0 && b > 0) {
                    return new long[]{a, b};
                }
            }
        }
        if (str != null) {
            String trim2 = str.trim();
            int indexOf2 = trim2.indexOf("已下载");
            int from = indexOf2 >= 0 ? indexOf2 : 0;
            int indexOf3 = trim2.indexOf("，共", from);
            if (indexOf3 < 0) {
                indexOf3 = trim2.indexOf(",共", from);
            }
            if (indexOf2 >= 0 && indexOf3 > indexOf2) {
                long a = parseSizeToBytes(
                        trim2.substring(indexOf2 + 3, indexOf3).trim());
                long b = parseSizeToBytes(
                        trim2.substring(indexOf3 + 2).trim());
                if (a >= 0 && b > 0) {
                    return new long[]{a, b};
                }
            }
        }
        if (str == null) {
            return null;
        }
        Matcher m = PAT_SIZE_PAIR.matcher(str);
        if (!m.find()) {
            return null;
        }
        long a = parseSizeToBytes(m.group(1));
        long b = parseSizeToBytes(m.group(2));
        if (a < 0 || b <= 0) {
            return null;
        }
        return new long[]{a, b};
    }

    /** extras / RemoteViews 里的字节级进度（旧 readDownloadBytes）。 */
    public static long[] readBytes(Notification notification) {
        if (notification == null) {
            return null;
        }
        Bundle bundle = notification.extras;
        if (bundle != null) {
            long cur = bundle.getInt("android.progress", 0);
            long max = bundle.getInt("android.progressMax", 0);
            if (max > 100 && cur >= 0) {
                return new long[]{cur, max};
            }
        }
        int[] rv = remoteViewsProgress(notification);
        if (rv == null || rv[1] <= 100 || rv[0] < 0) {
            return null;
        }
        return new long[]{rv[0], rv[1]};
    }

    public static long parseSpeed(String str) {
        if (str == null) {
            return -1L;
        }
        Matcher m = PAT_SPEED.matcher(cap(str));
        if (!m.find()) {
            return -1L;
        }
        try {
            double v = Double.parseDouble(m.group(1));
            String unit = m.group(2).toUpperCase(Locale.US);
            long mult = 1;
            if ("KB".equals(unit)) {
                mult = 1024;
            } else if ("MB".equals(unit)) {
                mult = 1048576;
            } else if ("GB".equals(unit)) {
                mult = 1073741824;
            } else if ("TB".equals(unit)) {
                mult = 1099511627776L;
            }
            if (v < 0.0d) {
                return -1L;
            }
            return (long) (v * mult);
        } catch (Throwable th) {
            return -1L;
        }
    }

    public static long parseEta(String str, String str2) {
        String[] arr = {cap(str), cap(str2)};
        for (String s : arr) {
            if (s != null) {
                Matcher m = PAT_ETA.matcher(s);
                if (m.find()) {
                    try {
                        long v = Long.parseLong(m.group(1));
                        if (v >= 0) {
                            return v;
                        }
                    } catch (Throwable th) {
                    }
                }
            }
        }
        return -1L;
    }

    static long parseSizeToBytes(String str) {
        if (str == null) {
            return -1L;
        }
        String upper = str.trim().toUpperCase(Locale.US);
        if (upper.isEmpty()) {
            return -1L;
        }
        long mult = 1;
        if (upper.endsWith("GB") || upper.endsWith("G")) {
            mult = 1073741824;
            upper = PAT_SUFFIX_GB.matcher(upper).replaceAll("").trim();
        } else if (upper.endsWith("MB") || upper.endsWith("M")) {
            mult = 1048576;
            upper = PAT_SUFFIX_MB.matcher(upper).replaceAll("").trim();
        } else if (upper.endsWith("KB") || upper.endsWith("K")) {
            mult = 1024;
            upper = PAT_SUFFIX_KB.matcher(upper).replaceAll("").trim();
        } else if (upper.endsWith("B")) {
            upper = upper.substring(0, upper.length() - 1).trim();
        }
        try {
            double v = Double.parseDouble(upper);
            if (v < 0.0d) {
                return -1L;
            }
            return (long) (v * mult);
        } catch (Throwable th) {
            return -1L;
        }
    }

    // ================= RemoteViews 进度（二级信号源） =================

    /** 反射读自定义视图里的 setMax/setProgress，返回 {当前, 最大}。 */
    public static int[] remoteViewsProgress(Notification notification) {
        try {
            RemoteViews rv = notification.contentView;
            if (rv == null) {
                rv = notification.bigContentView;
            }
            if (rv == null) {
                return null;
            }
            Field fActions = RemoteViews.class.getDeclaredField("mActions");
            fActions.setAccessible(true);
            ArrayList<?> actions = (ArrayList<?>) fActions.get(rv);
            if (actions == null) {
                return null;
            }
            int max = -1;
            int cur = -1;
            Iterator<?> it = actions.iterator();
            while (it.hasNext()) {
                Object action = it.next();
                if (action != null) {
                    Class<?> cls = action.getClass();
                    if (cls.getSimpleName().equals("ReflectionAction")) {
                        Field fName = cls.getDeclaredField("methodName");
                        fName.setAccessible(true);
                        String name = (String) fName.get(action);
                        Field fValue = cls.getDeclaredField("value");
                        fValue.setAccessible(true);
                        Object value = fValue.get(action);
                        if ("setMax".equals(name) && value instanceof Number) {
                            max = ((Number) value).intValue();
                        } else if ("setProgress".equals(name)
                                && value instanceof Number) {
                            cur = ((Number) value).intValue();
                        }
                    }
                }
            }
            if (max <= 0 || cur < 0) {
                return null;
            }
            return new int[]{cur, max};
        } catch (Throwable th) {
            return null;
        }
    }

    /** 一级结构化信号：extras 里有没有真进度（max>0 或不确定进度）。 */
    public static boolean extrasProgress(Notification notification) {
        if (notification == null) {
            return false;
        }
        Bundle b = notification.extras;
        if (b == null) {
            return false;
        }
        return b.getInt("android.progressMax", 0) > 0
                || b.getBoolean("android.progressIndeterminate", false);
    }

    // ================= 归一化文案 =================

    /**
     * 下载卡标题/正文归一化（旧 normalizeDownload 口径）：
     * 返回 {展示标题, 状态行}。前缀剥离是单趟 if/else
     * 链——按长前缀优先试一次，命中即剥，不命中不回头，
     * 任何输入都不可能原地打转（旧实现在此死循环）。
     */
    public static String[] normalize(String title, String text,
            int pct, long downloaded, long total, long speed, long eta) {
        String t = title == null ? "" : cap(title);
        String x = text == null ? "" : cap(text);
        String verb = t.contains("安装") ? "正在安装" : "正在下载";
        // 单趟剥前缀：长前缀在前，命中第一个就结束。
        String stripped = null;
        if (t.startsWith("正在下载")) {
            stripped = t.substring("正在下载".length()).trim();
        } else if (t.startsWith("正在安装")) {
            stripped = t.substring("正在安装".length()).trim();
        } else if (t.startsWith("下载")) {
            stripped = t.substring("下载".length()).trim();
        } else if (t.startsWith("安装")) {
            stripped = t.substring("安装".length()).trim();
        }
        String name = null;
        if (stripped != null && !stripped.isEmpty()) {
            name = stripped;
        }
        if (name == null) {
            if (x.isEmpty() || x.contains("下载") || x.contains("准备")
                    || x.contains("安装")) {
                name = (t.isEmpty() || t.equals("正在下载")
                        || t.equals("下载") || t.equals("正在安装")
                        || t.equals("安装")) ? x : t;
            } else {
                name = x;
            }
        }
        if (name == null || name.isEmpty()) {
            name = verb;
        }
        String clean = PAT_TRAILING_PCT.matcher(name).replaceAll("").trim();
        if (clean.isEmpty()) {
            clean = verb;
        }
        StringBuilder sb = new StringBuilder(verb);
        if (pct >= 0) {
            sb.append(" ").append(pct).append("%");
        }
        if (downloaded >= 0 && total > 0) {
            sb.append(" · ").append(formatBytes(downloaded))
                    .append("/").append(formatBytes(total));
        }
        if (speed >= 0) {
            sb.append(" · ").append(formatSpeed(speed));
        }
        if (eta >= 0) {
            sb.append(" · 还剩").append(eta).append("秒");
        }
        return new String[]{clean, sb.toString()};
    }

    static String formatBytes(long v) {
        if (v < 0) {
            return "?";
        }
        if (v < 1024) {
            return v + "B";
        }
        String unit = "KB";
        double d = v / 1024.0d;
        if (d >= 1024.0d) {
            d /= 1024.0d;
            unit = "MB";
        }
        if (d >= 1024.0d) {
            d /= 1024.0d;
            unit = "GB";
        }
        String f = String.format(Locale.US, "%.1f", d);
        if (f.endsWith(".0")) {
            f = f.substring(0, f.length() - 2);
        }
        return f + unit;
    }

    static String formatSpeed(long v) {
        return v < 0 ? "" : formatBytes(v) + "/s";
    }
}
