package com.chenan.flymebobo;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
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
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
 * flymebobo v1027 — 「静默规则」合并页（wei 点头定稿，
 * 预览 app-rules-style-preview.html 合并版逐块照做）。
 *
 * 原主页「静默规则」平铺卡与独立「应用规则」页
 * （AppRulesActivity，v504 老风格）合为一页：全部
 * 应用默认行（平时三档 + 场景里两档，合回一张卡）
 * / 场景主卡 / 搜索 / 应用名单（每行平时 + 场景里
 * 两排、已单独设置与全部应用分段、计数、建议收纳
 * 角标、排行榜跳入定位高亮）/ 连发突破 / @我突破
 * （名单卡尾）。
 *
 * v1059 场景主卡重构（wei 定案）：「场景模式」改可
 * 展开主卡，展开三子卡——游戏模式、影视模式（两个
 * 开关、默认都开、突破名单共用）与免打扰模式（原
 * 「临时静默」改名并整套搬入：菜单栏 + 时长单选 +
 * 勿扰联动 + 授权提示）；场景中隐藏呼吸灯留在主卡
 * 内。老 sceneMode 键降为派生总闸（存量播种子开关）。
 *
 * 数据与判定链零迁移：平时档走 AppRules、场景档走
 * SceneExceptions、免打扰走 TempSilence、各颗开关
 * 走 flymebobo_features prefs + FEATURE_TOGGLE 广播
 * （与 MainActivity.buildSwitch 同路）。退役老页里的「静默时来电突破」不
 * 复活（现行以勿扰联动口径为准，persist 时 callBreak
 * 恒传 true，与主页卡 v836 后口径一致）。
 *
 * 风格按预览：#EDF2F8 底、白卡 22dp 圆角、slate 灰
 * 阶（墨 #0F172A / 副 #64748B / 弱 #94A3B8）、青绿
 * #0D9F8A 只点缀、分段控件 #E7EEF5 底 + 白片选中 +
 * 墨字加粗、页头 ‹ + 19sp。
 */
public class QuietRulesActivity extends Activity {

    private static final int BG = Color.rgb(251, 252, 253);
    private static final int INK = SettingsUi.INK;
    private static final int BODY = Color.rgb(51, 65, 85);
    private static final int SUB = SettingsUi.SUB;
    private static final int FAINT = SettingsUi.MUTED;
    private static final int HAIR = SettingsUi.LINE;
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TEAL_BG = SettingsUi.ICON_BG;
    private static final int TEAL_BORDER = Color.rgb(191, 227, 220);
    private static final int SEG_TRACK = Color.rgb(241, 244, 246);
    private static final int HL_BG = Color.rgb(230, 245, 241);
    private static final int CHIP_OFF = Color.rgb(238, 238, 238);
    private static final int SWITCH_OFF = Color.rgb(203, 213, 225);

    private static final String PREFS = "flymebobo_features";

    // ---- 名单口径常量（与 MainActivity 静默规则卡同值） ----
    private static final int[] RULE_MODES = {
            AppRules.DEFAULT, AppRules.EDGE, AppRules.NEVER};
    private static final String[] RULE_LABELS = {
            "跟随", "收纳", "永不弹"};
    private static final String[] RULE_LABELS_DEFAULT = {
            "弹出", "收纳", "永不弹"};
    private static final int[] SCENE_MODES = {
            SceneExceptions.FOLLOW, SceneExceptions.BREAK};
    private static final String[] SCENE_LABELS = {
            "排队", "突破"};

    private interface SegListener {
        void onSelect(int idx);
    }

    /** 分段控件（v1203 预览芯片：选中青绿实心白字、未选白底细边）。 */
    private final class SegControl {
        final LinearLayout box;
        final TextView[] items;
        int sel;
        SegListener listener;

