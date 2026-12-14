package com.chenan.flymebobo;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;

/** v1230: 跨进程小账（公开目录分册文件）。
 * 早报播报全文、到家边沿与冷却、问候缓存
 * 此前分别活在 NS prep 回包、SystemUI 内存、
 * flymebobo_places 整表账与 App 私有 prefs 里：
 * prep 超时 fallback 先发丢新闻、进程重启丢全文
 * 与问候缓存、places 多写者整表回写冲掉边沿/
 * 冷却账（wei 日志实证每次装包/重启重播欢迎
 * 回家、2 小时冷却从未拦住）。
 * 本账一本一文件（/sdcard/flymebobo/<name>，
 * 与 SceneStateFile 同路，NS/SystemUI/App 三侧
 * 都读写得动），键值 Base64 落盘防换行串账，
 * 写走 tmp+rename。任何异常读回空、写静默，
 * 调用方各自 fail-open。 */
public final class PublicLedgerFile {

    private PublicLedgerFile() {
    }

    public static synchronized Map<String, String> read(
            String name) {
        Map<String, String> out =
                new HashMap<String, String>();
        try {
            File f = new File(
                    SettingsStore.DIR_PUBLIC, name);
            if (!f.exists()) {
                return out;
            }
            String raw = new String(
                    java.nio.file.Files.readAllBytes(
                            f.toPath()), "UTF-8");
            for (String line : raw.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                try {
                    out.put(line.substring(0, eq),
                            new String(android.util.Base64
                                    .decode(line.substring(
                                            eq + 1),
                                            android.util.Base64
                                                    .NO_WRAP),
                                    "UTF-8"));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static String get(String name, String key,
            String def) {
        String v = read(name).get(key);
        return v == null ? def : v;
    }

    public static long getLong(String name, String key,
            long def) {
        try {
            return Long.parseLong(
                    get(name, key, "").trim());
        } catch (Throwable t) {
            return def;
        }
    }

    /** 合并写：updates 里值为 null 的键删除。 */
    public static synchronized boolean write(
            String name, Map<String, String> updates) {
        try {
            Map<String, String> cur = read(name);
            for (Map.Entry<String, String> e
                    : updates.entrySet()) {
                if (e.getValue() == null) {
                    cur.remove(e.getKey());
                } else {
                    cur.put(e.getKey(), e.getValue());
                }
            }
            File dir = new File(
                    SettingsStore.DIR_PUBLIC);
            dir.mkdirs();
            File tmp = new File(dir, name + ".tmp");
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e
                    : cur.entrySet()) {
                sb.append(e.getKey()).append('=')
                        .append(android.util.Base64
                                .encodeToString(e
                                        .getValue()
                                        .getBytes("UTF-8"),
                                        android.util.Base64
                                                .NO_WRAP))
                        .append('\n');
            }
            FileOutputStream fos =
                    new FileOutputStream(tmp);
            try {
                fos.write(sb.toString()
                        .getBytes("UTF-8"));
            } finally {
                fos.close();
            }
            File dst = new File(dir, name);
            if (!tmp.renameTo(dst)) {
                // rename 跨不过就直写兜底
                FileOutputStream fos2 =
                        new FileOutputStream(dst);
                try {
                    fos2.write(sb.toString()
                            .getBytes("UTF-8"));
                } finally {
                    fos2.close();
                }
                tmp.delete();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Map<String, String> kv(
            Object... pairs) {
        Map<String, String> m =
                new HashMap<String, String>();
        for (int i = 0; i + 1 < pairs.length;
                i += 2) {
            m.put(String.valueOf(pairs[i]),
                    pairs[i + 1] == null ? null
                            : String.valueOf(
                                    pairs[i + 1]));
        }
        return m;
    }

    public static String today() {
        return GreetCacheFile.dayOf(
                System.currentTimeMillis());
    }
}
