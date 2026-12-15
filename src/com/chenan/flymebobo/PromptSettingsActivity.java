package com.chenan.flymebobo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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

import java.util.ArrayList;
import java.util.List;

/** 提示词页。v662 初版（全条目平铺 + 底部统一保存）；
 * v910 按 wei 批准预览（ji-yi-ben-yu-ti-shi-ci-ye-
 * mian-zhong-xin-she-ji-yu-lan）重做版式：条目收成
 * 目录行（名称 + 首句预览 + 默认/已改标 + 箭头），
 * 分「对你说话的 / 埋头干活的」两组白卡，点开就地
 * 展开编辑区，同时只开一条。键、默认词常量、存取
 * 口径（留空 = 用默认、保存写 trim 后文本）一字未
 * 改；因全局保存钮随版式取消，「保存」改逐条写本
 * 条键、「全部恢复默认」改确认后即时清全部键（见
 * 类内注）。编辑区 View 常驻、收起只改可见性，编到
 * 一半切去别的条目草稿不丢。保存写 flymebobo_ai，
 * NS 每次请求现读现用。
 * v913：全沉浸（去系统标题栏大黑边、状态栏透明沉
 * 浸 + 顶部补状态栏高、页头补标题与返回箭头）+ 进
 * 入动画（整页上滑 12dp/淡入 280ms，页头先、三张
 * 分组卡依次、页底钮最后，每张延迟约 45ms 上浮
 * 8dp 淡入，只播首次创建）。v1250：分组三张卡
 * （摘要自成一组，见 ITEMS 注）。 */
