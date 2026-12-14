package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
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

/**
 * flymebobo v1003 — 音色选择页（wei 定：选择页面
 * 「变成我们的风格」）。v1002 的系统 AlertDialog
 * 单选弹窗退役。v1203 设置页全统一：套
 * SettingsUi 共用件（页头、白卡 r20 无描边、发
 * 丝线；女声/男声/自带 Key 三组节头卡头化可折
 * 叠、foldPut 记住、卡头右侧状态显当前音色名真
 * 实值；借道选中行浅底 + 「已选」badge、通道当
 * 前行浅底 + 「使用中」badge；通道说明入卡内副
 * 文），功能/键/默认值/行为一字不改。
 * 名单仍是 FeatureFlags 的 22 款候选表，按 ID 前
 * 缀分女声 / 男声两组。v1006：22 款已全部真机验
 * 通（网关全认），微微/云舟的「已验证」小标就此
 * 摘除。点任意一行 = 选中落
 * 盘（与 v1002 同一口径：flymebobo_features 的
 * voiceSpeaker 键 + SettingsStore 备份 +
 * FEATURE_TOGGLE 广播带 speaker extra）+ 立刻走
 * 既有试听通道（ACTION_VOICE_TEST 广播，与设置
 * 页试听行同一路径、同一串行队列）念一句。
 */
public class VoiceSpeakerActivity extends Activity {

    // v1203: 令牌全走 SettingsUi（预览定版）。
    private static final int TEAL = SettingsUi.TEAL;
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int PAGE_BG = SettingsUi.BG;

