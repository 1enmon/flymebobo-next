package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/** 双源对比开关（v1266，wei 2026-12-15 05:43–05:45 定）：
 * 自用同时拉和风和彩云、对比着用——降雨听彩云的、
 * 温度听和风的（其余字段默认跟彩云）；默认关，开了
 * 才双源对比。关着自用回落到彩云优先、高德兜底，
 * 正式版回落到和风优先、高德兜底。
 *
 * 入口两处：① 数据源底页内置链组里的「双源对比」
 * 行（自用才显示）；② 正式版底页里不显示，进
 * 入方法是点 7 下版本号（关于弹窗里的版本行）进
 * 隐藏开关（wei 05:44 定；v1151 曾定「暗门不要」
 * 取消过点版本号 7 次的隐秘解锁，本开关是 wei
 * 05:44 明确批准的例外，只管这一个开关）。
 *
 * 存储分册：独立 prefs 文件 flymebobo_wxdual，不混
 * 进 flymebobo_places 或别的共享 prefs。写者只有
 * 上述两处开关行，读者只有天气链（MorningReceiver
 * .fetchByLatLon / fetchDailyPair）；两边同在 App
 * 进程，普通 SharedPreferences 读写即可。
 *
 * 诚实局限：正式包没有彩云 Key，隐藏开关即使打开
 * 也跑不了双源对比（只有和风＋高德）；自用对比会
 * 多占和风的每日额度（和发布用户共用同一个 Key，
 * 拉两路多算一次）。 */
public final class WxDualFile {

    public static final String PREFS_NAME =
            "flymebobo_wxdual";
    private static final String KEY_DUAL_ON =
            "dualCompareOn";

    private WxDualFile() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME,
                Context.MODE_PRIVATE);
    }

    /** 双源对比是否开着（默认关）。 */
    public static boolean isDualOn(Context ctx) {
        try {
            return prefs(ctx).getBoolean(KEY_DUAL_ON,
                    false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setDualOn(Context ctx, boolean on) {
        try {
            prefs(ctx).edit()
                    .putBoolean(KEY_DUAL_ON, on)
                    .commit();
        } catch (Throwable ignored) {
        }
    }
}
