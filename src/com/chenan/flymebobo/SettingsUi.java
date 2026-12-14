package com.chenan.flymebobo;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v1203: 设置页全统一共用件（wei「必须和预览一样」，
 * 预览 she-zhi-ye-quan-tong-yi-she-ji-yu-lan）。
 * 令牌：底 #FBFCFD、纸面清单弱卡片（透明底+发丝线）、墨
 * #1C2B33、副文 #6B7D88、弱字 #93A5B1、青绿
 * #0D9F8A、深青绿 #0A7F6E、图标浅底 #E2F4F0、
 * 分隔线 #E6EDF3。控件：分区折叠（状态落
 * flymebobo_uistate 独立小账记住）、青绿开关
 * KaiSwitch、带值滑杆、单选芯片（选中青绿实心
 * 白字、未选白底细边灰字）、底部弹窗（白卡顶
 * 圆角 26、抓手、推荐置顶、全量列表、底部手填、
 * 选中青绿勾）。各设置页统一套本件，不再各页
 * 发明；已统一的通道组/AI 管家/记忆与提示词
 * 不回退（其令牌与本件同族）。
 */
public final class SettingsUi {

    public static final int BG = Color.rgb(251, 252, 253); // v1206 A案 pbg #FBFCFD
    public static final int INK = Color.rgb(20, 28, 36); // v1206 A案 pink #141C24
    public static final int SUB = Color.rgb(122, 135, 148); // v1206 A案 psub #7A8794
    public static final int MUTED = Color.rgb(122, 135, 148);
    public static final int TEAL = Color.rgb(13, 159, 138);
    public static final int TEAL_D = Color.rgb(13, 159, 138);
    public static final int ICON_BG = Color.rgb(230, 245, 241); // v1206 A案 paccbg #E6F5F1
    public static final int LINE = Color.rgb(232, 237, 241); // v1206 A案 pline #E8EDF1
    public static final int AMBER = Color.rgb(154, 92, 13);
    public static final int AMBER_BG = Color.rgb(253, 240, 221);
    public static final int ROSE = Color.rgb(200, 80, 107);
    public static final int ROSE_BG = Color.rgb(251, 233, 238);

    private SettingsUi() {
    }