        SegControl(String[] labels, int selected, float textSize,
                int padV) {
            this.sel = selected;
            box = new LinearLayout(QuietRulesActivity.this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            // v1203: 分段改芯片形态（选中青绿实心
            // 白字、未选白底细边，SettingsUi.
            // paintChip），不再灰轨白片。
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(QuietRulesActivity.this);
                tv.setText(labels[i]);
                tv.setTextSize(textSize);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, dp(padV), 0, dp(padV));
                LinearLayout.LayoutParams ilp =
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1f);
                if (i > 0) {
                    ilp.leftMargin = dp(6);
                }
                tv.setLayoutParams(ilp);
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (sel != idx) {
                            sel = idx;
                            paint();
                            if (listener != null) {
                                listener.onSelect(idx);
                            }
                        }
                    }
                });
                items[i] = tv;
                box.addView(tv);
            }
            paint();
        }

        void paint() {
            for (int i = 0; i < items.length; i++) {
                SettingsUi.paintChip(
                        QuietRulesActivity.this, items[i],
                        i == sel);
            }
        }

        void setAllEnabled(boolean on) {
            for (TextView tv : items) {
                if (tv != null) {
                    tv.setEnabled(on);
                }
            }
        }
    }

    /** 开关行（预览规格：46x27 轨，开 = 青绿 + 白钮右置）。 */
    private final class SwitchRow {
        final LinearLayout row;
        final KaiSwitch track;
        boolean on;

        SwitchRow(String title, String sub, boolean initial) {
            this.on = initial;
            row = new LinearLayout(QuietRulesActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(11), 0, dp(11));
            LinearLayout texts = new LinearLayout(
                    QuietRulesActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = new TextView(QuietRulesActivity.this);
            t.setText(title);
            t.setTextSize(15);
            t.setTextColor(INK);
            t.setTypeface(t.getTypeface(), Typeface.BOLD);
            texts.addView(t);
            if (sub != null && !sub.isEmpty()) {
                TextView s = new TextView(QuietRulesActivity.this);
                s.setText(sub);
                s.setTextSize(12.5f);
                s.setTextColor(SUB);
                s.setPadding(0, dp(2), 0, 0);
                texts.addView(s);
            }
            row.addView(texts);
            // v1097: 开关收编 KaiSwitch 单一组件。
            track = new KaiSwitch(QuietRulesActivity.this);
            track.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(46), dp(27) /*v1206 A案46x27*/));
            row.addView(track);
            paint();
        }

        void setOn(boolean v) {
            on = v;
            paint();
        }

        void paint() {
            track.setOn(on);
        }
    }

    // ---- 状态 ----
    private SharedPreferences prefs;
    private ScrollView scrollView;
    private LinearLayout rootBox;

    private final Map<String, Integer> myRules = new HashMap<>();
    private final Map<String, Integer> myScene = new HashMap<>();
    private final Map<String, SegControl> ruleSegs = new HashMap<>();
    private final Map<String, SegControl> sceneSegs = new HashMap<>();
    private final Map<String, View> sceneSegRows = new HashMap<>();
    private SegControl defaultRuleSeg;
    private SegControl defaultSceneSeg;

    // v1059: 场景主卡展开三子卡——游戏/影视两颗子开关 +
    // 展开区（sceneBlock）与主卡箭头。
    private SwitchRow sceneGameRow;
    private SwitchRow sceneVideoRow;
    private LinearLayout sceneBlock;
    private TextView sceneChev;
    private TextView sceneStateVal;
    private boolean sceneOpen;
    private SwitchRow sceneHideRow;
    private SwitchRow linkRow;
    private SwitchRow burstRow;
    private SwitchRow mentionRow;

    // 临时静默
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private boolean ticking;
    private TextView silenceStateVal;
    private TextView silenceChev;
    private LinearLayout silenceBlock;
    private LinearLayout silenceBtnBox;
    private View dndHint;
    private int selectedMinutes = TempSilence.DEFAULT_MINUTES;
    private boolean silenceOpen;
    private String silenceBtnKey = "";
    private boolean silenceExitAnimPending;
    private long silenceExitAnimPendingAt;
    private final Runnable silenceExitAnimFallback = new Runnable() {
        @Override
        public void run() {
            if (!silenceExitAnimPending) {
                return;
            }
            silenceExitAnimPending = false;
            showSilenceExitAnim(0);
        }
    };
    private final BroadcastReceiver silenceFlushedReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (!silenceExitAnimPending) {
                        return;
                    }
                    if (System.currentTimeMillis()
                            - silenceExitAnimPendingAt > 3000) {
                        silenceExitAnimPending = false;
                        return;
                    }
                    silenceExitAnimPending = false;
                    ticker.removeCallbacks(silenceExitAnimFallback);
                    int n = intent.getIntExtra(
                            TempSilence.EXTRA_FLUSHED, 0);
                    showSilenceExitAnim(n);
                }
            };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refreshSilence();
            if (ticking) {
                ticker.postDelayed(this, 1000);
            }
        }
    };

    // 名单
    private static final class AppEntry {
        String pkg;
        String label;
        Drawable icon;
        boolean system;
    }

    private final List<AppEntry> allApps = new ArrayList<>();
    private final Map<String, View> rowByPkg = new HashMap<>();
    private final Map<String, View> dividerByPkg = new HashMap<>();
    private final Map<String, TextView> subByPkg = new HashMap<>();
    private final Map<String, View> badgeByPkg = new HashMap<>();
    private final Set<String> suggestBadges = new HashSet<>();
    private final Map<String, long[]> statsByPkg = new HashMap<>();
    private LinearLayout pinnedCard;
    private TextView pinnedTitle;
    private LinearLayout allCard;
    private TextView allTitle;
    private TextView countText;
    private LinearLayout emptyCard;
    private EditText searchBox;
    private boolean appsLoaded;
    private String anchorTarget;
    // v1235: 六类拆分——section=rules 只显收纳（全部应用+名单），
    // section=scene 只显场景与免打扰；无 section 原整页。
    private String section1235;
    private String pkgTarget;
    private View anchorSilence;
    private View anchorScene;
    private View anchorApps;
    private View anchorBurst;
    private View anchorMention;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyWindowStyle();
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        myRules.putAll(AppRules.readAll(this));
        myScene.putAll(SceneExceptions.readAll(this));
        TempSilence.State st = TempSilence.readState(this);
        selectedMinutes = st.minutes;
        try {
            anchorTarget = getIntent() == null ? null
                    : getIntent().getStringExtra("highlight");
            pkgTarget = getIntent() == null ? null
                    : getIntent().getStringExtra("pkg");
            section1235 = getIntent() == null ? null
                    : getIntent().getStringExtra("section");
        } catch (Throwable ignored) {
        }
        // v533 同款：静默补弹回执来自 SystemUI（跨进程），
        // 接收器须 exported——反射 3 参 registerReceiver。
        try {
            java.lang.reflect.Method m = Context.class.getMethod(
                    "registerReceiver", BroadcastReceiver.class,
                    IntentFilter.class, int.class);
            m.invoke(this, silenceFlushedReceiver,
                    new IntentFilter(NotificationService
                            .ACTION_TEMP_SILENCE_FLUSHED), 2);
        } catch (Throwable t) {
            try {
                registerReceiver(silenceFlushedReceiver,
                        new IntentFilter(NotificationService
                                .ACTION_TEMP_SILENCE_FLUSHED));
            } catch (Throwable ignored) {
            }
        }

        scrollView = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        scrollView.setPadding(0, statusBarHeight(), 0, 0);
        scrollView.setBackgroundColor(BG);
        scrollView.setFillViewport(true);
        rootBox = new LinearLayout(this);
        rootBox.setOrientation(LinearLayout.VERTICAL);
        rootBox.setPadding(dp(16), dp(14),
                dp(16), dp(28));
        scrollView.addView(rootBox);
        buildHeader();
        int defStart = rootBox.getChildCount();
        buildDefaultCard();
        int sceneStart = rootBox.getChildCount();
        buildSceneCard();
        int listStart = rootBox.getChildCount();
        buildListSection();
        buildFoot();
        // v1235: 按 section 藏另一半（构建与接线原样，
        // 只显隐；开关同键，设置页场景行与本页一致）
        if ("rules".equals(section1235)) {
            for (int i = sceneStart; i < listStart; i++) {
                rootBox.getChildAt(i)
                        .setVisibility(View.GONE);
            }
        } else if ("scene".equals(section1235)) {
            for (int i = defStart; i < sceneStart; i++) {
                rootBox.getChildAt(i)
                        .setVisibility(View.GONE);
            }
            for (int i = listStart;
                    i < rootBox.getChildCount(); i++) {
                rootBox.getChildAt(i)
                        .setVisibility(View.GONE);
            }
        }
        setContentView(scrollView);
        refreshSilence();
        refreshSceneLinkage();
        refreshGateLinkage();
        loadAppsAsync();
        // 搜索/排行榜跳入定位：等名单就绪后在
        // focusTargets 里统一处理（锚点先行也可以，
        // 但滚到名单要等行建好）。
        rootBox.post(new Runnable() {
            @Override
            public void run() {
                focusAnchorOnly();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 静默状态每秒对账（与主页卡 quietTick 同口径：
        // 只在本页可见时跑）。
        refreshSilence();
        if (!ticking) {
            ticking = true;
            ticker.postDelayed(tick, 1000);
        }
    }

    @Override
    protected void onPause() {
        ticking = false;
        ticker.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(silenceFlushedReceiver);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    // ================= 页头 =================

    private void buildHeader() {
        // v1203: 页头换 SettingsUi.header 形态
        // （36 白返回钮 + 20 标题 + 12.5 副题），
        // 原标题/副文文案保留。
        LinearLayout header = SettingsUi.header(this,
                "rules".equals(section1235) ? "收纳规则"
                        : "scene".equals(section1235)
                        ? "场景与免打扰" : "静默规则",
                "rules".equals(section1235)
                        ? "每个应用弹出 / 收纳 / 永不弹"
                        : "scene".equals(section1235)
                        ? "专注时谁能突破"
                        : "场景（含免打扰） · 应用名单，都在这一页管完");
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(14);
        header.setLayoutParams(hlp);
        rootBox.addView(header);
    }

    // ================= 全部应用默认卡 =================

    private void buildDefaultCard() {
        rootBox.addView(sectionTitle("全部应用（全局默认）"));
        LinearLayout card = whiteCard(16);
        TextView name = new TextView(this);
        name.setText("全部应用");
        name.setTextSize(15);
        name.setTextColor(INK);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        card.addView(name);
        TextView sub = new TextView(this);
        sub.setText("全局默认 · 单独设过的应用不跟这一行");
        sub.setTextSize(12.5f);
        sub.setTextColor(SUB);
        sub.setPadding(0, dp(2), 0, dp(10));
        card.addView(sub);
        int defMode = defaultRuleMode();
        int defSel = 0;
        for (int i = 0; i < RULE_MODES.length; i++) {
            if (RULE_MODES[i] == defMode) {
                defSel = i;
            }
        }
        defaultRuleSeg = new SegControl(RULE_LABELS_DEFAULT,
                defSel, 13f, 9);
        defaultRuleSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                setRuleMode(AppRules.KEY_DEFAULT,
                        RULE_MODES[idx]);
            }
        };
        card.addView(defaultRuleSeg.box);
        Integer curScene = myScene.get(SceneExceptions.KEY_DEFAULT);
        int sceneSel = (curScene != null
                && curScene == SceneExceptions.BREAK) ? 1 : 0;
        View sceneRow = segRow("场景里", SCENE_LABELS, sceneSel,
                new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        setSceneMode(SceneExceptions.KEY_DEFAULT,
                                SCENE_MODES[idx]);
                    }
                });
        defaultSceneSeg = lastSeg;
        sceneSegs.put(SceneExceptions.KEY_DEFAULT, defaultSceneSeg);
        sceneSegRows.put(SceneExceptions.KEY_DEFAULT, sceneRow);
        card.addView(sceneRow);
        rootBox.addView(card);
        TextView note = new TextView(this);
        note.setText("原来这一行的「平时」档在静默规则卡首、"
                + "「场景里」档在名单展开区首行，是被拆开的两"
                + "半；合并后归到同一张卡里，一眼看全。");
        note.setTextSize(11.5f);
        note.setTextColor(FAINT);
        note.setLineSpacing(0, 1.6f);
        note.setPadding(dp(4), 0, dp(4), dp(14));
        rootBox.addView(note);
    }

    // ================= 场景卡 =================

    /** v1059: 场景主卡重构（wei 定案）——「场景模式」由
     * 一行开关改为可展开主卡，展开后三张子卡：游戏模式
     * / 影视模式（两个独立开关、默认都开、突破名单共用
     * 一份）/ 免打扰模式（原临时静默整套搬入，本页原位
     * 置的独立一节撤销）；场景中隐藏呼吸灯留在主卡内
     * （展开区尾）。老「场景模式」开关（sceneMode 键）
     * 降为派生总闸：存量值播种两个子开关（见
     * sceneSubOn），FeatureFlags 侧同口径维护。 */
    private void buildSceneCard() {
        rootBox.addView(sectionTitle("场景"));
        LinearLayout card = whiteCard(6);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(11), 0, dp(11));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText("场景模式");
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText("游戏、影视、免打扰，三个模式都在这张卡里");
        s.setTextSize(12.5f);
        s.setTextColor(SUB);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        bar.addView(texts);
        // v1203: 卡头右侧状态摘要（真实开关态，
        // refreshSceneState 维护）。
        sceneStateVal = new TextView(this);
        sceneStateVal.setTextSize(12.5f);
        sceneStateVal.setTextColor(SUB);
        bar.addView(sceneStateVal);
        sceneChev = new TextView(this);
        sceneChev.setText("›");
        sceneChev.setTextSize(20);
        sceneChev.setTextColor(FAINT);
        sceneChev.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams chLp = new LinearLayout
                .LayoutParams(dp(24), dp(24));
        chLp.leftMargin = dp(6);
        sceneChev.setLayoutParams(chLp);
        sceneChev.setPivotX(dp(12));
        sceneChev.setPivotY(dp(12));
        sceneChev.setRotation(90);
        bar.addView(sceneChev);
        bar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setSceneExpanded(!sceneOpen);
            }
        });
        anchorScene = bar;
        card.addView(bar);

        sceneBlock = new LinearLayout(this);
        sceneBlock.setOrientation(LinearLayout.VERTICAL);
        sceneBlock.setVisibility(View.GONE);

        // ---- 子卡 1：游戏模式 ----
        LinearLayout gamePanel = subPanel();
        sceneGameRow = new SwitchRow("游戏模式",
                "游戏全屏时，通知先排队（突破名单与影视共用）",
                sceneSubOn("sceneGame"));
        sceneGameRow.row.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean now = toggleSceneSub(
                                "sceneGame");
                        sceneGameRow.setOn(now);
                        refreshSceneLinkage();
                        // 拨到开播该模式自己的全屏回执
                        // 动画（v1059 按模式选款）。
                        if (now) {
                            showSceneStartAnim(
                                    ImmersiveSceneGuard
                                            .KIND_GAME);
                        }
                    }
                });
        gamePanel.addView(sceneGameRow.row);
        sceneBlock.addView(gamePanel);

        // ---- 子卡 2：影视模式 ----
        LinearLayout videoPanel = subPanel();
        sceneVideoRow = new SwitchRow("影视模式",
                "视频全屏时，通知先排队（突破名单与游戏共用）",
                sceneSubOn("sceneVideo"));
        sceneVideoRow.row.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean now = toggleSceneSub(
                                "sceneVideo");
                        sceneVideoRow.setOn(now);
                        refreshSceneLinkage();
                        if (now) {
                            showSceneStartAnim(
                                    ImmersiveSceneGuard
                                            .KIND_VIDEO);
                        }
                    }
                });
        videoPanel.addView(sceneVideoRow.row);
        sceneBlock.addView(videoPanel);

        // ---- 子卡 3：免打扰模式（原临时静默整套） ----
        sceneBlock.addView(buildDndSubCard());

        // ---- 主卡内尾行：场景中隐藏呼吸灯 ----
        sceneBlock.addView(hairline());
        sceneHideRow = new SwitchRow("场景中隐藏呼吸灯",
                "进游戏、视频全屏时，把呼吸灯也藏起来",
                isOn("sceneHideDot", false));
        sceneHideRow.row.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean now = toggleFeature(
                                "sceneHideDot", false);
                        sceneHideRow.setOn(now);
                    }
                });
        sceneBlock.addView(sceneHideRow.row);
        card.addView(sceneBlock);
        rootBox.addView(card);
        // v1203: 折叠状态落 uistate 小账记住
        // （默认收起，同旧版）；锚点强制展开
        // 走不落盘的重载，优先于记忆。
        setSilenceExpanded(SettingsUi.foldGet(this,
                "quiet_silence", false), false);
        setSceneExpanded(SettingsUi.foldGet(this,
                "quiet_scene", false), false);
        refreshSceneState();
    }

    /** v1203: 场景卡头右侧状态摘要——游戏/影视
     *  子开关现值 + 免打扰是否在跑，均为真实值。 */
    private void refreshSceneState() {
        if (sceneStateVal == null || prefs == null) {
            return;
        }
        boolean dnd = TempSilence.readState(this).active();
        sceneStateVal.setText("游戏"
                + (sceneSubOn("sceneGame") ? "开" : "关")
                + "·影视"
                + (sceneSubOn("sceneVideo") ? "开" : "关")
                + "·免打扰" + (dnd ? "中" : "关"));
    }

    private void setSceneExpanded(boolean open) {
        setSceneExpanded(open, true);
    }

    private void setSceneExpanded(boolean open,
            boolean persist) {
        sceneOpen = open;
        if (persist) {
            SettingsUi.foldPut(this, "quiet_scene", open);
        }
        if (sceneBlock != null) {
            sceneBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        if (sceneChev != null) {
            sceneChev.setRotation(open ? -90 : 90);
        }
    }

    /** v1059: 子开关现值——新键有存量按存量，无存量以老
     * 「场景模式」开关的存量值播种（老开→开、老关→关），
     * 再无存量默认开（wei 定默认都开启）。 */
    private boolean sceneSubOn(String key) {
        if (prefs.contains(key)) {
            return prefs.getBoolean(key, true);
        }
        return isOn("sceneMode", true);
    }

    /** v1059: 子开关拨动——与 toggleFeature 同路（prefs
     * commit + SettingsStore.saveAll + FEATURE_TOGGLE
     * 广播），只是现值按 sceneSubOn 的播种口径取。 */
    private boolean toggleSceneSub(String key) {
        boolean now = !sceneSubOn(key);
        prefs.edit().putBoolean(key, now).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", key);
        i.putExtra("enabled", now);
        sendBroadcast(i);
        return now;
    }

    /** v1059: 主卡内的子卡面板（浅灰圆角，与白色主卡
     * 分层）。 */
    private LinearLayout subPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(rounded(Color.rgb(241, 244, 246),
                dp(16)));
        p.setPadding(dp(14), dp(2), dp(14), dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        p.setLayoutParams(lp);
        return p;
    }

    // ================= 免打扰子卡（原临时静默卡） =================

    /** v1059: 原独立「临时静默」卡整套搬进场景主卡作第
     * 三张子卡，并改名「免打扰模式」（wei 定）。控件与
     * 逻辑一行未动：菜单栏（状态值 + 展开）/ 时长单选 /
     * 勿扰联动 / 授权提示，仍走 TempSilence 同一套。 */
    private LinearLayout buildDndSubCard() {
        LinearLayout card = subPanel();
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(11), 0, dp(11));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        // v1059: 改名「免打扰模式」（wei 定，仅 UI 文案）。
        t.setText("免打扰模式");
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText("开会、午睡时用 · 到点自动恢复，结束时按顺序补弹");
        s.setTextSize(12.5f);
        s.setTextColor(SUB);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        bar.addView(texts);
        silenceStateVal = new TextView(this);
        silenceStateVal.setText("未开启");
        silenceStateVal.setTextSize(13);
        silenceStateVal.setTextColor(SUB);
        bar.addView(silenceStateVal);
        silenceChev = new TextView(this);
        silenceChev.setText("›");
        silenceChev.setTextSize(20);
        silenceChev.setTextColor(FAINT);
        silenceChev.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams chLp = new LinearLayout
                .LayoutParams(dp(24), dp(24));
        chLp.leftMargin = dp(6);
        silenceChev.setLayoutParams(chLp);
        silenceChev.setPivotX(dp(12));
        silenceChev.setPivotY(dp(12));
        silenceChev.setRotation(90);
        bar.addView(silenceChev);
        bar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setSilenceExpanded(!silenceOpen);
            }
        });
        anchorSilence = bar;
        card.addView(bar);

        silenceBlock = new LinearLayout(this);
        silenceBlock.setOrientation(LinearLayout.VERTICAL);
        silenceBlock.setVisibility(View.GONE);
        silenceBtnBox = new LinearLayout(this);
        silenceBtnBox.setOrientation(LinearLayout.HORIZONTAL);
        silenceBtnBox.setPadding(0, dp(2), 0, dp(12));
        silenceBlock.addView(silenceBtnBox);
        silenceBlock.addView(hairline());
        linkRow = new SwitchRow("与系统勿扰联动",
                "开静默 → 勿扰同步开；勿扰被打开 → 气泡自动排队",
                TempSilence.readState(this).linkDnd);
        linkRow.row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                linkRow.setOn(!linkRow.on);
                persistSilenceSettings();
                refreshSilence();
            }
        });
        silenceBlock.addView(linkRow.row);
        // 勿扰授权提示（与主页卡同文案同按钮）。
        dndHint = buildDndHint();
        silenceBlock.addView(dndHint);
        card.addView(silenceBlock);
        return card;
    }

    private View buildDndHint() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(Color.rgb(254, 242, 242),
                dp(14)));
        box.setPadding(dp(12), dp(10), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(8);
        box.setLayoutParams(lp);
        TextView text = new TextView(this);
        text.setText("还没有「勿扰访问」权限：开静默时没法同步"
                + "打开系统勿扰（气泡静默本身不受影响）。");
        text.setTextSize(12);
        text.setLineSpacing(0, 1.5f);
        text.setTextColor(Color.rgb(153, 27, 27));
        box.addView(text);
        TextView btn = new TextView(this);
        btn.setText("去授权");
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(13);
        btn.setTextColor(TEAL);
        btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
        btn.setPadding(0, dp(8), 0, 0);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings
                            .ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                } catch (Throwable ignored) {
                }
            }
        });
        box.addView(btn);
        return box;
    }

    private void setSilenceExpanded(boolean open) {
        setSilenceExpanded(open, true);
    }

    private void setSilenceExpanded(boolean open,
            boolean persist) {
        silenceOpen = open;
        if (persist) {
            SettingsUi.foldPut(this, "quiet_silence",
                    open);
        }
        if (silenceBlock != null) {
            silenceBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        if (silenceChev != null) {
            // 收起朝下（可展开）、展开朝上（可收起）。
            silenceChev.setRotation(open ? -90 : 90);
        }
        if (open) {
            buildSilenceButtons();
        }
    }

    /** 时长单选行（v908 口径：选中态只从 TempSilence
     *  实际状态推导——未开启只亮「关闭」，静默中只亮
     *  正在跑的那档）。点时长 = 开启/重启并收起；点
     *  「关闭」= 提前取消并收起。 */
    private void buildSilenceButtons() {
        if (silenceBtnBox == null) {
            return;
        }
        TempSilence.State s = TempSilence.readState(this);
        boolean active = s.active();
        String key = active + "|" + (active ? s.minutes : 0);
        if (key.equals(silenceBtnKey)
                && silenceBtnBox.getChildCount() > 0) {
            return;
        }
        silenceBtnKey = key;
        silenceBtnBox.removeAllViews();
        TextView off = silenceButton("关闭", !active,
                active ? new Runnable() {
                    @Override
                    public void run() {
                        cancelSilence();
                    }
                } : null);
        silenceBtnBox.addView(off);
        int[] durations = {30, 60, 120, 240};
        for (int i = 0; i < durations.length; i++) {
            final int min = durations[i];
            boolean sel = active && min == s.minutes;
            TextView chip = silenceButton(
                    formatDuration(min), sel,
                    new Runnable() {
                        @Override
                        public void run() {
                            startSilence(min);
                        }
                    });
            LinearLayout.LayoutParams p =
                    (LinearLayout.LayoutParams)
                            chip.getLayoutParams();
            p.leftMargin = dp(8);
            chip.setLayoutParams(p);
            silenceBtnBox.addView(chip);
        }
    }

    private TextView silenceButton(String label, boolean sel,
            final Runnable action) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setGravity(Gravity.CENTER);
        chip.setTextSize(13);
        // v1203: 时长芯片同预览芯片形态（选中
        // 青绿实心白字、未选白底细边）。
        SettingsUi.paintChip(this, chip, sel);
        chip.setPadding(0, dp(9), 0, dp(9));
        chip.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
        }
        return chip;
    }

    private void startSilence(int minutes) {
        selectedMinutes = minutes;
        persistSilenceSettings();
        silenceExitAnimPending = false;
        ticker.removeCallbacks(silenceExitAnimFallback);
        TempSilence.start(this, minutes);
        TempSilence.State now = TempSilence.readState(this);
        if (now.active()) {
            showSilenceStartAnim(now.until);
        }
        if (now.linkDnd && !policyGranted()) {
            Toast.makeText(this,
                    "已静默；勿扰没同步开（还没授权，"
                            + "见下方提示）",
                    Toast.LENGTH_LONG).show();
        }
        setSilenceExpanded(false);
        refreshSilence();
    }

    private void cancelSilence() {
        silenceExitAnimPending = true;
        silenceExitAnimPendingAt = System.currentTimeMillis();
        ticker.removeCallbacks(silenceExitAnimFallback);
        ticker.postDelayed(silenceExitAnimFallback, 1500);
        TempSilence.end(this, "cancel");
        setSilenceExpanded(false);
        refreshSilence();
    }

    private void persistSilenceSettings() {
        // 来电已全面走系统原生：callBreak 恒传 true
        // （与主页卡 persistQuietSettings 同口径）。
        TempSilence.updateSettings(this, selectedMinutes,
                linkRow != null && linkRow.on, true);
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

    private void refreshSilence() {
        if (silenceStateVal == null) {
            return;
        }
        // 与主页卡 refreshQuietSilence 同语义：先对账。
        TempSilence.onInterruptionFilterChanged(this);
        TempSilence.State s = TempSilence.readState(this);
        if (s.until != 0 && !s.active()) {
            TempSilence.end(this, "expired");
            s = TempSilence.readState(this);
        }
        boolean active = s.active();
        if (active) {
            long remainMs = s.until - System.currentTimeMillis();
            long remainMin = Math.max(1,
                    (remainMs + 59999) / 60000);
            silenceStateVal.setText("剩 " + remainMin + " 分钟");
        } else {
            silenceStateVal.setText("未开启");
        }
        if (dndHint != null) {
            dndHint.setVisibility(s.linkDnd && !policyGranted()
                    ? View.VISIBLE : View.GONE);
        }
        if (linkRow != null) {
            linkRow.setOn(s.linkDnd);
        }
        if (selectedMinutes != s.minutes) {
            selectedMinutes = s.minutes;
        }
        refreshSceneState();
        if (silenceOpen) {
            buildSilenceButtons();
        } else {
            // 收起时也让签名失效，下次展开按现状态重建。
            silenceBtnKey = "";
        }
    }

    private static String formatDuration(int minutes) {
        if (minutes < 60) {
            return minutes + " 分钟";
        }
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " 小时" : h + " 小时 " + m + " 分";
    }

    // ================= 应用名单 =================

    private void buildListSection() {
        rootBox.addView(sectionTitle("应用名单"));
        // v1203: 搜索框换 styledInput（白底圆角
        // 12 + LINE 描边）。
        searchBox = SettingsUi.styledInput(this,
                "搜索应用（没设过的默认跟随、场景里排队）");
        searchBox.setSingleLine(true);
        LinearLayout.LayoutParams seLp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        seLp.bottomMargin = dp(14);
        searchBox.setLayoutParams(seLp);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a,
                    int b, int c) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        anchorApps = searchBox;
        rootBox.addView(searchBox);

        pinnedTitle = sectionTitle("已单独设置 · 0");
        rootBox.addView(pinnedTitle);
        pinnedCard = whiteCard(6);
        rootBox.addView(pinnedCard);

        allTitle = sectionTitle("全部应用");
        rootBox.addView(allTitle);
        allCard = whiteCard(6);
        rootBox.addView(allCard);
        TextView loading = new TextView(this);
        loading.setText("正在读取应用列表…");
        loading.setTextSize(13);
        loading.setTextColor(FAINT);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(0, dp(16), 0, dp(16));
        allCard.addView(loading);
        allCard.setTag(loading);

        emptyCard = whiteCard(6);
        TextView eb = new TextView(this);
        eb.setText("没有匹配的应用");
        eb.setTextSize(14);
        eb.setTextColor(SUB);
        eb.setTypeface(eb.getTypeface(), Typeface.BOLD);
        eb.setGravity(Gravity.CENTER);
        emptyCard.addView(eb);
        TextView es = new TextView(this);
        es.setText("换个名字或包名再搜搜");
        es.setTextSize(11.5f);
        es.setTextColor(FAINT);
        es.setGravity(Gravity.CENTER);
        es.setPadding(0, dp(5), 0, dp(4));
        emptyCard.addView(es);
        emptyCard.setVisibility(View.GONE);
        rootBox.addView(emptyCard);
    }

    /** 名单卡尾的两颗突破开关在 buildListTail 里挂进
     *  全部应用卡（计数行之后），名单加载完才建——行
     *  随卡常驻，不随筛选动。 */
    private void buildListTail() {
        countText = new TextView(this);
        countText.setTextSize(12);
        countText.setTextColor(FAINT);
        countText.setPadding(0, dp(11), 0, dp(2));
        allCard.addView(countText);
        allCard.addView(hairline());
        final boolean master = isOn("notif", true);
        burstRow = new SwitchRow("连发突破",
                "同一人连发 3 条，第 3 条突破排队",
                isOn("burstBreak", true));
        burstRow.row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isOn("notif", true)) {
                    return;
                }
                burstRow.setOn(toggleFeature("burstBreak", true));
            }
        });
        anchorBurst = burstRow.row;
        allCard.addView(burstRow.row);
        mentionRow = new SwitchRow("@我突破",
                "群聊里被 @ 时突破排队",
                isOn("mentionBreak", true));
        mentionRow.row.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (!isOn("notif", true)) {
                            return;
                        }
                        mentionRow.setOn(toggleFeature(
                                "mentionBreak", true));
                    }
                });
        anchorMention = mentionRow.row;
        allCard.addView(mentionRow.row);
        if (!master) {
            burstRow.row.setAlpha(0.5f);
            mentionRow.row.setAlpha(0.5f);
        }
    }

    private void buildFoot() {
        TextView foot = new TextView(this);
        foot.setText("判定顺序：先看应用名单（永不弹一票否决）"
                + "→ 再看场景（不在突破名单就排队）→ 最后免打"
                + "扰模式（开启时一律排队、到点补弹）。口径：永"
                + "不弹 = 通知不进气泡（通知栏照常）· 收纳 = "
                + "不弹胶囊、自动收进面板 · 跟随 = 按「全部应"
                + "用」默认行走。翻面规则不变：「全部应用」设"
                + "成收纳，单个应用的中间档变「弹出」；设成永"
                + "不弹，第三档变「弹出」——点它可让这个应用"
                + "照常弹。所有改动即时保存生效，不用重启。");
        foot.setTextSize(12);
        foot.setTextColor(FAINT);
        foot.setLineSpacing(0, 1.7f);
        foot.setPadding(dp(6), dp(4), dp(6), 0);
        rootBox.addView(foot);
    }

    // ================= 名单数据与行 =================

    private void loadAppsAsync() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<AppEntry> apps = loadApps();
                // 近 7 天态度账（与收纳建议/排行榜同源）：
                // 到达 + 点开，喂每行小字与建议角标判定。
                final Map<String, long[]> stats =
                        new HashMap<>();
                try {
                    String[] days = new String[7];
                    PowerStats.Snapshot[] snaps =
                            PowerStats.readLast7Days(days);
                    for (PowerStats.Snapshot sn : snaps) {
                        if (sn == null) {
                            continue;
                        }
                        for (Map.Entry<String, Long> e
                                : sn.apps.entrySet()) {
                            long[] v = stats.get(e.getKey());
                            if (v == null) {
                                v = new long[2];
                                stats.put(e.getKey(), v);
                            }
                            v[0] += e.getValue();
                        }
                        for (Map.Entry<String, Long> e
                                : sn.appOpened.entrySet()) {
                            long[] v = stats.get(e.getKey());
                            if (v == null) {
                                v = new long[2];
                                stats.put(e.getKey(), v);
                            }
                            v[1] += e.getValue();
                        }
                    }
                } catch (Throwable ignored) {
                }
                // 建议收纳候选（StoreSuggest 按日缓存评估，
                // 与面板/旧规则页同口径）。
                final Set<String> badges = new HashSet<>();
                try {
                    badges.addAll(StoreSuggest.candidates(
                            new StoreSuggest.ModeLookup() {
                                @Override
                                public int modeFor(String p) {
                                    Integer v = myRules.get(p);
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
                    StoreSuggest.State st =
                            StoreSuggest.readState();
                    badges.removeAll(st.asked);
                    badges.removeAll(st.ban);
                } catch (Throwable ignored) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        statsByPkg.putAll(stats);
                        suggestBadges.addAll(badges);
                        Object loading = allCard.getTag();
                        if (loading instanceof View) {
                            allCard.removeView((View) loading);
                            allCard.setTag(null);
                        }
                        allApps.addAll(apps);
                        for (AppEntry e : apps) {
                            View row = buildAppRow(e);
                            rowByPkg.put(e.pkg, row);
                        }
                        appsLoaded = true;
                        buildListTail();
                        arrangeSections();
                        applyFilter();
                        refreshSceneLinkage();
                        focusTargets();
                    }
                });
            }
        }).start();
    }

    /** 全部已安装应用（用户 + 系统，同旧两页）：已设
     *  过名单的排前面，再用户应用、系统应用，组内按
     *  名称。 */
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
                e.system = (ai.flags
                        & (ApplicationInfo.FLAG_SYSTEM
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
                return isPinned(e.pkg) ? 0 : (e.system ? 2 : 1);
            }
        });
        return apps;
    }

    /** 已单独设置口径（与主页卡 recomputeQuietPinned
     *  同款）：设过平时档或场景档、场景里实际突破、
     *  以及微信/QQ 常驻。 */
    private boolean isPinned(String pkg) {
        if (myRules.containsKey(pkg)
                || myScene.containsKey(pkg)) {
            return true;
        }
        if (SceneExceptions.effective(myScene, pkg)
                == SceneExceptions.BREAK) {
            return true;
        }
        return "com.tencent.mm".equals(pkg)
                || "com.tencent.mobileqq".equals(pkg);
    }

    private View buildAppRow(final AppEntry e) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(13), 0, dp(13));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (e.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(e.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(34), dp(34)));
            head.addView(iv);
        } else {
            TextView tv = new TextView(this);
            tv.setText(e.label.isEmpty() ? "?"
                    : e.label.substring(0, 1));
            tv.setTextSize(15);
            tv.setTextColor(TEAL);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(34), dp(34)));
            head.addView(tv);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout
                .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(12);
        texts.setLayoutParams(tlp);
        LinearLayout nameLine = new LinearLayout(this);
        nameLine.setOrientation(LinearLayout.HORIZONTAL);
        nameLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(e.label);
        name.setTextSize(15);
        name.setTextColor(INK);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameLine.addView(name);
        TextView badge = new TextView(this);
        badge.setText("建议收纳");
        badge.setTextSize(10.5f);
        badge.setTextColor(TEAL);
        badge.setTypeface(badge.getTypeface(), Typeface.BOLD);
        badge.setSingleLine(true);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(TEAL_BG);
        bbg.setStroke(dp(1), TEAL_BORDER);
        bbg.setCornerRadius(dp(99));
        badge.setBackground(bbg);
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams blp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        badge.setLayoutParams(blp);
        badge.setVisibility(suggestBadges.contains(e.pkg)
                ? View.VISIBLE : View.GONE);
        badgeByPkg.put(e.pkg, badge);
        nameLine.addView(badge);
        texts.addView(nameLine);
        TextView sub = new TextView(this);
        sub.setText(subTextFor(e));
        sub.setTextSize(12.5f);
        sub.setTextColor(SUB);
        sub.setPadding(0, dp(2), 0, 0);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subByPkg.put(e.pkg, sub);
        texts.addView(sub);
        head.addView(texts);
        box.addView(head);

        Integer curRule = myRules.get(e.pkg);
        int ruleMode = curRule == null
                ? AppRules.DEFAULT : curRule;
        String[] ruleLabels = RULE_LABELS.clone();
        ruleLabels[1] = middleRuleLabel(ruleMode);
        ruleLabels[2] = thirdRuleLabel(ruleMode);
        View ruleRow = segRow("平时", ruleLabels,
                ruleSel(ruleMode), new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        if (idx == 1) {
                            // 中间档写「与当前默认相反的
                            // 例外值」（与主页卡同口径）。
                            setRuleMode(e.pkg,
                                    defaultRuleMode()
                                            == AppRules.EDGE
                                            ? AppRules.POP
                                            : AppRules.EDGE);
                        } else if (idx == 2
                                && defaultRuleMode()
                                        == AppRules.NEVER
                                && ruleModeOf(e.pkg)
                                        != AppRules.NEVER) {
                            setRuleMode(e.pkg, AppRules.POP);
                        } else {
                            setRuleMode(e.pkg, RULE_MODES[idx]);
                        }
                    }
                });
        ruleSegs.put(e.pkg, lastSeg);
        box.addView(ruleRow);
        int sceneMode = SceneExceptions.effective(myScene, e.pkg);
        int sceneSel = sceneMode == SceneExceptions.BREAK ? 1 : 0;
        View sceneRow = segRow("场景里", SCENE_LABELS, sceneSel,
                new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        setSceneMode(e.pkg, SCENE_MODES[idx]);
                    }
                });
        sceneSegs.put(e.pkg, lastSeg);
        sceneSegRows.put(e.pkg, sceneRow);
        box.addView(sceneRow);
        // 行间发丝线：作为行的最后一个子视图随行搬
        // 家，可见性由 updateDividers 按卡内位置统一
        // 刷（卡内最后一行不挂线）。
        View divider = hairline();
        LinearLayout.LayoutParams dlp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        1);
        dlp.topMargin = dp(13);
        dlp.bottomMargin = -dp(13);
        divider.setLayoutParams(dlp);
        dividerByPkg.put(e.pkg, divider);
        box.addView(divider);
        box.setTag(e);
        return box;
    }

    private String subTextFor(AppEntry e) {
        long[] v = statsByPkg.get(e.pkg);
        if (v != null && v[0] > 0) {
            long pct = v[0] > 0 ? (v[1] * 100 / v[0]) : 0;
            return "近 7 天 " + v[0] + " 条 · 点开 " + pct + "%"
                    + (e.system ? " · 系统" : "");
        }
        return e.pkg + (e.system ? " · 系统" : "");
    }

    /** segRow 建好后经此字段带出刚建的 SegControl。 */
    private SegControl lastSeg;

    private View segRow(String label, String[] labels, int sel,
            SegListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(9);
        row.setLayoutParams(rlp);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(11.5f);
        lab.setTextColor(SUB);
        lab.setLayoutParams(new LinearLayout.LayoutParams(
                dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(lab);
        SegControl seg = new SegControl(labels, sel, 11.5f, 5);
        seg.box.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.listener = listener;
        lastSeg = seg;
        row.addView(seg.box);
        return row;
    }

    private View tailHairline;

    /** 把行按已单独设置 / 全部应用重新分卡（行视图建
     *  一次、只搬家），并刷分段标题数与计数行。名单
     *  卡尾（计数行 / 发丝线 / 突破两行）不是应用行：
     *  先整段摘下、搬完行再挂回全部应用卡末尾。 */
    private void arrangeSections() {
        if (!appsLoaded) {
            return;
        }
        detachTail();
        int pinned = 0;
        for (AppEntry e : allApps) {
            View row = rowByPkg.get(e.pkg);
            if (row == null) {
                continue;
            }
            ViewGroup parent = (ViewGroup) row.getParent();
            boolean toPinned = isPinned(e.pkg);
            LinearLayout dest = toPinned ? pinnedCard : allCard;
            if (parent != dest) {
                if (parent != null) {
                    parent.removeView(row);
                }
                dest.addView(row);
            }
            if (toPinned) {
                pinned++;
            }
        }
        reattachTail();
        pinnedTitle.setText("已单独设置 · " + pinned);
        refreshCountLine(pinned);
        updateDividers();
    }

    private void detachTail() {
        if (countText != null
                && countText.getParent() == allCard) {
            allCard.removeView(countText);
        }
        if (tailHairline != null
                && tailHairline.getParent() == allCard) {
            allCard.removeView(tailHairline);
        }
        if (burstRow != null
                && burstRow.row.getParent() == allCard) {
            allCard.removeView(burstRow.row);
        }
        if (mentionRow != null
                && mentionRow.row.getParent() == allCard) {
            allCard.removeView(mentionRow.row);
        }
    }

    private void reattachTail() {
        if (countText == null) {
            return;
        }
        if (tailHairline == null) {
            tailHairline = hairline();
        }
        allCard.addView(countText);
        allCard.addView(tailHairline);
        if (burstRow != null) {
            allCard.addView(burstRow.row);
        }
        if (mentionRow != null) {
            allCard.addView(mentionRow.row);
        }
    }

    /** 行间发丝线收尾：每张卡里最后一个可见行的线
     *  藏掉，其余可见行挂线（筛选后同理）。 */
    private void updateDividers() {
        updateCardDividers(pinnedCard);
        updateCardDividers(allCard);
    }

    private void updateCardDividers(LinearLayout card) {
        View lastVisible = null;
        for (int i = 0; i < card.getChildCount(); i++) {
            View child = card.getChildAt(i);
            Object tag = child.getTag();
            if (tag instanceof AppEntry
                    && child.getVisibility() == View.VISIBLE) {
                lastVisible = child;
            }
        }
        for (int i = 0; i < card.getChildCount(); i++) {
            View child = card.getChildAt(i);
            Object tag = child.getTag();
            if (!(tag instanceof AppEntry)) {
                continue;
            }
            View divider = dividerByPkg.get(
                    ((AppEntry) tag).pkg);
            if (divider != null) {
                divider.setVisibility(child == lastVisible
                        || child.getVisibility() != View.VISIBLE
                        ? View.GONE : View.VISIBLE);
            }
        }
    }

    private void refreshCountLine(int pinned) {
        if (countText == null) {
            return;
        }
        int breaks = 0;
        for (AppEntry e : allApps) {
            if (SceneExceptions.effective(myScene, e.pkg)
                    == SceneExceptions.BREAK) {
                breaks++;
            }
        }
        int ruleCount = 0;
        for (String k : myRules.keySet()) {
            if (!AppRules.KEY_DEFAULT.equals(k)) {
                ruleCount++;
            }
        }
        countText.setText("已单独设置 " + ruleCount
                + " 个应用的平时待遇 · 场景里突破 " + breaks
                + " 个，其余排队、退出场景补弹");
    }

    private void applyFilter() {
        if (!appsLoaded) {
            return;
        }
        String q = searchBox == null
                || searchBox.getText() == null ? ""
                : searchBox.getText().toString().trim()
                        .toLowerCase(Locale.ROOT);
        int visiblePinned = 0;
        int visibleAll = 0;
        for (AppEntry e : allApps) {
            View row = rowByPkg.get(e.pkg);
            if (row == null) {
                continue;
            }
            boolean show = q.isEmpty()
                    || (e.label + "\n" + e.pkg)
                            .toLowerCase(Locale.ROOT)
                            .contains(q);
            row.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                if (isPinned(e.pkg)) {
                    visiblePinned++;
                } else {
                    visibleAll++;
                }
            }
        }
        boolean any = visiblePinned + visibleAll > 0;
        pinnedTitle.setVisibility(visiblePinned > 0
                ? View.VISIBLE : View.GONE);
        pinnedCard.setVisibility(visiblePinned > 0
                ? View.VISIBLE : View.GONE);
        allTitle.setVisibility(visibleAll > 0 || !any
                ? View.VISIBLE : View.GONE);
        allCard.setVisibility(visibleAll > 0 || !any
                ? View.VISIBLE : View.GONE);
        emptyCard.setVisibility(any ? View.GONE : View.VISIBLE);
        if (!any) {
            // 空态时把全部应用卡藏掉（里面只剩计数/开关
            // 尾巴，不该在空态里露）。
            allTitle.setVisibility(View.GONE);
            allCard.setVisibility(View.GONE);
        }
        updateDividers();
    }

    // ================= 规则读写（与主页卡同口径） =================

    private void setRuleMode(String pkg, int mode) {
        if (mode == AppRules.DEFAULT) {
            myRules.remove(pkg);
        } else {
            myRules.put(pkg, mode);
        }
        AppRules.setRule(this, pkg, mode);
        refreshRuleSegs();
        // v1025 同口径：角标应用改成收纳 = 建议达成，
        // 摘角标并落已提；改成永不弹 = 建议不再成立，
        // 只摘角标。
        if (!AppRules.KEY_DEFAULT.equals(pkg)
                && mode != AppRules.DEFAULT) {
            View badge = badgeByPkg.get(pkg);
            if (badge != null) {
                badge.setVisibility(View.GONE);
            }
            boolean wasBadge = suggestBadges.remove(pkg);
            if (mode == AppRules.EDGE && wasBadge) {
                StoreSuggest.markAsked(this, pkg);
            }
        }
        arrangeSections();
        applyFilter();
    }

    private void setSceneMode(String pkg, int mode) {
        myScene.put(pkg, mode);
        SceneExceptions.setMode(this, pkg, mode);
        SegControl seg = sceneSegs.get(pkg);
        if (seg != null) {
            seg.sel = mode == SceneExceptions.BREAK ? 1 : 0;
            seg.paint();
        }
        arrangeSections();
        applyFilter();
    }

    private int defaultRuleMode() {
        Integer d = myRules.get(AppRules.KEY_DEFAULT);
        return d == null ? AppRules.DEFAULT : d;
    }

    private int ruleModeOf(String pkg) {
        Integer cur = myRules.get(pkg);
        return cur == null ? AppRules.DEFAULT : cur;
    }

    private int popSlot() {
        return defaultRuleMode() == AppRules.NEVER ? 2 : 1;
    }

    private String middleRuleLabel(int storedMode) {
        if (storedMode == AppRules.EDGE) {
            return "收纳";
        }
        if (storedMode == AppRules.POP && popSlot() == 1) {
            return "弹出";
        }
        return defaultRuleMode() == AppRules.EDGE
                ? "弹出" : "收纳";
    }

    private String thirdRuleLabel(int storedMode) {
        if (storedMode == AppRules.NEVER) {
            return "永不弹";
        }
        if (storedMode == AppRules.POP && popSlot() == 2) {
            return "弹出";
        }
        return defaultRuleMode() == AppRules.NEVER
                ? "弹出" : "永不弹";
    }

    private int ruleSel(int storedMode) {
        if (storedMode == AppRules.NEVER) {
            return 2;
        }
        if (storedMode == AppRules.EDGE) {
            return 1;
        }
        if (storedMode == AppRules.POP) {
            return popSlot();
        }
        return 0;
    }

    /** 默认档或任一行改档后，全表「平时」分段按各自
     *  存量重算文字与选中态（翻面联动，与主页卡
     *  refreshQuietRuleSegs 同款）。 */
    private void refreshRuleSegs() {
        for (Map.Entry<String, SegControl> en
                : ruleSegs.entrySet()) {
            SegControl seg = en.getValue();
            if (seg == null) {
                continue;
            }
            Integer cur = myRules.get(en.getKey());
            int mode = cur == null
                    ? AppRules.DEFAULT : cur;
            seg.items[1].setText(middleRuleLabel(mode));
            seg.items[2].setText(thirdRuleLabel(mode));
            seg.sel = ruleSel(mode);
            seg.paint();
        }
        if (defaultRuleSeg != null) {
            int dMode = defaultRuleMode();
            int dSel = 0;
            for (int i = 0; i < RULE_MODES.length; i++) {
                if (RULE_MODES[i] == dMode) {
                    dSel = i;
                }
            }
            defaultRuleSeg.sel = dSel;
            defaultRuleSeg.paint();
        }
    }

    // ================= 开关（Feature 通路） =================

    private boolean isOn(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    /** 与 MainActivity.buildSwitch 的拨动同路：prefs
     *  commit + SettingsStore.saveAll + FEATURE_TOGGLE
     *  广播，SystemUI 即时生效。返回拨后值。 */
    private boolean toggleFeature(String key, boolean def) {
        boolean now = !isOn(key, def);
        prefs.edit().putBoolean(key, now).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", key);
        i.putExtra("enabled", now);
        sendBroadcast(i);
        return now;
    }

    /** 场景总闸关 → 名单所有「场景里」分段置灰不可点
     *  （与主页卡 refreshSceneLinkage 同口径，另加整
     *  行变淡与旧页一致）。v1059: 总闸 = 游戏、影视两
     *  个子开关任一开（各自按播种口径取现值）——两个
     *  都关才置灰。 */
    private void refreshSceneLinkage() {
        refreshSceneState();
        boolean on = sceneSubOn("sceneGame")
                || sceneSubOn("sceneVideo");
        for (Map.Entry<String, SegControl> en
                : sceneSegs.entrySet()) {
            SegControl seg = en.getValue();
            if (seg != null) {
                seg.setAllEnabled(on);
            }
            View row = sceneSegRows.get(en.getKey());
            if (row != null) {
                row.setAlpha(on ? 1f : 0.45f);
            }
        }
    }

    /** 轻气泡总开关关 → 连发/@我两行置灰不可点
     *  （与主页卡 refreshQuietGateLinkage 同口径）。 */
    private void refreshGateLinkage() {
        boolean master = isOn("notif", true);
        if (burstRow != null) {
            burstRow.row.setAlpha(master ? 1f : 0.5f);
        }
        if (mentionRow != null) {
            mentionRow.row.setAlpha(master ? 1f : 0.5f);
        }
    }

    // ================= 跳入定位 =================

    private void focusAnchorOnly() {
        if (anchorTarget == null || pkgTarget != null) {
            return;
        }
        View target = anchorViewFor(anchorTarget);
        // v1059: 免打扰已搬进场景主卡作子卡——落点展开
        // 两层（主卡 + 免打扰子卡）；场景落点展开主卡。
        // v1203: 锚点强制展开优先于折叠记忆，
        // 且不改写记忆（persist=false）。
        if ("silence".equals(anchorTarget)) {
            setSceneExpanded(true, false);
            setSilenceExpanded(true, false);
        }
        if ("scene".equals(anchorTarget)) {
            setSceneExpanded(true, false);
        }
        if (target != null) {
            scrollToView(target);
            flashView(target);
        }
    }

    private void focusTargets() {
        if (pkgTarget != null) {
            final View row = rowByPkg.get(pkgTarget);
            if (row != null) {
                row.post(new Runnable() {
                    @Override
                    public void run() {
                        scrollToView(row);
                        flashRowHighlight(row);
                    }
                });
                return;
            }
        }
        focusAnchorOnly();
    }

    private View anchorViewFor(String anchor) {
        if ("silence".equals(anchor)) {
            return anchorSilence;
        }
        if ("scene".equals(anchor)) {
            return anchorScene;
        }
        if ("apps".equals(anchor)) {
            return anchorApps;
        }
        if ("burst".equals(anchor)) {
            return anchorBurst;
        }
        if ("mention".equals(anchor)) {
            return anchorMention;
        }
        return null;
    }

    private void scrollToView(View target) {
        if (scrollView == null || target == null) {
            return;
        }
        int y = 0;
        View v = target;
        while (v != null && v != scrollView) {
            y += v.getTop();
            Object parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        scrollView.smoothScrollTo(0, Math.max(0, y - dp(90)));
    }

    private void flashView(final View v) {
        try {
            v.animate().cancel();
            final float orig = v.getAlpha();
            v.animate().alpha(0.35f).setDuration(200)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            v.animate().alpha(orig)
                                    .setDuration(200)
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            v.animate()
                                                    .alpha(0.35f)
                                                    .setDuration(200)
                                                    .withEndAction(
                                                            new Runnable() {
                                                                @Override
                                                                public void run() {
                                                                    v.animate()
                                                                            .alpha(orig)
                                                                            .setDuration(200)
                                                                            .start();
                                                                }
                                                            })
                                                    .start();
                                        }
                                    })
                                    .start();
                        }
                    })
                    .start();
        } catch (Throwable ignored) {
        }
    }

    /** 排行榜跳入高亮（预览定稿）：目标行浅绿底
     *  #E9F6F2 闪两下后恢复透明。 */
    private void flashRowHighlight(final View row) {
        try {
            final GradientDrawable hl = new GradientDrawable();
            hl.setColor(HL_BG);
            hl.setCornerRadius(dp(14));
            row.setBackground(hl);
            row.postDelayed(new Runnable() {
                @Override
                public void run() {
                    row.setBackground(null);
                    row.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            row.setBackground(hl);
                            row.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    row.setBackground(null);
                                }
                            }, 650);
                        }
                    }, 320);
                }
            }, 650);
        } catch (Throwable ignored) {
        }
    }

    // ================= 全屏回执动画（与主页同路） =================

    private void showSilenceStartAnim(long untilMs) {
        showFullscreenAnim(SilenceAnim.SILENCE,
                SilenceAnim.subtitleTimed(untilMs));
    }

    private void showSilenceExitAnim(int flushed) {
        showFullscreenAnim(SilenceAnim.SILENCE_EXIT,
                flushed > 0
                        ? SilenceAnim.subtitleSilenceExitFlushed(
                                flushed)
                        : SilenceAnim.subtitleSilenceExitEmpty());
    }

    /** v1059: 拨开游戏/影视子开关的全屏回执——按模式
     * 选款（游戏款/影视款：专属插图 + 点缀色 + 文案，
     * 见 SilenceAnim 的 SCENE_GAME / SCENE_VIDEO）。 */
    private void showSceneStartAnim(int kind) {
        long remain = SceneAnimCooldown.remainingMs();
        if (remain > 0) {
            return;
        }
        boolean played = showFullscreenAnim(
                kind == ImmersiveSceneGuard.KIND_VIDEO
                        ? SilenceAnim.SCENE_VIDEO
                        : SilenceAnim.SCENE_GAME,
                kind == ImmersiveSceneGuard.KIND_VIDEO
                        ? SilenceAnim.subtitleSceneVideo()
                        : SilenceAnim.subtitleSceneGame());
        if (played) {
            long ts = SceneAnimCooldown.markPlayed();
            try {
                Intent i = new Intent(
                        NotificationService.ACTION_SCENE_ANIM);
                i.putExtra("ts", ts);
                sendBroadcast(i);
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean showFullscreenAnim(SilenceAnim.Style style,
            String subtitle) {
        try {
            final ViewGroup decor =
                    (ViewGroup) getWindow().getDecorView();
            View old = decor.findViewWithTag(SilenceAnim.TAG);
            if (old != null) {
                decor.removeView(old);
            }
            final SilenceAnim.Handle[] hh =
                    new SilenceAnim.Handle[1];
            SilenceAnim.Handle h = SilenceAnim.create(this,
                    style, subtitle,
                    new Runnable() {
                        @Override
                        public void run() {
                            if (hh[0] != null
                                    && hh[0].veil.getParent()
                                            != null) {
                                decor.removeView(hh[0].veil);
                            }
                        }
                    });
            hh[0] = h;
            decor.addView(h.veil, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            h.play();
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ================= 通用件 =================

    private TextView sectionTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(SUB);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(4), dp(2), dp(4), dp(10));
        return t;
    }

    private LinearLayout whiteCard(int padV) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(padV), dp(20), dp(padV));
        // v1203: 白卡 r20 无描边（SettingsUi.cardBg）。
        card.setBackground(SettingsUi.cardBg(this));
        LinearLayout.LayoutParams lp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(HAIR);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /**
     * v1028 页头修复（与 PowerStatsActivity 完全同款）：
     * v1027 的黑条根因 = 本页没去标题栏——Manifest 的
     * application 未设主题、本页也没 requestWindow-
     * Feature(FEATURE_NO_TITLE)，落到 Flyme 设备默认
     * 主题自带的深色 ActionBar（标题取 Manifest 的
     * android:label）；再叠上旧 applyEdgeToEdge 的透
     * 明状态栏 + LAYOUT_FULLSCREEN，状态栏区域露出
     * 窗口深色底，与 ActionBar 连成一整片黑条，自建
     * 页头行被挤到黑条之下。功耗页没这毛病，是因为
     * 它 onCreate 里去了标题栏、且窗口/状态栏/导航
     * 栏底色全设为页底色。本版照抄同一套：去标题栏
     * + 窗口底/状态栏/导航栏全设 BG + 浅色状态栏图
     * 标。两页都是写死的浅色调色板、不跟随系统深色
     * 模式，故深色模式下页头表现与功耗页一致。
     */
    private void applyWindowStyle() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        try {
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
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
