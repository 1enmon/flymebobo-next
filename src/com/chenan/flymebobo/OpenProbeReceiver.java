package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * v1324: 打开 App 探测的 App 侧接收器（导出，只接 SystemUI
 * 进程 OpenProbeHook 发来的显式广播）。接住只记日志＋调
 * RootAppDb.probeOnOpen（它自己起后台线程），主线程不做
 * 任何 IO。PanelActionReceiver 的「三档到此为止，别往里
 * 加别的」不动，另起一个接收器。
 */
public class OpenProbeReceiver extends BroadcastReceiver {

    public static final String ACTION_OPEN_PROBE =
            "com.chenan.flymebobo.OPEN_PROBE";

    /** v1333: 系统框架钩抓到的调取（FrameworkStartHook
     * 发来，显式广播，pkg + 洗过的 uri）。 */
    public static final String ACTION_CAPTURED_URI =
            "com.chenan.flymebobo.FRAMEWORK_CAPTURE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (ACTION_CAPTURED_URI.equals(intent.getAction())) {
            final String pkg = intent.getStringExtra("pkg");
            final String uri = intent.getStringExtra("uri");
            if (pkg == null || pkg.isEmpty()
                    || uri == null || uri.isEmpty()) {
                return;
            }
            // v1333: 接收侧日志——投递成功的证据（只看发
            // 送侧不算数，v1277 的教训）。URI 已在钩子
            // 里洗过（凭证类参数已去），这里只记洗过的。
            FileLog.i("FrameworkCapture recv pkg=" + pkg
                    + " uri=" + uri);
            final Context appCtx =
                    context.getApplicationContext();
            RootAppDb.learnCapturedUri(appCtx, pkg, uri);
            return;
        }
        if (!ACTION_OPEN_PROBE.equals(intent.getAction())) {
            return;
        }
        final String pkg = intent.getStringExtra("pkg");
        if (pkg == null || pkg.isEmpty()) return;
        // v1324: 接收侧日志——投递成功的证据（只看发送侧
        // 不算数，v1277 的教训）。
        FileLog.i("OpenProbe recv pkg=" + pkg);
        final Context appCtx =
                context.getApplicationContext();
        RootAppDb.probeOnOpen(appCtx, pkg);
    }
}
