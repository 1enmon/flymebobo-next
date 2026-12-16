package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

/**
 * v647: 手动识别的外部入口（全程不进 App 界面）：
 * - 选中文字菜单（PROCESS_TEXT）「识别」
 * - 系统分享（ACTION_SEND text/plain）
 * - 桌面快捷方式「输入文字识别」（悬浮输入小窗）
 *
 * 本 Activity 是透明中转：分享文字经广播送
 * SystemUI（BubbleWindow.onScreenOcrText）识别并
 * 弹悬浮卡；输入类广播让 SystemUI 弹悬浮输入窗。
 * 自己立刻 finish，不留任何界面。
 *
 * v755: 选择栏的 PROCESS_TEXT 改走「收」的口径
 * （wei 定：系统已经识别好了）——广播
 * ACTION_PICK_TEXT 给 SystemUI 先本地解析落卡
 * 进面板 + 发通知，没认出才托 AI 兜底；分享入
 * 口仍走原手动管线。
 *
 * v777: 识屏/选字线收口（wei 定「以前的所有
 * 修改都去掉，只改解释」）——v776 的
 * activity-alias「煤气泡识屏」条目已删、本类
 * 的别名分流已撤；PROCESS_TEXT 注册已从
 * manifest 摘除（选字菜单不再有本 App 条
 * 目）；控制中心磁贴已撤（ACTION_SCREEN 中
 * 转分支自此无发送方，保留无害）。本类现存
 * 入口只剩：系统分享（ACTION_SEND）、桌面快
 * 捷方式「输入文字识别」（ACTION_INPUT）。
 */
public class RecognizeActivity extends Activity {

    public static final String ACTION_INPUT =
            "com.chenan.flymebobo.RECOGNIZE_INPUT";

    /** v728: 控制中心磁贴的中转动作——磁贴经
     * startActivityAndCollapse 拉起本 Activity
     * （面板随之收起），本类只转发识屏广播。 */
    public static final String ACTION_SCREEN =
            "com.chenan.flymebobo.RECOGNIZE_SCREEN";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            // v1271: 分享来的链接先记下来（推荐动作
            // 卡「直达」档用），再走下面的识别流程
            // ——记链接不走手动识别开关：分享来就是
            // 要记的，开关关着也照记。
            try {
                Intent shareIn = getIntent();
                CharSequence shareCs = null;
                if (shareIn != null) {
                    shareCs = shareIn.getCharSequenceExtra(
                            Intent.EXTRA_TEXT);
                }
                if (shareCs != null) {
                    String shareText = shareCs.toString()
                            .trim();
                    if (!shareText.isEmpty()) {
                        String savedLink =
                                RecoCard.saveFromShare(
                                        this, shareText);
                        if (!savedLink.isEmpty()) {
                            Toast.makeText(this,
                                    "已记下「" + savedLink
                                    + "」的链接，下回推荐到"
                                    + "这家直接打开",
                                    Toast.LENGTH_SHORT)
                                    .show();
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            SharedPreferences features =
                    getSharedPreferences(
                            "flymebobo_features", 0);
            if (!features.getBoolean(
                    "manualRecognize", true)) {
                Toast.makeText(this,
                        "手动识别入口已在设置里关闭",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            Intent in = getIntent();
            String action = in == null
                    ? null : in.getAction();
            if (ACTION_INPUT.equals(action)) {
                sendBroadcast(new Intent(
                        NotificationService
                                .ACTION_MANUAL_SHOW_INPUT));
                return;
            }
            if (ACTION_SCREEN.equals(action)) {
                Intent it = new Intent(
                        ScreenOcrRelay
                                .ACTION_TILE_RECOGNIZE);
                it.putExtra("src", "tile");
                sendBroadcast(it);
                return;
            }
            CharSequence cs = null;
            if (in != null) {
                cs = in.getCharSequenceExtra(
                        "android.intent.extra.PROCESS_TEXT");
                if (cs == null) {
                    cs = in.getCharSequenceExtra(
                            Intent.EXTRA_TEXT);
                }
            }
            String text = cs == null
                    ? "" : cs.toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "没有拿到文字",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (text.length() > 4000) {
                text = text.substring(0, 4000);
            }
            boolean fromPick = Intent.ACTION_PROCESS_TEXT
                    .equals(action);
            Intent it = new Intent(fromPick
                    ? NotificationService.ACTION_PICK_TEXT
                    : NotificationService.ACTION_MANUAL_TEXT);
            it.putExtra("text", text);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        } finally {
            finish();
        }
    }
}
