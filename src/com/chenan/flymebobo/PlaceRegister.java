package com.chenan.flymebobo;

import android.app.Activity;

/** v1251: 家/公司直接登记共用 helper——精确定位
 * 校验 → 后台线程 setHomeHere/setWorkHere +
 * registerPlaceEnv → 回主线程回调。三处共用：
 * MainActivity 地址行、MemoryActivity 设家/设工
 * 作、XinyuEnhActivity 锚点「设定」。失败文案同
 * 一份，沿用 onSetPlace1221 的四句（无授权 / 只
 * 有大概授权 / 定位关 / 取不到点）；成功句与环
 * 境指纹后缀同款。label 沿旧文案口径：家 / 工作。 */
public final class PlaceRegister {

    public static final int REQ_LOCATION = 6351;

    /** 回调都在主线程跑。 */
    public interface Callback {
        /** 后台登记已起跑（行上可显「设定中」）。 */
        void onSetting();

        /** 登记结束：code 见 MorningReceiver.SET_HOME_*；
         * hint 是给行上/Toast 的一句话（含成功句）。 */
        void onDone(int code,
                MorningReceiver.HomeHere out, int[] reg,
                String hint);

        /** 缺定位权限：已弹授权，hint 是当场那句；
         * 授权后调用方自己决定重跑（MainActivity 自
         * 动重跑；记忆本/记忆页沿用「授权后再点一
         * 次」）。 */
        void onNeedPermission(String hint);
    }

    private PlaceRegister() {
    }

    private static boolean fineGranted(Activity act) {
        return act.checkSelfPermission(
                android.Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager
                        .PERMISSION_GRANTED;
    }

    /** v1251: 精确授权是否已拿到（MainActivity
     * 6351 回调里判断授权后自动重跑用）。 */
    public static boolean hasFinePermission(Activity act) {
        try {
            return fineGranted(act);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void requestPerm(Activity act) {
        act.requestPermissions(new String[]{
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION},
                REQ_LOCATION);
    }

    private static String labelOf(String prefix) {
        return "home".equals(prefix) ? "家" : "工作";
    }

    private static String permHint(Activity act, String label) {
        boolean coarse = act.checkSelfPermission(
                android.Manifest.permission.ACCESS_COARSE_LOCATION)
                == android.content.pm.PackageManager
                        .PERMISSION_GRANTED;
        return coarse
                ? "现在只给了大概位置，记住" + label
                        + "需要精确定位——已弹出授权，请选择「精确位置」，授权后再点一次"
                : "没有定位权限——已弹出授权，授权后再点一次";
    }

    private static String regSuffix(int[] reg) {
        if (reg == null) {
            return "；环境指纹登记没成功，再点一次按钮补上";
        }
        StringBuilder sb = new StringBuilder(
                "；环境指纹也一并登记了：基站 ");
        sb.append(reg[0]).append(" 个、WiFi ").append(reg[1])
                .append(" 个、蓝牙 ").append(reg[2]).append(" 个");
        if (reg[0] == 0) {
            sb.append("；基站没采到（可能没信号或缺定位权限）");
        }
        if (reg[1] == 0) {
            sb.append("；WiFi 没采到（可能没开 WiFi 或附近没信号）");
        }
        if (reg[2] == 0) {
            sb.append("；蓝牙没采到（附近没有已连接或可见的设备）");
        }
        if (reg.length > 3 && reg[3] == 0) {
            sb.append("；这次没连着 WiFi，铁证用的连接 BSSID 没采上（扫描到的照常算数）");
        }
        return sb.toString();
    }

    private static String hintFor(int code, String label,
            MorningReceiver.HomeHere out, int[] reg) {
        if (code == MorningReceiver.SET_HOME_OK) {
            String nm = out.placeName.isEmpty()
                    ? label + "（手动）" : out.placeName;
            return "已记住" + label + "：" + nm
                    + (out.wifiRecorded
                            ? "；WiFi " + (out.wifiName.isEmpty()
                                    ? "已记下" : out.wifiName)
                                    + " 也记上了"
                            : "；这次没连 WiFi，只记了坐标")
                    + regSuffix(reg);
        } else if (code
                == MorningReceiver.SET_HOME_LOCATION_OFF) {
            return "手机的定位开关没开——先打开系统定位，再点一次";
        } else if (code == MorningReceiver.SET_HOME_NEED_PRECISE
                || code == MorningReceiver.SET_HOME_NO_PERMISSION) {
            return "定位授权不够——已弹出授权，请选择「精确位置」，授权后再点一次";
        }
        return "暂时取不到当前位置（信号不好），等一会儿再点一次";
    }

    /** 入参 Activity（即 Context）+ prefix（"home" /
     * "work"）+ 回调。缺精确定位时先弹授权、回调
     * onNeedPermission；有权限时回调 onSetting 后起
     * 后台线程，结束回主线程回调 onDone。 */
    public static void register(final Activity act,
            final String prefix, final Callback cb) {
        final String label = labelOf(prefix);
        final boolean home = "home".equals(prefix);
        if (!fineGranted(act)) {
            requestPerm(act);
            if (cb != null) {
                cb.onNeedPermission(permHint(act, label));
            }
            return;
        }
        if (cb != null) {
            cb.onSetting();
        }
        new Thread(new Runnable() {
            @Override public void run() {
                final MorningReceiver.HomeHere out =
                        new MorningReceiver.HomeHere();
                final int code = home
                        ? MorningReceiver.setHomeHere(act, out)
                        : MorningReceiver.setWorkHere(act, out);
                final int[] reg = code == MorningReceiver.SET_HOME_OK
                        ? VoiceAnnouncer.registerPlaceEnv(act, prefix)
                        : null;
                if (code == MorningReceiver.SET_HOME_OK) {
                    FileLog.i("Place set+reg v1251 place=" + prefix
                            + " reg=" + (reg == null ? "null"
                                    : reg[0] + "/" + reg[1] + "/" + reg[2]));
                }
                final String hint = hintFor(code, label, out, reg);
                final boolean needPerm = code
                        == MorningReceiver.SET_HOME_NEED_PRECISE
                        || code == MorningReceiver.SET_HOME_NO_PERMISSION;
                act.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (needPerm) {
                            requestPerm(act);
                        }
                        if (cb != null) {
                            cb.onDone(code, out, reg, hint);
                        }
                    }
                });
            }
        }, "set-place-1251").start();
    }
}
