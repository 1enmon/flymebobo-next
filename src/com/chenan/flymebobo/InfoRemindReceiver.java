package com.chenan.flymebobo;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Map;

/**
 * v601: 信息卡片票类自动提醒——SystemUI 解析出带时
 * 间的票卡后广播给 App 进程（NotificationService
 * 接收），这里用精确闹钟排在发车/起飞前（提前量读
 * 设置 infoLeadMin，默认 60 分钟）；到点发一条高优
 * 通知。待触发清单存 flymebobo_inforemind prefs，
 * 开机后重排。清单格式：key=卡 id，value=事件时间
 * \u0001标题\u0001副行\u0001种类。
 * v1257: 票务倒数提醒（wei 2026-12-14 定每 15 分
 * 钟倒数＋播报开关默认开，并进 v1257）＋两开关
 * （wei 2026-12-15 01:22–01:23 连定）：① 精确闹
 * 钟开关 infoRemindExact（默认关）——开着才排闹
 * 钟、到点发那条高优先通知；关着不排闹钟、不发通
 * 知，关掉即撤已排的闹钟（条目留着、开关再开重
 * 排）。② 倒数开关 infoRemindCountdown（默认
 * 开）——开着每 15 分钟倒数一次，关着不倒数、到
 * 点只发一条通知。倒数只念不闪（播报走 Morning-
 * Receiver.ACTION_TICKET_COUNTDOWN 到 SystemUI
 * 只念、不走药丸闪链、不走气泡显示三档），发车
 * 点本身不发一轮；每轮通知＋播报的分钟数现算
 * （ceil((eventTime-now)/60000)）。
 */
public class InfoRemindReceiver extends BroadcastReceiver {

    public static final String ACTION_FIRE =
            "com.chenan.flymebobo.INFO_REMIND_FIRE";
    private static final String STORE = "flymebobo_inforemind";
    private static final String CHANNEL = "info_remind";
    private static final long ROUND_MS = 15L * 60_000L;

    private static SharedPreferences store(Context ctx) {
        return ctx.getSharedPreferences(STORE,
                Context.MODE_PRIVATE);
    }

    private static SharedPreferences feats(Context ctx) {
        return ctx.getSharedPreferences("flymebobo_features",
                Context.MODE_PRIVATE);
    }

    private static int leadMinutes(Context ctx) {
        try {
            int v = feats(ctx).getInt("infoLeadMin", 60);
            return v > 0 ? v : 60;
        } catch (Throwable t) {
            return 60;
        }
    }

    /** v1257: 票务总开关（默认开；关了不排闹钟）。 */
    private static boolean masterOn(Context ctx) {
        try {
            return feats(ctx).getBoolean("infoRemind", true);
        } catch (Throwable t) {
            return true;
        }
    }

