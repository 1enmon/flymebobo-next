package com.chenan.flymebobo;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.util.TimeZone;

/**
 * v1062: 信息卡自动入日历（wei 定版，覆盖预览的
 * 手动方案）——火车票/机票等票类信息卡一经识别
 * 落卡，App 进程自动在系统日历建一条带提前提醒
 * 的事件；同票更新（改签）同步更新原事件；退票/
 * 取消强信号撤卡时对应事件自动删除。
 *
 * 分工：BubbleWindow（SystemUI）只在落卡/并卡/
 * 撤卡口广播事实（ACTION_INFO_CALENDAR /
 * _DELETE），本类在 App 进程落笔——日历权限是
 * App 的权限，SystemUI 进程不碰日历库。
 *
 * 记账：prefs flymebobo_infocal，key = 卡指纹
 * （fp，无指纹退卡 id），value = eventId + 分隔
 * 符 + 内容指纹（kind|title|sub|extra|event 变
 * 了才重写，日历里被用户手动删掉的事件下次同
 * 步时自动补建）。总开关 infoCalAuto 在 NS 接
 * 收处裁决（关了只停新写、删除照常，好清掉开
 * 着时写下又退票的事件）。
 *
 * 口径（预览推荐默认，wei 未逐项改）：
 *  提前提醒——火车 60 分钟 / 飞机 180 分钟 /
 *  其余票类（电影/演出/汽车/门票）30 分钟（预
 *  览「会议 30 分钟」档，其余票类按此档）。
 *  v1063: 会议类卡接入——提前提醒 30 分钟
 *  （预览会议档）；卡上带了结束时间（原文给
 *  了时间段/结束时刻）就用真的，没带按 60
 *  分钟估，备注的估算说明只在真估时写。
 *  结束时间——票类卡上只有出发时刻、没有到
 *  达时间，按种类估时长（火车 120 / 飞机
 *  150 / 电影 120 / 演出 120 / 汽车 60 / 门
 *  票 120 分钟），备注里明写「结束时间按时
 *  长估算」。
 *  写入目标——系统日历里标为默认（primary）
 *  的可见可写日历，没有默认就取第一个可见可
 *  写日历。
 *  权限缺失——静默跳过，只留日志锚；设置页
 *  开关行下有一行提示（MainActivity 侧）。
 */
public class InfoCalendar {

    private static final String STORE = "flymebobo_infocal";
    private static final String SEP = "\u0001";

    private static SharedPreferences store(Context ctx) {
        return ctx.getSharedPreferences(STORE,
                Context.MODE_PRIVATE);
    }

    static boolean eligible(String kind) {
        return "train".equals(kind)
                || "flight".equals(kind)
                || "movie".equals(kind)
                || "show".equals(kind)
                || "bus".equals(kind)
                || "ticket".equals(kind)
                || "meeting".equals(kind);
    }

    private static int leadMinutes(String kind) {
        if ("train".equals(kind)) {
            return 60;
        }
        if ("flight".equals(kind)) {
            return 180;
        }
        // v1063: 会议 30 分钟（预览定的会议档），
        // 其余票类同档。
        return 30;
    }

    private static int durationMinutes(String kind) {
        if ("flight".equals(kind)) {
            return 150;
        }
        if ("bus".equals(kind)) {
            return 60;
        }
        if ("meeting".equals(kind)) {
            // v1063: 会议没给结束时间时的估算时
            // 长（卡上带了真结束时间的不走这里）。
            return 60;
        }
        return 120;
    }

    private static String emoji(String kind) {
        if ("train".equals(kind)) {
            return "🚄 ";
        }
        if ("flight".equals(kind)) {
            return "✈️ ";
        }
        if ("movie".equals(kind)) {
            return "🎬 ";
        }
        if ("show".equals(kind)) {
            return "🎭 ";
        }
        if ("bus".equals(kind)) {
            return "🚌 ";
        }
        if ("meeting".equals(kind)) {
            return "📅 ";
        }
        return "🎫 ";
    }

