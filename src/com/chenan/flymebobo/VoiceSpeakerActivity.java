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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * flymebobo v1003 — 音色选择页（wei 定：选择页面
 * 「变成我们的风格」）。v1002 的系统 AlertDialog
 * 单选弹窗退役，改按 App 自家设计语言做整页：
 * 浅蓝灰底 #EDF2F8、白卡大圆角、青绿 #0D9F8A 点
 * 缀，与轻气泡设置页 / 记忆本页同套视觉与沉浸口
 * 径（去标题栏、状态栏透明、页头返回箭头）。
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

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = Color.rgb(15, 23, 42);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int HAIR = Color.rgb(226, 232, 240);
    private static final int PAGE_BG = Color.rgb(237, 242, 248);

    private ScrollView root;
    private boolean enterPlayed;
    private String currentId;
    private final List<TextView> checkViews =
            new ArrayList<>();
    private final List<String> checkIds =
            new ArrayList<>();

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
        buildGroup(box, "女声", true);
        buildGroup(box, "男声", false);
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
        title.setText("音色");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(title);
        TextView sub = new TextView(this);
        sub.setText("点任意音色即可试听，出声即网关认");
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
        TextView gl = new TextView(this);
        gl.setText(label);
        gl.setTextSize(13);
        gl.setTextColor(SUB);
        gl.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(18);
        glp.leftMargin = dp(4);
        glp.bottomMargin = dp(2);
        gl.setLayoutParams(glp);
        box.addView(gl);

        LinearLayout card = whiteCard();
        for (int k = 0; k < idx.size(); k++) {
            if (k > 0) {
                card.addView(hairline());
            }
            card.addView(buildRow(idx.get(k)));
        }
        box.addView(card);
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
        nm.setTextColor(INK);
        nm.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(nm);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(16);
        check.setTextColor(TEAL);
        check.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        check.setVisibility(id.equals(currentId)
                ? View.VISIBLE : View.INVISIBLE);
        row.addView(check);
        checkViews.add(check);
        checkIds.add(id);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSpeaker(id);
            }
        });
        return row;
    }

    private void paintChecks() {
        for (int i = 0; i < checkViews.size(); i++) {
            checkViews.get(i).setVisibility(
                    checkIds.get(i).equals(currentId)
                            ? View.VISIBLE
                            : View.INVISIBLE);
        }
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
