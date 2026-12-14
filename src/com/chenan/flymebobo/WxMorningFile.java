package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/** v1264: 早上天气预报播报时间的手动值（wei
 * 2026-12-15 05:04 定）——只管早上那句预报的播
 * 报时间（本地版与 AI 版共用一个时间，wei
 * 05:05 定「时间通用的」），不改起床账本与起
 * 床时间的学习值。存储分册：独占 flymebobo_
 * wxmorning 一册，不塞共享 prefs（照 Bedtime-
 * File / QuietHoursFile 的做法）。 */
public final class WxMorningFile {

    public static final String PREFS_NAME =
            "flymebobo_wxmorning";
    private static final String KEY_MANUAL_MIN =
            "manualMin";
    private static final String KEY_MANUAL_SET =
            "manualSet";

    /** 手动值没设过时的回落（与起床暂设同值）。 */
    public static final int TEMP_MIN = 7 * 60 + 30;

    private WxMorningFile() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME,
                Context.MODE_PRIVATE);
    }

    /** 手动值（分钟），没设过回暂设 07:30。 */
    public static int manualMin(Context ctx) {
        try {
            return prefs(ctx).getInt(KEY_MANUAL_MIN,
                    TEMP_MIN);
        } catch (Throwable t) {
            return TEMP_MIN;
        }
    }

    /** 用户是否亲手设过早上播报时间（设过才按
     * 手动值走）。 */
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

    /** 清空调回自动（跟学到的起床时间走，没学
     * 到之前 07:30）。 */
    public static void clearManual(Context ctx) {
        try {
            prefs(ctx).edit()
                    .putBoolean(KEY_MANUAL_SET, false)
                    .commit();
        } catch (Throwable ignored) {
        }
    }
}
