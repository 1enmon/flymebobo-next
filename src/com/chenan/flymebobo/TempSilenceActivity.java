package com.chenan.flymebobo;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * flymebobo v525 — 临时静默设置页（功能储备 #4，2026-11-25
 * 预览、2026-11-26 上午定版：双向联动、排队补弹、来电突破
 * 加开关）。本页就是临时静默的全部设置区：开启/取消 + 倒计时、
 * 时长三档、勿扰联动开关、来电突破开关同页同组（用户
 * 2026-11-26 追加：来电开关必须放在这个设置区里，不进其他
 * 功能卡）。点开关立刻保存并广播给 SystemUI 生效。
 * v1203 设置页全统一：靛蓝全退场——页底 BG +
 * SettingsUi 页头、状态卡白卡 r20 倒计时墨字、主按
 * 钮 primaryBtn、时长芯片 paintChip 形态、开关行并
 * 入白卡发丝线分隔、说明入白卡副文；勿扰授权浅红
 * 警告保留语义、「去授权」改 softBtn 形态。功能/
 * 键/默认值/行为一字不改。
 */
public class TempSilenceActivity extends Activity {

    // v1203: 令牌全走 SettingsUi（靛蓝退场）。
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;

    private final Handler ticker = new Handler(Looper.getMainLooper());

    private TextView statusTitle;
    private TextView statusSub;
    private TextView countdown;
    private TextView actionBtn;
    private LinearLayout chipsBox;
    private LinearLayout dndHintBox;
    private SwitchRow linkRow;
    private SwitchRow callRow;

