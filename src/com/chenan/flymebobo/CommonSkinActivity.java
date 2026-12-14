package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 皮肤页（v1134 按预览 A「大图画廊」定版重
 * 做版式；v1125 起通用/节日/节气三组同页的口
 * 径不变）：顶部当前在身皮的沉浸大图（带药丸
 * 套皮预览）→ 节日优先说明条 → 三组横滑大卡
 * （通用皮肤 6 款 + 节日皮肤 13 款 + 节气皮
 * 肤 24 款），每张卡带该款本体景缩略。
 *
 * 状态表达只留功能性四样（wei 定）：使用中
 * （当前在身款，卡面青绿描边 + ✓ 圆标 + 徽
 * 标）、默认（星夜）、手动选中（已选但未在
 * 身）、未解锁（节日/节气皮灰化景 + 锁标 +
 * 解锁说明）；节日窗口自动在身另有「节日自
 * 动 · 窗口内」徽标与大图副文案。不挂任何营
 * 销类标签。
 *
 * 选中口径（与 v1125 一致、本版零改动）：
 * · 通用皮肤点选即上身为底色基线（深浅由该款
 *   lightSide 派生，黑/白模式已取消、无裸底
 *   状态；选中通用皮肤同时清手动皮肤、并在节
 *   日窗口内写撤下标记退出窗口自动皮）；
 * · 节日/节气皮肤：已解锁的可点选（窗口结束
 *   次日起解锁；自用版构建期全解锁），点选即
 *   手动皮肤（festSkinManual/Day 两键），优先
 *   级 手动＞窗口自动＞通用基线不变；未解锁的
 *   灰置展示、标解锁日期，不可点。
 * · 切皮那一刻强行把信息卡透明度落到 70%
 *   （v1129 forceInfoAlpha70OnSkinSwitch 钩
 *   子保留在两个 apply 入口）。
 * 写键口径与皮肤键全线统一（prefs 落盘 → 同
 * 步镜像 → saveAll → FEATURE_TOGGLE 广播投
 * SystemUI 包名）。 */
