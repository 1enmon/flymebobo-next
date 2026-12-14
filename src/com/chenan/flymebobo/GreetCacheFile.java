package com.chenan.flymebobo;

import android.content.Context;

/** v1189: 到家问候预生成缓存账（flymebobo_
 * greet）文件直读器。
 *
 * 来由（wei 定）：到家提醒问候语改由心语每
 * 次现编，但到家提醒必须即时——落判后现等
 * AI 生成再开口不许。故接近到家阶段（找家
 * 会话/证明态）由 NotificationService 后台
 * 预生成一句缓存起来，落判当场由 SystemUI
 * 侧 deliverHomeRemind 直读本账念缓存句。
 *
 * 分册（wei 2026-12-08 存储分册令）：缓存
 * 不进 flymebobo_places——那本账多写者整表
 * 回写、冲键前科累累（Man* 键 v1167-1169
 * 三轮被冲，v1170 才分册治住）。本账独立
 * prefs 文件 flymebobo_greet，写者只有一
 * 个：NS 的 handleHomeGreetPrep（生成成功
 * 写、consumed 补编时先清）。SystemUI 侧
 * 只读不写（消费信号走广播托 NS 清/补，
 * 不在本账落任何键）。
 *
 * 读法与 ManRegFile/TestFlagsFile 同款：
 * 绕开 SharedPreferences 内存视图（跨进程
 * 恒旧），直接解析盘上 XML，以 (路径,
 * lastModified, length) 做缓存键；文件不
 * 存在/解析失败回 null，调用方回落固定句
 * 兜底，不劣于无缓存。
 *
 * 键：greetText（问候句）/ greetAt（生成
 * 时刻 ms）/ greetDay（生成日 yyyy-MM-dd，
 * 跨天作废）/ greetForm（switch|plain，
 * 按生成时耳机在场与否定的形，出声时与
 * 实际出口形对不上即作废走兜底）。 */
public final class GreetCacheFile {

    /** 本账 prefs 名 / 文件名。 */
    public static final String PREFS_NAME =
            "flymebobo_greet";
    private static final String FILE_NAME =
            "flymebobo_greet.xml";

    public static final String KEY_TEXT =
            "greetText";
    public static final String KEY_AT =
            "greetAt";
    public static final String KEY_DAY =
            "greetDay";
    public static final String KEY_FORM =
            "greetForm";

    /** 一份缓存快照（文件口径）。 */
    public static final class Cache {
        public String text = "";
        public long at;
        public String day = "";
        public String form = "";
    }

    private static final class Snap {
        String path;
        long mtime = -1L;
        long len = -1L;
        java.util.Map<String, Object> vals;
    }

    private static final Snap SNAP = new Snap();

    private GreetCacheFile() {
    }

    /** 本地日期串（yyyy-MM-dd）：写读两侧
     * 同一把尺（NS 写 greetDay、提醒侧判跨
     * 天作废都经这里）。 */
    public static String dayOf(long ms) {
        return new java.text.SimpleDateFormat(
                "yyyy-MM-dd",
                java.util.Locale.US)
                .format(new java.util.Date(ms));
    }

