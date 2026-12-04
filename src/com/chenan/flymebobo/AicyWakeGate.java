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
 * 程不同、静态字段不通气，靠 /sdcard/flymebobo
 * 下一枚落盘时间戳对表：任一侧真敲过门就落戳，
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

    private static File stampFile() {
        return new File(SettingsStore.DIR_PUBLIC,
                STAMP_NAME);
    }

    /** 最近一次任一侧无脸唤醒的时刻（内存戳与落
     *  盘戳取大者）；从没敲过返回 0。读盘结果缓存
     *  1 秒，免得轮询期反复读文件。 */
    public static long lastSharedWakeMs() {
        long now = System.currentTimeMillis();
        if (now - memStampReadAtMs < 1000L
                && memStampMs > 0L) {
            return memStampMs;
        }
        long fileMs = 0L;
        try {
            File f = stampFile();
            if (f.isFile()) {
                FileInputStream in = new FileInputStream(f);
                try {
                    byte[] buf = new byte[32];
                    int n = in.read(buf);
                    if (n > 0) {
                        fileMs = Long.parseLong(
                                new String(buf, 0, n,
                                        "UTF-8").trim());
                    }
                } finally {
                    in.close();
                }
            }
        } catch (Throwable ignored) {
            fileMs = 0L;
        }
        if (fileMs > memStampMs) {
            memStampMs = fileMs;
        }
        memStampReadAtMs = now;
        return memStampMs;
    }

    /** 落戳：某侧刚真敲过门时调用（语音侧在
     *  wakeAicyFaceless 末尾补这一笔，让借道侧看
     *  得见）。失败静默。 */
    public static void stampShared() {
        long now = System.currentTimeMillis();
        memStampMs = now;
        memStampReadAtMs = now;
        try {
            File f = stampFile();
            File dir = f.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                dir.mkdirs();
            }
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(String.valueOf(now)
                        .getBytes("UTF-8"));
            } finally {
                out.close();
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
