package com.chenan.flymebobo;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * v1200: 多 API 区 UI（wei 定版）——上面 API 卡片
 * 自己到一边，卡片只是展示与管理（名称/类型/地
 * 址/Key/增删编辑），不放单选圈、不设默认选中；
 * 下面功能单独出来逐行选卡＋模型，全部自选，未
 * 选明示未选。免费那边在区外原样不动。
 * v1201: 手动识别拆文字/图片两行（共八行）；选
 * 模型恢复推荐清单置顶；API 列表/卡片区、功能
 * 行、选卡/选模型/选音色弹窗全套统一轻气泡自家
 * 风格（浅蓝灰底 #EDF2F8、白卡大圆角、青绿
 * #0D9F8A 点缀），不许裸列表/系统默认样式残留。
 */
public final class MultiApiUi {

    private static final int BG =
            Color.rgb(251, 252, 253); // #EDF2F8
    private static final int INK = Color.rgb(15, 23, 42);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int LINE = Color.rgb(226, 232, 240);
    private static final int WARN = Color.rgb(217, 119, 6);
    private static final int TEAL_BG =
            Color.rgb(230, 244, 241);

    private final Context ctx;
    private final LinearLayout root;
    private final float density;
    // v1201: 系统 AI·免费卡（MainActivity 构造、
    // 状态/风险说明/点选逻辑都在那边）合并进本区
    // 卡片区第一张（wei 令），不再单独一块在上面；
    // 免费行为不变。rebuild 时原样重新挂入。
    private View freeCard;
    private Runnable onChannelChanged;
    private static MultiApiUi current;

