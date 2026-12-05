package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * flymebobo v1034 — 标签类型开关页（wei 点定：
 * 打标加「类型开关」——每个标签类型一个开关）。
 * 按 App 自家设计语言做整页（音色页同款骨架：
 * 浅蓝灰底 #EDF2F8、白卡大圆角、青绿 #0D9F8A 点
 * 缀、去标题栏沉浸、页头返回箭头）。19 个标签按
 * 新体系顺序逐行列出（色点 + 名 + 行尾开关），默
 * 认全开；普通是兜底——不给开关，行尾置灰注明
 * 「兜底常开」。
 *
 * 拨动即落盘（与音色同路）：flymebobo_features
 * 的 aiTagsDisabled 串（逗号拼被关 key 集，空 =
 * 全开）commit → SettingsStore 备份 →
 * FEATURE_TOGGLE 广播（key=aiTagsDisabled、show
 * extra 带整串），NS 与 SystemUI 两端即时换值、
 * 不重启：被关类型从 AI 可选集剔除、解析归普
 * 通、本地词表不再命中也不再沉淀（消费在 NS /
 * LearnedTags，活值 FeatureFlags.aiTagsDisabled）。
 */
public class TagSwitchActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = Color.rgb(15, 23, 42);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int HAIR = Color.rgb(226, 232, 240);
    private static final int PAGE_BG = Color.rgb(237, 242, 248);
    private static final int TRACK_OFF =
            Color.rgb(203, 213, 225);

    private ScrollView root;
    private boolean enterPlayed;
    private Set<String> disabled;
    private final List<FrameLayout> switchViews =
            new ArrayList<>();
    private final List<View> knobViews =
            new ArrayList<>();
    private final List<String> switchKeys =
            new ArrayList<>();

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("标签类型开关");
        disabled = TagSwitches.readDisabled(this);
        root = new ScrollView(this);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                statusBarHeight() + dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);

        buildHeader(box);
        buildCard(box);
        playEnterAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 在别处（理论上只有本页）改过再回来时对齐。
        Set<String> now = TagSwitches.readDisabled(this);
        if (!now.equals(disabled)) {
            disabled = now;
            paintSwitches();
        }
    }

    // ————— 页头 —————

    private void buildHeader(LinearLayout box) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(28);
        back.setTextColor(INK);
        back.setPadding(0, 0, dp(8), dp(3));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        row.addView(back);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("标签类型开关");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(title);
        TextView sub = new TextView(this);
        sub.setText("关掉的类型，AI 和本地词表都不再打；"
                + "本该打的归普通");
        sub.setTextSize(12.5f);
        sub.setTextColor(SUB);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        sub.setLayoutParams(slp);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(row);
    }

    // ————— 标签名单 —————

    private void buildCard(LinearLayout box) {
        LinearLayout card = whiteCard();
        for (int i = 0; i < TagSwitches.KEYS.length; i++) {
            if (i > 0) {
                card.addView(hairline());
            }
            card.addView(buildRow(i));
        }
        box.addView(card);
    }

    private View buildRow(int index) {
        final String key = TagSwitches.KEYS[index];
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        // 色点：标签字色做实心圆（与面板 chip 同色系）。
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF000000
                | TagSwitches.INKS[index]);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dlp =
                new LinearLayout.LayoutParams(dp(10), dp(10));
        dlp.rightMargin = dp(10);
        dot.setLayoutParams(dlp);
        row.addView(dot);
        TextView nm = new TextView(this);
        nm.setText(TagSwitches.LABELS[index]);
        nm.setTextSize(15);
        nm.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(nm);
        if ("normal".equals(key)) {
            // 普通是兜底：不给开关，行尾置灰注明。
            nm.setTextColor(SUB);
            TextView keep = new TextView(this);
            keep.setText("兜底常开");
            keep.setTextSize(12.5f);
            keep.setTextColor(SUB);
            row.addView(keep);
            return row;
        }
        nm.setTextColor(INK);
        FrameLayout sw = buildToggle(key);
        row.addView(sw);
        return row;
    }

    /** 行尾开关——与设置页 buildSwitch 同款几何
     * （48x28 药丸、开青绿/关灰轨、22 白钮贴边 3dp）。 */
    private FrameLayout buildToggle(final String key) {
        final FrameLayout sw = new FrameLayout(this);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(dp(48), dp(28));
        sw.setLayoutParams(slp);
        View knob = new View(this);
        GradientDrawable knobBg = new GradientDrawable();
        knobBg.setShape(GradientDrawable.OVAL);
        knobBg.setColor(Color.WHITE);
        knob.setBackground(knobBg);
        sw.addView(knob);
        switchViews.add(sw);
        knobViews.add(knob);
        switchKeys.add(key);
        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (disabled.contains(key)) {
                    disabled.remove(key);
                } else {
                    disabled.add(key);
                }
                persist();
                paintSwitches();
            }
        });
        paintToggle(sw, knob, !disabled.contains(key));
        return sw;
    }

    private void paintToggle(FrameLayout sw, View knob,
            boolean on) {
        GradientDrawable track = new GradientDrawable();
        track.setShape(GradientDrawable.RECTANGLE);
        track.setCornerRadius(dp(999));
        track.setColor(on ? TEAL : TRACK_OFF);
        sw.setBackground(track);
        FrameLayout.LayoutParams klp =
                new FrameLayout.LayoutParams(dp(22), dp(22));
        klp.gravity = Gravity.CENTER_VERTICAL
                | (on ? Gravity.END : Gravity.START);
        klp.leftMargin = on ? 0 : dp(3);
        klp.rightMargin = on ? dp(3) : 0;
        knob.setLayoutParams(klp);
    }

    private void paintSwitches() {
        for (int i = 0; i < switchViews.size(); i++) {
            paintToggle(switchViews.get(i),
                    knobViews.get(i),
                    !disabled.contains(switchKeys.get(i)));
        }
    }

    /** 拨动落盘（音色同路）：prefs commit →
     * SettingsStore 备份 → FEATURE_TOGGLE 广播带
     * show 整串，NS/SystemUI 即时换值。 */
    private void persist() {
        String joined = TagSwitches.join(disabled);
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putString(TagSwitches.PREF_KEY, joined)
                .commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", TagSwitches.PREF_KEY);
        i.putExtra("enabled", true);
        i.putExtra("show", joined);
        sendBroadcast(i);
        FileLog.i("TagSwitch disabled -> "
                + (joined.isEmpty() ? "(none)" : joined));
    }

    // ————— 通用小件（音色页同款） —————

    private LinearLayout whiteCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), HAIR);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private View hairline() {
        View h = new View(this);
        h.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1);
        lp.leftMargin = dp(14);
        lp.rightMargin = dp(14);
        h.setLayoutParams(lp);
        return h;
    }

    private void playEnterAnimation() {
        if (enterPlayed || root == null) {
            return;
        }
        enterPlayed = true;
        root.setAlpha(0f);
        root.setTranslationY(dp(12));
        root.animate().alpha(1f).translationY(0f)
                .setDuration(280)
                .setInterpolator(
                        new DecelerateInterpolator())
                .start();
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
                "navigation_bar_height", "dimen",
                "android");
        return id > 0
                ? getResources().getDimensionPixelSize(id)
                : 0;
    }
}
