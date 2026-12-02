package com.chenan.flymebobo;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v631: 每日早报（wei 预览定版）——App 进程精确闹钟
 * 到点拉 Open-Meteo 天气（免费无 Key），组装一句话 +
 * 卡片正文：广播给 SystemUI 成早报卡 + 小签闪。设置存
 * flymebobo_morning（on/time/city），改完由设置页调
 * reschedule 立即重排；开机自动重排。 */
public class MorningReceiver extends BroadcastReceiver {

    public static final String ACTION_FIRE =
            "com.chenan.flymebobo.MORNING_FIRE";
    public static final String ACTION_REPORT =
            "com.chenan.flymebobo.MORNING_REPORT";
    // v634: 托 NS 用当前 AI 通道富化早报（NS 回广播
    // ACTION_REPORT 为正式版；30 秒没回就发规则版）。
    // v640: AI 管家——傍晚巡检（挑一件没了结的事
    // 主动提醒）三件套广播。
    public static final String ACTION_BUTLER_CHECK =
            "com.chenan.flymebobo.BUTLER_CHECK";
    public static final String ACTION_NUDGE_PREP =
            "com.chenan.flymebobo.NUDGE_PREP";
    public static final String ACTION_NUDGE =
            "com.chenan.flymebobo.BUTLER_NUDGE";
    public static final String ACTION_MORNING_PREP =
            "com.chenan.flymebobo.MORNING_PREP";
    // v735: 今日卡——实时天气（SystemUI 托 NS 代拉）
    // 与「今日一句」（后台随机自刷新：闹钟到点 →
    // ASK 敲 SystemUI 组上下文 → PREP 托 NS 生成 →
    // TODAY_LINE 回 SystemUI 落盘展示）。
    public static final String ACTION_TODAY_WEATHER_REQ =
            "com.chenan.flymebobo.TODAY_WEATHER_REQ";
    public static final String ACTION_TODAY_WEATHER =
            "com.chenan.flymebobo.TODAY_WEATHER";
    public static final String ACTION_TODAY_LINE_TICK =
            "com.chenan.flymebobo.TODAY_LINE_TICK";
    public static final String ACTION_TODAY_LINE_ASK =
            "com.chenan.flymebobo.TODAY_LINE_ASK";
    public static final String ACTION_TODAY_LINE_PREP =
            "com.chenan.flymebobo.TODAY_LINE_PREP";
    public static final String ACTION_TODAY_LINE =
            "com.chenan.flymebobo.TODAY_LINE";
    public static final String PREFS = "flymebobo_morning";
    private static final int REQ = 7717;

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    public static boolean isOn(Context ctx) {
        // v845: 早报没存过值时默认开（wei 令：以他导出
        // 的配置为新装默认，导出 morning.on=true）。
        return prefs(ctx).getBoolean("on", true);
    }

    public static String timeOf(Context ctx) {
        return prefs(ctx).getString("time", "07:30");
    }

    public static String cityOf(Context ctx) {
        String c = prefs(ctx).getString("city", "重庆");
        return c == null || c.trim().isEmpty()
                ? "重庆" : c.trim();
    }

    /** v935: 天气位置模式——存 flymebobo_morning 的
     * locMode（auto / city），没存过默认 auto（wei
     * 定：自动定位、按城市太大，城市留作兜底）。 */
    public static boolean locAuto(Context ctx) {
        return !"city".equals(
                prefs(ctx).getString("locMode", "auto"));
    }

    // ---- v977: 天气接口（wei 定：正式包默认
    // Open-Meteo 免费无 Key；「自定义」是用户自己
    // 在设置里选了、粘贴完整接口地址才生效——地址
    // 里可带用户自己的 Token、可用 {lat}/{lon} 占
    // 位符，顺序用户自己在地址里排）。两个 BUILTIN
    // 常量是出厂默认：正式包恒为 openmeteo + 空地址；
    // wei 自用包由 build/caiyun-selfuse.patch 在构
    // 建时改填（正式构建不打此 patch，主树永不带
    // 真值）。用户在设置里存过的值永远优先于默认。
    public static final String WX_SRC_OPENMETEO =
            "openmeteo";
    public static final String WX_SRC_CUSTOM = "custom";
    static final String WX_SRC_BUILTIN = "openmeteo";
    static final String WX_URL_BUILTIN = "";
    public static final String PREF_WX_SRC = "wxSrc";
    public static final String PREF_WX_URL = "wxApiUrl";

    /** v977: 生效中的天气接口——设置里存过听设置
     * 的，没存过用出厂默认（正式包 openmeteo）。 */
    public static String wxSource(Context ctx) {
        String s = prefs(ctx).getString(PREF_WX_SRC, "");
        if (WX_SRC_CUSTOM.equals(s)
                || WX_SRC_OPENMETEO.equals(s)) {
            return s;
        }
        return WX_SRC_BUILTIN;
    }

    /** v977: 自定义接口地址明文——prefs 里存的是
     * AiKey 密文（地址里含用户 Token，按 Key 同级
     * 加密），读时解密；没存过退回出厂默认（正式
     * 包为空串）。本串绝不进日志（只准打已填/长度
     * /域名）、不进配置备份导出。 */
    public static String wxApiUrl(Context ctx) {
        String enc = prefs(ctx).getString(PREF_WX_URL,
                "");
        if (enc != null && !enc.isEmpty()) {
            String plain = AiKey.decrypt(enc);
            if (plain != null && !plain.isEmpty()) {
                return plain;
            }
        }
        return WX_URL_BUILTIN;
    }

    /** v977: 自定义接口是否真能用（选了自定义且
     * 地址非空）。不满足时拉取侧直接走内置
     * Open-Meteo，用户无感。 */
    public static boolean wxCustomReady(Context ctx) {
        return WX_SRC_CUSTOM.equals(wxSource(ctx))
                && !wxApiUrl(ctx).isEmpty();
    }

    /** v977: 最近一次取数实际命中的数据源
     * （openmeteo / custom）——NS 落 weather_live
     * 时写进尾字段作源标记，切换接口后旧源缓存不
     * 再被吃。与 lastWeatherError 同口径的同进程
     * 静态。 */
    public static volatile String lastWeatherSrc =
            WX_SRC_OPENMETEO;

    /** v980: 最近一次成功取数里天气自带的日出/日
     * 落（当地时刻的分钟数 0–1439，拿不到 = -1）——
     * 信息卡实时天气背景判昼夜用：NS 随今日卡天气
     * 一起捎给 SystemUI（广播 extras + weather_
     * live 尾字段），没有时 SystemUI 侧用 6:00–
     * 18:30 粗判。每次 fetchByLatLon / 自定义取数
     * 先清 -1、解析成功才写，避免旧值残留。 */
    public static volatile int lastWxSunriseMin = -1;
    public static volatile int lastWxSunsetMin = -1;

