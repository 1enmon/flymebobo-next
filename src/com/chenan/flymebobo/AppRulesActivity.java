package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * flymebobo 2.4.2 (v504) — 应用规则页（功能储备 #5）。
 * v1203 设置页全统一（本页现无入口、功能已并入静默
 * 规则合并页，wei 定全部子页一并统一、换肤不删页）：
 * 页底 BG + SettingsUi 页头、行改白卡 r20 无描边 +
 * 真实应用图标浅底砖 + 墨字名 + SUB 包名、分段选中
 * 青绿实心白字/未选白底细边、搜索框 styledInput、
 * 说明条入白卡副文；彩卡取色整套退场。档位顺序与
 * 文案不改：每行右边三段切换 跟随全局 / 永不弹 /
 * 收纳，点一下立刻保存并广播给 SystemUI 生效
 * （AppRules.setRule），不用重启。
 */
public class AppRulesActivity extends Activity {

    private static final String[] MODE_LABELS =
            {"跟随全局", "永不弹", "收纳"};
    private static final class AppEntry {
        String pkg;
        String label;
        Drawable icon;
        boolean system;
    }

    private final Map<String, Integer> myRules = new HashMap<>();
    private final Map<String, LinearLayout> segBoxes =
            new HashMap<>();
    private final List<View> rows = new ArrayList<>();
    private final List<String> rowKeys = new ArrayList<>();

    private LinearLayout listBox;
    private TextView countText;
    private EditText searchBox;

    // v1024: 带包名定位（功耗页排行榜点行跳入）：
    // 名单加载完后滚到目标应用行并闪一下。
    private final Map<String, View> rowByPkg =
            new HashMap<>();
    private ScrollView ruleScroll;
    private String targetPkg;

