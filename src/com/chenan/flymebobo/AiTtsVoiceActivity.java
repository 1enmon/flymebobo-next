package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * v1154: 自带 Key 通道音色名单页（wei 定落点：AI
 * 通道页自带 Key 配置区「音色」行点开）——与借道
 * 的 VoiceSpeakerActivity 分工：那边是借道腿的嗓
 * 音（字节候选表），这边是自带 Key 通道的合成参
 * 数源（通道侧配置说了算）。名单分两区（wei 纠
 * 正分类：预设＋克隆两类）：
 *
 * - 预置区：硅基流动 CosyVoice2 的 8 个预置（模
 *   型在通道侧「语音模型」行里改，默认 FunAudio-
 *   LLM/CosyVoice2-0.5B）。
 * - 克隆区：上传克隆一条路——选一段 8–10 秒干净
 *   人声 + 填参考文本 + 起名，上传到用户自己的硅
 *   基流动账号创建专属音色，拿回的 speech: uri
 *   存进名单（aiTtsClones），可改选、可删除（删
 *   除先走平台 deletions，平台拒绝如未实名就原
 *   样报错、本地不删，不假装成功）。零样本随请
 *   求克隆不做（wei 撤）。
 *
 * 点任意一行 = 选中落盘（flymebobo_ai 的 aiTts-
 * Voice，commit）+ 镜像同步 + 直走自带 Key 腿试
 * 听一句（ACTION_OWNKEY_TTS_TEST，与借道试听分
 * 开，听的就是这条腿）。
 *
 * v1155: ① 每行加独立「试听」钮——只听该行音
 * 色、不改选中，走同一条试听链带 voice 覆盖 +
 * testId，页面等结果回执：试听中有状态行、失
 * 败弹窗如实报错（含平台原因/回落系统语音的声
 * 明）。② 名单随通道模型走：CosyVoice2 = 预置
 * 8＋克隆＋上传克隆；其余模型（IndexTTS-2 /
 * MOSS-TTSD / 手填任意模型）无平台预置名单，
 * 只给克隆名单＋手填音色 ID，不硬套 Cosy 的 8
 * 个。
 */
