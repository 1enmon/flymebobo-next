package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** v1099: 恶劣天气预警（wei 定案）——形态是「单独
 * 一份提示词 + 本地粗筛护额度」，不写死规则检测
 * 器：每小时（MorningReceiver 的 ACTION_SEVERE_
 * TICK 闹钟）自己拉一趟逐小时预报（v1149 起按
 * 天气版图链：selfuse 彩云逐小时 → Open-Meteo
 * 逐小时兜底；release 直接 Open-Meteo 逐小时；
 * 高德无逐小时粒度、不入此链。不吃早报的每日
 * 口径数据），本地先粗筛——数据
 * 明显平静就静默、连 AI 都不叫；只有出现疑似恶
 * 劣的候选，才把逐小时数据 + 已提醒账本喂给
 * 「恶劣天气预警」提示词（AiPrompts.KEY_SEVERE_
 * WX，干活组）做最终判断。出口两处：早报正文缀
 * 句（MorningReceiver 组装时读 currentAlert）、
 * 摘要 prep 注入有效预警上下文（NS 读 current-
 * Alert）。账本（已报过的天气）随每次调用带给
 * AI 对照去重；夜间（23:00–7:00）判出的非重大
 * 预警先攒下、次日 7 点后（早报时点）才释放，
 * 重大（台风级/暴雨红色量级，本地 major 阈值）
 * 即时生效。全程 fail-open：定位/拉数/通道任一
 * 失败都按没有预警走，绝不阻塞早报与摘要。
 *
 * 定位纪律（wei 补定，与早报自动定位/到家判定
 * 同款门槛、但比早报天气的 24h 口径严）：自动模
 * 式下多源（network/gps/passive）last-known 取
 * 最新，超过 3 小时算旧不用、精度差于 1km 不用
 * （无精度值也不用）；不合格或取不到就退设置
 * 城市兜底（MorningReceiver.cityOf/cityLatLon），
 * 绝不拿错位置拉天气。经纬度喂 Open-Meteo，地
 * 名走 MorningReceiver.geocodeLabel 反查（与早
 * 报同口径的区县/街区级显示名）。
 *
 * 状态全存 flymebobo_ai prefs：账本 severeWx-
 * Ledger（行式 \u0001 分隔：fp/起/止/major/held/
 * 创建时刻/原文一句，事件过了自动清）、逐小时
 * 缓存 severeWxCache*（50 分钟，同一小时内重复
 * 触发不重复拉）、AI 回「无」的节流 severeWx-
 * NoneFp/At（同指纹 3 小时内不重复问）。 */
public final class SevereWx {

    private static final String PREFS = "flymebobo_ai";
    private static final String FEATURES = "flymebobo_features";

    private static final String K_LEDGER = "severeWxLedger";
    private static final String K_CACHE = "severeWxCacheText";
    private static final String K_CACHE_AT = "severeWxCacheAt";
    private static final String K_CACHE_KEY = "severeWxCacheKey";
    private static final String K_NONE_FP = "severeWxNoneFp";
    private static final String K_NONE_AT = "severeWxNoneAt";

    /** 逐小时缓存寿命：同一定位点 50 分钟内复用
     * （每小时 tick 间隔 60+ 分钟，tick 本身基本
     * 每趟都拉新；缓存只挡同一小时内的重复触发）。 */
    private static final long CACHE_TTL_MS = 50L * 60000L;
    /** AI 回「无」后同指纹的再问间隔。 */
    private static final long NONE_REASK_MS = 3L * 3600000L;
    /** 定位新鲜度门槛：last-known 超 3 小时不用。 */
    private static final long LOC_MAX_AGE_MS = 3L * 3600000L;
    /** 定位精度门槛：差于 1km 不用。 */
    private static final float LOC_MAX_ACC_M = 1000f;

    /** AI 调用抽象（NS 提供：借道 aicyAsk / 自带
     * Key aiChatOnce 按当前通道二选一）；返回 null
     * = 通道失败，调用方按没有预警走。 */
    public interface Asker {
        String ask(String prompt);
    }

    /** 一小时的预报（逐小时序列的元素）。 */
    static final class Hour {
        long t;
        int code;
        double precip;
        double gust;
        double temp;
    }

    /** 一次定位结果：src = provider 名（gps/
     * network/passive）或 city（城市兜底）。 */
    static final class Loc {
        double lat;
        double lon;
        String name = "";
        String src = "city";
    }

