package com.chenan.flymebobo;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * flymebobo v1006 — Aicy 无脸唤醒的跨进程共用闸门。
 *
 * 背景：语音侧（VoiceAnnouncer，SystemUI 进程）
 * 自 v1004 起会无脸拉活 Aicy 换证；借道侧
 * （NotificationService，App 进程）自 v1006 起
 * 在文字/识图借道判不通时也要拉活再借。两边进
 * 程不同、静态字段不通气，靠一枚落盘时间戳对
 * 表（v1026 起多候选目录各存一份，见 stampDirs
 * 注）：任一侧真敲过门就落戳，
 * 另一侧在节律窗口内不再重复敲（wei 定：没接
 * 通只尝试一次、不连敲）。戳文件只是节律对表，
 * 写坏/读不到一律当没敲过处理（FAIL-OPEN），绝
 * 不因为对表失败挡住唤醒或借道本身。
 *
 * 唤醒两路与 VoiceAnnouncer.wakeAicyFaceless
 * 同源（13.0.87 manifest 导出声明）：查导出
 * Settings Provider（访问即建进程）+ 拉导出
 * VoiceService，都不露脸。
 */
public final class AicyWakeGate {

    /** 与语音侧 WAKE_MIN_INTERVAL_MS 同值：任一
     *  侧敲过门后 10 分钟内另一侧不再敲。 */
    public static final long MIN_INTERVAL_MS =
            10 * 60 * 1000L;

    private static final String STAMP_NAME =
            "aicy_wake_stamp.txt";

    private static volatile long memStampMs = 0L;
    private static volatile long memStampReadAtMs = 0L;

    private AicyWakeGate() {
    }

    /** v1026: 落戳候选目录（与 PowerStats /
     *  StoreSuggest 同列同序）。v1024 的体检回落
     *  读恒为 0 的根因：旧实现只写 DIR_PUBLIC 一
     *  处且失败静默——/sdcard/flymebobo 是别的
     *  uid 建的目录，App 进程在里面新建文件恒
     *  EACCES（v1020 实锤），SystemUI 侧更是被
     *  SELinux 全挡（v1022 实锤），戳文件从来没
     *  建成过；而 12:15 那次唤醒（日志实锤）正是
     *  从 App 进程 wakeOnce 落的戳，静默失败。
     *  改法：逐处都写一份（哪处写得进算哪处），
     *  读时逐处扫取最大；App 进程自家专属目录
     *  （EXT_DIR）恒可写，NS 唤醒的戳从此必落。 */
    private static String[] stampDirs() {
        return new String[]{
                SettingsStore.DIR_PUBLIC,
                SettingsStore.EXT_DIR,
                "/data/local/tmp",
        };
    }

