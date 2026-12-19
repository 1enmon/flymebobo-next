package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

/** v1327: 插上充电器那一下的心语现编句（wei 2026-12-19
 * 03:43 定「心语现编一句」，04:09「做吧」点头，预览
 * chong-dian-ying-hua-shu-yu-lan）。
 * 归属：与低电/充满同属充电提醒组（无单独开关，随
 * 心语总开关；时机闸同口径）。触发点是 batteryTick
 * 的插上边沿（charging && !lastCharging），不走
 * BubbleWindow——动画被 overviewEdgeOff 拦住时这
 * 句照常说（两路互相独立）。
 * 交付走唯一的那条播报道：心语 AI 开着（polishOn）
 * 就托 NS 现编一句（polish 链：ACTION_POLISH_PREP
 * → NS 生成 → ACTION_SCENE → onSceneNudge 闪+念，
 * 8 秒看门狗补念本地句）；AI 关着就直接发固定句
 * 「开始充电了」。现编句不强制含电量数字（checkNums
 * 传空——wei 选的是现编一句，不是「电量百分之多少」
 * 那档）；素材里照常带真实电量供 AI 参考。
 * 防重：NS 电池广播与 MR 插拔广播两路都调 batteryTick，
 * 可能并发——claim 账（10 秒窗）先占后发，同一轮
 * 只念一遍。 */
public class ChargePlugLine {

    /** 场景 kind（与低电/充满同组，见 nudgeSpeakOn 的
     * voiceTimed_charge 分支与 XinyuEnh.topicOf）。 */
    public static final String KIND = "battery-plug";

    /** AI 不可用时的固定句（兜底）。 */
    public static final String FIXED_TEXT = "开始充电了";

    /** 同一轮 claim 窗口（毫秒）：防两路并发各发一遍。 */
    static final long CLAIM_WINDOW_MS = 10000L;

    private static final Object LOCK = new Object();

    /** batteryTick 插上边沿调：pct 是当前电量百分比。 */
    static void fire(Context ctx, int pct) {
        synchronized (LOCK) {
            try {
                if (!MorningReceiver.xinyuLocalGate(ctx)) {
                    FileLog.i("XinyuBattery plug skip"
                            + " why=xinyu-off");
                    return;
                }
                if (MorningReceiver.timingGateBlocked(ctx)) {
                    FileLog.i("XinyuBattery held kind="
                            + KIND + " pct=" + pct
                            + " why=timing-gate");
                    return;
                }
                SharedPreferences enh = XinyuEnh.prefs(ctx);
                long now = System.currentTimeMillis();
                long last = enh.getLong("batteryPlugLastMs", 0);
                if (now - last < CLAIM_WINDOW_MS) {
                    FileLog.i("XinyuBattery plug dup skip");
                    return;
                }
                enh.edit().putLong("batteryPlugLastMs", now)
                        .apply();
                String xid = "local-" + KIND + "-" + now;
                JSONObject mats = XinyuEnh.materialsOf(
                        null, null, null, null, null,
                        "电量 " + pct + "% · 充电中");
                try {
                    mats.put("scene",
                            mats.optString("relation"));
                    mats.remove("relation");
                } catch (Throwable ignored) {
                }
                if (XinyuCls.polishOn(ctx)) {
                    MorningReceiver.sendPolishPrep(ctx, KIND,
                            "电量 " + pct + "% · 充电中",
                            FIXED_TEXT, "",
                            MorningReceiver.ACTION_SCENE,
                            KIND, xid, xid, KIND,
                            mats.toString());
                } else {
                    MorningReceiver.sendSceneFlash(ctx, KIND,
                            FIXED_TEXT, "pct=" + pct);
                    XinyuEnh.recordHistory(ctx, KIND,
                            FIXED_TEXT, "free", mats);
                }
                FileLog.i("XinyuBattery plug fired pct=" + pct);
            } catch (Throwable t) {
                FileLog.i("XinyuBattery plug fail " + t);
            }
        }
    }
}
