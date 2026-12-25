package com.chenan.flymebobo;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v909: 记忆本的本机事实沉淀（App 进程侧）——
 * 音乐播放记录、信息卡沉淀、日历读取，以及把各路
 * 事实（使用情况/日历/音乐/信息卡）拼成一段「补充
 * 事实」给记忆更新与早报/回顾的 prep 用。全部只在
 * 本机落文字，不出手机；读不到/没权限一律返回空，
 * fail-open。 */
public class MemoryFacts {

    private static final String MUSIC_FILE =
            "music_plays.txt";
    private static final String INFO_FILE =
            "info_facts.txt";

    private static volatile String lastMusicKey = "";

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new java.util.Date());
    }

    private static List<String> readLines(Context ctx,
            String name) {
        List<String> out = new ArrayList<>();
        try {
            File f = new File(ctx.getFilesDir(), name);
            if (!f.exists()) {
                return out;
            }
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(
                            new FileInputStream(f),
                            "UTF-8"));
            String ln;
            while ((ln = r.readLine()) != null) {
                if (!ln.isEmpty()) {
                    out.add(ln);
                }
            }
            r.close();
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void writeLines(Context ctx,
            String name, List<String> lines) {
        try {
            FileOutputStream out = new FileOutputStream(
                    new File(ctx.getFilesDir(), name));
            for (String ln : lines) {
                out.write((ln + "\n").getBytes("UTF-8"));
            }
            out.close();
        } catch (Throwable ignored) {
        }
    }

    private static String norm(String s) {
        return s == null ? "" : s.replace(" ", "")
                .replace("　", "").trim();
    }

    // ————— 音乐播放记录 —————

    /** v1151: 安全区「使用情况·日历·音乐采样」
     * 门（预览定稿）。v1153: 逐项撤掉、只读安全
     * 开关。v1358（wei 2026-12-23：安全开关取消，
     * AI 总开关开了默认全部给予）：门改读 AI 总开
     * 关——AI 关时，记忆本这三路采样（写入与读出）
     * 整体停；信息卡沉淀（本 App 自有数据）不归
     * 此门、照常。 */
    private static boolean secUsageBlocked(Context ctx) {
        try {
            if (ctx == null) {
                return false;
            }
            android.content.SharedPreferences f =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            // v1155: 收敛到全树唯一口径（承接推
            // 导同源，见 FeatureFlags）。
            // v1358（wei 2026-12-23：安全开关取消，
            // AI 总开关开了默认全部给予）：门改读
            // AI 总开关——AI 关时使用情况·日历·音
            // 乐采样整件停。
            return !FeatureFlags.aiEnabled;
        } catch (Throwable t) {
            return false;
        }
    }

    /** NS 音乐管线认出当前曲目时调（refreshLyric
     * FromActive 解出歌名/歌手处）。同一首连续轮询
     * 靠内存守卫挡掉，不重复落盘；按日去重，文件滚
     * 动保留最近 300 行。 */
    public static void notePlayed(Context ctx,
            String song, String artist) {
        try {
            if (secUsageBlocked(ctx)) {
                return;
            }
            if (ctx == null || song == null
                    || song.trim().isEmpty()) {
                return;
            }
            String s = song.trim();
            String a = artist == null ? ""
                    : artist.trim();
            String key = s + "\u0000" + a;
            if (key.equals(lastMusicKey)) {
                return;
            }
            lastMusicKey = key;
            String line = today() + "\u0001" + s
                    + "\u0001" + a;
            List<String> lines = readLines(ctx,
                    MUSIC_FILE);
            if (lines.contains(line)) {
                return;
            }
            lines.add(line);
            while (lines.size() > 300) {
                lines.remove(0);
            }
            writeLines(ctx, MUSIC_FILE, lines);
        } catch (Throwable ignored) {
        }
    }

    /** 近 7 天汇总：常听歌手/歌曲（各 Top3、至少
     * 听过 2 次才报，免得一首歌也算常听）。 */
    public static String musicFactsText(Context ctx) {
        try {
            if (secUsageBlocked(ctx)) {
                return "";
            }
            long cutoff = System.currentTimeMillis()
                    - 7L * 86400000L;
            SimpleDateFormat df = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US);
            Map<String, Integer> byArtist =
                    new HashMap<>();
            Map<String, Integer> bySong =
                    new HashMap<>();
            for (String ln : readLines(ctx, MUSIC_FILE)) {
                String[] p = ln.split("\u0001", -1);
                if (p.length < 3) {
                    continue;
                }
                try {
                    if (df.parse(p[0]).getTime()
                            < cutoff) {
                        continue;
                    }
                } catch (Throwable t) {
                    continue;
                }
                if (!p[2].isEmpty()) {
                    Integer c = byArtist.get(p[2]);
                    byArtist.put(p[2], c == null
                            ? 1 : c + 1);
                }
                String sk = p[2].isEmpty() ? p[1]
                        : p[1] + " · " + p[2];
                Integer c2 = bySong.get(sk);
                bySong.put(sk, c2 == null ? 1 : c2 + 1);
            }
            String artists = topText(byArtist, 3);
            String songs = topText(bySong, 3);
            StringBuilder sb = new StringBuilder();
            if (!artists.isEmpty()) {
                sb.append("常听的歌手：").append(artists)
                        .append("。");
            }
            if (!songs.isEmpty()) {
                sb.append("常听的歌：").append(songs)
                        .append("。");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1329: 播放记录原样读出（{日期，歌名，歌手}，
     * 供风格归纳用；AI 总开关关着时返回空，与
     * musicFactsText 同门；v1358 安全开关取消）。 */
    public static List<String[]> playedSongs(
            Context ctx) {
        List<String[]> out = new ArrayList<>();
        try {
            if (secUsageBlocked(ctx)) {
                return out;
            }
            for (String ln : readLines(ctx, MUSIC_FILE)) {
                String[] p = ln.split("\u0001", -1);
                if (p.length < 3) {
                    continue;
                }
                out.add(new String[]{p[0], p[1], p[2]});
            }
        } catch (Throwable t) {
        }
        return out;
    }

    private static String topText(
            Map<String, Integer> map, int limit) {
        List<Map.Entry<String, Integer>> list =
                new ArrayList<>(map.entrySet());
        java.util.Collections.sort(list,
                new java.util.Comparator<Map.Entry<
                        String, Integer>>() {
                    @Override
                    public int compare(
                            Map.Entry<String, Integer> a,
                            Map.Entry<String, Integer> b) {
                        return Integer.compare(
                                b.getValue(), a.getValue());
                    }
                });
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Map.Entry<String, Integer> e : list) {
            if (e.getValue() < 2 || n >= limit) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("、");
            }
            sb.append(e.getKey()).append("（")
                    .append(e.getValue()).append("次）");
            n++;
        }
        return sb.toString();
    }

    // ————— 信息卡沉淀 —————

    /** 信息卡落地时把地点类事实原文沉淀一行（prep
     * 时整段给 AI 归纳进 places/habits）。归一去重，
     * 滚动保留最近 200 行。 */
    public static void depositInfoFact(Context ctx,
            String fact) {
        try {
            if (ctx == null || fact == null
                    || fact.trim().isEmpty()) {
                return;
            }
            String f = fact.trim();
            if (f.length() > 80) {
                f = f.substring(0, 80);
            }
            String nf = norm(f);
            List<String> lines = readLines(ctx,
                    INFO_FILE);
            for (String ln : lines) {
                String[] p = ln.split("\u0001", -1);
                String old = p.length >= 2 ? p[1] : ln;
                String no = norm(old);
                if (!no.isEmpty() && (no.contains(nf)
                        || nf.contains(no))) {
                    return;
                }
            }
            lines.add(today() + "\u0001" + f);
            while (lines.size() > 200) {
                lines.remove(0);
            }
            writeLines(ctx, INFO_FILE, lines);
        } catch (Throwable ignored) {
        }
    }

    /** v1246: 待办链路测试清理——按原文删沉淀行
     * （与 depositInfoFact 同一归一口径）。 */
    public static void removeInfoFact(Context ctx,
            String fact) {
        try {
            if (ctx == null || fact == null
                    || fact.trim().isEmpty()) {
                return;
            }
            String nf = norm(fact.trim());
            List<String> lines = readLines(ctx,
                    INFO_FILE);
            boolean changed = false;
            for (int i = lines.size() - 1; i >= 0; i--) {
                String ln = lines.get(i);
                String[] p = ln.split("\\u0001", -1);
                String old = p.length >= 2 ? p[1] : ln;
                String no = norm(old);
                if (!no.isEmpty() && (no.contains(nf)
                        || nf.contains(no))) {
                    lines.remove(i);
                    changed = true;
                }
            }
            if (changed) {
                writeLines(ctx, INFO_FILE, lines);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 最近 15 条沉淀，拼成一段。 */    public static String infoFactsText(Context ctx) {
        try {
            List<String> lines = readLines(ctx,
                    INFO_FILE);
            StringBuilder sb = new StringBuilder();
            int from = Math.max(0, lines.size() - 15);
            for (int i = from; i < lines.size(); i++) {
                String[] p = lines.get(i)
                        .split("\u0001", -1);
                String f = p.length >= 2 ? p[1]
                        : lines.get(i);
                if (f.isEmpty()) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append("；");
                }
                sb.append(f);
            }
            return sb.length() == 0 ? ""
                    : "信息卡沉淀：" + sb + "。";
        } catch (Throwable t) {
            return "";
        }
    }

    // ————— 日历 —————

    /** 读日历：昨天到未来 7 天的事件（标题+时间，
     * 周期事件标注每周/每天等）。没 READ_CALENDAR
     * 权限或读不到返回空串。 */
    public static String calendarFacts(Context ctx) {
        return calendarFacts(ctx, true);
    }

    /** v1231: 早报往前看版日历——只取今天起未来
     * 7 天，昨天不进早报素材。 */
    public static String calendarFactsForward(
            Context ctx) {
        return calendarFacts(ctx, false);
    }

    private static String calendarFacts(Context ctx,
            boolean includeYesterday) {
        Cursor cur = null;
        try {
            if (secUsageBlocked(ctx)) {
                return "";
            }
            if (ctx == null || ctx.checkSelfPermission(
                    android.Manifest.permission
                            .READ_CALENDAR)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                return "";
            }
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long begin = c.getTimeInMillis()
                    - (includeYesterday
                            ? 86400000L : 0L);
            long end = c.getTimeInMillis()
                    + 7L * 86400000L;
            Uri.Builder ub = CalendarContract
                    .Instances.CONTENT_URI.buildUpon();
            android.content.ContentUris.appendId(ub,
                    begin);
            android.content.ContentUris.appendId(ub,
                    end);
            Uri uri = ub.build();
            cur = ctx.getContentResolver().query(uri,
                    new String[]{
                            CalendarContract.Instances
                                    .TITLE,
                            CalendarContract.Instances
                                    .BEGIN,
                            CalendarContract.Instances
                                    .RRULE},
                    null, null,
                    CalendarContract.Instances.BEGIN
                            + " ASC");
            if (cur == null) {
                return "";
            }
            SimpleDateFormat md = new SimpleDateFormat(
                    "M月d日 HH:mm", Locale.CHINA);
            StringBuilder sb = new StringBuilder();
            java.util.HashSet<String> seen =
                    new java.util.HashSet<>();
            int n = 0;
            while (cur.moveToNext() && n < 10) {
                String title = cur.getString(0);
                if (title == null
                        || title.trim().isEmpty()) {
                    continue;
                }
                long at = cur.getLong(1);
                String rrule = cur.getString(2);
                String item = md.format(
                        new java.util.Date(at)) + " "
                        + title.trim() + freqSuffix(rrule);
                if (!seen.add(item)) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append("；");
                }
                sb.append(item);
                n++;
            }
            return sb.length() == 0 ? ""
                    : "日历安排：" + sb + "。";
        } catch (Throwable t) {
            return "";
        } finally {
            if (cur != null) {
                try {
                    cur.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String freqSuffix(String rrule) {
        if (rrule == null) {
            return "";
        }
        if (rrule.contains("FREQ=WEEKLY")) {
            return "（每周）";
        }
        if (rrule.contains("FREQ=DAILY")) {
            return "（每天）";
        }
        if (rrule.contains("FREQ=MONTHLY")) {
            return "（每月）";
        }
        if (rrule.contains("FREQ=YEARLY")) {
            return "（每年）";
        }
        return "";
    }

    // ————— 组装 —————

    /** prep 用：四路事实拼成一段补充事实（注明来
     * 源是本机统计）；全空返回空串。 */
    public static String extraFacts(Context ctx,
            String yday) {
        try {
            StringBuilder sb = new StringBuilder();
            // v1151: 使用情况一路同归 secUsage 门
            // （日历/音乐已在各自读口内部门控）。
            String usage = secUsageBlocked(ctx)
                    ? ""
                    : UsageFacts.factsTextFor(yday);
            if (!usage.isEmpty()) {
                sb.append(usage);
            }
            String cal = calendarFacts(ctx);
            if (!cal.isEmpty()) {
                sb.append(cal);
            }
            String music = musicFactsText(ctx);
            if (!music.isEmpty()) {
                sb.append(music);
            }
            String info = infoFactsText(ctx);
            if (!info.isEmpty()) {
                sb.append(info);
            }
            if (sb.length() == 0) {
                return "";
            }
            return "\n补充事实（本机统计）：" + sb;
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1231: 早报线补充事实（往前看）——未来日
     * 历 + 信息卡沉淀（行程/取件等未了结），不带
     * 昨日使用情况/音乐回顾。 */
    public static String extraFactsForward(
            Context ctx) {
        try {
            StringBuilder sb = new StringBuilder();
            String cal = calendarFactsForward(ctx);
            if (!cal.isEmpty()) {
                sb.append(cal);
            }
            String info = infoFactsText(ctx);
            if (!info.isEmpty()) {
                sb.append(info);
            }
            if (sb.length() == 0) {
                return "";
            }
            return "\n补充事实（本机统计，往前看）："
                    + sb;
        } catch (Throwable t) {
            return "";
        }
    }
}