    /** v980: ISO 时刻串 → 当天分钟数：兼容
     * "2026-12-03T07:32"、"07:32"、带秒/时区后缀
     * 的形态；解析不了回 -1。 */
    private static int isoToMinutes(String iso) {
        if (iso == null) {
            return -1;
        }
        try {
            String s = iso.trim();
            int t = s.indexOf('T');
            if (t >= 0) {
                s = s.substring(t + 1);
            }
            if (s.length() < 5) {
                return -1;
            }
            int hh = Integer.parseInt(
                    s.substring(0, 2));
            int mm = Integer.parseInt(
                    s.substring(3, 5));
            if (hh < 0 || hh > 23 || mm < 0
                    || mm > 59) {
                return -1;
            }
            return hh * 60 + mm;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** v935: 最近一次取数实际用的显示地名（自动模式
     * 是区县名、城市模式是设置城市）；没解析过退回
     * 设置城市。NS 今日卡实时天气的标注同口径用。 */
    public static String placeOf(Context ctx) {
        String s = prefs(ctx).getString("lastPlace", "");
        return s == null || s.trim().isEmpty()
                ? cityOf(ctx) : s.trim();
    }

    private static PendingIntent pending(Context ctx) {
        Intent i = new Intent(ctx, MorningReceiver.class);
        i.setAction(ACTION_FIRE);
        return PendingIntent.getBroadcast(ctx, REQ, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void reschedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(
                Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = pending(ctx);
        try {
            am.cancel(pi);
        } catch (Throwable ignored) {
        }
        if (!isOn(ctx)) {
            FileLog.i("Morning off");
            return;
        }
        long at = nextTrigger(timeOf(ctx));
        try {
            am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Throwable t) {
            try {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, at, pi);
            } catch (Throwable ignored) {
            }
        }
        FileLog.i("Morning set at " + at);
    }

    private static long nextTrigger(String hhmm) {
        int h = 7, m = 30;
        try {
            String[] parts = hhmm.split(":");
            h = Integer.parseInt(parts[0]);
            m = Integer.parseInt(parts[1]);
        } catch (Throwable ignored) {
        }
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis()
                <= System.currentTimeMillis()) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }

    @Override
    public void onReceive(final Context ctx, Intent intent) {
        if (intent == null) {
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent.getAction())) {
            reschedule(ctx);
            scheduleNudge(ctx);
            scheduleTodayLine(ctx);
            // v715: 开机自愈——不等用户打开 App，广播一到就先
            // 把设置镜像按当前 prefs 真值重写一次。saveAll 可能
            // 走 su 等待，放后台线程跑，不堵广播主线程。
            final Context bootCtx = ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    SettingsStore.bootHeal(bootCtx);
                }
            }, "boot-heal").start();
            return;
        }
        if (ACTION_BUTLER_CHECK.equals(
                intent.getAction())) {
            scheduleNudge(ctx);
            final Context app2 =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    butlerCheck(app2);
                }
            }, "butler-check").start();
            return;
        }
        if (ACTION_TODAY_LINE_TICK.equals(
                intent.getAction())) {
            // v735: 今日一句随机自刷新到点——先把链
            // 续上（下一次间隔重新随机抽），再敲
            // SystemUI 组今日上下文（它会托 NS 生成）。
            scheduleTodayLine(ctx);
            try {
                android.content.SharedPreferences f =
                        ctx.getSharedPreferences(
                                "flymebobo_features",
                                Context.MODE_PRIVATE);
                // v840: 总开关关时心语不生成（开关审
                // 计 §0.2）——此前这条链全程不查
                // notif，关着总开关心语照样生成、照
                // 样进今日卡共享槽。排期链照常续（上
                // 面已重排），只是不敲生成。
                // v896: 信息卡常驻默认开（原今日卡开关
                // 已摘除）——此处不再查 lightTodayCard
                // 存值，心语生成只受总开关管。
                if (f.getBoolean("notif", true)) {
                    ctx.sendBroadcast(new Intent(
                            ACTION_TODAY_LINE_ASK));
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        if (!ACTION_FIRE.equals(intent.getAction())) {
            return;
        }
        reschedule(ctx);
        scheduleNudge(ctx);
        scheduleTodayLine(ctx);
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                fire(app);
            }
        }, "morning-report").start();
    }

    /** v735: 今日一句自刷新排期（wei 定版「随机刷
     * 新说话」）——每次排下一次的间隔随机抽 1–200
     * 分钟；落在深夜（00:00–06:00）的推到早上
     * 06:00 后 0–30 分钟内，深夜不刷新。不用精确
     * 闹钟的场合也给精确（与巡检同款，省得被系统
     * 拖太久）；开机/早报/每次到点都会续链，自恢复。 */
    public static void scheduleTodayLine(Context ctx) {
        try {
            java.util.Random rnd = new java.util.Random();
            long now = System.currentTimeMillis();
            // v798: 排期只剩随机这一条——v770 固定
            // 档死链（间隔读取方法/解析点/镜像键/
            // 广播对齐）整表摘除；随机区间 1–200
            // 分钟（wei 05:13 定），深夜顺延不变。
            long next = now
                    + (1L + rnd.nextInt(200)) * 60000L;
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.setTimeInMillis(next);
            if (c.get(java.util.Calendar.HOUR_OF_DAY)
                    < 6) {
                c.set(java.util.Calendar.HOUR_OF_DAY, 6);
                c.set(java.util.Calendar.MINUTE,
                        rnd.nextInt(31));
                c.set(java.util.Calendar.SECOND, 0);
                c.set(java.util.Calendar.MILLISECOND, 0);
                if (c.getTimeInMillis() <= now) {
                    c.add(java.util.Calendar.DAY_OF_YEAR,
                            1);
                }
                next = c.getTimeInMillis();
            }
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_TODAY_LINE_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7719, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            try {
                am.setExactAndAllowWhileIdle(
                        android.app.AlarmManager
                                .RTC_WAKEUP,
                        next, pi);
            } catch (Throwable t) {
                am.setAndAllowWhileIdle(
                        android.app.AlarmManager
                                .RTC_WAKEUP,
                        next, pi);
            }
            FileLog.i("TodayLine next in "
                    + ((next - now) / 60000L)
                    + " min mode=random");
        } catch (Throwable ignored) {
        }
    }

    /** v640: 傍晚巡检闹钟（18:30，每天）——只负责
     * 敲 NS 来挑提醒，自己不说话。 */
    public static void scheduleNudge(Context ctx) {
        try {
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY, 18);
            c.set(java.util.Calendar.MINUTE, 30);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis()
                    <= System.currentTimeMillis()) {
                c.add(java.util.Calendar.DAY_OF_YEAR, 1);
            }
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_BUTLER_CHECK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7718, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            try {
                am.setExactAndAllowWhileIdle(
                        android.app.AlarmManager
                                .RTC_WAKEUP,
                        c.getTimeInMillis(), pi);
            } catch (Throwable t) {
                am.setAndAllowWhileIdle(
                        android.app.AlarmManager
                                .RTC_WAKEUP,
                        c.getTimeInMillis(), pi);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 巡检门槛：AI 开着、主动提醒开着、记忆里真有
     * 没了结的事——才值得敲 NS 问一句。 */
    private void butlerCheck(Context ctx) {
        try {
            android.content.SharedPreferences features =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            if (!features.getBoolean("aiEnabled", false)
                    || !features.getBoolean("aiNudge",
                            true)) {
                return;
            }
            org.json.JSONObject mem = AiMemory.load(ctx);
            if (AiMemory.count(mem, "pending") == 0) {
                // v716: 巡检结果留一行（触发已有
                // “prep sent”那行），不再静默跳过。
                FileLog.i("Butler check: nothing pending");
                return;
            }
            ctx.sendBroadcast(new Intent(ACTION_NUDGE_PREP));
            FileLog.i("Butler check: prep sent");
        } catch (Throwable ignored) {
        }
    }

    private void fire(Context ctx) {
        // v935: 天气位置默认自动定位——粗定位经纬度
        // 拉数、系统 Geocoder 反查区县名作显示名；定
        // 位失败/无权限/超时静默退回设置城市，天气照
        // 常出。本次来源（auto/city）与显示名落日志。
        // v971: 取数改走 fetchWeatherChain 逐腿兜底
        // （目标→上次成功坐标→城市→缓存城市已知坐
        // 标），每腿成败与原因腿内自报。
        WeatherHit mhit = fetchWeatherChain(ctx);
        if (mhit == null) {
            FileLog.i("Morning fetch fail: "
                    + lastWeatherError);
            return;
        }
        String city = mhit.label;
        String[] w = mhit.w;
        FileLog.i("Morning weather src=" + mhit.src
                + " place=" + city);
        // v655: 天气快照落盘给轻气泡今日卡读（当天
        // 有效；SystemUI 读 /sdcard/flymebobo）。
        try {
            java.io.FileWriter wr = new java.io.FileWriter(
                    new java.io.File(
                            SettingsStore.DIR_PUBLIC
                                    + "/weather_cache.txt"),
                    false);
            wr.write(city + "\u0001" + w[0] + "\u0001"
                    + w[1] + "\u0001" + w[2] + "\u0001"
                    + new SimpleDateFormat("yyyy-MM-dd",
                            Locale.CHINA)
                                    .format(new java.util.Date()));
            wr.close();
        } catch (Throwable ignored) {
        }
        int code = Integer.parseInt(w[5]);
        int pp = Integer.parseInt(w[3]);
        int aqi = Integer.parseInt(w[4]);
        int tmin = Integer.parseInt(w[1]);
        boolean rain = rainLikely(code, pp);
        String line = w[0] + "，" + w[1] + "~" + w[2] + "°C";
        StringBuilder body = new StringBuilder();
        body.append(city).append("今天").append(w[0])
                .append("，").append(w[1]).append("~")
                .append(w[2]).append("°C");
        if (code == 45 || code == 48) {
            body.append("，早晨有雾");
        }
        body.append("。");
        if (rain) {
            body.append("出门记得带伞。");
        }
        if (aqi > 150) {
            body.append("空气质量偏差，戴个口罩。");
        } else if (aqi > 100) {
            body.append("空气一般，敏感的话戴个口罩。");
        }
        if (tmin <= 6) {
            body.append("早晚凉，加件外套。");
        }
        int dow = Calendar.getInstance()
                .get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.SATURDAY
                || dow == Calendar.SUNDAY) {
            body.append("今天是周末，节奏放慢点。");
        }
        String dateStr = new SimpleDateFormat(
                "M月d日 E", Locale.CHINA)
                .format(new java.util.Date());
        android.content.SharedPreferences features =
                ctx.getSharedPreferences(
                        "flymebobo_features",
                        Context.MODE_PRIVATE);
        // v634: 昨日回顾（本地统计；开关在 AI 卡）。
        // v635: 流水先全量读出来——回顾关着时，AI 记
        // 忆也要靠它更新。
        Digest dgAll = buildDigest(ctx);
        Digest dg = features.getBoolean("digestOn", true)
                ? dgAll : null;
        // v635: 位置采样（学家里/常去地，权限没给就跳过）。
        samplePlace(ctx);
        // v641: 每周回顾（周一才有；开关在 AI 卡
        // 「AI 管家」节，AI 写与否都先出本地统计版）。
        Weekly wk = null;
        if (java.util.Calendar.getInstance().get(
                java.util.Calendar.DAY_OF_WEEK)
                == java.util.Calendar.MONDAY
                && features.getBoolean("aiWeekly",
                        true)) {
            wk = buildWeekly(ctx);
        }
        Intent report = new Intent(ACTION_REPORT);
        report.putExtra("line", line);
        report.putExtra("body", body.toString());
        report.putExtra("dateStr", dateStr);
        report.putExtra("city", city);
        if (dg != null) {
            report.putExtra("digestHead", dg.head);
            report.putExtra("digestText", dg.text);
            report.putExtra("digestChips", dg.chips);
            report.putExtra("digestStats", dg.total
                    + "\u0001" + dg.handled + "\u0001"
                    + (dg.dateText == null ? ""
                            : dg.dateText));
        }
        if (wk != null) {
            report.putExtra("weeklyHead", wk.head);
            report.putExtra("weeklyText", wk.text);
            report.putExtra("weeklyStats", wk.total
                    + "\u0001"
                    + (wk.busiest == null ? ""
                            : wk.busiest)
                    + "\u0001"
                    + (wk.topApps == null ? ""
                            : wk.topApps)
                    + "\u0001"
                    + (wk.range == null ? ""
                            : wk.range));
        }
        boolean aiMaster = features.getBoolean(
                "aiEnabled", false);
        // v845: 子开关没存过值时默认开（wei 导出配置为
        // 新装默认）；总开关 aiEnabled 恒默认关不变。
        boolean wantMAi = aiMaster && features.getBoolean(
                "morningAi", true);
        boolean wantDAi = aiMaster && dg != null
                && features.getBoolean("digestAi", true);
        // v635: 记忆本开关（AI 卡）——有流水才更新。
        boolean wantMem = aiMaster && dgAll != null
                && features.getBoolean("aiMemory", true);
        boolean wantWeekly = aiMaster && wk != null;
        if (!wantMAi && !wantDAi && !wantMem
                && !wantWeekly) {
            ctx.sendBroadcast(report);
            FileLog.i("Morning report sent (light)");
            return;
        }
        // 要 AI 富化：先托 NS，等它回正式 REPORT；
        // 30 秒没等到就自己发规则版，不开天窗。
        final java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(1);
        android.content.BroadcastReceiver once =
                new android.content.BroadcastReceiver() {
                    @Override
                    public void onReceive(Context c,
                            Intent i) {
                        latch.countDown();
                    }
                };
        try {
            android.content.IntentFilter f =
                    new android.content.IntentFilter(
                            ACTION_REPORT);
            try {
                java.lang.reflect.Method m =
                        Context.class.getMethod(
                                "registerReceiver",
                                android.content.BroadcastReceiver
                                        .class,
                                android.content.IntentFilter
                                        .class,
                                Integer.TYPE);
                m.invoke(ctx, once, f, 2);
            } catch (Throwable t) {
                ctx.registerReceiver(once, f);
            }
        } catch (Throwable ignored) {
        }
        Intent prep = new Intent(ACTION_MORNING_PREP);
        prep.putExtra("line", line);
        prep.putExtra("body", body.toString());
        prep.putExtra("dateStr", dateStr);
        prep.putExtra("city", city);
        prep.putExtra("cond", w[0]);
        prep.putExtra("tmin", w[1]);
        prep.putExtra("tmax", w[2]);
        prep.putExtra("pp", String.valueOf(pp));
        prep.putExtra("aqi", String.valueOf(aqi));
        if (dg != null) {
            prep.putExtra("digestHead", dg.head);
            prep.putExtra("digestText", dg.text);
            prep.putExtra("digestChips", dg.chips);
            prep.putExtra("digestStats", dg.total
                    + "\u0001" + dg.handled + "\u0001"
                    + (dg.dateText == null ? ""
                            : dg.dateText));
        }
        if (wk != null) {
            prep.putExtra("weeklyHead", wk.head);
            prep.putExtra("weeklyText", wk.text);
            prep.putExtra("weeklyBlob", wk.aiBlob);
            prep.putExtra("weeklyStats", wk.total
                    + "\u0001"
                    + (wk.busiest == null ? ""
                            : wk.busiest)
                    + "\u0001"
                    + (wk.topApps == null ? ""
                            : wk.topApps)
                    + "\u0001"
                    + (wk.range == null ? ""
                            : wk.range));
        }
        prep.putExtra("wantWeekly", wantWeekly);
        if (dgAll != null) {
            prep.putExtra("aiBlob", dgAll.aiBlob);
        }
        prep.putExtra("wantMorningAi", wantMAi);
        prep.putExtra("wantDigestAi", wantDAi);
        prep.putExtra("wantMemory", wantMem);
        prep.putExtra("wantTodo", aiMaster
                && features.getBoolean("aiTodo", true));
        prep.putExtra("yday", new SimpleDateFormat(
                "yyyy-MM-dd", Locale.US)
                .format(new java.util.Date(
                        System.currentTimeMillis()
                                - 86400000L)));
        android.content.SharedPreferences places =
                ctx.getSharedPreferences("flymebobo_places",
                        Context.MODE_PRIVATE);
        prep.putExtra("placeNow",
                places.getString("placeNow", ""));
        prep.putExtra("homeText",
                places.getString("homeText", ""));
        ctx.sendBroadcast(prep);
        boolean got = false;
        try {
            // v635: 带记忆时多一步更新调用，多等一会。
            got = latch.await(wantMem ? 75 : 30,
                    java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
        try {
            ctx.unregisterReceiver(once);
        } catch (Throwable ignored) {
        }
        if (got) {
            FileLog.i("Morning report via ai prep");
        } else {
            ctx.sendBroadcast(report);
            FileLog.i("Morning report sent (prep timeout)");
        }
    }

    /** v634: 昨日回顾的一份数据（本地统计产出）。 */
    private static class Digest {
        String head;
        String text;
        String chips;
        String aiBlob;
        // v753: 分页回顾页的统计段（随报告下发）：
        // total=昨日收纳（流水行数）；handled=昨日
        // 已处理（today_handled.txt 日期验真，取不
        // 到 -1）；dateText=昨日日期（带星期）。
        int total = -1;
        int handled = -1;
        String dateText;
    }

    /** v753: 昨日已处理——today_handled.txt 只存
     * 一天，日期对上昨天才是昨天的数；对不上（今
     * 早已处置过、文件已翻到今天）返回 -1 不冒充。 */
    private static int yesterdayHandled(String yday) {
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/today_handled.txt");
            if (s == null) {
                return -1;
            }
            String[] p = s.trim().split("\u0001", -1);
            if (p.length >= 2 && yday.equals(p[0])) {
                return Integer.parseInt(p[1].trim());
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** v634: 读昨天的按日流水做统计回顾：总数、应用
     * 排行、验证码次数、待取快递、今日行程；同时攒
     * 一份给 AI 的流水文本（带码条目只计数不入文本）。 */
    private Digest buildDigest(Context ctx) {
        try {
            String yday = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new java.util.Date(
                            System.currentTimeMillis()
                                    - 86400000L));
            // v716: 走 SettingsStore.readTextRobust——普通读
            // 被分区存储拦住时自动落 su 通道（用户 2026-11-29
            // 实测：文件在、284 行，就是 App 进程裸读被拦、
            // 异常被吞、回顾静默没出来）。结果三种都要打日志，
            // 不再静默。
            String jPath = SettingsStore.DIR_PUBLIC
                    + "/journal-" + yday + ".txt";
            String jContent = SettingsStore.readTextRobust(jPath);
            if (jContent == null) {
                if (SettingsStore.lastTextReadStatus()
                        == SettingsStore.TEXT_READ_MISSING) {
                    FileLog.i("Morning digest skip: journal missing");
                } else {
                    FileLog.i("Morning digest skip: read fail");
                }
                return null;
            }
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(jContent));
            Map<String, Integer> counts =
                    new LinkedHashMap<>();
            int total = 0;
            int codeCount = 0;
            int courierPending = 0;
            int blobLines = 0;
            List<String> chips = new ArrayList<>();
            StringBuilder blob = new StringBuilder();
            String today = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new java.util.Date());
            SimpleDateFormat dayFmt =
                    new SimpleDateFormat("yyyy-MM-dd",
                            Locale.US);
            String ln;
            while ((ln = r.readLine()) != null) {
                String[] parts = ln.split("\u0001", -1);
                if (parts.length < 6) {
                    continue;
                }
                total++;
                String label = parts[2];
                String title = parts[3];
                String text = parts[4];
                Integer c0 = counts.get(label);
                counts.put(label, c0 == null ? 1
                        : c0 + 1);
                if ("1".equals(parts[5])) {
                    codeCount++;
                    continue;
                }
                if (blobLines < 50) {
                    blob.append(label).append("｜")
                            .append(title).append("｜")
                            .append(text.length() > 80
                                    ? text.substring(0, 80)
                                    : text)
                            .append("\n");
                    blobLines++;
                }
                try {
                    long when = Long.parseLong(parts[0]);
                    InfoParse.Card card =
                            InfoParse.tryParse(parts[1],
                                    title, text, when);
                    if (card != null) {
                        if ("courier".equals(card.kind)) {
                            courierPending++;
                            if (chips.size() < 3) {
                                chips.add("待取 · "
                                        + (card.title != null
                                                ? card.title
                                                : label));
                            }
                        } else if (("train".equals(card.kind)
                                || "flight".equals(
                                        card.kind))
                                && card.eventTime > 0
                                && today.equals(dayFmt.format(
                                        new java.util.Date(
                                                card.eventTime)))
                                && chips.size() < 3) {
                            chips.add("今日出行 · "
                                    + (card.title != null
                                            ? card.title
                                            : ""));
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            r.close();
            if (total == 0) {
                FileLog.i("Morning digest ok n=0");
                return null;
            }
            StringBuilder tx = new StringBuilder();
            for (int k = 0; k < 3; k++) {
                String best = null;
                int bestN = 0;
                for (Map.Entry<String, Integer> e
                        : counts.entrySet()) {
                    if (e.getValue() > bestN) {
                        bestN = e.getValue();
                        best = e.getKey();
                    }
                }
                if (best == null) {
                    break;
                }
                counts.put(best, 0);
                if (k > 0) {
                    tx.append("、");
                }
                tx.append(best).append(" ").append(bestN)
                        .append(" 条");
            }
            tx.append("。");
            if (codeCount > 0) {
                tx.append("验证码 ").append(codeCount)
                        .append(" 次，已自动复制。");
            }
            if (courierPending > 0) {
                tx.append("快递 ").append(courierPending)
                        .append(" 件待取。");
            }
            Digest dg = new Digest();
            dg.head = "昨日回顾 · 共 " + total + " 条";
            dg.total = total;
            dg.handled = yesterdayHandled(yday);
            dg.dateText = new SimpleDateFormat(
                    "M月d日 E", Locale.CHINA)
                    .format(new java.util.Date(
                            System.currentTimeMillis()
                                    - 86400000L));
            dg.text = tx.toString();
            StringBuilder cb = new StringBuilder();
            for (int i = 0; i < chips.size(); i++) {
                if (i > 0) {
                    cb.append("\u0001");
                }
                cb.append(chips.get(i));
            }
            dg.chips = cb.toString();
            dg.aiBlob = blob.toString();
            FileLog.i("Morning digest ok n=" + total);
            return dg;
        } catch (Throwable t) {
            FileLog.i("Morning digest fail " + t);
            return null;
        }
    }

    /** v971: 一次取数的命中结果——天气 + 显示名 +
     * 来源 + 实际坐标（早报要拿 label 落卡与快照）。 */
    private static class WeatherHit {
        String[] w;
        String label = "";
        String src = "";
        double lat;
        double lon;
    }

    /** v971: 天气取数兜底链（早报与今日卡共用）——
     * 逐腿试、每腿成败已在各腿内部落日志、同坐标不
     * 重复请求：
     * ① 现行目标（自动定位优先；定位不可用时
     *    weatherTarget 内部已退设置城市，即原口径）；
     * ② 上次成功坐标（历次取数成功落盘在 prefs 的
     *    lastLat/lastLon——注意 weather_live.txt 从
     *    来只存城市名+天气值+时间戳、没有坐标，所
     *    以缓存坐标存 prefs，与 lat:<城市> 同一本账）；
     * ③ 设置城市目标（cityLatLon 解析，腿内自报）；
     * ④ 缓存城市名（lastPlace / weather_live 首字
     *    段）对应的坐标。
     * 全腿失败返回 null，lastWeatherError 留最后
     * 一腿的原因。
     * v976: 每腿开跑/跳过都打 legN try/skip 行、全链
     * 失败时四腿结局在日志里看得全；腿③只准用设置
     * 城市（cityOf），且腿①已是城市兜底时直接复用
     * 其目标——v975 真机日志里同一坏串被 geocode
     * 两遍（腿①的 weatherTarget 一遍 + 腿③
     * cityTarget 又一遍）就是没复用的账；腿④的缓
     * 存名（多半是显示标签）先走归一化+内置表、
     * 再走完整解析，不再拿原串 exact 匹配碰运气。 */
    private WeatherHit fetchWeatherChain(Context ctx) {
        lastWeatherError = "unknown";
        java.util.HashSet<String> tried =
                new java.util.HashSet<>();
        // 腿①：现行目标。
        WeatherTarget t = weatherTarget(ctx);
        boolean cityResolved = !"auto".equals(t.src);
        if (t.ok) {
            FileLog.i("Weather chain leg1 try src="
                    + t.src + " label=" + t.label);
            tried.add(coordKey(t.lat, t.lon));
            String[] w = fetchByLatLon(ctx, t.lat, t.lon);
            if (w != null) {
                saveLastGood(ctx, t.lat, t.lon, t.label);
                return hit(w, t.label, t.src, t.lat, t.lon);
            }
        } else {
            lastWeatherError = "no target (city="
                    + cityOf(ctx)
                    + " coords unresolved) : "
                    + lastWeatherError;
            FileLog.i("Weather chain leg1 no target: "
                    + lastWeatherError);
        }
        // 腿②：上次成功坐标直拉 forecast。
        double[] last = lastGoodLatLon(ctx);
        if (last == null) {
            FileLog.i("Weather chain leg2 skip: no "
                    + "last-good coords");
        } else if (!tried.add(
                coordKey(last[0], last[1]))) {
            FileLog.i("Weather chain leg2 skip: coords "
                    + "already tried");
        } else {
            FileLog.i("Weather chain leg2 try last-good "
                    + "coords " + last[0] + "," + last[1]);
            String[] w = fetchByLatLon(ctx, last[0],
                    last[1]);
            if (w != null) {
                return hit(w, lastGoodPlace(ctx), "cache",
                        last[0], last[1]);
            }
        }
        // 腿③：设置城市目标（只准用设置城市；腿①已
        // 是城市兜底时复用其目标、不重复解析）。
        WeatherTarget c = cityResolved
                ? t : cityTarget(ctx);
        if (!c.ok) {
            FileLog.i("Weather chain leg3 skip: city "
                    + "unresolved : " + lastWeatherError);
        } else if (!tried.add(coordKey(c.lat, c.lon))) {
            FileLog.i("Weather chain leg3 skip: coords "
                    + "already tried city=" + c.label);
        } else {
            FileLog.i("Weather chain leg3 try city "
                    + c.label);
            String[] w = fetchByLatLon(ctx, c.lat, c.lon);
            if (w != null) {
                rememberPlace(ctx, c);
                saveLastGood(ctx, c.lat, c.lon, c.label);
                return hit(w, c.label, "city", c.lat,
                        c.lon);
            }
        }
        // 腿④：缓存城市名——先归一化本地解析（缓存/
        // 内置表），没命中且不是刚解析过的设置城市
        // 本人才走完整解析链。
        String cc = cachedCityName(ctx);
        if (cc == null || cc.isEmpty()) {
            FileLog.i("Weather chain leg4 skip: no "
                    + "cached city name");
        } else {
            FileLog.i("Weather chain leg4 try cached "
                    + "name=" + cc);
            double[] ll = cityCachedLatLon(ctx, cc);
            if (ll == null && !cc.equals(cityOf(ctx))) {
                ll = cityLatLon(ctx, cc);
            }
            if (ll == null) {
                FileLog.i("Weather chain leg4 fail: "
                        + "name unresolved name=" + cc
                        + " : " + lastWeatherError);
            } else if (!tried.add(
                    coordKey(ll[0], ll[1]))) {
                FileLog.i("Weather chain leg4 skip: "
                        + "coords already tried");
            } else {
                String[] w = fetchByLatLon(ctx, ll[0],
                        ll[1]);
                if (w != null) {
                    saveLastGood(ctx, ll[0], ll[1], cc);
                    return hit(w, cc, "citycache", ll[0],
                            ll[1]);
                }
            }
        }
        FileLog.i("Weather chain fail: "
                + lastWeatherError);
        return null;
    }

    private static WeatherHit hit(String[] w, String label,
            String src, double lat, double lon) {
        WeatherHit h = new WeatherHit();
        h.w = w;
        h.label = label == null ? "" : label;
        h.src = src;
        h.lat = lat;
        h.lon = lon;
        return h;
    }

    private static String coordKey(double lat, double lon) {
        return Math.round(lat * 1000.0) + ","
                + Math.round(lon * 1000.0);
    }

    /** v971: 取数成功就把坐标+地名落 prefs，供下次
     * auto/城市都拉不到时直拉 forecast（腿②）。 */
    private static void saveLastGood(Context ctx,
            double lat, double lon, String label) {
        try {
            prefs(ctx).edit()
                    .putLong("lastLat",
                            Double.doubleToLongBits(lat))
                    .putLong("lastLon",
                            Double.doubleToLongBits(lon))
                    .putString("lastGoodPlace",
                            label == null ? "" : label)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private static double[] lastGoodLatLon(Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            if (p.contains("lastLat")
                    && p.contains("lastLon")) {
                double lat = Double.longBitsToDouble(
                        p.getLong("lastLat", 0));
                double lon = Double.longBitsToDouble(
                        p.getLong("lastLon", 0));
                if ((lat != 0 || lon != 0)
                        && Math.abs(lat) <= 90
                        && Math.abs(lon) <= 180) {
                    return new double[]{lat, lon};
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String lastGoodPlace(Context ctx) {
        try {
            String s = prefs(ctx).getString(
                    "lastGoodPlace", "");
            if (s != null && !s.trim().isEmpty()) {
                return s.trim();
            }
        } catch (Throwable ignored) {
        }
        return placeOf(ctx);
    }

    /** v971: 缓存城市名——先 lastPlace，再退
     * weather_live.txt 首字段（上次成功落盘的城
     * 市名）。 */
    private static String cachedCityName(Context ctx) {
        try {
            String s = prefs(ctx).getString("lastPlace",
                    "");
            if (s != null && !s.trim().isEmpty()) {
                return s.trim();
            }
        } catch (Throwable ignored) {
        }
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/weather_live.txt");
            if (s != null) {
                String[] p = s.trim().split("\u0001", -1);
                if (p.length >= 1
                        && !p[0].trim().isEmpty()) {
                    return p[0].trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v735: 今日卡实时天气入口——NS 代拉时用，
     * 城市与经纬度缓存口径与早报完全一致。
     * v971: 改走 fetchWeatherChain 逐腿兜底。 */
    public static String[] fetchWeatherNow(Context ctx) {
        try {
            MorningReceiver self = new MorningReceiver();
            WeatherHit h = self.fetchWeatherChain(ctx);
            return h == null ? null : h.w;
        } catch (Throwable t) {
            lastWeatherError = "fetchWeatherNow : "
                    + describe(t);
            return null;
        }
    }

    /** v976: 城市名归一化级别——原串 → 市级（截到
     * 第一个「市」为止）→ 裸市名（去掉尾「市」）。
     * 例：「重庆市江北区」→ [重庆市江北区, 重庆市,
     * 重庆]；「重庆市」→ [重庆市, 重庆]；「重庆」
     * → [重庆]。解析链逐级尝试、任一级命中即用。 */
    private static java.util.List<String> cityNameLevels(
            String raw) {
        java.util.LinkedHashSet<String> set =
                new java.util.LinkedHashSet<>();
        if (raw != null) {
            String s = raw.trim();
            if (!s.isEmpty()) {
                set.add(s);
                int shi = s.indexOf('市');
                if (shi > 0 && shi < s.length() - 1) {
                    set.add(s.substring(0, shi + 1));
                }
                for (String n : new java.util.ArrayList<>(
                        set)) {
                    if (n.endsWith("市")
                            && n.length() > 2) {
                        set.add(n.substring(0,
                                n.length() - 1));
                    }
                }
            }
        }
        return new java.util.ArrayList<>(set);
    }

    /** prefs 里以往解析落盘的单名缓存坐标（lat:<名>
     * / lon:<名>），没有返回 null、不打日志（来源
     * 日志由调用方按 via 名补）。 */
    private static double[] prefsCachedLatLon(
            Context ctx, String name) {
        try {
            SharedPreferences p = prefs(ctx);
            if (p.contains("lat:" + name)
                    && p.contains("lon:" + name)) {
                double[] ll = new double[]{
                        Double.longBitsToDouble(
                                p.getLong("lat:" + name, 0)),
                        Double.longBitsToDouble(
                                p.getLong("lon:" + name, 0))};
                if (ll[0] != 0 || ll[1] != 0) {
                    return ll;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void cacheLatLon(Context ctx,
            String name, double[] ll) {
        try {
            prefs(ctx).edit()
                    .putLong("lat:" + name,
                            Double.doubleToLongBits(ll[0]))
                    .putLong("lon:" + name,
                            Double.doubleToLongBits(ll[1]))
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** v976: 内置坐标表——v845 的重庆兜底（wei 导
     * 出配置里的 lat/lon 29.56026, 106.55771）沿用，
     * 改按归一名比对：候选名与表内名相等或互相包
     * 含即命中（「重庆市」「重庆市江北区」剥级后
     * 的「重庆」都算）。 */
    private static final Object[][] BUILTIN_CITY = {
            {"重庆", 29.56026, 106.55771},
    };

    private static double[] builtinLatLon(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim();
        if (n.length() < 2) {
            return null;
        }
        for (Object[] row : BUILTIN_CITY) {
            String b = (String) row[0];
            if (n.equals(b) || n.contains(b)
                    || b.contains(n)) {
                return new double[]{
                        (Double) row[1], (Double) row[2]};
            }
        }
        return null;
    }

    /** v971: 城市名 → 已知坐标（只查本地），不走网
     * 络。兜底链最后一腿用。
     * v976: 改归一化逐级查——每一级先 prefs 缓存、
     * 再内置表（归一名比对）；原串 exact 匹配在
     * 「重庆市江北区」这类标签串上永远落空，就是
     * v975 日志里腿④全程沉默的原因。 */
    private static double[] cityCachedLatLon(
            Context ctx, String city) {
        for (String n : cityNameLevels(city)) {
            double[] ll = prefsCachedLatLon(ctx, n);
            if (ll != null) {
                FileLog.i("Weather city coords src="
                        + "cache city=" + city
                        + " via=" + n);
                return ll;
            }
            double[] b = builtinLatLon(n);
            if (b != null) {
                FileLog.i("Weather city coords src="
                        + "builtin city=" + city
                        + " via=" + n);
                return b;
            }
        }
        return null;
    }

    /** v976: Open-Meteo geocode 单名查询（容错版）
     * ——响应没有 results 字段 / results 为空 =
     * 「无匹配」回 null 并打 no match，不再把
     * JSONException("No value for results") 当整
     * 链死因（v975 真机死因实锤：「重庆市江北区」
     * 与「江北区」的响应根本没有 results 字段）。 */
    private static double[] geocodeLatLon(Context ctx,
            String name) {
        try {
            JSONObject g = new JSONObject(get(
                    "https://geocoding-api.open-meteo.com"
                            + "/v1/search?name="
                            + URLEncoder.encode(
                                    name, "UTF-8")
                            + "&count=1&language=zh"
                            + "&format=json"));
            org.json.JSONArray rs =
                    g.optJSONArray("results");
            if (rs == null || rs.length() == 0) {
                lastWeatherError = "geocode no match "
                        + "city=" + name;
                FileLog.i("Weather geocode no match "
                        + "city=" + name);
                return null;
            }
            JSONObject first = rs.getJSONObject(0);
            double lat = first.getDouble("latitude");
            double lon = first.getDouble("longitude");
            FileLog.i("Weather geocode ok city=" + name
                    + " -> " + lat + "," + lon);
            return new double[]{lat, lon};
        } catch (Throwable t) {
            lastWeatherError = "geocode city=" + name
                    + " : " + describe(t);
            FileLog.i("Weather geocode fail "
                    + lastWeatherError);
            return null;
        }
    }

    /** v976: Nominatim 按名解析（OpenStreetMap，
     * 免费无 Key）——「重庆市江北区」这类区县全名
     * Open-Meteo geocoding 查不到，Nominatim 能给
     * 区县级坐标。只借它做名字→坐标，天气数据仍
     * 走 Open-Meteo forecast 不变。命中坐标由调用
     * 方落 prefs 缓存，下次同名直吃缓存。 */
    private static double[] nominatimSearchLatLon(
            String name) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/search?format=json&limit=1"
                            + "&q=" + URLEncoder.encode(
                                    name, "UTF-8");
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            org.json.JSONArray arr =
                    new org.json.JSONArray(sb.toString());
            if (arr.length() == 0) {
                lastWeatherError = "nominatim no match "
                        + "name=" + name;
                FileLog.i("Weather nominatim no match "
                        + "name=" + name);
                return null;
            }
            JSONObject first = arr.getJSONObject(0);
            double lat = first.getDouble("lat");
            double lon = first.getDouble("lon");
            FileLog.i("Weather nominatim ok name=" + name
                    + " -> " + lat + "," + lon);
            return new double[]{lat, lon};
        } catch (Throwable t) {
            lastWeatherError = "nominatim name=" + name
                    + " : " + describe(t);
            FileLog.i("Weather nominatim fail "
                    + lastWeatherError);
            return null;
        }
    }

    /** v935: 城市名 → 经纬度，失败返回 null。
     * v976: 改逐级解析链（wei 定精度优先序）：归一
     * 化级别 = 原串 → 市级 → 裸市名；原串先 prefs
     * 缓存 → Nominatim 区县解析 → geocode（容
     * 错）；其余级别先缓存 → geocode；全级落空最
     * 后按归一名查内置表。每一级尝试都打日志，成
     * 功坐标落缓存（剥级命中的同时落原串名，下次
     * 原串直吃缓存）。 */
    private static double[] cityLatLon(Context ctx,
            String city) {
        java.util.List<String> names =
                cityNameLevels(city);
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            double[] ll = prefsCachedLatLon(ctx, n);
            if (ll != null) {
                FileLog.i("Weather city coords src="
                        + "cache city=" + city
                        + " via=" + n);
                return ll;
            }
            if (i == 0) {
                ll = nominatimSearchLatLon(n);
                if (ll != null) {
                    cacheLatLon(ctx, city, ll);
                    return ll;
                }
            }
            ll = geocodeLatLon(ctx, n);
            if (ll != null) {
                cacheLatLon(ctx, n, ll);
                if (!n.equals(city)) {
                    cacheLatLon(ctx, city, ll);
                }
                return ll;
            }
        }
        for (String n : names) {
            double[] b = builtinLatLon(n);
            if (b != null) {
                FileLog.i("Weather city coords src="
                        + "builtin city=" + city
                        + " via=" + n);
                return b;
            }
        }
        lastWeatherError = "resolve city=" + city
                + " : all levels no match";
        FileLog.i("Weather resolve fail "
                + lastWeatherError);
        return null;
    }

    /** 拉天气：{状况, 最低, 最高, 降雨概率, AQI, 代码,
     * 当前温度(v735 加)}。 */
    private String[] fetchWeather(Context ctx, String city) {
        double[] ll = cityLatLon(ctx, city);
        if (ll == null) {
            return null;
        }
        return fetchByLatLon(ctx, ll[0], ll[1]);
    }

    /** v935: 按经纬度拉天气（自动定位与城市模式
     * 共用）。
     * v977: 接口选了「自定义」且地址非空时先走自
     * 定义接口（按响应形状认格式）；自定义任何失
     * 败都落日志后回退下面这条内置 Open-Meteo 腿，
     * 用户无感。坐标解析链（哪组坐标）与本方法无
     * 关，仍由 fetchWeatherChain 逐腿决定。 */
    private String[] fetchByLatLon(Context ctx, double lat,
            double lon) {
        // v980: 日出日落先清，成功解析才写（防旧值
        // 残留给下一份天气）。
        lastWxSunriseMin = -1;
        lastWxSunsetMin = -1;
        if (wxCustomReady(ctx)) {
            String[] cw = fetchCustomWeather(ctx, lat,
                    lon);
            if (cw != null) {
                lastWeatherSrc = WX_SRC_CUSTOM;
                return cw;
            }
        }
        try {
            JSONObject f = new JSONObject(get(
                    "https://api.open-meteo.com/v1/forecast"
                            + "?latitude=" + lat
                            + "&longitude=" + lon
                            + "&daily=temperature_2m_max,"
                            + "temperature_2m_min,weather_code,"
                            + "precipitation_probability_max,"
                            + "sunrise,sunset"
                            + "&current=temperature_2m"
                            + "&timezone=auto&forecast_days=1"));
            JSONObject daily = f.getJSONObject("daily");
            // v980: 日出日落随手记下（信息卡背景判昼
            // 夜），缺字段就留 -1 走粗判。
            try {
                org.json.JSONArray srs = daily
                        .optJSONArray("sunrise");
                org.json.JSONArray sss = daily
                        .optJSONArray("sunset");
                if (srs != null && srs.length() > 0) {
                    lastWxSunriseMin = isoToMinutes(
                            srs.optString(0, ""));
                }
                if (sss != null && sss.length() > 0) {
                    lastWxSunsetMin = isoToMinutes(
                            sss.optString(0, ""));
                }
            } catch (Throwable ignored) {
            }
            int code = daily.getJSONArray("weather_code")
                    .optInt(0, -1);
            double tmax = daily
                    .getJSONArray("temperature_2m_max")
                    .optDouble(0);
            double tmin = daily
                    .getJSONArray("temperature_2m_min")
                    .optDouble(0);
            int pp = daily.getJSONArray(
                    "precipitation_probability_max")
                    .optInt(0, -1);
            int aqi = -1;
            try {
                JSONObject a = new JSONObject(get(
                        "https://air-quality-api.open-meteo"
                                + ".com/v1/air-quality"
                                + "?latitude=" + lat
                                + "&longitude=" + lon
                                + "&current=us_aqi"
                                + "&forecast_days=1"));
                aqi = a.getJSONObject("current")
                        .optInt("us_aqi", -1);
            } catch (Throwable ignored) {
            }
            // v735: 当前温度（今日卡大字用）；拿不到
            // 退最高温，别让整份天气陪葬。
            double cur = tmax;
            try {
                org.json.JSONObject curObj =
                        f.optJSONObject("current");
                if (curObj != null) {
                    cur = curObj.optDouble(
                            "temperature_2m", tmax);
                }
            } catch (Throwable ignored) {
            }
            FileLog.i("Weather forecast ok lat=" + lat
                    + " lon=" + lon + " cond="
                    + condText(code));
            lastWeatherSrc = WX_SRC_OPENMETEO;
            return new String[]{condText(code),
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(pp),
                    String.valueOf(aqi),
                    String.valueOf(code),
                    String.valueOf(Math.round(cur))};
        } catch (Throwable t) {
            // v971: 原来这里把异常整个吞掉只回 null，
            // 整晚失败断不了案——现在带坐标+异常类名
            // 与 message 落日志，并存 lastWeatherError
            // 供上层失败行拼后缀。
            lastWeatherError = "forecast lat=" + lat
                    + " lon=" + lon + " : " + describe(t);
            FileLog.i("Weather forecast fail "
                    + lastWeatherError);
            return null;
        }
    }

    /** v977: 自定义接口取数——用户粘贴的完整地址
     * 里 {lat}/{lon} 按当前坐标替换（顺序用户自己
     * 在地址里排，彩云就是经度在前写 {lon},{lat}）。
     * 响应按形状认格式：含 result.realtime 按彩云
     * 解析；含 current/current_weather/daily 按
     * Open-Meteo 解析；两种都不像判失败。任何失
     * 败返回 null，上层回退内置 Open-Meteo。地址
     * 本串绝不进日志：失败原因只留异常类名与
     * get() 自产的「HTTP 码 @ 域名」（不含路径与
     * 参数，天然不带 Token）。 */
    private String[] fetchCustomWeather(Context ctx,
            double lat, double lon) {
        String tpl = wxApiUrl(ctx);
        if (tpl == null || tpl.isEmpty()) {
            return null;
        }
        String url = tpl.replace("{lat}",
                String.valueOf(lat)).replace("{lon}",
                String.valueOf(lon));
        String body;
        try {
            body = get(url);
        } catch (Throwable t) {
            String why = customFailReason(t);
            lastWeatherError = "custom fetch : " + why;
            FileLog.i("Weather custom fail: " + why);
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONObject result =
                    root.optJSONObject("result");
            if (result != null
                    && result.optJSONObject("realtime")
                            != null) {
                if (root.has("status")
                        && !"ok".equals(root.optString(
                                "status", ""))) {
                    lastWeatherError =
                            "custom caiyun status="
                                    + root.optString(
                                            "status", "");
                    FileLog.i("Weather custom fail: "
                            + lastWeatherError);
                    return null;
                }
                String[] w = parseCaiyun(root);
                if (w != null) {
                    FileLog.i("Weather custom ok "
                            + "fmt=caiyun lat=" + lat
                            + " lon=" + lon + " cond="
                            + w[0]);
                    return w;
                }
                lastWeatherError =
                        "custom caiyun parse fail";
                FileLog.i("Weather custom fail: "
                        + "caiyun shape parse fail");
                return null;
            }
            if (root.has("current")
                    || root.has("current_weather")
                    || root.has("daily")) {
                String[] w = parseOpenMeteoJson(root);
                if (w != null) {
                    FileLog.i("Weather custom ok "
                            + "fmt=openmeteo lat=" + lat
                            + " lon=" + lon + " cond="
                            + w[0]);
                    return w;
                }
                lastWeatherError =
                        "custom openmeteo parse fail";
                FileLog.i("Weather custom fail: "
                        + "openmeteo shape parse fail");
                return null;
            }
            lastWeatherError =
                    "custom unrecognized shape";
            FileLog.i("Weather custom fail: "
                    + "unrecognized response shape");
            return null;
        } catch (Throwable t) {
            String why = customFailReason(t);
            lastWeatherError = "custom parse : " + why;
            FileLog.i("Weather custom fail: " + why);
            return null;
        }
    }

    /** v977: 自定义接口失败原因的脱敏一句话——只
     * 留异常类名；message 仅当是 get() 自产的
     * 「HTTP <码> @ <域名>」时才带（那种 message
     * 结构上不含路径/参数/Token），其余 message 一
     * 律丢弃（MalformedURLException 之类会把完整
     * 地址写进 message，绝不能落日志）。 */
    private static String customFailReason(Throwable t) {
        if (t == null) {
            return "null";
        }
        String m = t.getMessage();
        if (m != null && m.startsWith("HTTP ")) {
            return t.getClass().getSimpleName()
                    + ": " + m;
        }
        return t.getClass().getSimpleName();
    }

    /** v977: 彩云响应 → 与内置 Open-Meteo 路径完全
     * 相同的内部结果 {状况, 最低, 最高, 降雨概率%,
     * AQI, 内部代码, 当前温度}。daily.temperature
     * [0] 是今天（max/min）；降水概率优先 daily
     * .precipitation[0]，缺了退 realtime 的；AQI
     * 用 realtime.air_quality.aqi.chn（没有给 -1，
     * 与 Open-Meteo 拿不到 AQI 同口径）。关键字段
     * 缺失返回 null（上层回退）。 */
    private String[] parseCaiyun(JSONObject root) {
        try {
            JSONObject result =
                    root.optJSONObject("result");
            if (result == null) {
                return null;
            }
            JSONObject rt =
                    result.optJSONObject("realtime");
            if (rt == null) {
                return null;
            }
            String sky = rt.optString("skycon", "");
            double cur = rt.optDouble("temperature",
                    Double.NaN);
            double tmin = Double.NaN;
            double tmax = Double.NaN;
            int pp = -1;
            JSONObject daily =
                    result.optJSONObject("daily");
            if (daily != null) {
                org.json.JSONArray temps =
                        daily.optJSONArray("temperature");
                if (temps != null
                        && temps.length() > 0) {
                    JSONObject d0 =
                            temps.optJSONObject(0);
                    if (d0 != null) {
                        tmax = d0.optDouble("max",
                                Double.NaN);
                        tmin = d0.optDouble("min",
                                Double.NaN);
                    }
                }
                org.json.JSONArray prec = daily
                        .optJSONArray("precipitation");
                if (prec != null && prec.length() > 0) {
                    JSONObject p0 =
                            prec.optJSONObject(0);
                    if (p0 != null) {
                        double pv = p0.optDouble(
                                "probability", -1);
                        if (pv >= 0) {
                            pp = (int) Math.round(
                                    pv * 100);
                        }
                    }
                }
                // v980: 日出日落（彩云 daily.sunrise/
                // sunset[0]，字段 time 是 "HH:MM"、
                // datetime 是 ISO 串，两者任一可解）。
                try {
                    org.json.JSONArray srs = daily
                            .optJSONArray("sunrise");
                    org.json.JSONArray sss = daily
                            .optJSONArray("sunset");
                    if (srs != null
                            && srs.length() > 0) {
                        JSONObject o =
                                srs.optJSONObject(0);
                        if (o != null) {
                            int m = isoToMinutes(
                                    o.optString("time",
                                            ""));
                            if (m < 0) {
                                m = isoToMinutes(o
                                        .optString(
                                        "datetime", ""));
                            }
                            lastWxSunriseMin = m;
                        }
                    }
                    if (sss != null
                            && sss.length() > 0) {
                        JSONObject o =
                                sss.optJSONObject(0);
                        if (o != null) {
                            int m = isoToMinutes(
                                    o.optString("time",
                                            ""));
                            if (m < 0) {
                                m = isoToMinutes(o
                                        .optString(
                                        "datetime", ""));
                            }
                            lastWxSunsetMin = m;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (pp < 0) {
                JSONObject pr =
                        rt.optJSONObject("precipitation");
                if (pr != null) {
                    double pv = pr.optDouble(
                            "probability", -1);
                    if (pv < 0) {
                        JSONObject local = pr
                                .optJSONObject("local");
                        if (local != null) {
                            pv = local.optDouble(
                                    "probability", -1);
                        }
                    }
                    if (pv >= 0) {
                        pp = (int) Math.round(pv * 100);
                    }
                }
            }
            int aqi = -1;
            JSONObject aq =
                    rt.optJSONObject("air_quality");
            if (aq != null) {
                JSONObject a =
                        aq.optJSONObject("aqi");
                if (a != null) {
                    aqi = a.optInt("chn", -1);
                }
            }
            if (Double.isNaN(tmin)
                    || Double.isNaN(tmax)) {
                return null;
            }
            double curUse = Double.isNaN(cur)
                    ? tmax : cur;
            return new String[]{skyconText(sky),
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(pp),
                    String.valueOf(aqi),
                    String.valueOf(skyconCode(sky)),
                    String.valueOf(Math.round(curUse))};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v977: Open-Meteo 形状的响应 → 内部结果（与
     * fetchByLatLon 的解析同口径，但只吃手里这份
     * JSON：自定义地址是一次调用，AQI 另在空气质
     * 量接口里、这里拿不到给 -1）。 */
    private String[] parseOpenMeteoJson(JSONObject f) {
        try {
            JSONObject daily =
                    f.optJSONObject("daily");
            if (daily == null) {
                return null;
            }
            int code = daily.getJSONArray("weather_code")
                    .optInt(0, -1);
            // v980: 用户地址里若带了 sunrise/sunset
            // 就顺手记下（信息卡背景判昼夜），没有
            // 就留 -1 走粗判。
            try {
                org.json.JSONArray srs = daily
                        .optJSONArray("sunrise");
                org.json.JSONArray sss = daily
                        .optJSONArray("sunset");
                if (srs != null && srs.length() > 0) {
                    lastWxSunriseMin = isoToMinutes(
                            srs.optString(0, ""));
                }
                if (sss != null && sss.length() > 0) {
                    lastWxSunsetMin = isoToMinutes(
                            sss.optString(0, ""));
                }
            } catch (Throwable ignored) {
            }
            double tmax = daily
                    .getJSONArray("temperature_2m_max")
                    .optDouble(0);
            double tmin = daily
                    .getJSONArray("temperature_2m_min")
                    .optDouble(0);
            int pp = daily.getJSONArray(
                    "precipitation_probability_max")
                    .optInt(0, -1);
            double cur = tmax;
            JSONObject curObj =
                    f.optJSONObject("current");
            if (curObj != null) {
                cur = curObj.optDouble(
                        "temperature_2m", tmax);
            } else {
                JSONObject cw = f.optJSONObject(
                        "current_weather");
                if (cw != null) {
                    cur = cw.optDouble("temperature",
                            tmax);
                    if (code < 0) {
                        code = cw.optInt("weathercode",
                                -1);
                    }
                }
            }
            return new String[]{condText(code),
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(pp),
                    String.valueOf(-1),
                    String.valueOf(code),
                    String.valueOf(Math.round(cur))};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v977: 彩云 skycon → 中文状况（按官方 skycon
     * 表；带 _DAY/_NIGHT 的先按全名对，未知值剥掉
     * 昼夜后缀再按大类兜底）。 */
    private static String skyconText(String sky) {
        if (sky == null) {
            return "多云";
        }
        switch (sky) {
            case "CLEAR_DAY": case "CLEAR_NIGHT":
                return "晴";
            case "PARTLY_CLOUDY_DAY":
            case "PARTLY_CLOUDY_NIGHT":
                return "多云";
            case "CLOUDY_DAY": case "CLOUDY_NIGHT":
            case "CLOUDY":
                return "阴";
            case "LIGHT_HAZE": return "轻度霾";
            case "MODERATE_HAZE": return "中度霾";
            case "HEAVY_HAZE": return "重度霾";
            case "LIGHT_RAIN": return "小雨";
            case "MODERATE_RAIN": return "中雨";
            case "HEAVY_RAIN": return "大雨";
            case "STORM_RAIN": return "暴雨";
            case "THUNDER_SHOWER": return "雷阵雨";
            case "HAIL": return "冰雹";
            case "SLEET": return "雨夹雪";
            case "FOG": return "雾";
            case "LIGHT_SNOW": return "小雪";
            case "MODERATE_SNOW": return "中雪";
            case "HEAVY_SNOW": return "大雪";
            case "STORM_SNOW": return "暴雪";
            case "DUST": return "浮尘";
            case "SAND": return "沙尘";
            case "WIND": return "大风";
            default: break;
        }
        String b = sky.replace("_DAY", "")
                .replace("_NIGHT", "");
        if (b.contains("THUNDER")) {
            return "雷阵雨";
        }
        if (b.contains("RAIN")) {
            return "雨";
        }
        if (b.contains("SNOW")) {
            return "雪";
        }
        if (b.contains("HAZE")) {
            return "霾";
        }
        if (b.contains("FOG")) {
            return "雾";
        }
        if (b.contains("CLEAR")) {
            return "晴";
        }
        if (b.contains("CLOUD")) {
            return "阴";
        }
        return "多云";
    }

    /** v977: 彩云 skycon → 内部天气代码（只供
     * rainLikely 与早报的雾判断消费，与 condText
     * 的 WMO 代码同表：雨雪按量级对位、雾 45、霾
     * 归 3（状况文字本身已带「霾」，不触发雾话
     * 术）、雨夹雪归 61 让带伞判断成立）。
     * v982: 雨夹雪改归内部码 100（非 WMO 码）——
     * 信息卡天气背景要把雨夹雪与纯雨分开画
     * （BubbleWindow.wxBgStateOf 码 100 → SLEET
     * 态）；带伞判断由 rainLikely 补 100 保持成立，
     * 状况文字仍由 skyconText 出「雨夹雪」，不经
     * condText。 */
    private static int skyconCode(String sky) {
        if (sky == null) {
            return 2;
        }
        String b = sky.replace("_DAY", "")
                .replace("_NIGHT", "");
        switch (b) {
            case "CLEAR": return 0;
            case "PARTLY_CLOUDY": return 2;
            case "CLOUDY": return 3;
            case "LIGHT_HAZE":
            case "MODERATE_HAZE":
            case "HEAVY_HAZE": return 3;
            case "FOG": return 45;
            case "LIGHT_RAIN": return 61;
            case "MODERATE_RAIN": return 63;
            case "HEAVY_RAIN": return 65;
            case "STORM_RAIN": return 82;
            case "THUNDER_SHOWER": return 95;
            case "HAIL": return 96;
            case "SLEET": case "RAIN_SNOW":
                return 100;
            case "LIGHT_SNOW": return 71;
            case "MODERATE_SNOW": return 73;
            case "HEAVY_SNOW": return 75;
            case "STORM_SNOW": return 75;
            case "DUST": case "SAND":
            case "WIND": return 3;
            default: return 2;
        }
    }

    /** v971: 最近一次天气链失败的可读原因（异常类名
     * + message / HTTP 状态），供 NS「Today weather
     * fetch fail: …」与早报「Morning fetch fail: …」
     * 拼后缀；同进程静态，取数线程同步写、上层紧跟
     * 着读。 */
    public static volatile String lastWeatherError =
            "unknown";

    /** v971: 异常一句话（类名 + message，message 为
     * 空时不拼冒号）。 */
    private static String describe(Throwable t) {
        if (t == null) {
            return "null";
        }
        String m = t.getMessage();
        return t.getClass().getSimpleName()
                + (m == null || m.isEmpty() ? "" : ": " + m);
    }

    /** v935: 一次取数的目标——显示名 + 经纬度 + 来
     * 源（auto=自动定位 / city=设置城市）。 */
    private static class WeatherTarget {
        String label = "";
        String src = "city";
        double lat;
        double lon;
        boolean ok;
    }

    private static class AutoPlace {
        double lat;
        double lon;
        String label = "";
    }

    /** v935: 解析本次取数目标：自动模式先试定位，
     * 拿不到静默退设置城市；结果顺手记下显示名
     * （lastPlace），供今日卡实时天气标注同口径。 */
    private static WeatherTarget weatherTarget(
            Context ctx) {
        if (locAuto(ctx)) {
            AutoPlace p = resolveAutoPlace(ctx);
            if (p != null) {
                WeatherTarget t = new WeatherTarget();
                t.label = p.label;
                t.lat = p.lat;
                t.lon = p.lon;
                t.src = "auto";
                t.ok = true;
                rememberPlace(ctx, t);
                return t;
            }
            FileLog.i("Morning weather auto unavailable,"
                    + " fallback city");
        } else {
            // v976: 手动城市模式这条路径原来全程零日
            // 志——v975 日志里 auto 腿日志一行没出
            // 现、腿①为什么没目标无从判断，这里补
            // 一行自报模式与设置城市。
            FileLog.i("Weather target mode=city city="
                    + cityOf(ctx));
        }
        WeatherTarget t = cityTarget(ctx);
        rememberPlace(ctx, t);
        return t;
    }

    private static WeatherTarget cityTarget(Context ctx) {
        WeatherTarget t = new WeatherTarget();
        t.label = cityOf(ctx);
        t.src = "city";
        double[] ll = cityLatLon(ctx, t.label);
        if (ll != null) {
            t.lat = ll[0];
            t.lon = ll[1];
            t.ok = true;
        }
        return t;
    }

    private static void rememberPlace(Context ctx,
            WeatherTarget t) {
        try {
            prefs(ctx).edit()
                    .putString("lastPlace", t.label)
                    .putString("lastPlaceSrc", t.src)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** v971: freshLocation 最近一次拿不到点的原因
     * （resolveAutoPlace 落日志用）。 */
    private static volatile String lastAutoFail = "";

    /** v935: 自动定位取点 + 反查地名；无权限/拿不到
     * 位置返回 null（上层退城市）。
     * v971: 原来四种失败（无权限 / 无 LocationManager
     * / last-known 过期 / 单次定位超时）全压成一个
     * null、只留一行 auto unavailable，分不清是哪
     * 种——现在逐项自报原因。 */
    private static AutoPlace resolveAutoPlace(
            Context ctx) {
        try {
            if (ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                FileLog.i("Weather auto leg fail: no "
                        + "coarse location permission");
                return null;
            }
            android.location.Location loc =
                    freshLocation(ctx);
            if (loc == null) {
                FileLog.i("Weather auto leg fail: "
                        + lastAutoFail);
                return null;
            }
            AutoPlace p = new AutoPlace();
            p.lat = loc.getLatitude();
            p.lon = loc.getLongitude();
            p.label = geocodeLabel(ctx, p.lat, p.lon);
            FileLog.i("Weather auto leg ok lat=" + p.lat
                    + " lon=" + p.lon + " label="
                    + p.label);
            return p;
        } catch (Throwable t) {
            FileLog.i("Weather auto leg fail: "
                    + describe(t));
            return null;
        }
    }

    /** v935: 取一次粗定位——先用数小时内的 last-
     * known；没有再单次请求（网络/GPS 谁先到用谁，
     * 总等约 10 秒）。调用方都在后台线程。 */
    private static android.location.Location
            freshLocation(Context ctx) {
        lastAutoFail = "";
        try {
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                lastAutoFail = "no LocationManager";
                return null;
            }
            String[] providers = {
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            android.location.Location best = null;
            for (String pr : providers) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(pr);
                    if (l != null && (best == null
                            || l.getTime()
                                    > best.getTime())) {
                        best = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (best != null
                    && System.currentTimeMillis()
                            - best.getTime()
                            < 24L * 3600000L) {
                // v976: 新鲜度门槛 6h → 24h（wei 定：
                // 家里位置基本不变、天气不需要分钟级
                // 新鲜）；用的是多旧的点打进日志，超
                // 24h 才轮到下面的单次定位去现拿。
                FileLog.i("Weather auto leg last-known "
                        + "ok age="
                        + ((System.currentTimeMillis()
                                - best.getTime())
                                / 3600000L)
                        + "h provider="
                        + best.getProvider());
                return best;
            }
            final java.util.concurrent.CountDownLatch
                    latch = new java.util.concurrent
                            .CountDownLatch(1);
            final android.location.Location[] got =
                    new android.location.Location[1];
            android.os.HandlerThread ht =
                    new android.os.HandlerThread(
                            "morning-loc");
            ht.start();
            android.location.LocationListener ll =
                    new android.location.LocationListener() {
                        @Override
                        public void onLocationChanged(
                                android.location.Location l) {
                            if (l != null
                                    && got[0] == null) {
                                got[0] = l;
                                latch.countDown();
                            }
                        }
                    };
            boolean any = false;
            String[] singles = {
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .GPS_PROVIDER};
            for (String pr : singles) {
                try {
                    lm.requestSingleUpdate(pr, ll,
                            ht.getLooper());
                    any = true;
                } catch (Throwable ignored) {
                }
            }
            if (any) {
                try {
                    latch.await(10,
                            java.util.concurrent
                                    .TimeUnit.SECONDS);
                } catch (Throwable ignored) {
                }
            } else {
                // v971: 两个 provider 都注册不上单次
                // 更新——原因单独记，别和超时混。
                lastAutoFail = "no provider accepted "
                        + "single update";
            }
            try {
                lm.removeUpdates(ll);
            } catch (Throwable ignored) {
            }
            try {
                ht.quitSafely();
            } catch (Throwable ignored) {
            }
            // 新定位拿不到、last-known 又超过 24 小
            // 时：宁可退城市，也别拿旧地点报天气。
            if (got[0] == null && lastAutoFail.isEmpty()) {
                // v971: 把「为什么没拿到」说清：有没有
                // last-known、过期多久。
                lastAutoFail = best == null
                        ? "no fix (no last-known, single "
                                + "update timeout)"
                        : "no fix (last-known stale "
                                + ((System.currentTimeMillis()
                                        - best.getTime())
                                        / 3600000L)
                                + "h, single update timeout)";
            }
            return got[0];
        } catch (Throwable t) {
            lastAutoFail = describe(t);
            return null;
        }
    }

    /** v937: 地名缓存版本——v935 落的缓存只有
     * 市名、v936 在同一位置直接命中、Nominatim
     * 根本没跑。版本不符就作废重查，查到后按本
     * 版本落缓存，之后同坐标照旧吃缓存。
     * v976: 升到 976——标签粒度改街区级，旧版区县
     * 级缓存作废一次、按新粒度重查。 */
    private static final int LABEL_VER = 976;

    /** v935: 系统 Geocoder 反查区县级地名（市 +
     * 区县），按坐标（约百米）缓存；反查不到返回
     * 「当前位置」。
     * v936: 国行 ROM 的 Geocoder 经常只给到市——
     * 没给出区县级（subLocality 空或与 locality
     * 相同）时再走 OpenStreetMap Nominatim 免费
     * 反查补区名，拼「市+区」；Nominatim 也拿不到
     * 就维持原显示。失败静默、不阻塞早报。
     * v937: 缓存加版本标记（LABEL_VER），旧版
     * 缓存作废一次、重走反查链；Nominatim 拼名
     * 市级优先用 state（见 nominatimPlace）。
     * v976: 标签细化到街区级（wei 定：精确到街
     * 区）——Geocoder 的 thoroughfare（街道/路）
     * 优先、featureName 兜底，拼「市+街区」；Geo-
     * coder 只给到区县时再用 Nominatim reverse
     * zoom=18 补 suburb/neighbourhood/road 级名
     * 字；两腿都只到区县就用区县、不硬凑。标签
     * 只管显示，绝不回流当查询城市（查询只走
     * cityOf 设置城市 + 归一化解析链）。 */
    private static String geocodeLabel(Context ctx,
            double lat, double lon) {
        String key = "geo:" + Math.round(lat * 1000.0)
                + "," + Math.round(lon * 1000.0);
        try {
            if (prefs(ctx).getInt("geoLabelVer", 0)
                    == LABEL_VER) {
                String cached = prefs(ctx).getString(
                        key, "");
                if (cached != null
                        && !cached.isEmpty()) {
                    return cached;
                }
            }
        } catch (Throwable ignored) {
        }
        String label = "";
        String src = "";
        String loc = "";
        String sub = "";
        String thor = "";
        String feat = "";
        try {
            if (android.location.Geocoder.isPresent()) {
                android.location.Geocoder g =
                        new android.location.Geocoder(
                                ctx, Locale.CHINA);
                java.util.List<android.location.Address>
                        list = g.getFromLocation(
                                lat, lon, 1);
                if (list != null && !list.isEmpty()) {
                    android.location.Address a =
                            list.get(0);
                    if (a.getLocality() != null) {
                        loc = a.getLocality().trim();
                    }
                    if (a.getSubLocality() != null) {
                        sub = a.getSubLocality().trim();
                    }
                    if (a.getThoroughfare() != null) {
                        thor = a.getThoroughfare()
                                .trim();
                    }
                    if (a.getFeatureName() != null) {
                        feat = a.getFeatureName()
                                .trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        boolean hasDistrict = !sub.isEmpty()
                && !sub.equals(loc);
        // v976: 街区级段——thoroughfare（街道/路）
        // 优先；featureName 是具体地点名，只在没
        // 有 thoroughfare 时兜底（纯数字门牌/与市
        // 或区同名的跳过，缺哪个跳哪个、不拼空段）。
        String street = "";
        if (!thor.isEmpty() && !thor.equals(loc)
                && !thor.equals(sub)) {
            street = thor;
        } else if (!feat.isEmpty() && !feat.equals(loc)
                && !feat.equals(sub)
                && !feat.matches("[0-9\\-\\s]+")) {
            street = feat;
        }
        if (street.isEmpty()) {
            // Geocoder 没给到街区级：Nominatim
            // zoom=18 补一腿（suburb/neighbourhood/
            // road/quarter）。
            street = nominatimStreet(lat, lon);
        }
        if (!loc.isEmpty() && !street.isEmpty()
                && !street.equals(loc)) {
            label = loc + street;
            src = "street";
        } else if (hasDistrict) {
            label = loc + sub;
            src = "geocoder";
        } else {
            // v936: Geocoder 只给到市（或全空）——
            // Nominatim 补区名。
            String[] nm = nominatimPlace(lat, lon);
            if (nm != null) {
                // v937: 市级优先用 Nominatim 的
                // state（如「重庆市」），Geocoder
                // 的 locality 只作兜底。
                String city = !nm[0].isEmpty()
                        ? nm[0] : loc;
                String dist = nm[1];
                if (!dist.isEmpty()
                        && !dist.equals(city)) {
                    label = city + dist;
                    src = "nominatim";
                } else if (!dist.isEmpty()) {
                    // 区级与市级同名：只出一个，
                    // 不拼成重复名。
                    label = dist;
                    src = "nominatim";
                } else if (!city.isEmpty()) {
                    label = city;
                    src = "nominatim";
                }
            }
            // v976: Nominatim 也只给到市级、但街区
            // 名（zoom=18 那腿）拿到了：拼「市+街
            // 区」，别停在光秃秃的市名。
            if (!street.isEmpty() && nm != null
                    && !label.isEmpty()) {
                String cityOnly = !nm[0].isEmpty()
                        ? nm[0] : loc;
                if (label.equals(cityOnly)
                        && !street.equals(label)) {
                    label = label + street;
                    src = "nominatim";
                }
            }
            if (label.isEmpty()) {
                // Nominatim 也没补到：维持 v935
                // 显示（市名 / 区县同名只出一个）。
                StringBuilder sb =
                        new StringBuilder();
                sb.append(loc);
                if (!sub.isEmpty()
                        && !sub.equals(loc)) {
                    sb.append(sub);
                }
                label = sb.toString().trim();
                src = "geocoder";
            }
        }
        if (label.isEmpty()) {
            return "当前位置";
        }
        FileLog.i("Morning geocode src=" + src
                + " label=" + label);
        try {
            prefs(ctx).edit().putString(key, label)
                    .putInt("geoLabelVer", LABEL_VER)
                    .apply();
        } catch (Throwable ignored) {
        }
        return label;
    }

    /** v976: Nominatim reverse zoom=18 街区级名
     * ——address 里 suburb / neighbourhood /
     * road / quarter 第一个非空的；拿不到返回
     * ""（静默，标签退回区县级）。与 nominatim-
     * Place（zoom=14 取市区）分工：这条只补街区
     * 粒度。 */
    private static String nominatimStreet(
            double lat, double lon) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/reverse?format=jsonv2"
                            + "&lat=" + lat
                            + "&lon=" + lon
                            + "&zoom=18&addressdetails=1"
                            + "&accept-language=zh-CN";
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            JSONObject addr = new JSONObject(
                    sb.toString()).optJSONObject(
                            "address");
            if (addr == null) {
                return "";
            }
            return firstOf(addr, "suburb",
                    "neighbourhood", "road", "quarter");
        } catch (Throwable t) {
            return "";
        }
    }

    /** v936: Nominatim 反查（免费）——返回
     * [市, 区]，区取 address 里 county/district/
     * suburb/town 第一个非空的。拿不到返回 null。
     * v937: 市级取 state/city 第一个非空的且
     * state 优先——city 字段在新区这类地方会与
     * district 同名（如都为「两江新区」），拿它
     * 当市级拼名会出重复，state 才是「重庆市」
     * 这一级。 */
    private static String[] nominatimPlace(
            double lat, double lon) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/reverse?format=jsonv2"
                            + "&lat=" + lat
                            + "&lon=" + lon
                            + "&zoom=14&addressdetails=1"
                            + "&accept-language=zh-CN";
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            JSONObject addr = new JSONObject(
                    sb.toString()).optJSONObject(
                            "address");
            if (addr == null) {
                return null;
            }
            String dist = firstOf(addr, "county",
                    "district", "suburb", "town");
            String city = firstOf(addr, "state",
                    "city");
            if (dist.isEmpty() && city.isEmpty()) {
                return null;
            }
            return new String[]{city, dist};
        } catch (Throwable t) {
            return null;
        }
    }

    private static String firstOf(JSONObject o,
            String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "");
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    private static boolean rainLikely(int code, int pp) {
        if (pp >= 50) {
            return true;
        }
        switch (code) {
            case 51: case 53: case 55:
            case 61: case 63: case 65:
            case 80: case 81: case 82:
            case 95: case 96: case 99:
            // v982: 内部码 100 = 彩云雨夹雪（原归
            // 61），带伞判断保持成立。
            case 100:
                return true;
            default:
                return false;
        }
    }

    private static String condText(int code) {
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

    /** v641: 一周统计（本地版）：过去 7 天流水的
     * 总数/应用 Top3/验证码次数 + 采样流水给 AI。 */
    static class Weekly {
        String head;
        String text;
        String aiBlob;
        // v753: 分页周总结页的统计段：total=上周收
        // 纳总数；busiest=最忙星期（按日流水行数最
        // 大的一天）；topApps=高频应用前二；range=
        // 周期起止。取不到留空，页面不排那段。
        int total = -1;
        String busiest;
        String topApps;
        String range;
    }

    private static Weekly buildWeekly(Context ctx) {
        try {
            SimpleDateFormat df = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US);
            int total = 0;
            int codeCount = 0;
            Map<String, Integer> byLabel =
                    new LinkedHashMap<>();
            StringBuilder blob = new StringBuilder();
            int blobLines = 0;
            long dayMs = 86400000L;
            long now = System.currentTimeMillis();
            // v716: 同 buildDigest——7 天流水改走
            // readTextRobust（裸读会被分区存储拦、异常被
            // 吞、周回顾静默消失），并统计读到的天数打日志。
            int daysRead = 0;
            boolean anyFail = false;
            // v753: 按日计数，找最忙的一天。
            int bestDayTotal = 0;
            int bestDayBack = -1;
            for (int back = 7; back >= 1; back--) {
                String ds = df.format(new java.util.Date(
                        now - back * dayMs));
                String dayContent =
                        SettingsStore.readTextRobust(
                                SettingsStore.DIR_PUBLIC
                                        + "/journal-" + ds
                                        + ".txt");
                if (dayContent == null) {
                    if (SettingsStore.lastTextReadStatus()
                            == SettingsStore
                                    .TEXT_READ_FAIL) {
                        anyFail = true;
                    }
                    continue;
                }
                daysRead++;
                int dayTotal = 0;
                BufferedReader br = new BufferedReader(
                        new java.io.StringReader(
                                dayContent));
                String ln;
                while ((ln = br.readLine()) != null) {
                    String[] parts = ln.split("\u0001",
                            -1);
                    if (parts.length < 6) {
                        continue;
                    }
                    total++;
                    dayTotal++;
                    if ("1".equals(parts[5])) {
                        codeCount++;
                        continue;
                    }
                    Integer c = byLabel.get(parts[2]);
                    byLabel.put(parts[2],
                            c == null ? 1 : c + 1);
                    if (blobLines < 60) {
                        blob.append(parts[2]).append("｜")
                                .append(parts[3])
                                .append("｜")
                                .append(parts[4].length()
                                        > 60
                                        ? parts[4]
                                                .substring(0,
                                                        60)
                                        : parts[4])
                                .append("\n");
                        blobLines++;
                    }
                }
                br.close();
                if (dayTotal > bestDayTotal) {
                    bestDayTotal = dayTotal;
                    bestDayBack = back;
                }
            }
            if (total == 0) {
                if (daysRead == 0) {
                    FileLog.i(anyFail
                            ? "Morning weekly skip: read fail"
                            : "Morning weekly skip: journals missing");
                } else {
                    FileLog.i("Morning weekly ok days="
                            + daysRead);
                }
                return null;
            }
            Weekly w = new Weekly();
            java.text.SimpleDateFormat md =
                    new java.text.SimpleDateFormat(
                            "M月d日", Locale.US);
            w.head = "上周小结 · " + md.format(
                    new java.util.Date(now - 7 * dayMs))
                    + "–" + md.format(new java.util.Date(
                            now - dayMs));
            StringBuilder t = new StringBuilder();
            t.append("上周共收 ").append(total)
                    .append(" 条通知。");
            java.util.List<Map.Entry<String, Integer>>
                    top = new ArrayList<>(
                            byLabel.entrySet());
            for (int i = 0; i < 3 && i < top.size();
                    i++) {
                int best = i;
                for (int j = i + 1; j < top.size(); j++) {
                    if (top.get(j).getValue()
                            > top.get(best).getValue()) {
                        best = j;
                    }
                }
                Map.Entry<String, Integer> tmp =
                        top.get(i);
                top.set(i, top.get(best));
                top.set(best, tmp);
            }
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < 3 && i < top.size();
                    i++) {
                if (i > 0) {
                    names.append("、");
                }
                names.append(top.get(i).getKey())
                        .append(" ")
                        .append(top.get(i).getValue())
                        .append(" 条");
            }
            if (!top.isEmpty()) {
                t.append(names).append(" 最多。");
            }
            if (codeCount > 0) {
                t.append("验证码 ").append(codeCount)
                        .append(" 次。");
            }
            w.text = t.toString();
            // v753: 统计段（现有流水口径现算）：总数、
            // 最忙星期、高频前二、周期起止。
            w.total = total;
            if (bestDayBack > 0) {
                java.util.Calendar bc =
                        java.util.Calendar.getInstance();
                bc.setTimeInMillis(now
                        - bestDayBack * dayMs);
                String[] dayNames = {"周日", "周一",
                        "周二", "周三", "周四", "周五",
                        "周六"};
                w.busiest = dayNames[bc.get(
                        java.util.Calendar.DAY_OF_WEEK)
                        - 1];
            }
            if (!top.isEmpty()) {
                StringBuilder ta = new StringBuilder();
                for (int i = 0; i < 2 && i < top.size();
                        i++) {
                    if (i > 0) {
                        ta.append(" / ");
                    }
                    ta.append(top.get(i).getKey());
                }
                w.topApps = ta.toString();
            }
            w.range = md.format(new java.util.Date(
                    now - 7 * dayMs)) + " – " + md.format(
                    new java.util.Date(now - dayMs));
            w.aiBlob = blob.toString();
            FileLog.i("Morning weekly ok days=" + daysRead);
            return w;
        } catch (Throwable t) {
            FileLog.i("Morning weekly skip: read fail");
            return null;
        }
    }

    /** v635: 位置采样——取一次最近位置（粗定位、
     * 约百米精度），攒样本学「家」：凌晨 0-5 点出现
     * 最多的点（≥3 次）算家。结果存 flymebobo_places
     * （placeNow/homeText），喂给 AI 记忆更新。权限
     * 没给或拿不到位置就静默跳过。NS 的 AI 分析路径
     * 也会调（3 小时节流），样本才攒得起来。 */
    public static void samplePlace(Context ctx) {
        try {
            if (ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                return;
            }
            android.content.SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            if (now - places.getLong("lastSampleAt", 0)
                    < 3L * 3600000L) {
                return;
            }
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                return;
            }
            android.location.Location loc = null;
            try {
                loc = lm.getLastKnownLocation(
                        android.location.LocationManager
                                .NETWORK_PROVIDER);
            } catch (Throwable ignored) {
            }
            if (loc == null) {
                try {
                    loc = lm.getLastKnownLocation(
                            android.location.LocationManager
                                    .GPS_PROVIDER);
                } catch (Throwable ignored) {
                }
            }
            if (loc == null || now - loc.getTime()
                    > 24L * 3600000L) {
                return;
            }
            double la = Math.round(
                    loc.getLatitude() * 1000.0) / 1000.0;
            double lo = Math.round(
                    loc.getLongitude() * 1000.0) / 1000.0;
            String key = la + "," + lo;
            org.json.JSONArray arr;
            try {
                arr = new org.json.JSONArray(
                        places.getString("samples", "[]"));
            } catch (Throwable t) {
                arr = new org.json.JSONArray();
            }
            org.json.JSONObject one =
                    new org.json.JSONObject();
            one.put("t", now);
            one.put("k", key);
            arr.put(one);
            while (arr.length() > 80) {
                arr.remove(0);
            }
            android.content.SharedPreferences.Editor ed =
                    places.edit();
            ed.putString("samples", arr.toString());
            ed.putLong("lastSampleAt", now);
            // 现在的地名（按点缓存反查）
            String geoKey = "geo:" + key;
            String placeText = places.getString(geoKey,
                    "");
            if (placeText.isEmpty()) {
                placeText = reversePlace(la, lo);
                if (!placeText.isEmpty()) {
                    ed.putString(geoKey, placeText);
                }
            }
            if (!placeText.isEmpty()) {
                ed.putString("placeNow", placeText);
            }
            // 学家：凌晨样本最多的点
            java.util.Map<String, Integer> night =
                    new java.util.HashMap<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                java.util.Calendar c =
                        java.util.Calendar.getInstance();
                c.setTimeInMillis(o.optLong("t", 0));
                int h = c.get(
                        java.util.Calendar.HOUR_OF_DAY);
                if (h >= 0 && h < 5) {
                    String k = o.optString("k", "");
                    Integer n = night.get(k);
                    night.put(k, n == null ? 1 : n + 1);
                }
            }
            String homeKey = null;
            int homeN = 2;
            for (java.util.Map.Entry<String, Integer> e
                    : night.entrySet()) {
                if (e.getValue() > homeN) {
                    homeN = e.getValue();
                    homeKey = e.getKey();
                }
            }
            if (homeKey != null && !homeKey.equals(
                    places.getString("homeKey", ""))) {
                String[] parts = homeKey.split(",");
                String ht = reversePlace(
                        Double.parseDouble(parts[0]),
                        Double.parseDouble(parts[1]));
                ed.putString("homeKey", homeKey);
                if (!ht.isEmpty()) {
                    ed.putString("homeText", ht);
                    FileLog.i("Morning learned home " + ht);
                }
            }
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    /** 经纬度反查区县名（BigDataCloud 免费接口）。 */
    private static String reversePlace(double la,
            double lo) {
        try {
            JSONObject o = new JSONObject(get(
                    "https://api.bigdatacloud.net/data/"
                            + "reverse-geocode-client"
                            + "?latitude=" + la
                            + "&longitude=" + lo
                            + "&localityLanguage=zh"));
            String city = o.optString("city", "");
            String loc = o.optString("locality", "");
            if (loc.isEmpty()) {
                loc = o.optString(
                        "principalSubdivision", "");
            }
            String t = city + (loc.equals(city) ? "" : loc);
            return t == null ? "" : t.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection)
                new URL(url).openConnection();
        // v971: 超时给足到 10s/10s（原 8s 单发一抖就
        // 死）；并显式查 HTTP 状态码——非 2xx 直接带
        // 码抛错，免得失败原因被 getInputStream 的模
        // 糊异常吞掉。
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent",
                "flymebobo-morning");
        int status = c.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new java.io.IOException(
                    "HTTP " + status + " @ "
                            + c.getURL().getHost());
        }
        BufferedReader in = new BufferedReader(
                new InputStreamReader(c.getInputStream(),
                        "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = in.readLine()) != null) {
            sb.append(ln);
        }
        in.close();
        return sb.toString();
    }
}
