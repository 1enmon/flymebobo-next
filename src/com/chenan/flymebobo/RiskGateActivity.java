package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** v916: 冷启动门风险告知整页（wei 2026-12-02 定：
 * 按 App 内的设计语言做，和应用里保持一致，不用
 * 弹窗大白框）。与 v913 两页同款：PAGE_BG 底、沉
 * 浸状态栏、入场动画同参数；标题区「风险告知」+
 * 小字说明；正文按节分段（白卡、节标题加粗带青
 * 绿点、正文常规字色行距），正文文本与开 AI 的老
 * Dialog 共用 MainActivity.buildAiRiskBodyText
 * （含 Aicy 变体与 v909 追加段，一字不改）；老
 * Dialog 本身不动，只启动门这一处换整页。
 * 按钮最终定版：只留两个——「同意」（青绿实心主
 * 按钮：落盘本版新键 aiRiskLaunchAgreed916 →
 * 回 MainActivity 走权限申请 → 启动动画 → 主
 * 页）与「不同意」（次按钮：直接退出 App、不落
 * 盘，下次打开仍弹）。无 10 秒倒计时（v612 口径
 * 整体作废，进页即可点）。返回键 / 左上返回箭头
 * = 不同意路径（finish 且结果 CANCELED）。
 * 结果口径：同意 = RESULT_OK；其余退出路径一律
 * CANCELED（onCreate 预置）。 */
public class RiskGateActivity extends Activity {

    private static final int PAGE_BG = Color.rgb(251, 252, 253);
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int L_INK = Color.rgb(20, 28, 36);
    private static final int L_BODY = Color.rgb(51, 65, 85);
    private static final int L_SUB = Color.rgb(100, 116, 139);
    // 与 MainActivity.PREFS 同一文件（主设置 prefs）。
    private static final String PREFS = "flymebobo_features";
    static final String KEY_AGREED = "aiRiskLaunchAgreed916";

