package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * flymebobo v1014 — 功耗统计页（wei 定版，预览
 * 已点头，版式照预览定稿）。
 *
 * 口径（wei 定死）：主数是活动量（模块自记真
 * 数，记账见 PowerStats），毫安时是经验系数换
 * 算的估算、必须带「估算」标——系统按宿主进程
 * 记账，模块没有自己的电量户头，页面头卡与底
 * 部都把这话说清。
 *
 * 视觉与音色页同套：浅蓝灰底 #EDF2F8、白卡大
 * 圆角、青绿 #0D9F8A 点缀、沉浸页头。
 *
 * v1024: 六行活动量与近 7 天柱图之间加「应用
 * 通知量」排行榜一节（预览定稿）：前 6 名、
 * 跟随今日/累计切换、无数据整节隐藏、点行跳
 * 该应用的应用规则页（带包名定位）。
 */
public class PowerStatsActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = SettingsUi.INK;
    private static final int BODY = Color.rgb(51, 65, 85);
    private static final int SUB = SettingsUi.SUB;
    private static final int FAINT = SettingsUi.MUTED;
    private static final int HAIR = SettingsUi.LINE;
    private static final int PAGE_BG = SettingsUi.BG;
    private static final int BAR_SOFT = Color.rgb(191, 227, 220);
    private static final int TAB_BG = Color.rgb(241, 244, 246);
    private static final int DANGER = Color.rgb(220, 38, 38);

    private LinearLayout box;
    // v1205: 两分区（排行榜/近 7 天）手风琴互斥。
    private final SettingsUi.Accordion foldAccordion =
            new SettingsUi.Accordion();
    private boolean showTotal;
    private PowerStats.Snapshot todaySnap;
    private PowerStats.Snapshot totalSnap;

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        try {
            getWindow().setStatusBarColor(PAGE_BG);
            getWindow().setNavigationBarColor(PAGE_BG);
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } catch (Throwable ignored) {
        }
        setTitle("功耗统计");
        // v1203: 今日/累计选择落 uistate 记住
        // （默认今日）。
        showTotal = SettingsUi.foldGet(this,
                "power_total", false);
        // v1020: 先预建当日 journal/base 空文件
        // （能建的目录里其他进程从此只追加）。
        PowerStats.ensureTodayFiles();
        // 先把本进程（NS/设置同进程）手头增量冲盘，
        // 再读；冲盘是异步的，800ms 后再刷一遍数。
        PowerStats.flushNow();
        // v1019: 8 天前 journal 折进 base（后台跑，
        // 不挡首屏；折不折不影响今日数）。
        new Thread(new Runnable() {
            @Override
            public void run() {
                PowerStats.foldOldJournals();
            }
        }, "power-stats-fold").start();
        ScrollView root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14),
                dp(16), navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);
        reload();
        build();
        new Handler(Looper.getMainLooper()).postDelayed(
                new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) {
                            reload();
                            build();
                        }
                    }
                }, 800);
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : 0;
    }

    private int navigationBarHeight() {
        int id = getResources().getIdentifier(
                "navigation_bar_height", "dimen", "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : 0;
    }

    private void reload() {
        todaySnap = PowerStats.readToday();
        totalSnap = PowerStats.readTotal();
        // v1019: 读取留痕（目录+今日/累计八项）。
        PowerStats.logPageRead(todaySnap, totalSnap);
    }

    private PowerStats.Snapshot cur() {
        return showTotal ? totalSnap : todaySnap;
    }

    // ================= 版式（照预览） =================

    private void build() {
        box.removeAllViews();
        buildHeader();
        buildHero();
        buildTabs();
        TextView sec = sectionTitle(
                "活动量（模块自记，真数）");
        box.addView(sec);
        buildRows();
        buildRank();
        buildBars();
        // v1205: 旧版两区多开存量只留第一个开着的。
        foldAccordion.normalize();
        buildClear();
        TextView foot = new TextView(this);
        foot.setText("口径：活动量在模块干活的路口逐件"
                + "记账，落盘保存；估算电量按各项活动的经"
                + "验功耗换算，网络信号、屏幕状态都会让真"
                + "实值上下浮动。唤醒 Aicy 后它自身的耗"
                + "电记在 Aicy 名下，这里只记唤醒次数。");
        foot.setTextSize(12);
        foot.setTextColor(FAINT);
        foot.setLineSpacing(dp(4), 1.0f);
        foot.setPadding(dp(6), dp(2), dp(6), 0);
        box.addView(foot);
    }

    private void buildHeader() {
        // v1203: 页头换 SettingsUi.header，补副文
        // 案一句耗电口径。
        LinearLayout row = SettingsUi.header(this,
                "功耗统计",
                "活动量是模块自记真数，电量是估算");
        row.setPadding(0, 0, 0, dp(16));
        box.addView(row);
    }

    private void buildHero() {
        LinearLayout card = whiteCard();
        TextView label = new TextView(this);
        label.setText(showTotal ? "累计估算耗电"
                : "今日估算耗电");
        label.setTextSize(13);
        label.setTextColor(SUB);
        card.addView(label);
        LinearLayout big = new LinearLayout(this);
        big.setOrientation(LinearLayout.HORIZONTAL);
        big.setGravity(Gravity.BOTTOM);
        big.setPadding(0, dp(6), 0, dp(4));
        TextView num = new TextView(this);
        num.setText(fmtMah(cur().estTotalMah()));
        num.setTextSize(44);
        num.setTextColor(INK);
        num.setTypeface(Typeface.DEFAULT_BOLD);
        big.addView(num);
        TextView unit = new TextView(this);
        unit.setText("mAh");
        unit.setTextSize(16);
        unit.setTextColor(BODY);
        unit.setTypeface(Typeface.DEFAULT_BOLD);
        unit.setPadding(dp(8), 0, 0, dp(7));
        big.addView(unit);
        TextView est = new TextView(this);
        est.setText("估算");
        est.setTextSize(11);
        est.setTextColor(Color.WHITE);
        est.setTypeface(Typeface.DEFAULT_BOLD);
        est.setPadding(dp(8), dp(2), dp(8), dp(2));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TEAL);
        bg.setCornerRadius(dp(99));
        est.setBackground(bg);
        LinearLayout.LayoutParams elp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        elp.leftMargin = dp(8);
        elp.bottomMargin = dp(8);
        big.addView(est, elp);
        card.addView(big);
        TextView note = new TextView(this);
        note.setText("系统按宿主进程记账，模块没有自己"
                + "的电量户头。这个数是按下方活动量换算的"
                + "估算值，量级可信、零头不精确。");
        note.setTextSize(12);
        note.setTextColor(SUB);
        note.setLineSpacing(dp(3), 1.0f);
        note.setPadding(0, dp(6), 0, 0);
        card.addView(note);
        box.addView(card);
    }

    private void buildTabs() {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TAB_BG);
        bg.setCornerRadius(dp(99));
        tabs.setBackground(bg);
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        tabs.addView(tabItem("今日", !showTotal,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (showTotal) {
                            showTotal = false;
                            SettingsUi.foldPut(
                                    PowerStatsActivity.this,
                                    "power_total", false);
                            build();
                        }
                    }
                }));
        tabs.addView(tabItem("累计", showTotal,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (!showTotal) {
                            showTotal = true;
                            SettingsUi.foldPut(
                                    PowerStatsActivity.this,
                                    "power_total", true);
                            build();
                        }
                    }
                }));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        box.addView(tabs, lp);
    }

    private TextView tabItem(String text, boolean on,
            View.OnClickListener cl) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(7), 0, dp(7));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        if (on) {
            // v1203: 分段选中青绿实心白字。
            t.setTextColor(Color.WHITE);
            t.setBackground(SettingsUi.rounded(
                    TEAL, dp(99)));
        } else {
            t.setTextColor(SUB);
        }
        t.setOnClickListener(cl);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1.0f);
        t.setLayoutParams(lp);
        return t;
    }

    private void buildRows() {
        PowerStats.Snapshot s = cur();
        LinearLayout card = whiteCard();
        card.setPadding(dp(20), dp(6), dp(20), dp(6));
        addRow(card, "🔔", "处理通知",
                "到达即记，含被收纳的",
                s.notif + " 条",
                "估算 " + fmtMah(s.estNotifMah()) + " mAh",
                true);
        addRow(card, "🫧", "打开面板",
                "含边缘呼出与点签打开",
                s.panel + " 次",
                "估算 " + fmtMah(s.estPanelMah()) + " mAh",
                true);
        addRow(card, "✨", "AI 调用",
                "摘要 / 打标 / 识别合并",
                (s.aiBorrow + s.aiKey) + " 次",
                "借道 " + s.aiBorrow + " · Key " + s.aiKey,
                true);
        addRow(card, "🔊", "语音播报",
                null,
                s.voiceCount + " 次 · "
                        + Math.round(s.voiceMs / 1000.0) + " 秒",
                "估算 " + fmtMah(s.estVoiceMah()) + " mAh",
                true);
        addRow(card, "📲", "唤醒 Aicy",
                "借道前后台唤醒",
                s.wake + " 次",
                "其后续耗电记 Aicy 账",
                true);
        addRow(card, "⬇️", "下载处理",
                "进度跟踪中的下载",
                s.download + " 条",
                "估算 " + fmtMah(s.estDownloadMah()) + " mAh",
                true);
        addRow(card, "📡", "判定取证",
                "判定实时取证（WiFi·基站·定位·蓝牙）",
                s.vfCnt + " 次 · "
                        + Math.round(s.vfMs / 1000.0) + " 秒",
                "估算 " + fmtMah(s.estVerdictFetchMah())
                        + " mAh",
                false);
        box.addView(card);
    }

    /** v1024: 「应用通知量」排行榜（预览定稿）：
     *  六行活动量下方、近 7 天柱图上方。跟随今
     *  日/累计切换（标题随之换），按条数降序前
     *  6 名：图标 + 应用名 + 占比细条 + 条数；不
     *  足 6 个有几个画几个，一个都没有整节隐
     *  藏。点行跳该应用的应用规则页（带包名定
     *  位）。数据与「处理通知」同源（PowerStats
     *  的 Snapshot.apps，NS 在同一 Posted 点位
     *  按应用分账）。 */
    private void buildRank() {
        PowerStats.Snapshot s = cur();
        if (s.apps == null || s.apps.isEmpty()) {
            return;
        }
        List<Map.Entry<String, Long>> list =
                new ArrayList<Map.Entry<String, Long>>(
                        s.apps.entrySet());
        Collections.sort(list,
                new Comparator<Map.Entry<String, Long>>() {
                    @Override
                    public int compare(
                            Map.Entry<String, Long> a,
                            Map.Entry<String, Long> b) {
                        long d = b.getValue()
                                - a.getValue();
                        if (d != 0) {
                            return d > 0 ? 1 : -1;
                        }
                        return a.getKey().compareTo(
                                b.getKey());
                    }
                });
        // 节头：标题（随切换）+ 右侧跟随小字（照预览）。
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.BOTTOM);
        TextView title = new TextView(this);
        title.setText("应用通知量（"
                + (showTotal ? "累计" : "今日") + "）");
        // v1203: 节头 14.5 粗墨色 + 折叠箭头。
        title.setTextSize(14.5f);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(4), dp(2), 0, dp(10));
        head.addView(title,
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        1.0f));
        TextView follow = new TextView(this);
        follow.setText("跟随上方今日/累计切换");
        follow.setTextSize(11.5f);
        follow.setTextColor(FAINT);
        follow.setPadding(0, dp(2), dp(4), dp(10));
        head.addView(follow);
        final TextView rankChev = new TextView(this);
        rankChev.setText("▾");
        rankChev.setTextSize(13);
        rankChev.setTextColor(SUB);
        rankChev.setPadding(dp(4), dp(2), dp(4), dp(10));
        head.addView(rankChev);
        box.addView(head);
        long max = list.get(0).getValue();
        if (max <= 0) {
            max = 1;
        }
        LinearLayout card = whiteCard();
        card.setPadding(dp(20), dp(6), dp(20), dp(6));
        int n = Math.min(6, list.size());
        for (int i = 0; i < n; i++) {
            Map.Entry<String, Long> e = list.get(i);
            addRankRow(card, e.getKey(),
                    e.getValue(), max, i < n - 1);
        }
        box.addView(card);
        TextView note = new TextView(this);
        note.setText("数据与处理通知同源、本地记账；"
                + "点某一行可跳到该应用的通知规则。");
        note.setTextSize(12);
        note.setTextColor(FAINT);
        note.setPadding(dp(6), 0, dp(6), 0);
        box.addView(note);
        // v1203: 排行榜折叠（默认展开、状态记住）。
        wireFold(head, rankChev, "power_rank",
                card, note);
    }

    /** v1203: 节头折叠接线——点节头开合目标
     *  视图、箭头旋转、状态落 uistate 记住
     *  （默认展开）。v1205: 两分区手风琴互斥，
     *  展开本区自动收起另一区。 */
    private void wireFold(View head, final TextView chev,
            final String key, final View... targets) {
        final boolean[] open = {SettingsUi.foldGet(
                this, key, true)};
        final Runnable paint = new Runnable() {
            @Override
            public void run() {
                for (View t : targets) {
                    t.setVisibility(open[0]
                            ? View.VISIBLE : View.GONE);
                }
                chev.setRotation(open[0] ? 0f : -90f);
            }
        };
        paint.run();
        foldAccordion.register(key,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return open[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        open[0] = o;
                        SettingsUi.foldPut(
                                PowerStatsActivity.this,
                                key, o);
                        paint.run();
                    }
                });
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open[0] = !open[0];
                SettingsUi.foldPut(
                        PowerStatsActivity.this, key,
                        open[0]);
                paint.run();
                if (open[0]) {
                    foldAccordion.opened(key);
                }
            }
        });
    }

    private void addRankRow(LinearLayout card,
            final String pkg, long count, long max,
            boolean divider) {
        PackageManager pm = getPackageManager();
        String label = pkg;
        Drawable icon = null;
        try {
            ApplicationInfo ai =
                    pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            if (cs != null && cs.length() > 0) {
                label = cs.toString();
            }
            icon = pm.getApplicationIcon(ai);
        } catch (Throwable ignored) {
            // 应用已卸载等：名回落包名、图标回落字砖。
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ilp =
                    new LinearLayout.LayoutParams(
                            dp(34), dp(34));
            ilp.rightMargin = dp(12);
            row.addView(iv, ilp);
        } else {
            TextView ic = new TextView(this);
            ic.setText(label.isEmpty() ? "?"
                    : label.substring(0, 1));
            ic.setTextSize(14);
            // v1203: 无图标回落砖改浅底青字。
            ic.setTextColor(SettingsUi.TEAL_D);
            ic.setTypeface(Typeface.DEFAULT_BOLD);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(SettingsUi.rounded(
                    SettingsUi.ICON_BG, dp(12)));
            LinearLayout.LayoutParams ilp =
                    new LinearLayout.LayoutParams(
                            dp(34), dp(34));
            ilp.rightMargin = dp(12);
            row.addView(ic, ilp);
        }
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        TextView nm = new TextView(this);
        nm.setText(label);
        nm.setTextSize(14.5f);
        nm.setTextColor(INK);
        nm.setTypeface(Typeface.DEFAULT_BOLD);
        nm.setSingleLine(true);
        nm.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        main.addView(nm);
        // 占比细条：底轨（#EEF2F6）+ 青绿填充（照预览）。
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(HAIR);
        tbg.setCornerRadius(dp(99));
        track.setBackground(tbg);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        dp(4));
        tlp.topMargin = dp(6);
        main.addView(track, tlp);
        float frac = max > 0
                ? (float) count / (float) max : 0f;
        if (count > 0 && frac < 0.03f) {
            frac = 0.03f;
        }
        if (frac > 0f) {
            View fill = new View(this);
            GradientDrawable fbg = new GradientDrawable();
            fbg.setColor(TEAL);
            fbg.setCornerRadius(dp(99));
            fill.setBackground(fbg);
            track.addView(fill,
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            frac));
        }
        if (frac < 1.0f) {
            track.addView(new View(this),
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            1.0f - frac));
        }
        LinearLayout.LayoutParams mlp =
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        1.0f);
        mlp.rightMargin = dp(12);
        row.addView(main, mlp);
        TextView val = new TextView(this);
        val.setText(count + " 条");
        val.setTextSize(15);
        val.setTextColor(INK);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(val);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    // v1027: 排行榜跳入改指静默规则合并
                    // 页名单定位（QuietRulesActivity 接
                    // "pkg" 参数：滚到目标行 + 浅绿底闪
                    // 两下；旧 AppRulesActivity 入口已撤）。
                    Intent i = new Intent(
                            PowerStatsActivity.this,
                            QuietRulesActivity.class);
                    i.putExtra("pkg", pkg);
                    startActivity(i);
                } catch (Throwable ignored) {
                }
            }
        });
        card.addView(row);
        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(HAIR);
            card.addView(line,
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            1));
        }
    }

    private void addRow(LinearLayout card, String icon,
            String name, String sub, String val,
            String valSub, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));
        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(16);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(SettingsUi.rounded(
                SettingsUi.ICON_BG, dp(12)));
        LinearLayout.LayoutParams ilp =
                new LinearLayout.LayoutParams(dp(34), dp(34));
        ilp.rightMargin = dp(12);
        row.addView(ic, ilp);
        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(14.5f);
        n.setTextColor(INK);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        nameBox.addView(n);
        if (sub != null && !sub.isEmpty()) {
            TextView sb = new TextView(this);
            sb.setText(sub);
            sb.setTextSize(11.5f);
            sb.setTextColor(FAINT);
            nameBox.addView(sb);
        }
        LinearLayout.LayoutParams nlp =
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1.0f);
        row.addView(nameBox, nlp);
        LinearLayout valBox = new LinearLayout(this);
        valBox.setOrientation(LinearLayout.VERTICAL);
        TextView v = new TextView(this);
        v.setText(val);
        v.setTextSize(15);
        v.setTextColor(INK);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.RIGHT);
        valBox.addView(v);
        TextView vs = new TextView(this);
        vs.setText(valSub);
        vs.setTextSize(11.5f);
        vs.setTextColor(FAINT);
        vs.setGravity(Gravity.RIGHT);
        valBox.addView(vs);
        row.addView(valBox);
        card.addView(row);
        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(HAIR);
            card.addView(line, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }
    }

    private void buildBars() {
        // v1203: 近 7 天节头（14.5 粗 + 折叠箭头，
        // 默认展开、状态记住）。
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView ht = sectionTitle("近 7 天（估算 mAh）");
        head.addView(ht, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1.0f));
        final TextView barsChev = new TextView(this);
        barsChev.setText("▾");
        barsChev.setTextSize(13);
        barsChev.setTextColor(SUB);
        barsChev.setPadding(dp(4), dp(2), dp(4), dp(10));
        head.addView(barsChev);
        box.addView(head);
        String[] days = new String[7];
        PowerStats.Snapshot[] snaps =
                PowerStats.readLast7Days(days);
        double max = 0;
        for (PowerStats.Snapshot s : snaps) {
            max = Math.max(max, s.estTotalMah());
        }
        if (max <= 0) {
            max = 1;
        }
        LinearLayout card = whiteCard();
        LinearLayout bars = new LinearLayout(this);
        bars.setOrientation(LinearLayout.HORIZONTAL);
        bars.setGravity(Gravity.BOTTOM);
        String[] weekNames = {"日", "一", "二", "三",
                "四", "五", "六"};
        for (int i = 0; i < 7; i++) {
            boolean isToday = i == 6;
            double val = snaps[i].estTotalMah();
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView vb = new TextView(this);
            vb.setText(fmtMah(val));
            vb.setTextSize(11);
            vb.setTextColor(SUB);
            vb.setTypeface(Typeface.DEFAULT_BOLD);
            col.addView(vb);
            View bar = new View(this);
            int h = (int) Math.round(85.0 * val / max);
            if (val > 0 && h < 4) {
                h = 4;
            }
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(isToday ? TEAL : BAR_SOFT);
            bbg.setCornerRadii(new float[]{dp(6), dp(6),
                    dp(6), dp(6), dp(3), dp(3), dp(3),
                    dp(3)});
            bar.setBackground(bbg);
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(dp(22),
                            dp(Math.max(h, 1)));
            blp.topMargin = dp(6);
            col.addView(bar, blp);
            TextView lb = new TextView(this);
            lb.setText(isToday ? "今日"
                    : weekNames[weekdayOf(days[i])]);
            lb.setTextSize(11);
            lb.setTextColor(FAINT);
            lb.setPadding(0, dp(6), 0, 0);
            col.addView(lb);
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1.0f);
            bars.addView(col, clp);
        }
        card.addView(bars);
        box.addView(card);
        wireFold(head, barsChev, "power_bars7", card);
    }

    /** yyyy-MM-dd -> Calendar.DAY_OF_WEEK（1=周日）。 */
    private int weekdayOf(String day) {
        try {
            java.util.Calendar c = java.util.Calendar
                    .getInstance();
            c.setTime(new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US).parse(day));
            return c.get(java.util.Calendar.DAY_OF_WEEK)
                    - 1; // 转 0=周日，对齐 weekNames
        } catch (Throwable t) {
            return 0;
        }
    }

    private void buildClear() {
        LinearLayout card = whiteCard();
        card.setPadding(0, 0, 0, 0);
        TextView btn = new TextView(this);
        btn.setText("清零统计");
        btn.setTextSize(14);
        btn.setTextColor(DANGER);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, dp(14), 0, dp(14));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v1203: 清零确认换底部弹窗
                // showConfirm(danger)。
                SettingsUi.showConfirm(
                        PowerStatsActivity.this,
                        "清零统计",
                        "今日、近 7 天和累计的"
                                + "活动量、估算电量与应用通知"
                                + "量排行榜都会清零，"
                                + "不可恢复。确定清零？",
                        "清零", true,
                        new Runnable() {
                            @Override
                            public void run() {
                                PowerStats.clearAll();
                                reload();
                                build();
                            }
                        });
            }
        });
        card.addView(btn);
        box.addView(card);
    }

    // ================= 通用件 =================

    private LinearLayout whiteCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        // v1203: 白卡 r20 无描边（预览定版）。
        card.setBackground(SettingsUi.cardBg(this));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView sectionTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14.5f);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(4), dp(2), dp(4), dp(10));
        return t;
    }

    private static String fmtMah(double v) {
        return String.format(Locale.US, "%.1f", v);
    }
}