    // v1025: 收纳建议角标——候选名单（后台线程里
    // 用 StoreSuggest 按日缓存评估）命中的应用行
    // 尾挂「建议收纳」小角标；角标视图按包名存，
    // 改成收纳（或改离跟随）时当场摘掉。
    private final Map<String, View> badgeByPkg =
            new HashMap<>();
    private final java.util.Set<String> suggestBadges =
            new java.util.HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v527: 状态栏沉浸（与主页/安静规则页统一）。
        applyEdgeToEdge();
        myRules.putAll(AppRules.readAll(this));
        // v1024: 跳入定位包名（"pkg" 优先，兼容搜
        // 索跳转的 "highlight" 口径）。
        try {
            targetPkg = getIntent() == null ? null
                    : getIntent().getStringExtra("pkg");
            if (targetPkg == null && getIntent() != null) {
                targetPkg = getIntent()
                        .getStringExtra("highlight");
            }
        } catch (Throwable ignored) {
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // v1203: 页底 BG + SettingsUi 页头（标题/
        // 副文照原页名与原说明）。
        root.setBackgroundColor(SettingsUi.BG);
        root.setPadding(dp(16), dp(14) + statusBarHeight(),
                dp(16), 0);
        root.addView(SettingsUi.header(this, "应用规则",
                "给每个应用单独定气泡行为，改完即时生效"));

        // v1203: 说明条入白卡副文（白卡 r20 无描边）。
        LinearLayout explainCard = new LinearLayout(this);
        explainCard.setOrientation(LinearLayout.VERTICAL);
        explainCard.setBackground(SettingsUi.cardBg(this));
        explainCard.setPadding(dp(14), dp(12), dp(14),
                dp(12));
        LinearLayout.LayoutParams exLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        exLp.topMargin = dp(12);
        explainCard.setLayoutParams(exLp);
        TextView explain = SettingsUi.tv(this,
                "永不弹：通知不进气泡（通知栏照常） · "
                        + "收纳：不弹胶囊，自动收纳进左侧扇子 · "
                        + "跟随全局：按总开关走",
                12.5f, SettingsUi.SUB, false);
        explain.setLineSpacing(0, 1.5f);
        explainCard.addView(explain);
        root.addView(explainCard);

        // v1203: 搜索框 styledInput 形态。
        searchBox = SettingsUi.styledInput(this, "搜索应用");
        searchBox.setSingleLine(true);
        LinearLayout.LayoutParams seLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        seLp.topMargin = dp(12);
        searchBox.setLayoutParams(seLp);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a,
                    int b, int c) {
                applyFilter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        root.addView(searchBox);

        ScrollView scroll = new ScrollView(this);
        ruleScroll = scroll;
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scLp.topMargin = dp(6);
        scroll.setLayoutParams(scLp);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        root.addView(scroll);

        countText = new TextView(this);
        countText.setTextSize(12.5f);
        countText.setTextColor(SettingsUi.SUB);
        countText.setPadding(0, dp(10), 0, dp(14));
        root.addView(countText);

        setContentView(root);
        refreshCount();

        final TextView loading = new TextView(this);
        loading.setText("正在读取应用列表…");
        loading.setTextSize(12.5f);
        loading.setTextColor(SettingsUi.MUTED);
        loading.setPadding(0, dp(16), 0, dp(16));
        loading.setGravity(Gravity.CENTER);
        listBox.addView(loading);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<AppEntry> apps = loadApps();
                // v1025: 收纳建议候选名单（后台算，不
                // 堵 UI；StoreSuggest 内部按日缓存）。
                // 规则口径与本页一致：显式规则优先、
                // 无则默认条目、再无跟随。
                final java.util.Set<String> badges =
                        new java.util.HashSet<>();
                try {
                    badges.addAll(StoreSuggest.candidates(
                            new StoreSuggest.ModeLookup() {
                                @Override
                                public int modeFor(String p) {
                                    Integer v =
                                            myRules.get(p);
                                    if (v != null) {
                                        return v;
                                    }
                                    Integer d = myRules.get(
                                            AppRules.KEY_DEFAULT);
                                    return d == null
                                            ? AppRules.DEFAULT
                                            : d;
                                }
                            }));
                    // 候选名单已滤 asked/ban，但缓存可
                    // 能是提账之前的，再拿现读状态复
                    // 核一遍（badgeFor 同口径）。
                    StoreSuggest.State st =
                            StoreSuggest.readState();
                    badges.removeAll(st.asked);
                    badges.removeAll(st.ban);
                } catch (Throwable ignored) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        suggestBadges.clear();
                        suggestBadges.addAll(badges);
                        listBox.removeView(loading);
                        for (AppEntry e : apps) {
                            View row = buildRow(e);
                            rows.add(row);
                            rowKeys.add((e.label + "\n" + e.pkg)
                                    .toLowerCase(Locale.ROOT));
                            rowByPkg.put(e.pkg, row);
                            listBox.addView(row);
                        }
                        applyFilter(searchBox.getText() == null
                                ? "" : searchBox.getText()
                                        .toString());
                        focusTargetRow();
                    }
                });
            }
        }).start();
    }

    /** v1024: 带包名跳入时，名单就绪后滚到目标行
     *  并闪两下（alpha 脉冲，不动行底色）。目标不
     *  在名单里/已被过滤掉就安静跳过。 */
    private void focusTargetRow() {
        if (targetPkg == null || ruleScroll == null) {
            return;
        }
        final View row = rowByPkg.get(targetPkg);
        if (row == null
                || row.getVisibility() != View.VISIBLE) {
            return;
        }
        row.post(new Runnable() {
            @Override
            public void run() {
                try {
                    int y = row.getTop()
                            + (listBox == null ? 0
                                    : listBox.getTop());
                    ruleScroll.smoothScrollTo(0,
                            Math.max(0, y - dp(12)));
                    android.animation.ValueAnimator va =
                            android.animation.ValueAnimator
                                    .ofFloat(1f, 0.35f, 1f);
                    va.setDuration(700);
                    va.setRepeatCount(1);
                    va.addUpdateListener(
                            new android.animation
                                    .ValueAnimator
                                    .AnimatorUpdateListener() {
                                @Override
                                public void onAnimationUpdate(
                                        android.animation
                                                .ValueAnimator a) {
                                    row.setAlpha(
                                            (Float) a
                                                    .getAnimatedValue());
                                }
                            });
                    va.start();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 全部已安装应用（用户 + 系统都包含）：清单里已声明
     * QUERY_ALL_PACKAGES（v505，用户“权限给够”“包涵系统和
     * 用户的”），getInstalledApplications 拿全量。排序：
     * 已设规则 > 用户应用 > 系统应用，组内按名称。 */
    private List<AppEntry> loadApps() {
        PackageManager pm = getPackageManager();
        List<AppEntry> apps = new ArrayList<>();
        try {
            List<ApplicationInfo> ais =
                    pm.getInstalledApplications(0);
            for (ApplicationInfo ai : ais) {
                if (ai == null || ai.packageName == null) {
                    continue;
                }
                AppEntry e = new AppEntry();
                e.pkg = ai.packageName;
                CharSequence label = pm.getApplicationLabel(ai);
                e.label = label == null ? ai.packageName
                        : label.toString();
                e.system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
                        != 0;
                try {
                    e.icon = pm.getApplicationIcon(ai);
                } catch (Throwable ignored) {
                }
                apps.add(e);
            }
        } catch (Throwable ignored) {
        }
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(apps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                int ra = rank(a);
                int rb = rank(b);
                if (ra != rb) {
                    return ra - rb;
                }
                return collator.compare(a.label, b.label);
            }

            private int rank(AppEntry e) {
                if (myRules.containsKey(e.pkg)) {
                    return 0;
                }
                return e.system ? 2 : 1;
            }
        });
        return apps;
    }

    private View buildRow(final AppEntry e) {
        // v1203: 行 = 白卡 r20 无描边（彩卡退场）。
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(SettingsUi.cardBg(this));
        card.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        card.setLayoutParams(clp);

        // v1203: 真实应用图标套浅底砖（38×38、
        // r12、ICON_BG，与 iconTile 同规格）。
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(SettingsUi.rounded(
                SettingsUi.ICON_BG, dp(12)));
        tile.setLayoutParams(new LinearLayout.LayoutParams(
                dp(38), dp(38)));
        if (e.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(e.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(30), dp(30)));
            tile.addView(iv);
        } else {
            TextView tv = new TextView(this);
            tv.setText(e.label.isEmpty() ? "?"
                    : e.label.substring(0, 1));
            tv.setTextSize(15);
            tv.setTextColor(SettingsUi.TEAL_D);
            tv.setTypeface(tv.getTypeface(),
                    android.graphics.Typeface.BOLD);
            tile.addView(tv);
        }
        card.addView(tile);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        tlp.rightMargin = dp(8);
        texts.setLayoutParams(tlp);
        TextView name = new TextView(this);
        name.setText(e.label);
        name.setTextSize(15);
        name.setTextColor(SettingsUi.INK);
        name.setTypeface(name.getTypeface(),
                android.graphics.Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        TextView pkg = new TextView(this);
        pkg.setText(e.pkg + (e.system ? " · 系统" : ""));
        pkg.setTextSize(12);
        pkg.setTextColor(SettingsUi.SUB);
        pkg.setSingleLine(true);
        pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(pkg);
        card.addView(texts);

        // v1025: 收纳建议角标（预览定稿样式：浅绿
        // 底、青绿字的小药丸）——在候选名单里才显
        // 示；setMode 改成收纳后当场摘掉。
        TextView badge = SettingsUi.badge(this, "建议收纳");
        badge.setSingleLine(true);
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = dp(8);
        badge.setLayoutParams(blp);
        badge.setVisibility(suggestBadges.contains(e.pkg)
                ? View.VISIBLE : View.GONE);
        badgeByPkg.put(e.pkg, badge);
        card.addView(badge);

        // v1203: 分段 = 芯片形态（选中青绿实心白
        // 字、未选白底细边，paintChip 画；档位顺
        // 序与文案不改）。
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setLayoutParams(new LinearLayout.LayoutParams(
                dp(176), ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int mode = 0; mode < MODE_LABELS.length; mode++) {
            final int m = mode;
            TextView tv = new TextView(this);
            tv.setText(MODE_LABELS[mode]);
            tv.setTextSize(11.5f);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tvLp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (mode > 0) {
                tvLp.leftMargin = dp(4);
            }
            tv.setLayoutParams(tvLp);
            tv.setPadding(0, dp(6), 0, dp(6));
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setMode(e.pkg, m);
                }
            });
            seg.addView(tv);
        }
        segBoxes.put(e.pkg, seg);
        card.addView(seg);
        paintSegments(e.pkg);
        return card;
    }

    private void setMode(String pkg, int mode) {
        if (mode == AppRules.DEFAULT) {
            myRules.remove(pkg);
        } else {
            myRules.put(pkg, mode);
        }
        AppRules.setRule(this, pkg, mode);
        paintSegments(pkg);
        refreshCount();
        // v1025: 角标联动——改成收纳：建议达成，
        // 摘角标并落一笔已提（日后改回跟随不再
        // 提）；改成永不弹：建议不再成立，摘角标
        // （不落已提，规则本身已让它退出候选）。
        if (mode != AppRules.DEFAULT) {
            View badge = badgeByPkg.get(pkg);
            if (badge != null) {
                badge.setVisibility(View.GONE);
            }
            boolean wasBadge = suggestBadges.remove(pkg);
            if (mode == AppRules.EDGE && wasBadge) {
                StoreSuggest.markAsked(this, pkg);
            }
        }
    }

    private void paintSegments(String pkg) {
        LinearLayout seg = segBoxes.get(pkg);
        if (seg == null) {
            return;
        }
        Integer cur = myRules.get(pkg);
        int mode = cur == null ? AppRules.DEFAULT : cur;
        for (int i = 0; i < seg.getChildCount(); i++) {
            TextView tv = (TextView) seg.getChildAt(i);
            SettingsUi.paintChip(this, tv, i == mode);
        }
    }

    private void refreshCount() {
        countText.setText("已单独设置 " + myRules.size()
                + " 个应用 · 其余全部跟随全局");
    }

    private void applyFilter(String q) {
        String needle = q == null ? "" : q.trim()
                .toLowerCase(Locale.ROOT);
        for (int i = 0; i < rows.size(); i++) {
            boolean show = needle.isEmpty()
                    || rowKeys.get(i).contains(needle);
            rows.get(i).setVisibility(
                    show ? View.VISIBLE : View.GONE);
        }
    }

    private void applyEdgeToEdge() {
        try {
            android.view.Window w = getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        } catch (Throwable ignored) {
        }
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id)
                : dp(24);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density
                + 0.5f);
    }

}
