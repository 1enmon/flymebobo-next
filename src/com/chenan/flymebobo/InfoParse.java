package com.chenan.flymebobo;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v601/v602: 信息卡片本地解析（从独立测试 App「信
 * 息卡片」移植，wei 定：内置进模块、只在轻气泡面
 * 板显示）。本地为主、AI 辅助：火车票/机票/快递/
 * 账单这类规整格式全走本地正则，即时、离线、免
 * 费；认不出返回 null（照常当普通收纳行）。
 * v602 规则加固：日期多格式（年月日/ISO/月日号）、
 * 时间多格式（HH:mm/H时mm分）、车次兜底（车次：
 * G1234）、站名去黏连（从/由/到达…）与假站名过
 * 滤、座位「车厢」写法、检票口/登机口冒号、航班
 * 时间优先取「起飞」附近、航线箭头缺失时用机场名
 * 兜底、快递补极兔 JT 与数字边界守卫、账单补
 * 「xx.xx元」金额与 M/D 到期日。
 */
public class InfoParse {

    public static class Card {
        public String id;          // 去重主键
        public String kind;        // train/flight/movie/show/bus/ticket/courier/bill/meeting
        public String title;
        public String sub;
        public String extra;
        public String source;      // 来源包名
        public String copyText;    // 快递单号，可空
        public boolean ai;         // v605: AI 兜底/核对产出的卡
        public String fp;          // v606: 票据指纹——判「同一张票」用（订单号优先）
        public long eventTime;     // 发车/起飞/到期，0=无
        // v1063: 结束时间（目前只有会议解析填：原文
        // 给了时间段/结束时刻才有），0=无。日历写
        // 入时优先用它当 DTEND，没填按种类估时长。
        public long endTime;
        public int cores;          // v774: 本地实际抠到的核心字段数（标识/时间/地点组/座位/码，票类落卡分层用，不落盘）
        public long createdAt;
        // v738: 快递一票一卡——并入的取件/取餐码（仅
        // courier 卡有码时非空）：码本体、种类名、柜
        // 号、码来源通知 key（联动/去重）、码到达时间
        // （今日卡待取件行排序用）。跟卡一起落盘。
        public String code;
        public String codeLabel;
        public String cabinet;
        public String codeSrcKey;
        public long codeTime;
    }

    private static String find(String s, String regex) {
        Matcher m = Pattern.compile(regex).matcher(s);
        return m.find() ? m.group(1) : null;
    }

    /** v1304: 逐字找回——AI 返回的码/号必须在原文里
     * 逐字出现（归一化后）才作数，防模型编造。与验
     * 证码兜底（v1096）同一套归一化：去非字母数字、
     * 小写。码/号都是字母数字（含横杠分隔的取件码，
     * 横杠归一化时去掉），纯中文值归一化后为空、
     * 恒返回 false。 */
    public static boolean verbatimContains(String text,
            String value) {
        if (text == null || value == null) {
            return false;
        }
        String nv = value.replaceAll("[^A-Za-z0-9]", "")
                .toLowerCase(java.util.Locale.ROOT);
        if (nv.isEmpty()) {
            return false;
        }
        String nt = text.replaceAll("[^A-Za-z0-9]", "")
                .toLowerCase(java.util.Locale.ROOT);
        return nt.contains(nv);
    }

    /** v791: 席别词表（座位串禁带；与 tryTrain 的
     * seatClass 提取表同源，补「软座」）。 */
    private static final String[] SEAT_CLASS_WORDS = {
            "优选一等座", "商务座", "特等座", "一等座",
            "二等座", "一等卧", "二等卧", "高级软卧",
            "软卧", "硬卧", "硬座", "软座", "动卧",
            "无座"};

    /** v791: 剥掉串尾的席别词（AI 复核纠正值清洗
     * 用：纠正后的座位值不带席别词）。剥完必须还
     * 剩内容，否则原样返回。 */
    public static String stripSeatClassSuffix(String v) {
        if (v == null) {
            return null;
        }
        for (String w : SEAT_CLASS_WORDS) {
            if (v.endsWith(w)
                    && v.length() > w.length()) {
                return v.substring(0,
                        v.length() - w.length());
            }
        }
        return v;
    }

    /** v791: AI 复核「核查纠正」判定（wei 定：本地
     * 识别出来了也要丢 AI 核查，能纠正残缺字段）：
     * 本地值非空但被截断时，AI 值同时满足两条才
     * 采——① AI 值完整出现在原文里（防 AI 编造）；
     * ② 本地值是 AI 值的子串/前缀（截断形态）。
     * 先整值判（单号这类整值字段），再按分隔符逐
     * 词元判（座位/检票口这类词元藏在 sub/extra 组
     * 合串里：本地词元是 AI 词元的前缀、AI 词元原
     * 文可验 → 只换那个词元）。纠正词元先剥席别
     * 词尾（纠正后的座位值不带席别词）。返回纠正
     * 后的字段值；不纠正返回 null。 */
    public static String reviewCorrectField(
            String local, String ai, String body) {
        if (local == null || ai == null
                || body == null) {
            return null;
        }
        String l = local.trim();
        String a = ai.trim();
        if (l.isEmpty() || a.isEmpty()
                || l.equals(a)) {
            return null;
        }
        if (a.length() > l.length() && a.contains(l)
                && body.contains(a)) {
            return a;
        }
        String[] lt = l.split("[\\s·、,，;；]+");
        String[] at = a.split("[\\s·、,，;；]+");
        for (String t2raw : at) {
            String t2 = stripSeatClassSuffix(t2raw);
            if (t2 == null || t2.length() < 3) {
                continue;
            }
            for (String t1 : lt) {
                if (t1.length() >= 2
                        && t2.length() > t1.length()
                        && t2.startsWith(t1)
                        && body.contains(t2)) {
                    int idx = local.indexOf(t1);
                    if (idx >= 0) {
                        return local.substring(0, idx)
                                + t2
                                + local.substring(
                                        idx + t1.length());
                    }
                }
            }
        }
        return null;
    }

    /** v602: 地名清洗——正则贪心会把「分从重庆北」
     * 「至深圳北」「往北京首都」这类黏连前缀一起抓
     * 进来。逐字剥离介词/时间残字，但剥完必须剩
     * >=2 字（防「从化站」被剥成「化」）。 */
    private static String cleanPlace(String p) {
        if (p == null) {
            return null;
        }
        String stops = "从由经在至往飞赴达前分时点";
        while (p.length() > 2
                && stops.indexOf(p.charAt(0)) >= 0) {
            p = p.substring(1);
        }
        return p;
    }

    // ---------- 日期时间 ----------