public class CommonSkinActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TEAL_DARK = Color.rgb(13, 159, 138);
    private static final int INK = Color.rgb(20, 28, 36);
    private static final int SUB = Color.rgb(122, 135, 148);
    private static final int FAINT = Color.rgb(122, 135, 148);
    private static final int CARD_SUB = Color.rgb(138, 160, 171);
    private static final int HAIR = Color.rgb(232, 237, 241);
    private static final int PAGE_BG = Color.rgb(251, 252, 253);
    private static final int BADGE_AUTO_BG = Color.rgb(180, 35, 42);
    private static final int BADGE_AUTO_FG = Color.rgb(255, 233, 184);
    private static final int BADGE_MANUAL_BG = Color.rgb(228, 243, 240);
    private static final int HERO_LABEL = Color.rgb(255, 217, 138);
    private static final int HERO_SUB = Color.argb(224, 255, 240, 220);
    private static final int PRI_BG = Color.rgb(255, 247, 232);
    private static final int PRI_BORDER = Color.rgb(240, 220, 178);
    private static final int PRI_INK = Color.rgb(122, 90, 23);
    private static final int PRI_HEAD = Color.rgb(154, 59, 18);

    private ScrollView root;
    private LinearLayout box;
    private boolean enterPlayed;
    // v1205: 三组（通用/节日/节气）手风琴互斥，
    // 每次 buildContent 重登记。
    private final SettingsUi.Accordion foldAccordion =
            new SettingsUi.Accordion();

    /** 节日/节气一行的快照（解锁判定含农历扫
     * 描，后台线程算）。 */
    private static class FestEntry {
        FestSkin.Skin skin;
        boolean unlocked;
        long nextUnlockDay = -1;
    }

    private static class Snapshot {
        FestSkin.Skin windowAuto;
        FestSkin.Skin manual;
        FestSkin.Skin common;
        FestSkin.Skin effective;
        final List<FestEntry> festivals =
                new ArrayList<>();
        final List<FestEntry> terms =
                new ArrayList<>();
    }

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    public float density() {
        return getResources().getDisplayMetrics()
                .density;
    }

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("皮肤");
        root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);
        rebuild();
        playEnterAnimation();
    }

    private void rebuild() {
        box.removeAllViews();
        buildHeader(box);
        TextView loading = new TextView(this);
        loading.setText("正在整理皮肤…");
        loading.setTextSize(13);
        loading.setTextColor(SUB);
        loading.setPadding(dp(4), dp(16), 0, 0);
        box.addView(loading);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Snapshot snap = computeSnapshot();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) {
                            buildContent(snap);
                        }
                    }
                });
            }
        }).start();
    }

    private Snapshot computeSnapshot() {
        Snapshot snap = new Snapshot();
        snap.windowAuto = FestSkin.windowSkin();
        snap.manual = FestSkin.manualSkin();
        snap.common = FestSkin.commonCurrent();
        snap.effective = FestSkin.effective();
        long today = FestSkin.todayDayNum();
        long epoch = FestSkin.collectionEpochDay(this);
        for (FestSkin.Skin s : FestSkin.allSkins()) {
            FestEntry e = new FestEntry();
            e.skin = s;
            e.unlocked = FestSkin.isUnlocked(s, today,
                    epoch);
            if (!e.unlocked) {
                FestSkin.CollectInfo ci =
                        FestSkin.collectInfo(s, today);
                e.nextUnlockDay = ci.nextUnlockDay;
            }
            if (s.festival) {
                snap.festivals.add(e);
            } else {
                snap.terms.add(e);
            }
        }
        return snap;
    }

    // ————— 页头（预览 A 顶栏：返回圆钮 + 标题
    // + 总款数） —————

    private void buildHeader(LinearLayout parent) {
        // v1203: 页头换 SettingsUi.header 形态
        // （36 白返回钮 + 20 标题 + 12.5 副题），
        // 右侧总款数保留。
        LinearLayout row = SettingsUi.header(this, "皮肤",
                "通用、节日、节气三组，点选即可换穿");
        int total = FestSkin.commonSkins().length
                + FestSkin.allSkins().length;
        TextView count = new TextView(this);
        count.setText(total + " 款");
        count.setTextSize(12.5f);
        count.setTextColor(SettingsUi.MUTED);
        count.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        row.addView(count);
        parent.addView(row);
    }

    // ————— 内容（预览 A：大图 → 优先说明 →
    // 三组横滑大卡 → 页脚） —————

    private void buildContent(Snapshot snap) {
        box.removeAllViews();
        foldAccordion.clear();
        buildHeader(box);
        buildHero(box, snap);
        buildPriority(box);
        List<CardItem> common = new ArrayList<>();
        for (FestSkin.Skin s : FestSkin.commonSkins()) {
            common.add(new CardItem(s, false, -1));
        }
        buildRailGroup(box, "skin_common", "通用皮肤",
                common.size() + " 款 · 常驻衣柜，随时可换",
                common, snap);
        buildRailGroup(box, "skin_festival", "节日皮肤",
                snap.festivals.size()
                        + " 款 · 窗口内自动上身，过节解锁",
                toItems(snap.festivals), snap);
        buildRailGroup(box, "skin_term", "节气皮肤",
                snap.terms.size()
                        + " 款 · 随节气轮换，也可手动选",
                toItems(snap.terms), snap);
        // v1205: 旧版三组多开存量只留一组——当前
        // 生效皮所在组开着则留它（选完皮重建不把
        // 刚选的那组收掉），否则留第一个开着的。
        String preferred = "skin_common";
        if (snap.effective != null
                && FestSkin.commonById(
                        snap.effective.id) == null) {
            preferred = snap.effective.festival
                    ? "skin_festival" : "skin_term";
        }
        foldAccordion.normalize(preferred);
        buildEndLine(box);
        buildFootnote(box);
    }

    private static class CardItem {
        FestSkin.Skin skin;
        boolean locked;
        long nextUnlockDay;

        CardItem(FestSkin.Skin skin, boolean locked,
                long nextUnlockDay) {
            this.skin = skin;
            this.locked = locked;
            this.nextUnlockDay = nextUnlockDay;
        }
    }

    private List<CardItem> toItems(List<FestEntry> list) {
        List<CardItem> out = new ArrayList<>();
        for (FestEntry e : list) {
            out.add(new CardItem(e.skin, !e.unlocked,
                    e.nextUnlockDay));
        }
        return out;
    }

    // ————— 状态判定（功能性状态，仅此四类） —————

    private boolean isEffective(FestSkin.Skin skin,
            Snapshot snap) {
        return snap.effective != null
                && skin.id.equals(snap.effective.id);
    }

    /** 节日窗口自动皮正压在身上（手动皮在场时
     * 自动皮不算在身）。 */
    private boolean isAutoOnBody(FestSkin.Skin skin,
            Snapshot snap) {
        return snap.manual == null
                && snap.windowAuto != null
                && skin.id.equals(snap.windowAuto.id)
                && isEffective(skin, snap);
    }

    private boolean isUserPick(FestSkin.Skin skin,
            Snapshot snap) {
        return (snap.manual != null
                && skin.id.equals(snap.manual.id))
                || (snap.common != null
                && skin.id.equals(snap.common.id));
    }

    // ————— 大图区（当前在身皮沉浸大图 + 药丸
    // 套皮预览 + 底部说明） —————

    private void buildHero(LinearLayout parent,
            Snapshot snap) {
        FestSkin.Skin eff = snap.effective != null
                ? snap.effective
                : FestSkin.commonById("xingye");
        if (eff == null) {
            return;
        }
        FrameLayout hero = new FrameLayout(this);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT, dp(248));
        hlp.topMargin = dp(12);
        hero.setLayoutParams(hlp);
        hero.addView(new SkinSceneView(eff, false, 26,
                        true),
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        FrameLayout.LayoutParams
                                .MATCH_PARENT));
        hero.addView(buildHeroMock(eff),
                heroMockParams());
        hero.addView(buildHeroCaption(eff, snap),
                heroCaptionParams());
        parent.addView(hero);
    }

    private FrameLayout.LayoutParams heroMockParams() {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        FrameLayout.LayoutParams
                                .WRAP_CONTENT);
        lp.gravity = Gravity.TOP;
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.topMargin = dp(20);
        return lp;
    }

    private FrameLayout.LayoutParams heroCaptionParams() {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        FrameLayout.LayoutParams
                                .WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.leftMargin = dp(18);
        lp.rightMargin = dp(18);
        lp.bottomMargin = dp(16);
        return lp;
    }

    /** 大图上半的药丸套皮预览：毛玻璃小卡里放
     * 一枚真药丸（PillSceneBg 本体套皮）+ 两条
     * 骨架线，照预览 A 的 mock 画法。 */
    private View buildHeroMock(FestSkin.Skin eff) {
        LinearLayout glass = new LinearLayout(this);
        glass.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(41, 255, 250, 240));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1),
                Color.argb(110, 255, 235, 200));
        glass.setBackground(bg);
        glass.setPadding(dp(14), dp(12), dp(14),
                dp(12));
        TextView pill = new TextView(this);
        pill.setText("通知药丸 · 套皮预览");
        pill.setTextSize(11.5f);
        pill.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        pill.setTextColor(eff.pillInk != 0
                ? eff.pillInk : Color.WHITE);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), 0, dp(12), 0);
        pill.setBackground(new FestSkin.PillSceneBg(
                eff, density(), false));
        glass.addView(pill,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT, dp(30)));
        glass.addView(skeletonLine(-1),
                lineParams(-1, dp(11)));
        glass.addView(skeletonLine(dp(160)),
                lineParams(dp(160), dp(8)));
        return glass;
    }

    private View skeletonLine(int widthPx) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.argb(120, 255, 240, 214));
        d.setCornerRadius(dp(4));
        v.setBackground(d);
        return v;
    }

    private LinearLayout.LayoutParams lineParams(
            int widthPx, int topMargin) {
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        widthPx < 0
                                ? LinearLayout
                                        .LayoutParams
                                        .MATCH_PARENT
                                : widthPx, dp(8));
        lp.topMargin = topMargin;
        return lp;
    }

    private View buildHeroCaption(FestSkin.Skin eff,
            Snapshot snap) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView now = new TextView(this);
        now.setText("当前在身");
        now.setTextSize(11);
        now.setTextColor(HERO_LABEL);
        now.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        now.setLetterSpacing(0.16f);
        col.addView(now);
        TextView name = new TextView(this);
        name.setText(eff.name);
        name.setTextSize(34);
        name.setTextColor(Color.WHITE);
        name.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        LinearLayout.LayoutParams nlp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        nlp.topMargin = dp(3);
        name.setLayoutParams(nlp);
        col.addView(name);
        LinearLayout badges = badgeRow(eff, snap,
                false);
        if (badges != null) {
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            blp.topMargin = dp(7);
            badges.setLayoutParams(blp);
            col.addView(badges);
        }
        TextView sub = new TextView(this);
        sub.setText(heroSub(eff, snap));
        sub.setTextSize(12);
        sub.setTextColor(HERO_SUB);
        sub.setLineSpacing(0f, 1.35f);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        slp.topMargin = dp(7);
        sub.setLayoutParams(slp);
        col.addView(sub);
        return col;
    }

    private String heroSub(FestSkin.Skin eff,
            Snapshot snap) {
        if (isAutoOnBody(eff, snap)) {
            if (snap.common != null) {
                return "手动选的是" + snap.common.name
                        + ("xingye".equals(
                                snap.common.id)
                                ? "（默认）" : "")
                        + "，窗口结束自动回来。";
            }
            return "节日窗口内自动展示，点选任一通"
                    + "用款即退出。";
        }
        if (snap.manual != null
                && eff.id.equals(snap.manual.id)) {
            return "手动选择，优先于节日窗口的自动"
                    + "展示。";
        }
        return "点选其他任意一款即可换穿。";
    }

    // ————— 节日优先说明条（预览 A 原文） —————

    private void buildPriority(LinearLayout parent) {
        String head = "节日优先：";
        String body = "节日窗口内节日皮自动压过通"
                + "用皮；点选任一通用款即退出节日皮"
                + "，本次窗口内不再盖回。";
        SpannableString ss = new SpannableString(
                head + body);
        ss.setSpan(new StyleSpan(Typeface.BOLD), 0,
                head.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new ForegroundColorSpan(PRI_HEAD),
                0, head.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView tv = new TextView(this);
        tv.setText(ss);
        tv.setTextSize(12);
        tv.setTextColor(PRI_INK);
        tv.setLineSpacing(0f, 1.4f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PRI_BG);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), PRI_BORDER);
        tv.setBackground(bg);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        lp.topMargin = dp(12);
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    // ————— 横滑大卡组 —————

    /** v1203: 组头右侧状态（真实值）——在身款
     *  在本组时报款名，否则报已解锁数。 */
    private String railStatus(List<CardItem> items,
            Snapshot snap) {
        int unlocked = 0;
        for (CardItem it : items) {
            if (!it.locked) {
                unlocked++;
            }
            if (isEffective(it.skin, snap)) {
                return "使用中 · " + it.skin.name;
            }
        }
        return "已解锁 " + unlocked + "/" + items.size();
    }

    private void buildRailGroup(LinearLayout parent,
            final String foldKey, String title, String sub,
            List<CardItem> items, Snapshot snap) {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        glp.topMargin = dp(22);
        group.setLayoutParams(glp);
        // v1203: 组头可折叠——左标题/副文、右侧
        // 状态（在身款名或已解锁数）+ 折叠箭头，
        // 折叠横滑轨并落 uistate 小账记住
        // （默认展开）。
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(2), dp(4), dp(2), dp(4));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT,
                1f));
        TextView name = new TextView(this);
        name.setText(title);
        name.setTextSize(16.5f);
        name.setTextColor(INK);
        name.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(name);
        TextView subTv = new TextView(this);
        subTv.setText(sub);
        subTv.setTextSize(11.5f);
        subTv.setTextColor(FAINT);
        subTv.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(subTv);
        head.addView(texts);
        TextView status = new TextView(this);
        status.setText(railStatus(items, snap));
        status.setTextSize(12.5f);
        status.setTextColor(SettingsUi.SUB);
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
        group.addView(head);
        final HorizontalScrollView rail =
                new HorizontalScrollView(this);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setOverScrollMode(
                View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setPadding(dp(2), dp(10), dp(2), dp(6));
        for (int i = 0; i < items.size(); i++) {
            View card = buildSkinCard(items.get(i),
                    snap);
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            dp(166),
                            LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            if (i > 0) {
                clp.leftMargin = dp(12);
            }
            card.setLayoutParams(clp);
            track.addView(card);
        }
        rail.addView(track);
        group.addView(rail);
        final boolean[] open = {SettingsUi.foldGet(this,
                foldKey, true)};
        rail.setVisibility(open[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(open[0] ? -90 : 90);
        // v1205: 三组手风琴登记，展开本组自动收
        // 起其余组。
        foldAccordion.register(foldKey,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return open[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        open[0] = o;
                        rail.setVisibility(o
                                ? View.VISIBLE
                                : View.GONE);
                        chev.setRotation(o ? -90 : 90);
                        SettingsUi.foldPut(
                                CommonSkinActivity.this,
                                foldKey, o);
                    }
                });
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open[0] = !open[0];
                rail.setVisibility(open[0]
                        ? View.VISIBLE : View.GONE);
                chev.setRotation(open[0] ? -90 : 90);
                SettingsUi.foldPut(
                        CommonSkinActivity.this, foldKey,
                        open[0]);
                if (open[0]) {
                    foldAccordion.opened(foldKey);
                }
            }
        });
        parent.addView(group);
    }

    private View buildSkinCard(final CardItem item,
            Snapshot snap) {
        final FestSkin.Skin skin = item.skin;
        boolean effective = isEffective(skin, snap);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        if (effective) {
            bg.setStroke(dp(2), TEAL);
            card.setElevation(dp(5));
        } else {
            // v1203: 非选中卡描边改 LINE 细边
            // （内容色不动）。
            bg.setStroke(Math.max(1, dp(1)),
                    SettingsUi.LINE);
        }
        card.setBackground(bg);
        card.setPadding(dp(8), dp(8), dp(8), dp(11));
        FrameLayout sceneBox = new FrameLayout(this);
        sceneBox.addView(new SkinSceneView(skin,
                        item.locked, 14, false),
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        FrameLayout.LayoutParams
                                .MATCH_PARENT));
        if (effective) {
            sceneBox.addView(checkMark(), markParams());
        } else if (item.locked) {
            sceneBox.addView(new LockMarkView(),
                    markParams());
        }
        card.addView(sceneBox,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT, dp(104)));
        TextView name = new TextView(this);
        name.setText(skin.name);
        name.setTextSize(15);
        name.setTextColor(INK);
        name.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        LinearLayout.LayoutParams nlp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        nlp.leftMargin = dp(4);
        nlp.topMargin = dp(9);
        name.setLayoutParams(nlp);
        card.addView(name);
        LinearLayout badges = badgeRow(skin, snap,
                item.locked);
        if (badges != null) {
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            blp.leftMargin = dp(4);
            blp.topMargin = dp(5);
            badges.setLayoutParams(blp);
            card.addView(badges);
        }
        TextView sub = new TextView(this);
        sub.setText(cardSub(item, snap));
        sub.setTextSize(10.5f);
        sub.setTextColor(CARD_SUB);
        sub.setLineSpacing(0f, 1.3f);
        sub.setMinHeight(dp(15));
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        slp.leftMargin = dp(4);
        slp.topMargin = dp(5);
        sub.setLayoutParams(slp);
        card.addView(sub);
        if (!item.locked) {
            card.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (skin.common) {
                                applyCommonSkin(skin);
                            } else {
                                applyFestSkin(skin);
                            }
                        }
                    });
        }
        return card;
    }

    private String cardSub(CardItem item,
            Snapshot snap) {
        FestSkin.Skin skin = item.skin;
        if (item.locked) {
            if (item.nextUnlockDay >= 0) {
                return fmtDay(item.nextUnlockDay)
                        + " 解锁，之后可随时手动启用";
            }
            return skin.festival
                    ? "节日过后解锁，可随时手动启用"
                    : "节气过后解锁，可随时手动启用";
        }
        if (isEffective(skin, snap)) {
            if (isAutoOnBody(skin, snap)) {
                return "窗口内自动在身，压过通用皮";
            }
            if (snap.manual != null
                    && skin.id.equals(snap.manual.id)) {
                return "手动选择";
            }
            return "点选其他款即可换穿";
        }
        if (isUserPick(skin, snap)
                && snap.windowAuto != null
                && isEffective(snap.windowAuto, snap)) {
            return "窗口结束自动回来";
        }
        return "点选即切换";
    }

    private FrameLayout.LayoutParams markParams() {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(dp(24),
                        dp(24));
        lp.gravity = Gravity.TOP | Gravity.RIGHT;
        lp.topMargin = dp(8);
        lp.rightMargin = dp(8);
        return lp;
    }

    private View checkMark() {
        TextView tv = new TextView(this);
        tv.setText("✓");
        tv.setTextSize(13);
        tv.setTextColor(Color.WHITE);
        tv.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(TEAL);
        tv.setBackground(d);
        tv.setElevation(dp(2));
        return tv;
    }

    /** 锁标（预览 A 同形：深色半透圆底 + 白锁
     * 体/锁梁）。 */
    private class LockMarkView extends View {
        private final Paint p = new Paint(
                Paint.ANTI_ALIAS_FLAG);

        LockMarkView() {
            super(CommonSkinActivity.this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float u = w / 24f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb(168, 24, 34, 40));
            canvas.drawCircle(w / 2f, h / 2f, w / 2f,
                    p);
            p.setColor(Color.WHITE);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * u);
            canvas.drawArc(new RectF(8.2f * u,
                    5.6f * u, 15.8f * u, 13.2f * u),
                    180f, 180f, false, p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(5.4f * u,
                    11f * u, 18.6f * u, 19.6f * u),
                    2f * u, 2f * u, p);
        }
    }

    // ————— 徽标（只用功能性状态） —————

    /** 返回一行徽标；无状态可标时返回 null。
     * 顺序：在身 → 节日自动 → 默认 → 手动选中
     * → 未解锁。 */
    private LinearLayout badgeRow(FestSkin.Skin skin,
            Snapshot snap, boolean locked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean any = false;
        if (isEffective(skin, snap)) {
            addBadge(row, "✓ 使用中", TEAL,
                    Color.WHITE, 0, any);
            any = true;
            if (isAutoOnBody(skin, snap)) {
                addBadge(row, "节日自动 · 窗口内",
                        BADGE_AUTO_BG, BADGE_AUTO_FG,
                        0, any);
            }
        }
        if ("xingye".equals(skin.id)) {
            addBadge(row, "默认", Color.WHITE,
                    TEAL_DARK, TEAL, any);
            any = true;
        }
        if (!isEffective(skin, snap)
                && isUserPick(skin, snap)) {
            addBadge(row, "手动选中",
                    BADGE_MANUAL_BG, TEAL_DARK, 0,
                    any);
            any = true;
        }
        if (locked) {
            addBadge(row, "未解锁",
                    Color.argb(184, 30, 40, 46),
                    Color.WHITE, 0, any);
            any = true;
        }
        return any ? row : null;
    }

    private void addBadge(LinearLayout row, String text,
            int bgColor, int textColor, int stroke,
            boolean gapBefore) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(10);
        tv.setTextColor(textColor);
        tv.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        tv.setPadding(dp(7), dp(4), dp(7), dp(4));
        tv.setSingleLine(true);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bgColor);
        d.setCornerRadius(dp(20));
        if (stroke != 0) {
            d.setStroke(dp(1), stroke);
        }
        tv.setBackground(d);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        if (gapBefore) {
            lp.leftMargin = dp(5);
        }
        tv.setLayoutParams(lp);
        row.addView(tv);
    }

    private void buildEndLine(LinearLayout parent) {
        TextView tv = new TextView(this);
        tv.setText("横滑每组大卡 · 点选即切换");
        tv.setTextSize(11.5f);
        tv.setTextColor(FAINT);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        lp.topMargin = dp(20);
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    private void buildFootnote(LinearLayout parent) {
        TextView tv = new TextView(this);
        tv.setText("皮肤只是皮肤：通用皮肤不锁任"
                + "何数值——面板透明度、各卡透明度、"
                + "圆角等滑杆照常生效，桌面图标不跟"
                + "着换；节日皮肤、节气皮肤在各自节"
                + "期内自动展示，节期过后解锁、随时"
                + "可在这里手动穿，手动选的优先于自"
                + "动展示，节日皮肤会换桌面图标（节"
                + "期过后自动还原）。");
        tv.setTextSize(12);
        tv.setTextColor(SUB);
        tv.setLineSpacing(0f, 1.35f);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        lp.topMargin = dp(12);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    // ————— 写键（皮肤键同口径，见类注） —————

    private SharedPreferences prefs() {
        return getSharedPreferences(
                "flymebobo_features", MODE_PRIVATE);
    }

    private void broadcastStringKey(String key,
            String pos) {
        Intent it = new Intent(
                NotificationService
                        .ACTION_FEATURE_TOGGLE);
        it.setPackage("com.android.systemui");
        it.putExtra("key", key);
        it.putExtra("pos", pos);
        sendBroadcast(it);
    }

    /** 选通用皮肤：清手动皮肤 + 节日窗口内写撤
     * 下标记退出自动皮 + 落选中款（深浅派生随
     * 选中款走，黑/白模式已取消、不再另发深浅
     * 广播）。 */
    public void applyCommonSkin(FestSkin.Skin skin) {
        SharedPreferences sp = prefs();
        boolean festWas = FestSkin.current() != null;
        if (FestSkin.manualSkin() != null) {
            FeatureFlags.festSkinManual = "";
            FeatureFlags.festSkinManualDay = "";
            sp.edit().putString("festSkinManual", "")
                    .putString("festSkinManualDay", "")
                    .apply();
            SettingsStore.syncFestSkinMirrorNow(this,
                    "festSkinManual", "", "app");
            SettingsStore.syncFestSkinMirrorNow(this,
                    "festSkinManualDay", "", "app");
            SettingsStore.saveAll(this);
            broadcastStringKey("festSkinManual", "");
            broadcastStringKey("festSkinManualDay",
                    "");
        }
        String instanceKey =
                FestSkin.currentInstanceKey();
        if (instanceKey != null) {
            FeatureFlags.festSkinDismissed =
                    instanceKey;
            sp.edit().putString("festSkinDismissed",
                    instanceKey).apply();
            SettingsStore.syncFestSkinMirrorNow(this,
                    "festSkinDismissed", instanceKey,
                    "app");
            SettingsStore.saveAll(this);
            broadcastStringKey("festSkinDismissed",
                    instanceKey);
        }
        FeatureFlags.applyCommonSkinSelection(skin.id);
        sp.edit().putString("commonSkin", skin.id)
                .apply();
        SettingsStore.syncFestSkinMirrorNow(this,
                "commonSkin", skin.id, "app");
        SettingsStore.saveAll(this);
        broadcastStringKey("commonSkin", skin.id);
        FileLog.i("CommonSkin -> " + skin.id);
        forceInfoAlpha70OnSkinSwitch(skin.id);
        FestIconSync.apply(this);
        Toast.makeText(this, festWas
                ? "已退出节日皮肤，换上「" + skin.name
                        + "」"
                : "已换上「" + skin.name + "」",
                Toast.LENGTH_SHORT).show();
        rebuild();
    }

    /** 选节日/节气皮肤：写手动皮肤两键（与原节
     * 日皮肤收藏页 setManual 同口径）。手动优先
     * 于窗口自动，窗口皮不需另写撤下标记。 */
    public void applyFestSkin(FestSkin.Skin skin) {
        String day = Long.toString(
                FestSkin.todayDayNum());
        FeatureFlags.festSkinManual = skin.id;
        FeatureFlags.festSkinManualDay = day;
        prefs().edit()
                .putString("festSkinManual", skin.id)
                .putString("festSkinManualDay", day)
                .apply();
        SettingsStore.syncFestSkinMirrorNow(this,
                "festSkinManual", skin.id, "app");
        SettingsStore.syncFestSkinMirrorNow(this,
                "festSkinManualDay", day, "app");
        SettingsStore.saveAll(this);
        broadcastStringKey("festSkinManual", skin.id);
        broadcastStringKey("festSkinManualDay", day);
        FileLog.i("FestSkin manual -> " + skin.id);
        forceInfoAlpha70OnSkinSwitch(skin.id);
        FestIconSync.apply(this);
        Toast.makeText(this, "已穿上「" + skin.name
                + "」，在皮肤页可随时换款",
                Toast.LENGTH_SHORT).show();
        rebuild();
    }

    /** v1129（wei 定稿）：切皮那一刻一次性把信息
     * 卡透明度强行落到显示 70%（内部不透明 30）——
     * 写存储覆盖旧值：lightPanelStyle 打包串 [5]
     * 项改 30 后同 saveLightPanelStyle 通道落盘
     * （prefs + saveAll 备份 + FEATURE_TOGGLE 广
     * 播带 style extra），消费端照常读存储、无持
     * 续解析覆盖；切完之后用户可再拨滑杆、手动值
     * 在该皮肤期间有效，下次再切皮再落 70。落值
     * 回执一行 forced=70 by skin switch（App 侧
     * FileLog 直入导出日志）。 */
    private void forceInfoAlpha70OnSkinSwitch(
            String skinId) {
        try {
            SharedPreferences sp = prefs();
            int[] vals = FeatureFlags
                    .lightPanelStyleValues(
                            sp.getString(
                                    "lightPanelStyle",
                                    null));
            int prev = vals[5];
            vals[5] = 30;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < vals.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(vals[i]);
            }
            String packed = FeatureFlags
                    .parseLightPanelStyle(
                            sb.toString());
            sp.edit().putString("lightPanelStyle",
                    packed).commit();
            FeatureFlags.lightPanelStyle = packed;
            SettingsStore.saveAll(this);
            Intent i = new Intent(
                    "com.chenan.flymebobo.FEATURE_TOGGLE");
            i.putExtra("key", "lightPanelStyle");
            i.putExtra("enabled", true);
            i.putExtra("style", packed);
            sendBroadcast(i);
            FileLog.i("InfoAlpha forced=70 by skin"
                    + " switch skin=" + skinId
                    + " prevOpacity=" + prev);
        } catch (Throwable t) {
            FileLog.i("InfoAlpha force70 fail err="
                    + t);
        }
    }

    // ————— 本体景缩略（大图/卡面共用；锁定款
    // 在本体景上压一层灰罩，照预览 A 的灰化
    // 画法） —————

    private class SkinSceneView extends View {
        private final Paint paint = new Paint(
                Paint.ANTI_ALIAS_FLAG);
        private final FestSkin.Skin skin;
        private final boolean locked;
        private final int radiusDp;
        private final boolean shade;

        SkinSceneView(FestSkin.Skin skin,
                boolean locked, int radiusDp,
                boolean shade) {
            super(CommonSkinActivity.this);
            this.skin = skin;
            this.locked = locked;
            this.radiusDp = radiusDp;
            this.shade = shade;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Rect rect = new Rect(0, 0, getWidth(),
                    getHeight());
            if (rect.width() <= 0
                    || rect.height() <= 0) {
                return;
            }
            float radius = radiusDp * density();
            int save = canvas.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(rect), radius,
                    radius, Path.Direction.CW);
            canvas.clipPath(clip);
            FestSkin.drawSceneThumb(canvas, rect,
                    skin, density(), paint);
            if (shade) {
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(0,
                        rect.top, 0, rect.bottom,
                        new int[]{0x00000000,
                                0x00000000,
                                Color.argb(190, 12, 10,
                                        10)},
                        new float[]{0f, 0.42f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(rect, paint);
                paint.setShader(null);
            }
            if (locked) {
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(148, 147,
                        158, 168));
                canvas.drawRect(rect, paint);
            }
            canvas.restoreToCount(save);
        }
    }

    private String fmtDay(long epochDay) {
        java.time.LocalDate ld =
                java.time.LocalDate.ofEpochDay(epochDay);
        return ld.getMonthValue() + "月"
                + ld.getDayOfMonth() + "日";
    }

    // ————— 杂件 —————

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
            w.setStatusBarColor(0);
            w.setNavigationBarColor(0);
            w.getDecorView().setSystemUiVisibility(
                    9984);
        } catch (Throwable ignored) {
        }
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen",
                "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : dp(24);
    }

    private int navigationBarHeight() {
        int id = getResources().getIdentifier(
                "navigation_bar_height", "dimen",
                "android");
        return id > 0 ? getResources()
                .getDimensionPixelSize(id) : 0;
    }
}