    private ScrollView root;
    private boolean enterPlayed;
    private String currentId;
    private final List<TextView> checkViews =
            new ArrayList<>();
    private final List<String> checkIds =
            new ArrayList<>();
    // v1154: 自带 Key 通道分区的独立选中态——与借
    // 道音色分开记：这边选的是通道侧 aiTtsVoice
    // （合成参数的源在通道侧配置），借道那边的勾
    // 仍旧只管借道腿。
    private String channelCurrentId;
    private final List<TextView> channelCheckViews =
            new ArrayList<>();
    private final List<String> channelCheckIds =
            new ArrayList<>();
    // v1203: 选中行浅底 + badge 的行/名/badge 视
    // 图（与 checkViews / channelCheckViews 同序），
    // 及三组卡头右侧状态（当前音色名真实值）。
    private final List<View> rowViews = new ArrayList<>();
    private final List<TextView> nameViews =
            new ArrayList<>();
    private final List<TextView> selBadges =
            new ArrayList<>();
    private final List<View> channelRowViews =
            new ArrayList<>();
    private final List<TextView> channelNameViews =
            new ArrayList<>();
    private final List<TextView> channelSelBadges =
            new ArrayList<>();
    private TextView femaleStatus;
    private TextView maleStatus;
    private TextView channelStatus;
    // v1205: 三组（女声/男声/自带 Key 通道）手
    // 风琴互斥。
    private final SettingsUi.Accordion foldAccordion =
            new SettingsUi.Accordion();

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // 全沉浸（记忆本页同口径）：去系统标题栏、
        // 状态/导航栏透明、页面底色铺满，顶部内边
        // 距补状态栏高。
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("音色");
        currentId = readCurrent();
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
        buildGroup(box, "女声", true);
        buildGroup(box, "男声", false);
        // v1234: 自带 Key 通道音色区摘除——付费音色
        // 只在管家通道组语音行选（通道只在一处）。
        // v1205: 旧版三组多开存量只留一组——当前
        // 借道音色所在组开着则留它，否则留第一个
        // 开着的。
        foldAccordion.normalize(currentId != null
                && currentId.startsWith("zh_male")
                ? "voice_speaker_male"
                : "voice_speaker_female");
        playEnterAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 在别处改过音色再回本页时对齐选中态。
        String now = readCurrent();
        if (!now.equals(currentId)) {
            currentId = now;
            paintChecks();
        }
    }

    private String readCurrent() {
        return FeatureFlags.parseVoiceSpeaker(
                getSharedPreferences("flymebobo_features",
                        MODE_PRIVATE).getString("voiceSpeaker",
                        FeatureFlags.VOICE_SPEAKER_DEFAULT));
    }

    // ————— 页头 —————

    private void buildHeader(LinearLayout box) {
        // v1203: SettingsUi 页头（36 白返回钮 +
        // 20 标题 + 12.5 副题）。
        box.addView(SettingsUi.header(this, "音色",
                "点任意音色即可试听，出声即网关认"));
    }

    /** v1203: 分组卡头（节头卡头化）——浅底图标
     *  砖 + 15 粗标题 + 12.5 副文，右侧状态（当前
     *  音色名真实值）+ ›；点卡头折叠/展开卡身，
     *  状态 foldPut 记住（flymebobo_uistate 独立
     *  小账）。返回卡身容器（发丝线 + 行）。 */
    private LinearLayout buildSectionCard(LinearLayout box,
            String glyph, String label, String sub,
            final String foldKey,
            TextView[] statusOut) {
        LinearLayout card = whiteCard();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(13), dp(14), dp(13));
        head.addView(SettingsUi.iconTile(this, glyph));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        tlp.leftMargin = dp(12);
        texts.setLayoutParams(tlp);
        texts.addView(SettingsUi.tv(this, label, 15,
                INK, true));
        if (sub != null && !sub.isEmpty()) {
            texts.addView(SettingsUi.tv(this, sub, 12.5f,
                    SUB, false));
        }
        head.addView(texts);
        TextView status = SettingsUi.tv(this, "", 12.5f,
                SUB, false);
        head.addView(status);
        statusOut[0] = status;
        final TextView chev = SettingsUi.tv(this, "›", 18,
                SettingsUi.MUTED, true);
        chev.setPadding(dp(6), 0, 0, 0);
        head.addView(chev);
        card.addView(head);
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        card.addView(body);
        boolean open = SettingsUi.foldGet(this, foldKey,
                true);
        body.setVisibility(open ? View.VISIBLE
                : View.GONE);
        chev.setRotation(open ? 90f : 0f);
        // v1205: 三组手风琴登记，展开本组自动收
        // 起其余组。
        foldAccordion.register(foldKey,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return body.getVisibility()
                                == View.VISIBLE;
                    }

                    @Override
                    public void setOpen(boolean o) {
                        body.setVisibility(o
                                ? View.VISIBLE
                                : View.GONE);
                        chev.setRotation(o ? 90f : 0f);
                        SettingsUi.foldPut(
                                VoiceSpeakerActivity.this,
                                foldKey, o);
                    }
                });
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = body.getVisibility()
                        != View.VISIBLE;
                body.setVisibility(now ? View.VISIBLE
                        : View.GONE);
                chev.setRotation(now ? 90f : 0f);
                SettingsUi.foldPut(VoiceSpeakerActivity.this,
                        foldKey, now);
                if (now) {
                    foldAccordion.opened(foldKey);
                }
            }
        });
        box.addView(card);
        return body;
    }

    /** 借道当前音色名（真实值；查不到回 ID 本身）。 */
    private String currentSpeakerName() {
        for (int i = 0;
                i < FeatureFlags.VOICE_SPEAKER_IDS.length;
                i++) {
            if (FeatureFlags.VOICE_SPEAKER_IDS[i]
                    .equals(currentId)) {
                return FeatureFlags.VOICE_SPEAKER_NAMES[i];
            }
        }
        return currentId == null ? "" : currentId;
    }

    /** 两组卡头右侧状态：当前音色名只显在它所在
     *  组（另一组显款数），通道组显通道当前名。 */
    private void paintSectionStatus() {
        boolean female = currentId != null
                && currentId.startsWith("zh_female");
        if (femaleStatus != null) {
            femaleStatus.setText(female
                    ? currentSpeakerName() : "");
        }
        if (maleStatus != null) {
            maleStatus.setText(!female
                    ? currentSpeakerName() : "");
        }
    }

    // ————— 分组名单 —————

    /** 按候选表原序取一组（ID 前缀 zh_female /
     *  zh_male 分组，表内顺序即展示顺序：女声组微
     *  微在首、男声组云舟在首）。 */
    private void buildGroup(LinearLayout box, String label,
            boolean female) {
        String prefix = female ? "zh_female" : "zh_male";
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < FeatureFlags.VOICE_SPEAKER_IDS
                .length; i++) {
            if (FeatureFlags.VOICE_SPEAKER_IDS[i]
                    .startsWith(prefix)) {
                idx.add(i);
            }
        }
        if (idx.isEmpty()) {
            return;
        }
        // v1203: 节头卡头化可折叠（foldPut 记住），
        // 卡头右侧状态 = 当前音色名（在本组时）。
        TextView[] statusOut = new TextView[1];
        LinearLayout body = buildSectionCard(box,
                female ? "女" : "男", label,
                "借道音色 · " + idx.size() + " 款",
                female ? "voice_speaker_female"
                        : "voice_speaker_male",
                statusOut);
        if (female) {
            femaleStatus = statusOut[0];
        } else {
            maleStatus = statusOut[0];
        }
        for (int k = 0; k < idx.size(); k++) {
            body.addView(hairline());
            body.addView(buildRow(idx.get(k)));
        }
        paintSectionStatus();
    }

    private View buildRow(int tableIndex) {
        final String id =
                FeatureFlags.VOICE_SPEAKER_IDS[tableIndex];
        String name =
                FeatureFlags.VOICE_SPEAKER_NAMES[tableIndex];
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(13), dp(14), dp(13));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(15);
        nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nm.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(nm);
        // v1203: 选中行「已选」badge（paintRow 随
        // 选中态显隐，与浅底 + ✓ 同步）。
        TextView sel = SettingsUi.badge(this, "已选");
        LinearLayout.LayoutParams selLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        selLp.rightMargin = dp(8);
        sel.setLayoutParams(selLp);
        row.addView(sel);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(16);
        check.setTextColor(TEAL);
        check.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(check);
        checkViews.add(check);
        checkIds.add(id);
        rowViews.add(row);
        nameViews.add(nm);
        selBadges.add(sel);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSpeaker(id);
            }
        });
        paintRow(rowViews.size() - 1);
        return row;
    }

    /** v1203: 单行选中态——浅底（ICON_BG 内缩圆
     *  角，不顶卡边）+ 名深青绿 + badge + ✓。 */
    private void paintRow(int i) {
        boolean sel = checkIds.get(i).equals(currentId);
        paintSelRow(rowViews.get(i), nameViews.get(i),
                selBadges.get(i), checkViews.get(i), sel);
    }

    private void paintSelRow(View row, TextView nm,
            TextView badge, TextView check, boolean sel) {
        row.setBackground(sel
                ? new InsetDrawable(SettingsUi.rounded(
                        SettingsUi.ICON_BG, dp(14)),
                        dp(8), dp(4), dp(8), dp(4))
                : null);
        nm.setTextColor(sel ? SettingsUi.TEAL_D : INK);
        badge.setVisibility(sel ? View.VISIBLE : View.GONE);
        check.setVisibility(sel ? View.VISIBLE
                : View.INVISIBLE);
    }

    private void paintChecks() {
        for (int i = 0; i < checkViews.size(); i++) {
            paintRow(i);
        }
        paintSectionStatus();
    }

    /** 选中落盘 + 立刻试听。落盘走 v1002 定版通
     *  道（口径不动）：flymebobo_features 的
     *  voiceSpeaker 键 commit → SettingsStore 备
     *  份 → FEATURE_TOGGLE 广播带 speaker extra；
     *  试听走设置页试听行同一广播（VoiceAnnouncer
     *  的串行队列，不新开并发路径）。 */
    private void selectSpeaker(String id) {
        currentId = id;
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putString("voiceSpeaker", id).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voiceSpeaker");
        i.putExtra("enabled", true);
        i.putExtra("speaker", id);
        sendBroadcast(i);
        paintChecks();
        FileLog.i("Voice speaker pick + test id=" + id);
        try {
            Intent it = new Intent(
                    VoiceAnnouncer.ACTION_VOICE_TEST);
            it.setPackage("com.android.systemui");
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    // ————— 通用小件（记忆本页同款） —————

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
