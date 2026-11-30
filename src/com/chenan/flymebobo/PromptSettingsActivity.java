package com.chenan.flymebobo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** v662: 提示词页（AI 卡「提示词」进入，wei 预览
 * 定版）——所有 AI 项目的提示词逐项可改，留空用
 * 默认；风格与记忆本页一致（浅底、蓝灰字、蓝强调）。
 * 保存写 flymebobo_ai，NS 每次请求现读现用。 */
public class PromptSettingsActivity extends Activity {

    private static final int INK = Color.rgb(51, 65, 85);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int ACCENT = Color.rgb(37, 99, 235);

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

    private static final Item[] ITEMS = {
            new Item("摘要与打标", "收纳摘要",
                    AiPrompts.KEY_SUMMARY,
                    NotificationService.SUMMARY_PROMPT_DEFAULT),
            new Item("摘要与打标", "语义打标",
                    AiPrompts.KEY_TAGS,
                    AiPrompts.TAGS_DEFAULT),
            new Item("AI 管家", "每日早报",
                    AiPrompts.KEY_MORNING,
                    AiPrompts.MORNING_DEFAULT),
            new Item("AI 管家", "昨日回顾",
                    AiPrompts.KEY_DIGEST,
                    AiPrompts.DIGEST_DEFAULT),
            new Item("AI 管家", "每周回顾",
                    AiPrompts.KEY_WEEKLY,
                    AiPrompts.WEEKLY_DEFAULT),
            new Item("AI 管家", "主动提醒",
                    AiPrompts.KEY_NUDGE,
                    AiPrompts.NUDGE_DEFAULT),
            new Item("AI 管家", "今日心语",
                    AiPrompts.KEY_TODAY,
                    AiPrompts.TODAY_DEFAULT),
            new Item("AI 管家", "待办提取",
                    AiPrompts.KEY_TODO,
                    AiPrompts.TODO_DEFAULT),
            new Item("AI 管家", "记忆本",
                    AiPrompts.KEY_MEMORY,
                    AiPrompts.MEMORY_DEFAULT),
            new Item("信息与识别", "信息核对",
                    AiPrompts.KEY_INFO,
                    AiPrompts.INFO_DEFAULT),
            new Item("信息与识别", "手动识别",
                    AiPrompts.KEY_MANUAL,
                    AiPrompts.MANUAL_DEFAULT),
            new Item("其他", "歌词默写",
                    AiPrompts.KEY_LYRIC,
                    AiPrompts.LYRIC_DEFAULT),
    };

    private LinearLayout box;
    private final java.util.List<EditText> inputs =
            new java.util.ArrayList<>();
    private final java.util.List<TextView> badges =
            new java.util.ArrayList<>();

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setTitle("提示词");
        ScrollView sv = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(20));
        sv.addView(box);
        setContentView(sv);
        render();
    }

    private void render() {
        box.removeAllViews();
        inputs.clear();
        badges.clear();
        SharedPreferences prefs = getSharedPreferences(
                AiPrompts.PREFS, MODE_PRIVATE);
        TextView head = new TextView(this);
        head.setText("每一项留空就是用默认，改了点保存"
                + "生效。输出格式由程序兜底，改不坏。");
        head.setTextSize(13);
        head.setTextColor(SUB);
        box.addView(head);
        String lastGroup = null;
        for (final Item it : ITEMS) {
            if (!it.group.equals(lastGroup)) {
                lastGroup = it.group;
                TextView g = new TextView(this);
                g.setText(it.group);
                g.setTextSize(12.5f);
                g.setTextColor(SUB);
                g.setPadding(0, dp(16), 0, dp(2));
                box.addView(g);
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(this);
            label.setText(it.label);
            label.setTextSize(15);
            label.setTextColor(INK);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            final TextView badge = new TextView(this);
            badge.setTextSize(11.5f);
            badge.setTextColor(ACCENT);
            row.addView(badge);
            badges.add(badge);
            LinearLayout.LayoutParams rowLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(10);
            box.addView(row, rowLp);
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
            LinearLayout.LayoutParams inLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            inLp.topMargin = dp(6);
            box.addView(in, inLp);
            inputs.add(in);
            LinearLayout sub = new LinearLayout(this);
            sub.setOrientation(LinearLayout.HORIZONTAL);
            final TextView count = new TextView(this);
            count.setTextSize(11.5f);
            count.setTextColor(SUB);
            sub.addView(count, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            TextView restore = new TextView(this);
            restore.setText("恢复默认");
            restore.setTextSize(12);
            restore.setTextColor(ACCENT);
            restore.setPadding(dp(8), dp(2), 0, dp(2));
            restore.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            in.setText("");
                            refreshBadge(badge, in);
                        }
                    });
            sub.addView(restore);
            box.addView(sub);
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
                    refreshBadge(badge, in);
                }
            });
            count.setText(in.getText().length() + " 字");
            refreshBadge(badge, in);
        }
        TextView save = new TextView(this);
        save.setText("保存");
        save.setTextSize(15);
        save.setTextColor(Color.WHITE);
        save.setGravity(Gravity.CENTER);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(ACCENT);
        sbg.setCornerRadius(dp(12));
        save.setBackground(sbg);
        save.setPadding(0, dp(12), 0, dp(12));
        LinearLayout.LayoutParams saveLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.topMargin = dp(20);
        box.addView(save, saveLp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences.Editor e =
                        getSharedPreferences(AiPrompts.PREFS,
                                MODE_PRIVATE).edit();
                for (int i = 0; i < ITEMS.length; i++) {
                    e.putString(ITEMS[i].key,
                            inputs.get(i).getText()
                                    .toString().trim());
                }
                e.apply();
                Toast.makeText(PromptSettingsActivity.this,
                        "提示词已保存",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        TextView clearAll = new TextView(this);
        clearAll.setText("全部恢复默认");
        clearAll.setTextSize(13.5f);
        clearAll.setTextColor(Color.rgb(220, 38, 38));
        clearAll.setGravity(Gravity.CENTER);
        clearAll.setPadding(0, dp(14), 0, dp(4));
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
                                                for (EditText in
                                                        : inputs) {
                                                    in.setText("");
                                                }
                                            }
                                        })
                                .show();
                    }
                });
    }

    private void refreshBadge(TextView badge, EditText in) {
        badge.setText(in.getText().toString().trim()
                .isEmpty() ? "" : "已自定义");
    }
}
