package com.chenan.flymebobo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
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
 * 入动画（整页上滑 12dp/淡入 280ms，页头先、两张
 * 分组卡依次、页底钮最后，每张延迟约 45ms 上浮
 * 8dp 淡入，只播首次创建）。 */
public class PromptSettingsActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TINT = Color.rgb(230, 245, 242);
    private static final int INK = Color.rgb(30, 41, 59);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int HAIR = Color.rgb(226, 232, 240);
    private static final int PAGE_BG = Color.rgb(245, 247, 250);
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
     * 直接对用户说话的心语播报（第二人称），归前者。 */
    private static final Item[] ITEMS = {
            new Item("对你说话的", "摘要",
                    AiPrompts.KEY_SUMMARY,
                    NotificationService.SUMMARY_PROMPT_DEFAULT),
            new Item("对你说话的", "早报",
                    AiPrompts.KEY_MORNING,
                    AiPrompts.MORNING_DEFAULT),
            new Item("对你说话的", "昨日回顾",
                    AiPrompts.KEY_DIGEST,
                    AiPrompts.DIGEST_DEFAULT),
            new Item("对你说话的", "每周回顾",
                    AiPrompts.KEY_WEEKLY,
                    AiPrompts.WEEKLY_DEFAULT),
            new Item("对你说话的", "主动提醒",
                    AiPrompts.KEY_NUDGE,
                    AiPrompts.NUDGE_DEFAULT),
            new Item("对你说话的", "今日心语",
                    AiPrompts.KEY_TODAY,
                    AiPrompts.TODAY_DEFAULT),
            new Item("埋头干活的", "待办提取",
                    AiPrompts.KEY_TODO,
                    AiPrompts.TODO_DEFAULT),
            new Item("埋头干活的", "语义打标",
                    AiPrompts.KEY_TAGS,
                    AiPrompts.TAGS_DEFAULT),
            new Item("埋头干活的", "记忆本更新",
                    AiPrompts.KEY_MEMORY,
                    AiPrompts.MEMORY_DEFAULT),
            new Item("埋头干活的", "信息核对",
                    AiPrompts.KEY_INFO,
                    AiPrompts.INFO_DEFAULT),
            new Item("埋头干活的", "手动识别",
                    AiPrompts.KEY_MANUAL,
                    AiPrompts.MANUAL_DEFAULT),
            new Item("埋头干活的", "歌词",
                    AiPrompts.KEY_LYRIC,
                    AiPrompts.LYRIC_DEFAULT),
    };

    private static final class Holder {
        Item item;
        TextView preview;
        TextView badge;
        TextView chev;
        EditText input;
        LinearLayout editor;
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
        prefs = getSharedPreferences(AiPrompts.PREFS,
                MODE_PRIVATE);
        root = new ScrollView(this);
        root.setBackgroundColor(PAGE_BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                statusBarHeight() + dp(14), dp(16),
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
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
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
        header.addView(back);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("提示词");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(title);
        TextView head = new TextView(this);
        head.setText("点开一条编辑；留空则用默认词");
        head.setTextSize(12.5f);
        head.setTextColor(SUB);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(3);
        head.setLayoutParams(hlp);
        texts.addView(head);
        header.addView(texts,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        box.addView(header);
        String lastGroup = null;
        LinearLayout card = null;
        boolean firstInCard = true;
        for (final Item it : ITEMS) {
            if (!it.group.equals(lastGroup)) {
                lastGroup = it.group;
                TextView g = new TextView(this);
                g.setText(it.group);
                g.setTextSize(12.5f);
                g.setTextColor(SUB);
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
        buildClearAll();
    }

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
        texts.addView(name);
        hd.preview = new TextView(this);
        hd.preview.setTextSize(12);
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
        hd.badge = new TextView(this);
        hd.badge.setTextSize(11);
        hd.badge.setPadding(dp(7), dp(2), dp(7), dp(2));
        row.addView(hd.badge);
        hd.chev = new TextView(this);
        hd.chev.setText("▾");
        hd.chev.setTextSize(13);
        hd.chev.setTextColor(SUB);
        hd.chev.setPadding(dp(8), 0, 0, 0);
        hd.chev.setRotation(-90f);
        row.addView(hd.chev);
        card.addView(row);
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
        final EditText in = new EditText(this);
        in.setHint("默认：" + it.def);
        in.setText(prefs.getString(it.key, ""));
        in.setTextSize(13);
        in.setTextColor(INK);
        in.setHintTextColor(SUB);
        in.setSingleLine(false);
        in.setMinLines(3);
        in.setMaxLines(8);
        in.setGravity(Gravity.TOP | Gravity.START);
        in.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_FLAG_MULTI_LINE);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setColor(Color.rgb(248, 250, 252));
        ibg.setCornerRadius(dp(10));
        ibg.setStroke(dp(1), Color.rgb(203, 213, 225));
        in.setBackground(ibg);
        in.setPadding(dp(10), dp(8), dp(10), dp(8));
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
        TextView restore = new TextView(this);
        restore.setText("恢复默认");
        restore.setTextSize(12.5f);
        restore.setTextColor(SUB);
        restore.setPadding(dp(8), dp(4), dp(4), dp(4));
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
        TextView save = new TextView(this);
        save.setText("保存");
        save.setTextSize(13);
        save.setTextColor(TEAL);
        save.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        save.setPadding(dp(10), dp(4), 0, dp(4));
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
    }

    /** 目录行状态只认已存值：存了非空 = 已改（显其
     * 首句），否则默认（显默认词首句）。 */
    private void refreshRow(Holder hd) {
        String stored = prefs.getString(hd.item.key, "");
        boolean custom = stored != null
                && !stored.trim().isEmpty();
        hd.badge.setText(custom ? "已改" : "默认");
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(custom ? TINT : BADGE_OFF);
        bbg.setCornerRadius(dp(999));
        hd.badge.setBackground(bbg);
        hd.badge.setTextColor(custom ? TEAL : SUB);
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
                        new AlertDialog.Builder(
                                PromptSettingsActivity.this)
                                .setTitle("全部恢复默认")
                                .setMessage("所有项目的自定义"
                                        + "提示词都会清掉，回到"
                                        + "内置默认。")
                                .setNegativeButton("取消", null)
                                .setPositiveButton("恢复",
                                        new DialogInterface
                                                .OnClickListener() {
                                            @Override
                                            public void onClick(
                                                    DialogInterface d,
                                                    int w) {
                                                clearAllNow();
                                            }
                                        })
                                .show();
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
