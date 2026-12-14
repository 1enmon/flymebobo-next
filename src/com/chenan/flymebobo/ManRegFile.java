package com.chenan.flymebobo;

import android.content.Context;

/** 登记账（Man* 五键）文件直读器。
 *
 * 沿革：v1169 首建——读侧 SharedPrefer-
 * ences 内存快照恒旧，绕开它直接解析盘
 * 上 XML（日志 BubbleNotify_49 实证：
 * 登记已落盘、fileLen 随写入 +91，读回
 * 执仍 regAt=0）。v1170 迁册——日志
 * BubbleNotify_51 实证（写读同一进程
 * pid=28310、同一文件）：18:21:38 登记
 * commit 后 flymebobo_places.xml 不涨
 * 反缩（18965→18855），App 内另有组件
 * 抱着不含 Man* 键的旧内存账周期性整
 * 表回写，把刚落盘的登记键冲掉了；
 * src=file 直读忠实报了盘面真相（键确
 * 实不在盘上）。结论：与同册其他写者
 * 共用一本整表回写的账，登记账永无宁
 * 日——分册，不再纠缠机理。
 *
 * v1170 口径：Man* 五键（home/work 两
 * 前缀 × ManRegAt/ManCellFp/ManWifiFp/
 * ManBtFp/ManWifiBssid）迁到独立 prefs
 * 文件 flymebobo_manreg，本类目标文件
 * 随迁。写者只有两个：registerPlaceEnv
 * （登记）与 MorningReceiver 身份重设
 * 的清除路径（经本类 prefs() 落新册）。
 * flymebobo_places 里的旧 Man* 键不再
 * 写、不再读（残留不清，靠迁移标记防
 * 复活，见下）。
 *
 * 迁移：任一读者发现新册无 ManRegAt
 * 而旧册盘面仍有 Man* 键时，一次性把
 * 旧值抄进新册（回执「ManReg migrated
 * from places」），抄完以新册为准。迁
 * 移/登记/清除任一写新册时同写标记键
 * manRegMigrated=true；标记在册后永不
 * 再迁移——防身份重设清掉新册后旧册
 * 残留被抄回复活。真机旧册的键多半已
 * 被整表回写冲掉，迁移常无米下锅：登
 * 记一次即入新册。
 *
 * 读法不变：绕开 SharedPreferences 内
 * 存视图直接解析盘上 XML，以 (路径,
 * lastModified, length) 做缓存键；文件
 * 不存在/解析失败回 null，调用方回落
 * 本类 prefs()（新册）读法，不劣于现
 * 状。只服务 Man* 键，其他键一律不动。 */
public final class ManRegFile {

    /** 新册 prefs 名 / 文件名。 */
    public static final String PREFS_NAME =
            "flymebobo_manreg";
    private static final String NEW_FILE =
            "flymebobo_manreg.xml";
    private static final String OLD_FILE =
            "flymebobo_places.xml";

    /** 迁移一次性标记键（存新册）：在册
     * 即表示新册已被 v1170+ 写者接管，
     * 永不再从旧册抄值。 */
    public static final String MIGRATED_KEY =
            "manRegMigrated";

    private static final String[] PREFIXES =
            {"home", "work"};
    private static final String[] STR_KEYS =
            {"ManCellFp", "ManWifiFp",
                    "ManBtFp", "ManWifiBssid"};

    /** 一个地点的登记账快照（文件口径）。 */
    public static final class Reg {
        public long regAt;
        public String cellFp = "";
        public String wifiFp = "";
        public String btFp = "";
        public String wifiBssid = "";
    }

    /** 一本账的盘面快照缓存。 */
    private static final class Snap {
        String path;
        long mtime = -1L;
        long len = -1L;
        java.util.Map<String, Object> vals;
    }

    private static final Snap NEW_SNAP =
            new Snap();
    private static final Snap OLD_SNAP =
            new Snap();

    private ManRegFile() {
    }

    /** 当前进程 pid（回执对账用）。 */
    public static int myPid() {
        return android.os.Process.myPid();
    }