    private MultiApiUi(Context ctx) {
        this.ctx = ctx;
        this.density = ctx.getResources()
                .getDisplayMetrics().density;
        this.root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        // v1201: API 列表区本身同风格——浅蓝灰底
        // 大圆角，内白卡（与 App 其余设置页一致）。
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG);
        bg.setCornerRadius(dp(16));
        root.setBackground(bg);
        root.setPadding(dp(12), dp(12), dp(12), dp(14));
    }

    public static View build(Context ctx, View freeCard,
            Runnable onChannelChanged) {
        MultiApi.ensureMigrated(ctx);
        MultiApiUi ui = new MultiApiUi(ctx);
        ui.freeCard = freeCard;
        ui.onChannelChanged = onChannelChanged;
        current = ui;
        ui.rebuild();
        return ui.root;
    }

    /** 免费卡点选后同步本区通道行文案。 */
    public static void refreshFromChannelPick() {
        final MultiApiUi ui = current;
        if (ui != null) {
            ui.root.post(new Runnable() {
                @Override
                public void run() {
                    ui.rebuild();
                }
            });
        }
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private TextView tv(String s, float size, int color,
            boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private TextView btn(String s) {
        TextView t = tv(s, 13, TEAL, true);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), LINE);
        g.setCornerRadius(dp(999));
        t.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView btnPrimary(String s) {
        TextView t = tv(s, 13, Color.WHITE, true);
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(TEAL);
        g.setCornerRadius(dp(999));
        t.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView badge(String s, boolean filled) {
        TextView t = tv(s, 11, filled ? Color.WHITE
                : TEAL, true);
        t.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable g = new GradientDrawable();
        g.setColor(filled ? TEAL : TEAL_BG);
        if (!filled) {
            g.setStroke(dp(1), TEAL);
        }
        g.setCornerRadius(dp(999));
        t.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private EditText styledInput(String hint) {
        EditText in = new EditText(ctx);
        in.setHint(hint);
        in.setSingleLine(true);
        in.setTextSize(14);
        in.setTextColor(INK);
        in.setHintTextColor(SUB);
        in.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), LINE);
        g.setCornerRadius(dp(12));
        in.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        in.setLayoutParams(lp);
        return in;
    }

    // ---- v1201 统一风格弹窗（选卡/选模型/选音色/
    // 表单/确认共用，不用系统 AlertDialog 裸列表） ----

    private static final class PickItem {
        String label = "";
        String sub = "";
        String badge = "";
        boolean selected;
        Runnable action;
        PickItem(String label, String sub, String badge,
                boolean selected, Runnable action) {
            this.label = label;
            this.sub = sub == null ? "" : sub;
            this.badge = badge == null ? "" : badge;
            this.selected = selected;
            this.action = action;
        }
    }

    private static final class PickSection {
        String title;
        List<PickItem> items = new ArrayList<PickItem>();
        PickSection(String title) {
            this.title = title;
        }
    }

    private void showPicker(String title, String subtitle,
            List<PickSection> sections,
            String footerLabel, final Runnable footerAction) {
        final Dialog dlg = new Dialog(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        box.addView(tv(title, 16, INK, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = tv(subtitle, 12, SUB, false);
            st.setPadding(0, dp(3), 0, dp(4));
            box.addView(st);
        }
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int rows = 0;
        for (PickSection sec : sections) {
            TextView h = tv(sec.title, 12.5f, TEAL, true);
            LinearLayout.LayoutParams hLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            hLp.topMargin = dp(12);
            hLp.bottomMargin = dp(6);
            h.setLayoutParams(hLp);
            list.addView(h);
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(6), dp(4), dp(6), dp(4));
            GradientDrawable cg = new GradientDrawable();
            cg.setColor(Color.WHITE);
            cg.setStroke(dp(1), LINE);
            cg.setCornerRadius(dp(16));
            card.setBackground(cg);
            for (int i = 0; i < sec.items.size(); i++) {
                final PickItem it = sec.items.get(i);
                rows++;
                if (i > 0) {
                    View div = new View(ctx);
                    div.setBackgroundColor(LINE);
                    div.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT,
                                    dp(1)));
                    card.addView(div);
                }
                LinearLayout r = row();
                r.setPadding(dp(8), dp(10), dp(8), dp(10));
                if (it.selected) {
                    GradientDrawable sg =
                            new GradientDrawable();
                    sg.setColor(TEAL_BG);
                    sg.setStroke(dp(1), TEAL);
                    sg.setCornerRadius(dp(12));
                    r.setBackground(sg);
                }
                LinearLayout texts = new LinearLayout(ctx);
                texts.setOrientation(
                        LinearLayout.VERTICAL);
                texts.setLayoutParams(
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1f));
                texts.addView(tv(it.label, 13.5f,
                        it.selected ? TEAL : INK,
                        it.selected));
                if (!it.sub.isEmpty()) {
                    texts.addView(tv(it.sub, 11.5f, SUB,
                            false));
                }
                r.addView(texts);
                if (!it.badge.isEmpty()) {
                    r.addView(badge(it.badge, true));
                }
                if (it.selected) {
                    r.addView(badge("✓ 已选", false));
                }
                if (it.action != null) {
                    r.setOnClickListener(
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    dlg.dismiss();
                                    it.action.run();
                                }
                            });
                }
                card.addView(r);
            }
            list.addView(card);
        }
        ScrollView sc = new ScrollView(ctx);
        sc.addView(list);
        int hgt = Math.min(dp(470),
                dp(64) + rows * dp(58)
                        + sections.size() * dp(34));
        sc.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, hgt));
        box.addView(sc);
        LinearLayout foot = row();
        foot.setGravity(Gravity.END
                | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(12);
        foot.setLayoutParams(fLp);
        TextView cancel = btn("取消");
        cancel.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                    }
                });
        foot.addView(cancel);
        if (footerLabel != null) {
            TextView fb = btnPrimary(footerLabel);
            fb.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dlg.dismiss();
                            if (footerAction != null) {
                                footerAction.run();
                            }
                        }
                    });
            foot.addView(fb);
        }
        box.addView(foot);
        dlg.setContentView(box);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable
                            .ColorDrawable(
                                    Color.TRANSPARENT));
            dlg.getWindow().setLayout(
                    (int) (ctx.getResources()
                            .getDisplayMetrics().widthPixels
                            * 0.92),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    /** 表单/确认弹窗同风格：浅蓝灰底＋白卡内容＋
     *  青绿主按钮。btnLabels/actions 一一对应，
     *  最后一个为主按钮（青绿实底）。 */
    private void showForm(String title, String subtitle,
            View content, final String[] btnLabels,
            final Runnable[] actions) {
        final Dialog dlg = new Dialog(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        box.addView(tv(title, 16, INK, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = tv(subtitle, 12, SUB, false);
            st.setPadding(0, dp(3), 0, dp(4));
            box.addView(st);
        }
        if (content != null) {
            box.addView(content);
        }
        LinearLayout foot = row();
        foot.setGravity(Gravity.END
                | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(14);
        foot.setLayoutParams(fLp);
        for (int i = 0; i < btnLabels.length; i++) {
            final int idx = i;
            TextView b = i == btnLabels.length - 1
                    ? btnPrimary(btnLabels[i])
                    : btn(btnLabels[i]);
            b.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dlg.dismiss();
                            if (actions != null
                                    && idx < actions.length
                                    && actions[idx] != null) {
                                actions[idx].run();
                            }
                        }
                    });
            foot.addView(b);
        }
        box.addView(foot);
        dlg.setContentView(box);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable
                            .ColorDrawable(
                                    Color.TRANSPARENT));
            dlg.getWindow().setLayout(
                    (int) (ctx.getResources()
                            .getDisplayMetrics().widthPixels
                            * 0.92),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    private LinearLayout cardBox() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), LINE);
        g.setCornerRadius(dp(16));
        box.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        box.setLayoutParams(lp);
        return box;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private void rebuild() {
        root.removeAllViews();
        // v1201: 通道组可折叠（wei 令）——标题行
        // 点按展开/收起卡片区，箭头指示，折叠态
        // 落盘记住（flymebobo_multiapi 账本）。
        final android.content.SharedPreferences mp =
                ctx.getSharedPreferences(
                        MultiApi.PREFS, 0);
        // v1205: 通道组/功能区同页手风琴互斥——
        // 展开一区自动收起另一区；旧版两区同开存
        // 量收拾为只开通道组（功能区折叠落盘）。
        if (!mp.getBoolean("foldChannelGroup", false)
                && !mp.getBoolean("foldFunctions",
                        false)) {
            mp.edit().putBoolean("foldFunctions", true)
                    .apply();
        }
        final boolean folded = mp.getBoolean(
                "foldChannelGroup", false);
        // v1234: 无全局免费/付费优先开关（wei 定，
        // 与预览一致）——每行选免费就免费优先、选
        // 付费就走付费，标题下只留一句口径说明。
        LinearLayout head = row();
        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        LinearLayout titleRow = row();
        titleRow.addView(tv("通道组", 15, INK, true));
        TextView arrow = tv(folded ? "▸" : "▾", 15,
                TEAL, true);
        arrow.setPadding(dp(6), 0, dp(6), 0);
        titleRow.addView(arrow);
        texts.addView(titleRow);
        texts.addView(tv("选什么走什么：选免费就免费"
                + "优先，选付费就走付费", 12, SUB, false));
        texts.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1205: 展开通道组自动收起
                        // 功能区（手风琴）；收起通道
                        // 组不动功能区。
                        android.content.SharedPreferences
                                .Editor ed = mp.edit()
                                .putBoolean(
                                        "foldChannelGroup",
                                        !folded);
                        if (folded) {
                            ed.putBoolean(
                                    "foldFunctions",
                                    true);
                        }
                        ed.apply();
                        rebuild();
                    }
                });
        head.addView(texts);
        TextView add = btnPrimary("＋ 新增卡");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editCard(null);
            }
        });
        head.addView(add);
        LinearLayout.LayoutParams headLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        headLp.topMargin = dp(6);
        head.setLayoutParams(headLp);
        root.addView(head);
        // 通道组折叠只收卡片区，下面功能区独立
        // 折叠、照常显示其标题行。
        if (!folded) {

        // v1201: 免费卡合并进卡片区、排第一个
        // （借道免费卡，无 Key，含超级 Aicy 已连接
        // 状态与风险说明；点选/状态逻辑在
        // MainActivity 原样，本区只负责摆位）。
        if (freeCard != null) {
            if (freeCard.getParent() != null) {
                ((ViewGroup) freeCard.getParent())
                        .removeView(freeCard);
            }
            LinearLayout.LayoutParams freeLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            freeLp.topMargin = dp(8);
            freeCard.setLayoutParams(freeLp);
            root.addView(freeCard);
        }

        // API 卡片（只展示管理，无单选圈）
        List<MultiApi.Card> cards = MultiApi.cards(ctx);
        for (final MultiApi.Card c : cards) {
            LinearLayout box = cardBox();
            LinearLayout r1 = row();
            LinearLayout ct = new LinearLayout(ctx);
            ct.setOrientation(LinearLayout.VERTICAL);
            ct.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            LinearLayout nameRow = row();
            nameRow.addView(tv(c.name, 14, INK, true));
            nameRow.addView(badge(
                    MultiApi.typeName(c.type), false));
            ct.addView(nameRow);
            ct.addView(tv((c.base.isEmpty()
                            ? "地址未填" : c.base)
                    + " · Key "
                    + (c.key().isEmpty()
                            ? "未填" : "已填（加密存本机）"),
                    12, SUB, false));
            r1.addView(ct);
            TextView edit = btn("编辑");
            edit.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            editCard(c);
                        }
                    });
            r1.addView(edit);
            TextView del = btn("删除");
            del.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            confirmDelete(c);
                        }
                    });
            r1.addView(del);
            box.addView(r1);
            root.addView(box);
        }

        }
        // 功能区同样可折叠（wei 补令，与通道组同
        // 口径：标题行点按展开/收起、箭头指示、
        // 状态落盘记住）。
        final boolean fnFolded = mp.getBoolean(
                "foldFunctions", false);
        LinearLayout fhRow = row();
        fhRow.addView(tv("功能（逐行选 API＋模型，"
                + "全部自选）", 15, INK, true));
        TextView fhArrow = tv(fnFolded ? "▸" : "▾",
                15, TEAL, true);
        fhArrow.setPadding(dp(6), 0, dp(6), 0);
        fhRow.addView(fhArrow);
        LinearLayout.LayoutParams fhLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        fhLp.topMargin = dp(16);
        fhRow.setLayoutParams(fhLp);
        fhRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1205: 展开功能区自动收起
                        // 通道组（手风琴）；收起功能
                        // 区不动通道组。
                        android.content.SharedPreferences
                                .Editor ed = mp.edit()
                                .putBoolean(
                                        "foldFunctions",
                                        !fnFolded);
                        if (fnFolded) {
                            ed.putBoolean(
                                    "foldChannelGroup",
                                    true);
                        }
                        ed.apply();
                        rebuild();
                    }
                });
        root.addView(fhRow);
        if (!fnFolded) {
            for (int i = 0;
                    i < MultiApi.FNS.length; i++) {
                root.addView(fnRow(MultiApi.FNS[i],
                        MultiApi.FN_NAMES[i]));
            }
        }
    }

    private View fnRow(final String fn, String name) {
        LinearLayout box = cardBox();
        MultiApi.Assign a = MultiApi.assign(ctx, fn);
        MultiApi.Card c = MultiApi.cardById(ctx,
                a.cardId);
        LinearLayout r1 = row();
        LinearLayout ct = new LinearLayout(ctx);
        ct.setOrientation(LinearLayout.VERTICAL);
        ct.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        LinearLayout fnNameRow = row();
        fnNameRow.addView(tv(name, 14, INK, true));
        fnNameRow.addView(badge(a.free ? "免费"
                : c == null ? "未选" : "付费",
                a.free || c != null));
        ct.addView(fnNameRow);
        String cur;
        int curColor = SUB;
        if (a.free) {
            cur = "系统 AI · 免费 → 免费优先"
                    + (c == null
                            ? "\n回落：无付费配置"
                            : "\n回落：" + c.name + " · "
                                    + (a.model.isEmpty()
                                            ? "模型未选"
                                            : a.model));
            if (c == null) {
                curColor = WARN;
            }
        } else if (c == null) {
            cur = "未选（点选卡选择）";
            curColor = WARN;
        } else {
            cur = c.name + " · "
                    + (a.model.isEmpty()
                            ? "模型未选" : a.model);
            if (MultiApi.FN_VOICE.equals(fn)) {
                cur += " · 音色 "
                        + (a.voice.isEmpty()
                                ? "未选" : a.voice);
                // 模型-音色匹配守卫（IndexTTS-2/
                // MOSS 配 Cosy 预置名标失效）
                if (!MultiApi.TYPE_MIMO.equals(c.type)
                        && !OwnKeyTts.isCosyModel(a.model)
                        && OwnKeyTts.isPreset(a.voice)) {
                    cur += "\n⚠ 音色「" + a.voice
                            + "」是 CosyVoice2 预置，"
                            + "对当前模型已失效，请清除、"
                            + "克隆或手填";
                    curColor = WARN;
                }
            }
        }
        ct.addView(tv(cur, 12, curColor, false));
        r1.addView(ct);
        TextView pickCard = btn("选卡");
        pickCard.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickCard(fn);
                    }
                });
        r1.addView(pickCard);
        TextView pickModel = btn("选模型");
        pickModel.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickModel(fn);
                    }
                });
        r1.addView(pickModel);
        if (MultiApi.FN_VOICE.equals(fn)) {
            TextView pickVoice = btn("选音色");
            pickVoice.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            pickVoice();
                        }
                    });
            r1.addView(pickVoice);
        }
        box.addView(r1);
        return box;
    }

    private String fnName(String fn) {
        for (int i = 0; i < MultiApi.FNS.length; i++) {
            if (MultiApi.FNS[i].equals(fn)) {
                return MultiApi.FN_NAMES[i];
            }
        }
        return fn;
    }

    private void pickCard(final String fn) {
        final List<MultiApi.Card> cards =
                MultiApi.cards(ctx);
        MultiApi.Assign curA = MultiApi.assign(ctx, fn);
        String curId = curA.cardId;
        List<PickSection> secs =
                new ArrayList<PickSection>();
        PickSection freeSec = new PickSection("免费");
        freeSec.items.add(new PickItem(
                "系统 AI · 免费",
                "借道先行，不通回落本行付费配置",
                "", curA.free, new Runnable() {
                    @Override
                    public void run() {
                        MultiApi.Assign a =
                                MultiApi.assign(ctx, fn);
                        a.free = true;
                        MultiApi.saveAssign(ctx, fn, a);
                        rebuild();
                    }
                }));
        secs.add(freeSec);
        PickSection sec = new PickSection("付费 API 卡");
        for (final MultiApi.Card c : cards) {
            sec.items.add(new PickItem(c.name,
                    MultiApi.typeName(c.type) + " · "
                            + (c.base.isEmpty()
                                    ? "地址未填" : c.base)
                            + " · Key "
                            + (c.key().isEmpty()
                                    ? "未填" : "已填"),
                    "", !curA.free && c.id.equals(curId),
                    new Runnable() {
                        @Override
                        public void run() {
                            MultiApi.Assign a =
                                    MultiApi.assign(ctx, fn);
                            a.free = false;
                            a.cardId = c.id;
                            MultiApi.saveAssign(ctx, fn, a);
                            rebuild();
                        }
                    }));
        }
        secs.add(sec);
        PickSection other = new PickSection("其他");
        other.items.add(new PickItem("未选（不用这条）",
                "不指默认卡，这条不用 AI",
                "", !curA.free
                        && (curId == null
                                || curId.isEmpty()),
                new Runnable() {
                    @Override
                    public void run() {
                        MultiApi.Assign a =
                                MultiApi.assign(ctx, fn);
                        a.free = false;
                        a.cardId = "";
                        MultiApi.saveAssign(ctx, fn, a);
                        rebuild();
                    }
                }));
        secs.add(other);
        showPicker(fnName(fn) + " · 选择 API",
                "选免费就免费优先，选付费就走付费；"
                        + "只影响这一行",
                secs, null, null);
    }


    private String modelDesc(String model) {
        if (MultiApi.MIMO_MODEL.equals(model)) {
            return "预置音色";
        }
        if (MultiApi.MIMO_DESIGN_MODEL.equals(model)) {
            return "一句话设计音色";
        }
        if (MultiApi.MIMO_CLONE_MODEL.equals(model)) {
            return "样本克隆";
        }
        for (int i = 0;
                i < OwnKeyTts.MODEL_PRESETS.length; i++) {
            if (OwnKeyTts.MODEL_PRESETS[i]
                    .equals(model)) {
                return OwnKeyTts.MODEL_PRESET_NAMES[i];
            }
        }
        return "";
    }

    private void pickModel(final String fn) {
        MultiApi.Assign a = MultiApi.assign(ctx, fn);
        if (MultiApi.cardById(ctx, a.cardId) == null) {
            Toast.makeText(ctx, a.free
                    ? "先在选卡里给回落选一张付费卡"
                    : "先选卡",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        showModelPicker(fn, null, false);
    }

    /** v1201: 推荐区置顶带「推荐」标、当前选中行
     *  明确选中态、全量清单分区（展开才拉 /models，
     *  拉回后全量列出、推荐仍标注）、手填在底部。
     *  推荐只是标注，全部自选不变。 */
    private void showModelPicker(final String fn,
            final List<String> all,
            final boolean allLoaded) {
        MultiApi.Assign a = MultiApi.assign(ctx, fn);
        final MultiApi.Card c = MultiApi.cardById(ctx,
                a.cardId);
        if (c == null) {
            return;
        }
        final String cur = a.model == null ? ""
                : a.model.trim();
        final String[] rec = MultiApi.recommended(fn,
                c.type);
        List<PickSection> secs =
                new ArrayList<PickSection>();
        PickSection recSec = new PickSection("推荐");
        if (rec.length == 0) {
            recSec.items.add(new PickItem(
                    "此卡类型暂无推荐模型",
                    "展开全量清单或手填", "", false,
                    null));
        }
        for (final String m : rec) {
            recSec.items.add(new PickItem(m,
                    modelDesc(m), "推荐", m.equals(cur),
                    new Runnable() {
                        @Override
                        public void run() {
                            saveModel(fn, m);
                        }
                    }));
        }
        secs.add(recSec);
        PickSection allSec =
                new PickSection("全部模型");
        if (!allLoaded) {
            allSec.items.add(new PickItem(
                    "展开全部模型…",
                    "从所选卡 /models 拉取全量清单",
                    "", false, new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(ctx,
                                    "正在拉模型清单…",
                                    Toast.LENGTH_SHORT)
                                    .show();
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final List<String> ids =
                                            fetchModels(c);
                                    root.post(
                                            new Runnable() {
                                                @Override
                                                public void run() {
                                                    if (ids.isEmpty()) {
                                                        Toast.makeText(ctx,
                                                                "没拉到模型清单，可选推荐或手填",
                                                                Toast.LENGTH_LONG)
                                                                .show();
                                                    }
                                                    showModelPicker(fn,
                                                            ids, true);
                                                }
                                            });
                                }
                            }).start();
                        }
                    }));
        } else if (all == null || all.isEmpty()) {
            allSec.items.add(new PickItem(
                    "没拉到模型清单",
                    "可选上方推荐，或底部手填", "",
                    false, null));
        } else {
            for (final String m : all) {
                boolean isRec = false;
                for (String r : rec) {
                    if (r.equals(m)) {
                        isRec = true;
                        break;
                    }
                }
                allSec.items.add(new PickItem(m,
                        modelDesc(m),
                        isRec ? "推荐" : "",
                        m.equals(cur), new Runnable() {
                            @Override
                            public void run() {
                                saveModel(fn, m);
                            }
                        }));
            }
        }
        secs.add(allSec);
        showPicker(fnName(fn) + " · 选择模型",
                c.name + " · 当前："
                        + (cur.isEmpty() ? "未选" : cur),
                secs, "手填模型名…", new Runnable() {
                    @Override
                    public void run() {
                        manualModel(fn);
                    }
                });
    }

    private void saveModel(String fn, String model) {
        MultiApi.Assign a = MultiApi.assign(ctx, fn);
        a.model = model;
        MultiApi.saveAssign(ctx, fn, a);
        rebuild();
    }


    private List<String> fetchModels(MultiApi.Card c) {
        List<String> out = new ArrayList<String>();
        try {
            String rootUrl = OwnKeyTts.apiRoot(
                    c.effectiveBase());
            HttpURLConnection conn =
                    (HttpURLConnection) new URL(rootUrl
                            + "/models").openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Authorization",
                    "Bearer " + c.key());
            conn.setRequestProperty("api-key", c.key());
            if (conn.getResponseCode() != 200) {
                return out;
            }
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                            conn.getInputStream(),
                            StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) {
                sb.append(ln);
            }
            JSONArray data = new JSONObject(
                    sb.toString()).optJSONArray("data");
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    String id = data.getJSONObject(i)
                            .optString("id", "");
                    if (!id.isEmpty()) {
                        out.add(id);
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.i("MultiApi fetchModels fail " + t);
        }
        return out;
    }

    private void manualModel(final String fn) {
        final EditText in = styledInput("模型名");
        in.setText(MultiApi.assign(ctx, fn).model);
        showForm(fnName(fn) + " · 手填模型名",
                "全部自选，清单外模型直接填", in,
                new String[]{"取消", "保存"},
                new Runnable[]{null, new Runnable() {
                    @Override
                    public void run() {
                        MultiApi.Assign a =
                                MultiApi.assign(ctx, fn);
                        a.model = in.getText()
                                .toString().trim();
                        MultiApi.saveAssign(ctx, fn, a);
                        rebuild();
                    }
                }});
    }


    // ---- 语音音色 ----

    private void pickVoice() {
        MultiApi.Assign a = MultiApi.assign(ctx,
                MultiApi.FN_VOICE);
        MultiApi.Card c = MultiApi.cardById(ctx,
                a.cardId);
        if (c == null) {
            Toast.makeText(ctx, "语音行先选卡",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (MultiApi.TYPE_MIMO.equals(c.type)) {
            pickMimoVoice();
        } else if (OwnKeyTts.isCosyModel(a.model)) {
            pickCosyVoice();
        } else {
            // 守卫：无预置模型，清除/克隆/手填出口
            TextView msg = tv("模型「" + a.model
                    + "」没有预置音色名单，"
                    + "CosyVoice2 预置名对它已失效。"
                    + "可用克隆音色或手填音色 ID。",
                    13, INK, false);
            msg.setPadding(dp(12), dp(12), dp(12),
                    dp(12));
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.WHITE);
            g.setStroke(dp(1), LINE);
            g.setCornerRadius(dp(16));
            msg.setBackground(g);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            lp.topMargin = dp(8);
            msg.setLayoutParams(lp);
            showForm("当前模型无预置音色",
                    "语音 · 选音色", msg,
                    new String[]{"清除音色", "去克隆名单",
                            "手填音色 ID"},
                    new Runnable[]{
                            new Runnable() {
                                @Override
                                public void run() {
                                    MultiApi.Assign x =
                                            MultiApi.assign(
                                                    ctx,
                                                    MultiApi.FN_VOICE);
                                    x.voice = "";
                                    MultiApi.saveAssign(
                                            ctx,
                                            MultiApi.FN_VOICE,
                                            x);
                                    rebuild();
                                }
                            },
                            new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        ctx.startActivity(
                                                new Intent(ctx,
                                                        AiTtsVoiceActivity.class));
                                    } catch (Throwable
                                            ignored) {
                                    }
                                }
                            },
                            new Runnable() {
                                @Override
                                public void run() {
                                    manualVoice();
                                }
                            }});
        }
    }

    private void manualVoice() {
        final EditText in = styledInput("音色 ID");
        showForm("手填音色 ID", "语音 · 选音色", in,
                new String[]{"取消", "保存"},
                new Runnable[]{null, new Runnable() {
                    @Override
                    public void run() {
                        MultiApi.Assign a =
                                MultiApi.assign(ctx,
                                        MultiApi.FN_VOICE);
                        a.voice = in.getText()
                                .toString().trim();
                        MultiApi.saveAssign(ctx,
                                MultiApi.FN_VOICE, a);
                        rebuild();
                    }
                }});
    }

    private void audition(String voice) {
        try {
            OwnKeyTtsBridge.register(ctx);
            Intent it = new Intent(
                    VoiceAnnouncer
                            .ACTION_OWNKEY_TTS_TEST);
            it.setPackage("com.android.systemui");
            it.putExtra("voice", voice);
            it.putExtra("testId",
                    System.currentTimeMillis());
            ctx.sendBroadcast(it);
            Toast.makeText(ctx, "试听合成中…",
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(ctx, "试听发起失败：" + t,
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void pickCosyVoice() {
        String cur = MultiApi.assign(ctx,
                MultiApi.FN_VOICE).voice;
        List<PickSection> secs =
                new ArrayList<PickSection>();
        PickSection sec =
                new PickSection("CosyVoice2 预置音色");
        for (int i = 0;
                i < OwnKeyTts.PRESET_IDS.length; i++) {
            final String v = OwnKeyTts.PRESET_IDS[i];
            sec.items.add(new PickItem(
                    OwnKeyTts.PRESET_NAMES[i],
                    "点选并试听", "推荐",
                    v.equals(cur), new Runnable() {
                        @Override
                        public void run() {
                            MultiApi.Assign a =
                                    MultiApi.assign(ctx,
                                            MultiApi.FN_VOICE);
                            a.voice = v;
                            MultiApi.saveAssign(ctx,
                                    MultiApi.FN_VOICE, a);
                            rebuild();
                            audition(v);
                        }
                    }));
        }
        secs.add(sec);
        PickSection other = new PickSection("其他");
        other.items.add(new PickItem("手填音色 ID…",
                "", "", false, new Runnable() {
                    @Override
                    public void run() {
                        manualVoice();
                    }
                }));
        secs.add(other);
        showPicker("语音 · 选择音色",
                "CosyVoice2 预置（点选并试听）",
                secs, "克隆名单…", new Runnable() {
                    @Override
                    public void run() {
                        try {
                            ctx.startActivity(new Intent(
                                    ctx,
                                    AiTtsVoiceActivity.class));
                        } catch (Throwable ignored) {
                        }
                    }
                });
    }

    private void pickMimoVoice() {
        MultiApi.Assign curA = MultiApi.assign(ctx,
                MultiApi.FN_VOICE);
        List<PickSection> secs =
                new ArrayList<PickSection>();
        PickSection sec = new PickSection("小米预置音色");
        for (int i = 0;
                i < MultiApi.MIMO_VOICES.length; i++) {
            final String v = MultiApi.MIMO_VOICES[i];
            sec.items.add(new PickItem(
                    MultiApi.MIMO_VOICE_NAMES[i],
                    "点选并试听", "推荐",
                    v.equals(curA.voice)
                            && MultiApi.MIMO_MODEL
                                    .equals(curA.model),
                    new Runnable() {
                        @Override
                        public void run() {
                            MultiApi.Assign a =
                                    MultiApi.assign(ctx,
                                            MultiApi.FN_VOICE);
                            a.model = MultiApi.MIMO_MODEL;
                            a.voice = v;
                            MultiApi.saveAssign(ctx,
                                    MultiApi.FN_VOICE, a);
                            rebuild();
                            audition(v);
                        }
                    }));
        }
        secs.add(sec);
        JSONArray mine = MultiApi.myVoices(ctx);
        if (mine.length() > 0) {
            PickSection mySec =
                    new PickSection("我的音色");
            for (int i = 0; i < mine.length(); i++) {
                JSONObject o = mine.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                final String name = o.optString("name");
                final String desc = o.optString("desc");
                mySec.items.add(new PickItem(name,
                        desc, "",
                        ("design:" + name)
                                .equals(curA.voice),
                        new Runnable() {
                            @Override
                            public void run() {
                                MultiApi.Assign a =
                                        MultiApi.assign(ctx,
                                                MultiApi.FN_VOICE);
                                a.voice = "design:" + name;
                                a.voiceDesc = desc;
                                MultiApi.saveAssign(ctx,
                                        MultiApi.FN_VOICE, a);
                                rebuild();
                                audition(a.voice);
                            }
                        }));
            }
            secs.add(mySec);
        }
        showPicker("语音 · 选择音色",
                "小米 MiMo（点选并试听）", secs,
                "一句话设计音色…", new Runnable() {
                    @Override
                    public void run() {
                        designVoice();
                    }
                });
    }

    private void designVoice() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText desc = styledInput(
                "一句话描述，如：新闻联播播音员，"
                        + "沉稳大气、字正腔圆");
        desc.setSingleLine(false);
        desc.setText(MultiApi.assign(ctx,
                MultiApi.FN_VOICE).voiceDesc);
        box.addView(desc);
        final EditText name = styledInput(
                "保存名，如：新闻联播腔");
        box.addView(name);
        showForm("一句话设计音色", "语音 · 小米 MiMo",
                box,
                new String[]{"取消", "保存到我的音色",
                        "生成试听"},
                new Runnable[]{null,
                        new Runnable() {
                            @Override
                            public void run() {
                                String nm = name.getText()
                                        .toString().trim();
                                String ds = desc.getText()
                                        .toString().trim();
                                if (nm.isEmpty()
                                        || ds.isEmpty()) {
                                    Toast.makeText(ctx,
                                            "保存名和描述"
                                                    + "都要填",
                                            Toast.LENGTH_SHORT)
                                            .show();
                                    return;
                                }
                                android.content
                                        .SharedPreferences p =
                                        ctx.getSharedPreferences(
                                                MultiApi.PREFS,
                                                0);
                                String sample = ds.equals(p
                                        .getString(
                                                "lastDesignDesc",
                                                ""))
                                        ? p.getString(
                                                "lastDesignSample",
                                                "")
                                        : "";
                                MultiApi.saveMyVoice(ctx,
                                        nm, ds, sample);
                                MultiApi.Assign a =
                                        MultiApi.assign(ctx,
                                                MultiApi.FN_VOICE);
                                a.voice = "design:" + nm;
                                a.voiceDesc = ds;
                                MultiApi.saveAssign(ctx,
                                        MultiApi.FN_VOICE, a);
                                Toast.makeText(ctx,
                                        sample.isEmpty()
                                                ? "已保存（描述"
                                                        + "，生成"
                                                        + "试听后"
                                                        + "再存可"
                                                        + "带样本）"
                                                : "已保存（描述"
                                                        + "＋样本"
                                                        + "双存）",
                                        Toast.LENGTH_SHORT)
                                        .show();
                                rebuild();
                            }
                        },
                        new Runnable() {
                            @Override
                            public void run() {
                                MultiApi.Assign a =
                                        MultiApi.assign(ctx,
                                                MultiApi.FN_VOICE);
                                a.model = MultiApi
                                        .MIMO_DESIGN_MODEL;
                                a.voice = "";
                                a.voiceDesc = desc
                                        .getText()
                                        .toString().trim();
                                MultiApi.saveAssign(ctx,
                                        MultiApi.FN_VOICE, a);
                                rebuild();
                                audition("");
                            }
                        }});
    }

    // ---- 卡片编辑 ----

    private void editCard(final MultiApi.Card orig) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText name = styledInput("名称");
        final TextView typeTv = tv("", 13, TEAL, true);
        typeTv.setPadding(dp(4), dp(12), dp(4), dp(4));
        final String[] type = {orig != null
                ? orig.type : MultiApi.TYPE_CUSTOM};
        typeTv.setText("类型：" + MultiApi.typeName(
                type[0]) + "（点此切换）");
        typeTv.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (MultiApi.TYPE_CUSTOM
                                .equals(type[0])) {
                            type[0] = MultiApi
                                    .TYPE_SILICON;
                        } else if (MultiApi.TYPE_SILICON
                                .equals(type[0])) {
                            type[0] = MultiApi.TYPE_MIMO;
                        } else {
                            type[0] = MultiApi
                                    .TYPE_CUSTOM;
                        }
                        typeTv.setText("类型："
                                + MultiApi.typeName(
                                        type[0])
                                + "（点此切换）");
                    }
                });
        final EditText base = styledInput("接口地址");
        final EditText key = styledInput(
                "API Key（加密存本机）");
        key.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (orig != null) {
            name.setText(orig.name);
            base.setText(orig.base);
            key.setText(orig.key());
        }
        box.addView(name);
        box.addView(typeTv);
        box.addView(base);
        box.addView(key);
        ScrollView sv = new ScrollView(ctx);
        sv.addView(box);
        showForm(orig == null ? "新增 API 卡"
                        : "编辑 API 卡",
                "卡片只展示管理，选择在功能行", sv,
                new String[]{"取消", "保存"},
                new Runnable[]{null, new Runnable() {
                    @Override
                    public void run() {
                        List<MultiApi.Card> cards =
                                MultiApi.cards(ctx);
                        MultiApi.Card c = orig;
                        if (c == null) {
                            c = new MultiApi.Card();
                            c.id = "card" + System
                                    .currentTimeMillis();
                            cards.add(c);
                        } else {
                            for (MultiApi.Card x : cards) {
                                if (x.id.equals(c.id)) {
                                    c = x;
                                    break;
                                }
                            }
                        }
                        c.name = name.getText()
                                .toString().trim();
                        if (c.name.isEmpty()) {
                            c.name = MultiApi.typeName(
                                    type[0]);
                        }
                        c.type = type[0];
                        c.base = base.getText()
                                .toString().trim();
                        if (c.base.isEmpty()
                                && MultiApi.TYPE_MIMO
                                        .equals(c.type)) {
                            c.base = MultiApi.MIMO_BASE;
                        }
                        c.keyEnc = AiKey.encrypt(
                                key.getText().toString()
                                        .trim());
                        MultiApi.saveCards(ctx, cards);
                        rebuild();
                    }
                }});
    }

    private void confirmDelete(
            final MultiApi.Card c) {
        TextView msg = tv("引用它的功能行将变为未选，"
                + "不会自动指到别的卡。", 13, INK,
                false);
        msg.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), LINE);
        g.setCornerRadius(dp(16));
        msg.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        msg.setLayoutParams(lp);
        showForm("删除「" + c.name + "」？", "通道组",
                msg, new String[]{"取消", "删除"},
                new Runnable[]{null, new Runnable() {
                    @Override
                    public void run() {
                        List<MultiApi.Card> cards =
                                MultiApi.cards(ctx);
                        List<MultiApi.Card> keep =
                                new ArrayList<MultiApi.Card>();
                        for (MultiApi.Card x : cards) {
                            if (!x.id.equals(c.id)) {
                                keep.add(x);
                            }
                        }
                        MultiApi.saveCards(ctx, keep);
                        for (String fn : MultiApi.FNS) {
                            MultiApi.Assign a =
                                    MultiApi.assign(ctx, fn);
                            if (c.id.equals(a.cardId)) {
                                a.cardId = "";
                                MultiApi.saveAssign(ctx,
                                        fn, a);
                            }
                        }
                        rebuild();
                    }
                }});
    }
}
