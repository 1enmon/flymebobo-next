package com.chenan.flymebobo;

import android.content.Context;

/** v1173: 判定测试开关组（七键）盘面现读器。
 *
 * 病灶（wei 真机 v1172 日志 18:46 实证）：
 * 用户在数据页把坐标/基站/蓝牙关、4 取 2
 * 关（截图为据），判定回执却是 quorum=2of4
 * 且四组都在取数——评估侧跑的是 Feature-
 * Flags 静态字段的默认值，没看见拨值。
 * v1167 落地时曾认过一次（17:43 回执
 * quorum=1of1），后续装包/进程重启后又读
 * 回默认：与登记账同族的视图分裂病——开
 * 关写侧（MainActivity 拨动）落的盘与评估
 * 侧各进程 load 时读到的内存视图不是同一
 * 份，静态字段一旦在某进程以默认值/旧值
 * 定型就不再刷新。wei 定规矩：分开、收
 * 口、现读盘面。
 *
 * 本类口径（与 ManRegFile 同思路）：绕开
 * SharedPreferences 内存视图，直接解析盘
 * 上 shared_prefs/flymebobo_features.xml，
 * 只收七个测试键的 <boolean> 值；以 (路
 * 径, lastModified, length) 做缓存键，文
 * 件没变吃缓存、变了重解析。refresh() 把
 * 盘面有值的键刷进 FeatureFlags 对应静
 * 态字段（盘面没写的键不动、保留现值，
 * 不劣于现状）；文件不存在/解析失败整体
 * 回落静态字段、tsrc=static。
 *
 * 刷新点（同一份盘面快照、缓存廉价，两
 * 处都罩）：① VoiceAnnouncer.verdictEval
 * 入口——评估本体（经 VerdictProvider 在
 * App 主进程现算、或外进程回落现算）每
 * 次判前先刷；② VoiceAnnouncer.check-
 * HomeArriveRemind 入口——冷却键 voice-
 * HomeRemindCooldown 在该方法所在进程消
 * 费（该进程未必跑 verdictEval 本地支），
 * 进门先刷同一批。写侧（MainActivity 拨
 * 动落盘）与默认值（全默认开）一字不动。
 *
 * 回执：refresh 返回 7 位 0/1 串（顺序：
 * 总开关/坐标/WiFi/基站/蓝牙/4取2/冷却）
 * 与来源 tsrc=file|static，评估 det 与
 * Place verdict 行以 tflags=/tsrc= 打明，
 * 供真机对账拨值是否被认。 */
public final class TestFlagsFile {

    private static final String FILE_NAME =
            "flymebobo_features.xml";

    /** 七键（与 BITS 顺序无关，仅解析收
     * 录用）+ 到家问候总开关 voiceHomeHello
     * （v1237：同盘面现读、不进 7 位回执串、
     * release 短路不强制——它是用户面开关
     * 不是测试开关，release 味照样尊重用户
     * 拨值）。 */
    private static final String[] KEYS = {
            "verdictEnabled", "verdictEvGps",
            "verdictEvWifi", "verdictEvCell",
            "verdictEvBt", "verdictQuorum2of4",
            "voiceHomeRemindCooldown",
            "voiceHomeHello"};

    /** 一次刷新的结果：7 位拨值串 + 来源。 */
    public static final class Result {
        /** 顺序：总开关/坐标/WiFi/基站/蓝
         * 牙/4取2/冷却，1=开、0=关。 */
        public String bits = "1111111";
        /** file=本次读到了盘面；static=盘
         * 面读不到、沿用静态字段现值；
         * release=release 味短路恒全启用
         * （v1193）。 */
        public String src = "static";
    }

    /** 盘面快照缓存（同 ManRegFile 口径）。 */
    private static final class Snap {
        String path;
        long mtime = -1L;
        long len = -1L;
        java.util.Map<String, Boolean> vals;
    }

    private static final Snap SNAP = new Snap();

    private TestFlagsFile() {
    }