public class PromptSettingsActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TINT = Color.rgb(230, 245, 241);
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int HAIR = SettingsUi.LINE;
    private static final int PAGE_BG = SettingsUi.BG;
    private static final int RED = Color.rgb(220, 38, 38);
    private static final int BADGE_OFF =
            Color.rgb(238, 238, 238);

    private static final class Item {
        final String group;
        final String label;
        final String key;
        final String def;

        Item(String group, String label, String key,
                String def) {
            this.group = group;
            this.label = label;
            this.key = key;
            this.def = def;
        }
    }

    /** 分组按用途定版（wei 预览）：播报类归「对你说
     * 话的」，纯干活类归「埋头干活的」。今日心语是
     * 直接对用户说话的心语播报（第二人称），归前者。
     * v1250: 摘要独立成大类（wei 2026-12-14 定「摘
     * 要是摘要、不归心语」）——摘要提示词自成一
     * 组「摘要」，不再挂「对你说话的」组里；键、
     * 默认词、人设与称呼口径一字未改。 */
    private static final Item[] ITEMS = {
            new Item("摘要", "摘要",
                    AiPrompts.KEY_SUMMARY,
                    NotificationService.SUMMARY_PROMPT_DEFAULT),
            new Item("对你说话的", "昨日回顾",
                    AiPrompts.KEY_DIGEST,
                    AiPrompts.DIGEST_DEFAULT),
            new Item("对你说话的", "每周回顾",
                    AiPrompts.KEY_WEEKLY,
                    AiPrompts.WEEKLY_DEFAULT),
            new Item("对你说话的", "心语 · 主词",
                    AiPrompts.KEY_XINYU,
                    AiPrompts.XINYU_DEFAULT),
            new Item("对你说话的", "心语简报 · 闲话",
                    AiPrompts.KEY_TODAY,
                    AiPrompts.TODAY_DEFAULT),
            new Item("对你说话的", "心语简报 · 傍晚巡检",
                    AiPrompts.KEY_NUDGE,
                    AiPrompts.NUDGE_DEFAULT),
            new Item("对你说话的", "心语简报 · 下班",
                    AiPrompts.KEY_WORKOFF,
                    AiPrompts.WORKOFF_DEFAULT),
            new Item("对你说话的", "心语简报 · 出门",
                    AiPrompts.KEY_DEPART,
                    AiPrompts.DEPART_DEFAULT),
            new Item("对你说话的", "心语简报 · 在司关心",
                    AiPrompts.KEY_CARE,
                    AiPrompts.CARE_DEFAULT),
            new Item("对你说话的", "心语简报 · 吃饭",
                    AiPrompts.KEY_MEAL,
                    AiPrompts.MEAL_DEFAULT),
            new Item("对你说话的", "心语简报 · 回家路上",
                    AiPrompts.KEY_COMMUTE,
                    AiPrompts.COMMUTE_DEFAULT),
            new Item("对你说话的", "心语简报 · 睡前",
                    AiPrompts.KEY_BEDTIME,
                    AiPrompts.BEDTIME_DEFAULT),
            new Item("对你说话的", "心语简报 · 附近推荐",
                    AiPrompts.KEY_LEISURE,
                    AiPrompts.LEISURE_DEFAULT),
            new Item("埋头干活的", "待办提取",
                    AiPrompts.KEY_TODO,
                    AiPrompts.TODO_DEFAULT),
            new Item("埋头干活的", "语义打标",
                    AiPrompts.KEY_TAGS,
                    AiPrompts.TAGS_DEFAULT),
            new Item("埋头干活的", "记忆本更新",
                    AiPrompts.KEY_MEMORY,
                    AiPrompts.MEMORY_DEFAULT),
            new Item("埋头干活的", "手动识别",
                    AiPrompts.KEY_MANUAL,
                    AiPrompts.MANUAL_DEFAULT),
            new Item("埋头干活的", "歌词",
                    AiPrompts.KEY_LYRIC,
                    AiPrompts.LYRIC_DEFAULT),
            new Item("对你说话的", "心语简报 · 恶劣天气",
                    AiPrompts.KEY_SEVERE_WX,
                    AiPrompts.SEVERE_WX_DEFAULT),
            new Item("对你说话的", "心语简报 · 到家问候",
                    AiPrompts.KEY_HOME_GREET,
                    AiPrompts.HOME_GREET_DEFAULT),
            new Item("对你说话的", "心语简报 · 待办提醒",
                    AiPrompts.KEY_TODOAI,
                    AiPrompts.TODOAI_DEFAULT),
            // v1262: 天气预报 AI 推荐提示词（单独一键，
            // 提示词页可改）。
            new Item("对你说话的", "心语简报 · 天气预报推荐",
                    AiPrompts.KEY_WX_ADVICE,
                    AiPrompts.WX_ADVICE_DEFAULT),
            // v1268: 播报润色提示词（固定模板播报先交
            // 心语写一句再念；提醒类与通知播报各一键）。
            new Item("对你说话的", "心语简报 · 播报润色（提醒）",
                    AiPrompts.KEY_POLISH_REMIND,
                    AiPrompts.POLISH_REMIND_DEFAULT),
            new Item("对你说话的", "心语简报 · 播报润色（通知）",
                    AiPrompts.KEY_POLISH_NOTIF,
                    AiPrompts.POLISH_NOTIF_DEFAULT),
            // v1254: 10 条新功能场景简报（wei 2026-12-14
            // 定「全部都加」）——点开是方案 §四.2 的
            // 默认词，可改可存；场景 id 见 XinyuCls.
            // NEW_IDS，出声走心语发声一扇门。v1257:
            // 12 条并入场景心语，每条 aiCls_<场景 id>
            // 开关已撤、由场景心语统一管理，简报键留着。
            new Item("对你说话的", "心语简报 · 常听推荐",
                    AiPrompts.KEY_LISTEN,
                    AiPrompts.LISTEN_DEFAULT),
            new Item("对你说话的", "心语简报 · 补货提醒",
                    AiPrompts.KEY_RESTOCK,
                    AiPrompts.RESTOCK_DEFAULT),
            new Item("对你说话的", "心语简报 · 出门前通勤提醒",
                    AiPrompts.KEY_GOWORK,
                    AiPrompts.GOWORK_DEFAULT),
            new Item("对你说话的", "心语简报 · 吃药喝水提醒",
                    AiPrompts.KEY_MEDS,
                    AiPrompts.MEDS_DEFAULT),
            new Item("对你说话的", "心语简报 · 周末休闲推荐",
                    AiPrompts.KEY_WEEKEND,
                    AiPrompts.WEEKEND_DEFAULT),
            new Item("对你说话的", "心语简报 · 发薪日提醒",
                    AiPrompts.KEY_PAYDAY,
                    AiPrompts.PAYDAY_DEFAULT),
            new Item("对你说话的", "心语简报 · 商家到达转告",
                    AiPrompts.KEY_SHOP_ARRIVE,
                    AiPrompts.SHOP_ARRIVE_DEFAULT),
            new Item("对你说话的", "心语简报 · 久坐提醒",
                    AiPrompts.KEY_SIT_LONG,
                    AiPrompts.SIT_LONG_DEFAULT),
            new Item("对你说话的", "心语简报 · 常去的店到店提醒",
                    AiPrompts.KEY_SHOP_VISIT,
                    AiPrompts.SHOP_VISIT_DEFAULT),
            new Item("对你说话的", "心语简报 · 提醒别人复述",
                    AiPrompts.KEY_RELAY,
                    AiPrompts.RELAY_DEFAULT),
            // v1257: 信息核对归通知（wei 2026-12-15 定）——
            // 提示词跟着走，归到通知类目下；入口见
            // MainActivity 六类表（通知 › 信息核对）。
            new Item("通知", "信息核对",
                    AiPrompts.KEY_INFO,
                    AiPrompts.INFO_DEFAULT),
    };

    private static final class Holder {
        Item item;
        TextView preview;
        TextView badge;
        TextView chev;
        EditText input;
        LinearLayout editor;
        View row;
        boolean open;
    }

    private ScrollView root;
    private boolean enterPlayed;
    private LinearLayout box;
    private SharedPreferences prefs;
    private final List<Holder> holders = new ArrayList<>();
    private Holder openHolder;

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // v913 全沉浸：去系统标题栏（大黑边），状态
        // 栏透明、页面底色铺满，顶部内边距补状态栏
        // 高（MainActivity.applyEdgeToEdge 同口径）。
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("提示词");
        // v1008: 先跑说话组旧默认比对清除（一次性），
        // 本页展示/编辑读到的才是迁移后的值。
        AiPrompts.migrateSpeakingDefaults(this);
        // v1032: 打标词同理（排在说话组之后，共用
        // 版本标记）——标签体系换代后，本页打标词
        // 展示/编辑读到的是新默认或用户自定义。
        AiPrompts.migrateTagsDefault(this);
        // v1157: 记忆更新词同理（排在打标词之后，
        // 共用版本标记）——本页展示/编辑读到的是
        // 「不自动删除」新默认或用户自定义。
        AiPrompts.migrateMemoryDefault(this);
        AiPrompts.migrateXinyu1248Defaults(this);
        // v1254: 10 条新功能提示词同理（排在 1248
        // 之后，共用版本标记）——四份提示词存量旧
        // 默认清键后，本页读到的是新默认或用户自
        // 定义。
        AiPrompts.migrateXinyu1254Defaults(this);
        prefs = getSharedPreferences(AiPrompts.PREFS,
                MODE_PRIVATE);
        root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);
        render();
        playEnterAnimation();
    }

    /** v913: 状态栏 + 导航栏透明、内容延伸到两栏下
     * 方、状态栏图标深色（页面浅底）。 */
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

    /** v913 进入动画（照预览参数）：整页上滑约
     * 12dp + 淡入 280ms；页头先入场（30ms 起），其
     * 后分组标签 + 分组卡依次、页底按钮最后，每张
     * 延迟约 45ms、上浮约 8dp 淡入。只在首次创建播
     * 一次，页内展开/保存重渲染不重播。 */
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
        for (int i = 0; i < box.getChildCount(); i++) {
            View v = box.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(dp(8));
            v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(30L + i * 45L)
                    .setDuration(260)
                    .setInterpolator(
                            new DecelerateInterpolator())
                    .start();
        }
    }

    private void render() {
        box.removeAllViews();
        holders.clear();
        openHolder = null;
        // v913: 标题栏去掉后页头自带标题 + 返回箭头
        // （预览页头口径：标题「提示词」+ 小字说明）。
        // v1203: 页头换 SettingsUi.header（36 白
        // 返回钮 + 20 标题 + 12.5 副题）。
        LinearLayout header = SettingsUi.header(this,
                "提示词", "点开一条编辑；留空则用默认词");
        box.addView(header);
        String lastGroup = null;
        LinearLayout card = null;
        boolean firstInCard = true;
        for (final Item it : ITEMS) {
            if (!it.group.equals(lastGroup)) {
                lastGroup = it.group;
                TextView g = new TextView(this);
                g.setText(it.group);
                // v1203: 分组头加粗 14.5 墨色。
                g.setTextSize(14.5f);
                g.setTextColor(INK);
                g.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
                LinearLayout.LayoutParams glp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                glp.topMargin = dp(18);
                g.setLayoutParams(glp);
                box.addView(g);
                card = whiteCard();
                box.addView(card);
                firstInCard = true;
            }
            if (!firstInCard) {
                card.addView(hairline());
            }
            firstInCard = false;
            buildRow(card, it);
        }
        // v1203: 展开条目记住——上次展开的那条
        // 进页自动展开（同时只开一条口径保留，
        // 存的是条目 key、落 uistate 小账）。
        String openKey = getSharedPreferences(
                "flymebobo_uistate", MODE_PRIVATE)
                .getString("fold_prompt_open_key", "");
        String focus = getIntent() == null ? null
                : getIntent().getStringExtra("mode");
        if ("summary".equals(focus)) {
            openKey = AiPrompts.KEY_SUMMARY;
        } else if ("xinyu".equals(focus)) {
            openKey = AiPrompts.KEY_XINYU;
        } else if ("work".equals(focus)) {
            openKey = AiPrompts.KEY_TAGS;
        }
        if (openKey != null && !openKey.isEmpty()) {
            for (Holder hd : holders) {
                if (openKey.equals(hd.item.key)) {
                    toggle(hd);
                    if (focus != null && hd.row != null) {
                        final View target = hd.row;
                        root.post(new Runnable() {
                            @Override
                            public void run() {
                                root.smoothScrollTo(0,
                                        Math.max(0, target.getTop()
                                                - dp(80)));
                            }
                        });
                    }
                    break;
                }
            }
        }
        buildClearAll();
    }

    private LinearLayout whiteCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // v1203: 白卡 r20 无描边（预览定版）。
        card.setBackground(SettingsUi.cardBg(this));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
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
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        h.setLayoutParams(lp);
        return h;
    }

    private void buildRow(LinearLayout card,
            final Item it) {
        final Holder hd = new Holder();
        hd.item = it;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(it.label);
        name.setTextSize(15);
        name.setTextColor(INK);
        // v1203: 行名加粗（标题 15 粗）。
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        texts.addView(name);
        hd.preview = new TextView(this);
        hd.preview.setTextSize(12.5f);
        hd.preview.setTextColor(SUB);
        hd.preview.setSingleLine(true);
        hd.preview.setEllipsize(
                TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams plp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(2);
        hd.preview.setLayoutParams(plp);
        texts.addView(hd.preview);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        // v1203: 状态标 badge 化（refreshRow 换文案
        // 与配色，形态走 SettingsUi.badge）。
        hd.badge = SettingsUi.badge(this, "默认");
        row.addView(hd.badge);
        hd.chev = new TextView(this);
        hd.chev.setText("▾");
        hd.chev.setTextSize(13);
        hd.chev.setTextColor(SUB);
        hd.chev.setPadding(dp(8), 0, 0, 0);
        hd.chev.setRotation(-90f);
        row.addView(hd.chev);
        card.addView(row);
        hd.row = row;
        hd.editor = buildEditor(it, hd);
        hd.editor.setVisibility(View.GONE);
        card.addView(hd.editor);
        holders.add(hd);
        refreshRow(hd);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle(hd);
            }
        });
    }

    private LinearLayout buildEditor(final Item it,
            final Holder hd) {
        LinearLayout ed = new LinearLayout(this);
        ed.setOrientation(LinearLayout.VERTICAL);
        ed.setPadding(dp(16), 0, dp(16), dp(12));
        // v1203: 编辑输入框换 styledInput（白底
        // 圆角 12 + 细边）。
        final EditText in = SettingsUi.styledInput(
                this, "默认：" + it.def);
        in.setText(prefs.getString(it.key, ""));
        in.setTextSize(13);
        in.setSingleLine(false);
        in.setMinLines(3);
        in.setMaxLines(8);
        in.setGravity(Gravity.TOP | Gravity.START);
        in.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_FLAG_MULTI_LINE);
        ed.addView(in);
        hd.input = in;
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        sub.setLayoutParams(slp);
        final TextView count = new TextView(this);
        count.setTextSize(11.5f);
        count.setTextColor(SUB);
        count.setText(in.getText().length() + " 字");
        sub.addView(count, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        // v1203: 「恢复默认」softBtn、「保存」
        // primaryBtn。
        TextView restore = SettingsUi.softBtn(this,
                "恢复默认");
        restore.setTextSize(12.5f);
        restore.setPadding(dp(14), dp(6), dp(14), dp(6));
        restore.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // 与旧版同口径：只清编辑框（回
                        // 到留空 = 默认），点保存才落盘。
                        in.setText("");
                    }
                });
        sub.addView(restore);
        TextView save = SettingsUi.primaryBtn(this,
                "保存");
        save.setTextSize(13);
        save.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout.LayoutParams svlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        svlp.leftMargin = dp(8);
        save.setLayoutParams(svlp);
        save.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        prefs.edit().putString(it.key,
                                in.getText().toString()
                                        .trim()).apply();
                        refreshRow(hd);
                        toggle(hd);
                        Toast.makeText(
                                PromptSettingsActivity.this,
                                "提示词已保存",
                                Toast.LENGTH_SHORT).show();
                    }
                });
        sub.addView(save);
        ed.addView(sub);
        in.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s,
                    int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s,
                    int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                count.setText(s.length() + " 字");
            }
        });
        return ed;
    }

    /** 同时只展开一条；收起只改可见性，编辑器与其
     * 草稿都留着，切回来原样还在。 */
    private void toggle(Holder hd) {
        if (hd.open) {
            hd.open = false;
            hd.editor.setVisibility(View.GONE);
            hd.chev.setRotation(-90f);
            if (openHolder == hd) {
                openHolder = null;
            }
            rememberOpen();
            return;
        }
        if (openHolder != null && openHolder != hd) {
            openHolder.open = false;
            openHolder.editor.setVisibility(View.GONE);
            openHolder.chev.setRotation(-90f);
        }
        hd.open = true;
        hd.editor.setVisibility(View.VISIBLE);
        hd.chev.setRotation(0f);
        openHolder = hd;
        rememberOpen();
    }

    /** v1203: 当前展开条目 key 落 uistate 小账
     *  （无展开存空串）；同时只开一条不变。 */
    private void rememberOpen() {
        getSharedPreferences("flymebobo_uistate",
                MODE_PRIVATE).edit()
                .putString("fold_prompt_open_key",
                        openHolder == null ? ""
                                : openHolder.item.key)
                .apply();
    }

    /** 目录行状态只认已存值：存了非空 = 已改（显其
     * 首句），否则默认（显默认词首句）。 */
    private void refreshRow(Holder hd) {
        String stored = prefs.getString(hd.item.key, "");
        boolean custom = stored != null
                && !stored.trim().isEmpty();
        hd.badge.setText(custom ? "已改" : "默认");
        // v1203: 已改=青绿浅底深青字、默认=页底
        // 灰字（badge 形态）。
        hd.badge.setBackground(SettingsUi.rounded(
                custom ? SettingsUi.ICON_BG
                        : SettingsUi.BG, dp(999)));
        hd.badge.setTextColor(custom
                ? SettingsUi.TEAL_D : SUB);
        hd.preview.setText(firstSentence(custom
                ? stored : hd.item.def));
    }

    private String firstSentence(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        int cut = t.length();
        int nl = t.indexOf('\n');
        if (nl >= 0 && nl < cut) {
            cut = nl;
        }
        int dot = t.indexOf('。');
        if (dot >= 0 && dot + 1 < cut) {
            cut = dot + 1;
        }
        return t.substring(0, cut);
    }

    private void buildClearAll() {
        TextView clearAll = new TextView(this);
        clearAll.setText("全部恢复默认");
        clearAll.setTextSize(13.5f);
        clearAll.setTextColor(RED);
        clearAll.setGravity(Gravity.CENTER);
        clearAll.setPadding(0, dp(14), 0, dp(4));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        clearAll.setLayoutParams(lp);
        box.addView(clearAll);
        clearAll.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1203: 清空确认换底部弹窗
                        // showConfirm(danger)。
                        SettingsUi.showConfirm(
                                PromptSettingsActivity.this,
                                "全部恢复默认",
                                "所有项目的自定义"
                                        + "提示词都会清掉，回到"
                                        + "内置默认。",
                                "恢复", true,
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        clearAllNow();
                                    }
                                });
                    }
                });
    }

    /** 旧版是清编辑框后等全局保存落盘；新版没有全
     * 局保存钮，确认后即时把全部键清成空（= 用默
     * 认）并刷新目录行，编辑框同步清空。 */
    private void clearAllNow() {
        SharedPreferences.Editor e = prefs.edit();
        for (Item it : ITEMS) {
            e.putString(it.key, "");
        }
        e.apply();
        for (Holder hd : holders) {
            hd.input.setText("");
            refreshRow(hd);
        }
        if (openHolder != null) {
            toggle(openHolder);
        }
    }
}