    private int selectedMinutes = TempSilence.DEFAULT_MINUTES;
    private boolean ticking;
    /** Last chips state rendered ("active|minutes") — the 1s
     * countdown refresh must not rebuild the chips every tick. */
    private String chipsKey = "";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (ticking) {
                ticker.postDelayed(this, 1000);
            }
        }
    };

    /** A settings row with a capsule switch on the right. */
    private final class SwitchRow {
        final LinearLayout row;
        final KaiSwitch track;
        boolean on;
        final Runnable onFlip;

        SwitchRow(String title, String sub, boolean initial,
                Runnable onFlip) {
            this.on = initial;
            this.onFlip = onFlip;
            row = new LinearLayout(TempSilenceActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            // v1203: 开关行并入白卡（行本身无底，
            // 卡内发丝线分隔），不再自带灰底。
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout texts = new LinearLayout(
                    TempSilenceActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            texts.setLayoutParams(tlp);
            TextView t = new TextView(TempSilenceActivity.this);
            t.setText(title);
            t.setTextSize(15);
            t.setTextColor(INK);
            t.setTypeface(t.getTypeface(),
                    android.graphics.Typeface.BOLD);
            texts.addView(t);
            TextView s = new TextView(TempSilenceActivity.this);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            texts.addView(s);
            row.addView(texts);

            // v1097: 开关收编 KaiSwitch 单一组件（全
            // App 青绿同款，48×28）。
            track = new KaiSwitch(TempSilenceActivity.this);
            track.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(46), dp(27) /*v1206 A案46x27*/));
            row.addView(track);
            paint();
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    on = !on;
                    paint();
                    if (onFlip != null) {
                        onFlip.run();
                    }
                }
            });
        }

        void setOn(boolean v) {
            on = v;
            paint();
        }

        private void paint() {
            track.setOn(on);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v527: 状态栏沉浸（与主页/安静规则页统一）。
        applyEdgeToEdge();
        TempSilence.State st = TempSilence.readState(this);
        selectedMinutes = st.minutes;

        ScrollView scroll = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        scroll.setPadding(0, statusBarHeight(), 0, 0);
        // v1203: 页底 BG。
        scroll.setBackgroundColor(SettingsUi.BG);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(SettingsUi.BG);
        root.setPadding(dp(16), dp(14),
                dp(16), dp(24));
        scroll.addView(root);

        // v1203: SettingsUi 页头（标题照 v1059 改
        // 名「免打扰模式」，副文照原说明）。
        root.addView(SettingsUi.header(this, "免打扰模式",
                "开会、午睡时用 · 到点自动恢复"));

        // v1203: 说明入白卡副文（白卡 r20 无描边）。
        LinearLayout explainCard = new LinearLayout(this);
        explainCard.setOrientation(LinearLayout.VERTICAL);
        explainCard.setBackground(SettingsUi.cardBg(this));
        explainCard.setPadding(dp(14), dp(12), dp(14),
                dp(12));
        LinearLayout.LayoutParams exLp = lp();
        exLp.topMargin = dp(12);
        explainCard.setLayoutParams(exLp);
        TextView explain = SettingsUi.tv(this,
                "开启后普通通知先排队、不弹气泡，恢复时按"
                        + "顺序补弹；音乐、下载、实况不受影响。与系统勿扰"
                        + "双向联动：开静默时同步打开勿扰，勿扰被打开时"
                        + "气泡也自动排队；静默期间手动关掉勿扰，算提前"
                        + "取消。",
                12.5f, SUB, false);
        explain.setLineSpacing(0, 1.5f);
        explainCard.addView(explain);
        root.addView(explainCard);

        // ---- status / action card ----
        // v1203: 状态卡白卡 r20（靛蓝卡退场）。
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(SettingsUi.cardBg(this));
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams cardLp = lp();
        cardLp.topMargin = dp(12);
        card.setLayoutParams(cardLp);
        statusTitle = new TextView(this);
        statusTitle.setTextColor(INK);
        statusTitle.setTextSize(15);
        statusTitle.setTypeface(statusTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        card.addView(statusTitle);
        countdown = new TextView(this);
        // v1203: 倒计时墨字。
        countdown.setTextColor(INK);
        countdown.setTextSize(30);
        countdown.setTypeface(countdown.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams cdLp = lp();
        cdLp.topMargin = dp(2);
        countdown.setLayoutParams(cdLp);
        card.addView(countdown);
        statusSub = new TextView(this);
        statusSub.setTextColor(SUB);
        statusSub.setTextSize(12.5f);
        statusSub.setLineSpacing(0, 1.5f);
        card.addView(statusSub);
        // v1203: 主按钮 primaryBtn（青绿实心胶囊
        // 白字，文案 refresh 里刷）。
        actionBtn = SettingsUi.primaryBtn(this, "");
        actionBtn.setPadding(0, dp(12), 0, dp(12));
        LinearLayout.LayoutParams abLp = lp();
        abLp.topMargin = dp(12);
        actionBtn.setLayoutParams(abLp);
        actionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TempSilence.State s = TempSilence.readState(
                        TempSilenceActivity.this);
                if (s.active()) {
                    TempSilence.end(TempSilenceActivity.this,
                            "cancel");
                } else {
                    TempSilence.start(TempSilenceActivity.this,
                            selectedMinutes);
                    if (s.linkDnd && !policyGranted()) {
                        Toast.makeText(TempSilenceActivity.this,
                                "已静默；勿扰没同步开（还没授权，"
                                        + "见下方提示）",
                                Toast.LENGTH_LONG).show();
                    }
                }
                refresh();
            }
        });
        card.addView(actionBtn);
        root.addView(card);

        // ---- duration ----
        root.addView(sectionLabel("静默时长"));
        chipsBox = new LinearLayout(this);
        chipsBox.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(chipsBox);
        buildChips();

        // ---- switches (same page, same group) ----
        // v1203: 两开关行并入一张白卡、发丝线分隔。
        root.addView(sectionLabel("联动与突破"));
        LinearLayout switchCard = new LinearLayout(this);
        switchCard.setOrientation(LinearLayout.VERTICAL);
        switchCard.setBackground(SettingsUi.cardBg(this));
        switchCard.setLayoutParams(lp());
        linkRow = new SwitchRow("与系统勿扰联动",
                "开静默 → 勿扰同步开；勿扰被打开 → 气泡自动排队",
                st.linkDnd, new Runnable() {
                    @Override
                    public void run() {
                        persistSettings();
                        refresh();
                    }
                });
        switchCard.addView(linkRow.row);
        View swHair = SettingsUi.hairline(this);
        LinearLayout.LayoutParams hairLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
        hairLp.leftMargin = dp(14);
        hairLp.rightMargin = dp(14);
        swHair.setLayoutParams(hairLp);
        switchCard.addView(swHair);
        callRow = new SwitchRow("静默时来电突破",
                "开着：来电照常弹；关了：来电也排队，真全静默",
                st.callBreak, new Runnable() {
                    @Override
                    public void run() {
                        persistSettings();
                    }
                });
        switchCard.addView(callRow.row);
        root.addView(switchCard);

        // ---- DND grant hint ----
        dndHintBox = new LinearLayout(this);
        dndHintBox.setOrientation(LinearLayout.VERTICAL);
        // v1203: 浅红警告保留语义（ROSE_BG 底 r20）。
        dndHintBox.setBackground(SettingsUi.rounded(
                SettingsUi.ROSE_BG, dp(20)));
        dndHintBox.setPadding(dp(14), dp(12), dp(14), dp(14));
        LinearLayout.LayoutParams hintLp = lp();
        hintLp.topMargin = dp(12);
        dndHintBox.setLayoutParams(hintLp);
        TextView hintText = new TextView(this);
        hintText.setText("还没有「勿扰访问」权限：开静默时没法同步"
                + "打开系统勿扰（气泡静默本身不受影响，勿扰那一半"
                + "不生效）。授权一次即可。");
        hintText.setTextSize(12.5f);
        hintText.setLineSpacing(0, 1.5f);
        hintText.setTextColor(Color.rgb(153, 27, 27));
        dndHintBox.addView(hintText);
        // v1203: 「去授权」改 softBtn 形态。
        TextView grantBtn = SettingsUi.softBtn(this, "去授权");
        grantBtn.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams gbLp = lp();
        gbLp.topMargin = dp(8);
        grantBtn.setLayoutParams(gbLp);
        grantBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings
                            .ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                } catch (Throwable ignored) {
                }
            }
        });
        dndHintBox.addView(grantBtn);
        root.addView(dndHintBox);

        setContentView(scroll);
        refresh();
    }

    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView sectionLabel(String text) {
        // v1203: 节头深青绿粗字（与弹窗分区同语义）。
        TextView t = SettingsUi.tv(this, text, 13,
                SettingsUi.TEAL_D, true);
        LinearLayout.LayoutParams p = lp();
        p.topMargin = dp(18);
        p.leftMargin = dp(4);
        p.bottomMargin = dp(8);
        t.setLayoutParams(p);
        return t;
    }

    private void buildChips() {
        TempSilence.State s = TempSilence.readState(this);
        boolean active = s.active();
        String key = active + "|" + selectedMinutes;
        if (key.equals(chipsKey) && chipsBox.getChildCount() > 0) {
            return;
        }
        chipsKey = key;
        chipsBox.removeAllViews();
        for (int i = 0; i < TempSilence.DURATIONS.length; i++) {
            final int min = TempSilence.DURATIONS[i];
            // v1203: 时长芯片 paintChip 形态（选中
            // 青绿实心白字、未选白底细边灰字）。
            TextView chip = SettingsUi.chip(this,
                    min >= 60 ? (min / 60) + " 小时"
                            : min + " 分钟");
            boolean sel = min == selectedMinutes;
            SettingsUi.paintChip(this, chip, sel);
            chip.setPadding(0, dp(10), 0, dp(10));
            LinearLayout.LayoutParams p =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                p.leftMargin = dp(8);
            }
            chip.setLayoutParams(p);
            chip.setAlpha(active ? 0.45f : 1f);
            if (!active) {
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        selectedMinutes = min;
                        persistSettings();
                        buildChips();
                        refresh();
                    }
                });
            }
            chipsBox.addView(chip);
        }
    }

    private void persistSettings() {
        TempSilence.updateSettings(this, selectedMinutes,
                linkRow.on, callRow.on);
    }

    private boolean policyGranted() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null
                    && nm.isNotificationPolicyAccessGranted();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void refresh() {
        // Reconcile first: an expiry or a manual DND-off that
        // landed while this page was away ends the silence here
        // too (the alarm / listener usually beat us to it; both
        // paths are idempotent).
        TempSilence.onInterruptionFilterChanged(this);
        TempSilence.State s = TempSilence.readState(this);
        if (s.until != 0 && !s.active()) {
            TempSilence.end(this, "expired");
            s = TempSilence.readState(this);
        }
        boolean active = s.active();
        if (active) {
            long remainMs = s.until - System.currentTimeMillis();
            statusTitle.setText("正在静默 · 到点自动恢复");
            countdown.setText(formatRemain(remainMs));
            countdown.setVisibility(View.VISIBLE);
            String endAt = new SimpleDateFormat("HH:mm",
                    Locale.CHINA).format(new Date(s.until));
            statusSub.setText("恢复时间 " + endAt + " · 消息先排队，"
                    + "恢复后按顺序补弹"
                    + (s.linkDnd ? " · 系统勿扰联动中" : ""));
            actionBtn.setText("提前取消，马上恢复");
        } else {
            statusTitle.setText("免打扰模式未开启");
            countdown.setVisibility(View.GONE);
            statusSub.setText("按一下开启，"
                    + (selectedMinutes >= 60
                            ? (selectedMinutes / 60) + " 小时"
                            : selectedMinutes + " 分钟")
                    + "后自动恢复，随时能提前取消。");
            actionBtn.setText("开启免打扰模式");
        }
        dndHintBox.setVisibility(s.linkDnd && !policyGranted()
                ? View.VISIBLE : View.GONE);
        linkRow.setOn(s.linkDnd);
        callRow.setOn(s.callBreak);
        if (selectedMinutes != s.minutes) {
            selectedMinutes = s.minutes;
        }
        buildChips();
    }

    private static String formatRemain(long ms) {
        long sec = Math.max(0, ms / 1000);
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long ss = sec % 60;
        if (h > 0) {
            return h + ":" + two(m) + ":" + two(ss);
        }
        return two(m) + ":" + two(ss);
    }

    private static String two(long v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        ticking = true;
        ticker.removeCallbacks(tick);
        ticker.postDelayed(tick, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ticking = false;
        ticker.removeCallbacks(tick);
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
        return Math.round(v * getResources().getDisplayMetrics()
                .density);
    }

}
