package com.chenan.flymebobo;

/** v1365: 心语时间——提示词带具体时间 + 本地兜底校验。
 * 纯逻辑（无 Android 依赖），JVM 断言直接验。
 * 根因（2026-12-24 两次说错：19:07 说成「十点多了」、
 * 22:18 说成「九点多了」）：提示词只给时段「晚上」、
 * 不给具体几点，AI 自己编钟点。修法：每次生成时把当
 * 下时间写进提示词，并明说不许编；生成后本地再扫一
 * 遍，说错钟点就重生成一次，再错不上。 */
public class XinyuTime {
    // 时段名（与 BubbleWindow.todayPeriodName 同口径）。
    public static String periodName(int hour24) {
        if (hour24 >= 5 && hour24 < 8) {
            return "清晨";
        }
        if (hour24 >= 8 && hour24 < 12) {
            return "上午";
        }
        if (hour24 >= 12 && hour24 < 14) {
            return "中午";
        }
        if (hour24 >= 14 && hour24 < 18) {
            return "下午";
        }
        if (hour24 >= 18 && hour24 < 23) {
            return "晚上";
        }
        return "深夜";
    }

    // 12 小时制：0 -> 12。
    public static int to12(int hour24) {
        int h = hour24 % 12;
        return h == 0 ? 12 : h;
    }

    // 中文数字 -> 1..12 钟点；不是钟点返回 -1。
    public static int parseCnHour(String s) {
        if (s == null || s.isEmpty()) {
            return -1;
        }
        boolean digits = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                digits = false;
                break;
            }
        }
        if (digits) {
            try {
                int v = Integer.parseInt(s);
                if (v < 0 || v > 24) {
                    return -1;
                }
                return to12(v);
            } catch (Exception e) {
                return -1;
            }
        }
        if ("两".equals(s)) {
            return 2;
        }
        int ten = s.indexOf('十');
        if (ten < 0) {
            if (s.length() == 1) {
                int v = "一二三四五六七八九".indexOf(s);
                return v >= 0 ? v + 1 : -1;
            }
            return -1;
        }
        if (ten == 0) {
            if (s.length() == 1) {
                return 10;
            }
            if (s.length() == 2) {
                int v = "一二三四五六七八九"
                        .indexOf(s.charAt(1));
                if (v < 0) {
                    return -1;
                }
                int r = 10 + v + 1;
                return r <= 12 ? r : -1;
            }
            return -1;
        }
        if (ten != 1) {
            return -1;
        }
        int t = "一二三四五六七八九".indexOf(s.charAt(0));
        if (t < 0) {
            return -1;
        }
        int base = (t + 1) * 10;
        if (base > 12) {
            return -1;
        }
        if (s.length() == 2) {
            return base;
        }
        if (s.length() == 3) {
            int v = "一二三四五六七八九"
                    .indexOf(s.charAt(2));
            if (v < 0) {
                return -1;
            }
            int r = base + v + 1;
            return r <= 12 ? r : -1;
        }
        return -1;
    }

    // 中文钟点词：1 一 … 12 十二。
    public static String cnHour(int h12) {
        String[] words = {"", "一", "二", "三", "四", "五",
                "六", "七", "八", "九", "十", "十一", "十二"};
        if (h12 < 1 || h12 > 12) {
            return "";
        }
        return words[h12];
    }

    // 口语钟点：22:18 -> 十点多了；23:52 -> 快十二点了；
    // 12:05 -> 刚过十二点。
    public static String hourPhrase(int hour24, int minute) {
        if (minute < 10) {
            return "刚过" + cnHour(to12(hour24)) + "点";
        }
        if (minute < 45) {
            return cnHour(to12(hour24)) + "点多了";
        }
        return "快" + cnHour(to12(hour24 + 1)) + "点了";
    }

    // "22:18，周四晚上"。
    public static String nowText(long nowMs) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        int h = c.get(java.util.Calendar.HOUR_OF_DAY);
        int m = c.get(java.util.Calendar.MINUTE);
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
        String[] wd = {"周日", "周一", "周二", "周三",
                "周四", "周五", "周六"};
        return String.format(java.util.Locale.US,
                "%02d:%02d，%s%s", h, m,
                wd[dow - 1], periodName(h));
    }

    public static String nowText() {
        return nowText(System.currentTimeMillis());
    }

    // 只说规矩那句（不含「现在是」）。
    public static String timeRule(long nowMs) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        int h = c.get(java.util.Calendar.HOUR_OF_DAY);
        int m = c.get(java.util.Calendar.MINUTE);
        String hhmm = String.format(
                java.util.Locale.US, "%02d:%02d", h, m);
        return "提到时间时只能按 " + hhmm
                + " 说（比如「" + hourPhrase(h, m)
                + "」），不许自己推算或编造钟点；"
                + "拿不准就只说时段（比如「"
                + periodName(h)
                + "」），不要说具体几点。"
                + "素材里写明的时间按原文说。";
    }

    public static String timeRule() {
        return timeRule(System.currentTimeMillis());
    }

    // 提示词里带的那整段：现在是…＋规矩。
    public static String timeBlock(long nowMs) {
        return "现在是 " + nowText(nowMs) + "。"
                + timeRule(nowMs);
    }

    public static String timeBlock() {
        return timeBlock(System.currentTimeMillis());
    }

    // 本地兜底校验：话里「X 点多 / 快 X 点 /
    // 刚过 X 点 / X 点半」这类说现在的句式，钟点
    // 和实际小时对不上就返回那个说错的钟点
    // （1–12）；没有这类句式或都对就返回 -1。
    // 「三点多的会」这类「的」字后缀的不算（说的
    // 是别的时间，不是现在几点）；「明早九点」
    // 这类不带多/快/刚过/半的也不算。
    public static int wrongHour(String text, int hour24) {
        if (text == null || text.isEmpty()) {
            return -1;
        }
        int real12 = to12(hour24);
        int next12 = to12(hour24 + 1);
        java.util.regex.Pattern p =
                java.util.regex.Pattern.compile(
                        "(快|刚过)?([一二三四五六七八九十两]+"
                                + "|\\d{1,2})点(多|半)?");
        java.util.regex.Matcher m = p.matcher(text);
        while (m.find()) {
            int end = m.end();
            if (end < text.length()
                    && text.charAt(end) == '的') {
                continue;
            }
            String pre = m.group(1);
            String num = m.group(2);
            String suf = m.group(3);
            if (pre == null && suf == null) {
                continue;
            }
            int said = parseCnHour(num);
            if (said < 1 || said > 12) {
                continue;
            }
            int want = "快".equals(pre) ? next12 : real12;
            if (said != want) {
                return said;
            }
        }
        return -1;
    }

    public static int wrongHour(String text) {
        if (text == null) {
            return -1;
        }
        int h = java.util.Calendar.getInstance()
                .get(java.util.Calendar.HOUR_OF_DAY);
        return wrongHour(text, h);
    }
}