    private boolean enterPlayed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v919: 同 MainActivity——App 进程崩溃哨兵
        // 最先装（本页是冷启动第一站，可能早于主页
        // onCreate 执行）。进程级只装一次。
        AppCrashGuard.install();
        // 预置取消：任何非「同意」的退出（不同意钮 /
        // 返回键 / 返回箭头）回主页面都是 CANCELED。
        setResult(RESULT_CANCELED);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAGE_BG);
        setContentView(root);

        ScrollView scroll = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        scroll.setPadding(0, statusBarHeight(), 0, 0);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14),
                dp(20), dp(20));
        scroll.addView(box);

        // 标题区（v913 两页同款：浅色返回箭头 + 标题
        // + 小字说明）。返回箭头 = 不同意路径。
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(28);
        back.setTextColor(L_SUB);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        box.addView(back);

        TextView title = new TextView(this);
        title.setText("风险告知");
        title.setTextSize(22);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams titleLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        title.setLayoutParams(titleLp);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText("风险告知与免责声明 · 仅首次打开展示");
        sub.setTextSize(12.5f);
        sub.setTextColor(L_SUB);
        LinearLayout.LayoutParams subLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        sub.setLayoutParams(subLp);
        box.addView(sub);

        // 正文按节分段：以「X、」开头的段落起一节
        // （首行 = 节标题、余下 = 正文）；不带节头
        // 的段落并入上一节正文（五、的定位段与
        // v909 追加段都走这条）。
        List<View> animItems = new ArrayList<>();
        animItems.add(back);
        animItems.add(title);
        animItems.add(sub);
        // v916: 开头段（wei 2026-12-02 准稿，原文照
        // 录）——只出现在启动门整页（老 Dialog 场景
        // 对不上、不带这段），排在第一节之前。
        animItems.add(addIntroCard(box));
        String full = MainActivity.buildAiRiskBodyText(this);
        String[] paras = full.split("\n\n");
        String curHeader = null;
        StringBuilder curBody = new StringBuilder();
        for (String p : paras) {
            if (isSectionStart(p)) {
                if (curHeader != null) {
                    animItems.add(addSection(box, curHeader,
                            curBody.toString()));
                }
                int nl = p.indexOf('\n');
                curHeader = nl >= 0 ? p.substring(0, nl) : p;
                curBody = new StringBuilder(
                        nl >= 0 ? p.substring(nl + 1) : "");
            } else {
                if (curBody.length() > 0) {
                    curBody.append("\n\n");
                }
                curBody.append(p);
            }
        }
        if (curHeader != null) {
            animItems.add(addSection(box, curHeader,
                    curBody.toString()));
        }

        // 底部固定操作区：白底 + 顶发丝线，与设置页
        // 组件同规格（48dp 高、12dp 圆角）。
        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(228, 232, 237));
        root.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(16), dp(12), dp(16),
                dp(12) + navigationBarHeight());
        root.addView(bar);

        TextView disagree = new TextView(this);
        disagree.setText("不同意");
        disagree.setTextSize(15);
        disagree.setTextColor(L_BODY);
        disagree.setGravity(Gravity.CENTER);
        GradientDrawable dBg = new GradientDrawable();
        dBg.setColor(Color.rgb(251, 252, 253));
        dBg.setCornerRadius(dp(12));
        disagree.setBackground(dBg);
        LinearLayout.LayoutParams dLp =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        disagree.setLayoutParams(dLp);
        disagree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 不同意：不落盘直接退出（结果已预置
                // CANCELED，主页面收到后退出 App）。
                finish();
            }
        });
        bar.addView(disagree);

        TextView agree = new TextView(this);
        agree.setText("同意");
        agree.setTextSize(15);
        agree.setTextColor(Color.WHITE);
        agree.getPaint().setFakeBoldText(true);
        agree.setGravity(Gravity.CENTER);
        GradientDrawable aBg = new GradientDrawable();
        aBg.setColor(TEAL);
        aBg.setCornerRadius(dp(12));
        agree.setBackground(aBg);
        LinearLayout.LayoutParams aLp =
                new LinearLayout.LayoutParams(0, dp(48), 2f);
        aLp.leftMargin = dp(12);
        agree.setLayoutParams(aLp);
        agree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences prefs =
                        getSharedPreferences(PREFS,
                                MODE_PRIVATE);
                prefs.edit().putBoolean(KEY_AGREED, true)
                        .commit();
                setResult(RESULT_OK);
                finish();
            }
        });
        bar.addView(agree);
        animItems.add(bar);

        playEnterAnimation(scroll, animItems);
    }

    /** v916: 开头段卡（无节标题、白卡同规格）。 */
    private View addIntroCard(LinearLayout box) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams cardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        card.setLayoutParams(cardLp);
        TextView body = new TextView(this);
        body.setText("本页在你第一次打开这一版时弹出。点『同意』表示你已阅读并接受以下内容；点『不同意』将退出应用。同意后，应用会接着向你申请三项权限：发送通知（用于识别结果和更新提醒）、读取日历（用于记忆本学习你的安排）、精确位置（只学地名，不记录轨迹）。你可以逐项允许或拒绝，拒绝某一项只影响对应功能，不影响其他功能使用。");
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        card.addView(body);
        box.addView(card);
        return card;
    }

    private boolean isSectionStart(String p) {
        return p.length() >= 2 && p.charAt(1) == '、'
                && "一二三四五六".indexOf(p.charAt(0)) >= 0;
    }

    private View addSection(LinearLayout box, String header,
            String bodyText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams cardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        card.setLayoutParams(cardLp);

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(TEAL);
        dot.setBackground(dotBg);
        headRow.addView(dot, new LinearLayout.LayoutParams(
                dp(7), dp(7)));
        TextView head = new TextView(this);
        head.setText(header);
        head.setTextSize(14.5f);
        head.setTextColor(L_INK);
        head.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams headLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        headLp.leftMargin = dp(8);
        head.setLayoutParams(headLp);
        headRow.addView(head);
        card.addView(headRow);

        if (bodyText != null && bodyText.trim().length() > 0) {
            TextView body = new TextView(this);
            body.setText(bodyText);
            body.setTextSize(13.5f);
            body.setTextColor(L_BODY);
            body.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams bodyLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            bodyLp.topMargin = dp(6);
            body.setLayoutParams(bodyLp);
            card.addView(body);
        }
        box.addView(card);
        return card;
    }

    private void applyEdgeToEdge() {
        try {
            Window w = getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        } catch (Throwable ignored) {
        }
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0
                ? getResources().getDimensionPixelSize(id)
                : dp(24);
    }

    private int navigationBarHeight() {
        int id = getResources().getIdentifier(
                "navigation_bar_height", "dimen", "android");
        return id > 0
                ? getResources().getDimensionPixelSize(id)
                : 0;
    }

    /** v913 同款入场动画（同参数）：整页上滑约
     * 12dp + 淡入 280ms；页内元素自上而下逐个延迟
     * 30ms 起、每张 +45ms，上浮 8dp 淡入 260ms；
     * enterPlayed 守卫只播一次。 */
    private void playEnterAnimation(ScrollView root,
            List<View> items) {
        if (enterPlayed || root == null) {
            return;
        }
        enterPlayed = true;
        root.setAlpha(0f);
        root.setTranslationY(dp(12));
        root.animate().alpha(1f).translationY(0f)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        for (int i = 0; i < items.size(); i++) {
            View v = items.get(i);
            v.setAlpha(0f);
            v.setTranslationY(dp(8));
            v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(30L + i * 45L)
                    .setDuration(260)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
