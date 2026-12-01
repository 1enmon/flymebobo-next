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

    /** NS 音乐管线认出当前曲目时调（refreshLyric
     * FromActive 解出歌名/歌手处）。同一首连续轮询
     * 靠内存守卫挡掉，不重复落盘；按日去重，文件滚
     * 动保留最近 300 行。 */
    public static void notePlayed(Context ctx,
            String song, String artist) {
        try {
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

    /** 最近 15 条沉淀，拼成一段。 */
    public static String infoFactsText(Context ctx) {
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
        Cursor cur = null;
        try {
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
                    - 86400000L;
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
            String usage = UsageFacts.factsTextFor(
                    yday);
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
}
