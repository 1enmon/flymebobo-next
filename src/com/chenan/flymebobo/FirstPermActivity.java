package com.chenan.flymebobo;

import android.app.Activity;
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

/** v1285: 首次打开权限页（wei 2026-12-16 08:04
 * 定：这些权限/读取都在打开 App 时一次申请完整，
 * 包括 root；风险告知写清楚；数据只用于完善服
 * 务，不作他用、不对外）。
 *
 * 与 RiskGateActivity 同款整页（PAGE_BG 底、沉浸
 * 状态栏、入场动画同参数）。五项逐项写清读什么、
 * 为什么读、风险是什么（风险告知不藏小字）：
 * 通知读取 / 位置 / 应用使用统计 / 媒体会话 /
 * root 读取。底部风险告知：以上数据只用于完善服
 * 务——学记忆点、让场景心语更懂你、推荐更对口；
 * 不作他用，不对外出售或共享；学出的记忆点在记
 * 忆本里看得见，错了能删；每项都能在设置里随时
 * 关掉，关掉就停读，学到的可以一并清除；数据本
 * 地加密储存，只存这台手机；身高体重这类可以记，
 * 密码等隐私信息不记忆，私聊不记录。
 *
 * 按钮：同意并继续 / 暂不同意——不同意也能用基
 * 础功能，只是学不到记忆点、推荐没那么懂他（所
 * 以两种结果都回 RESULT_OK，主页面继续走风险告
 * 知 → 统一权限申请链；返回键 = 暂不同意路径）。
 * 本页只弹一次（prefs flymebobo_firstperm 的
 * shown=true 标记；老用户升级上来也会弹一次，
 * 弹完不再打扰）。本页是「一次说清、一次申请
 * 完」的告知与同意页：运行时权限（通知/位置/
 * 日历/步数）仍由 MainActivity 的统一权限申请
 * 接着弹系统框；应用使用统计、媒体会话、通知
 * 读取这类特殊权限不走申请 API，同意只记同意
 * 标记，实际开通仍走各自原有的设置入口（不新
 * 造跳转、不在冷启动链里连弹系统设置页）；root
 * 读取的同意记 RootLearn 的 rootLearn 标记，
 * 只有同意了才读（su 本身是系统级已有授权，这
 * 里是使用同意，不是系统弹框）。
 *
 * 应用使用统计的采集机制不动（wei 定：UsageFacts
 * 走 SystemUI 特权侧，绕开手动「使用情况访问」
 * 授权）：本页只是告知与同意，不推翻该机制。 */
public class FirstPermActivity extends Activity {

    private static final int PAGE_BG = Color.rgb(251, 252, 253);
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int L_INK = Color.rgb(20, 28, 36);
    private static final int L_BODY = Color.rgb(51, 65, 85);
    private static final int L_SUB = Color.rgb(100, 116, 139);

    static final String PREFS = "flymebobo_firstperm";
    static final String KEY_SHOWN = "shown1285";
    static final String KEY_USAGE_STATS = "usageStats";
    static final String KEY_MEDIA = "mediaSession";
    static final String KEY_NOTIF = "notifRead";
    static final String KEY_LOCATION = "location";

    private boolean enterPlayed;

    /** 是否已弹过（弹过不再弹）。 */
    public static boolean isShown(android.content.Context ctx) {
        if (ctx == null) return true;
        try {
            return ctx.getSharedPreferences(PREFS,
                    MODE_PRIVATE).getBoolean(KEY_SHOWN,
                            false);
        } catch (Throwable t) {
            return true;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppCrashGuard.install();
        setResult(RESULT_OK);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAGE_BG);
        setContentView(root);

        ScrollView scroll = new ScrollView(this);
        scroll.setPadding(0, statusBarHeight(), 0, 0);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(20));
        scroll.addView(box);

        TextView title = new TextView(this);
        title.setText("为了更懂你，需要这些权限");
        title.setTextSize(22);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText("读到的只用来学你的习惯、完善心语推荐。"
                + "逐项看清再点同意。");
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

        addItem(box, "通知读取",
                "读订单、付款、票、行程这类事务通知，"
                        + "记常点、常买、行程。",
                "风险：通知里可能有验证码、私聊——私聊"
                        + "不记录，验证码不进记忆本。");
        addItem(box, "位置",
                "记常去的地方，推食、住、行和到家问候。",
                "风险：能看出你常去哪——只记地名，不记、"
                        + "不外送坐标。");
        addItem(box, "应用使用统计",
                "看哪个 App 用得多、用了多久，记常用。",
                "风险：能看出你的使用习惯——只记常用哪"
                        + "些，不记内容。");
        addItem(box, "媒体会话",
                "看现在放哪首歌，记常听。",
                "风险：能看出听歌习惯——只记歌名歌手，"
                        + "学听歌风格。");
        addItem(box, "root 读取",
                "读输入法词库、浏览器历史、各 App 数据"
                        + "库，记常搜、常打、常买、常看。",
                "风险：这是读得最深的一项，词库和历史里"
                        + "可能有私密内容——只学习惯词，不记原"
                        + "始按键；私聊不记录，密码、验证码、证"
                        + "件号、银行卡号等隐私信息不记忆。");