    private static long readStampFile(File f) {
        try {
            if (f == null || !f.isFile()) {
                return 0L;
            }
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[32];
                int n = in.read(buf);
                if (n > 0) {
                    return Long.parseLong(
                            new String(buf, 0, n,
                                    "UTF-8").trim());
                }
            } finally {
                in.close();
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    /** 最近一次任一侧无脸唤醒的时刻（内存戳与各
     *  候选目录落盘戳取大者）；从没敲过返回 0。
     *  读盘结果缓存 1 秒，免得轮询期反复读文件。
     *  v1026: 读到比内存更新的盘戳时打一行来源锚
     *  点（同一值只打一次——值变了才再打），真机
     *  对账靠它定位戳到底落在哪处。 */
    public static long lastSharedWakeMs() {
        long now = System.currentTimeMillis();
        if (now - memStampReadAtMs < 1000L
                && memStampMs > 0L) {
            return memStampMs;
        }
        long bestMs = memStampMs;
        String bestPath = null;
        for (String d : stampDirs()) {
            File f = new File(d, STAMP_NAME);
            long v = readStampFile(f);
            if (v > bestMs) {
                bestMs = v;
                bestPath = f.getAbsolutePath();
            }
        }
        if (bestPath != null) {
            memStampMs = bestMs;
            try {
                FileLog.i("AicyWakeGate stamp read <- "
                        + bestPath + " ms=" + bestMs);
            } catch (Throwable ignored) {
            }
        }
        memStampReadAtMs = now;
        return memStampMs;
    }

    /** 落戳：某侧刚真敲过门时调用（语音侧在
     *  wakeAicyFaceless 末尾补这一笔，让借道侧看
     *  得见）。v1026: 逐处候选目录各写一份，首个
     *  写成处打一行路径锚点；全灭也打一行（与旧
     *  版的静默失败分开——再出「暂无记录」时日志
     *  能直接定性）。 */
    public static void stampShared() {
        // v1019: 功耗统计——两腿真敲门都只过这一处
        // 落戳点，在此记唤醒一次。
        PowerStats.noteWake();
        long now = System.currentTimeMillis();
        memStampMs = now;
        memStampReadAtMs = now;
        byte[] bytes;
        try {
            bytes = String.valueOf(now).getBytes("UTF-8");
        } catch (Throwable t) {
            return;
        }
        String savedPath = null;
        for (String d : stampDirs()) {
            try {
                File dir = new File(d);
                if (!dir.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                File f = new File(dir, STAMP_NAME);
                FileOutputStream out =
                        new FileOutputStream(f);
                try {
                    out.write(bytes);
                    out.getFD().sync();
                } finally {
                    out.close();
                }
                if (savedPath == null) {
                    savedPath = f.getAbsolutePath();
                }
            } catch (Throwable ignored) {
                // 这一处写不进换下一处。
            }
        }
        try {
            if (savedPath != null) {
                FileLog.i("AicyWakeGate stamp saved -> "
                        + savedPath + " ms=" + now);
            } else {
                FileLog.i("AicyWakeGate stamp FAILED"
                        + " (all dirs) ms=" + now);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 无脸唤醒一次（总闸：节律内不敲）。
     *
     * @return 0 = 节律挡住、没敲（多半刚有人敲
     *         过，调用方照常等就绪即可）；
     *         1 = 敲了且至少一路通（进程多半在起）；
     *         2 = 敲了但两路全灭（Aicy 多半不在装，
     *         调用方别白等、直接回退）。
     */
    public static int wakeOnce(Context ctx, String why) {
        long now = System.currentTimeMillis();
        long last = lastSharedWakeMs();
        if (last > 0L && now - last < MIN_INTERVAL_MS) {
            FileLog.i("AicyWakeGate skip (rate) why="
                    + why + " last="
                    + ((now - last) / 1000) + "s ago");
            return 0;
        }
        // 先落戳再敲门：与语音侧「尝试即记账」同
        // 口径，并发/跨进程也不会双敲。
        stampShared();
        boolean providerOk = false;
        boolean serviceOk = false;
        try {
            Cursor c = ctx.getContentResolver().query(
                    Uri.parse("content://com.meizu"
                            + ".voiceassistant.provider"
                            + ".SETTINGS"),
                    null, null, null, null);
            if (c != null) {
                c.close();
            }
            providerOk = true;
            FileLog.i("AicyWakeGate wake via provider"
                    + " -> ok why=" + why);
        } catch (Throwable t) {
            FileLog.i("AicyWakeGate wake via provider"
                    + " -> " + t.getClass()
                            .getSimpleName()
                    + " why=" + why);
        }
        try {
            Intent svc = new Intent();
            svc.setComponent(new ComponentName(
                    "com.meizu.voiceassistant",
                    "com.meizu.voiceassistant.support"
                            + ".VoiceService"));
            Object started = ctx.startService(svc);
            serviceOk = started != null;
            FileLog.i("AicyWakeGate wake via service"
                    + " -> " + (serviceOk ? "ok"
                            : "null")
                    + " why=" + why);
        } catch (Throwable t) {
            FileLog.i("AicyWakeGate wake via service"
                    + " -> " + t.getClass()
                            .getSimpleName()
                    + " why=" + why);
        }
        return (providerOk || serviceOk) ? 1 : 2;
    }
}