    /** v1257: 精确闹钟开关（默认关；关着不排闹钟、
     * 不发通知）。 */
    public static boolean alarmOn(Context ctx) {
        try {
            return feats(ctx).getBoolean("infoRemindExact",
                    false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1257: 倒数开关（默认开；关着不倒数、到点只
     * 发一条通知）。 */
    public static boolean countdownOn(Context ctx) {
        try {
            return feats(ctx).getBoolean("infoRemindCountdown",
                    true);
        } catch (Throwable t) {
            return true;
        }
    }

    private static PendingIntent pending(Context ctx,
            String id) {
        Intent i = new Intent(ctx, InfoRemindReceiver.class);
        i.setAction(ACTION_FIRE);
        i.putExtra("id", id);
        return PendingIntent.getBroadcast(ctx, id.hashCode(),
                i, PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** v1257: 只撤闹钟、不删条目（开关关掉即撤已排
     * 的闹钟，条目留着、开关再开可重排）。 */
    public static void cancelAlarmOnly(Context ctx,
            String id) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(pending(ctx, id));
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1257: 撤全部已排闹钟（条目全留着）。 */
    public static void cancelAllAlarms(Context ctx) {
        try {
            for (String id : store(ctx).getAll().keySet()) {
                cancelAlarmOnly(ctx, id);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1257: 精确闹钟开关再开时，把清单里未来事件
     * 全重排（schedule 内部门：总开关/精确闹钟任
     * 一关着都不排）。 */
    public static void rescheduleAll(Context ctx) {
        if (!masterOn(ctx) || !alarmOn(ctx)) {
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, ?> all = store(ctx).getAll();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String[] parts = String.valueOf(e.getValue())
                    .split("\u0001", -1);
            if (parts.length < 4) {
                continue;
            }
            try {
                long event = Long.parseLong(parts[0]);
                if (event > now) {
                    schedule(ctx, e.getKey(), parts[1],
                            parts[2], parts[3], event);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void setAlarm(Context ctx, String id,
            long trigger) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(
                Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        try {
            am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, trigger,
                    pending(ctx, id));
            FileLog.i("Light info remind set id=" + id);
        } catch (Throwable t) {
            try {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, trigger,
                        pending(ctx, id));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void schedule(Context ctx, String id,
            String title, String sub, String kind,
            long eventTime) {
        if (eventTime <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (eventTime <= now) {
            // 过时条目清掉（旧版存下不排、开机跳过
            // 也不删，攒着无用；v1257 起落卡/重排时
            // 顺手清）。
            store(ctx).edit().remove(id).apply();
            return;
        }
        store(ctx).edit().putString(id, eventTime + "\u0001"
                + title + "\u0001" + (sub == null ? "" : sub)
                + "\u0001" + kind).apply();
        // v1257: 总开关或精确闹钟开关关着——条目留
        // 着（开关再开可重排），不排闹钟。
        if (!masterOn(ctx) || !alarmOn(ctx)) {
            return;
        }
        long leadStart = eventTime
                - leadMinutes(ctx) * 60_000L;
        long trigger;
        if (countdownOn(ctx)) {
            // 倒数开：第一轮是 lead 内、now 之后的最
            // 早一轮（每 15 分钟一轮，到 eventTime-15
            // 为止；卡落在 lead 窗口内也从下一轮开始
            // 倒，不再「已过 lead 起点就不排」）。
            if (leadStart > now) {
                trigger = leadStart;
            } else {
                long passed = (now - leadStart + ROUND_MS - 1)
                        / ROUND_MS;
                trigger = leadStart + passed * ROUND_MS;
            }
            if (trigger >= eventTime) {
                return;
            }
        } else {
            // 倒数关：只排 lead 起点那一轮（旧行为）。
            trigger = leadStart;
            if (trigger <= now) {
                return;
            }
        }
        setAlarm(ctx, id, trigger);
    }

    public static void cancel(Context ctx, String id) {
        cancelAlarmOnly(ctx, id);
        store(ctx).edit().remove(id).apply();
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) {
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent.getAction())) {
            Map<String, ?> all = store(ctx).getAll();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                String[] parts = String.valueOf(e.getValue())
                        .split("\u0001", -1);
                if (parts.length < 4) {
                    continue;
                }
                try {
                    long event = Long.parseLong(parts[0]);
                    if (event > now) {
                        schedule(ctx, e.getKey(), parts[1],
                                parts[2], parts[3], event);
                    } else {
                        // 过时条目清掉（见 schedule）。
                        store(ctx).edit().remove(e.getKey())
                                .apply();
                    }
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (MorningReceiver.ACTION_POLISH_WATCHDOG.equals(
                intent.getAction())) {
            // v1268: 润色看门狗——8 秒到了，NS 已回
            // （state=replied）就清标记走人；没回就补
            // 念本地句（不空轮），并把 state 记成
            // watchdog（NS 迟到回音见到它就不补一句）。
            String roundKey = intent.getStringExtra("roundKey");
            if (roundKey == null || roundKey.isEmpty()) {
                return;
            }
            android.content.SharedPreferences polish =
                    ctx.getSharedPreferences(
                            MorningReceiver.POLISH_PREFS,
                            Context.MODE_PRIVATE);
            if ("replied".equals(polish.getString(
                    "st_" + roundKey, ""))) {
                polish.edit().remove("st_" + roundKey)
                        .apply();
                FileLog.i("Light polish watchdog done round="
                        + roundKey);
                return;
            }
            polish.edit().putString("st_" + roundKey,
                    "watchdog").apply();
            Intent out = new Intent(
                    intent.getStringExtra("replyAction"));
            out.setPackage("com.android.systemui");
            out.putExtra("text",
                    intent.getStringExtra("localText"));
            out.putExtra("kind",
                    intent.getStringExtra("replyKind"));
            out.putExtra("xid",
                    intent.getStringExtra("replyXid"));
            ctx.sendBroadcast(out);
            FileLog.i("Light polish watchdog speak local round="
                    + roundKey);
            return;
        }
        if (!ACTION_FIRE.equals(intent.getAction())) {
            return;
        }
        String id = intent.getStringExtra("id");
        if (id == null) {
            return;
        }
        String saved = store(ctx).getString(id, null);
        if (saved == null) {
            return;
        }
        String[] parts = saved.split("\u0001", -1);
        if (parts.length < 4) {
            store(ctx).edit().remove(id).apply();
            return;
        }
        long eventTime;
        try {
            eventTime = Long.parseLong(parts[0]);
        } catch (Throwable t) {
            store(ctx).edit().remove(id).apply();
            return;
        }
        String title = parts[1];
        String sub = parts[2];
        String kind = parts[3];
        long now = System.currentTimeMillis();
        if (eventTime <= now) {
            // 发车点本身不发一轮（v1257 口径）：到点
            // 不再有倒数轮次，条目清掉、链子到此为止。
            store(ctx).edit().remove(id).apply();
            return;
        }
        // v1257: 开关关着时漏网的陈旧闹钟（v1256 升
        // 级前已排的、或开关关后没撤干净的）——不通
        // 知、不播报、不续链，条目留着（开关再开可
        // 重排）。
        if (!masterOn(ctx) || !alarmOn(ctx)) {
            return;
        }
        if (countdownOn(ctx)) {
            fireCountdownRound(ctx, id, title, sub, kind,
                    eventTime, now);
        } else {
            // 倒数关：到点只发一条通知（旧标题、不播
            // 报），条目清掉、链子结束。
            store(ctx).edit().remove(id).apply();
            notifyOnce(ctx, id, title, sub, kind, null);
        }
    }

    /** v1257: 倒数一轮——通知标题带「还有 X 分钟」、
     * 播报一句「还有 X 分钟＋动词」（只念不闪，见
     * sendCountdownSpeak），然后续链下一轮（下一
     * 轮 < eventTime 才排，否则条目清掉、链子结束）。 */
    private void fireCountdownRound(Context ctx, String id,
            String title, String sub, String kind,
            long eventTime, long now) {
        int minutes = (int) ((eventTime - now + 59_999L)
                / 60_000L);
        if (minutes < 1) {
            minutes = 1;
        }
        String head = headOf(kind);
        notifyOnce(ctx, id, title, sub, kind,
                head + " · 还有" + minutes + "分钟 · " + title);
        String localText = "还有" + minutes + "分钟"
                + verbOf(kind);
        if (XinyuCls.polishOn(ctx)
                && !XinyuEnh.inQuietHours(ctx)
                && !TempSilence.isSystemDndOn(ctx)) {
            // v1268: 开了心语 AI——先交 NS 写一句再念；
            // 安静时段/免打扰不发 PREP（本轮只弹通知，
            // 与本地路同口径）；NS 必回一次（润色句或
            // 本地句），8 秒看门狗防无回音。
            MorningReceiver.sendPolishPrep(ctx,
                    "ticket-countdown",
                    ticketMaterial(kind, title, minutes),
                    localText, String.valueOf(minutes),
                    MorningReceiver.ACTION_TICKET_COUNTDOWN,
                    "ticket-countdown", "ticket-" + id,
                    id + "_" + eventTime + "_" + minutes,
                    null, null);
        } else {
            sendCountdownSpeak(ctx, id, kind, minutes);
        }
        long next = now + ROUND_MS;
        if (next < eventTime) {
            setAlarm(ctx, id, next);
        } else {
            store(ctx).edit().remove(id).apply();
        }
        FileLog.i("Light info remind countdown id=" + id
                + " minutes=" + minutes);
    }

    /** v1257: 倒数播报只念不闪——安静时段/系统免打
     * 扰时本轮只弹通知、不念、不补念（下一轮照常）。
     * 广播到 SystemUI 的 ACTION_TICKET_COUNTDOWN，
     * BubbleWindow.speakTicketCountdown 只念、不闪。 */
    private void sendCountdownSpeak(Context ctx, String id,
            String kind, int minutes) {
        try {
            if (XinyuEnh.inQuietHours(ctx)
                    || TempSilence.isSystemDndOn(ctx)) {
                return;
            }
            Intent i = new Intent(
                    MorningReceiver.ACTION_TICKET_COUNTDOWN);
            i.setPackage("com.android.systemui");
            i.putExtra("text",
                    "还有" + minutes + "分钟" + verbOf(kind));
            i.putExtra("kind", "ticket-countdown");
            i.putExtra("xid", "ticket-" + id);
            ctx.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    /** v1268: 倒数播报动词——航班起飞、会议开会、电
     * 影开场、演出开演、门票入场、火车/汽车发车，
     * 其余出发。（v1257 把门票/演出/电影都算成发车
     * 是错的，本版按种类说对；AI 润色时也按这张表。） */
    private static String verbOf(String kind) {
        if ("flight".equals(kind)) {
            return "起飞";
        }
        if ("meeting".equals(kind)) {
            return "开会";
        }
        if ("movie".equals(kind)) {
            return "开场";
        }
        if ("show".equals(kind)) {
            return "开演";
        }
        if ("ticket".equals(kind)) {
            return "入场";
        }
        if ("train".equals(kind)
                || "bus".equals(kind)) {
            return "发车";
        }
        return "出发";
    }

    /** v1268: 倒数润色的事实素材——种类名、标题、还
     * 剩几分钟（数字以本地算好的为准，AI 只写句）。 */
    private static String ticketMaterial(String kind,
            String title, int minutes) {
        String kindName = "train".equals(kind) ? "火车票"
                : "flight".equals(kind) ? "机票"
                : "meeting".equals(kind) ? "会议"
                : "movie".equals(kind) ? "电影票"
                : "show".equals(kind) ? "演出票"
                : "ticket".equals(kind) ? "门票"
                : "bus".equals(kind) ? "汽车票"
                : "行程";
        return "种类：" + kindName + "；标题："
                + (title == null ? "" : title)
                + "；还剩 " + minutes + " 分钟。";
    }

    private static String headOf(String kind) {
        return "train".equals(kind) ? "发车提醒"
                : "flight".equals(kind) ? "起飞提醒"
                : "meeting".equals(kind) ? "会议提醒"
                : "行程提醒";
    }

    /** v1257: 发一条高优先通知（同一 id 覆盖上一条）。
     * fullTitle 为 null 时用旧标题（head ＋ " · " ＋
     * title）；倒数轮传带「还有 X 分钟」的标题。 */
    private void notifyOnce(Context ctx, String id,
            String title, String sub, String kind,
            String fullTitle) {
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(
                        Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "行程提醒",
                    NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        String head = headOf(kind);
        Intent open = new Intent();
        open.setClassName(ctx, "com.chenan.flymebobo.MainActivity");
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx,
                id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(fullTitle == null
                        ? head + " · " + title : fullTitle)
                .setContentText(sub)
                .setStyle(new Notification.BigTextStyle()
                        .bigText(title + "\n" + sub))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(id.hashCode(), n);
        FileLog.i("Light info remind fired id=" + id);
    }
}
