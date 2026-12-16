package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** v1277: 面板动作专用导出接收器——只接面板
 * （SystemUI 进程）发来的两个应用内自定义动
 * 作，接住就地转调 MorningReceiver
 * .handlePanelAction，不再经过广播。
 * 根因：MorningReceiver 在 Manifest 里
 * exported=false，面板跨进程发给它的显式广播
 * 被系统静默丢掉（v1276 日志证实：点两次
 * 「放」，recoAction 零行；RECO_TEST 能通只
 * 因它是从同一应用的 MainActivity 发的）。
 * 不直接把 MorningReceiver 改 exported=true
 * （它还挂着 BOOT_COMPLETED / 电源动作，别把
 * 系统动作也暴露出去）；不改成隐式广播。
 * v1277 filter 列 RECO_ACTION / PANEL_ASK_ACTION
 * 两档；v1278 加 TODO_ACTION 一档（wei 06:11
 * 定「下版把待办按钮也接进去」），三档到此为
 * 止，别往里加别的。 */
public class PanelActionReceiver
        extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) {
            return;
        }
        try {
            // v1277: 收到即记一行——修完若日志里
            // 还没有「RecoCard answer」，这一行能
            // 证明广播到没到新接收器。
            FileLog.i("PanelAction recv action="
                    + intent.getAction()
                    + " id=" + intent.getStringExtra("id")
                    + " todoId="
                    + intent.getStringExtra("todoId")
                    + " act="
                    + intent.getStringExtra("act"));
            boolean ok = MorningReceiver
                    .handlePanelAction(ctx, intent);
            if (!ok) {
                FileLog.i("PanelAction unhandled action="
                        + intent.getAction());
            }
        } catch (Throwable t) {
            FileLog.i("PanelAction fail " + t);
        }
    }
}
