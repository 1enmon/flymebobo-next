package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/** 手动安静时段起止（v1263，wei 2026-12-15 04:46 定
 * 安静时段也改成自定义加学习、和睡点一个路子）：
 * 管家 › 心语页 › 开口时机「安静开始」「安静结束」
 * 两行的手动值。生效起止 = 手动设了按手动的，没
 * 设按学的（自动学习开关开着且账本够样本：开始跟
 * 睡眠账本学到的睡点、结束跟起床账本学到的起床时
 * 间），都没学到回落 23:00/07:00 暂设。
 *
 * 存储分册：独立 prefs 文件 flymebobo_quiet，不混
 * 进 flymebobo_places 或别的共享 prefs。写者只有
 * 开口时机页的安静开始/结束行（时间选择器＋清
 * 除），读者只有生效起止计算（MorningReceiver
 * .effectiveQuietStartMin/effectiveQuietEndMin）
 * 与行副文案；两边同在 App 进程，普通
 * SharedPreferences 读写即可。
 * 自动学习开关本身（bedtimeAutoLearn）是心语页开
 * 关行，随 aiCls_* 同族住 flymebobo_features，不
 * 在本文件。 */
public final class QuietHoursFile {

    public static final String PREFS_NAME =
            "flymebobo_quiet";
    private static final String KEY_MANUAL_START_MIN =
            "manualStartMin";
    private static final String KEY_MANUAL_START_SET =
            "manualStartSet";
    private static final String KEY_MANUAL_END_MIN =
            "manualEndMin";
    private static final String KEY_MANUAL_END_SET =
            "manualEndSet";

    /** 手动暂设开始 23:00（分钟）。 */
    public static final int TEMP_START_MIN = 23 * 60;
    /** 手动暂设结束 07:00（分钟）。 */
    public static final int TEMP_END_MIN = 7 * 60;

    private QuietHoursFile() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME,
                Context.MODE_PRIVATE);
    }

    /** 手动开始值（分钟），没设过回暂设 23:00。 */
    public static int manualStartMin(Context ctx) {
        try {
            return prefs(ctx).getInt(KEY_MANUAL_START_MIN,
                    TEMP_START_MIN);
        } catch (Throwable t) {
            return TEMP_START_MIN;
        }
    }

    /** 手动结束值（分钟），没设过回暂设 07:00。 */
    public static int manualEndMin(Context ctx) {
        try {
            return prefs(ctx).getInt(KEY_MANUAL_END_MIN,
                    TEMP_END_MIN);
        } catch (Throwable t) {
            return TEMP_END_MIN;
        }
    }

    /** 用户是否亲手设过安静开始（设过才按手动值走）。 */
    public static boolean isManualStartSet(Context ctx) {
        try {
            return prefs(ctx).getBoolean(KEY_MANUAL_START_SET,
                    false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 用户是否亲手设过安静结束（设过才按手动值走）。 */
    public static boolean isManualEndSet(Context ctx) {
        try {
            return prefs(ctx).getBoolean(KEY_MANUAL_END_SET,
                    false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setManualStart(Context ctx, int min) {
        try {
            prefs(ctx).edit()
                    .putInt(KEY_MANUAL_START_MIN, min)
                    .putBoolean(KEY_MANUAL_START_SET, true)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    public static void setManualEnd(Context ctx, int min) {
        try {
            prefs(ctx).edit()
                    .putInt(KEY_MANUAL_END_MIN, min)
                    .putBoolean(KEY_MANUAL_END_SET, true)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    /** 清空调回自动学（没学到之前回落 23:00 暂设）。 */
    public static void clearManualStart(Context ctx) {
        try {
            prefs(ctx).edit()
                    .putBoolean(KEY_MANUAL_START_SET, false)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    /** 清空调回自动学（没学到之前回落 07:00 暂设）。 */
    public static void clearManualEnd(Context ctx) {
        try {
            prefs(ctx).edit()
                    .putBoolean(KEY_MANUAL_END_SET, false)
                    .commit();
        } catch (Throwable ignored) {
        }
    }
}