    private SevereWx() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    /** 总门：v1143 起治理并入心语——AI 总开关 +
     * 心语总闸（原独立开关 aiSevereWeather 行已
     * 撤；存量关过的值经 severeMergedOff 保留其
     * 意愿、无 UI 可改）。查询/粗筛/判定逻辑一律
     * 未动，本函数只换门。 */
    public static boolean enabled(Context ctx) {
        try {
            SharedPreferences f = ctx.getSharedPreferences(
                    FEATURES, Context.MODE_PRIVATE);
            return f.getBoolean("aiEnabled", true)
                    && f.getBoolean("aiTodayLine", true)
                    && !f.getBoolean("severeMergedOff",
                            false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1143 开口侧读口（新函数，不动查询侧）：
     * 账本里最新一条台风级（major）预警的 {指纹,
     * 原文}；没有返回 null。供 NS 在判定后做
     * urgent 提级（同一条只喊一次由调用方落账）。 */
    public static String[] latestMajor(Context ctx) {
        try {
            String ledger = prefs(ctx).getString(
                    K_LEDGER, "");
            String[] best = null;
            long bestCreated = -1;
            for (String row : ledgerRows(ledger)) {
                String[] p = rowParts(row);
                if (p.length < 7 || !"1".equals(p[3])) {
                    continue;
                }
                long created;
                try {
                    created = Long.parseLong(p[5]);
                } catch (Throwable t) {
                    continue;
                }
                if (created > bestCreated) {
                    bestCreated = created;
                    best = new String[]{p[0], p[6]};
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    // --------------------------------------------------------
    // 纯逻辑（不碰 Android API，离线自测覆盖区）
    // --------------------------------------------------------

    /** 粗筛候选门槛（wei 定：宁可宽松多叫几次
     * AI，也不能在粗筛层毙掉真恶劣的）——任一小
     * 时命中任一条即候选：
     * 降水 ≥4mm/小时、或任意连续 3 小时降水合计
     * ≥15mm、或阵风 ≥50km/h、或天气码属强对流/
     * 强降水/强降雪集 {65,67,75,77,82,86,95,96,
     * 99}、或 24 小时温差（最高-最低）≥10°C。 */
    static boolean hasCandidate(List<Hour> hs) {
        return !candidateKind(hs).isEmpty();
    }

    /** 候选主类（指纹与账本标签用）。优先级：
     * 冰雹 > 雷暴 > 暴雪 > 暴雨 > 大风 > 温变。 */
    static String candidateKind(List<Hour> hs) {
        if (hs == null || hs.isEmpty()) {
            return "";
        }
        boolean hail = false, thunder = false,
                snow = false, rain = false,
                wind = false;
        double tMax = -999, tMin = 999;
        for (int i = 0; i < hs.size(); i++) {
            Hour h = hs.get(i);
            if (h.code == 96 || h.code == 99) {
                hail = true;
            }
            if (h.code == 95) {
                thunder = true;
            }
            if (isSnowCode(h.code) && h.precip >= 4.0) {
                snow = true;
            }
            if (h.precip >= 4.0 || h.code == 65
                    || h.code == 67 || h.code == 82) {
                rain = true;
            }
            if (h.gust >= 50.0) {
                wind = true;
            }
            if (h.temp > tMax) {
                tMax = h.temp;
            }
            if (h.temp < tMin) {
                tMin = h.temp;
            }
        }
        // 连续 3 小时降水合计也算雨候选（单小时不
        // 够、贵在持续的那种强降雨）。
        if (!rain) {
            for (int i = 0; i + 2 < hs.size(); i++) {
                double s = hs.get(i).precip
                        + hs.get(i + 1).precip
                        + hs.get(i + 2).precip;
                if (s >= 15.0) {
                    rain = true;
                    break;
                }
            }
        }
        if (hail) {
            return "冰雹";
        }
        if (thunder) {
            return "雷暴";
        }
        if (snow) {
            return "暴雪";
        }
        if (rain) {
            return "暴雨";
        }
        if (wind) {
            return "大风";
        }
        if (tMax - tMin >= 10.0) {
            return "温变";
        }
        return "";
    }

    private static boolean isSnowCode(int code) {
        return code == 71 || code == 73 || code == 75
                || code == 77 || code == 85
                || code == 86;
    }

    /** 单小时是否命中候选条件（定事件窗口用；
     * 温变是全窗量、无单小时命中，窗口取全窗）。 */
    private static boolean hourHits(Hour h) {
        return h.precip >= 4.0 || h.gust >= 50.0
                || h.code == 65 || h.code == 67
                || h.code == 75 || h.code == 77
                || h.code == 82 || h.code == 86
                || h.code == 95 || h.code == 96
                || h.code == 99;
    }

    /** 候选事件窗口 [起, 止)：首个命中小时 →
     * 末个命中小时 +1h；无命中（纯温变）取全窗。 */
    static long[] candidateWindow(List<Hour> hs) {
        long first = -1, last = -1;
        for (Hour h : hs) {
            if (hourHits(h)) {
                if (first < 0) {
                    first = h.t;
                }
                last = h.t;
            }
        }
        if (first < 0) {
            return new long[]{hs.get(0).t,
                    hs.get(hs.size() - 1).t + 3600000L};
        }
        return new long[]{first, last + 3600000L};
    }

    /** 事件指纹：类型 + 开始时段。温变的开始点
     * 随窗口滑动，改锚到窗口中点所在的自然日零
     * 点，保证相邻 tick 指纹稳定。 */
    static String fingerprint(String kind,
            long startMs) {
        long anchor = startMs;
        if ("温变".equals(kind)) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(startMs + 12L * 3600000L);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            anchor = c.getTimeInMillis();
        }
        return kind + "@" + anchor;
    }

    /** 重大判定（夜间即时出的门槛，本地量级近
     * 似台风级/暴雨红色）：任一小时降水 ≥30mm、
     * 或候选窗降水合计 ≥100mm、或阵风 ≥90km/h、
     * 或冰雹码（96/99）。 */
    static boolean isMajor(List<Hour> hs) {
        double winSum = 0;
        boolean inWin = false;
        for (Hour h : hs) {
            if (h.precip >= 30.0 || h.gust >= 90.0
                    || h.code == 96 || h.code == 99) {
                return true;
            }
            if (hourHits(h)) {
                inWin = true;
                winSum += h.precip;
            } else if (inWin && h.precip > 0) {
                winSum += h.precip;
            }
        }
        return winSum >= 100.0;
    }

    static boolean isNight(long nowMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        int h = c.get(Calendar.HOUR_OF_DAY);
        return h >= 23 || h < 7;
    }

    /** 逐小时数据 → 喂 AI 的紧凑文本（代码拼接
     * 段的一部分，用户改提示词改不坏这段）。 */
    static String buildHourlyText(List<Hour> hs) {
        SimpleDateFormat df = new SimpleDateFormat(
                "M月d日 HH:00", Locale.CHINA);
        StringBuilder sb = new StringBuilder();
        for (Hour h : hs) {
            sb.append(df.format(new java.util.Date(h.t)))
                    .append(" ").append(wxText(h.code))
                    .append(" 降水")
                    .append(trimNum(h.precip))
                    .append("mm 阵风")
                    .append(Math.round(h.gust))
                    .append("km/h ")
                    .append(trimNum(h.temp))
                    .append("°C\n");
        }
        return sb.toString().trim();
    }

    private static String trimNum(double v) {
        if (v == Math.floor(v)) {
            return String.valueOf((long) v);
        }
        return String.format(Locale.US, "%.1f", v);
    }

    /** WMO 天气码 → 中文（与 MorningReceiver.
     * condText 同表，本线喂 AI 用，故自带一份）。 */
    static String wxText(int code) {
        switch (code) {
            case 0: return "晴";
            case 1: return "晴间多云";
            case 2: return "多云";
            case 3: return "阴";
            case 45: case 48: return "有雾";
            case 51: case 53: case 55: return "毛毛雨";
            case 56: case 57: case 66: case 67:
                return "冻雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 71: return "小雪";
            case 73: return "中雪";
            case 75: return "大雪";
            case 77: return "雪粒";
            case 80: case 81: return "阵雨";
            case 82: return "暴雨";
            case 85: case 86: return "阵雪";
            case 95: return "雷阵雨";
            case 96: case 99: return "冰雹";
            default: return "多云";
        }
    }

    /** 账本一行：fp \u0001 起 \u0001 止 \u0001
     * major \u0001 held \u0001 创建 \u0001 原文。 */
    static String ledgerLine(String fp, long startMs,
            long endMs, boolean major, boolean held,
            long createdMs, String text) {
        String clean = text == null ? "" : text
                .replace('\u0001', ' ')
                .replace('\n', ' ').trim();
        return fp + "\u0001" + startMs + "\u0001"
                + endMs + "\u0001" + (major ? "1" : "0")
                + "\u0001" + (held ? "1" : "0")
                + "\u0001" + createdMs + "\u0001" + clean;
    }

    private static String[] ledgerRows(String ledger) {
        if (ledger == null || ledger.isEmpty()) {
            return new String[0];
        }
        return ledger.split("\n", -1);
    }

    private static String[] rowParts(String row) {
        return row.split("\u0001", -1);
    }

    /** 清掉事件已过的账本条目（止 <= 现在）。 */
    static String ledgerPrune(String ledger,
            long nowMs) {
        StringBuilder sb = new StringBuilder();
        for (String row : ledgerRows(ledger)) {
            if (row.isEmpty()) {
                continue;
            }
            String[] p = rowParts(row);
            if (p.length < 7) {
                continue;
            }
            try {
                if (Long.parseLong(p[2]) <= nowMs) {
                    continue;
                }
            } catch (Throwable t) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(row);
        }
        return sb.toString();
    }

    static boolean ledgerHas(String ledger, String fp) {
        for (String row : ledgerRows(ledger)) {
            String[] p = rowParts(row);
            if (p.length >= 7 && fp.equals(p[0])) {
                return true;
            }
        }
        return false;
    }

    static boolean ledgerEntryMajor(String ledger,
            String fp) {
        for (String row : ledgerRows(ledger)) {
            String[] p = rowParts(row);
            if (p.length >= 7 && fp.equals(p[0])) {
                return "1".equals(p[3]);
            }
        }
        return false;
    }

    static String ledgerAdd(String ledger, String fp,
            long startMs, long endMs, boolean major,
            boolean held, long createdMs, String text) {
        String base = ledger == null ? "" : ledger;
        StringBuilder sb = new StringBuilder(base);
        if (sb.length() > 0) {
            sb.append("\n");
        }
        sb.append(ledgerLine(fp, startMs, endMs, major,
                held, createdMs, text));
        return sb.toString();
    }

    /** 账本 → 喂 AI 对照的文本（人话行：类型 +
     * 起始时刻 + 已提醒原文）。 */
    static String ledgerTextForPrompt(String ledger,
            long nowMs) {
        SimpleDateFormat df = new SimpleDateFormat(
                "M月d日 HH:00", Locale.CHINA);
        StringBuilder sb = new StringBuilder();
        for (String row : ledgerRows(
                ledgerPrune(ledger, nowMs))) {
            String[] p = rowParts(row);
            if (p.length < 7) {
                continue;
            }
            String fp = p[0];
            int at = fp.indexOf('@');
            String kind = at > 0
                    ? fp.substring(0, at) : fp;
            long start;
            try {
                start = Long.parseLong(p[1]);
            } catch (Throwable t) {
                continue;
            }
            sb.append(kind).append(" ")
                    .append(df.format(
                            new java.util.Date(start)))
                    .append("起（已提醒）：")
                    .append(p[6]).append("\n");
        }
        String s = sb.toString().trim();
        return s.isEmpty() ? "（无）" : s;
    }

    /** v1230: 早报天气分析素材——未来 12 小时
     * 逐小时（状况/降水/阵风/温度）真数据文本，
     * 复用逐小时链与缓存；拿不到回空串，早报走
     * 确定性天气句。 */
    public static String morningHourlyText(
            Context ctx) {
        try {
            Loc loc = resolveLoc(ctx);
            if (loc == null) {
                return "";
            }
            List<Hour> hs = fetchHourly(ctx, loc);
            if (hs == null || hs.isEmpty()) {
                return "";
            }
            List<Hour> sub = hs.size() > 12
                    ? hs.subList(0, 12) : hs;
            String text = buildHourlyText(sub);
            FileLog.i("Morning hourly wx n="
                    + sub.size());
            return text;
        } catch (Throwable t) {
            FileLog.i("Morning hourly wx fail " + t);
            return "";
        }
    }

    /** 当前有效预警句（出口共用）：账本里还没过
     * 期、且已释放（非夜间攒报中）的条目里取最临
     * 近开始的一条原文；没有返回 ""。夜间攒报的
     * 条目在本地时间 7 点前不可见、7 点后自动释
     * 放（早报时点正好衔接）。 */
    static String activeText(String ledger,
            long nowMs) {
        String live = ledgerPrune(ledger, nowMs);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        int hour = c.get(Calendar.HOUR_OF_DAY);
        String best = "";
        long bestStart = Long.MAX_VALUE;
        for (String row : ledgerRows(live)) {
            String[] p = rowParts(row);
            if (p.length < 7) {
                continue;
            }
            boolean held = "1".equals(p[4]);
            if (held && hour < 7) {
                continue;
            }
            long start;
            try {
                start = Long.parseLong(p[1]);
            } catch (Throwable t) {
                continue;
            }
            if (start < bestStart) {
                bestStart = start;
                best = p[6];
            }
        }
        return best;
    }

    /** AI 入参拼装（代码骨架：指令段 = 用户可改
     * 的提示词，其余数据段由代码拼，改词改不坏）。 */
    static String buildAskPrompt(String word,
            String placeName, String nowText,
            String hourlyText, String ledgerText) {
        return word
                + "\n地点：" + placeName
                + "；现在：" + nowText + "。"
                + "\n逐小时预报（未来 24 小时）：\n"
                + hourlyText
                + "\n已经提醒过的天气：\n"
                + ledgerText
                + "\n只输出一句提醒或「无」，不要解释、"
                + "不要 JSON、不要代码块。";
    }

    /** AI 回复清洗 → 预警句；判「无」/空/超长/异
     * 常一律返回 ""（按没有预警走）。 */
    static String cleanReply(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.startsWith("```")) {
            int nl = s.indexOf('\n');
            if (nl >= 0) {
                s = s.substring(nl + 1);
            }
            int fence = s.lastIndexOf("```");
            if (fence >= 0) {
                s = s.substring(0, fence);
            }
            s = s.trim();
        }
        // 只取第一非空行。
        for (String ln : s.split("\n")) {
            if (!ln.trim().isEmpty()) {
                s = ln.trim();
                break;
            }
        }
        // 剥成对引号/书名号壳。
        while (s.length() >= 2
                && ((s.startsWith("「")
                        && s.endsWith("」"))
                        || (s.startsWith("“")
                                && s.endsWith("”"))
                        || (s.startsWith("\"")
                                && s.endsWith("\"")))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        if (s.startsWith("提醒：")) {
            s = s.substring(3).trim();
        }
        if (s.isEmpty() || "无".equals(s)
                || "无。".equals(s)) {
            return "";
        }
        if (s.length() > 80) {
            return "";
        }
        return s;
    }

    // --------------------------------------------------------
    // Android 层（定位 / 拉数 / tick 主流程）
    // --------------------------------------------------------

    /** 当前有效预警句（读账本现算，含夜间攒报的
     * 晨间释放）；早报组装与摘要 prep 共用。 */
    public static String currentAlert(Context ctx) {
        try {
            String ledger = prefs(ctx).getString(
                    K_LEDGER, "");
            return activeText(ledger,
                    System.currentTimeMillis());
        } catch (Throwable t) {
            return "";
        }
    }

    /** 定位（wei 补定纪律）：自动模式多源 last-
     * known 取最新、3h 内、精度 ≤1km 才用；地名
     * 走 MorningReceiver.geocodeLabel 反查。
     * 不合格/无权限/手动城市模式 → 设置城市
     * 兜底（cityOf + cityLatLon）。全失败 null。 */
    static Loc resolveLoc(Context ctx) {
        try {
            if (MorningReceiver.locAuto(ctx)
                    && MorningReceiver.hasLocPerm(ctx)) {
                LocationManager lm =
                        (LocationManager) ctx
                                .getSystemService(
                                        Context
                                                .LOCATION_SERVICE);
                if (lm != null) {
                    String[] providers = {
                            LocationManager.GPS_PROVIDER,
                            LocationManager
                                    .NETWORK_PROVIDER,
                            LocationManager
                                    .PASSIVE_PROVIDER};
                    Location best = null;
                    for (String pr : providers) {
                        try {
                            Location l = lm
                                    .getLastKnownLocation(
                                            pr);
                            if (l == null
                                    || !l.hasAccuracy()
                                    || l.getAccuracy()
                                            > LOC_MAX_ACC_M) {
                                continue;
                            }
                            if (System
                                    .currentTimeMillis()
                                    - l.getTime()
                                    > LOC_MAX_AGE_MS) {
                                continue;
                            }
                            // v1135: 精确口径——合格
                            // 点里按精度择优（相同取
                            // 最新），不再只取最新。
                            if (best == null
                                    || l.getAccuracy()
                                            < best
                                                    .getAccuracy()
                                    || (l.getAccuracy()
                                            == best
                                                    .getAccuracy()
                                            && l.getTime()
                                                    > best
                                                            .getTime())) {
                                best = l;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    if (best != null) {
                        Loc loc = new Loc();
                        loc.lat = best.getLatitude();
                        loc.lon = best.getLongitude();
                        loc.src = best.getProvider()
                                == null ? "gps"
                                : best.getProvider();
                        loc.name = MorningReceiver
                                .geocodeLabel(ctx,
                                        loc.lat, loc.lon);
                        FileLog.i("SevereWx loc src="
                                + loc.src + " name="
                                + loc.name);
                        return loc;
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.i("SevereWx loc auto fail " + t);
        }
        try {
            String city = MorningReceiver.cityOf(ctx);
            double[] ll = MorningReceiver.cityLatLon(
                    ctx, city);
            if (ll != null) {
                Loc loc = new Loc();
                loc.lat = ll[0];
                loc.lon = ll[1];
                loc.src = "city";
                loc.name = city;
                FileLog.i("SevereWx loc src=city name="
                        + city);
                return loc;
            }
        } catch (Throwable t) {
            FileLog.i("SevereWx loc city fail " + t);
        }
        return null;
    }

    /** 逐小时拉取（本线独立拉，不吃早报每日口
     * 径）：v1149 链——selfuse 先彩云逐小时（skycon
     * 经 MorningReceiver.skyconCode 译回内部码、
     * 降水取其实测 mm、阵风位暂借 hourly.wind 的
     * 平均风速：彩云逐小时无阵风字段，粗筛阈值不
     * 变、口径差异只此一处），失手落 Open-Meteo
     * 逐小时；release 直接 Open-Meteo 逐小时。取
     * 从当前整点起 24 小时。50 分钟缓存（同定位
     * 点）挡同小时重复触发（缓存只存解析后的
     * Hour 序列、与来源无关）。失败 null。 */
    static List<Hour> fetchHourly(Context ctx, Loc loc) {
        // v1150: 数据走主设备（从设备）——主设备成
        // 品逐小时优先于本机缓存与自查（回落口径
        // 在 CfgShare.fetchHourlyText 内：主设备成
        // 品 → 成品缓存 → 回 null 走下面本机链）。
        if (!CfgShare.isServing()) {
            String pt = CfgShare.fetchHourlyText(ctx,
                    loc.lat, loc.lon);
            if (pt != null && !pt.isEmpty()) {
                List<Hour> ph = parseCache(pt);
                if (ph != null && !ph.isEmpty()) {
                    return ph;
                }
            }
        }
        String key = String.format(Locale.US,
                "%.2f,%.2f", loc.lat, loc.lon);
        try {
            SharedPreferences p = prefs(ctx);
            long at = p.getLong(K_CACHE_AT, 0);
            if (key.equals(p.getString(K_CACHE_KEY, ""))
                    && System.currentTimeMillis() - at
                            < CACHE_TTL_MS) {
                List<Hour> cached = parseCache(
                        p.getString(K_CACHE, ""));
                if (cached != null
                        && !cached.isEmpty()) {
                    return cached;
                }
            }
        } catch (Throwable ignored) {
        }
        boolean selfuse = MorningReceiver
                .WX_FLAVOR_SELFUSE.equals(
                        MorningReceiver.wxFlavor(ctx));
        List<Hour> hs = null;
        if (selfuse) {
            hs = fetchHourlyCaiyun(ctx, loc);
            if (hs != null && !hs.isEmpty()) {
                FileLog.i("Weather src=caiyun "
                        + "why=severe-hourly place="
                        + loc.name);
            } else {
                hs = null;
            }
        }
        if (hs == null) {
            hs = fetchHourlyOpenMeteo(ctx, loc);
            if (hs != null && !hs.isEmpty()) {
                FileLog.i("Weather "
                        + "src=openmeteo-fallback why="
                        + (selfuse
                                ? "caiyun-hourly-fail"
                                : "severe-hourly-release")
                        + " place=" + loc.name);
            }
        }
        if (hs != null && !hs.isEmpty()) {
            try {
                prefs(ctx).edit()
                        .putString(K_CACHE,
                                cacheText(hs))
                        .putLong(K_CACHE_AT,
                                System
                                        .currentTimeMillis())
                        .putString(K_CACHE_KEY, key)
                        .apply();
            } catch (Throwable ignored) {
            }
        }
        return hs;
    }

    /** v1149: 彩云逐小时（综合接口的 hourly 段，
     * 四数组按下标对齐：temperature/skycon/
     * precipitation/wind）。时刻串带时区偏移
     * （…T03:00+08:00），按 XXX 解析、失手退本地
     * 裸时刻。失败 null；日志绝不带异常 message
     * （请求串含 Key，MalformedURLException 之类
     * 会把整址写进 message——只准记类名/HTTP 码）。 */
    static List<Hour> fetchHourlyCaiyun(Context ctx,
            Loc loc) {
        try {
            String key = MorningReceiver.caiyunKey(
                    ctx);
            if (key.isEmpty()) {
                return null;
            }
            String url = MorningReceiver.caiyunUrl(
                    key, loc.lat, loc.lon);
            HttpURLConnection conn =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent",
                    "flymebobo/2.6.0 (severe weather)");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                FileLog.i("SevereWx caiyun http "
                        + code);
                return null;
            }
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                            conn.getInputStream(),
                            "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) {
                sb.append(ln);
            }
            br.close();
            return parseCaiyunHourlyJson(
                    sb.toString());
        } catch (Throwable t) {
            FileLog.i("SevereWx caiyun fetch fail "
                    + t.getClass().getSimpleName());
            return null;
        }
    }

    /** v1149: 彩云 hourly JSON → 从当前整点起的
     * 24 小时序列。 */
    static List<Hour> parseCaiyunHourlyJson(
            String json) {
        try {
            org.json.JSONObject root =
                    new org.json.JSONObject(json);
            if (root.has("status")
                    && !"ok".equals(root.optString(
                            "status", ""))) {
                return null;
            }
            org.json.JSONObject result =
                    root.getJSONObject("result");
            org.json.JSONObject hourly =
                    result.getJSONObject("hourly");
            org.json.JSONArray temps =
                    hourly.getJSONArray("temperature");
            org.json.JSONArray skys =
                    hourly.optJSONArray("skycon");
            org.json.JSONArray precs =
                    hourly.optJSONArray("precipitation");
            org.json.JSONArray winds =
                    hourly.optJSONArray("wind");
            long hourMs = 3600000L;
            long start = System.currentTimeMillis()
                    / hourMs * hourMs;
            List<Hour> out = new ArrayList<>();
            for (int i = 0; i < temps.length()
                    && out.size() < 24; i++) {
                org.json.JSONObject t0 =
                        temps.optJSONObject(i);
                if (t0 == null) {
                    continue;
                }
                long t = parseCaiyunTime(
                        t0.optString("datetime", ""));
                if (t < 0 || t < start) {
                    continue;
                }
                Hour h = new Hour();
                h.t = t;
                h.temp = t0.optDouble("value", 0);
                if (skys != null && i < skys.length()
                        && skys.optJSONObject(i)
                                != null) {
                    h.code = MorningReceiver
                            .skyconCode(skys
                                    .optJSONObject(i)
                                    .optString("value",
                                            ""));
                }
                if (precs != null && i < precs.length()
                        && precs.optJSONObject(i)
                                != null) {
                    h.precip = precs.optJSONObject(i)
                            .optDouble("value", 0);
                }
                if (winds != null && i < winds.length()
                        && winds.optJSONObject(i)
                                != null) {
                    h.gust = winds.optJSONObject(i)
                            .optDouble("speed", 0);
                }
                out.add(h);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1149: 彩云时刻串 → epoch ms（带偏移按
     * XXX；失手剥偏移按设备本地时刻读）。 */
    private static long parseCaiyunTime(String s) {
        if (s == null || s.isEmpty()) {
            return -1;
        }
        try {
            return new SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mmXXX",
                    Locale.US).parse(s).getTime();
        } catch (Throwable ignored) {
        }
        try {
            String t = s.length() > 16
                    ? s.substring(0, 16) : s;
            return new SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm",
                    Locale.US).parse(t).getTime();
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Open-Meteo 逐小时（v1149 起为链的兜底/
     * release 主腿）：天气码/降水/阵风/温度，取从
     * 当前整点起 24 小时。失败 null（缓存由
     * fetchHourly 统一落）。 */
    static List<Hour> fetchHourlyOpenMeteo(
            Context ctx, Loc loc) {
        try {
            String url = "https://api.open-meteo.com"
                    + "/v1/forecast?latitude="
                    + String.format(Locale.US, "%.4f",
                            loc.lat)
                    + "&longitude="
                    + String.format(Locale.US, "%.4f",
                            loc.lon)
                    + "&hourly=temperature_2m,"
                    + "precipitation,weather_code,"
                    + "wind_gusts_10m"
                    + "&timezone=auto&forecast_days=2";
            HttpURLConnection conn =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent",
                    "flymebobo/2.5.9 (severe weather)");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                FileLog.i("SevereWx fetch http " + code);
                return null;
            }
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                            conn.getInputStream(),
                            "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) {
                sb.append(ln);
            }
            br.close();
            return parseHourlyJson(sb.toString());
        } catch (Throwable t) {
            FileLog.i("SevereWx fetch fail " + t);
            return null;
        }
    }

    /** Open-Meteo hourly JSON → 从当前整点起的
     * 24 小时序列（时刻按本地时区解析：接口带
     * timezone=auto 回当地时间，设备与定位同地
     * 时一致，与早报同口径）。 */
    static List<Hour> parseHourlyJson(String json) {
        try {
            org.json.JSONObject root =
                    new org.json.JSONObject(json);
            org.json.JSONObject hourly =
                    root.getJSONObject("hourly");
            org.json.JSONArray times =
                    hourly.getJSONArray("time");
            org.json.JSONArray temps =
                    hourly.getJSONArray("temperature_2m");
            org.json.JSONArray precs =
                    hourly.getJSONArray("precipitation");
            org.json.JSONArray codes =
                    hourly.getJSONArray("weather_code");
            org.json.JSONArray gusts =
                    hourly.getJSONArray("wind_gusts_10m");
            SimpleDateFormat df = new SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm", Locale.US);
            long hourMs = 3600000L;
            long start = System.currentTimeMillis()
                    / hourMs * hourMs;
            List<Hour> out = new ArrayList<>();
            for (int i = 0; i < times.length()
                    && out.size() < 24; i++) {
                long t = df.parse(times.getString(i))
                        .getTime();
                if (t < start) {
                    continue;
                }
                Hour h = new Hour();
                h.t = t;
                h.temp = temps.optDouble(i, 0);
                h.precip = precs.optDouble(i, 0);
                h.code = codes.optInt(i, 0);
                h.gust = gusts.optDouble(i, 0);
                out.add(h);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String cacheText(List<Hour> hs) {
        StringBuilder sb = new StringBuilder();
        for (Hour h : hs) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(h.t).append(",").append(h.code)
                    .append(",").append(h.precip)
                    .append(",").append(h.gust)
                    .append(",").append(h.temp);
        }
        return sb.toString();
    }

    private static List<Hour> parseCache(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            List<Hour> out = new ArrayList<>();
            for (String ln : text.split("\n")) {
                String[] p = ln.split(",", -1);
                if (p.length < 5) {
                    continue;
                }
                Hour h = new Hour();
                h.t = Long.parseLong(p[0]);
                h.code = Integer.parseInt(p[1]);
                h.precip = Double.parseDouble(p[2]);
                h.gust = Double.parseDouble(p[3]);
                h.temp = Double.parseDouble(p[4]);
                out.add(h);
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 每小时 tick 主流程（NS 的 handleSeverePrep
     * 在后台线程调）：门 → 定位 → 拉数 → 粗筛 →
     * （候选才）问 AI → 记账。任何一步失败静默
     * 按没有预警走。asker 为 null（无通道）时走
     * 到候选也只记日志、不问。 */
    public static void runTick(Context ctx, Asker asker) {
        try {
            if (!enabled(ctx)) {
                FileLog.i("SevereWx skip off");
                return;
            }
            Loc loc = resolveLoc(ctx);
            if (loc == null) {
                FileLog.i("SevereWx tick no loc");
                return;
            }
            List<Hour> hs = fetchHourly(ctx, loc);
            if (hs == null || hs.isEmpty()) {
                FileLog.i("SevereWx tick fetch fail");
                return;
            }
            long now = System.currentTimeMillis();
            SharedPreferences p = prefs(ctx);
            String ledger = ledgerPrune(
                    p.getString(K_LEDGER, ""), now);
            String kind = candidateKind(hs);
            if (kind.isEmpty()) {
                FileLog.i("SevereWx tick calm place="
                        + loc.name);
                p.edit().putString(K_LEDGER, ledger)
                        .apply();
                return;
            }
            long[] win = candidateWindow(hs);
            String fp = fingerprint(kind, win[0]);
            boolean major = isMajor(hs);
            FileLog.i("SevereWx tick candidate " + fp
                    + (major ? " major" : "")
                    + " place=" + loc.name);
            // 本地去重先行：同指纹已报过不再问（除
            // 非当时非重大、现在升到重大——允许升
            // 级再问一次）。
            if (ledgerHas(ledger, fp)
                    && !(major && !ledgerEntryMajor(
                            ledger, fp))) {
                FileLog.i("SevereWx tick dup-skip " + fp);
                p.edit().putString(K_LEDGER, ledger)
                        .apply();
                return;
            }
            // AI 刚回过「无」的同指纹，3 小时内不
            // 重复问（护额度）。
            if (fp.equals(p.getString(K_NONE_FP, ""))
                    && now - p.getLong(K_NONE_AT, 0)
                            < NONE_REASK_MS) {
                FileLog.i("SevereWx tick none-skip " + fp);
                p.edit().putString(K_LEDGER, ledger)
                        .apply();
                return;
            }
            if (asker == null) {
                FileLog.i("SevereWx ask skip no-channel "
                        + fp);
                p.edit().putString(K_LEDGER, ledger)
                        .apply();
                return;
            }
            String nowText = new SimpleDateFormat(
                    "M月d日 HH:mm", Locale.CHINA)
                    .format(new java.util.Date(now));
            String prompt = buildAskPrompt(
                    AiPrompts.get(ctx,
                            AiPrompts.KEY_SEVERE_WX,
                            AiPrompts.SEVERE_WX_DEFAULT),
                    loc.name, nowText,
                    buildHourlyText(hs),
                    ledgerTextForPrompt(ledger, now));
            FileLog.i("SevereWx ask " + fp);
            String raw = asker.ask(prompt);
            if (raw == null) {
                FileLog.i("SevereWx ask fail (channel) "
                        + fp);
                p.edit().putString(K_LEDGER, ledger)
                        .apply();
                return;
            }
            String sentence = cleanReply(raw);
            if (sentence.isEmpty()) {
                FileLog.i("SevereWx none " + fp);
                p.edit().putString(K_LEDGER, ledger)
                        .putString(K_NONE_FP, fp)
                        .putLong(K_NONE_AT, now)
                        .apply();
                return;
            }
            boolean held = isNight(now) && !major;
            ledger = ledgerAdd(ledger, fp, win[0],
                    win[1], major, held, now, sentence);
            p.edit().putString(K_LEDGER, ledger)
                    .apply();
            FileLog.i("SevereWx hit: " + sentence
                    + (held ? " (held night)" : ""));
        } catch (Throwable t) {
            FileLog.i("SevereWx tick fail " + t);
        }
    }
}
