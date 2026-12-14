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
 * v1203 设置页全统一：套 SettingsUi 共用件（页头
 * 36 白返回钮 + 右侧「已关 N 类」真实状态、白卡
 * r20 无描边、发丝线、色点套浅底圆角砖、行名
 * 15 粗、「兜底常开」改浅底 badge），功能/键/
 * 默认值/行为一字不改。19 个标签按新体系顺序逐
 * 行列出（色点砖 + 名 + 行尾开关），默认全开；
 * 普通是兜底——不给开关，行尾 badge 注明「兜底
 * 常开」。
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

    // v1203: 令牌全走 SettingsUi（预览定版）。
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int PAGE_BG = SettingsUi.BG;

    private ScrollView root;
    private boolean enterPlayed;
    // v1203: 页头右侧状态（已关 N 类，真实值随拨动刷）。
    private TextView headerStatus;
    private Set<String> disabled;
    private final List<KaiSwitch> switchViews =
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
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                dp(14), dp(16),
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
        // v1203: SettingsUi 页头 + 右侧状态（已关
        // N 类真实值，拨动/回页时 paintSwitches 刷）。
        LinearLayout row = SettingsUi.header(this,
                "标签类型开关",
                "关掉的类型，AI 和本地词表都不再打；"
                        + "本该打的归普通");
        headerStatus = SettingsUi.badge(this, "");
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = dp(10);
        headerStatus.setLayoutParams(hlp);
        row.addView(headerStatus);
        box.addView(row);
        paintHeaderStatus();
    }

    private void paintHeaderStatus() {
        if (headerStatus != null) {
            headerStatus.setText(disabled.isEmpty()
                    ? "全部开启"
                    : "已关 " + disabled.size() + " 类");
        }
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
        // v1203: 色点套浅底圆角砖（38×38、r12、
        // ICON_BG，与 iconTile 同规格）；色点保留
        // 标签功能色（与面板 chip 同色系）。
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(SettingsUi.rounded(
                SettingsUi.ICON_BG, dp(12)));
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(dp(38), dp(38));
        tlp.rightMargin = dp(12);
        tile.setLayoutParams(tlp);
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF000000
                | TagSwitches.INKS[index]);
        dot.setBackground(dotBg);
        FrameLayout.LayoutParams dlp =
                new FrameLayout.LayoutParams(dp(12), dp(12));
        dlp.gravity = Gravity.CENTER;
        dot.setLayoutParams(dlp);
        tile.addView(dot);
        row.addView(tile);
        TextView nm = new TextView(this);
        nm.setText(TagSwitches.LABELS[index]);
        nm.setTextSize(15);
        nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nm.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(nm);
        if ("normal".equals(key)) {
            // 普通是兜底：不给开关，行尾浅底 badge
            // 注明（v1203）。
            nm.setTextColor(SUB);
            row.addView(SettingsUi.badge(this, "兜底常开"));
            return row;
        }
        nm.setTextColor(INK);
        FrameLayout sw = buildToggle(key);
        row.addView(sw);
        return row;
    }

    /** 行尾开关——v1097 起收编 KaiSwitch 单一组件
     * （48x28 药丸、开青绿/关灰轨、白钮贴边 3dp）。 */
    private KaiSwitch buildToggle(final String key) {
        final KaiSwitch sw = new KaiSwitch(this);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(dp(46), dp(27) /*v1206 A案46x27*/);
        sw.setLayoutParams(slp);
        switchViews.add(sw);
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
        sw.setOn(!disabled.contains(key));
        return sw;
    }

    private void paintSwitches() {
        for (int i = 0; i < switchViews.size(); i++) {
            switchViews.get(i).setOn(
                    !disabled.contains(switchKeys.get(i)));
        }
        paintHeaderStatus();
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
        // v1203: 白卡 r20 无描边（预览定版）。
        card.setBackground(SettingsUi.cardBg(this));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private View hairline() {
        View h = SettingsUi.hairline(this);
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