    /** 当前进程名（回执对账用）：读
     * /proc/self/cmdline 首段；拿不到回
     * "?"。 */
    public static String procName() {
        try {
            java.io.RandomAccessFile f =
                    new java.io.RandomAccessFile(
                            "/proc/self/cmdline", "r");
            try {
                byte[] buf = new byte[128];
                int n = f.read(buf);
                if (n <= 0) {
                    return "?";
                }
                int end = 0;
                while (end < n && buf[end] != 0) {
                    end++;
                }
                return new String(buf, 0, end,
                        "UTF-8");
            } finally {
                f.close();
            }
        } catch (Throwable t) {
            return "?";
        }
    }

    /** 新册 flymebobo_manreg 的 Shared-
     * Preferences 入口（与 VoiceAnnouncer
     * .placesPrefs 同款包 Context 分辨）：
     * 写者（登记/清除/迁移）与各读者回落
     * 链共用。拿不到回 null。 */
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

    /** 读某地点（prefix = home/work）的
     * 登记账：新册盘面直读；新册无登记而
     * 旧册盘面仍有 Man* 键且未打迁移标记
     * 时，先一次性迁移再读新册。两册都读
     * 不出（文件不存在/解析失败）回 null
     * （调用方回落 prefs）。 */
    public static Reg read(Context ac,
            String prefix) {
        java.util.Map<String, Object> vals =
                snapshot(ac, NEW_FILE, NEW_SNAP,
                        false);
        Reg r = build(vals, prefix);
        if (r != null && r.regAt > 0) {
            return r;
        }
        boolean marked = vals != null
                && Boolean.TRUE.equals(
                        vals.get(MIGRATED_KEY));
        if (!marked) {
            java.util.Map<String, Object> old =
                    snapshot(ac, OLD_FILE,
                            OLD_SNAP, false);
            if (old != null
                    && hasAnyMan(old, prefix)) {
                if (migrate(ac, old)) {
                    java.util.Map<String, Object>
                            nv = snapshot(ac,
                                    NEW_FILE,
                                    NEW_SNAP, true);
                    Reg nr = build(nv, prefix);
                    if (nr != null) {
                        return nr;
                    }
                }
                // 迁移没写成（prefs 拿不到等）
                // 也别让读者空手：旧册盘面值
                // 只读奉陪一次。
                Reg or = build(old, prefix);
                if (or != null) {
                    return or;
                }
            }
        }
        return r;
    }

    /** 绕缓存强制重读新册盘面（写后自验
     * 专用：registerPlaceEnv commit 后回
     * 读校验，不吃 (mtime, len) 缓存）。 */
    public static Reg readFresh(Context ac,
            String prefix) {
        java.util.Map<String, Object> vals =
                snapshot(ac, NEW_FILE, NEW_SNAP,
                        true);
        return build(vals, prefix);
    }

    private static Reg build(
            java.util.Map<String, Object> vals,
            String prefix) {
        if (vals == null) {
            return null;
        }
        Reg r = new Reg();
        Object at = vals.get(prefix + "ManRegAt");
        if (at instanceof Number) {
            r.regAt = ((Number) at).longValue();
        }
        r.cellFp = str(vals,
                prefix + "ManCellFp");
        r.wifiFp = str(vals,
                prefix + "ManWifiFp");
        r.btFp = str(vals, prefix + "ManBtFp");
        r.wifiBssid = str(vals,
                prefix + "ManWifiBssid");
        return r;
    }

    private static String str(
            java.util.Map<String, Object> vals,
            String key) {
        Object v = vals.get(key);
        return v instanceof String
                ? (String) v : "";
    }

