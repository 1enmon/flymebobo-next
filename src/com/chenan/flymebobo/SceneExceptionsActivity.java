package com.chenan.flymebobo;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * flymebobo v508 — 场景例外页（功能储备 #1，2026-11-24 上午
 * 预览、下午用户点头「也加上」）。v1203 设置页全统一
 * （本页现无入口、功能已并入静默规则合并页，wei 定全
 * 部子页一并统一、换肤不删页）：页底 BG + SettingsUi
 * 页头、行改白卡 r20 无描边 + 真实应用图标浅底砖 +
 * 墨字名 + SUB 包名、分段选中青绿实心白字/未选白底
 * 细边、搜索框 styledInput、说明条入白卡副文；彩卡
 * 取色整套退场。默认突破（微信/QQ，未显式存过、也
 * 无全局默认条目时）行加浅底「默认突破」badge，手动
 * 改过即摘。档位顺序与文案不改：每行二段切换 跟随
 * 拦截 / 突破弹出，点一下立刻保存并广播给 SystemUI
 * 生效，不用重启。
 */
public class SceneExceptionsActivity extends Activity {

    private static final String[] MODE_LABELS =
            {"跟随拦截", "突破弹出"};
    private static final class AppEntry {
        String pkg;
        String label;
        Drawable icon;
        boolean system;
    }

    private final Map<String, Integer> myStored = new HashMap<>();
    private final Map<String, LinearLayout> segBoxes =
            new HashMap<>();
    // v1203: 「默认突破」badge 按包名存，手动改过
    // 当场摘（与显式条目口径同步）。
    private final Map<String, View> badgeByPkg =
            new HashMap<>();
    private final List<View> rows = new ArrayList<>();
    private final List<String> rowKeys = new ArrayList<>();
    private final List<String> loadedPkgs = new ArrayList<>();

    private LinearLayout listBox;
    private TextView countText;
    private EditText searchBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v527: 状态栏沉浸（与主页/安静规则页统一）。
        applyEdgeToEdge();
        myStored.putAll(SceneExceptions.readAll(this));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // v1203: 页底 BG + SettingsUi 页头（标题/
        // 副文照原页名与原说明）。
        root.setBackgroundColor(SettingsUi.BG);
        root.setPadding(dp(16), dp(14) + statusBarHeight(),
                dp(16), 0);
        root.addView(SettingsUi.header(this, "场景例外",
                "游戏/视频全屏时，这些应用照常弹出"));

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
                "横屏打游戏、看视频时，通知先排队、退出场景"
                        + "再补弹；设为「突破弹出」的应用不受影响，照常冒泡。"
                        + "来电一直照常。微信、QQ 默认突破。",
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
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        listBox.removeView(loading);
                        for (AppEntry e : apps) {
                            View row = buildRow(e);
                            rows.add(row);
                            rowKeys.add((e.label + "\n" + e.pkg)
                                    .toLowerCase(Locale.ROOT));
                            loadedPkgs.add(e.pkg);
                            listBox.addView(row);
                        }
                        refreshCount();
                        applyFilter(searchBox.getText() == null
                                ? "" : searchBox.getText()
                                        .toString());
                    }
                });
            }
        }).start();
    }

    /** 全部已安装应用（用户 + 系统），同 AppRulesActivity：
     * 排序为 已突破 > 用户应用 > 系统应用，组内按名称。 */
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
                if (SceneExceptions.effective(myStored, e.pkg)
                        == SceneExceptions.BREAK) {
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

        // v1203: 默认突破（微信/QQ 内置默认、未被
        // 显式条目/全局默认覆盖）浅底 badge 标记；
        // 手动改过后 setMode 当场摘。
        TextView badge = SettingsUi.badge(this, "默认突破");
        badge.setSingleLine(true);
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = dp(8);
        badge.setLayoutParams(blp);
        badge.setVisibility(isDefaultBreak(e.pkg)
                ? View.VISIBLE : View.GONE);
        badgeByPkg.put(e.pkg, badge);
        card.addView(badge);

        // v1203: 分段 = 芯片形态（选中青绿实心白
        // 字、未选白底细边，paintChip 画；档位顺
        // 序与文案不改）。
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setLayoutParams(new LinearLayout.LayoutParams(
                dp(140), ViewGroup.LayoutParams.WRAP_CONTENT));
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
        myStored.put(pkg, mode);
        SceneExceptions.setMode(this, pkg, mode);
        paintSegments(pkg);
        // v1203: 已手动定过，「默认突破」badge 摘掉。
        View badge = badgeByPkg.get(pkg);
        if (badge != null) {
            badge.setVisibility(isDefaultBreak(pkg)
                    ? View.VISIBLE : View.GONE);
        }
        refreshCount();
    }

    /** v1203: 是否内置默认突破——无显式 per-app 条
     *  目、无「全部应用」全局默认条目、且生效值是
     *  突破，即 SceneExceptions 内置默认（微信/QQ）
     *  在起作用；其余突破都是手动/全局定的，不冒
     *  充默认。 */
    private boolean isDefaultBreak(String pkg) {
        return !myStored.containsKey(pkg)
                && !myStored.containsKey(
                        SceneExceptions.KEY_DEFAULT)
                && SceneExceptions.effective(myStored, pkg)
                        == SceneExceptions.BREAK;
    }

    private void paintSegments(String pkg) {
        LinearLayout seg = segBoxes.get(pkg);
        if (seg == null) {
            return;
        }
        int mode = SceneExceptions.effective(myStored, pkg);
        for (int i = 0; i < seg.getChildCount(); i++) {
            TextView tv = (TextView) seg.getChildAt(i);
            SettingsUi.paintChip(this, tv, i == mode);
        }
    }

    private void refreshCount() {
        int n = 0;
        for (String pkg : loadedPkgs) {
            if (SceneExceptions.effective(myStored, pkg)
                    == SceneExceptions.BREAK) {
                n++;
            }
        }
        if (loadedPkgs.isEmpty()) {
            // 列表还没加载完：至少数已存条目 + 默认突破里没存的。
            countText.setText("场景内照常弹出：微信、QQ（默认）"
                    + " · 其余先排队");
            return;
        }
        countText.setText("已突破 " + n + " 个应用 · 其余在场景内"
                + "先排队，退出后补弹");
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