public class AiTtsVoiceActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int HAIR = SettingsUi.LINE;
    private static final int PAGE_BG = Color.rgb(251, 252, 253);
    private static final int REQ_PICK_AUDIO = 1154;

    private ScrollView root;
    private LinearLayout box;
    private boolean enterPlayed;
    private String currentVoice;
    private final List<TextView> checkViews =
            new ArrayList<>();
    private final List<String> checkIds =
            new ArrayList<>();
    // v1203: 选中行浅底 + 「使用中」badge 与
    // 分区卡头右侧状态，随 paintChecks 刷新。
    private final List<LinearLayout> rowViews =
            new ArrayList<>();
    private final List<TextView> badgeViews =
            new ArrayList<>();
    private TextView presetStatus;
    private TextView cloneStatus;
    private TextView uploadStatus;
    private TextView manualStatus;
    // v1205: 分区（预置/克隆/上传/手填）手风琴
    // 互斥，每次 rebuild 重登记。
    private final SettingsUi.Accordion foldAccordion =
            new SettingsUi.Accordion();

    private Uri pickedAudio;
    private String pickedMime = "";
    private TextView pickedFileVal;
    private EditText cloneNameIn;
    private EditText cloneTextIn;
    private TextView uploadBtn;
    private boolean uploading;

    // v1155: 当前通道模型与口径（CosyVoice2 = 预
    // 置 8＋克隆＋上传；其余模型 = 克隆＋手填 ID，
    // 无预置名单）。
    private String ttsModel = OwnKeyTts.MODEL_DEFAULT;
    private boolean cosyModel = true;

    // v1155: 逐行试听状态——pendingTestId != 0
    // 表示有一单在飞（按钮置「试听中…」、等
    // ACTION_OWNKEY_TTS_TEST_RESULT 回执或超时）。
    private final Handler uiHandler = new Handler(
            Looper.getMainLooper());
    private long testSeq;
    private long pendingTestId;
    private String pendingName = "";
    private TextView pendingBtn;
    private TextView testStatus;
    private android.content.BroadcastReceiver
            testResultReceiver;

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    private SharedPreferences aiPrefs() {
        return getSharedPreferences("flymebobo_ai",
                MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // v1196: 进音色页先把合成接单口立起来——
        // 旧版只靠 NS onListenerConnected 注册，
        // 覆盖安装后监听未重连时试听单无人接
        // （App 前台活着也报「没回音」）。幂等，
        // 顺带刷新非密镜像。
        OwnKeyTtsBridge.register(this);
        OwnKeyTtsBridge.syncMirror(this, "voice-page");
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("音色");
        ttsModel = OwnKeyTts.parseModel(
                aiPrefs().getString("aiTtsModel", ""));
        cosyModel = OwnKeyTts.isCosyModel(ttsModel);
        currentVoice = OwnKeyTts.parseVoiceForModel(
                ttsModel,
                aiPrefs().getString("aiTtsVoice", ""));
        registerTestResultReceiver();
        root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);
        rebuild();
        playEnterAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String now = OwnKeyTts.parseVoiceForModel(
                ttsModel,
                aiPrefs().getString("aiTtsVoice", ""));
        if (!now.equals(currentVoice)) {
            currentVoice = now;
            paintChecks();
        }
    }

    @Override
    protected void onDestroy() {
        if (testResultReceiver != null) {
            try {
                unregisterReceiver(testResultReceiver);
            } catch (Throwable ignored) {
            }
            testResultReceiver = null;
        }
        super.onDestroy();
    }

    private void rebuild() {
        box.removeAllViews();
        foldAccordion.clear();
        checkViews.clear();
        checkIds.clear();
        rowViews.clear();
        badgeViews.clear();
        presetStatus = null;
        cloneStatus = null;
        uploadStatus = null;
        manualStatus = null;
        buildHeader(box);
        buildTestStatus(box);
        if (cosyModel) {
            buildPresets(box);
            buildClones(box);
            buildUpload(box);
        } else {
            // v1155: 非 CosyVoice2 模型没有平台预
            // 置名单——只给克隆名单与手填音色 ID，
            // 不许把 Cosy 的 8 个预置硬套过来；上
            // 传新克隆是 Cosy 体系的流程，本页提
            // 示切回 CosyVoice2 再传。
            buildClones(box);
            TextView note = new TextView(this);
            note.setText("克隆音色在你的硅基流动账"
                    + "号侧生成，当前模型（" + ttsModel
                    + "）能不能用以平台为准——点行尾"
                    + "「试听」即可验证，不行会如实报"
                    + "错。上传新克隆请先把语音模型切"
                    + "回 CosyVoice2。");
            note.setTextSize(12);
            note.setTextColor(SUB);
            note.setPadding(dp(4), dp(8), dp(4), 0);
            box.addView(note);
            buildManualVoice(box);
        }
        // v1205: 旧版多分区多开存量只留一个——当
        // 前音色所在分区开着则留它，否则留第一个
        // 开着的。
        String preferred = cosyModel ? "tts_preset"
                : "tts_clones";
        if (OwnKeyTts.isClone(currentVoice)) {
            preferred = "tts_clones";
        } else if (!cosyModel && currentVoice != null
                && !currentVoice.isEmpty()
                && !OwnKeyTts.isPreset(currentVoice)) {
            preferred = "tts_manual";
        }
        foldAccordion.normalize(preferred);
        refreshSectionStatus();
    }

    // ————— 页头 —————

    private void buildHeader(LinearLayout parent) {
        // v1203: 页头换 SettingsUi.header 形态，
        // 原标题/副文文案保留。
        parent.addView(SettingsUi.header(this,
                "音色 · 自带 Key 通道",
                cosyModel
                        ? "借道失败时用这套音色合成；点任意"
                                + "一行选中，行尾可单独试听"
                        : "当前模型：" + ttsModel
                                + "（无平台预置音色）；点一"
                                + "行选中，行尾可单独试听"));
    }

    /** v1155: 试听状态行（页头之下常驻，空闲时
     *  隐藏；试听中/已播/失败都在这里留一行）。 */
    private void buildTestStatus(LinearLayout parent) {
        testStatus = new TextView(this);
        testStatus.setTextSize(12.5f);
        testStatus.setTextColor(SUB);
        testStatus.setPadding(dp(4), dp(8), dp(4), 0);
        testStatus.setVisibility(View.GONE);
        parent.addView(testStatus);
    }

    private void setTestStatus(String s) {
        if (testStatus == null) {
            return;
        }
        if (s == null || s.isEmpty()) {
            testStatus.setVisibility(View.GONE);
            return;
        }
        testStatus.setText(s);
        testStatus.setVisibility(View.VISIBLE);
    }

    /** v1203: 分区卡头化——白卡内卡头行（15 粗
     *  标题 + 右侧状态 + 折叠箭头），点卡头折叠
     *  内容区，状态落 uistate 小账记住（默认
     *  展开）。status 由调用方持有、真实值经
     *  refreshSectionStatus 维护。 */
    private void addSection(LinearLayout parent,
            final String foldKey, String title,
            TextView status, View body) {
        LinearLayout card = whiteCard();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(13), dp(14), dp(13));
        TextView t = SettingsUi.tv(this, title, 15,
                INK, true);
        t.setSingleLine(true);
        t.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        head.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        status.setTextSize(12.5f);
        status.setTextColor(SUB);
        head.addView(status);
        final TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(20);
        chev.setTextColor(SettingsUi.MUTED);
        chev.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams chLp =
                new LinearLayout.LayoutParams(dp(24),
                        dp(24));
        chLp.leftMargin = dp(6);
        chev.setLayoutParams(chLp);
        chev.setPivotX(dp(12));
        chev.setPivotY(dp(12));
        head.addView(chev);
        card.addView(head);
        final View line = hairline();
        card.addView(line);
        card.addView(body);
        final boolean[] open = {SettingsUi.foldGet(this,
                foldKey, true)};
        body.setVisibility(open[0] ? View.VISIBLE
                : View.GONE);
        line.setVisibility(open[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(open[0] ? -90 : 90);
        // v1205: 分区手风琴登记，展开本区自动收
        // 起其余分区。
        foldAccordion.register(foldKey,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return open[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        open[0] = o;
                        body.setVisibility(o
                                ? View.VISIBLE
                                : View.GONE);
                        line.setVisibility(o
                                ? View.VISIBLE
                                : View.GONE);
                        chev.setRotation(o ? -90 : 90);
                        SettingsUi.foldPut(
                                AiTtsVoiceActivity.this,
                                foldKey, o);
                    }
                });
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open[0] = !open[0];
                body.setVisibility(open[0]
                        ? View.VISIBLE : View.GONE);
                line.setVisibility(open[0]
                        ? View.VISIBLE : View.GONE);
                chev.setRotation(open[0] ? -90 : 90);
                SettingsUi.foldPut(
                        AiTtsVoiceActivity.this, foldKey,
                        open[0]);
                if (open[0]) {
                    foldAccordion.opened(foldKey);
                }
            }
        });
        parent.addView(card);
    }

    private TextView statusView() {
        return new TextView(this);
    }

    /** v1203: 分区卡头右侧状态（真实值）——预置/
     *  克隆报当前音色名或数量，上传报选文件态，
     *  手填报是否使用中。 */
    private void refreshSectionStatus() {
        String clones = aiPrefs().getString(
                "aiTtsClones", "");
        if (presetStatus != null) {
            String nm = null;
            for (int i = 0;
                    i < OwnKeyTts.PRESET_IDS.length;
                    i++) {
                if (OwnKeyTts.PRESET_IDS[i]
                        .equals(currentVoice)) {
                    nm = OwnKeyTts.PRESET_NAMES[i];
                }
            }
            presetStatus.setText(nm != null
                    ? "使用中 · " + nm
                    : OwnKeyTts.PRESET_IDS.length + " 款");
        }
        if (cloneStatus != null) {
            if (OwnKeyTts.isClone(currentVoice)) {
                String nm = OwnKeyTts.cloneName(clones,
                        currentVoice);
                cloneStatus.setText("使用中 · "
                        + (nm == null || nm.isEmpty()
                                ? "克隆音色" : nm));
            } else {
                cloneStatus.setText(OwnKeyTts
                        .cloneUris(clones).length + " 个");
            }
        }
        if (uploadStatus != null) {
            uploadStatus.setText(pickedAudio != null
                    ? "已选音频" : "未选音频");
        }
        if (manualStatus != null) {
            boolean manual = currentVoice != null
                    && !currentVoice.isEmpty()
                    && !OwnKeyTts.isClone(currentVoice)
                    && !OwnKeyTts.isPreset(currentVoice);
            manualStatus.setText(manual ? "使用中"
                    : "未设置");
        }
    }

    // ————— 预置区 —————

    private void buildPresets(LinearLayout parent) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < OwnKeyTts.PRESET_IDS.length;
                i++) {
            if (i > 0) {
                body.addView(hairline());
            }
            body.addView(buildVoiceRow(
                    OwnKeyTts.PRESET_IDS[i],
                    OwnKeyTts.PRESET_NAMES[i], null));
        }
        presetStatus = statusView();
        addSection(parent, "tts_preset", "预置音色 · "
                + OwnKeyTts.parseModel(aiPrefs()
                        .getString("aiTtsModel", "")),
                presetStatus, body);
    }

    // ————— 克隆区 —————

    private void buildClones(LinearLayout parent) {
        String clones = aiPrefs().getString(
                "aiTtsClones", "");
        String[] uris = OwnKeyTts.cloneUris(clones);
        String[] names = OwnKeyTts.cloneNames(clones);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        if (uris.length == 0) {
            TextView hint = new TextView(this);
            hint.setText("还没有克隆音色——在下面上传"
                    + "一段自己的声音就能建一个");
            hint.setTextSize(13.5f);
            hint.setTextColor(SUB);
            hint.setPadding(dp(14), dp(13), dp(14),
                    dp(13));
            body.addView(hint);
        } else {
            for (int i = 0; i < uris.length; i++) {
                if (i > 0) {
                    body.addView(hairline());
                }
                body.addView(buildVoiceRow(uris[i],
                        names[i].isEmpty()
                                ? "克隆音色" : names[i],
                        "长按删除"));
            }
        }
        cloneStatus = statusView();
        addSection(parent, "tts_clones", "我的克隆",
                cloneStatus, body);
    }

    private View buildVoiceRow(final String voice,
            final String name, final String subText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // v1203: 行留 8dp 边距，选中浅底圆角
        // 不贴卡边（内容仍对齐卡头 14dp）。
        row.setPadding(dp(6), dp(11), dp(6), dp(11));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = dp(8);
        rlp.rightMargin = dp(8);
        rlp.topMargin = dp(2);
        rlp.bottomMargin = dp(2);
        row.setLayoutParams(rlp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(15);
        nm.setTextColor(INK);
        nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        texts.addView(nm);
        if (subText != null) {
            TextView sb = new TextView(this);
            sb.setText(subText);
            sb.setTextSize(12.5f);
            sb.setTextColor(SUB);
            texts.addView(sb);
        }
        row.addView(texts);
        // v1203: 选中行「使用中」badge（浅底同
        // paintChecks 一起刷）。
        TextView usingBadge = SettingsUi.badge(this,
                "使用中");
        LinearLayout.LayoutParams ubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ubLp.rightMargin = dp(8);
        usingBadge.setLayoutParams(ubLp);
        usingBadge.setVisibility(voice.equals(currentVoice)
                ? View.VISIBLE : View.GONE);
        row.addView(usingBadge);
        badgeViews.add(usingBadge);
        rowViews.add(row);
        if (voice.equals(currentVoice)) {
            row.setBackground(SettingsUi.rounded(
                    SettingsUi.ICON_BG, dp(14)));
        }
        // v1155: 逐行试听钮（wei 指缺项）——只听
        // 这一行的音色、不改选中；走 OWNKEY_TTS_
        // TEST 链带 voice + testId，结果回执到了
        // 再更新状态行，失败弹窗如实报错。
        // v1203: 次行动 softBtn。
        final TextView testBtn = SettingsUi.softBtn(this,
                "试听");
        testBtn.setPadding(dp(14), dp(6), dp(14),
                dp(6));
        testBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        previewVoice(voice, name,
                                testBtn);
                    }
                });
        row.addView(testBtn);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(16);
        check.setTextColor(TEAL);
        check.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        check.setVisibility(voice.equals(currentVoice)
                ? View.VISIBLE : View.INVISIBLE);
        row.addView(check);
        checkViews.add(check);
        checkIds.add(voice);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectVoice(voice);
            }
        });
        if (OwnKeyTts.isClone(voice)) {
            row.setOnLongClickListener(
                    new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(
                                View v) {
                            confirmDeleteClone(voice);
                            return true;
                        }
                    });
        }
        return row;
    }

    private void paintChecks() {
        for (int i = 0; i < checkViews.size(); i++) {
            boolean sel = checkIds.get(i)
                    .equals(currentVoice);
            checkViews.get(i).setVisibility(sel
                    ? View.VISIBLE : View.INVISIBLE);
            if (i < badgeViews.size()) {
                badgeViews.get(i).setVisibility(sel
                        ? View.VISIBLE : View.GONE);
            }
            if (i < rowViews.size()) {
                rowViews.get(i).setBackground(sel
                        ? SettingsUi.rounded(
                                SettingsUi.ICON_BG, dp(14))
                        : null);
            }
        }
        refreshSectionStatus();
    }

    /** 选中落盘（通道侧 aiTtsVoice）+ 镜像同步 +
     *  直走自带 Key 腿试听。 */
    private void selectVoice(String voice) {
        currentVoice = voice;
        aiPrefs().edit()
                .putString("aiTtsVoice", voice).commit();
        OwnKeyTtsBridge.syncMirror(this, "pick");
        paintChecks();
        FileLog.i("OwnKeyTts voice pick -> "
                + OwnKeyTts.voiceLogTagForModel(
                        ttsModel, voice,
                        aiPrefs().getString(
                                "aiTtsClones", ""))
                + " model=" + ttsModel);
        try {
            Intent it = new Intent(
                    VoiceAnnouncer.ACTION_OWNKEY_TTS_TEST);
            it.setPackage("com.android.systemui");
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    // ————— v1155: 逐行试听 —————

    private void registerTestResultReceiver() {
        if (testResultReceiver != null) {
            return;
        }
        testResultReceiver =
                new android.content.BroadcastReceiver() {
                    @Override
                    public void onReceive(
                            android.content.Context c,
                            Intent intent) {
                        if (intent == null) {
                            return;
                        }
                        long id = intent.getLongExtra(
                                "testId", 0L);
                        if (id == 0
                                || id != pendingTestId) {
                            return;
                        }
                        boolean ok = intent
                                .getBooleanExtra("ok",
                                        false);
                        String via = intent
                                .getStringExtra("via");
                        String why = intent
                                .getStringExtra("why");
                        String msg = intent
                                .getStringExtra("msg");
                        onTestResult(ok,
                                via == null ? "" : via,
                                why == null ? "" : why,
                                msg == null ? "" : msg);
                    }
                };
        try {
            android.content.IntentFilter filter =
                    new android.content.IntentFilter(
                            VoiceAnnouncer
                                    .ACTION_OWNKEY_TTS_TEST_RESULT);
            try {
                java.lang.reflect.Method m =
                        android.content.Context.class
                                .getMethod(
                                        "registerReceiver",
                                        android.content
                                                .BroadcastReceiver.class,
                                        android.content
                                                .IntentFilter.class,
                                        int.class);
                // 2 = RECEIVER_EXPORTED
                m.invoke(this, testResultReceiver,
                        filter, Integer.valueOf(2));
            } catch (Throwable t) {
                registerReceiver(testResultReceiver,
                        filter);
            }
        } catch (Throwable t) {
            FileLog.i("AiTtsVoice test receiver fail "
                    + t);
        }
    }

    /** 发起一单逐行试听：广播带 voice（听这一行）
     *  + testId（等回执）；60 秒没回执按超时收尾
     *  （v1196：试听合成等待 50 秒 + 播放余量）。 */
    private void previewVoice(final String voice,
            final String name, final TextView btn) {
        if (pendingTestId != 0) {
            Toast.makeText(this,
                    "上一个试听还在进行，先等它播完",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        pendingTestId = System.currentTimeMillis()
                * 10 + (++testSeq % 10);
        pendingName = name;
        pendingBtn = btn;
        if (btn != null) {
            btn.setText("试听中…");
            btn.setEnabled(false);
        }
        setTestStatus("试听中：" + name
                + "（自带 Key 通道合成中…）");
        FileLog.i("OwnKeyTts page-test start voice="
                + OwnKeyTts.voiceLogTagForModel(
                        ttsModel, voice,
                        aiPrefs().getString(
                                "aiTtsClones", ""))
                + " model=" + ttsModel
                + " testId=" + pendingTestId);
        try {
            Intent it = new Intent(
                    VoiceAnnouncer
                            .ACTION_OWNKEY_TTS_TEST);
            it.setPackage("com.android.systemui");
            it.putExtra("voice", voice);
            it.putExtra("testId", pendingTestId);
            sendBroadcast(it);
        } catch (Throwable t) {
            finishTest(false, "", "send-fail",
                    String.valueOf(t));
            return;
        }
        final long myId = pendingTestId;
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (pendingTestId == myId) {
                    finishTest(false, "", "timeout",
                            "60 秒没等到回执——可能合成"
                                    + "端卡住，详情看导出"
                                    + "日志的 OwnKeyTts 行");
                }
            }
        }, 60000);
    }

    private void onTestResult(boolean ok, String via,
            String why, String msg) {
        if (ok) {
            String name = pendingName;
            clearPending();
            setTestStatus("试听已播放：" + name
                    + "（自带 Key 通道 · " + ttsModel
                    + "）");
            return;
        }
        String detail = !msg.isEmpty() ? msg : why;
        if ("system".equals(via)) {
            detail = "自带 Key 合成失败"
                    + (detail.isEmpty() ? ""
                            : "：" + detail)
                    + "。刚才出声的是系统语音顶替的，"
                    + "不是这个音色。";
        } else if (detail.isEmpty()) {
            detail = "没有更多原因（详情看导出日志"
                    + "的 OwnKeyTts 行）";
        }
        finishTest(false, via, why, detail);
    }

    private void finishTest(boolean ok, String via,
            String why, String detail) {
        String name = pendingName;
        clearPending();
        setTestStatus("试听失败：" + name + "（"
                + detail + "）");
        showMsg("试听失败", "音色：" + name + "\n"
                + detail);
    }

    private void clearPending() {
        pendingTestId = 0;
        pendingName = "";
        if (pendingBtn != null) {
            pendingBtn.setText("试听");
            pendingBtn.setEnabled(true);
            pendingBtn = null;
        }
    }

    // ————— v1155: 手填音色 ID（非 Cosy 模型） —————

    private void buildManualVoice(LinearLayout parent) {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(13), dp(14),
                dp(13));
        TextView intro = new TextView(this);
        intro.setText("平台侧音色 ID 原样填（合成时"
                + "按当前模型 " + ttsModel + " 送出）。"
                + "填好点保存即成为当前音色。");
        intro.setTextSize(12.5f);
        intro.setTextColor(SUB);
        inner.addView(intro);
        // v1203: 输入框换 styledInput。
        final EditText idIn = SettingsUi.styledInput(this,
                "音色 ID");
        idIn.setSingleLine(true);
        LinearLayout.LayoutParams idLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        idLp.topMargin = dp(10);
        idIn.setLayoutParams(idLp);
        String stored = aiPrefs().getString(
                "aiTtsVoice", "");
        if (stored != null
                && !OwnKeyTts.isClone(stored.trim())
                && !OwnKeyTts.isPreset(
                        stored.trim())) {
            idIn.setText(stored.trim());
        }
        inner.addView(idIn);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(10);
        btnRow.setLayoutParams(brlp);
        // v1203: 次行动 softBtn、主行动 primaryBtn。
        final TextView manualTestBtn =
                SettingsUi.softBtn(this, "试听");
        manualTestBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String id = idIn.getText()
                                .toString().trim();
                        if (id.isEmpty()) {
                            Toast.makeText(
                                    AiTtsVoiceActivity.this,
                                    "先填音色 ID",
                                    Toast.LENGTH_SHORT)
                                    .show();
                            return;
                        }
                        previewVoice(id, "手填音色",
                                manualTestBtn);
                    }
                });
        btnRow.addView(manualTestBtn);
        TextView saveBtn = SettingsUi.primaryBtn(this,
                "保存为当前音色");
        LinearLayout.LayoutParams svLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.leftMargin = dp(10);
        saveBtn.setLayoutParams(svLp);
        saveBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String id = idIn.getText()
                                .toString().trim();
                        currentVoice = id;
                        aiPrefs().edit()
                                .putString("aiTtsVoice",
                                        id)
                                .commit();
                        OwnKeyTtsBridge.syncMirror(
                                AiTtsVoiceActivity.this,
                                "pick");
                        paintChecks();
                        Toast.makeText(
                                AiTtsVoiceActivity.this,
                                id.isEmpty()
                                        ? "已清空当前音色"
                                        : "已保存为当前音色",
                                Toast.LENGTH_SHORT)
                                .show();
                    }
                });
        btnRow.addView(saveBtn);
        inner.addView(btnRow);
        manualStatus = statusView();
        addSection(parent, "tts_manual", "手填音色 ID",
                manualStatus, inner);
    }

    // ————— 上传克隆 —————

    private void buildUpload(LinearLayout parent) {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(13), dp(14),
                dp(13));
        TextView intro = new TextView(this);
        intro.setText("选一段 8–10 秒、发音清晰、没有"
                + "背景噪声的人声，上传到你的硅基流动账"
                + "号生成专属音色。账号未实名时平台会拒"
                + "绝，报错会原样显示。");
        intro.setTextSize(12.5f);
        intro.setTextColor(SUB);
        inner.addView(intro);
        // v1203: 输入框换 styledInput。
        cloneNameIn = SettingsUi.styledInput(this,
                "音色名（如：我的声音）");
        cloneNameIn.setSingleLine(true);
        LinearLayout.LayoutParams cnLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cnLp.topMargin = dp(10);
        cloneNameIn.setLayoutParams(cnLp);
        inner.addView(cloneNameIn);
        cloneTextIn = SettingsUi.styledInput(this,
                "参考文本（音频里念的那句话，一字不差）");
        LinearLayout.LayoutParams ctLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ctLp.topMargin = dp(8);
        cloneTextIn.setLayoutParams(ctLp);
        inner.addView(cloneTextIn);
        LinearLayout fileRow = new LinearLayout(this);
        fileRow.setOrientation(LinearLayout.HORIZONTAL);
        fileRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams frlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        frlp.topMargin = dp(8);
        fileRow.setLayoutParams(frlp);
        pickedFileVal = new TextView(this);
        pickedFileVal.setText("未选音频文件");
        pickedFileVal.setTextSize(13.5f);
        pickedFileVal.setTextColor(SUB);
        pickedFileVal.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        fileRow.addView(pickedFileVal);
        // v1203: 次行动 softBtn。
        TextView pickBtn = SettingsUi.softBtn(this,
                "选择音频");
        pickBtn.setPadding(dp(14), dp(6), dp(14),
                dp(6));
        pickBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickAudio();
                    }
                });
        fileRow.addView(pickBtn);
        inner.addView(fileRow);
        // v1203: 主行动 primaryBtn。
        uploadBtn = SettingsUi.primaryBtn(this,
                "上传生成音色");
        LinearLayout.LayoutParams ublp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ublp.topMargin = dp(12);
        uploadBtn.setLayoutParams(ublp);
        uploadBtn.setPadding(0, dp(12), 0, dp(12));
        uploadBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startUpload();
                    }
                });
        inner.addView(uploadBtn);
        uploadStatus = statusView();
        addSection(parent, "tts_upload", "上传克隆",
                uploadStatus, inner);
    }

    private void pickAudio() {
        try {
            Intent it = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("audio/*");
            startActivityForResult(it, REQ_PICK_AUDIO);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开文件选择器",
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res,
            Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK_AUDIO || res != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        pickedAudio = data.getData();
        try {
            pickedMime = getContentResolver()
                    .getType(pickedAudio);
        } catch (Throwable ignored) {
            pickedMime = "";
        }
        if (pickedMime == null) {
            pickedMime = "";
        }
        String name = "已选音频";
        try {
            android.database.Cursor c =
                    getContentResolver().query(
                            pickedAudio, null, null, null,
                            null);
            if (c != null) {
                int idx = c.getColumnIndex(
                        android.provider
                                .OpenableColumns
                                .DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    String dn = c.getString(idx);
                    if (dn != null && !dn.isEmpty()) {
                        name = dn;
                    }
                }
                c.close();
            }
        } catch (Throwable ignored) {
        }
        pickedFileVal.setText(name);
        pickedFileVal.setTextColor(INK);
        refreshSectionStatus();
    }

    private void startUpload() {
        if (uploading) {
            return;
        }
        final String name = cloneNameIn.getText()
                .toString().trim();
        final String text = cloneTextIn.getText()
                .toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "先给音色起个名",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (text.isEmpty()) {
            Toast.makeText(this,
                    "要填参考文本（音频里念的那句话）",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (pickedAudio == null) {
            Toast.makeText(this, "先选一段音频",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final byte[] audio;
        try {
            InputStream in = getContentResolver()
                    .openInputStream(pickedAudio);
            if (in == null) {
                throw new IllegalStateException(
                        "读不到所选文件");
            }
            ByteArrayOutputStream bos =
                    new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 12 * 1024 * 1024) {
                    throw new IllegalStateException(
                            "文件太大（参考音频只要 8–10 秒）");
                }
            }
            in.close();
            audio = bos.toByteArray();
        } catch (Throwable t) {
            showMsg("读取音频失败", String.valueOf(t));
            return;
        }
        if (audio.length == 0) {
            showMsg("读取音频失败", "文件是空的");
            return;
        }
        uploading = true;
        uploadBtn.setText("上传中…");
        final String mime = pickedMime;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final OwnKeyTtsBridge.CloneResult r =
                        OwnKeyTtsBridge.uploadClone(
                                AiTtsVoiceActivity.this,
                                audio, mime, name, text);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        uploading = false;
                        uploadBtn.setText("上传生成音色");
                        if (r.ok) {
                            String clones =
                                    OwnKeyTts.cloneAdd(
                                            aiPrefs()
                                                    .getString(
                                                            "aiTtsClones",
                                                            ""),
                                            name, r.uri);
                            aiPrefs().edit()
                                    .putString(
                                            "aiTtsClones",
                                            clones)
                                    .commit();
                            Toast.makeText(
                                    AiTtsVoiceActivity.this,
                                    "克隆音色已生成",
                                    Toast.LENGTH_SHORT)
                                    .show();
                            rebuild();
                            selectVoice(r.uri);
                        } else {
                            showMsg("上传失败",
                                    r.msg.isEmpty()
                                            ? "平台没给原因"
                                            : r.msg);
                        }
                    }
                });
            }
        }, "CloneUpload").start();
    }

    private void confirmDeleteClone(
            final String uri) {
        String clones = aiPrefs().getString(
                "aiTtsClones", "");
        String name = OwnKeyTts.cloneName(clones, uri);
        // v1203: 确认弹窗换底部弹窗（删除
        // danger=true，红字次形保留语义）。
        SettingsUi.showConfirm(this, "删除克隆音色",
                "「" + (name == null || name.isEmpty()
                        ? "克隆音色" : name)
                        + "」会从你的硅基流动账号里删除，"
                        + "删了要重新上传才能再建。",
                "删除", true, new Runnable() {
                    @Override
                    public void run() {
                        doDeleteClone(uri);
                    }
                });
    }

    private void doDeleteClone(final String uri) {
        Toast.makeText(this, "删除中…",
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final OwnKeyTtsBridge.CloneResult r =
                        OwnKeyTtsBridge.deleteClone(
                                AiTtsVoiceActivity.this,
                                uri);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (r.ok) {
                            String clones =
                                    OwnKeyTts.cloneRemove(
                                            aiPrefs()
                                                    .getString(
                                                            "aiTtsClones",
                                                            ""),
                                            uri);
                            SharedPreferences.Editor e =
                                    aiPrefs().edit()
                                            .putString(
                                                    "aiTtsClones",
                                                    clones);
                            if (uri.equals(
                                    currentVoice)) {
                                e.putString(
                                        "aiTtsVoice",
                                        OwnKeyTts
                                                .VOICE_DEFAULT);
                                currentVoice =
                                        OwnKeyTts
                                                .VOICE_DEFAULT;
                            }
                            e.commit();
                            OwnKeyTtsBridge.syncMirror(
                                    AiTtsVoiceActivity.this,
                                    "pick");
                            Toast.makeText(
                                    AiTtsVoiceActivity.this,
                                    "已删除",
                                    Toast.LENGTH_SHORT)
                                    .show();
                            rebuild();
                        } else {
                            showMsg("删除失败",
                                    r.msg.isEmpty()
                                            ? "平台没给原因"
                                            : r.msg);
                        }
                    }
                });
            }
        }, "CloneDelete").start();
    }

    private void showMsg(String title, String msg) {
        try {
            // v1203: 提示弹窗换底部弹窗。
            SettingsUi.showConfirm(this, title, msg,
                    "知道了", false, null);
        } catch (Throwable ignored) {
            Toast.makeText(this, title + "：" + msg,
                    Toast.LENGTH_LONG).show();
        }
    }

    // ————— 通用小件（VoiceSpeakerActivity 同款） —————

    private LinearLayout whiteCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // v1203: 白卡 r20 无描边（SettingsUi.cardBg）。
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