    /** 旧册盘面里某 prefix 是否还有 Man*
     * 键（regAt>0 或任一串非空）。 */
    private static boolean hasAnyMan(
            java.util.Map<String, Object> old,
            String prefix) {
        Object at = old.get(prefix + "ManRegAt");
        if (at instanceof Number
                && ((Number) at).longValue() > 0) {
            return true;
        }
        for (String k : STR_KEYS) {
            String s = str(old, prefix + k);
            if (!s.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** 一次性迁移：把旧册盘面的 Man* 键
     * （两 prefix、盘面有值的才抄）写进
     * 新册并同写迁移标记；逐 prefix 打回
     * 执。成功写盘回 true。 */
    private static boolean migrate(Context ac,
            java.util.Map<String, Object> old) {
        try {
            android.content.SharedPreferences mp =
                    prefs(ac);
            if (mp == null) {
                return false;
            }
            android.content.SharedPreferences
                    .Editor ed = mp.edit();
            boolean any = false;
            for (String prefix : PREFIXES) {
                if (!hasAnyMan(old, prefix)) {
                    continue;
                }
                Object at = old.get(
                        prefix + "ManRegAt");
                long regAt = at instanceof Number
                        ? ((Number) at).longValue()
                        : 0L;
                if (regAt > 0) {
                    ed.putLong(
                            prefix + "ManRegAt",
                            regAt);
                }
                for (String k : STR_KEYS) {
                    String s = str(old,
                            prefix + k);
                    if (!s.isEmpty()) {
                        ed.putString(prefix + k,
                                s);
                    }
                }
                any = true;
                FileLog.i("ManReg migrated"
                        + " from places place="
                        + prefix
                        + " regAt=" + regAt
                        + " pid=" + myPid()
                        + " proc=" + procName());
            }
            ed.putBoolean(MIGRATED_KEY, true);
            boolean ok = ed.commit();
            // 新册盘面已变：作废缓存，下次
            // 快照重解析。
            synchronized (ManRegFile.class) {
                NEW_SNAP.vals = null;
                NEW_SNAP.path = null;
                NEW_SNAP.mtime = -1L;
                NEW_SNAP.len = -1L;
            }
            return ok && any;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 某本账的盘面快照（带 (路径, mtime,
     * len) 缓存；force=true 绕缓存重解
     * 析）；文件不存在/解析失败回 null。 */
    private static synchronized
            java.util.Map<String, Object>
            snapshot(Context ac, String fileName,
                    Snap snap, boolean force) {
        java.io.File f = resolveFile(ac,
                fileName);
        if (f == null || !f.exists()) {
            snap.path = null;
            snap.vals = null;
            snap.mtime = -1L;
            snap.len = -1L;
            return null;
        }
        long mt = f.lastModified();
        long len = f.length();
        if (!force && snap.vals != null
                && f.getAbsolutePath()
                        .equals(snap.path)
                && mt == snap.mtime
                && len == snap.len) {
            return snap.vals;
        }
        java.util.Map<String, Object> parsed =
                parse(f);
        if (parsed == null) {
            return null;
        }
        snap.path = f.getAbsolutePath();
        snap.mtime = mt;
        snap.len = len;
        snap.vals = parsed;
        return parsed;
    }

    /** 账本文件落点：先 createPackage-
     * Context 的包数据目录（跨进程时 ac
     * 本身可能是宿主 Context），再回落
     * ac 的数据目录；两边都有文件时取先
     * 命中的包目录那份。 */
    private static java.io.File resolveFile(
            Context ac, String fileName) {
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
                                + fileName);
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
                                + fileName);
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
        if (key == null) {
            return false;
        }
        for (String prefix : PREFIXES) {
            if (key.equals(prefix + "ManRegAt")) {
                return true;
            }
            for (String k : STR_KEYS) {
                if (key.equals(prefix + k)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 解析 SharedPreferences XML，只收
     * Man* 目标键与迁移标记：<string> 取
     * 文本，<long>/<int> 取 value 属性，
     * <boolean name=manRegMigrated> 取
     * value 属性。任一异常回 null。 */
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
                    } else if ("boolean"
                            .equals(tag)) {
                        if (MIGRATED_KEY
                                .equals(name)) {
                            String v =
                                    p.getAttributeValue(
                                            null,
                                            "value");
                            out.put(MIGRATED_KEY,
                                    Boolean.valueOf(
                                            "true".equals(
                                                    v)));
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
