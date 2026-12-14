package com.chenan.flymebobo;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v909: 记忆本数据源之一——应用使用情况。
 *
 * 采集走 SystemUI 进程：模块代码本就驻留在 SystemUI
 * 里（XposedEntry.tryInit），以 SystemUI 的特权身份调
 * UsageStatsManager，不需要 App 进程去申请「使用情况
 * 访问」授权（wei 定：绕开手动授权）。聚合口径：昨日
 * 一整天——每应用总时长 Top5、深夜（23:00–05:00）还
 * 在用的应用、昨日活动时段（首末次前台事件）。结果
 * 写 /sdcard/flymebobo/usage_facts.txt（与天气缓存同
 * 通道），NS 在记忆 prep 时按日期验真读成补充事实。
 * 查不到/没权限/任何异常一律静默跳过（fail-open），
 * 绝不让 SystemUI 崩。 */
public class UsageFacts {

    public static final String FILE_NAME =
            "usage_facts.txt";

    private static volatile long lastAttemptAt = 0;
    private static volatile boolean kicked = false;

    public static String path() {
        return SettingsStore.DIR_PUBLIC + "/" + FILE_NAME;
    }

    private static String ydayStr() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new java.util.Date(
                        System.currentTimeMillis()
                                - 86400000L));
    }

    /** SystemUI 侧启动：init 后 90 秒先采一次，之后
     * 每 2 小时巡一次（collectIfDue 内部按日期节流，
     * 一天只真采一次）。 */
    public static void kick(final Context ctx) {
        if (kicked || ctx == null) {
            return;
        }
        kicked = true;
        try {
            final Handler h = new Handler(
                    Looper.getMainLooper());
            final Runnable[] self = new Runnable[1];
            self[0] = new Runnable() {
                @Override
                public void run() {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            collectIfDue(ctx);
                        }
                    }, "usage-facts").start();
                    try {
                        h.postDelayed(self[0],
                                2L * 3600000L);
                    } catch (Throwable ignored) {
                    }
                }
            };
            h.postDelayed(self[0], 90000L);
        } catch (Throwable ignored) {
        }
    }

    /** 采昨日聚合，写文件。文件里已是昨日的日期就
     * 跳过；失败 30 分钟内不重试，免得没权限时反复
     * 敲系统服务。 */
    public static void collectIfDue(Context ctx) {
        try {
            // v1151: 安全区「使用情况·日历·音乐采
            // 样」门——防护开且逐项未开时不采（读
            // 口在 MemoryFacts 另有同门兜底）。
            try {
                android.content.SharedPreferences sf =
                        ctx.getSharedPreferences(
                                "flymebobo_features",
                                Context.MODE_PRIVATE);
                if (FeatureFlags
                        .safetyMasterEffective(sf)) {
                    return;
                }
            } catch (Throwable ignored) {
            }
            String target = ydayStr();
            String existing = SettingsStore
                    .readTextRobust(path());
            if (existing != null && existing
                    .startsWith("date=" + target)) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastAttemptAt < 1800000L) {
                return;
            }
            lastAttemptAt = now;
            UsageStatsManager usm =
                    (UsageStatsManager) ctx.getSystemService(
                            Context.USAGE_STATS_SERVICE);
            if (usm == null) {
                return;
            }
            Calendar day = Calendar.getInstance();
            day.set(Calendar.HOUR_OF_DAY, 0);
            day.set(Calendar.MINUTE, 0);
            day.set(Calendar.SECOND, 0);
            day.set(Calendar.MILLISECOND, 0);
            long dayEnd = day.getTimeInMillis();
            long dayBegin = dayEnd - 86400000L;
            // —— 每应用总时长（昨日聚合） ——
            List<UsageStats> stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    dayBegin, dayEnd);
            Map<String, Long> totals = new HashMap<>();
            if (stats != null) {
                for (UsageStats s : stats) {
                    if (s == null) {
                        continue;
                    }
                    String p = s.getPackageName();
                    if (p == null
                            || "com.android.systemui"
                                    .equals(p)) {
                        continue;
                    }
                    long t = s
                            .getTotalTimeInForeground();
                    if (t <= 0) {
                        continue;
                    }
                    Long old = totals.get(p);
                    totals.put(p, (old == null ? 0L : old)
                            + t);
                }
            }
            List<Map.Entry<String, Long>> sorted =
                    new ArrayList<>(totals.entrySet());
            Collections.sort(sorted,
                    new Comparator<Map.Entry<String,
                            Long>>() {
                        @Override
                        public int compare(
                                Map.Entry<String, Long> a,
                                Map.Entry<String, Long> b) {
                            return Long.compare(
                                    b.getValue(),
                                    a.getValue());
                        }
                    });
            PackageManager pm = ctx.getPackageManager();
            StringBuilder top = new StringBuilder();
            int nTop = 0;
            for (Map.Entry<String, Long> e : sorted) {
                if (e.getValue() < 60000L
                        || nTop >= 5) {
                    continue;
                }
                if (top.length() > 0) {
                    top.append("；");
                }
                top.append(label(pm, e.getKey()))
                        .append(" ")
                        .append(durText(e.getValue()));
                nTop++;
            }
            // —— 事件一遍扫：昨日活动时段 + 深夜应用 ——
            long nightBegin = dayBegin
                    + 23L * 3600000L;
            long nightEnd = dayEnd + 5L * 3600000L;
            Map<String, Integer> nightCounts =
                    new HashMap<>();
            long first = 0, last = 0;
            UsageEvents evs = usm.queryEvents(dayBegin,
                    nightEnd);
            if (evs != null) {
                UsageEvents.Event ev =
                        new UsageEvents.Event();
                while (evs.hasNextEvent()) {
                    evs.getNextEvent(ev);
                    if (ev.getEventType()
                            != UsageEvents.Event
                                    .ACTIVITY_RESUMED) {
                        continue;
                    }
                    long ts = ev.getTimeStamp();
                    String p = ev.getPackageName();
                    if (p == null
                            || "com.android.systemui"
                                    .equals(p)) {
                        continue;
                    }
                    if (ts < dayEnd) {
                        if (first == 0 || ts < first) {
                            first = ts;
                        }
                        if (ts > last) {
                            last = ts;
                        }
                    }
                    if (ts >= nightBegin) {
                        Integer c = nightCounts.get(p);
                        nightCounts.put(p, c == null
                                ? 1 : c + 1);
                    }
                }
            }
            List<Map.Entry<String, Integer>> nightSorted =
                    new ArrayList<>(nightCounts.entrySet());
            Collections.sort(nightSorted,
                    new Comparator<Map.Entry<String,
                            Integer>>() {
                        @Override
                        public int compare(
                                Map.Entry<String,
                                        Integer> a,
                                Map.Entry<String,
                                        Integer> b) {
                            return Integer.compare(
                                    b.getValue(),
                                    a.getValue());
                        }
                    });
            StringBuilder night = new StringBuilder();
            int nNight = 0;
            for (Map.Entry<String, Integer> e
                    : nightSorted) {
                if (nNight >= 4) {
                    break;
                }
                if (night.length() > 0) {
                    night.append("、");
                }
                night.append(label(pm, e.getKey()));
                nNight++;
            }
            String span = "";
            if (first > 0 && last > first) {
                SimpleDateFormat hm =
                        new SimpleDateFormat("HH:mm",
                                Locale.US);
                span = hm.format(new java.util.Date(first))
                        + "–" + hm.format(
                                new java.util.Date(last));
            }
            if (top.length() == 0
                    && night.length() == 0
                    && span.isEmpty()) {
                FileLog.i("UsageFacts empty (no data)");
                return;
            }
            File dir = new File(SettingsStore.DIR_PUBLIC);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            FileWriter wr = new FileWriter(
                    new File(path()), false);
            wr.write("date=" + target + "\n");
            wr.write("top=" + top + "\n");
            wr.write("night=" + night + "\n");
            wr.write("span=" + span + "\n");
            wr.close();
            FileLog.i("UsageFacts collected for "
                    + target);
        } catch (Throwable t) {
            // 没权限（SecurityException）也走这里：
            // 只留一行，不重试风暴、不崩。
            FileLog.i("UsageFacts collect skip " + t);
        }
    }

    private static String label(PackageManager pm,
            String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(
                    pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            if (l != null && l.length() > 0) {
                return l.toString();
            }
        } catch (Throwable ignored) {
        }
        int dot = pkg.lastIndexOf('.');
        return dot >= 0 && dot < pkg.length() - 1
                ? pkg.substring(dot + 1) : pkg;
    }

    private static String durText(long ms) {
        long min = ms / 60000L;
        if (min >= 60) {
            long h = min / 60;
            long m = min % 60;
            return "约" + h + "小时"
                    + (m > 0 ? m + "分钟" : "");
        }
        return "约" + Math.max(1, min) + "分钟";
    }

    /** NS 侧读：日期对得上 yday 才用，拼成一句事实
     * 文字；文件缺失/过期/读不到返回空串。 */
    public static String factsTextFor(String yday) {
        try {
            if (yday == null || yday.isEmpty()) {
                return "";
            }
            String s = SettingsStore.readTextRobust(
                    path());
            if (s == null || !s.startsWith(
                    "date=" + yday)) {
                return "";
            }
            String top = "", night = "", span = "";
            for (String ln : s.split("\n")) {
                if (ln.startsWith("top=")) {
                    top = ln.substring(4).trim();
                } else if (ln.startsWith("night=")) {
                    night = ln.substring(6).trim();
                } else if (ln.startsWith("span=")) {
                    span = ln.substring(5).trim();
                }
            }
            StringBuilder sb = new StringBuilder();
            if (!top.isEmpty()) {
                sb.append("昨日常用应用：").append(top)
                        .append("。");
            }
            if (!night.isEmpty()) {
                sb.append("深夜（23点到5点）还在用：")
                        .append(night).append("。");
            }
            if (!span.isEmpty()) {
                sb.append("昨日活动时段约 ").append(span)
                        .append("。");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
