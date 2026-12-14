package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TreeSet;

/** 休息日表（v1261，wei 2026-12-15 04:02 定，自主选
 * 择）：通勤提醒按这张表走，不走学习机制——节假
 * 日是日历事实，行为学只能事后认、当天仍提醒，
 * 且没去公司也可能是请假/在家办公，学了会认错。
 *
 * 两张表：休息日（那天不上班，通勤不提）与调休
 * 工作日（那天上班，通勤照提，哪怕是周末）。空
 * 表时只认周一至周五（与 v1260 一致）；同一天
 * 撞上休息优先（加进一边即从另一边拿掉）。
 *
 * 存储分册：独立 prefs 文件 flymebobo_restday，不
 * 混进 flymebobo_places 或别的共享 prefs。写者只
 * 有心语页「休息日」表（XinyuEnhActivity），读
 * 者只有通勤触发（MorningReceiver.evalGoWork）
 * 与入口行副文案；两边同在 App 进程，普通
 * SharedPreferences 读写即可（不跨 SystemUI 进
 * 程，不走 ManRegFile 的盘面直读）。日期键统一
 * "yyyy-MM-dd"。 */
public final class RestDayFile {

    public static final String PREFS_NAME =
            "flymebobo_restday";
    private static final String KEY_REST = "restDays";
    private static final String KEY_WORK = "workDays";

    private RestDayFile() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME,
                Context.MODE_PRIVATE);
    }

    /** 今天的日期键（与 MorningReceiver.dateOfMs
     * 同格式 "yyyy-MM-dd"）。 */
    public static String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date());
    }

    /** 日期键 → "2026年12月31日 · 星期三"，今天
     * 追加「（今天）」。 */
    public static String labelOf(String day) {
        try {
            String[] p = day.split("-");
            int y = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            int d = Integer.parseInt(p[2]);
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.set(y, m - 1, d);
            String[] wd = {"星期日", "星期一", "星期二",
                    "星期三", "星期四", "星期五", "星期六"};
            String s = y + "年" + m + "月" + d + "日 · "
                    + wd[c.get(java.util.Calendar
                            .DAY_OF_WEEK) - 1];
            if (day.equals(todayKey())) {
                s += "（今天）";
            }
            return s;
        } catch (Throwable t) {
            return day;
        }
    }

    /** 入口行副文案：空表时一句话，没标时不编。 */
    public static String summary(Context ctx) {
        try {
            int r = restDays(ctx).size();
            int w = workDays(ctx).size();
            if (r == 0 && w == 0) {
                return "还没标：放假标休息日，调休上班标调休工作日";
            }
            String s = "";
            if (r > 0) {
                s += "休息日 " + r + " 天";
            }
            if (w > 0) {
                if (!s.isEmpty()) {
                    s += " · ";
                }
                s += "调休工作日 " + w + " 天";
            }
            return s + "，通勤提醒按这张表走";
        } catch (Throwable t) {
            return "放假标休息日，调休上班标调休工作日";
        }
    }

    public static TreeSet<String> restDays(Context ctx) {
        return readSet(prefs(ctx), KEY_REST);
    }

    public static TreeSet<String> workDays(Context ctx) {
        return readSet(prefs(ctx), KEY_WORK);
    }

    public static boolean isRestDay(Context ctx,
            String day) {
        return day != null && restDays(ctx).contains(day);
    }

    public static boolean isWorkDay(Context ctx,
            String day) {
        return day != null && workDays(ctx).contains(day);
    }

    /** 加进休息日，同时从调休工作日拿掉（同一天
     * 只能在一边，撞上休息优先）。 */
    public static void addRestDay(Context ctx,
            String day) {
        if (day == null || day.isEmpty()) {
            return;
        }
        TreeSet<String> r = restDays(ctx);
        TreeSet<String> w = workDays(ctx);
        r.add(day);
        w.remove(day);
        writeSets(ctx, r, w);
    }

    /** 加进调休工作日，同时从休息日拿掉。 */
    public static void addWorkDay(Context ctx,
            String day) {
        if (day == null || day.isEmpty()) {
            return;
        }
        TreeSet<String> r = restDays(ctx);
        TreeSet<String> w = workDays(ctx);
        w.add(day);
        r.remove(day);
        writeSets(ctx, r, w);
    }

    public static void removeRestDay(Context ctx,
            String day) {
        if (day == null) {
            return;
        }
        TreeSet<String> r = restDays(ctx);
        if (r.remove(day)) {
            writeSets(ctx, r, workDays(ctx));
        }
    }

    public static void removeWorkDay(Context ctx,
            String day) {
        if (day == null) {
            return;
        }
        TreeSet<String> w = workDays(ctx);
        if (w.remove(day)) {
            writeSets(ctx, restDays(ctx), w);
        }
    }

    private static TreeSet<String> readSet(
            SharedPreferences p, String key) {
        TreeSet<String> out = new TreeSet<>();
        try {
            String s = p.getString(key, null);
            if (s == null || s.isEmpty()) {
                return out;
            }
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                String d = a.optString(i, "");
                if (!d.isEmpty()) {
                    out.add(d);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void writeSets(Context ctx,
            TreeSet<String> rest, TreeSet<String> work) {
        try {
            JSONArray ra = new JSONArray();
            for (String d : rest) {
                ra.put(d);
            }
            JSONArray wa = new JSONArray();
            for (String d : work) {
                wa.put(d);
            }
            prefs(ctx).edit()
                    .putString(KEY_REST, ra.toString())
                    .putString(KEY_WORK, wa.toString())
                    .commit();
            FileLog.i("RestDay saved rest=" + rest.size()
                    + " work=" + work.size());
        } catch (Throwable t) {
            FileLog.i("RestDay save fail " + t);
        }
    }
}
