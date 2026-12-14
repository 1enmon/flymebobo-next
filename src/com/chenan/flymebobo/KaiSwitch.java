package com.chenan.flymebobo;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

/**
 * v1097: 全 App 唯一的自绘开关组件（wei 2026-12-06
 * 令「设置里的开关改成风格统一的」——平板 ZUI 上
 * 蓝/靛的开关跟魅族对不上味，全部收编成自家款）。
 *
 * 规格（即原 MainActivity.buildSwitch 的自家款）：
 * 圆角胶囊轨，开＝青绿 #0D9F8A、关＝浅灰
 * rgb(203,213,225)，白钮贴边 3dp；钮径＝轨高−6dp
 * （28 高→22、27 高→21、26 高→20，与各页原几何
 * 逐一吻合，调用方只需照旧给轨的 LayoutParams）。
 * 按压时整颗轻缩 0.92（与 App 内按钮按压语言一
 * 致），触摸监听恒 return false——行点击型与开关
 * 本体点击型两种接法都不受影响。
 *
 * 本组件只管画：状态由调用方 setOn 驱动，点击、
 * 落盘、联动置灰全部留在调用方原逻辑里，一字不
 * 动。各页原先五份手写开关（MainActivity.
 * buildSwitch / QuietSwitchRow、QuietRules-
 * Activity.SwitchRow、TempSilenceActivity.
 * SwitchRow、MemoryActivity 页头开关、TagSwitch-
 * Activity 行尾开关、LanSyncActivity 总开关）自
 * 本版起全走这一颗。
 */
public class KaiSwitch extends FrameLayout {

    public static final int COLOR_ON = Color.rgb(13, 159, 138);
    public static final int COLOR_OFF = Color.rgb(241, 244, 246); // v1206 A案关底 pchip

    private final View knob;
    private boolean on;
    // v1205: 可换配色（总览卡青绿底上反相：开=
    // 白轨深青绿钮、关=半透明白轨白钮）；默认
    // 仍白底口径，其余调用方一字不变。
    private int trackOn = COLOR_ON;
    private int trackOff = COLOR_OFF;
    private int knobOn = Color.WHITE;
    private int knobOff = Color.WHITE;

    public void setPalette(int trackOn, int trackOff,
            int knobOn, int knobOff) {
        this.trackOn = trackOn;
        this.trackOff = trackOff;
        this.knobOn = knobOn;
        this.knobOff = knobOff;
        paint();
    }

    public KaiSwitch(Context context) {
        super(context);
        knob = new View(context);
        GradientDrawable kb = new GradientDrawable();
        kb.setColor(Color.WHITE);
        kb.setCornerRadius(dp(999));
        knob.setBackground(kb);
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(
                dp(24), dp(24));
        klp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        klp.leftMargin = dp(3);
        knob.setLayoutParams(klp);
        addView(knob);
        setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    animate().scaleX(0.92f).scaleY(0.92f)
                            .setDuration(80).start();
                } else if (a == MotionEvent.ACTION_UP
                        || a == MotionEvent.ACTION_CANCEL) {
                    animate().scaleX(1f).scaleY(1f)
                            .setDuration(120).start();
                }
                return false;
            }
        });
        paint();
    }

    public boolean isOn() {
        return on;
    }

    public void setOn(boolean v) {
        on = v;
        paint();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t,
            int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // 钮径随轨高定（轨高−6dp）；首帧布局完成后
        // 再校一遍，构造时按默认 22 先画不闪。
        int h = b - t;
        if (h > dp(8)) {
            int d = h - dp(6);
            FrameLayout.LayoutParams p =
                    (FrameLayout.LayoutParams)
                            knob.getLayoutParams();
            if (p.width != d || p.height != d) {
                p.width = d;
                p.height = d;
                knob.setLayoutParams(p);
            }
        }
    }

    private void paint() {
        GradientDrawable track = new GradientDrawable();
        track.setColor(on ? trackOn : trackOff);
        track.setCornerRadius(dp(999));
        setBackground(track);
        GradientDrawable kb = new GradientDrawable();
        kb.setColor(on ? knobOn : knobOff);
        kb.setCornerRadius(dp(999));
        knob.setBackground(kb);
        FrameLayout.LayoutParams p =
                (FrameLayout.LayoutParams) knob.getLayoutParams();
        p.gravity = Gravity.CENTER_VERTICAL
                | (on ? Gravity.END : Gravity.START);
        p.leftMargin = on ? 0 : dp(3);
        p.rightMargin = on ? dp(3) : 0;
        knob.setLayoutParams(p);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics()
                .density + 0.5f);
    }
}
