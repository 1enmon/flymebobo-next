package com.chenan.flymebobo;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * v1166: 地点判定评估的跨进程通道（宿主 =
 * App 主进程，与通知监听服务 Notification-
 * Service 同进程——该进程被系统绑定常驻，
 * 且定位/WiFi/电话权限经 v1146 自动批齐，
 * 四组环境取数在此进程读得到）。
 *
 * 病据（wei 2026-12-08 三份日志交叉比
 * 对）：播报交付侧在 SystemUI 进程里评估，
 * 其 placesPrefs 是每进程静态缓存——App 进
 * 程 13:24 登记的 wifi=8 / cells=1 对它不
 * 可见，指纹账常年是空的，v1164 守卫遂恒
 * 弃权（13:41–13:55 四组全 U、verdict=
 * unknown，连上 WiFi 也走不了扬声器）；而
 * v1160 期同位置回执是 wifi:N cell:N，证
 * 明读空不是唯一病因。故判定评估统一收进
 * 本进程（账的属主进程、永远新鲜）：SystemUI
 * 侧经 ContentResolver.call("verdict",
 * <prefix>) 同步取新鲜结论——每次现算，回
 * 状态三态 + ev 回执原文 + 计算时刻（消费
 * 方据此打 vsrc=ns age=<ms>）。
 *
 * 安全口径与 BrainStoreProvider 同档：
 * exported 无权限，但 call 只认 "verdict"
 * （v1180 增 "verdictfetch"，只触发取证、
 * 不落任何状态）两个方法、prefix 只认
 * home/work，只回三态与证据摘要，不接受
 * 任何写入；其余 CRUD 一律不支持。
 */
public final class VerdictProvider
        extends ContentProvider {

    public static final String AUTHORITY =
            "com.chenan.flymebobo.verdict";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method,
            String arg, Bundle extras) {
        // v1180: "verdictfetch"——到家提醒检查节
        // 拍（SystemUI 侧）在求判定前先戳本方法
        // 触发一轮实时取证（合并窗口内不重复
        // 取）。v1185 改形：本方法只异步踢起取
        // 证便立即返回（Binder 线程不陪等满预
        // 算取证），取证落地后由其回执评估自行
        // 落判/构成到家边沿；随后的 "verdict"
        // 现算吃现存快照/carry/锁存。只收
        // trigger 字符串、不接受任何写入面，
        // 与 "verdict" 同安全档。
        if ("verdictfetch".equals(method)) {
            Bundle out = new Bundle();
            String prefix = arg == null
                    ? "" : arg.trim();
            if (!"home".equals(prefix)
                    && !"work".equals(prefix)) {
                out.putBoolean("ok", false);
                return out;
            }
            try {
                String trig = extras == null
                        ? "beat" : extras.getString(
                                "trigger", "beat");
                long ms = VoiceAnnouncer
                        .fetchForProvider(
                                getContext(), trig);
                out.putBoolean("ok", true);
                out.putLong("ms", ms);
            } catch (Throwable t) {
                out.putBoolean("ok", false);
            }
            return out;
        }
        if (!"verdict".equals(method)) {
            return null;
        }
        Bundle out = new Bundle();
        String prefix = arg == null
                ? "" : arg.trim();
        if (!"home".equals(prefix)
                && !"work".equals(prefix)) {
            out.putBoolean("ok", false);
            return out;
        }
        try {
            StringBuilder det =
                    new StringBuilder();
            int v = VoiceAnnouncer
                    .verdictForProvider(
                            getContext(), prefix,
                            det);
            out.putBoolean("ok", true);
            out.putInt("state", v);
            out.putString("detail",
                    det.toString());
            out.putLong("at",
                    System.currentTimeMillis());
        } catch (Throwable t) {
            out.putBoolean("ok", false);
        }
        return out;
    }

    @Override
    public Cursor query(Uri uri,
            String[] projection, String selection,
            String[] selectionArgs,
            String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri,
            ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection,
            String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri,
            ContentValues values, String selection,
            String[] selectionArgs) {
        return 0;
    }
}