    private static boolean wanted(String key) {
        if (key == null) {
            return false;
        }
        for (String k : KEYS) {
            if (k.equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** 现读盘面刷新七键到 FeatureFlags 静
     * 态字段（盘面有值的键才覆盖），返回
     * 刷新后的 7 位串与来源。任何异常回
     * 落静态现值、tsrc=static，绝不抛。 */
    public static Result refresh(Context ac) {
        Result r = new Result();
        // v1193: release 味短路（wei 15:43 定：正
        // 式版删除判定测试开关、判定恒全启用）——
        // 不读盘面，七键一律置真、tsrc=release。
        // 引擎判读代码本体不动（verdictEval /
        // checkHomeArriveRemind 仍在各自入口调本
        // 函数现读），selfuse 味仍走下面的盘面现
        // 读原路。
        if (FeatureFlags.RELEASE_FLAVOR) {
            FeatureFlags.verdictEnabled = true;
            FeatureFlags.verdictEvGps = true;
            FeatureFlags.verdictEvWifi = true;
            FeatureFlags.verdictEvCell = true;
            FeatureFlags.verdictEvBt = true;
            FeatureFlags.verdictQuorum2of4 = true;
            FeatureFlags.voiceHomeRemindCooldown =
                    true;
            // v1237: voiceHomeHello 不在此强制——
            // 它是用户面总开关不是测试开关，
            // release 味照样尊重用户拨值（load /
            // FEATURE_TOGGLE 通道来的现值）。
            r.bits = "1111111";
            r.src = "release";
            return r;
        }
        try {
            java.util.Map<String, Boolean> vals =
                    snapshot(ac);
            if (vals != null) {
                Boolean v;
                v = vals.get("verdictEnabled");
                if (v != null) {
                    FeatureFlags.verdictEnabled =
                            v.booleanValue();
                }
                v = vals.get("verdictEvGps");
                if (v != null) {
                    FeatureFlags.verdictEvGps =
                            v.booleanValue();
                }
                v = vals.get("verdictEvWifi");
                if (v != null) {
                    FeatureFlags.verdictEvWifi =
                            v.booleanValue();
                }
                v = vals.get("verdictEvCell");
                if (v != null) {
                    FeatureFlags.verdictEvCell =
                            v.booleanValue();
                }
                v = vals.get("verdictEvBt");
                if (v != null) {
                    FeatureFlags.verdictEvBt =
                            v.booleanValue();
                }
                v = vals.get("verdictQuorum2of4");
                if (v != null) {
                    FeatureFlags
                            .verdictQuorum2of4 =
                            v.booleanValue();
                }
                v = vals.get(
                        "voiceHomeRemindCooldown");
                if (v != null) {
                    FeatureFlags
                            .voiceHomeRemindCooldown =
                            v.booleanValue();
                }
                // v1237: 到家问候总开关同盘面现读
                // （checkHomeArriveRemind 入口即
                // 刷，关了当场停管线）；不进 7 位串。
                v = vals.get("voiceHomeHello");
                if (v != null) {
                    FeatureFlags.voiceHomeHello =
                            v.booleanValue();
                }
                r.src = "file";
            }
        } catch (Throwable t) {
            r.src = "static";
        }
        r.bits = bit(FeatureFlags.verdictEnabled)
                + bit(FeatureFlags.verdictEvGps)
                + bit(FeatureFlags.verdictEvWifi)
                + bit(FeatureFlags.verdictEvCell)
                + bit(FeatureFlags.verdictEvBt)
                + bit(FeatureFlags.verdictQuorum2of4)
                + bit(FeatureFlags
                        .voiceHomeRemindCooldown);
        return r;
    }

    private static String bit(boolean b) {
        return b ? "1" : "0";
    }

    /** 盘面快照（带 (路径, mtime, len) 缓
     * 存）；文件不存在/解析失败回 null。 */
    private static synchronized
            java.util.Map<String, Boolean>
            snapshot(Context ac) {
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
        if (SNAP.vals != null
                && f.getAbsolutePath()
                        .equals(SNAP.path)
                && mt == SNAP.mtime
                && len == SNAP.len) {
            return SNAP.vals;
        }
        java.util.Map<String, Boolean> parsed =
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

    /** 账本文件落点（与 ManRegFile 同口
     * 径）：先 createPackageContext 的包数
     * 据目录，再回落 ac 的数据目录；两边
     * 都有文件时取先命中的包目录那份。 */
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
                        "shared_prefs/" + FILE_NAME);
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
                        "shared_prefs/" + FILE_NAME);
            }
        } catch (Throwable ignored) {
        }
        if (actFile != null && actFile.exists()) {
            return actFile;
        }
        return pkgFile != null ? pkgFile
                : actFile;
    }

    /** 解析 SharedPreferences XML，只收七
     * 键的 <boolean name=… value=…>。任一
     * 异常回 null。 */
    private static java.util.Map<String, Boolean>
            parse(java.io.File f) {
        java.io.InputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            org.xmlpull.v1.XmlPullParser p =
                    android.util.Xml
                            .newPullParser();
            p.setInput(in, "UTF-8");
            java.util.Map<String, Boolean> out =
                    new java.util.HashMap<>();
            int ev = p.getEventType();
            while (ev != org.xmlpull.v1
                    .XmlPullParser.END_DOCUMENT) {
                if (ev == org.xmlpull.v1
                        .XmlPullParser.START_TAG) {
                    if ("boolean".equals(
                            p.getName())) {
                        String name =
                                p.getAttributeValue(
                                        null, "name");
                        if (wanted(name)) {
                            String v =
                                    p.getAttributeValue(
                                            null,
                                            "value");
                            if (v != null) {
                                out.put(name,
                                        Boolean
                                                .valueOf(
                                                        "true"
                                                                .equals(
                                                                        v.trim())));
                            }
                        }
                    }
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