    /** 在 s 里找日期，返回 [年(0=缺省), 月, 日]，找不到 null。
     * 支持 yyyy年M月d日 / M月d日 / M月d号 / yyyy-MM-dd / yyyy/M/d。 */
    private static int[] findDate(String s) {
        Matcher m = Pattern.compile(
                "(?:(\\d{4})年)?(\\d{1,2})月(\\d{1,2})[日号]")
                .matcher(s);
        if (m.find()) {
            return new int[]{
                    m.group(1) == null ? 0
                            : Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3))};
        }
        m = Pattern.compile("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})")
                .matcher(s);
        if (m.find()) {
            return new int[]{Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3))};
        }
        return null;
    }

    private static String dateLabel(int[] d) {
        if (d == null) {
            return null;
        }
        return (d[0] > 0 ? d[0] + "年" : "")
                + d[1] + "月" + d[2] + "日";
    }

    /** 找时间：先在关键词附近找（起飞/出发/开…），再全局。
     * 返回 [时, 分]，找不到 null。支持 HH:mm 与 H时mm分。 */
    private static int[] findTime(String s, String... nearWords) {
        for (String w : nearWords) {
            if (w == null || w.isEmpty()) {
                continue;
            }
            Matcher m = Pattern.compile(Pattern.quote(w)
                    + "[^0-9]{0,8}?(\\d{1,2})[:：时](\\d{2})")
                    .matcher(s);
            if (m.find()) {
                return new int[]{Integer.parseInt(m.group(1)),
                        Integer.parseInt(m.group(2))};
            }
            m = Pattern.compile("(\\d{1,2})[:：时](\\d{2})"
                    + "\\s*(?:分)?\\s*" + Pattern.quote(w))
                    .matcher(s);
            if (m.find()) {
                return new int[]{Integer.parseInt(m.group(1)),
                        Integer.parseInt(m.group(2))};
            }
        }
        Matcher m = Pattern.compile("(\\d{1,2})[:：](\\d{2})")
                .matcher(s);
        if (m.find()) {
            return new int[]{Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2))};
        }
        m = Pattern.compile("(\\d{1,2})时(\\d{2})分").matcher(s);
        if (m.find()) {
            return new int[]{Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2))};
        }
        return null;
    }

    private static String timeLabel(int[] t) {
        if (t == null) {
            return null;
        }
        return (t[0] < 10 ? "0" : "") + t[0] + ":"
                + (t[1] < 10 ? "0" : "") + t[1];
    }

    /** 拼时间戳。日期缺省：有时间时按今天算（已过 2
     * 小时以上则顺延明天——多为次日行程的提前通知）。 */
    private static long buildTime(int[] date, int[] time) {
        try {
            Calendar now = Calendar.getInstance();
            Calendar c = Calendar.getInstance();
            if (date == null) {
                if (time == null) {
                    return 0;
                }
                c.set(Calendar.HOUR_OF_DAY, time[0]);
                c.set(Calendar.MINUTE, time[1]);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                if (c.getTimeInMillis()
                        < now.getTimeInMillis()
                                - 2L * 3600 * 1000) {
                    c.add(Calendar.DAY_OF_YEAR, 1);
                }
                return c.getTimeInMillis();
            }
            int year = date[0] > 0 ? date[0]
                    : now.get(Calendar.YEAR);
            c.set(year, date[1] - 1, date[2],
                    time == null ? 0 : time[0],
                    time == null ? 0 : time[1], 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- 入口 ----------

    public static Card tryParse(String pkg, String title,
            String text, long when) {
        String all = ((title == null) ? "" : title) + " "
                + ((text == null) ? "" : text);
        if (all.trim().length() < 6) {
            return null;
        }
        Card c = tryTrain(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryFlight(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryMovie(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryShow(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryBus(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryTicket(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryMeeting(all, pkg, when);
        if (c != null) {
            return c;
        }
        c = tryCourier(all, pkg, when);
        if (c != null) {
            return c;
        }
        return tryBill(all, pkg, when);
    }

    /** v643: 自学规则专用——已知种类时跳过触发词
     * 门槛，直接按种类提取（提取本身仍严格，提不出
     * 就返回 null，不硬凑）。 */
    public static Card tryParseAs(String kind, String pkg,
            String title, String text, long when) {
        String all = ((title == null) ? "" : title) + " "
                + ((text == null) ? "" : text);
        if (all.trim().length() < 6 || kind == null) {
            return null;
        }
        if ("train".equals(kind)) {
            return tryTrain(all, pkg, when);
        }
        if ("flight".equals(kind)) {
            return tryFlight(all, pkg, when);
        }
        if ("movie".equals(kind)) {
            return tryMovie(all, pkg, when);
        }
        if ("show".equals(kind)) {
            return tryShow(all, pkg, when);
        }
        if ("bus".equals(kind)) {
            return tryBus(all, pkg, when);
        }
        if ("ticket".equals(kind)) {
            return tryTicket(all, pkg, when);
        }
        if ("meeting".equals(kind)) {
            return tryMeeting(all, pkg, when);
        }
        if ("courier".equals(kind)) {
            return tryCourier(all, pkg, when);
        }
        if ("bill".equals(kind)) {
            return tryBill(all, pkg, when);
        }
        return null;
    }

    private static Card base(String kind, String pkg,
            long when) {
        Card c = new Card();
        c.kind = kind;
        c.source = pkg;
        c.createdAt = when;
        return c;
    }

    // ---------- 火车票 ----------

    private static Card tryTrain(String s, String pkg,
            long when) {
        // 车次认格式不认字母（wei 05:48 定）：单个
        // 大写字母 + 1–4 位数字，以后铁路加任何新
        // 前缀都不用改代码；防乱认靠后面的硬门
        // （时间等核心字段）与语境门把守。
        String trainNo = find(s, "([A-Z]\\d{1,4})\\s*次");
        if (trainNo == null) {
            trainNo = find(s, "车次[:：]?\\s*([A-Z]\\d{1,4})");
        }
        if (trainNo == null) {
            // v790: 新版票面车次后面不带「次」（如
            // 「V171 上海松江出发」）——有铁路语境
            // 时裸认车次号；没语境不认，防字母+数
            // 字在普通文字里误伤。
            if (s.contains("火车票") || s.contains("火车")
                    || s.contains("高铁")
                    || s.contains("动车")
                    || s.contains("列车")
                    || s.contains("出发")) {
                trainNo = find(s,
                        "(?<![A-Za-z0-9])([A-Z]\\d{1,4})(?!\\d)");
            }
        }
        if (trainNo == null) {
            // 纯数字车次（如 1461 次）要有铁路语境才认
            if (s.contains("铁路") || s.contains("12306")
                    || s.contains("列车")) {
                trainNo = find(s, "(\\d{3,4})\\s*次列车");
            }
        }
        if (trainNo == null) {
            return null;
        }
        trainNo = trainNo.replace(" ", "");
        // 站名：收集所有「X站」，去黏连前缀、滤掉泛称
        List<String> stations = new ArrayList<>();
        Matcher sm = Pattern.compile(
                "([\\u4e00-\\u9fa5]{2,7}?)站").matcher(s);
        while (sm.find() && stations.size() < 4) {
            String st = cleanPlace(sm.group(1).replaceAll(
                    "^(到达|抵达|开往|前往)", ""));
            if (st == null || st.length() < 2
                    || "出发".equals(st) || "到达".equals(st)
                    || "终点".equals(st) || "始发".equals(st)
                    || "车".equals(st) || "本站".equals(st)
                    || "上车".equals(st)) {
                continue;
            }
            if (!stations.contains(st)) {
                stations.add(st);
            }
        }
        int[] date = findDate(s);
        int[] time = findTime(s, "开", "出发", "发车");
        if (date == null && time == null) {
            return null;
        }
        String seat = null;
        // v791: 座位串口径统一 = 车厢 + 号 + 铺位/字母，
        // 席别词（一等座/硬卧…）不进座位串（另由
        // seatClass 提取）。形态：07车14号下铺（号后
        // 带铺位 上铺/中铺/下铺）、08车08C（号码后带
        // 座位字母 A–F，可再带「号」字、输出不带）、
        // 07车厢14号（厢字可有）。
        // v792: 「车(厢)」前缀本身就是强锚点，裸数字
        // 形态也认（14车021——无号、无字母、无铺位，
        // wei 06:13 K4693 真票实证，v791 的至少居一
        // 门槛把它整段误丢）。裸形态组装不补「号」，
        // 原样输出；没有「车」锚点的裸数字仍不认。
        Matcher seatM = Pattern.compile(
                "(\\d{1,2})\\s*车(?:厢)?\\s*(\\d{1,3})"
                        + "([A-Fa-f])?(号)?"
                        + "\\s*(上铺|中铺|下铺)?")
                .matcher(s);
        if (seatM.find()) {
            String letter = seatM.group(3);
            String berth = seatM.group(5);
            boolean hasHao = seatM.group(4) != null;
            seat = seatM.group(1) + "车"
                    + seatM.group(2)
                    + (letter != null
                            ? letter.toUpperCase(
                                    java.util.Locale.US)
                            : (hasHao || berth != null
                                    ? "号" : ""))
                    + (berth != null ? berth : "");
        }
        // v793: 无座票的车厢别丢——「05车无座」里
        // 「车」后直接跟「无座」、没有数字，上面
        // 数字形态不成立，座位整段落空、只剩
        // seatClass 的裸「无座」（wei 06:16
        // G3474 贵阳北-息烽真票实证）。带「车」
        // 锚点时把车厢一起认进座位串；没有车厢
        // 的裸「无座」仍走 seatClass、保持现状。
        if (seat == null) {
            Matcher wuM = Pattern.compile(
                    "(\\d{1,2})\\s*车(?:厢)?\\s*无座")
                    .matcher(s);
            if (wuM.find()) {
                seat = wuM.group(1) + "车无座";
            }
        }
        String seatClass = find(s,
                "(优选一等座|商务座|特等座|一等座|二等座|一等卧|二等卧|高级软卧|软卧|硬卧|硬座|动卧|无座)");
        String gate = find(s, "检票口[:：]?\\s*([0-9A-Za-z]+)");
        String order = find(s,
                "订单(?:号|编号)[:：]?\\s*([A-Z0-9]{8,})");
        if (order == null) {
            order = find(s, "电子客票号[:：]?\\s*([A-Z0-9]{8,})");
        }
        Card c = base("train", pkg, when);
        String from = stations.size() > 0 ? stations.get(0) : "";
        String to = stations.size() > 1 ? stations.get(1) : "";
        c.title = trainNo + " 次"
                + (from.isEmpty() ? ""
                        : " · " + from + " → " + to);
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        if (time != null) {
            sub.append(timeLabel(time)).append(" 发车");
        }
        if (seat != null) {
            sub.append(" · ").append(seat);
        }
        // v793: 座位串已含「无座」（X车无座）时
        // seatClass 的裸「无座」不再重复拼。
        if (seatClass != null
                && !(seat != null
                        && seat.contains(seatClass))) {
            sub.append(" · ").append(seatClass);
        }
        c.sub = sub.toString();
        StringBuilder ex = new StringBuilder();
        if (gate != null) {
            ex.append("检票口 ").append(gate);
        }
        if (order != null) {
            if (ex.length() > 0) {
                ex.append(" · ");
            }
            ex.append("订单号 ").append(order);
        }
        c.extra = ex.toString();
        c.eventTime = buildTime(date, time);
        c.id = "train:" + (order != null ? order
                : trainNo + "|" + dateLabel(date) + "|"
                        + timeLabel(time));
        // v606: 同票指纹——有订单号就认订单（一张订
        // 单的购票/改签/提醒短信都是同一张票）；没订
        // 单号退到 车次+日期+座位（同车次不同座位 =
        // 不同票）；再没座位用 车次+日期+区间 兜底。
        c.fp = order != null
                ? "train|ord:" + order
                : "train|" + trainNo + "|" + dateLabel(date)
                        + "|" + (seat != null ? seat
                                : from + ">" + to);
        // v774 核心计数：车次 + 时间 + 双站（地点
        // 组）+ 座位（号或等级任一）。
        c.cores = 1 + (time != null ? 1 : 0)
                + (stations.size() >= 2 ? 1 : 0)
                + (seat != null || seatClass != null
                        ? 1 : 0);
        return c;
    }

    // ---------- 机票 ----------

    private static Card tryFlight(String s, String pkg,
            long when) {
        if (!(s.contains("航班") || s.contains("起飞")
                || s.contains("登机") || s.contains("机场")
                || s.contains("航站楼"))) {
            return null;
        }
        // v602: 不能用 \b——Java 的 \b 按字母/数字判界，
        // 中文算字母，「的JD5712航」两边都不成界（实测
        // find=false）。用 ASCII 负向环视守两端；航司
        // 代码可数字开头（9C 春秋/3U 川航/8L 祥鹏），
        // 逐个候选验「前两字符含字母」，把日期数字串
        // （202611…）跳过去。
        String flightNo = null;
        Matcher fm = Pattern.compile(
                "(?<![A-Za-z0-9])([A-Z0-9]{2}\\d{3,4})(?![0-9])")
                .matcher(s);
        while (fm.find()) {
            String cand = fm.group(1);
            if (Character.isLetter(cand.charAt(0))
                    || Character.isLetter(cand.charAt(1))) {
                flightNo = cand;
                break;
            }
        }
        if (flightNo == null) {
            return null;
        }
        String route = null;
        Matcher rm = Pattern.compile(
                "([\\u4e00-\\u9fa5]{2,5})\\s*(?:→|->|—|至|飞往)"
                        + "\\s*([\\u4e00-\\u9fa5]{2,5})")
                .matcher(s);
        if (rm.find()) {
            route = cleanPlace(rm.group(1)) + " → "
                    + cleanPlace(rm.group(2));
        } else {
            // 箭头被括号/机场后缀隔断时，用「X机场」兜底
            List<String> airports = new ArrayList<>();
            Matcher am = Pattern.compile(
                    "([\\u4e00-\\u9fa5]{2,5}?)机场").matcher(s);
            while (am.find() && airports.size() < 2) {
                String ap = cleanPlace(am.group(1).replaceAll(
                        "^(到达|抵达|飞往|前往)", ""));
                if (ap != null && ap.length() >= 2
                        && !airports.contains(ap)) {
                    airports.add(ap);
                }
            }
            if (airports.size() >= 2) {
                route = airports.get(0) + " → " + airports.get(1);
            }
        }
        int[] date = findDate(s);
        int[] time = findTime(s, "起飞", "出发");
        String gate = find(s, "登机口[:：]?\\s*([0-9A-Za-z]+)");
        String seat = find(s, "座位(?:号)?[:：]?\\s*(\\d{1,3}[A-Z])");
        String cabin = find(s, "(头等舱|公务舱|商务舱|经济舱)");
        Card c = base("flight", pkg, when);
        c.title = flightNo
                + (route != null ? " · " + route : " 航班");
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        if (time != null) {
            sub.append(timeLabel(time)).append(" 起飞");
        }
        if (gate != null) {
            sub.append(" · 登机口 ").append(gate);
        }
        if (seat != null) {
            sub.append(" · 座位 ").append(seat);
        }
        if (cabin != null) {
            sub.append(" · ").append(cabin);
        }
        c.sub = sub.toString();
        c.extra = "";
        c.eventTime = buildTime(date, time);
        c.id = "flight:" + flightNo + "|" + dateLabel(date)
                + "|" + timeLabel(time);
        // v606: 同票指纹——航班+日期+座位（同航班不
        // 同座位 = 不同票）；没座位退到起飞时间。
        c.fp = "flight|" + flightNo + "|" + dateLabel(date)
                + "|" + (seat != null ? seat : timeLabel(time));
        // v774 核心计数：航班号 + 时间 + 双机场
        // （地点组）+ 座位。
        c.cores = 1 + (time != null ? 1 : 0)
                + (route != null ? 1 : 0)
                + (seat != null ? 1 : 0);
        return c;
    }

    // ---------- 电影票（v766） ----------

    /** v766: 电影票——猫眼/淘票票/影院出票通知。
     * 关键字段门：片名 + 开场时间缺一不认（宁漏
     * 不误）。字段落位（BubbleWindow 票面反解同
     * 约定）：title=《片名》；sub 首段「日期 时
     * 间 开场」，其后依次 · 影院 · 影厅 · 座位；
     * extra=「取票码 X」；copyText=取票码；
     * eventTime=开场绝对时间戳（走现有通道，票
     * 类自动提醒同口径覆盖）。同票指纹：片名+
     * 影院+场次时间+座位（沿 v606 口径，同票更
     * 新并卡）。 */
    private static Card tryMovie(String s, String pkg,
            long when) {
        if (!(s.contains("电影") || s.contains("影院")
                || s.contains("影城") || s.contains("影厅")
                || s.contains("猫眼") || s.contains("淘票票")
                || s.contains("观影") || s.contains("场次")
                || s.contains("取票码"))) {
            return null;
        }
        // v774: 演出强信号让行给演出票（tryShow）
        // ——演唱会出票通知同样是《》+时间+取票
        // 码，与电影票只差影院/开场字样；满是开
        // 演/演唱会字样又没有影院语境的不是电影
        // 票，别抢在 tryShow 前面吞掉。
        if ((s.contains("开演") || s.contains("演唱会")
                || s.contains("音乐会") || s.contains("话剧")
                || s.contains("舞台剧") || s.contains("脱口秀")
                || s.contains("相声"))
                && !s.contains("开场")
                && !s.contains("影院")
                && !s.contains("影城")
                && !s.contains("影厅")) {
            return null;
        }
        String name = find(s, "《([^》]{1,40})》");
        if (name == null) {
            name = find(s,
                    "(?:片名|影片)[:：]?\\s*([^\\s，,。·]{2,20})");
        }
        if (name == null) {
            return null;
        }
        name = name.trim();
        if (name.isEmpty()) {
            return null;
        }
        int[] date = findDate(s);
        int[] time = findTime(s, "开场", "场次", "放映",
                "开映");
        if (time == null) {
            return null;
        }
        // 影院：X影城/X影院（可带括号分店名）；剥
        // 黏连介词，「电影院」这种泛称不算影院名。
        String cinema = find(s,
                "([\\u4e00-\\u9fa5A-Za-z0-9·]{2,20}?"
                        + "(?:影城|影院)"
                        + "(?:[（(][^）)]{1,12}[）)])?)");
        if (cinema != null) {
            cinema = cleanPlace(cinema);
            if (cinema != null && cinema.length() > 3
                    && (cinema.startsWith("到")
                            || cinema.startsWith("去"))) {
                cinema = cinema.substring(1);
            }
            if (cinema == null || cinema.length() < 3
                    || "电影院".equals(cinema)) {
                cinema = null;
            }
        }
        if (cinema == null) {
            cinema = find(s,
                    "(?:影院|影城)[:：]\\s*([^，,。\\n]{2,24})");
            if (cinema != null) {
                cinema = cleanPlace(cinema.trim());
            }
        }
        // 影厅：标签优先，其次特征写法。
        String hall = find(s,
                "影厅[:：]?\\s*([^，,。\\s]{1,12})");
        if (hall == null) {
            hall = find(s,
                    "(IMAX\\s*厅|\\d{1,2}\\s*号[^，,。\\s]{0,6}厅"
                            + "|杜比[^，,。\\s]{0,6}厅"
                            + "|激光厅|巨幕厅|4DX\\s*厅)");
            if (hall != null) {
                hall = hall.replace(" ", "");
            }
        }
        // 座位：可多张连排（8排12座、8排13座）。
        String seat = null;
        Matcher seatM = Pattern.compile(
                "(\\d{1,2})\\s*排\\s*(\\d{1,2})\\s*座")
                .matcher(s);
        StringBuilder seatSb = new StringBuilder();
        while (seatM.find()) {
            String one = seatM.group(1) + "排"
                    + seatM.group(2) + "座";
            if (seatSb.indexOf(one) >= 0) {
                continue;
            }
            if (seatSb.length() > 0) {
                seatSb.append("、");
            }
            seatSb.append(one);
            if (seatSb.length() > 40) {
                break;
            }
        }
        if (seatSb.length() > 0) {
            seat = seatSb.toString();
        }
        String code = find(s,
                "取票(?:码|号)[:：]?\\s*([0-9A-Za-z]{4,16})");
        Card c = base("movie", pkg, when);
        c.title = "《" + name + "》";
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        sub.append(timeLabel(time)).append(" 开场");
        if (cinema != null) {
            sub.append(" · ").append(cinema);
        }
        if (hall != null) {
            sub.append(" · ").append(hall);
        }
        if (seat != null) {
            sub.append(" · ").append(seat);
        }
        c.sub = sub.toString();
        c.extra = code != null ? "取票码 " + code : "";
        c.copyText = code;
        c.eventTime = buildTime(date, time);
        c.id = "movie:" + name + "|"
                + (cinema != null ? cinema : "") + "|"
                + dateLabel(date) + "|" + timeLabel(time);
        c.fp = "movie|" + name + "|"
                + (cinema != null ? cinema : "") + "|"
                + dateLabel(date) + " " + timeLabel(time)
                + "|" + (seat != null ? seat : "");
        // v774 核心计数：片名 + 开场时间 + 影院
        // （地点组）+ 座位 + 取票码。
        c.cores = 1 + (time != null ? 1 : 0)
                + (cinema != null ? 1 : 0)
                + (seat != null ? 1 : 0)
                + (code != null ? 1 : 0);
        return c;
    }

    // ---------- 演出票（v774） ----------

    /** v774: 演出票——大麦/猫眼演出/票牛的演唱
     * 会、话剧、脱口秀等出票通知。上下文门 +
     * 硬门：演出名（《》优先，其次演出/剧目标
     * 签）与开演时间两者齐全才认。字段落位与
     * 电影票同约定：title=《演出名》；sub 首段
     * 「日期 时间 开演」，其后 · 场馆 · 座位；
     * extra=「取票码 X」；copyText=取票码；
     * eventTime=开演绝对时间（票类自动提醒同
     * 口径覆盖）。指纹 show|演出名|场馆|日期
     * 时间|座位。 */
    private static Card tryShow(String s, String pkg,
            long when) {
        if (!(s.contains("演出") || s.contains("演唱会")
                || s.contains("音乐会") || s.contains("话剧")
                || s.contains("舞台剧") || s.contains("脱口秀")
                || s.contains("相声") || s.contains("大麦")
                || s.contains("猫眼演出") || s.contains("票牛")
                || s.contains("场馆") || s.contains("体育馆")
                || s.contains("剧院") || s.contains("大剧院")
                || s.contains("音乐厅"))) {
            return null;
        }
        String name = find(s, "《([^》]{1,40})》");
        if (name == null) {
            name = find(s,
                    "(?:演出|剧目|节目|演出名称)[:：]\\s*([^\\s，,。·]{2,24})");
        }
        if (name == null) {
            return null;
        }
        name = name.trim();
        if (name.isEmpty()) {
            return null;
        }
        int[] date = findDate(s);
        int[] time = findTime(s, "开演", "开场", "开唱",
                "演出");
        if (time == null) {
            return null;
        }
        // 场馆：标签优先，其次场所后缀（体育馆/
        // 剧院/音乐厅/演艺中心…），剥黏连介词。
        String venue = find(s,
                "(?:场馆|演出场馆|地点|举办地)[:：]\\s*([^，,。\\n]{2,24})");
        if (venue != null) {
            venue = cleanPlace(venue.trim());
        }
        if (venue == null) {
            venue = find(s,
                    "([\\u4e00-\\u9fa5A-Za-z0-9·]{2,20}?"
                            + "(?:体育馆|体育场|大剧院|剧院"
                            + "|音乐厅|剧场|演艺中心|文化中心"
                            + "|会展中心|大舞台)"
                            + "(?:[（(][^）)]{1,12}[）)])?)");
            if (venue != null) {
                venue = cleanPlace(venue);
            }
        }
        // 座位：标签优先，其次分区（内场A区）与
        // 排座（可多张）拼合，再退区域标签。
        String seat = find(s,
                "(?:座位|座位号)[:：]?\\s*([^，,。\\s]{1,16})");
        if (seat == null) {
            String zone = find(s,
                    "(内场[^，,。\\s]{0,6}区|看台[^，,。\\s]{0,6}区)");
            Matcher seatM = Pattern.compile(
                    "(\\d{1,2})\\s*排\\s*(\\d{1,2})\\s*座")
                    .matcher(s);
            StringBuilder seatSb = new StringBuilder();
            while (seatM.find()) {
                String one = seatM.group(1) + "排"
                        + seatM.group(2) + "座";
                if (seatSb.indexOf(one) >= 0) {
                    continue;
                }
                if (seatSb.length() > 0) {
                    seatSb.append("、");
                }
                seatSb.append(one);
                if (seatSb.length() > 40) {
                    break;
                }
            }
            String seats = seatSb.length() > 0
                    ? seatSb.toString() : null;
            if (zone != null && seats != null) {
                seat = zone + seats;
            } else if (zone != null) {
                seat = zone;
            } else {
                seat = seats;
            }
        }
        if (seat == null) {
            seat = find(s,
                    "区域[:：]?\\s*([^，,。\\s]{1,16})");
        }
        String code = find(s,
                "取票(?:码|号)[:：]?\\s*([0-9A-Za-z]{4,16})");
        Card c = base("show", pkg, when);
        c.title = "《" + name + "》";
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        sub.append(timeLabel(time)).append(" 开演");
        if (venue != null) {
            sub.append(" · ").append(venue);
        }
        if (seat != null) {
            sub.append(" · ").append(seat);
        }
        c.sub = sub.toString();
        c.extra = code != null ? "取票码 " + code : "";
        c.copyText = code;
        c.eventTime = buildTime(date, time);
        c.id = "show:" + name + "|"
                + (venue != null ? venue : "") + "|"
                + dateLabel(date) + "|" + timeLabel(time);
        c.fp = "show|" + name + "|"
                + (venue != null ? venue : "") + "|"
                + dateLabel(date) + " " + timeLabel(time)
                + "|" + (seat != null ? seat : "");
        // v774 核心计数：演出名 + 开演时间 + 场馆
        // （地点组）+ 座位 + 取票码。
        c.cores = 1 + (time != null ? 1 : 0)
                + (venue != null ? 1 : 0)
                + (seat != null ? 1 : 0)
                + (code != null ? 1 : 0);
        return c;
    }

    // ---------- 汽车票（v774） ----------

    /** v774: 汽车票——巴巴快巴/巴士管家/携程汽
     * 车票等客运出票通知。上下文门 + 硬门：出
     * 发站、到达站、发车时间三者齐全才认。字
     * 段落位与火车票同约定：title=「班次 · 出
     * 发站 → 到达站」（认不出班次用「汽车
     * 票」）；sub 首段「日期 时间 发车」，其
     * 后 · 座位；extra=「检票口 X · 取票码/乘
     * 车码 X」；copyText=码；eventTime=发车绝
     * 对时间。指纹 bus|出发站|到达站|日期 时
     * 间|座位。 */
    private static Card tryBus(String s, String pkg,
            long when) {
        if (!(s.contains("汽车票") || s.contains("客运")
                || s.contains("巴士") || s.contains("大巴")
                || s.contains("长途汽车") || s.contains("汽车站")
                || s.contains("客运站") || s.contains("巴巴快巴")
                || s.contains("携程汽车票")
                || s.contains("巴士管家"))) {
            return null;
        }
        String from = find(s,
                "(?:出发站|上车站|始发站|上车点)[:：]?\\s*([^，,。\\s→]{2,16})");
        String to = find(s,
                "(?:到达站|下车站|终点站|目的站|下车点)[:：]?\\s*([^，,。\\s→]{2,16})");
        if (from == null || to == null) {
            Matcher rm = Pattern.compile(
                    "([\\u4e00-\\u9fa5A-Za-z0-9]{2,14}?"
                            + "(?:站|枢纽|客运中心))"
                            + "\\s*(?:→|->|—|至)\\s*"
                            + "([\\u4e00-\\u9fa5A-Za-z0-9]{2,14}?"
                            + "(?:站|枢纽|客运中心))")
                    .matcher(s);
            if (rm.find()) {
                if (from == null) {
                    from = rm.group(1);
                }
                if (to == null) {
                    to = rm.group(2);
                }
            }
        }
        if (from == null || to == null) {
            return null;
        }
        from = cleanPlace(from);
        to = cleanPlace(to);
        if (from == null || to == null
                || from.length() < 2 || to.length() < 2
                || from.equals(to)) {
            return null;
        }
        int[] date = findDate(s);
        int[] time = findTime(s, "发车", "出发", "开车");
        if (time == null) {
            return null;
        }
        String shift = find(s,
                "(?:班次|车次)[:：]?\\s*([A-Za-z0-9\\u4e00-\\u9fa5]{2,14})");
        String seat = find(s,
                "(?:座位|座号)[:：]?\\s*(\\d{1,3}\\s*号)");
        if (seat == null) {
            seat = find(s, "(\\d{1,2})\\s*号座");
            if (seat != null) {
                seat = seat + "座";
            }
        }
        String gate = find(s,
                "检票口[:：]?\\s*([0-9A-Za-z]+)");
        String codeLabel = null;
        String code = null;
        Matcher cm = Pattern.compile(
                "(取票码|乘车码)[:：]?\\s*([0-9A-Za-z]{4,16})")
                .matcher(s);
        if (cm.find()) {
            codeLabel = cm.group(1);
            code = cm.group(2);
        }
        Card c = base("bus", pkg, when);
        c.title = (shift != null ? shift : "汽车票")
                + " · " + from + " → " + to;
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        sub.append(timeLabel(time)).append(" 发车");
        if (seat != null) {
            sub.append(" · ").append(seat);
        }
        c.sub = sub.toString();
        StringBuilder ex = new StringBuilder();
        if (gate != null) {
            ex.append("检票口 ").append(gate);
        }
        if (code != null) {
            if (ex.length() > 0) {
                ex.append(" · ");
            }
            ex.append(codeLabel).append(" ").append(code);
        }
        c.extra = ex.toString();
        c.copyText = code;
        c.eventTime = buildTime(date, time);
        c.id = "bus:" + (shift != null ? shift : "")
                + "|" + from + ">" + to + "|"
                + dateLabel(date) + "|" + timeLabel(time);
        c.fp = "bus|" + from + "|" + to + "|"
                + dateLabel(date) + " " + timeLabel(time)
                + "|" + (seat != null ? seat : "");
        // v774 核心计数：班次（标题兜底「汽车票」
        // 不算）+ 发车时间 + 双站（地点组，硬门已
        // 保证齐）+ 座位 + 码。
        c.cores = (shift != null ? 1 : 0)
                + (time != null ? 1 : 0) + 1
                + (seat != null ? 1 : 0)
                + (code != null ? 1 : 0);
        return c;
    }

    // ---------- 门票（v774） ----------

    /** v774: 门票——美团/携程/飞猪的景点、展
     * 览、赛事门票（船票不做）。上下文门 + 硬
     * 门：名称与使用日期（或入园/开赛时间）两
     * 者齐全才认。防串门：带开演/演唱会/话剧
     * 等演出强信号的直接让行给演出票（tryShow
     * 本就排在前面，这里再堵 tryParseAs 的直
     * 达路）。字段：title=门票名称；sub 首段
     * 「日期 [时间 入园/开赛]」，其后 · 地点 ·
     * 份数（有才写）；extra=「入园码/取票码
     * X」；copyText=码；eventTime 只有日期没
     * 时刻时按当天 09:00 排（提醒提前量照常
     * 扣）。指纹 ticket|名称|地点|日期|码。 */
    private static Card tryTicket(String s, String pkg,
            long when) {
        if (!(s.contains("门票") || s.contains("景点")
                || s.contains("景区") || s.contains("展览")
                || s.contains("博物馆") || s.contains("赛事")
                || s.contains("球赛") || s.contains("入园")
                || s.contains("游玩日期") || s.contains("大麦")
                || s.contains("美团门票") || s.contains("携程门票")
                || s.contains("飞猪"))) {
            return null;
        }
        if (s.contains("开演") || s.contains("演唱会")
                || s.contains("音乐会") || s.contains("话剧")
                || s.contains("舞台剧") || s.contains("脱口秀")
                || s.contains("相声")) {
            return null;
        }
        String name = find(s,
                "(?:景点|景区|门票名称|项目|活动)[:：]\\s*([^，,。\\n]{2,24})");
        if (name == null) {
            name = find(s, "《([^》]{1,40})》");
        }
        if (name == null) {
            name = find(s,
                    "([\\u4e00-\\u9fa5A-Za-z0-9·]{2,20}?"
                            + "(?:景区|景点|博物馆|展览馆"
                            + "|海洋公园|动物园|植物园|欢乐谷"
                            + "|乐园|科技馆|美术馆))");
            if (name != null) {
                name = cleanPlace(name);
            }
        }
        if (name == null) {
            return null;
        }
        name = name.trim();
        if (name.endsWith("门票") && name.length() > 2) {
            name = name.substring(0, name.length() - 2);
        }
        if (name.isEmpty()) {
            return null;
        }
        int[] date = findDate(s);
        if (date == null) {
            return null;
        }
        int[] time = findTime(s, "入园", "开赛", "开始",
                "开场");
        String place = find(s,
                "(?:地点|场馆|地址|入园地点)[:：]\\s*([^，,。\\n]{2,30})");
        if (place != null) {
            place = cleanPlace(place.trim());
        }
        if (place == null) {
            place = find(s,
                    "([\\u4e00-\\u9fa5A-Za-z0-9·]{2,20}?"
                            + "(?:体育场|体育馆|展览馆|博物馆"
                            + "|景区|乐园|公园)"
                            + "(?:[（(][^）)]{1,12}[）)])?)");
            if (place != null) {
                place = cleanPlace(place);
            }
            if (place != null && place.equals(name)) {
                place = null;
            }
        }
        String count = find(s, "(\\d{1,2})\\s*张");
        if (count != null) {
            count = count + "张";
        } else {
            count = find(s, "(\\d{1,2})\\s*份");
            if (count != null) {
                count = count + "份";
            }
        }
        String codeLabel = null;
        String code = null;
        Matcher cm = Pattern.compile(
                "(入园码|取票码|入园凭证|电子票号)[:：]?\\s*([0-9A-Za-z]{4,16})")
                .matcher(s);
        if (cm.find()) {
            codeLabel = cm.group(1);
            code = cm.group(2);
            if (!"入园码".equals(codeLabel)
                    && !"取票码".equals(codeLabel)) {
                codeLabel = "入园码";
            }
        }
        boolean match = s.contains("赛事")
                || s.contains("球赛") || s.contains("开赛");
        Card c = base("ticket", pkg, when);
        c.title = name;
        StringBuilder sub = new StringBuilder();
        sub.append(dateLabel(date));
        if (time != null) {
            sub.append(" ").append(timeLabel(time))
                    .append(match ? " 开赛" : " 入园");
        }
        if (place != null) {
            sub.append(" · ").append(place);
        }
        if (count != null) {
            sub.append(" · ").append(count);
        }
        c.sub = sub.toString();
        c.extra = code != null ? codeLabel + " " + code : "";
        c.copyText = code;
        // 只有日期没时刻：按当天 09:00 排。
        c.eventTime = time != null
                ? buildTime(date, time)
                : buildTime(date, new int[]{9, 0});
        c.id = "ticket:" + name + "|" + dateLabel(date)
                + "|" + (code != null ? code
                        : timeLabel(time));
        c.fp = "ticket|" + name + "|"
                + (place != null ? place : "") + "|"
                + dateLabel(date) + "|"
                + (code != null ? code : "");
        // v774 核心计数：名称 + 使用日期（时间，
        // 硬门已保证）+ 地点 + 码。门票无座位核
        // 心，满格 4。
        c.cores = 1 + 1 + (place != null ? 1 : 0)
                + (code != null ? 1 : 0);
        return c;
    }

    // ---------- 会议（v1063） ----------

    /** v1063: 会议语义门——明确会议词才进会议解
     * 析（与各票类的上下文门同规矩）。先把「会
     * 议室/会议厅」抠掉再判：那是地点词，快递
     * 到驿站、促销文案里单独出现它不算有会议
     * （真机离线自测实锤两条误报）。 */
    private static boolean hasMeetingContext(String s) {
        String t = s.replace("会议室", "")
                .replace("会议厅", "");
        return t.contains("会议") || t.contains("开会")
                || t.contains("例会") || t.contains("评审会")
                || t.contains("面试邀请")
                || t.contains("面试通知")
                || t.contains("研讨会")
                || t.contains("讨论会")
                || t.contains("座谈会")
                || t.contains("站会") || t.contains("晨会")
                || t.contains("周会") || t.contains("月会")
                || t.contains("汇报会")
                || t.contains("培训会")
                || t.contains("碰头会")
                || t.contains("沟通会")
                || t.contains("同步会")
                || t.contains("启动会")
                || t.contains("复盘会")
                || t.contains("董事会");
    }

    /** v1063: 会议日期——先认显式日期；没有时认
     * 今天/明天/后天相对日（会议通知最常见的写
     * 法，票类不用这条）。返回 findDate 同格式
     * （年缺省 0）。 */
    private static int[] meetingDate(String s) {
        int[] d = findDate(s);
        if (d != null) {
            return d;
        }
        int add = -1;
        if (s.contains("今天") || s.contains("今日")) {
            add = 0;
        } else if (s.contains("明天")
                || s.contains("明日")) {
            add = 1;
        } else if (s.contains("后天")) {
            add = 2;
        }
        if (add < 0) {
            return null;
        }
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, add);
        return new int[]{0, c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH)};
    }

    /** v1063: 会议主题清洗——剥黏连的邀请/介词
     * 前缀与日期前缀、尾巴上的「通知/提醒」字
     * 样、书名号；泛称（会议/会议通知之类）与带
     * 时间冒号的残渣不算主题，返回 null。 */
    private static String cleanTopic(String t) {
        if (t == null) {
            return null;
        }
        t = t.replace("《", "").replace("》", "")
                .trim();
        // 「张三邀请你参加…」整段被短语正则吃进
        // 来时，先把发起人+邀请前缀整段剥掉。
        t = t.replaceFirst(
                "^[^，,。；;、]{0,12}?邀请(?:你|您)?参加(?:的)?",
                "");
        String[] pres = {"邀请你参加", "邀请您参加",
                "邀请参加", "诚邀参加", "请参加",
                "参加", "召开", "举行", "关于", "有关",
                "原定", "原计划"};
        for (int round = 0; round < 2; round++) {
            for (String p : pres) {
                if (t.startsWith(p)
                        && t.length() > p.length() + 1) {
                    t = t.substring(p.length()).trim();
                }
            }
            t = t.replaceFirst(
                    "^(今天|明天|后天|今日|明日)"
                            + "(上午|下午|晚上|早上|中午)?的?",
                    "");
            // 取消/改期通知爱写「原定12月8日
            // 14:00的产品评审会」——短语正则从
            // 冒号后起抓，主题头上会粘日期/时刻
            // 残渣（00的…），剥掉才能和原卡的
            // 主题归一对上（撤卡/改期靠它找卡）。
            t = t.replaceFirst(
                    "^\\d{1,2}月\\d{1,2}[日号]", "");
            t = t.replaceFirst("^\\d{1,2}:\\d{2}", "");
            t = t.replaceFirst("^\\d{1,4}的", "");
        }
        String[] sufs = {"邀请函", "的通知", "通知",
                "提醒"};
        for (String sf : sufs) {
            if (t.endsWith(sf)
                    && t.length() > sf.length() + 1) {
                t = t.substring(0,
                        t.length() - sf.length()).trim();
            }
        }
        if (t.length() < 2 || t.length() > 40
                || t.contains(":") || t.contains("：")
                || t.contains("邀请")
                || "会议".equals(t) || "开会".equals(t)
                || "会议通知".equals(t)
                || "开会通知".equals(t)
                || "会议提醒".equals(t)
                || "会议邀请".equals(t)
                // 平台/媒介名是开会方式、不是主题。
                || "腾讯会议".equals(t)
                || "钉钉会议".equals(t)
                || "飞书会议".equals(t)
                || "线上会议".equals(t)
                || "视频会议".equals(t)
                || "电话会议".equals(t)) {
            return null;
        }
        return t;
    }

    /** v1063: 会议——短信/微信/钉钉/邮件等渠道的
     * 会议邀请与通知（来源不限）。上下文门（会
     * 议语义）+ 硬门（可解析的开始时间，日期可
     * 缺省/相对日）两者齐全才认，无时间不落卡
     * 防误报。字段落位：title=会议主题（抠不到
     * 退「线上会议/会议」）；sub 首段「日期 时
     * 间 开始」，其后 · 地点（线上无地点写「线
     * 上会议」）；extra=「发起人 X · 会议号
     * N」；copyText=会议号（无号退入会链接）；
     * eventTime=开始时刻；endTime=原文给了时
     * 间段/结束时刻/时长才有。指纹 meeting|主
     * 题归一|日期 时间（无主题退来源包名+时
     * 间）——改期靠 BubbleWindow 的改期支按主
     * 题归一找原卡更新，不靠指纹相等。核心计
     * 数：主题 + 时间 + 地点组（地点或线上）+
     * 发起人，满格 4。 */
    private static Card tryMeeting(String s, String pkg,
            long when) {
        if (!hasMeetingContext(s)) {
            return null;
        }
        int[] date = meetingDate(s);
        int[] time = findTime(s, "开始", "召开", "举行",
                "开会");
        if (time == null) {
            return null;
        }
        boolean pm = s.contains("下午")
                || s.contains("晚上");
        if (pm && time[0] >= 1 && time[0] < 12) {
            time = new int[]{time[0] + 12, time[1]};
        }
        // 结束时间：时间段写法优先，其次「结束/
        // 散会」附近，再退时长推算；与开始时刻相
        // 同的当没抠到（findTime 的全局兜底会把
        // 开始时间又报一遍）。
        int[] endT = null;
        Matcher em = Pattern.compile(
                "(\\d{1,2})[:：](\\d{2})\\s*[-~～—–至]\\s*"
                        + "(\\d{1,2})[:：](\\d{2})")
                .matcher(s);
        if (em.find()) {
            endT = new int[]{Integer.parseInt(em.group(3)),
                    Integer.parseInt(em.group(4))};
        }
        if (endT == null) {
            int[] cand = findTime(s, "结束", "散会");
            if (cand != null
                    && (cand[0] != time[0]
                            || cand[1] != time[1])) {
                endT = cand;
            }
        }
        if (endT != null && pm && endT[0] >= 1
                && endT[0] < 12) {
            endT = new int[]{endT[0] + 12, endT[1]};
        }
        Integer durH = null;
        if (endT == null) {
            String dh = find(s,
                    "(?:时长|预计)\\s*(\\d{1,2})\\s*(?:小时|个小时|h)");
            if (dh != null) {
                try {
                    durH = Integer.parseInt(dh);
                } catch (Throwable ignored) {
                }
            }
        }
        // 主题：书名号 → 标签 → 邀请句式 → 以会
        // 议词收尾的名词短语，逐级退。
        String topic = find(s, "《([^》]{1,40})》");
        topic = cleanTopic(topic);
        if (topic == null) {
            topic = cleanTopic(find(s,
                    "(?:会议主题|会议名称|主题|议题)[:：]\\s*([^\\n，,。；;]{2,40})"));
        }
        if (topic == null) {
            topic = cleanTopic(find(s,
                    "邀请(?:你|您)?参加(?:的)?\\s*([^，,。；;]{2,36})"));
        }
        if (topic == null) {
            // 逐个候选验：以具体会种收尾（评审
            // 会/讨论会/例会…）的优先；以泛称
            // 「会议」收尾的多半是平台名/语境词
            // （腾讯会议之类），只作兜底。
            Matcher tm = Pattern.compile(
                    "([\\u4e00-\\u9fa5A-Za-z0-9·]{2,24}?"
                            + "(?:会议|例会|评审会|研讨会"
                            + "|讨论会|座谈会|启动会|复盘会"
                            + "|沟通会|同步会|碰头会|站会"
                            + "|晨会|周会|月会|汇报会|培训会"
                            + "|董事会|面试))")
                    .matcher(s);
            String fallback = null;
            while (tm.find()) {
                String cand = cleanTopic(tm.group(1));
                if (cand == null) {
                    continue;
                }
                if (tm.group(1).endsWith("会议")) {
                    if (fallback == null) {
                        fallback = cand;
                    }
                    continue;
                }
                topic = cand;
                break;
            }
            if (topic == null) {
                topic = fallback;
            }
        }
        // 地点：标签优先，其次会议室类场所名。
        String place = find(s,
                "(?:会议地点|开会地点|地点|地址)[:：]\\s*([^，,。\\n；;]{2,24})");
        if (place != null) {
            place = cleanPlace(place.trim());
            if (place != null && place.length() > 24) {
                place = place.substring(0, 24);
            }
        }
        if (place == null) {
            place = find(s,
                    "([\\u4e00-\\u9fa5A-Za-z0-9]{1,14}?"
                            + "(?:会议室|会议厅|报告厅"
                            + "|多功能厅)"
                            + "(?:[（(][^）)]{1,10}[）)])?)");
            if (place != null) {
                place = cleanPlace(place);
            }
        }
        boolean online = s.contains("腾讯会议")
                || s.contains("钉钉会议")
                || s.contains("飞书会议")
                || s.contains("线上会议")
                || s.contains("视频会议")
                || s.contains("电话会议")
                || s.contains("网络会议")
                || s.contains("远程会议")
                || s.contains("Zoom")
                || s.contains("ZOOM");
        String meetNo = find(s,
                "(?:会议号|会议ID|会议 Id|入会码)[:：]?\\s*([0-9][0-9 ]{5,18}[0-9])");
        if (meetNo != null) {
            meetNo = meetNo.replace(" ", "");
        }
        String meetLink = find(s,
                "(https?://[^\\s，,。；;）)]{6,80})");
        if (meetLink != null
                && !(meetLink.contains("meeting")
                        || meetLink.contains("tencent")
                        || meetLink.contains("dingtalk")
                        || meetLink.contains("feishu")
                        || meetLink.contains("lark")
                        || meetLink.contains("zoom"))) {
            meetLink = null;
        }
        if (meetNo != null || meetLink != null) {
            online = true;
        }
        String organizer = find(s,
                "(?:发起人|组织者|主持人|邀请人|召集人)[:：]\\s*([^，,。\\n；;]{2,12})");
        if (organizer != null) {
            organizer = organizer.trim();
        }
        if (organizer == null) {
            organizer = find(s,
                    "([\\u4e00-\\u9fa5A-Za-z0-9]{2,10})邀请(?:你|您)参加");
        }
        Card c = base("meeting", pkg, when);
        c.title = topic != null ? topic
                : (online ? "线上会议" : "会议");
        StringBuilder sub = new StringBuilder();
        if (date != null) {
            sub.append(dateLabel(date)).append(" ");
        }
        sub.append(timeLabel(time)).append(" 开始");
        if (place != null) {
            sub.append(" · ").append(place);
        } else if (online) {
            sub.append(" · 线上会议");
        }
        c.sub = sub.toString();
        StringBuilder ex = new StringBuilder();
        if (organizer != null) {
            ex.append("发起人 ").append(organizer);
        }
        if (meetNo != null) {
            if (ex.length() > 0) {
                ex.append(" · ");
            }
            ex.append("会议号 ").append(meetNo);
        } else if (meetLink != null) {
            if (ex.length() > 0) {
                ex.append(" · ");
            }
            ex.append("入会链接 ").append(meetLink);
        }
        c.extra = ex.toString();
        c.copyText = meetNo != null ? meetNo : meetLink;
        c.eventTime = buildTime(date, time);
        if (endT != null) {
            long et = buildTime(date, endT);
            if (et > c.eventTime) {
                c.endTime = et;
            }
        } else if (durH != null && durH > 0
                && durH <= 12) {
            c.endTime = c.eventTime
                    + durH * 3600_000L;
        }
        String topicKey = topic != null
                ? topic.replaceAll("\\s+", "")
                : "src:" + pkg;
        String dl = date != null ? dateLabel(date) : "";
        c.id = "meeting:" + topicKey + "|" + dl + "|"
                + timeLabel(time);
        c.fp = "meeting|" + topicKey + "|" + dl + " "
                + timeLabel(time);
        // v1063 核心计数：主题 + 时间（硬门已保
        // 证）+ 地点组（地点或线上居一）+ 发起人。
        c.cores = (topic != null ? 1 : 0) + 1
                + (place != null || online ? 1 : 0)
                + (organizer != null ? 1 : 0);
        return c;
    }

    // ---------- 快递 ----------

    private static Card tryCourier(String s, String pkg,
            long when) {
        if (!(s.contains("快递") || s.contains("物流")
                || s.contains("快件") || s.contains("运单")
                || s.contains("单号") || s.contains("驿站")
                || s.contains("派送") || s.contains("签收"))) {
            return null;
        }
        // v1303: 取件码先抽——码和单号可能在同一条短信里，
        // 也可能只有取件码、没有单号（菜鸟驿站「凭 14-3-9952
        // 取件」）。取件码优先，验证码不算。
        String pickupCode = null;
        String pickupLabel = null;
        try {
            String[] found = BubbleWindow.extractCode("", s);
            if (found != null && found.length >= 2
                    && found[0] != null && !found[0].isEmpty()
                    && isPickupCodeLabel(found[1])) {
                pickupCode = found[0];
                pickupLabel = found[1];
            }
        } catch (Throwable ignored) {
        }
        // 带字母前缀的先认（公司可定）；纯数字单号两端
        // 加数字边界守卫，防截进更长的数字串里。
        String no = find(s,
                "(SF\\d{12,15}|YT\\d{10,13}|YTO\\d{10,13}"
                        + "|ZTO\\d{10,14}|JT\\d{10,13}"
                        + "|JD[A-Z0-9]{9,15}|EMS\\d{9,13})");
        if (no == null) {
            // v1248: 纯数字单号放宽到 12–18 位（与
            // aiCardPlausible / aiImagePlausible 的
            // \d{12,18} 对齐）——韵达 15 位单号
            // 321519977673818 要能认出。
            // v1303: 106 开头的短信网关号不认作单号
            // （106xx 是短信平台号段，正经快递单号不
            // 会以 106 开头；发件方号码在标题里，会被
            // 这路误认——2026-12-17 菜鸟驿站短信实证，
            // 106890441112725 是发件方号码不是单号）。
            no = find(s, "(?<!\\d)(?!106)(\\d{12,18})(?!\\d)");
        }
        if (no == null && pickupCode == null) {
            return null;
        }
        String company = "快递";
        if (no != null) {
            if (no.startsWith("SF")) {
                company = "顺丰速运";
            } else if (no.startsWith("YT")) {
                company = "圆通速递";
            } else if (no.startsWith("ZTO") || no.startsWith("YTO")) {
                company = "中通快递";
            } else if (no.startsWith("JT")) {
                company = "极兔速递";
            } else if (no.startsWith("JD")) {
                company = "京东物流";
            } else if (no.startsWith("EMS")) {
                company = "邮政 EMS";
            }
        }
        if ("快递".equals(company)) {
            // 前缀没定下公司时，按正文关键词定。
            if (s.contains("顺丰")) {
                company = "顺丰速运";
            } else if (s.contains("圆通")) {
                company = "圆通速递";
            } else if (s.contains("中通")) {
                company = "中通快递";
            } else if (s.contains("韵达")) {
                company = "韵达快递";
            } else if (s.contains("申通")) {
                company = "申通快递";
            } else if (s.contains("极兔")) {
                company = "极兔速递";
            } else if (s.contains("京东")) {
                company = "京东物流";
            } else if (s.contains("邮政")) {
                company = "邮政快递";
            }
        }
        Card c = base("courier", pkg, when);
        if (no != null) {
            c.title = company + " · 单号 " + no;
            c.copyText = no;
            c.id = "courier:" + no;
            c.fp = c.id;
        } else {
            // v1303: 只有取件码、没有单号——卡上写取件码，
            // 不写单号；id/fp 用取件码＋正文指纹拼，别让
            // 两条取件短信并成一张卡；copyText 放取件码，
            // 不放发件方号码。
            c.title = company + " · " + pickupLabel + " "
                    + pickupCode;
            c.copyText = pickupCode;
            c.id = "courier:code:" + pickupCode + "|"
                    + Integer.toHexString(s.hashCode());
            c.fp = c.id;
        }
        c.sub = s.length() > 60 ? s.substring(0, 60) + "…" : s;
        c.extra = "";
        if (pickupCode != null) {
            c.code = pickupCode;
            c.codeLabel = pickupLabel;
        }
        return c;
    }

    /** v1303: 取件类关键词（与 BubbleWindow.PICKUP_KEYWORDS
     * 同义）——extractCode 也会返回验证码关键词，那种不
     * 能填进 courier 卡的 code。 */
    private static boolean isPickupCodeLabel(String label) {
        if (label == null) {
            return false;
        }
        return label.equals("取货码") || label.equals("取件码")
                || label.equals("提货码") || label.equals("取餐码")
                || label.equals("自提码") || label.equals("寄存码")
                || label.equals("领取码");
    }

    // ---------- 账单 ----------

    private static Card tryBill(String s, String pkg,
            long when) {
        if (!(s.contains("信用卡") || s.contains("账单")
                || s.contains("应还款") || s.contains("最低还款"))) {
            return null;
        }
        String amount = find(s, "([¥￥]\\s*[\\d,]+\\.?\\d*)");
        if (amount == null) {
            amount = find(s, "([\\d,]+\\.\\d{2})\\s*元");
            if (amount != null) {
                amount = "¥" + amount;
            }
        }
        if (amount == null) {
            return null;
        }
        // 到期日：年月日式优先，其次在到期/还款日附近
        // 找 M月d日 或 M/D。
        int[] due = null;
        Matcher dm = Pattern.compile(
                "(?:到期|还款日|最后还款)[^，。]{0,8}?"
                        + "(?:(\\d{4})年)?(\\d{1,2})月(\\d{1,2})[日号]")
                .matcher(s);
        if (dm.find()) {
            due = new int[]{dm.group(1) == null ? 0
                    : Integer.parseInt(dm.group(1)),
                    Integer.parseInt(dm.group(2)),
                    Integer.parseInt(dm.group(3))};
        } else {
            Matcher mm = Pattern.compile(
                    "(?:到期|还款日|最后还款)[^，。]{0,8}?"
                            + "(\\d{1,2})/(\\d{1,2})")
                    .matcher(s);
            if (mm.find()) {
                due = new int[]{0,
                        Integer.parseInt(mm.group(1)),
                        Integer.parseInt(mm.group(2))};
            }
        }
        String bank = find(s, "([\\u4e00-\\u9fa5]{2,6}银行)");
        Card c = base("bill", pkg, when);
        c.title = "信用卡账单 " + amount.replace(" ", "");
        StringBuilder sub = new StringBuilder();
        if (bank != null) {
            sub.append(bank);
        }
        if (due != null) {
            if (sub.length() > 0) {
                sub.append(" · ");
            }
            sub.append(dateLabel(due)).append(" 到期");
        }
        c.sub = sub.toString();
        c.extra = "";
        c.eventTime = due != null ? buildTime(due, null) : 0;
        c.id = "bill:" + pkg + "|" + amount + "|"
                + dateLabel(due);
        c.fp = c.id;
        return c;
    }

    // ---------- v714: AI 补卡可信度门 ----------

    /** v1358: 已知的信息卡种类（批量核对与校对
     * 两路共用：AI 判的种类只有是已知种类，才拿
     * 来纠正本地卡）。 */
    public static boolean isKnownInfoKind(String kind) {
        return "train".equals(kind) || "flight".equals(kind)
                || "courier".equals(kind) || "movie".equals(kind)
                || "show".equals(kind) || "bus".equals(kind)
                || "ticket".equals(kind) || "meeting".equals(kind)
                || "bill".equals(kind);
    }

    /** v1358: 卡种类纠正后 id/fp 跟着换前缀——本地
     * 卡 id 形如 kind:…、fp 形如 kind|…，AI 卡 id
     * 形如 ai:kind:…、fp 形如 ai|kind|…；前缀对不
     * 上（手工卡等）只改种类、不动 id/fp。调用方
     * 负责在 lightInfoCards / lightInfoKeyToId 里
     * 重 key（旧 id 摘掉、新 id 挂上）。 */
    public static void rekeyInfoCardKind(Card card,
            String newKind) {
        if (card == null || newKind == null
                || newKind.isEmpty()) {
            return;
        }
        String oldKind = card.kind;
        card.kind = newKind;
        if (card.id != null) {
            if (oldKind != null
                    && card.id.startsWith(oldKind + ":")) {
                card.id = newKind
                        + card.id.substring(oldKind.length());
            } else if (oldKind != null && card.id.startsWith(
                    "ai:" + oldKind + ":")) {
                card.id = "ai:" + newKind + card.id.substring(
                        3 + oldKind.length());
            }
        }
        if (card.fp != null) {
            if (oldKind != null
                    && card.fp.startsWith(oldKind + "|")) {
                card.fp = newKind
                        + card.fp.substring(oldKind.length());
            } else if (oldKind != null && card.fp.startsWith(
                    "ai|" + oldKind + "|")) {
                card.fp = "ai|" + newKind + card.fp.substring(
                        3 + oldKind.length());
            }
        }
    }

    /** AI 认出的种类要在原文里找到对应种类的硬
     * 证据才放行出卡：快递要有单号或明确的物流状
     * 态、火车票要有车次、机票要有航班号、账单要
     * 有金额+账单词。只有快递公司名或「发货」两
     * 字不算——淘宝促销文案「顺丰发货……【发现更
     * 低价】」曾被 AI 认成快递卡（2026-11-29 wei
     * 实测）。带强促销词又没单号的一律否决。只管
     * AI 产出的卡，本地规则的卡不走这道门。 */
    public static boolean aiCardPlausible(String kind,
            String s) {
        if (kind == null || s == null) {
            return false;
        }
        if ("courier".equals(kind)) {
            boolean waybill = Pattern.compile(
                    "SF\\d{9,15}|[A-Za-z]{2,3}\\d{9,14}"
                            + "|(?<!\\d)\\d{12,18}(?!\\d)",
                    Pattern.CASE_INSENSITIVE)
                    .matcher(s).find();
            if (waybill) {
                return true;
            }
            if (s.contains("发现更低价")
                    || s.contains("为你推荐")
                    || s.contains("种草")
                    || s.contains("秒杀")
                    || s.contains("直降")
                    || s.contains("领券")
                    || s.contains("特价推荐")) {
                return false;
            }
            if (s.contains("已揽收") || s.contains("派送中")
                    || s.contains("已签收")
                    || s.contains("正在派送")
                    || s.contains("已到达")
                    || s.contains("运输中")) {
                return true;
            }
            return s.contains("已发货")
                    && (s.contains("订单")
                            || s.contains("包裹")
                            || s.contains("快件")
                            || s.contains("运单"));
        }
        if ("train".equals(kind)) {
            if (Pattern.compile("[A-Z]\\d{1,4}\\s*次")
                    .matcher(s).find()) {
                return true;
            }
            // v790: 车次后不带「次」的新版票面（如
            // 「V171 上海松江出发」）：车次号在原文
            // 出现且带铁路语境词也算过。
            if (Pattern.compile(
                    "(?<![A-Za-z0-9])[A-Z]\\d{1,4}(?!\\d)")
                    .matcher(s).find()
                    && (s.contains("火车票")
                            || s.contains("火车")
                            || s.contains("高铁")
                            || s.contains("动车")
                            || s.contains("列车")
                            || s.contains("出发"))) {
                return true;
            }
            return (s.contains("订单号")
                    || s.contains("订单编号"))
                    && (s.contains("火车")
                            || s.contains("高铁")
                            || s.contains("列车")
                            || s.contains("车次")
                            || s.contains("动车"));
        }
        if ("flight".equals(kind)) {
            return Pattern.compile("[A-Z]{2}\\d{3,4}")
                    .matcher(s).find()
                    || s.contains("航班号");
        }
        if ("movie".equals(kind)) {
            boolean name = s.contains("《")
                    || s.contains("电影")
                    || s.contains("影院")
                    || s.contains("影城");
            // v805: 详情页选字碎片可能一个场次
            // 词都没有（「4号厅」不是「影厅」、
            // 「取电影票」不是「取票码」），字
            // 段全集齐了也被这道门拦死（雄狮少
            // 年2 真机碎片实锤）。「几排几座」
            // 的座位格式与影院语境同现本身就是
            // 硬证据，同列放行；名称侧语境门不
            // 动，无语境的促销文案照旧拦。
            boolean seat = Pattern.compile(
                    "\\d{1,2}\\s*排\\s*\\d{1,2}\\s*座")
                    .matcher(s).find();
            // v805: 组合语境——wei 实选碎片
            // （乔妍的心事：片名+号厅+日期+
            // 排座+时间段）连名称侧语境词也
            // 一个没有（影院名那行没选上）。
            // 「排座 + 号厅」同现是放映语境
            // 的硬证据组合，认组合不认词表。
            boolean hall = Pattern.compile(
                    "\\d{1,2}\\s*号厅")
                    .matcher(s).find();
            if (seat && hall) {
                return true;
            }
            return name && (s.contains("开场")
                    || s.contains("场次")
                    || s.contains("取票码")
                    || s.contains("影厅")
                    || s.contains("观影")
                    || seat);
        }
        if ("show".equals(kind)) {
            boolean name = s.contains("《")
                    || s.contains("演出")
                    || s.contains("演唱会")
                    || s.contains("话剧");
            return name && (s.contains("开演")
                    || s.contains("开场")
                    || s.contains("场馆")
                    || s.contains("取票码")
                    || s.contains("座位"));
        }
        if ("bus".equals(kind)) {
            boolean ctx = s.contains("汽车票")
                    || s.contains("客运")
                    || s.contains("巴士")
                    || s.contains("大巴");
            return ctx && (s.contains("发车")
                    || s.contains("汽车站")
                    || s.contains("客运站")
                    || s.contains("班次"));
        }
        if ("ticket".equals(kind)) {
            boolean ctx = s.contains("门票")
                    || s.contains("景点")
                    || s.contains("景区")
                    || s.contains("展览")
                    || s.contains("博物馆")
                    || s.contains("赛事");
            return ctx && (s.contains("入园")
                    || s.contains("使用日期")
                    || s.contains("游玩日期")
                    || s.contains("入园码")
                    || s.contains("取票码")
                    || s.contains("开赛"));
        }
        if ("bill".equals(kind)) {
            boolean amount = Pattern.compile(
                    "\\d+(\\.\\d{1,2})?\\s*元"
                            + "|[¥￥]\\s*\\d")
                    .matcher(s).find();
            return amount && (s.contains("账单")
                    || s.contains("还款")
                    || s.contains("扣款")
                    || s.contains("已消费")
                    || s.contains("待还"));
        }
        if ("meeting".equals(kind)) {
            // v1063: 会议硬证据 = 会议语义 + 可解
            // 析的开始时间（与本地硬门同口径）。
            return hasMeetingContext(s)
                    && findTime(s, "开始", "召开",
                            "举行", "开会") != null;
        }
        return false;
    }

    // ---------- v794: AI 摘录验真 + 组卡 ----------

    /** v794 组卡结果：card 可空（没过门槛按没认
     * 出处理）；fields = AI 摘录字段验真通过数；
     * cores = 验真后的核心数（v774 同套计数）。 */
    public static class AiCardResult {
        public Card card;
        public int fields;
        public int cores;
        /** v805: 字段验真去留报告（只列 AI 实
         * 际回了的字段）：key✓=逐字通过、
         * key≈=日期/时间数字等价通过、key✗=
         * 被丢。供 NS 记账与 SystemUI 对账行
         * 一眼定罪是哪个字段怎么没的。 */
        public String fieldReport = "";
    }

    /** 摘录字段键全集（与 NS 骨架的平铺 JSON 键
     * 一致；code 单独走，label/reply 不是摘录）。 */
    private static final String[] AI_FIELD_KEYS = {
            "title", "from", "to", "date", "time",
            "seat", "gate", "order", "amount",
            "venue", "hall", "tail", "ttype",
            "status", "source"};

    private static String stripWs(String v) {
        return v == null ? "" : v.replaceAll(
                "\\s+", "");
    }

    /** 验真结论：0 丢弃 / 1 逐字通过 / 2 日期
     * 时间数字序列等价通过（v805）。 */
    private static int verifyMode(String key,
            String v, String flatBody,
            String bodyDigits) {
        if (v == null) {
            return 0;
        }
        String t = v.trim();
        if (t.isEmpty()) {
            return 0;
        }
        String flat = stripWs(t);
        if (flat.isEmpty()) {
            return 0;
        }
        if (flatBody.contains(flat)) {
            return 1;
        }
        // v805: 座位列表分隔等价——页面把连
        // 排座位贴在一起写（9排10座9排11
        // 座），模型爱用顿号列（9排10座、
        // 9排11座），逐字必丢。逐个座位词
        // 元（几排几座）仍须逐字在原文里找
        // 到才放行，只放过分隔符差异，标识
        // 本体不松口。
        if ("seat".equals(key)) {
            Matcher sm = Pattern.compile(
                    "\\d{1,2}\\s*排\\s*\\d{1,2}\\s*座")
                    .matcher(t);
            boolean any = false;
            boolean all = true;
            while (sm.find()) {
                any = true;
                if (!flatBody.contains(
                        stripWs(sm.group()))) {
                    all = false;
                    break;
                }
            }
            if (any && all) {
                return 2;
            }
        }
        // v805: 日期/时间类字段加格式等价——
        // thinking 模型爱改格式（原文「2024
        // -12-14」回成「2024年12月14日」，或
        // 反过来），逐字必丢。只比数字序列：
        // 字段数字串 ≥4 位且能在原文数字串
        // 里找到才放行——等价只认数字一致，
        // 不认模型推算；座位/车次等标识类不
        // 走这条，仍逐字（防编造口径不变）。
        if (("date".equals(key)
                || "time".equals(key))
                && bodyDigits != null) {
            String d = t.replaceAll(
                    "\\D+", "");
            if (d.length() >= 4
                    && bodyDigits.contains(d)) {
                return 2;
            }
            // 数字串对不齐的再比分量：ISO
            // 零填充（20260105）与中文不填
            // 充（202615）是同一个日期，逐
            // 项数值全等才算一致。
            if (dateTimeEquiv(key, t,
                    flatBody)) {
                return 2;
            }
        }
        return 0;
    }

    /** v805: 日期/时间分量等价——把字段值与
     * 原文里的每个日期/时间都解析成数值分量
     * 逐项比：日期比月日（年任一侧缺省就不
     * 论年、两侧都有年须相等），时间比时
     * 分。只认分量全等，不认模型推算。 */
    private static boolean dateTimeEquiv(
            String key, String t,
            String flatBody) {
        if ("date".equals(key)) {
            int[] fd = findDate(t);
            if (fd == null) {
                return false;
            }
            for (int[] bd : allDates(flatBody)) {
                if (bd[1] == fd[1]
                        && bd[2] == fd[2]
                        && (fd[0] == 0
                                || bd[0] == 0
                                || fd[0] == bd[0])) {
                    return true;
                }
            }
            return false;
        }
        if ("time".equals(key)) {
            int[] ft = findTime(t);
            if (ft == null) {
                return false;
            }
            for (int[] bt : allTimes(flatBody)) {
                if (bt[0] == ft[0]
                        && bt[1] == ft[1]) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    private static java.util.List<int[]>
            allDates(String s) {
        java.util.List<int[]> out =
                new java.util.ArrayList<>();
        Matcher m = Pattern.compile(
                "(?:(\\d{4})年)?(\\d{1,2})月(\\d{1,2})[日号]")
                .matcher(s);
        while (m.find()) {
            out.add(new int[]{
                    m.group(1) == null ? 0
                            : Integer.parseInt(
                                    m.group(1)),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3))});
        }
        m = Pattern.compile(
                "(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})")
                .matcher(s);
        while (m.find()) {
            out.add(new int[]{
                    Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3))});
        }
        return out;
    }

    private static java.util.List<int[]>
            allTimes(String s) {
        java.util.List<int[]> out =
                new java.util.ArrayList<>();
        Matcher m = Pattern.compile(
                "(\\d{1,2})[:：](\\d{2})")
                .matcher(s);
        while (m.find()) {
            out.add(new int[]{
                    Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2))});
        }
        m = Pattern.compile(
                "(\\d{1,2})时(\\d{2})分")
                .matcher(s);
        while (m.find()) {
            out.add(new int[]{
                    Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2))});
        }
        return out;
    }

    /** 单字段验真（wei 定，与 v791 复核纠正同一
     * 条防编造口径）：字段去掉空白后必须能在同
     * 样去掉空白的原文里找到。通过返回 trim 后
     * 的原值，不过/为空返回 null。 */
    private static String verifyField(String v,
            String flatBody) {
        return verifyMode(null, v, flatBody,
                null) == 0 ? null : v.trim();
    }

    /** AI 座位清洗：去空白 + 剥纯席别词尾（一等
     * 座/二等座/商务座/特等座/硬座/软座——这些
     * 只是席别、不是座位本体）；铺位（上/中/下
     * 铺）与「无座」是座位本体，不剥。 */
    private static String stripAiSeat(String seat) {
        String v = stripWs(seat);
        String[] cls = {"优选一等座", "商务座",
                "特等座", "一等座", "二等座",
                "硬座", "软座"};
        for (String w : cls) {
            if (v.endsWith(w)
                    && v.length() > w.length()) {
                return v.substring(0,
                        v.length() - w.length());
            }
        }
        return v;
    }

    /** v794: 把验真过的完整值套进组合串：组合串
     * 里若有词元是该值的真子串（截断/残缺形
     * 态，如 sub 里的「无座」对 AI 座位「05车
     * 无座」、「07车14号」对「07车14号下
     * 铺」），只换那个词元；找不到返回 null。 */
    public static String applyVerifiedToken(
            String composed, String value,
            String body) {
        if (composed == null || value == null
                || body == null) {
            return null;
        }
        String v = value.trim();
        if (v.isEmpty() || composed.contains(v)) {
            return null;
        }
        if (!stripWs(body).contains(stripWs(v))) {
            return null;
        }
        String[] toks = composed.split(
                "[\\s·、,，;；|]+");
        for (String t : toks) {
            if (t.length() >= 2
                    && v.length() > t.length()
                    && v.contains(t)) {
                int idx = composed.indexOf(t);
                if (idx >= 0) {
                    return composed.substring(0, idx)
                            + v
                            + composed.substring(
                                    idx + t.length());
                }
            }
        }
        return null;
    }

    /** v774 同套核心计数，数的是 AI 验真后的字
     * 段：标识/时间/地点组（双端齐才算）/座位/
     * 码。courier 按自己的字段集（单号/公司/状
     * 态/地点）。bill 不在四核心门内，返回 0。 */
    private static int aiCores(String kind,
            java.util.Map<String, String> f,
            boolean hasCode) {
        boolean title = f.get("title") != null;
        boolean time = f.get("time") != null;
        boolean place = f.get("from") != null
                && f.get("to") != null;
        boolean seat = f.get("seat") != null;
        if ("train".equals(kind)
                || "flight".equals(kind)) {
            return (title ? 1 : 0) + (time ? 1 : 0)
                    + (place ? 1 : 0) + (seat ? 1 : 0);
        }
        if ("movie".equals(kind)
                || "show".equals(kind)) {
            // v805: 地点核认影院/场馆或影厅居
            // 一——详情页选字碎片常独缺影院名
            // （没选上那行），影厅同为地点证
            // 据（wei 实选碎片：片名+影厅+日
            // 期+时间+座位，独缺影院）。
            return (title ? 1 : 0) + (time ? 1 : 0)
                    + ((f.get("venue") != null
                            || f.get("hall") != null)
                            ? 1 : 0)
                    + (seat ? 1 : 0) + (hasCode ? 1 : 0);
        }
        if ("bus".equals(kind)) {
            return (title ? 1 : 0) + (time ? 1 : 0)
                    + (place ? 1 : 0) + (seat ? 1 : 0)
                    + (hasCode ? 1 : 0);
        }
        if ("ticket".equals(kind)) {
            // 门票核心按 v774：名称 + 使用日期 +
            // 地点 + 码（满格 4）。
            return (title ? 1 : 0)
                    + (f.get("date") != null ? 1 : 0)
                    + (f.get("venue") != null ? 1 : 0)
                    + (hasCode ? 1 : 0);
        }
        if ("courier".equals(kind)) {
            return (f.get("order") != null ? 1 : 0)
                    + (title ? 1 : 0)
                    + (f.get("status") != null ? 1 : 0)
                    + (f.get("venue") != null ? 1 : 0);
        }
        if ("meeting".equals(kind)) {
            // v1063: 会议核心 = 主题 + 时间 + 地
            // 点（venue）+ 发起人（source），与
            // 本地 tryMeeting 同套计数，满格 4。
            return (title ? 1 : 0) + (time ? 1 : 0)
                    + (f.get("venue") != null ? 1 : 0)
                    + (f.get("source") != null ? 1 : 0);
        }
        return 0;
    }

    /** v794 入口（wei 06:17/06:20/06:21 定）：
     * AI 摘回的字段逐个验真 → 组卡。本地
     * tryParseAs 认出了：以本地卡为准，AI 验真
     * 字段只做补全/纠正（本地直认口径不变）。
     * 本地没认出、纯靠 AI 组卡：先过种类可信度
     * 门（aiCardPlausible），票类（train/
     * flight/movie/show/bus/ticket）与 courier
     * 再过四核心 ≥4（courier 按自己字段集
     * 数），不足不落卡；bill 只过可信度门。
     * raw 是 AI 回包的平铺字段（含 code）。 */
    public static AiCardResult assembleAiCard(
            String kind, String pkg, String body,
            long when,
            java.util.Map<String, String> raw) {
        AiCardResult r = new AiCardResult();
        if (kind == null || body == null
                || raw == null) {
            return r;
        }
        String flatBody = stripWs(body);
        String bodyDigits = body.replaceAll(
                "\\D+", "");
        java.util.Map<String, String> f =
                new java.util.HashMap<>();
        // v805: 逐字段记去留（✓逐字 / ≈日期
        // 时间等价 / ✗丢），只记 AI 实回的。
        StringBuilder fr = new StringBuilder();
        for (String key : AI_FIELD_KEYS) {
            String rawV = raw.get(key);
            if (rawV == null
                    || rawV.trim().isEmpty()) {
                continue;
            }
            int mode = verifyMode(key, rawV,
                    flatBody, bodyDigits);
            if (fr.length() > 0) {
                fr.append(' ');
            }
            fr.append(key).append(mode == 1
                    ? "✓" : mode == 2 ? "≈"
                            : "✗");
            if (mode != 0) {
                f.put(key, rawV.trim());
                r.fields++;
            }
        }
        String rawCode = raw.get("code");
        int codeMode = verifyMode(null, rawCode,
                flatBody, null);
        if (rawCode != null
                && !rawCode.trim().isEmpty()) {
            if (fr.length() > 0) {
                fr.append(' ');
            }
            fr.append("code").append(
                    codeMode == 1 ? "✓" : "✗");
        }
        String code = codeMode == 0 ? null
                : rawCode.trim();
        r.fieldReport = fr.toString();
        r.cores = aiCores(kind, f, code != null);
        Card local = tryParseAs(kind, pkg, "",
                body, when);
        if (local != null) {
            r.card = mergeAiIntoLocal(kind, local,
                    f, code, body);
            return r;
        }
        if (!aiCardPlausible(kind, body)) {
            return r;
        }
        boolean gated = "train".equals(kind)
                || "flight".equals(kind)
                || "movie".equals(kind)
                || "show".equals(kind)
                || "bus".equals(kind)
                || "ticket".equals(kind)
                || "courier".equals(kind)
                || "meeting".equals(kind);
        if (gated && r.cores < 4) {
            return r;
        }
        r.card = composeAiCard(kind, pkg, body,
                when, f, code);
        return r;
    }

    // ---------- v802: 图片识别组卡 ----------

    /** v802: 图片链的合理性门——aiCardPlausible
     * 是对着原文文本查硬证据的，图片没有原文可
     * 查，改成对 AI 摘回的字段本身查格式硬证据
     * （与文本门口径同义：标识必须是真标识的格
     * 式，宁严勿松）：火车票车次须是「单字母+数
     * 字」的车次格式（或有订单号且双站齐）、机票
     * 航班号须是「双字母+数字」格式、快递单号须
     * 合运单号格式、账单须有金额格式且有银行名、
     * 电影/演出票须有名称且开场时间可解析、汽车
     * 票须双站齐且发车时间可解析、门票须有名称
     * 且使用日期可解析。 */
    private static boolean aiImagePlausible(
            String kind,
            java.util.Map<String, String> f,
            String code) {
        if (kind == null || f == null) {
            return false;
        }
        String title = f.get("title");
        if ("train".equals(kind)) {
            if (title != null && Pattern.compile(
                    "[A-Za-z]\\d{1,4}")
                    .matcher(stripWs(title))
                    .matches()) {
                return true;
            }
            return f.get("order") != null
                    && f.get("from") != null
                    && f.get("to") != null;
        }
        if ("flight".equals(kind)) {
            return title != null && Pattern.compile(
                    "[A-Za-z]{2}\\d{3,4}")
                    .matcher(stripWs(title))
                    .matches();
        }
        if ("courier".equals(kind)) {
            String order = f.get("order");
            return order != null && Pattern.compile(
                    "SF\\d{9,15}|[A-Za-z]{2,3}\\d{9,14}"
                            + "|(?<!\\d)\\d{12,18}(?!\\d)",
                    Pattern.CASE_INSENSITIVE)
                    .matcher(stripWs(order)).find();
        }
        if ("bill".equals(kind)) {
            String amount = f.get("amount");
            return title != null && amount != null
                    && Pattern.compile(
                            "\\d+(\\.\\d{1,2})?\\s*元"
                                    + "|[¥￥]\\s*\\d")
                            .matcher(amount).find();
        }
        if ("movie".equals(kind)
                || "show".equals(kind)) {
            return title != null
                    && f.get("time") != null
                    && findTime(f.get("time")) != null;
        }
        if ("bus".equals(kind)) {
            return f.get("from") != null
                    && f.get("to") != null
                    && f.get("time") != null
                    && findTime(f.get("time")) != null;
        }
        if ("ticket".equals(kind)) {
            return title != null
                    && f.get("date") != null
                    && findDate(f.get("date")) != null;
        }
        if ("meeting".equals(kind)) {
            // v1063: 会议图片门——主题在、开始时
            // 间可解析（与文本链硬门同义）。
            return title != null
                    && f.get("time") != null
                    && findTime(f.get("time")) != null;
        }
        return false;
    }

    /** v802 入口（图片识别，wei 定版口径）：图
     * 片没有原文，AI 摘回的字段不做逐字验真、
     * 直接组卡；先过字段格式合理性门
     * （aiImagePlausible，aiCardPlausible 的图
     * 片版），票类（train/flight/movie/show/
     * bus/ticket）与 courier 再过四核心 ≥4
     * （v774 同套计数），bill 只过合理性门。
     * raw 是 AI 回包的平铺字段（含 code）。组
     * 卡版式与文本链共用 composeAiCard（body
     * 传空串：日期/时间兜底提取无原文可依，字
     * 段即全部依据）。 */
    public static AiCardResult assembleAiImageCard(
            String kind, String pkg, long when,
            java.util.Map<String, String> raw) {
        AiCardResult r = new AiCardResult();
        if (kind == null || raw == null) {
            return r;
        }
        java.util.Map<String, String> f =
                new java.util.HashMap<>();
        for (String key : AI_FIELD_KEYS) {
            String v = raw.get(key);
            if (v != null) {
                v = v.trim();
            }
            if (v != null && !v.isEmpty()) {
                f.put(key, v);
                r.fields++;
            }
        }
        String code = raw.get("code");
        if (code != null) {
            code = code.trim();
            if (code.isEmpty()) {
                code = null;
            }
        }
        r.cores = aiCores(kind, f, code != null);
        if (!aiImagePlausible(kind, f, code)) {
            return r;
        }
        boolean gated = "train".equals(kind)
                || "flight".equals(kind)
                || "movie".equals(kind)
                || "show".equals(kind)
                || "bus".equals(kind)
                || "ticket".equals(kind)
                || "courier".equals(kind)
                || "meeting".equals(kind);
        if (gated && r.cores < 4) {
            return r;
        }
        r.card = composeAiCard(kind, pkg, "", when,
                f, code);
        return r;
    }

    /** 本地已认出时的合并：AI 验真字段补空缺、
     * 纠残缺，不翻本地种类与主体。事件时间优先
     * 用 AI 的 date/time 走现有解析（两个都解出
     * 才覆盖；ticket/bill 的纯日期口径除外）。 */
    private static Card mergeAiIntoLocal(
            String kind, Card c,
            java.util.Map<String, String> f,
            String code, String body) {
        // 座位：sub 里没有就先词元纠正、再整段补。
        String seat = f.get("seat");
        if (seat != null && c.sub != null) {
            String sv = stripAiSeat(seat);
            if (!stripWs(c.sub).contains(sv)) {
                String fixed = applyVerifiedToken(
                        c.sub, sv, body);
                if (fixed != null) {
                    c.sub = fixed;
                    if (c.fp != null) {
                        String ff = applyVerifiedToken(
                                c.fp, sv, body);
                        if (ff != null) {
                            c.fp = ff;
                        }
                    }
                } else if ("flight".equals(kind)) {
                    c.sub = c.sub + " · 座位 " + sv;
                } else if ("train".equals(kind)
                        || "movie".equals(kind)
                        || "show".equals(kind)
                        || "bus".equals(kind)) {
                    c.sub = c.sub + " · " + sv;
                }
            }
        }
        // 检票口/登机口：本地完全没有这个段才补。
        String gate = f.get("gate");
        if (gate != null) {
            if (("train".equals(kind)
                    || "bus".equals(kind))
                    && c.extra != null
                    && !c.extra.contains("检票口")
                    && !c.extra.contains(gate)) {
                c.extra = c.extra.isEmpty()
                        ? "检票口 " + gate
                        : c.extra + " · 检票口 "
                                + gate;
            } else if ("flight".equals(kind)
                    && c.sub != null
                    && !c.sub.contains("登机口")
                    && !c.sub.contains(gate)) {
                c.sub = c.sub + " · 登机口 " + gate;
            }
        }
        // 订单号：train 补进 extra；courier 只在
        // 本地没抠到单号时填 copyText（本地单号
        // 正则可靠，不与 AI 争）。
        String order = f.get("order");
        if (order != null) {
            if ("train".equals(kind)
                    && c.extra != null
                    && !c.extra.contains("订单号")
                    && !c.extra.contains(order)) {
                c.extra = c.extra.isEmpty()
                        ? "订单号 " + order
                        : c.extra + " · 订单号 "
                                + order;
            } else if ("courier".equals(kind)
                    && (c.copyText == null
                            || c.copyText.isEmpty())) {
                c.copyText = order;
            }
        }
        // 场馆/影院/地点（movie/show/ticket 的
        // sub 段）：没有就补。
        String venue = f.get("venue");
        if (venue != null && c.sub != null
                && ("movie".equals(kind)
                        || "show".equals(kind)
                        || "ticket".equals(kind)
                        || "meeting".equals(kind))
                && !c.sub.contains(venue)) {
            String fixed = applyVerifiedToken(
                    c.sub, venue, body);
            c.sub = fixed != null ? fixed
                    : c.sub + " · " + venue;
        }
        // 发起人（meeting）：extra 里没有才补。
        String org = f.get("source");
        if (org != null && "meeting".equals(kind)
                && c.extra != null
                && !c.extra.contains(org)) {
            c.extra = c.extra.isEmpty()
                    ? "发起人 " + org
                    : c.extra + " · 发起人 " + org;
        }
        // 影厅（movie）：没有就补在 sub 尾。
        String hall = f.get("hall");
        if (hall != null && c.sub != null
                && "movie".equals(kind)
                && !c.sub.contains(hall)) {
            c.sub = c.sub + " · " + stripWs(hall);
        }
        // 票种（ticket）：没有就补在 sub 尾。
        String ttype = f.get("ttype");
        if (ttype != null && c.sub != null
                && "ticket".equals(kind)
                && !c.sub.contains(ttype)) {
            c.sub = c.sub + " · " + ttype;
        }
        // 卡尾号（bill）：extra 空着才放。
        String tail = f.get("tail");
        if (tail != null && "bill".equals(kind)
                && (c.extra == null
                        || c.extra.isEmpty())) {
            c.extra = "卡尾号 " + tail;
        }
        // 金额（bill）：本地标题里的金额与 AI 验
        // 真金额对不上时换成 AI 的（原文可验）。
        String amount = f.get("amount");
        if (amount != null && "bill".equals(kind)
                && c.title != null) {
            String an = amount.replace(" ", "");
            if (!c.title.contains(an)) {
                c.title = c.title.replaceFirst(
                        "[¥￥]\\s*[\\d,]+\\.?\\d*"
                                + "|[\\d,]+\\.\\d{2}"
                                + "\\s*元",
                        java.util.regex.Matcher
                                .quoteReplacement(an));
            }
        }
        // 事件时间：AI 的 date/time 优先。
        if (f.get("date") != null
                || f.get("time") != null) {
            int[] d = f.get("date") != null
                    ? findDate(f.get("date")) : null;
            int[] t = f.get("time") != null
                    ? findTime(f.get("time")) : null;
            if (d == null && t != null) {
                d = findDate(body);
            }
            if (d != null && t != null) {
                long et = buildTime(d, t);
                if (et > 0) {
                    c.eventTime = et;
                }
            } else if (d != null
                    && "ticket".equals(kind)) {
                long et = buildTime(d,
                        new int[]{9, 0});
                if (et > 0) {
                    c.eventTime = et;
                }
            } else if (d != null
                    && "bill".equals(kind)) {
                long et = buildTime(d, null);
                if (et > 0) {
                    c.eventTime = et;
                }
            }
        }
        return c;
    }

    /** 纯 AI 组卡（本地没认出、已过可信度与四
     * 核心门）：按各 kind 本地卡的同一套版式拼
     * title/sub/extra/指纹，字段只用验真过的。
     * 核心字段实在凑不齐版式时返回 null。 */
    private static Card composeAiCard(String kind,
            String pkg, String body, long when,
            java.util.Map<String, String> f,
            String code) {
        int[] date = f.get("date") != null
                ? findDate(f.get("date")) : null;
        if (date == null) {
            date = findDate(body);
        }
        int[] time = f.get("time") != null
                ? findTime(f.get("time")) : null;
        String title = f.get("title");
        String from = f.get("from");
        String to = f.get("to");
        String seat = f.get("seat") != null
                ? stripAiSeat(f.get("seat")) : null;
        String gate = f.get("gate");
        String order = f.get("order");
        String venue = f.get("venue");
        String dl = dateLabel(date);
        String tl = timeLabel(time);
        Card c = base(kind, pkg, when);
        c.ai = true;
        if ("train".equals(kind)) {
            if (title == null) {
                return null;
            }
            c.title = title + " 次"
                    + (from != null && to != null
                            ? " · " + from + " → "
                                    + to
                            : "");
            StringBuilder sub = new StringBuilder();
            if (dl != null) {
                sub.append(dl).append(" ");
            }
            if (tl != null) {
                sub.append(tl).append(" 发车");
            }
            if (seat != null) {
                sub.append(" · ").append(seat);
            }
            c.sub = sub.toString();
            StringBuilder ex = new StringBuilder();
            if (gate != null) {
                ex.append("检票口 ").append(gate);
            }
            if (order != null) {
                if (ex.length() > 0) {
                    ex.append(" · ");
                }
                ex.append("订单号 ").append(order);
            }
            c.extra = ex.toString();
            c.eventTime = buildTime(date, time);
            c.id = "train:" + (order != null ? order
                    : title + "|" + dl + "|" + tl);
            c.fp = order != null
                    ? "train|ord:" + order
                    : "train|" + title + "|" + dl
                            + "|" + (seat != null
                                    ? seat
                                    : (from != null
                                            && to != null
                                            ? from + ">"
                                                    + to
                                            : ""));
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("flight".equals(kind)) {
            if (title == null) {
                return null;
            }
            c.title = title
                    + (from != null && to != null
                            ? " · " + from + " → "
                                    + to
                            : " 航班");
            StringBuilder sub = new StringBuilder();
            if (dl != null) {
                sub.append(dl).append(" ");
            }
            if (tl != null) {
                sub.append(tl).append(" 起飞");
            }
            if (gate != null) {
                sub.append(" · 登机口 ")
                        .append(gate);
            }
            if (seat != null) {
                sub.append(" · 座位 ").append(seat);
            }
            c.sub = sub.toString();
            c.extra = "";
            c.eventTime = buildTime(date, time);
            c.id = "flight:" + title + "|" + dl
                    + "|" + tl;
            c.fp = "flight|" + title + "|" + dl
                    + "|" + (seat != null ? seat : tl);
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("movie".equals(kind)
                || "show".equals(kind)) {
            boolean movie = "movie".equals(kind);
            if (title == null) {
                return null;
            }
            String name = title.replace("《", "")
                    .replace("》", "").trim();
            if (name.isEmpty()) {
                return null;
            }
            if (time == null) {
                time = findTime(body, movie
                        ? new String[]{"开场", "场次",
                                "放映", "开映"}
                        : new String[]{"开演", "开场",
                                "开唱", "演出"});
                tl = timeLabel(time);
            }
            if (time == null) {
                return null;
            }
            c.title = "《" + name + "》";
            StringBuilder sub = new StringBuilder();
            if (dl != null) {
                sub.append(dl).append(" ");
            }
            sub.append(tl).append(
                    movie ? " 开场" : " 开演");
            if (venue != null) {
                sub.append(" · ").append(venue);
            }
            if (movie && f.get("hall") != null) {
                sub.append(" · ")
                        .append(stripWs(
                                f.get("hall")));
            }
            if (seat != null) {
                sub.append(" · ").append(seat);
            }
            c.sub = sub.toString();
            c.extra = code != null
                    ? "取票码 " + code : "";
            c.copyText = code;
            c.eventTime = buildTime(date, time);
            c.id = kind + ":" + name + "|"
                    + (venue != null ? venue : "")
                    + "|" + dl + "|" + tl;
            c.fp = kind + "|" + name + "|"
                    + (venue != null ? venue : "")
                    + "|" + dl + " " + tl + "|"
                    + (seat != null ? seat : "");
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("bus".equals(kind)) {
            if (from == null || to == null) {
                return null;
            }
            if (time == null) {
                time = findTime(body, "发车", "出发",
                        "开车");
                tl = timeLabel(time);
            }
            if (time == null) {
                return null;
            }
            c.title = (title != null
                    ? title : "汽车票")
                    + " · " + from + " → " + to;
            StringBuilder sub = new StringBuilder();
            if (dl != null) {
                sub.append(dl).append(" ");
            }
            sub.append(tl).append(" 发车");
            if (seat != null) {
                sub.append(" · ").append(seat);
            }
            c.sub = sub.toString();
            StringBuilder ex = new StringBuilder();
            if (gate != null) {
                ex.append("检票口 ").append(gate);
            }
            if (code != null) {
                if (ex.length() > 0) {
                    ex.append(" · ");
                }
                ex.append("取票码 ").append(code);
            }
            c.extra = ex.toString();
            c.copyText = code;
            c.eventTime = buildTime(date, time);
            c.id = "bus:" + (title != null
                    ? title : "")
                    + "|" + from + ">" + to + "|"
                    + dl + "|" + tl;
            c.fp = "bus|" + from + "|" + to + "|"
                    + dl + " " + tl + "|"
                    + (seat != null ? seat : "");
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("ticket".equals(kind)) {
            if (title == null || date == null) {
                return null;
            }
            c.title = title;
            StringBuilder sub = new StringBuilder();
            sub.append(dl);
            if (tl != null) {
                sub.append(" ").append(tl)
                        .append(" 入园");
            }
            if (venue != null) {
                sub.append(" · ").append(venue);
            }
            if (f.get("ttype") != null) {
                sub.append(" · ")
                        .append(f.get("ttype"));
            }
            c.sub = sub.toString();
            c.extra = code != null
                    ? "入园码 " + code : "";
            c.copyText = code;
            c.eventTime = time != null
                    ? buildTime(date, time)
                    : buildTime(date,
                            new int[]{9, 0});
            c.id = "ticket:" + title + "|" + dl
                    + "|" + (code != null ? code : tl);
            c.fp = "ticket|" + title + "|"
                    + (venue != null ? venue : "")
                    + "|" + dl + "|"
                    + (code != null ? code : "");
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("meeting".equals(kind)) {
            // v1063: AI 组会议卡——版式与本地
            // tryMeeting 同一套（title=主题、
            // sub 首段日期时间开始、其后 · 地
            // 点，extra=发起人）。主题/时间缺一
            // 不组。AI 字段没有结束时间，endTime
            // 留空、日历侧按 60 分钟估。
            if (title == null || time == null) {
                return null;
            }
            String topic = title.replace("《", "")
                    .replace("》", "").trim();
            if (topic.isEmpty()) {
                return null;
            }
            c.title = topic;
            StringBuilder sub = new StringBuilder();
            if (dl != null) {
                sub.append(dl).append(" ");
            }
            sub.append(tl).append(" 开始");
            if (venue != null) {
                sub.append(" · ").append(venue);
            }
            c.sub = sub.toString();
            c.extra = f.get("source") != null
                    ? "发起人 " + f.get("source") : "";
            c.eventTime = buildTime(date, time);
            String topicKey = topic.replaceAll(
                    "\\s+", "");
            c.id = "meeting:" + topicKey + "|"
                    + (dl != null ? dl : "") + "|"
                    + tl;
            c.fp = "meeting|" + topicKey + "|"
                    + (dl != null ? dl : "") + " "
                    + tl;
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("courier".equals(kind)) {
            if (order == null) {
                return null;
            }
            c.title = (title != null
                    ? title : "快递")
                    + " · 单号 " + order;
            StringBuilder sub = new StringBuilder();
            if (f.get("status") != null) {
                sub.append(f.get("status"));
            }
            if (venue != null) {
                if (sub.length() > 0) {
                    sub.append(" · ");
                }
                sub.append(venue);
            }
            if (sub.length() == 0) {
                sub.append(body.length() > 60
                        ? body.substring(0, 60) + "…"
                        : body);
            }
            c.sub = sub.toString();
            c.extra = code != null
                    ? "取件码 " + code : "";
            c.copyText = order;
            c.id = "courier:" + order;
            c.fp = c.id;
            c.cores = aiCores(kind, f, code != null);
            return c;
        }
        if ("bill".equals(kind)) {
            String amount = f.get("amount");
            if (amount == null) {
                return null;
            }
            String an = amount.replace(" ", "");
            c.title = "信用卡账单 " + an;
            StringBuilder sub = new StringBuilder();
            if (title != null) {
                sub.append(title);
            }
            if (dl != null) {
                if (sub.length() > 0) {
                    sub.append(" · ");
                }
                sub.append(dl).append(" 到期");
            }
            c.sub = sub.toString();
            c.extra = f.get("tail") != null
                    ? "卡尾号 " + f.get("tail") : "";
            c.eventTime = date != null
                    ? buildTime(date, null) : 0;
            c.id = "bill:" + pkg + "|" + an + "|"
                    + dl;
            c.fp = c.id;
            return c;
        }
        return null;
    }
}