    private static boolean hasCalPermission(Context ctx) {
        try {
            return ctx.checkSelfPermission(
                    "android.permission.WRITE_CALENDAR")
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 选写入日历：默认（primary）优先，其次第一
     * 个可见且可写（access ≥ CONTRIBUTOR）的。找
     * 不到返回 -1。 */
    private static long pickCalendarId(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        String[] proj = new String[]{
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars
                        .CALENDAR_ACCESS_LEVEL};
        Cursor c = null;
        try {
            c = cr.query(CalendarContract.Calendars.CONTENT_URI,
                    proj, null, null, null);
            if (c == null) {
                return -1;
            }
            long firstWritable = -1;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                int primary = c.getInt(1);
                int visible = c.getInt(2);
                int access = c.getInt(3);
                if (visible != 1
                        || access < CalendarContract.Calendars
                                .CAL_ACCESS_CONTRIBUTOR) {
                    continue;
                }
                if (primary == 1) {
                    return id;
                }
                if (firstWritable < 0) {
                    firstWritable = id;
                }
            }
            return firstWritable;
        } catch (Throwable t) {
            return -1;
        } finally {
            if (c != null) {
                c.close();
            }
        }
    }

    private static boolean eventExists(ContentResolver cr,
            long eventId) {
        Cursor c = null;
        try {
            c = cr.query(ContentUris.withAppendedId(
                    CalendarContract.Events.CONTENT_URI,
                    eventId),
                    new String[]{CalendarContract.Events._ID},
                    null, null, null);
            return c != null && c.moveToFirst();
        } catch (Throwable t) {
            return false;
        } finally {
            if (c != null) {
                c.close();
            }
        }
    }

    /** 地点尽力而为：标题「… · 出发 → 到达」里取
     * 出发地；火车补「站」字。v1063: 会议的地点
     * 在 sub 第二段（首段是日期时间开始，其后
     * 「· 地点」；线上会议那段写的是「线上会
     * 议」四字、不是地点，跳过）。其余种类不硬
     * 凑。 */
    private static String locationOf(String kind,
            String title, String sub) {
        if ("meeting".equals(kind)) {
            if (sub == null) {
                return null;
            }
            String[] segs = sub.split(" · ");
            if (segs.length < 2) {
                return null;
            }
            String place = segs[1].trim();
            if (place.isEmpty() || place.length() > 24
                    || "线上会议".equals(place)) {
                return null;
            }
            return place;
        }
        if (title == null) {
            return null;
        }
        int dot = title.lastIndexOf('·');
        int arrow = title.indexOf('→');
        if (dot < 0 || arrow <= dot) {
            return null;
        }
        String from = title.substring(dot + 1, arrow)
                .trim();
        if (from.isEmpty() || from.length() > 12) {
            return null;
        }
        if ("train".equals(kind)
                && !from.endsWith("站")) {
            from = from + "站";
        }
        return from;
    }

    private static String descriptionOf(String sub,
            String extra, boolean endEstimated) {
        StringBuilder sb = new StringBuilder();
        if (sub != null && !sub.isEmpty()) {
            sb.append(sub);
        }
        if (extra != null && !extra.isEmpty()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(extra);
        }
        if (sb.length() > 0) {
            sb.append('\n');
        }
        if (endEstimated) {
            sb.append("结束时间按时长估算\n");
        }
        sb.append("由轻气泡信息卡生成");
        return sb.toString();
    }

    private static void writeReminder(ContentResolver cr,
            long eventId, String kind) {
        try {
            cr.delete(CalendarContract.Reminders.CONTENT_URI,
                    CalendarContract.Reminders.EVENT_ID
                            + "=?",
                    new String[]{String.valueOf(eventId)});
        } catch (Throwable ignored) {
        }
        ContentValues rv = new ContentValues();
        rv.put(CalendarContract.Reminders.EVENT_ID, eventId);
        rv.put(CalendarContract.Reminders.MINUTES,
                leadMinutes(kind));
        rv.put(CalendarContract.Reminders.METHOD,
                CalendarContract.Reminders.METHOD_ALERT);
        try {
            cr.insert(CalendarContract.Reminders.CONTENT_URI,
                    rv);
        } catch (Throwable ignored) {
        }
    }

    /** 落卡/并卡/改签后同步事件：账上有且内容没
     * 变就跳过；事件被用户在日历里删了就补建；
     * 内容变了原地更新（提醒一并重写）。
     * v1063: 加 endTime 入参（会议卡带真结束时
     * 间时用它当 DTEND，没带/不晚于开始的按种
     * 类估时长，与 v1062 的估算口径衔接）。 */
    public static void upsert(Context ctx, String key,
            String kind, String title, String sub,
            String extra, long eventTime,
            long endTime) {
        if (ctx == null || key == null || kind == null
                || eventTime <= 0 || !eligible(kind)) {
            return;
        }
        if (!hasCalPermission(ctx)) {
            FileLog.i("InfoCal skip (no perm) key=" + key);
            return;
        }
        boolean realEnd = endTime > eventTime;
        long dtend = realEnd ? endTime
                : eventTime + durationMinutes(kind)
                        * 60_000L;
        String spec = kind + "|" + title + "|" + sub
                + "|" + extra + "|" + eventTime
                + "|" + dtend;
        int specHash = spec.hashCode();
        SharedPreferences st = store(ctx);
        String saved = st.getString(key, null);
        long savedId = -1;
        int savedHash = 0;
        if (saved != null) {
            String[] p = saved.split(SEP, -1);
            try {
                savedId = Long.parseLong(p[0]);
                savedHash = Integer.parseInt(p[1]);
            } catch (Throwable ignored) {
                savedId = -1;
            }
        }
        ContentResolver cr = ctx.getContentResolver();
        if (savedId > 0 && savedHash == specHash
                && eventExists(cr, savedId)) {
            return;
        }
        long calId = pickCalendarId(ctx);
        if (calId < 0) {
            FileLog.i("InfoCal no writable calendar key="
                    + key);
            return;
        }
        ContentValues v = new ContentValues();
        v.put(CalendarContract.Events.CALENDAR_ID, calId);
        v.put(CalendarContract.Events.TITLE,
                emoji(kind) + (title == null ? "" : title));
        v.put(CalendarContract.Events.DTSTART, eventTime);
        v.put(CalendarContract.Events.DTEND, dtend);
        v.put(CalendarContract.Events.EVENT_TIMEZONE,
                TimeZone.getDefault().getID());
        v.put(CalendarContract.Events.DESCRIPTION,
                descriptionOf(sub, extra, !realEnd));
        String loc = locationOf(kind, title, sub);
        if (loc != null) {
            v.put(CalendarContract.Events.EVENT_LOCATION,
                    loc);
        }
        v.put(CalendarContract.Events.HAS_ALARM, 1);
        try {
            if (savedId > 0 && eventExists(cr, savedId)) {
                cr.update(ContentUris.withAppendedId(
                        CalendarContract.Events.CONTENT_URI,
                        savedId), v, null, null);
                writeReminder(cr, savedId, kind);
                st.edit().putString(key, savedId + SEP
                        + specHash).apply();
                FileLog.i("InfoCal update key=" + key
                        + " event=" + savedId
                        + " kind=" + kind);
                return;
            }
            Uri uri = cr.insert(
                    CalendarContract.Events.CONTENT_URI, v);
            if (uri == null) {
                FileLog.i("InfoCal insert failed key="
                        + key);
                return;
            }
            long newId = ContentUris.parseId(uri);
            writeReminder(cr, newId, kind);
            st.edit().putString(key, newId + SEP
                    + specHash).apply();
            FileLog.i("InfoCal insert key=" + key
                    + " event=" + newId + " kind=" + kind);
        } catch (Throwable t) {
            FileLog.i("InfoCal upsert err key=" + key
                    + " " + t);
        }
    }

    /** 退票/取消撤卡联动：删掉对应事件并清账。
     * 事件早被用户手动删了也无碍（删 0 行）。 */
    public static void delete(Context ctx, String key) {
        if (ctx == null || key == null) {
            return;
        }
        SharedPreferences st = store(ctx);
        String saved = st.getString(key, null);
        if (saved == null) {
            return;
        }
        st.edit().remove(key).apply();
        long eventId = -1;
        try {
            eventId = Long.parseLong(
                    saved.split(SEP, -1)[0]);
        } catch (Throwable ignored) {
            return;
        }
        if (eventId <= 0 || !hasCalPermission(ctx)) {
            return;
        }
        try {
            int n = ctx.getContentResolver().delete(
                    ContentUris.withAppendedId(
                            CalendarContract.Events
                                    .CONTENT_URI, eventId),
                    null, null);
            FileLog.i("InfoCal delete key=" + key
                    + " event=" + eventId + " rows=" + n);
        } catch (Throwable t) {
            FileLog.i("InfoCal delete err key=" + key
                    + " " + t);
        }
    }
}