        // 风险告知卡。
        LinearLayout risk = new LinearLayout(this);
        risk.setOrientation(LinearLayout.VERTICAL);
        risk.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor(Color.WHITE);
        rBg.setCornerRadius(dp(16));
        risk.setBackground(rBg);
        LinearLayout.LayoutParams rLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(4);
        risk.setLayoutParams(rLp);
        TextView riskHead = new TextView(this);
        riskHead.setText("风险告知");
        riskHead.setTextSize(14.5f);
        riskHead.setTextColor(L_INK);
        riskHead.getPaint().setFakeBoldText(true);
        risk.addView(riskHead);
        TextView riskBody = new TextView(this);
        riskBody.setText("以上数据只用于完善服务——学记忆点、"
                + "让场景心语更懂你、推荐更对口；不作他用，"
                + "不对外出售或共享。学出的记忆点你在记忆本"
                + "里都看得见，错了能删；每项都能在设置里随"
                + "时关掉，关掉就停读，学到的可以一并清除。"
                + "数据本地加密储存，只存这台手机；身高体重"
                + "这类可以记，密码等隐私信息不记忆，私聊"
                + "不记录。");
        riskBody.setTextSize(13.5f);
        riskBody.setTextColor(L_BODY);
        riskBody.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams rbLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.topMargin = dp(6);
        riskBody.setLayoutParams(rbLp);
        risk.addView(riskBody);
        box.addView(risk);

        // 底部固定操作区。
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

        TextView later = new TextView(this);
        later.setText("暂不同意");
        later.setTextSize(15);
        later.setTextColor(L_BODY);
        later.setGravity(Gravity.CENTER);
        GradientDrawable lBg = new GradientDrawable();
        lBg.setColor(Color.rgb(251, 252, 253));
        lBg.setCornerRadius(dp(12));
        later.setBackground(lBg);
        LinearLayout.LayoutParams lLp =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        later.setLayoutParams(lLp);
        later.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 暂不同意：基础功能照常用，只是不学
                // 记忆点；标记已弹过，下次不再打扰。
                recordChoice(false);
                finish();
            }
        });
        bar.addView(later);

        TextView agree = new TextView(this);
        agree.setText("同意并继续");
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
                recordChoice(true);
                finish();
            }
        });
        bar.addView(agree);

        playEnterAnimation(scroll);
    }

    private void recordChoice(boolean agree) {
        try {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS,
                            MODE_PRIVATE);
            SharedPreferences.Editor e = prefs.edit();
            e.putBoolean(KEY_SHOWN, true);
            e.putBoolean(KEY_NOTIF, agree);
            e.putBoolean(KEY_LOCATION, agree);
            e.putBoolean(KEY_USAGE_STATS, agree);
            e.putBoolean(KEY_MEDIA, agree);
            e.apply();
            RootLearn.setRootLearn(this, agree);
            boolean su = RootLearn.isRootAvailable();
            FileLog.i("FirstPerm choice agree=" + agree
                    + " rootAvailable=" + su
                    + " rootLearn=" + agree);
        } catch (Throwable t) {
            FileLog.i("FirstPerm record fail " + t);
        }
    }

    private void addItem(LinearLayout box, String name,
            String what, String risk) {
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
        TextView head = new TextView(this);
        head.setText(name);
        head.setTextSize(14.5f);
        head.setTextColor(L_INK);
        head.getPaint().setFakeBoldText(true);
        headRow.addView(head, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView badge = new TextView(this);
        badge.setText("申请");
        badge.setTextSize(12);
        badge.setTextColor(TEAL);
        GradientDrawable bBg = new GradientDrawable();
        bBg.setColor(Color.rgb(230, 245, 241));
        bBg.setCornerRadius(dp(999));
        badge.setBackground(bBg);
        badge.setPadding(dp(10), dp(3), dp(10), dp(3));
        headRow.addView(badge);
        card.addView(headRow);

        TextView body = new TextView(this);
        body.setText(what);
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(6);
        body.setLayoutParams(bLp);
        card.addView(body);

        TextView riskTv = new TextView(this);
        riskTv.setText(risk);
        riskTv.setTextSize(12.5f);
        riskTv.setTextColor(L_SUB);
        riskTv.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams rLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(4);
        riskTv.setLayoutParams(rLp);
        card.addView(riskTv);

        box.addView(card);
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

    private void playEnterAnimation(ScrollView root) {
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
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
