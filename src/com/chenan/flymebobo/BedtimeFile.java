package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/** 手动睡点（v1262，wei 2026-12-15 04:07 定手动加自
 * 动、04:16 定暂设 21:30）：管家 › 心语页「睡点」
 * 行的手动值。生效睡点 = 手动设了按手动的，没设
 * 按学的（睡眠账本 21 天取中位，自动学习开关开着
 * 才生效），都没学到回落 21:30 暂设（不回落
 * 22:00–23:30 旧兜底）。
 *
 * 存储分册：独立 prefs 文件 flymebobo_bedtime，不混
 * 进 flymebobo_places 或别的共享 prefs。写者只有
 * 心语页「睡点」行（MainActivity 的时间选择器 +
 * 清除），读者只有生效睡点计算（MorningReceiver
 * .effectiveBedtimeMin）与睡点行副文案；两边同在
 * App 进程，普通 SharedPreferences 读写即可。
 * 自动学习开关本身（bedtimeAutoLearn）是心语页开
 * 关行，随 aiCls_* 同族住 flymebobo_features，不
 * 在本文件。 */
public final class BedtimeFile {

    public static final String PREFS_NAME =
            "flymebobo_bedtime";
    private static final String KEY_MANUAL_MIN =
            "manualMin";
    private static final String KEY_MANUAL_SET =
            "manualSet";

    /** 手动暂设 21:30（分钟）。 */
    public static final int TEMP_MIN = 21 * 60 + 30;

    private BedtimeFile() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME,
                Context.MODE_PRIVATE);
    }

    /** 手动值（分钟），没设过回暂设 21:30。 */
    public static int manualMin(Context ctx) {
        try {
            return prefs(ctx).getInt(KEY_MANUAL_MIN,
                    TEMP_MIN);
        } catch (Throwable t) {
            return TEMP_MIN;
        }
    }

    /** 用户是否亲手设过睡点（设过才按手动值走）。 */
    public static boolean isManualSet(Context ctx) {
        try {
            return prefs(ctx).getBoolean(KEY_MANUAL_SET,
                    false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setManual(Context ctx, int min) {
        try {
            prefs(ctx).edit()
                    .putInt(KEY_MANUAL_MIN, min)
                    .putBoolean(KEY_MANUAL_SET, true)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    /** 清空调回自动学（没学到之前回落 21:30 暂设）。 */
    public static void clearManual(Context ctx) {
        try {
            prefs(ctx).edit()
                    .putBoolean(KEY_MANUAL_SET, false)
                    .commit();
        } catch (Throwable ignored) {
        }
    }
}