    /** 本账 SharedPreferences 入口（写者
     * NS 用；与 ManRegFile.prefs 同款包
     * Context 分辨）。拿不到回 null。 */
    public static android.content.SharedPreferences
            prefs(Context ac) {
        if (ac == null) {
            return null;
        }
        try {
            Context pc = ac;
            try {
                Context pkg = ac
                        .createPackageContext(
                                "com.chenan.flymebobo",
                                Context
                                        .CONTEXT_IGNORE_SECURITY);
                if (pkg != null) {
                    pc = pkg;
                }
            } catch (Throwable ignored) {
            }
            return pc.getSharedPreferences(
                    PREFS_NAME,
                    Context.MODE_PRIVATE);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 读缓存：盘面直读；文件不存在/解析
     * 失败回 null（调用方走固定句兜底）。 */
    public static Cache read(Context ac) {
        java.util.Map<String, Object> vals =
                snapshot(ac, false);
        if (vals == null) {
            return null;
        }
        Cache c = new Cache();
        Object t = vals.get(KEY_TEXT);
        if (t instanceof String) {
            c.text = (String) t;
        }
        Object at = vals.get(KEY_AT);
        if (at instanceof Number) {
            c.at = ((Number) at).longValue();
        }
        Object d = vals.get(KEY_DAY);
        if (d instanceof String) {
            c.day = (String) d;
        }
        Object f = vals.get(KEY_FORM);
        if (f instanceof String) {
            c.form = (String) f;
        }
        return c;
    }

    private static synchronized
            java.util.Map<String, Object>
            snapshot(Context ac, boolean force) {
        java.io.File f = resolveFile(ac);
        if (f == null || !f.exists()) {
            SNAP.path = null;
            SNAP.vals = null;
            SNAP.mtime = -1L;
            SNAP.len = -1L;
            return null;
        }
        long mt = f.lastModified();
        long len = f.length();
        if (!force && SNAP.vals != null
                && f.getAbsolutePath()
                        .equals(SNAP.path)
                && mt == SNAP.mtime
                && len == SNAP.len) {
            return SNAP.vals;
        }
        java.util.Map<String, Object> parsed =
                parse(f);
        if (parsed == null) {
            return null;
        }
        SNAP.path = f.getAbsolutePath();
        SNAP.mtime = mt;
        SNAP.len = len;
        SNAP.vals = parsed;
        return parsed;
    }

    /** 账本文件落点（与 ManRegFile 同款）：
     * 先包 Context 的数据目录、再回落 ac
     * 自身数据目录。 */
    private static java.io.File resolveFile(
            Context ac) {
        if (ac == null) {
            return null;
        }
        java.io.File pkgFile = null;
        try {
            Context pkg = ac.createPackageContext(
                    "com.chenan.flymebobo",
                    Context.CONTEXT_IGNORE_SECURITY);
            if (pkg != null
                    && pkg.getDataDir() != null) {
                pkgFile = new java.io.File(
                        pkg.getDataDir(),
                        "shared_prefs/"
                                + FILE_NAME);
            }
        } catch (Throwable ignored) {
        }
        if (pkgFile != null && pkgFile.exists()) {
            return pkgFile;
        }
        java.io.File actFile = null;
        try {
            if (ac.getDataDir() != null) {
                actFile = new java.io.File(
                        ac.getDataDir(),
                        "shared_prefs/"
                                + FILE_NAME);
            }
        } catch (Throwable ignored) {
        }
        if (actFile != null && actFile.exists()) {
            return actFile;
        }
        return pkgFile != null ? pkgFile
                : actFile;
    }

    private static boolean wanted(String key) {
        return KEY_TEXT.equals(key)
                || KEY_DAY.equals(key)
                || KEY_FORM.equals(key)
                || KEY_AT.equals(key);
    }

    /** 解析 SharedPreferences XML，只收本
     * 账四键：<string> 取文本，<long>/<int>
     * 取 value 属性。任一异常回 null。 */
    private static java.util.Map<String, Object>
            parse(java.io.File f) {
        java.io.InputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            org.xmlpull.v1.XmlPullParser p =
                    android.util.Xml
                            .newPullParser();
            p.setInput(in, "UTF-8");
            java.util.Map<String, Object> out =
                    new java.util.HashMap<>();
            int ev = p.getEventType();
            String curKey = null;
            while (ev != org.xmlpull.v1
                    .XmlPullParser.END_DOCUMENT) {
                if (ev == org.xmlpull.v1
                        .XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    String name = p.getAttributeValue(
                            null, "name");
                    if ("string".equals(tag)) {
                        curKey = wanted(name)
                                ? name : null;
                    } else if ("long".equals(tag)
                            || "int".equals(tag)) {
                        if (wanted(name)) {
                            String v =
                                    p.getAttributeValue(
                                            null,
                                            "value");
                            if (v != null) {
                                try {
                                    out.put(name,
                                            Long.parseLong(
                                                    v.trim()));
                                } catch (Throwable
                                        ignored) {
                                }
                            }
                        }
                        curKey = null;
                    } else {
                        curKey = null;
                    }
                } else if (ev == org.xmlpull.v1
                        .XmlPullParser.TEXT) {
                    if (curKey != null) {
                        String t = p.getText();
                        out.put(curKey,
                                t == null ? "" : t);
                    }
                } else if (ev == org.xmlpull.v1
                        .XmlPullParser.END_TAG) {
                    curKey = null;
                }
                ev = p.next();
            }
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
