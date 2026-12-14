package com.chenan.flymebobo;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** v1220 本地打标词表详情页（wei 定能点进去
 * 看）：已学（准确度≥95% 完全交本地）/学习中
 * 两页签，每条词+标签+确认/纠正/准确度，可删
 * 可纠正（改标签），顶部搜索。风格 A 清爽极简，
 * 套 SettingsUi。 */
public class TagLexiconActivity extends Activity {

    private LinearLayout listBox;
    private TextView tabLearned;
    private TextView tabLearning;
    private boolean showLearned = true;
    private String query = "";

    private int dp(int v) {
        return SettingsUi.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setBackgroundDrawable(
                new ColorDrawable(SettingsUi.BG));
        setTitle("本地打标词表");
        ScrollView root = new ScrollView(this);
        root.setBackgroundColor(SettingsUi.BG);
        root.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(24));
        root.addView(box);
        setContentView(root);
        box.addView(SettingsUi.header(this,
                "本地打标词表",
                "准确度到 95% 才完全交本地，低了配合 AI 复核"));
        EditText search = SettingsUi.styledInput(this,
                "搜索词、标签或应用包名");
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        search.setLayoutParams(slp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(
                    CharSequence s, int a, int b, int c) {
                query = s == null ? "" : s.toString()
                        .trim().toLowerCase();
                rebuild();
            }
            @Override public void afterTextChanged(
                    Editable s) {}
        });
        box.addView(search);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(12);
        tabs.setLayoutParams(tlp);
        tabLearned = SettingsUi.chip(this, "已学");
        tabLearning = SettingsUi.chip(this, "学习中");
        for (TextView tab : new TextView[]{
                tabLearned, tabLearning}) {
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            tab.setLayoutParams(lp);
            tab.setGravity(Gravity.CENTER);
            tabs.addView(tab);
        }
        tabLearned.setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showLearned = true;
                        rebuild();
                    }
                });
        tabLearning.setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showLearned = false;
                        rebuild();
                    }
                });
        box.addView(tabs);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(12);
        listBox.setLayoutParams(llp);
        listBox.setBackground(SettingsUi.cardBg(this));
        listBox.setPadding(dp(14), dp(6), dp(14), dp(6));
        box.addView(listBox);
        rebuild();
    }

    private void rebuild() {
        List<JSONObject> all = LearnedTags.entries();
        int learned = 0;
        for (JSONObject r : all) {
            if (LearnedTags.localReady(r)) learned++;
        }
        tabLearned.setText("已学 " + learned);
        tabLearning.setText("学习中 "
                + (all.size() - learned));
        SettingsUi.paintChip(this, tabLearned, showLearned);
        SettingsUi.paintChip(this, tabLearning,
                !showLearned);
        listBox.removeAllViews();
        int shown = 0;
        for (final JSONObject r : all) {
            boolean ready = LearnedTags.localReady(r);
            if (ready != showLearned) continue;
            final String word = r.optString("word", "");
            final String tag = r.optString("tag", "");
            final String pkg = r.optString("pkg", "");
            String hay = (word + " " + tag + " "
                    + TagSwitches.labelOf(tag) + " " + pkg)
                    .toLowerCase();
            if (!query.isEmpty() && !hay.contains(query)) {
                continue;
            }
            if (shown > 0) {
                listBox.addView(SettingsUi.hairline(this));
            }
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            TextView title = SettingsUi.tv(this,
                    word + " → "
                            + TagSwitches.labelOf(tag),
                    15, SettingsUi.INK, true);
            texts.addView(title);
            int n = r.optInt("n", 0);
            int bad = r.optInt("bad", 0);
            int acc = (int) Math.round(
                    LearnedTags.accuracyOf(r) * 100);
            TextView sub = SettingsUi.tv(this,
                    pkg + "\n确认 " + n + " · 纠正 " + bad
                            + " · 准确度 " + acc + "%"
                            + (ready ? " · 本地定标"
                                    : " · 配合 AI"),
                    12, SettingsUi.SUB, false);
            texts.addView(sub);
            row.addView(texts);
            TextView fix = SettingsUi.softBtn(this, "纠正");
            fix.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showRetag(pkg, word, tag);
                        }
                    });
            row.addView(fix);
            TextView del = SettingsUi.softBtn(this, "删除");
            LinearLayout.LayoutParams dlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            dlp.leftMargin = dp(8);
            del.setLayoutParams(dlp);
            del.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            LearnedTags.removeEntry(
                                    TagLexiconActivity.this,
                                    pkg, word, tag);
                            Toast.makeText(
                                    TagLexiconActivity.this,
                                    "已删除", Toast.LENGTH_SHORT)
                                    .show();
                            rebuild();
                        }
                    });
            row.addView(del);
            listBox.addView(row);
            if (shown >= 300) break;
        }
        if (shown == 0) {
            TextView empty = SettingsUi.tv(this,
                    query.isEmpty()
                            ? (showLearned
                                    ? "还没有已学条目，AI 打标后会沉淀进来"
                                    : "没有学习中的条目")
                            : "没搜到",
                    13, SettingsUi.SUB, false);
            empty.setPadding(0, dp(14), 0, dp(14));
            empty.setGravity(Gravity.CENTER);
            listBox.addView(empty);
        }
    }

    private void showRetag(final String pkg,
            final String word, final String oldTag) {
        List<SettingsUi.PickItem> items =
                new ArrayList<>();
        for (int i = 0; i < TagSwitches.KEYS.length; i++) {
            final String key = TagSwitches.KEYS[i];
            if ("normal".equals(key)) continue;
            items.add(new SettingsUi.PickItem(
                    TagSwitches.LABELS[i], key, null,
                    key.equals(oldTag), new Runnable() {
                        @Override public void run() {
                            LearnedTags.retagEntry(
                                    TagLexiconActivity.this,
                                    pkg, word, oldTag, key);
                            Toast.makeText(
                                    TagLexiconActivity.this,
                                    "已纠正为" + TagSwitches
                                            .labelOf(key),
                                    Toast.LENGTH_SHORT).show();
                            rebuild();
                        }
                    }));
        }
        List<SettingsUi.PickSection> sections =
                new ArrayList<>();
        sections.add(new SettingsUi.PickSection(
                "改成哪一类", items));
        SettingsUi.showPicker(this,
                "纠正「" + word + "」",
                "用户确认即转正，准确度重新累计",
                sections, null, null);
    }
}