    public static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources()
                .getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(int color,
            int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundedStroke(int color,
            int radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = rounded(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    /** v1206 A案弱卡片：透明底、圆角 14、无阴影，
     *  靠发丝线与排版分行（纸面清单）。 */
    public static GradientDrawable cardBg(Context ctx) {
        return rounded(Color.TRANSPARENT, dp(ctx, 14));
    }
    public static final int CHIP_BG = Color.rgb(241, 244, 246); // pchip #F1F4F6

    public static TextView tv(Context ctx, String s,
            float size, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
        }
        return t;
    }

    /** 浅底小图标砖：38×38、圆角 12、底 #E2F4F0、
     *  深青绿单字字形（预览线形图标的 Android
     *  同语义复刻，沿用全 App 单字图标语言）。 */
    public static TextView iconTile(Context ctx,
            String glyph) {
        // v1206 A案：图标砖缩为 8dp 青绿圆点。
        TextView icon = new TextView(ctx);
        icon.setText("");
        icon.setBackground(rounded(TEAL, dp(ctx, 999)));
        icon.setLayoutParams(new LinearLayout.LayoutParams(
                dp(ctx, 8), dp(ctx, 8)));
        return icon;
    }

    /** 状态小标签：11sp 粗、深青绿字、浅底、999。 */
    public static TextView badge(Context ctx, String s) {
        return badge(ctx, s, ICON_BG, TEAL_D);
    }

    public static TextView badge(Context ctx, String s,
            int bgColor, int fg) {
        TextView b = tv(ctx, s, 11, fg, true);
        b.setPadding(dp(ctx, 9), dp(ctx, 3),
                dp(ctx, 9), dp(ctx, 3));
        b.setBackground(rounded(bgColor, dp(ctx, 999)));
        return b;
    }

    /** 子页顶栏：36 白底圆角 12 返回钮 + 20sp 标题
     *  + 12.5sp 灰副题（预览定版）。 */
    public static LinearLayout header(final Activity act,
            String title, String sub) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(act);
        back.setText("‹");
        back.setTextSize(22); // v1206 A案返回 22 无底块
        back.setTextColor(TEAL_D);
        back.setGravity(Gravity.CENTER);
        back.setIncludeFontPadding(false);
        back.setBackground(rounded(Color.TRANSPARENT,
                dp(act, 12)));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(dp(act, 36),
                        dp(act, 36));
        blp.rightMargin = dp(act, 12);
        back.setLayoutParams(blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.finish();
            }
        });
        row.addView(back);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(act, title, 23, INK, true)); // v1206 A案子页标题 23
        if (sub != null && !sub.isEmpty()) {
            col.addView(tv(act, sub, 13, SUB, false));
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    /** 发丝分隔线 #E6EDF3。 */
    public static View hairline(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /** 单选芯片底座（预览：圆角 999、内边距 7/16、
     *  13.5sp 粗）。选中态由 paintChip 画。 */
    public static TextView chip(Context ctx, String label) {
        TextView c = tv(ctx, label, 13.5f, SUB, true);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(ctx, 16), dp(ctx, 8),
                dp(ctx, 16), dp(ctx, 8)); // v1206 A案芯片 8/16
        paintChip(ctx, c, false);
        return c;
    }

    /** 芯片选中态：选中青绿实心白字；未选白底
     *  1.5dp #E6EDF3 边灰字（预览定版）。 */
    public static void paintChip(Context ctx, TextView c,
            boolean selected) {
        if (c == null) {
            return;
        }
        // v1206 A案：选中反黑（墨底纸字），未选透明描边。
        if (selected) {
            c.setBackground(rounded(INK, dp(ctx, 999)));
            c.setTextColor(BG);
        } else {
            c.setBackground(roundedStroke(Color.TRANSPARENT,
                    dp(ctx, 999),
                    Math.max(1, dp(ctx, 1)), LINE));
            c.setTextColor(SUB);
        }
        c.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    }

    /** 主按钮：青绿实心胶囊白字。 */
    public static TextView primaryBtn(Context ctx,
            String s) {
        TextView b = tv(ctx, s, 14, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(ctx, 18), dp(ctx, 9),
                dp(ctx, 18), dp(ctx, 9));
        b.setBackground(rounded(TEAL, dp(ctx, 12))); // v1206 A案按钮圆角12
        return b;
    }

    /** 次按钮：青绿浅底深青绿字胶囊。 */
    public static TextView softBtn(Context ctx, String s) {
        TextView b = tv(ctx, s, 14, TEAL_D, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(ctx, 18), dp(ctx, 9),
                dp(ctx, 18), dp(ctx, 9));
        b.setBackground(rounded(ICON_BG, dp(ctx, 12)));
        return b;
    }

    /** 输入框：白底圆角 12 + #E6EDF3 描边（与搜索框
     *  同规格，不用系统下划线）。 */
    public static EditText styledInput(Context ctx,
            String hint) {
        EditText in = new EditText(ctx);
        in.setHint(hint);
        in.setTextSize(14);
        in.setTextColor(INK);
        in.setHintTextColor(MUTED);
        in.setBackground(roundedStroke(CHIP_BG,
                dp(ctx, 12), Math.max(1, dp(ctx, 1)),
                LINE));
        in.setPadding(dp(ctx, 14), dp(ctx, 10),
                dp(ctx, 14), dp(ctx, 10));
        return in;
    }

    // ---- 折叠状态记忆（flymebobo_uistate 独立小账，
    // 存储分册：不混功能账） ----

    public static boolean foldGet(Context ctx, String key,
            boolean def) {
        return ctx.getSharedPreferences(
                "flymebobo_uistate", Context.MODE_PRIVATE)
                .getBoolean("fold_" + key, def);
    }

    public static void foldPut(Context ctx, String key,
            boolean open) {
        ctx.getSharedPreferences("flymebobo_uistate",
                Context.MODE_PRIVATE).edit()
                .putBoolean("fold_" + key, open).apply();
    }

    // ---- 手风琴（v1205，wei 定「展开后其他展开页
    // 自动收起」）：同一页同级分区互斥展开——展开
    // 一个、其余自动收起；父子嵌套分区不互斥（子
    // 分区展开时父分区本就开着）；点开着的那个照
    // 旧收起，全收起允许。落盘仍走各分区原 foldPut
    // 键，记住的即当前展开的那组。 ----

    /** 一个可折叠分区在手风琴里的登记面：isOpen
     *  读现态，setOpen 开合（含落盘/箭头/显隐，
     *  由各页原 setter 承担）。 */
    public interface FoldSection {
        boolean isOpen();

        void setOpen(boolean open);
    }

    /** 同级分区互斥登记表（按登记序）。opened(key)
     *  在某分区展开后调用，收起其余开着的同级；
     *  normalize() 收拾旧版多开存量，只留一个
     *  （preferredKey 开着则留它，否则留登记序
     *  第一个开着的），被收的经 setOpen 落盘。 */
    public static final class Accordion {
        private final LinkedHashMap<String, FoldSection>
                sections = new LinkedHashMap<>();

        public void register(String key,
                FoldSection section) {
            sections.put(key, section);
        }

        public void clear() {
            sections.clear();
        }

        public FoldSection section(String key) {
            return sections.get(key);
        }

        public void opened(String key) {
            for (Map.Entry<String, FoldSection> e
                    : sections.entrySet()) {
                if (!e.getKey().equals(key)
                        && e.getValue().isOpen()) {
                    e.getValue().setOpen(false);
                }
            }
        }

        public void normalize() {
            normalize(null);
        }

        public void normalize(String preferredKey) {
            String keep = null;
            if (preferredKey != null) {
                FoldSection p = sections.get(preferredKey);
                if (p != null && p.isOpen()) {
                    keep = preferredKey;
                }
            }
            if (keep == null) {
                for (Map.Entry<String, FoldSection> e
                        : sections.entrySet()) {
                    if (e.getValue().isOpen()) {
                        keep = e.getKey();
                        break;
                    }
                }
            }
            if (keep != null) {
                opened(keep);
            }
        }
    }

    // ---- 底部弹窗（预览 03-5：底部升起白卡、顶
    // 圆角 26、抓手、遮罩、推荐置顶、全量列表、
    // 底部手填、选中青绿勾、取消全宽） ----

    public static final class PickItem {
        public final String label;
        public final String sub;
        public final String badge;
        public final boolean selected;
        public final Runnable action;

        public PickItem(String label, String sub,
                String badge, boolean selected,
                Runnable action) {
            this.label = label;
            this.sub = sub == null ? "" : sub;
            this.badge = badge == null ? "" : badge;
            this.selected = selected;
            this.action = action;
        }
    }

    public static final class PickSection {
        public final String title;
        public final List<PickItem> items;

        public PickSection(String title,
                List<PickItem> items) {
            this.title = title;
            this.items = items;
        }
    }

    private static LinearLayout sheetBox(Context ctx,
            String title, String subtitle) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 20), dp(ctx, 12),
                dp(ctx, 20), dp(ctx, 30)); // v1206 A案 sheet 12/20/30
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        float r = dp(ctx, 26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0,
                0, 0});
        box.setBackground(bg);
        // 抓手 42×5 #DBE5EE
        View grab = new View(ctx);
        grab.setBackground(rounded(
                LINE, dp(ctx, 999)));
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(dp(ctx, 42),
                        dp(ctx, 5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(ctx, 12);
        grab.setLayoutParams(glp);
        box.addView(grab);
        box.addView(tv(ctx, title, 18, INK, true)); // v1206 A案 sheet 题18
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = tv(ctx, subtitle, 12.5f, SUB,
                    false);
            st.setPadding(0, dp(ctx, 3), 0, dp(ctx, 4));
            box.addView(st);
        }
        return box;
    }

    private static Dialog sheetDialog(Context ctx,
            View box) {
        Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(box);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.45f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
        return dlg;
    }

    private static TextView cancelBar(final Context ctx,
            final Dialog dlg) {
        TextView cancel = tv(ctx, "取消", 14, SUB, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(ctx, 12), 0, dp(ctx, 12));
        cancel.setBackground(rounded(CHIP_BG, dp(ctx, 12)));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 12);
        cancel.setLayoutParams(lp);
        cancel.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                    }
                });
        return cancel;
    }

    /** 选择底部弹窗：分区（推荐置顶由调用方排）+
     *  全量列表 + 选中青绿勾 + 底部取消全宽；
     *  footerLabel 非空时取消上方加一颗主按钮
     *  （手填入口等）。 */
    public static void showPicker(Context ctx, String title,
            String subtitle, List<PickSection> sections,
            String footerLabel,
            final Runnable footerAction) {
        LinearLayout box = sheetBox(ctx, title, subtitle);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int rows = 0;
        for (PickSection sec : sections) {
            if (sec.title != null && !sec.title.isEmpty()) {
                TextView h = tv(ctx, sec.title, 12.5f,
                        TEAL_D, true);
                LinearLayout.LayoutParams hLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                hLp.topMargin = dp(ctx, 12);
                hLp.bottomMargin = dp(ctx, 6);
                h.setLayoutParams(hLp);
                list.addView(h);
            }
            for (PickItem it : sec.items) {
                rows++;
                final PickItem item = it;
                LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(dp(ctx, 10), dp(ctx, 10),
                        dp(ctx, 10), dp(ctx, 10));
                r.setMinimumHeight(dp(ctx, 56));
                if (item.selected) {
                    r.setBackground(roundedStroke(ICON_BG,
                            dp(ctx, 14),
                            Math.max(1, dp(ctx, 1)), TEAL));
                }
                LinearLayout texts = new LinearLayout(ctx);
                texts.setOrientation(
                        LinearLayout.VERTICAL);
                texts.addView(tv(ctx, item.label, 15,
                        item.selected ? TEAL_D : INK,
                        item.selected));
                if (!item.sub.isEmpty()) {
                    texts.addView(tv(ctx, item.sub, 12.5f,
                            SUB, false));
                }
                r.addView(texts,
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1f));
                if (!item.badge.isEmpty()) {
                    r.addView(badge(ctx, item.badge));
                }
                if (item.selected) {
                    TextView check = tv(ctx, "✓", 17, TEAL,
                            true);
                    check.setPadding(dp(ctx, 10), 0, 0, 0);
                    r.addView(check);
                }
                list.addView(r);
                list.addView(hairline(ctx));
                r.setTag(item);
            }
        }
        ScrollView sc = new ScrollView(ctx);
        sc.addView(list);
        int hgt = Math.min(dp(ctx, 480),
                dp(ctx, 40) + rows * dp(ctx, 58)
                        + sections.size() * dp(ctx, 34));
        sc.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, hgt));
        box.addView(sc);
        final Dialog dlg = sheetDialog(ctx, box);
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            Object tag = v.getTag();
            if (tag instanceof PickItem) {
                final PickItem item = (PickItem) tag;
                if (item.action != null) {
                    v.setOnClickListener(
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View vv) {
                                    dlg.dismiss();
                                    item.action.run();
                                }
                            });
                }
            }
        }
        if (footerLabel != null) {
            TextView fb = primaryBtn(ctx, footerLabel);
            LinearLayout.LayoutParams flp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            flp.topMargin = dp(ctx, 12);
            fb.setLayoutParams(flp);
            fb.setPadding(0, dp(ctx, 12), 0, dp(ctx, 12));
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
            box.addView(fb);
        }
        box.addView(cancelBar(ctx, dlg));
        dlg.show();
    }

    /** 确认底部弹窗：标题+正文+主/次按钮（主按钮
     *  青绿实心，danger 时红字次形保留语义）。 */
    public static void showConfirm(Context ctx,
            String title, String message,
            String okLabel, boolean danger,
            final Runnable okAction) {
        LinearLayout box = sheetBox(ctx, title, null);
        if (message != null && !message.isEmpty()) {
            TextView m = tv(ctx, message, 13.5f, SUB,
                    false);
            m.setLineSpacing(0, 1.5f);
            m.setPadding(0, dp(ctx, 6), 0, dp(ctx, 4));
            box.addView(m);
        }
        final Dialog dlg = sheetDialog(ctx, box);
        TextView ok = danger
                ? softBtn(ctx, okLabel)
                : primaryBtn(ctx, okLabel);
        if (danger) {
            ok.setTextColor(ROSE);
            ok.setBackground(rounded(ROSE_BG,
                    dp(ctx, 12)));
        }
        LinearLayout.LayoutParams olp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = dp(ctx, 14);
        ok.setLayoutParams(olp);
        ok.setPadding(0, dp(ctx, 12), 0, dp(ctx, 12));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                if (okAction != null) {
                    okAction.run();
                }
            }
        });
        box.addView(ok);
        box.addView(cancelBar(ctx, dlg));
        dlg.show();
    }

    /** 表单底部弹窗：标题+说明+内容+主按钮+取消。 */
    public static void showForm(Context ctx, String title,
            String subtitle, View content, String okLabel,
            final Runnable okAction) {
        LinearLayout box = sheetBox(ctx, title, subtitle);
        if (content != null) {
            box.addView(content);
        }
        final Dialog dlg = sheetDialog(ctx, box);
        if (okLabel != null) {
            TextView ok = primaryBtn(ctx, okLabel);
            LinearLayout.LayoutParams olp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            olp.topMargin = dp(ctx, 14);
            ok.setLayoutParams(olp);
            ok.setPadding(0, dp(ctx, 12), 0, dp(ctx, 12));
            ok.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dlg.dismiss();
                            if (okAction != null) {
                                okAction.run();
                            }
                        }
                    });
            box.addView(ok);
        }
        box.addView(cancelBar(ctx, dlg));
        dlg.show();
    }
}
