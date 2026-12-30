package com.chenan.flymebobo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** v1221: 记忆本一层平铺（家和环境卡最外面、
 * 教它记一句家卡下方常驻、按人/全部/待办平铺；
 * 家/工作与环境按钮合一）。v1202: 心语增强四块二级页（wei 批准预览
 * xin-yu-zai-cong-ming-dian-she-ji-yu-lan，令
 * 「保证和预览一样」：浅蓝灰底 #EDF2F8、白卡大
 * 圆角、青绿 #0D9F8A 点缀、状态标/筛选 chips/
 * 三按钮照预览形态，演示控件全做真功能）。
 * 入口在设置「记忆与提示词」记忆部分（wei 改定
 * 位置），mode: memory/timing/material/feedback。
 * 数据全走 XinyuEnh 独立账 + 既有 ai_memory.json /
 * flymebobo_places 预算账只读。 */
public class XinyuEnhActivity extends Activity {

    private static final int BG = Color.rgb(251, 252, 253);
    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TEAL_D = Color.rgb(13, 159, 138);
    private static final int TINT = Color.rgb(230, 245, 241);
    private static final int INK = Color.rgb(20, 28, 36);
    private static final int SUB = Color.rgb(122, 135, 148);
    private static final int MUTED = Color.rgb(122, 135, 148);
    private static final int HAIR = Color.rgb(232, 237, 241);
    private static final int AMBER_BG = Color.rgb(251, 240, 220);
    private static final int AMBER = Color.rgb(181, 114, 15);
    private static final int ROSE_BG = Color.rgb(251, 233, 238);
    private static final int ROSE = Color.rgb(200, 80, 107);
    private static final int PURPLE_BG = Color.rgb(236, 233, 247);
    private static final int PURPLE = Color.rgb(107, 92, 165);
    // v1326: 手动教深链配色（预览
    // shou-dong-jiao-shen-lian-yu-lan 原样：紫＝手动
    // 教的，蓝＝真实链接学的）。
    private static final int VIOLET1326 = Color.rgb(107, 63, 160);
    private static final int VIOLET_SOFT1326 =
            Color.rgb(239, 231, 251);
    private static final int VIOLET_URI_BG1326 =
            Color.rgb(246, 241, 253);
    private static final int VIOLET_URI1326 =
            Color.rgb(76, 53, 112);
    private static final int BLUE1326 = Color.rgb(36, 86, 166);
    private static final int BLUE_SOFT1326 =
            Color.rgb(227, 236, 251);
    private static final int RED1326 = Color.rgb(179, 38, 30);
    private static final int RED_SOFT1326 =
            Color.rgb(253, 236, 234);
    private static final int GHOST_BG1326 =
            Color.rgb(238, 243, 246);
    private static final int GHOST1326 = Color.rgb(65, 96, 107);
    private static final int TEAL_SOFT1326 =
            Color.rgb(226, 244, 240);
    private static final int GREY_PILL1326 =
            Color.rgb(238, 241, 243);
    private static final int GREY_TXT1326 =
            Color.rgb(113, 130, 138);
    private static final int FORM_BG1326 =
            Color.rgb(251, 249, 254);
    private static final int FORM_LINE1326 =
            Color.rgb(226, 213, 245);
    private static final int INPUT_LINE1326 =
            Color.rgb(213, 224, 231);

    private String mode = "memory";
    private LinearLayout box;
    private String memTab = "all";
    // v1286: 我的喜好页签状态——当前选中的大类
    // （空 = 自动选学到最多的那类）；待你确认
    // 点按后的滚动/闪烁目标与待办标记。
    private String favDomain1286 = null;
    private boolean flashPending1286 = false;
    private View pendingSectionView1286 = null;
    private final java.util.HashSet<Long> matOpen =
            new java.util.HashSet<>();
    // v1326: 手动教深链表单草稿（render() 重建页面
    // 时不丢正在填的表单；null = 没展开表单）。
    private String dlTeachPkg1326 = null;
    private String dlTeachScheme1326 = "";
    private String dlTeachHost1326 = "";
    private String dlTeachPath1326 = "";

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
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
        getWindow().setBackgroundDrawable(
                new ColorDrawable(BG));
        String m = getIntent() == null ? null
                : getIntent().getStringExtra("mode");
        if (m != null) {
            mode = m;
        }
        if ("people".equals(mode)) {
            mode = "memory";
            memTab = "people";
        } else if ("todo".equals(mode)) {
            mode = "memory";
            memTab = "todo";
        } else if ("all".equals(mode)) {
            mode = "memory";
            memTab = "all";
        }
        ScrollView root = new ScrollView(this);
        int sbId = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        root.setPadding(0, sbId > 0 ? getResources()
                .getDimensionPixelSize(sbId) : dp(24),
                0, 0);
        root.setBackgroundColor(BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int nbId = getResources().getIdentifier(
                "navigation_bar_height", "dimen",
                "android");
        box.setPadding(dp(16), dp(14), dp(16),
                (nbId > 0 ? getResources()
                        .getDimensionPixelSize(nbId) : 0)
                        + dp(88));
        root.addView(box);
        // v1247: 右下角 FAB 深色 pill「教它记一件事」
        //（只在记忆本页显示，其他二级页隐藏）。
        FrameLayout frame = new FrameLayout(this);
        frame.addView(root);
        TextView fab = new TextView(this);
        fab.setText("教它记一件事");
        fab.setTextSize(15);
        fab.setTextColor(Color.WHITE);
        fab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        fab.setPadding(dp(17), dp(13), dp(17), dp(13));
        GradientDrawable fbg = new GradientDrawable();
        fbg.setColor(INK);
        fbg.setCornerRadius(dp(999));
        fab.setBackground(fbg);
        fab.setElevation(dp(6));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                teachSheet1247(null);
            }
        });
        FrameLayout.LayoutParams flp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.END);
        flp.rightMargin = dp(16);
        flp.bottomMargin = dp(20);
        fab.setLayoutParams(flp);
        memFab1247 = fab;
        frame.addView(fab);
        setContentView(frame);
        render();
        // v1248: 设置页「地址」行两个按钮曾直达本页
        // 并立即走对应登记流程。v1251: MainActivity
        // 地址行按钮改直接登记、不再带 setPlace 跳
        // 过来；本分支只作兼容保留（记忆本页锚点
        // 「设定」仍走 onSetPlace1221）。
        final String setPlace = getIntent() == null ? null
                : getIntent().getStringExtra("setPlace");
        if ("home".equals(setPlace)
                || "work".equals(setPlace)) {
            box.post(new Runnable() {
                @Override
                public void run() {
                    onSetPlace1221(setPlace);
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (box == null) {
            return;
        }
        boolean isMem = !("timing".equals(mode)
                || "material".equals(mode)
                || "feedback".equals(mode)
                || "teach".equals(mode)
                || "restday".equals(mode)
                || "learn".equals(mode)
                || "appdb".equals(mode)
                || "corrections".equals(mode));
        if (memFab1247 != null) {
            memFab1247.setVisibility(isMem
                    ? View.VISIBLE : View.GONE);
        }
        box.removeAllViews();
        if ("timing".equals(mode)) {
            buildTiming();
        } else if ("material".equals(mode)) {
            buildMaterial();
        } else if ("feedback".equals(mode)) {
            buildFeedback();
        } else if ("teach".equals(mode)) {
            buildTeachPage();
        } else if ("restday".equals(mode)) {
            buildRestDay();
        } else if ("learn".equals(mode)) {
            buildLearn1286();
        } else if ("appdb".equals(mode)) {
            buildAppDb1292();
        } else if ("corrections".equals(mode)) {
            buildCorrectionsPage();
        } else {
            buildMemory();
        }
    }

    // ---------- 通用件（预览形态） ----------

    private void header(String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(26);
        back.setTextColor(TEAL_D);
        back.setPadding(0, 0, dp(10), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        row.addView(back);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(23); // v1206 A子页标题23
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            col.addView(s);
        }
        row.addView(col);
        box.addView(row);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.TRANSPARENT); // v1206 A弱卡片
        bg.setCornerRadius(dp(14));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        box.addView(c);
        return c;
    }

    private TextView tv(LinearLayout parent, String text,
            float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
        }
        parent.addView(t);
        return t;
    }

    private TextView pill(String text, int bgColor,
            int fg) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextSize(11);
        p.setTextColor(fg);
        p.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        p.setPadding(dp(8), dp(2), dp(8), dp(2));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(999));
        p.setBackground(bg);
        return p;
    }

    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(1) / 2));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private String fmtTime(long ts) {
        if (ts <= 0) {
            return "";
        }
        long now = System.currentTimeMillis();
        SimpleDateFormat hm = new SimpleDateFormat(
                "HH:mm", Locale.CHINA);
        String day = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(ts));
        String today = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(now));
        String yday = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date(
                        now - 86400000L));
        if (day.equals(today)) {
            return "今天 " + hm.format(new Date(ts));
        }
        if (day.equals(yday)) {
            return "昨天 " + hm.format(new Date(ts));
        }
        return new SimpleDateFormat("M月d日 HH:mm",
                Locale.CHINA).format(new Date(ts));
    }

    // ---------- 01 记忆本看得见 ----------

    private static class MemEntry {
        String group;
        int groupIdx;
        int idx;
        String text;
        String since;
        String detail;
    }

    private List<MemEntry> allEntries(JSONObject mem) {
        List<MemEntry> out = new ArrayList<>();
        for (int g = 0; g < AiMemory.KEYS.length; g++) {
            JSONArray a = mem.optJSONArray(
                    AiMemory.KEYS[g]);
            if (a == null) {
                continue;
            }
            for (int i = 0; i < a.length(); i++) {
                JSONObject e = a.optJSONObject(i);
                if (e == null
                        || e.optString("text", "")
                                .isEmpty()) {
                    continue;
                }
                MemEntry me = new MemEntry();
                me.group = AiMemory.KEYS[g];
                me.groupIdx = g;
                me.idx = i;
                me.text = e.optString("text", "");
                me.since = e.optString("since", "");
                me.detail = e.optString("detail", "");
                out.add(me);
            }
        }
        return out;
    }


    // ---------- v1247 记忆本按预览重做 ----------
    // 预览：~/workspace/ts-spaces/ji-yi-ben-bu-ju-
    // zhong-xin-she-ji-yu-lan/index.html（手机样机
    // 从上到下：顶栏 / 总览卡 / 四筛 / 搜索 / 分
    // 类 chips / 分组白卡 / 按人卡片 / 待办区 /
    // 账本切换+合计大卡 / FAB+教它弹层 / 改删弹
    // 层）。v1246 的家和环境大块、教它记一句中
    // 部区块、两排旧筛、矫正记录卡、教它一条卡、
    // 按人跳转卡、上下叠放账本卡全部拿掉；周结卡
    // 移到账本页签底部（合计卡下那句周结说明已
    // 随 2026-12-19 文本清扫撤掉）。
    // 顶栏保留返回键“‹”（预览样机没有，但 App
    // 内页需要返回入口；标题/副标题/教它记 pill
    // 与预览一致）。

    private static final int SEG_BG = Color.rgb(228, 235, 243);
    private static final int CARD_BORDER =
            Color.rgb(229, 236, 243);
    private static final int DETAIL = Color.rgb(67, 87, 109);
    private static final int TAG_BLUE = Color.rgb(47, 111, 222);
    private static final int TAG_BLUE_BG =
            Color.rgb(231, 239, 253);
    private static final int TAG_DAILY = Color.rgb(154, 98, 0);
    private static final int TAG_DAILY_BG =
            Color.rgb(255, 243, 217);
    private static final int TAG_VIOLET =
            Color.rgb(108, 79, 216);
    private static final int TAG_VIOLET_BG =
            Color.rgb(238, 233, 253);
    private static final int TAG_RED = Color.rgb(201, 58, 75);
    private static final int TAG_RED_BG =
            Color.rgb(253, 236, 239);
    private static final int TAG_AMBER =
            Color.rgb(185, 106, 0);
    private static final int TAG_AMBER_BG =
            Color.rgb(255, 241, 220);
    private static final int NOTE_BG =
            Color.rgb(255, 248, 234);
    private static final int NOTE_BORDER =
            Color.rgb(243, 223, 178);
    private static final int NOTE_FG = Color.rgb(107, 75, 8);
    private static final int ACT_BG = Color.rgb(247, 250, 252);
    private static final int GRAD_TEAL2 =
            Color.rgb(11, 126, 140);

    private String memCat1247 = "all";
    // v1318: 分组折叠态（本页会话内有效，不落盘）。
    private java.util.Set<String> collapsedGroups1318 =
            new java.util.HashSet<>();
    private String memQuery1247 = "";
    private String ledgerTab1247 = "out";
    // v1248: 账本两维筛——默认按渠道筛、用途作二级筛。
    private String ledgerChannel1247 = "全部";
    private String ledgerPurpose1247 = "全部";
    private EditText memSearchInput1247;
    private boolean restoringSearch1247 = false;
    private TextView memFab1247;
    private final java.util.HashSet<String> entryOpen1247 =
            new java.util.HashSet<>();
    private List<MemEntry> pendingOnly1247 =
            new ArrayList<>();

    private static class MemCard1247 {
        String key;
        String cat;
        String title;
        String detail;
        String source;
        String since;
        boolean tentative;
        boolean corrected;
        int obs;
        String use;
        String evidence;
        MemEntry me;
        XinyuPeopleTodo.Todo todo;
        XinyuEnh.PlaceAnchor anchor;
        String anchorPrefix;
        boolean isPending;
    }

    private void buildMemory() {
        // v1361: 同类合并一次性扫一遍（里面有已跑 guard，不重复跑）——放这里是怕刚装完 SystemUI 还没重启、NS 初始化那路还没跑，用户一打开这页就该看到并好的条目。
        try {
            XinyuEnh.dedupeExistingOnce(this);
        } catch (Throwable ignored) {
        }
        // v1246: 过期待办销账（App 进程侧也跑一遍，
        // 与昨日线 digestFire 互为兜底，只跑一次）。
        XinyuPeopleTodo.migrateStale1246(this);
        XinyuPeopleTodo.PeopleView pv =
                XinyuPeopleTodo.people(this);
        JSONObject mem = AiMemory.load(this);
        List<MemEntry> entries = allEntries(mem);
        List<XinyuPeopleTodo.Todo> todos =
                XinyuPeopleTodo.todos(this);
        int openTodos = XinyuPeopleTodo.openTodoCount(this);
        int tentativeTodos = 0;
        int doneTodos = 0;
        for (XinyuPeopleTodo.Todo t : todos) {
            if ("tentative".equals(t.status)) tentativeTodos++;
            if ("done".equals(t.status)) doneTodos++;
        }
        pendingOnly1247 = pendingOnlyEntries(entries, todos);
        int tentativeMem = 0;
        for (MemEntry me : entries) {
            if (XinyuEnh.isTentative(this, me.group,
                    me.text)) {
                tentativeMem++;
            }
        }
        // v1288: 顶部分段全撤（wei 定）——记忆
        // 本 / 心语 / 学习与隐私三段不要了；学习
        // 与隐私搬进「我的 › 数据·安全·关于 ›
        // 安全」，心语走设置页管家 › 心语。
        // 顶栏：标题 + 副标题 + 右侧青色 pill。
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(26);
        back.setTextColor(TEAL_D);
        back.setPadding(0, 0, dp(10), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(back);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("记忆本");
        title.setTextSize(27);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(title);
        top.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v1317: 顶栏右上「+ 教它记」按钮删掉（wei
        // 2026-12-18 23:22 纠正：留悬浮那个）；教
        // 它记入口只剩右下角 FAB「教它记一件事」
        // （teachSheet1247 入口不变）。
        box.addView(top);
        // v1318: 绿卡撤掉，改一行小字状态条（预览
        // ji-yi-ben-zheng-ti-zhong-she-ji-yu-lan 改后）。
        buildStatusStrip1318(entries.size() + openTodos,
                openTodos, pendingOnly1247.size(),
                tentativeMem + tentativeTodos);
        // 四筛：分段式灰底容器。
        buildTabs1247(pv, openTodos,
                entries.size() + openTodos);
        // v1286: 我的喜好页签——不走搜索框与条
        // 目流，只看五大类与学点。
        if ("fav".equals(memTab)) {
            buildFav1286(mem, entries);
            return;
        }
        // 搜索框（v1318：全部条目页签下左边加分组
        // 选择器，其余页签只留搜索框）。
        buildSearch1247(mem, entries, todos,
                entries.size() + openTodos);
        if ("all".equals(memTab)) {
            buildAll1247(mem, entries, todos);
        } else if ("people".equals(memTab)) {
            buildPeople1247(pv, mem);
        } else if ("todo".equals(memTab)) {
            buildTodos1247(todos, doneTodos);
        } else {
            buildLedger1247();
        }
    }

    // ---------- v1286: 我的喜好页签 ----------

    private static final class FavPoint1286 {
        String text;
        String meta;
        boolean stopped;
        String oldText;
    }

    /** 该大类下的学点：只从记忆本取（v1316 并成一
     * 份，自学点已并进记忆本，不再两边拼）。已停
     * 推的也列出来（标「已停推」，可恢复），只不
     * 计入「学到 N 条」。 */
    private java.util.List<FavPoint1286> favPointsFor1286(
            String domain, List<MemEntry> entries) {
        java.util.List<FavPoint1286> out =
                new java.util.ArrayList<>();
        for (MemEntry me : entries) {
            if (me == null || me.text == null) continue;
            // v1329: 风格结论不在学点列表里重复显示
            // （它在娱乐细项卡的风格区单独展示）。
            if (XinyuEnh.isStyleEntry(this, me.group,
                    me.text)) {
                continue;
            }
            if (!MemorySub.G_HABITS.equals(me.group)
                    && !MemorySub.G_PLACES.equals(me.group)
                    && !MemorySub.G_DAILY.equals(me.group)) {
                continue;
            }
            String dom = XinyuEnh.unifiedGroupOf(this,
                    me.group, me.text);
            if (!domain.equals(dom)) continue;
            FavPoint1286 p = new FavPoint1286();
            p.text = me.text;
            p.oldText = me.text;
            boolean tent = XinyuEnh.isTentative(this,
                    me.group, me.text);
            p.stopped = SelfSupplement.isStopped(this,
                    me.text);
            String state = p.stopped ? "已停推"
                    : (tent ? "暂定 · 待确认" : "已转正");
            String since = fmtSince1247(me.since);
            // v1361: 并过条目的来源行同时保留各来源与日期（来源里已带日期，不再补 since）。
            String merged = XinyuEnh.mergedSourceLine(
                    this, me.group, me.text);
            String mid = !merged.isEmpty() ? merged
                    : displaySrc1247(XinyuEnh.sourceOf(
                            this, me.group, me.text))
                    + (since == null || since.isEmpty()
                            ? "" : " · " + since);
            p.meta = "来源 " + mid + " · " + state;
            out.add(p);
        }
        // 同文只显示一条（归一化标题去重，记忆本
        // 里已合重，渲染层再兜一道）。
        java.util.LinkedHashSet<String> seen =
                new java.util.LinkedHashSet<>();
        java.util.List<FavPoint1286> deduped =
                new java.util.ArrayList<>();
        for (FavPoint1286 p : out) {
            if (p == null || p.text == null) continue;
            if (!seen.add(XinyuEnh.normTitle(p.text))) {
                continue;
            }
            deduped.add(p);
        }
        return deduped;
    }

    private void buildFav1286(JSONObject mem,
            List<MemEntry> entries) {
        // 标题卡。
        LinearLayout head = entryShell1247();
        TextView ht = new TextView(this);
        ht.setText("我的喜好 · 衣食住行娱乐");
        ht.setTextSize(16.5f);
        ht.setTextColor(INK);
        ht.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        head.addView(ht);
        TextView hh = new TextView(this);
        hh.setText("它从你的习惯里学到的喜好，心语推荐"
                + "就按这个来。点一类看细项。");
        hh.setTextSize(13f);
        hh.setTextColor(SUB);
        hh.setPadding(0, dp(5), 0, 0);
        head.addView(hh);
        box.addView(head);
        // 五大类按钮（带学到条数）。
        java.util.List<java.util.List<FavPoint1286>> all =
                new java.util.ArrayList<>();
        int[] counts = new int[MemorySub.TASTE_DOMAINS
                .length];
        for (int i = 0; i < MemorySub.TASTE_DOMAINS
                .length; i++) {
            java.util.List<FavPoint1286> pts =
                    favPointsFor1286(
                            MemorySub.TASTE_DOMAINS[i],
                            entries);
            all.add(pts);
            int n = 0;
            for (FavPoint1286 p : pts) {
                if (!p.stopped) n++;
            }
            counts[i] = n;
        }
        // 默认选中：学到最多的那类，同数按衣食住
        // 行娱乐顺序；已点过的记住选择。
        String sel = favDomain1286;
        if (sel == null || sel.isEmpty()) {
            int best = 0;
            for (int i = 1; i < counts.length; i++) {
                if (counts[i] > counts[best]) best = i;
            }
            sel = MemorySub.TASTE_DOMAINS[best];
        }
        final String selDomain = sel;
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(SEG_BG);
        sbg.setCornerRadius(dp(15));
        seg.setBackground(sbg);
        seg.setPadding(dp(5), dp(5), dp(5), dp(5));
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        slp.bottomMargin = dp(10);
        seg.setLayoutParams(slp);
        for (int i = 0; i < MemorySub.TASTE_DOMAINS
                .length; i++) {
            final String d = MemorySub.TASTE_DOMAINS[i];
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(2), dp(8), dp(2), dp(8));
            boolean isSel = d.equals(selDomain);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(isSel ? Color.WHITE
                    : Color.TRANSPARENT);
            bbg.setCornerRadius(dp(11));
            b.setBackground(bbg);
            TextView name = new TextView(this);
            name.setText(d);
            name.setTextSize(15);
            name.setGravity(Gravity.CENTER);
            name.setTextColor(isSel ? INK
                    : Color.rgb(82, 101, 122));
            if (isSel) {
                name.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
            }
            b.addView(name);
            TextView st = new TextView(this);
            st.setText(counts[i] > 0
                    ? "学到 " + counts[i] + " 条"
                    : "还没学到");
            st.setTextSize(11);
            st.setGravity(Gravity.CENTER);
            st.setTextColor(isSel ? TEAL_D : MUTED);
            b.addView(st);
            if (isSel) b.setElevation(dp(2));
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (i > 0) blp.leftMargin = dp(6);
            b.setLayoutParams(blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    favDomain1286 = d;
                    render();
                }
            });
            seg.addView(b);
        }
        box.addView(seg);
        // 选中大类的细项 + 学点。
        LinearLayout detail = entryShell1247();
        TextView dt = new TextView(this);
        dt.setText(selDomain + " · 六小项");
        dt.setTextSize(15);
        dt.setTextColor(INK);
        dt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        detail.addView(dt);
        String[] subs = MemorySub.subsOfTaste(this,
                selDomain);
        if (subs != null && subs.length > 0) {
            for (int i = 0; i < subs.length; i += 3) {
                LinearLayout row =
                        new LinearLayout(this);
                row.setOrientation(
                        LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(8), 0, 0);
                for (int j = i; j < i + 3
                        && j < subs.length; j++) {
                    TextView chip = new TextView(this);
                    chip.setText(subs[j]);
                    chip.setTextSize(13);
                    chip.setGravity(Gravity.CENTER);
                    chip.setTextColor(
                            Color.rgb(67, 87, 109));
                    chip.setPadding(dp(10), dp(7),
                            dp(10), dp(7));
                    GradientDrawable cbg =
                            new GradientDrawable();
                    cbg.setColor(Color.WHITE);
                    cbg.setCornerRadius(dp(999));
                    cbg.setStroke(1, HAIR);
                    chip.setBackground(cbg);
                    LinearLayout.LayoutParams clp =
                            new LinearLayout.LayoutParams(0,
                                    ViewGroup.LayoutParams
                                            .WRAP_CONTENT,
                                    1f);
                    if (j > i) clp.leftMargin = dp(6);
                    chip.setLayoutParams(clp);
                    row.addView(chip);
                }
                detail.addView(row);
            }
        }
        // v1329: 娱乐类多一个风格区（听歌风格/追剧
        // 风格），在 chips 下面、学点上面。
        if ("娱乐".equals(selDomain)) {
            buildStyleSection1329(detail);
        }
        int selIdx = 0;
        for (int i = 0; i < MemorySub.TASTE_DOMAINS
                .length; i++) {
            if (selDomain.equals(
                    MemorySub.TASTE_DOMAINS[i])) {
                selIdx = i;
                break;
            }
        }
        java.util.List<FavPoint1286> pts = all.get(selIdx);
        if (pts == null || pts.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没学到——等它从你的习惯"
                    + "里学出来，不猜、不编。");
            empty.setTextSize(13.5f);
            empty.setTextColor(SUB);
            empty.setPadding(0, dp(14), 0, dp(4));
            detail.addView(empty);
        } else {
            for (int i = 0; i < pts.size(); i++) {
                final FavPoint1286 p = pts.get(i);
                if (i > 0) {
                    View div = new View(this);
                    div.setBackgroundColor(HAIR);
                    LinearLayout.LayoutParams dlp =
                            new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT,
                                    1);
                    dlp.topMargin = dp(10);
                    dlp.bottomMargin = dp(10);
                    div.setLayoutParams(dlp);
                    detail.addView(div);
                }
                LinearLayout row =
                        new LinearLayout(this);
                row.setOrientation(
                        LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(2), 0, dp(2));
                LinearLayout col =
                        new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView t = new TextView(this);
                t.setText(p.text);
                t.setTextSize(14.5f);
                t.setTextColor(INK);
                t.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
                col.addView(t);
                TextView m = new TextView(this);
                m.setText(p.meta);
                m.setTextSize(12);
                m.setTextColor(SUB);
                m.setPadding(0, dp(3), 0, 0);
                col.addView(m);
                row.addView(col,
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT,
                                1f));
                TextView act = new TextView(this);
                act.setText(p.stopped ? "恢复推送"
                        : "停推这一条");
                act.setTextSize(12.5f);
                act.setTextColor(p.stopped ? TEAL_D
                        : ROSE);
                act.setPadding(dp(10), dp(7),
                        dp(10), dp(7));
                GradientDrawable abg =
                        new GradientDrawable();
                abg.setColor(Color.WHITE);
                abg.setCornerRadius(dp(999));
                abg.setStroke(1, HAIR);
                act.setBackground(abg);
                act.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1316: 并成一份后停推只记原文
                        // （自学点已并进记忆本，不再按
                        // 点 id 停推/恢复）。
                        if (p.oldText != null) {
                            SelfSupplement.toggleStopped(
                                    XinyuEnhActivity.this,
                                    p.oldText);
                        }
                        render();
                    }
                });
                row.addView(act);
                detail.addView(row);
            }
        }
        box.addView(detail);
        TextView foot = new TextView(this);
        foot.setText("开关与隐私规矩在「学习与隐私」页"
                + "——自我学习开关、七个来源、清除学"
                + "到的记忆点都在那边。");
        foot.setTextSize(12);
        foot.setTextColor(MUTED);
        foot.setPadding(dp(4), dp(12), dp(4), 0);
        box.addView(foot);
    }

    /** v1329: 娱乐细项卡里的风格区——听歌风格/追剧
     * 风格各一行：结论（占比、依据、来源）或还在
     * 学（差多少样本），能删能停推。删＝条目下架
     * ＋不再按它推（恢复推送可重新归纳）；改风格
     * 先删、再等它重新归纳（手动改目标风格这版
     * 没做）。 */
    private void buildStyleSection1329(
            LinearLayout detail) {
        View div = new View(this);
        div.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams dlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1);
        dlp.topMargin = dp(12);
        dlp.bottomMargin = dp(4);
        div.setLayoutParams(dlp);
        detail.addView(div);
        TextView cap = new TextView(this);
        cap.setText("风格归纳");
        cap.setTextSize(13.5f);
        cap.setTextColor(INK);
        cap.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        cap.setPadding(0, dp(6), 0, 0);
        detail.addView(cap);
        String[] kinds = {StyleReco.KIND_SONG,
                StyleReco.KIND_DRAMA};
        String[] titles = {"听歌风格", "追剧风格"};
        for (int k = 0; k < kinds.length; k++) {
            final String kind = kinds[k];
            StyleReco.Induct in = StyleReco.induct(this,
                    kind);
            String[] stored = StyleReco
                    .storedConclusion(this, kind);
            final String style = (in != null
                    && in.concluded) ? in.topStyle
                    : (stored == null ? "" : stored[0]);
            final boolean stopped = style != null
                    && !style.isEmpty()
                    && StyleReco.isStyleStopped(this,
                            style);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(2));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(this);
            t.setText(titles[k]);
            t.setTextSize(14.5f);
            t.setTextColor(INK);
            t.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            col.addView(t);
            TextView s = new TextView(this);
            String verb = StyleReco.KIND_DRAMA
                    .equals(kind) ? "爱看" : "爱听";
            if (style == null || style.isEmpty()) {
                s.setText("还在学："
                        + (in == null ? ""
                                : in.learningWhy));
            } else if (stopped) {
                s.setText(verb + style + " · 已停推");
            } else {
                int share = (in != null && in.concluded)
                        ? in.topShare : 0;
                if (share <= 0 && stored != null) {
                    try {
                        share = Integer.parseInt(
                                stored[1]);
                    } catch (Throwable ignored) {
                    }
                }
                String basis = (in != null
                        && in.concluded) ? in.basis
                        : (stored == null ? ""
                                : stored[2]);
                s.setText(verb + style + " · 占 "
                        + share + "%"
                        + (basis.isEmpty() ? ""
                                : " · " + basis));
            }
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            s.setPadding(0, dp(3), 0, 0);
            col.addView(s);
            if (in != null && in.breakdown != null
                    && in.breakdown.size() > 1
                    && !stopped) {
                TextView rest = new TextView(this);
                StringBuilder rb = new StringBuilder(
                        "其余：");
                for (int i = 1; i < in.breakdown.size();
                        i++) {
                    if (i > 1) rb.append(" · ");
                    rb.append(in.breakdown.get(i));
                }
                rest.setText(rb.toString());
                rest.setTextSize(12);
                rest.setTextColor(MUTED);
                rest.setPadding(0, dp(2), 0, 0);
                col.addView(rest);
            }
            TextView src = new TextView(this);
            src.setText(StyleReco.KIND_DRAMA.equals(kind)
                    ? "来源：记忆本（常看习惯）"
                            + " · 权重 收藏×3／最近30天×2"
                    : "来源：播放记录＋记忆本（常听习惯）"
                            + " · 权重 收藏×3／最近30天×2");
            src.setTextSize(12);
            src.setTextColor(MUTED);
            src.setPadding(0, dp(2), 0, 0);
            col.addView(src);
            row.addView(col,
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            if (style != null && !style.isEmpty()) {
                TextView del = new TextView(this);
                del.setText("删");
                del.setTextSize(12.5f);
                del.setTextColor(ROSE);
                del.setPadding(dp(10), dp(7),
                        dp(10), dp(7));
                GradientDrawable dbg =
                        new GradientDrawable();
                dbg.setColor(Color.WHITE);
                dbg.setCornerRadius(dp(999));
                dbg.setStroke(1, HAIR);
                del.setBackground(dbg);
                del.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        StyleReco.deleteStyleConclusion(
                                XinyuEnhActivity.this,
                                kind, style);
                        render();
                    }
                });
                row.addView(del);
                TextView stop = new TextView(this);
                stop.setText(stopped ? "恢复推送"
                        : "停推这一条");
                stop.setTextSize(12.5f);
                stop.setTextColor(stopped ? TEAL_D
                        : ROSE);
                stop.setPadding(dp(10), dp(7),
                        dp(10), dp(7));
                GradientDrawable sbg =
                        new GradientDrawable();
                sbg.setColor(Color.WHITE);
                sbg.setCornerRadius(dp(999));
                sbg.setStroke(1, HAIR);
                stop.setBackground(sbg);
                stop.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        StyleReco.setStyleStopped(
                                XinyuEnhActivity.this,
                                style, !stopped);
                        render();
                    }
                });
                LinearLayout.LayoutParams slp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                slp.leftMargin = dp(6);
                stop.setLayoutParams(slp);
                row.addView(stop);
            }
            detail.addView(row);
        }
        TextView note = new TextView(this);
        note.setText("删了不再按它推；改风格先删、再等"
                + "它重新归纳。");
        note.setTextSize(12);
        note.setTextColor(MUTED);
        note.setPadding(0, dp(6), 0, 0);
        detail.addView(note);
    }

    // ---------- v1286: 学习与隐私页 ----------

    /** 四个系统功能来源的真实状态（不是首次打开
     * 的同意标记——那只是记录，读不读由系统权
     * 限定）：通知看通知读取是否开着，位置看定
     * 位权限，应用使用统计看使用情况访问，媒体
     * 会话没有系统开关、随音乐卡读取。 */
    private boolean srcState1286(String which) {
        try {
            if ("notif".equals(which)) {
                String en = android.provider.Settings
                        .Secure.getString(
                                getContentResolver(),
                                "enabled_notification_listeners");
                return en != null && en.contains(
                        "com.chenan.flymebobo");
            }
            if ("location".equals(which)) {
                return checkSelfPermission(
                        android.Manifest.permission
                                .ACCESS_FINE_LOCATION)
                        == android.content.pm.PackageManager
                                .PERMISSION_GRANTED;
            }
            if ("usage".equals(which)) {
                android.app.AppOpsManager ops =
                        (android.app.AppOpsManager)
                                getSystemService(
                                        android.content.Context
                                                .APP_OPS_SERVICE);
                if (ops == null) return false;
                return ops.checkOpNoThrow(
                        android.app.AppOpsManager
                                .OPSTR_GET_USAGE_STATS,
                        android.os.Process.myUid(),
                        getPackageName())
                        == android.app.AppOpsManager
                                .MODE_ALLOWED;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void tagRow1286(LinearLayout parent,
            String title, String sub, String tag) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            s.setPadding(0, dp(3), 0, 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tagView = new TextView(this);
        tagView.setText(tag);
        tagView.setTextSize(12);
        tagView.setTextColor(SUB);
        tagView.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(Color.rgb(241, 244, 246));
        tbg.setCornerRadius(dp(999));
        tagView.setBackground(tbg);
        row.addView(tagView);
        parent.addView(row);
    }

    private void srcStatusRow1286(LinearLayout parent,
            String title, String sub, final String which) {
        final boolean on;
        final String tag;
        final boolean tappable;
        if ("media".equals(which)) {
            on = true;
            tag = "随音乐卡";
            tappable = false;
        } else {
            on = srcState1286(which);
            tag = on ? "已开" : "未开";
            tappable = true;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            s.setPadding(0, dp(3), 0, 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tagView = new TextView(this);
        tagView.setText(tag);
        tagView.setTextSize(12);
        tagView.setTextColor(on ? TEAL_D : TAG_AMBER);
        tagView.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(on ? Color.rgb(232, 245, 242)
                : Color.rgb(253, 243, 231));
        tbg.setCornerRadius(dp(999));
        tagView.setBackground(tbg);
        row.addView(tagView);
        if (tappable) {
            row.setOnClickListener(
                    new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        android.content.Intent it = null;
                        if ("notif".equals(which)) {
                            it = new android.content.Intent(
                                    android.provider.Settings
                                            .ACTION_NOTIFICATION_LISTENER_SETTINGS);
                        } else if ("usage".equals(which)) {
                            it = new android.content.Intent(
                                    android.provider.Settings
                                            .ACTION_USAGE_ACCESS_SETTINGS);
                        } else if ("location".equals(which)) {
                            it = new android.content.Intent(
                                    android.provider.Settings
                                            .ACTION_APPLICATION_DETAILS_SETTINGS);
                            it.setData(android.net.Uri.parse(
                                    "package:"
                                            + getPackageName()));
                        }
                        if (it != null) startActivity(it);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
        parent.addView(row);
    }

    private void buildLearn1286() {
        // v1288: 顶栏已撤，本页只从「我的 › 数据·
        // 安全·关于 › 安全 › 学习与隐私」进来。
        header("学习与隐私", null);
        // 它怎么学。
        LinearLayout how = card();
        TextView howT = new TextView(this);
        howT.setText("它怎么学");
        howT.setTextSize(15);
        howT.setTextColor(INK);
        howT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        how.addView(howT);
        switchRow(how, "自我学习",
                "自己发现缺口，归不进的进其他",
                SelfSupplement.isOn(this), new Runnable() {
                    @Override
                    public void run() {
                        SelfSupplement.setOn(
                                XinyuEnhActivity.this,
                                !SelfSupplement.isOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        tagRow1286(how, "首次打开一次申请权限",
                "五项一次弹完，包括 root，只弹一次",
                "只弹一次");
        // v1287: card() 建卡时已 box.addView(c)，这里
        // 再加一次会闪退（已有父级）。
        // 记忆来源。
        LinearLayout src = card();
        TextView srcT = new TextView(this);
        srcT.setText("记忆来源");
        srcT.setTextSize(15);
        srcT.setTextColor(INK);
        srcT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        src.addView(srcT);
        TextView srcS = new TextView(this);
        srcS.setText("每一路都是你看得见的开关；不用无障碍");
        srcS.setTextSize(12.5f);
        srcS.setTextColor(SUB);
        srcS.setPadding(0, dp(3), 0, dp(6));
        src.addView(srcS);
        srcStatusRow1286(src, "通知",
                null, "notif");
        srcStatusRow1286(src, "媒体会话",
                null, "media");
        srcStatusRow1286(src, "位置",
                "常去哪，只记地名", "location");
        srcStatusRow1286(src, "应用使用统计",
                null, "usage");
        switchRow(src, "输入法",
                "常搜常打的词，不记原始按键",
                RootLearn.isRootLearnOn(this),
                new Runnable() {
                    @Override
                    public void run() {
                        RootLearn.setRootLearn(
                                XinyuEnhActivity.this,
                                !RootLearn.isRootLearnOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        switchRow(src, "浏览器历史",
                null,
                RootLearn.isRootLearnOn(this),
                new Runnable() {
                    @Override
                    public void run() {
                        RootLearn.setRootLearn(
                                XinyuEnhActivity.this,
                                !RootLearn.isRootLearnOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        switchRow(src, "各 App 数据库（root 读）",
                "直接读，不用无障碍",
                RootLearn.isRootLearnOn(this),
                new Runnable() {
                    @Override
                    public void run() {
                        RootLearn.setRootLearn(
                                XinyuEnhActivity.this,
                                !RootLearn.isRootLearnOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        TextView rootNote = new TextView(this);
        rootNote.setText("输入法、浏览器历史、各 App 数据库"
                + "三路共用 root 读取，关一路等于三路都关。");
        rootNote.setTextSize(12);
        rootNote.setTextColor(MUTED);
        rootNote.setPadding(0, dp(8), 0, 0);
        src.addView(rootNote);
        // v1287: 同上，card() 已加过，勿重复加。
        // 隐私规矩。
        LinearLayout priv = card();
        TextView privT = new TextView(this);
        privT.setText("隐私规矩");
        privT.setTextSize(15);
        privT.setTextColor(INK);
        privT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        priv.addView(privT);
        tagRow1286(priv, "私聊、密码不记",
                "身高体重这类可以记", "已定");
        tagRow1286(priv, "本地加密储存",
                "只存本机，只用于完善服务", "已定");
        LinearLayout clearRow = new LinearLayout(this);
        clearRow.setOrientation(LinearLayout.HORIZONTAL);
        clearRow.setGravity(Gravity.CENTER_VERTICAL);
        clearRow.setPadding(0, dp(8), 0, dp(8));
        LinearLayout clearCol = new LinearLayout(this);
        clearCol.setOrientation(LinearLayout.VERTICAL);
        TextView clearT = new TextView(this);
        clearT.setText("学到的记忆点");
        clearT.setTextSize(15);
        clearT.setTextColor(INK);
        clearT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        clearCol.addView(clearT);
        TextView clearS = new TextView(this);
        clearS.setText("每条写明学自哪里，可停推");
        clearS.setTextSize(12.5f);
        clearS.setTextColor(SUB);
        clearS.setPadding(0, dp(3), 0, 0);
        clearCol.addView(clearS);
        clearRow.addView(clearCol,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView clearBtn = new TextView(this);
        clearBtn.setText("清除");
        clearBtn.setTextSize(13);
        clearBtn.setTextColor(ROSE);
        clearBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(Color.WHITE);
        cbg.setCornerRadius(dp(999));
        cbg.setStroke(1, HAIR);
        clearBtn.setBackground(cbg);
        clearBtn.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(
                        XinyuEnhActivity.this)
                        .setTitle("清除学到的记忆点")
                        .setMessage("只清除自我学习攒下"
                                + "的记忆点，记忆本老条目"
                                + "和自补小类登记不受影响。"
                                + "确定清除吗？")
                        .setPositiveButton("清除",
                                new DialogInterface
                                        .OnClickListener() {
                            @Override
                            public void onClick(
                                    DialogInterface d,
                                    int which) {
                                SelfSupplement.clearAll(
                                        XinyuEnhActivity
                                                .this);
                                Toast.makeText(
                                        XinyuEnhActivity
                                                .this,
                                        "已清除学到的记忆点",
                                        Toast.LENGTH_SHORT)
                                        .show();
                                render();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
        clearRow.addView(clearBtn);
        priv.addView(clearRow);
        // v1287: 同上，card() 已加过，勿重复加。
    }

    // ---------- v1292: 自动检测应用数据库页 ----------
    // 入口在「我的 › 数据·安全·关于 › 安全」，与
    // 学习与隐私并列（wei 2026-12-17 07:47 定；
    // 预览样机写的「管家 › 学习与隐私」已作废）。
    // 内容一字按预览来：四步流程、学什么、七条
    // 红线、每 App 开关、检测频率、新发现、诊断。
    // 两个选项 wei 08:31 定「就按推荐的做」：新
    // 应用默认开（面板提一句 v1294 已摘）；每天一次、
    // 只扫变过的库——2026-12-19 02:52 他改口：每天那轮
    // 不要了，全走打开时探（v1324）。

    private void buildAppDb1292() {
        header("自动检测应用数据库", null);
        // 状态。
        LinearLayout st = card();
        TextView stT = new TextView(this);
        stT.setText("状态");
        stT.setTextSize(15);
        stT.setTextColor(INK);
        stT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        st.addView(stT);
        switchRow(st, "自动检测",
                "打开 App 时顺便探深链，同一个开关管",
                RootAppDb.isOn(this), new Runnable() {
                    @Override
                    public void run() {
                        RootAppDb.setOn(
                                XinyuEnhActivity.this,
                                !RootAppDb.isOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        tagRow1286(st, "root 读取",
                "没同意过 root 读取就不扫",
                RootLearn.isRootLearnOn(this)
                        ? "已授权" : "未授权");
        org.json.JSONObject sum =
                RootAppDb.lastScan(this);
        String lastText = "还没探过，点下面的立即检测";
        if (sum != null) {
            long ts = sum.optLong("ts", 0);
            String when = ts > 0
                    ? new java.text.SimpleDateFormat(
                            "MM-dd HH:mm",
                            java.util.Locale.US).format(
                                    new java.util.Date(ts))
                    : "";
            lastText = when + " · 探了 "
                    + sum.optInt("apps", 0) + " 个应用，认出 "
                    + sum.optInt("learned", 0) + " 条习惯，"
                    + "深链测通 " + sum.optInt("links", 0)
                    + " 个";
        }
        tagRow1286(st, "上次检测", lastText, "打开时探");
        // 立即检测。
        LinearLayout goRow = new LinearLayout(this);
        goRow.setOrientation(LinearLayout.HORIZONTAL);
        goRow.setGravity(Gravity.CENTER_VERTICAL);
        goRow.setPadding(0, dp(8), 0, dp(8));
        LinearLayout goCol = new LinearLayout(this);
        goCol.setOrientation(LinearLayout.VERTICAL);
        TextView goT = new TextView(this);
        goT.setText("立即检测");
        goT.setTextSize(15);
        goT.setTextColor(INK);
        goT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        goCol.addView(goT);
        goRow.addView(goCol,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView goBtn = new TextView(this);
        goBtn.setText("检测");
        goBtn.setTextSize(13);
        goBtn.setTextColor(TEAL_D);
        goBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable gbg = new GradientDrawable();
        gbg.setColor(Color.WHITE);
        gbg.setCornerRadius(dp(999));
        gbg.setStroke(1, HAIR);
        goBtn.setBackground(gbg);
        goBtn.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(XinyuEnhActivity.this,
                        "正在检测，扫完告诉你",
                        Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        RootAppDb.scanRound(
                                getApplicationContext(),
                                true);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(
                                        XinyuEnhActivity.this,
                                        "检测完了",
                                        Toast.LENGTH_SHORT)
                                        .show();
                                render();
                            }
                        });
                    }
                }).start();
            }
        });
        goRow.addView(goBtn);
        st.addView(goRow);
        // v1324: 数据条（预览改后三格原样：打开即探/
        // 不占 15 个名额、全量/scheme+host+path、
        // 每版本一次/升级才重探）。
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stripLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        stripLp.topMargin = dp(14);
        strip.setLayoutParams(stripLp);
        box.addView(strip);
        String[][] stats1324 = {
                {"打开即探", "不占 15 个名额"},
                {"全量", "scheme+host+path"},
                {"每版本一次", "升级才重探"}
        };
        for (int si = 0; si < stats1324.length; si++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setColor(Color.WHITE);
            cbg.setCornerRadius(dp(12));
            cbg.setStroke(1, HAIR);
            cell.setBackground(cbg);
            cell.setPadding(dp(8), dp(10), dp(8), dp(10));
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (si > 0) clp.leftMargin = dp(8);
            cell.setLayoutParams(clp);
            TextView num = new TextView(this);
            num.setText(stats1324[si][0]);
            num.setTextSize(15);
            num.setTextColor(INK);
            num.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            num.setGravity(Gravity.CENTER);
            cell.addView(num);
            TextView lab = new TextView(this);
            lab.setText(stats1324[si][1]);
            lab.setTextSize(12);
            lab.setTextColor(MUTED);
            lab.setGravity(Gravity.CENTER);
            lab.setPadding(0, dp(3), 0, 0);
            cell.addView(lab);
            strip.addView(cell);
        }
        // v1324: 搜索深链（预览改后原样：打开时探到 ·
        // 已存模板；行按最近探的时间排；京东按实际测到
        // 的状态显示，不编示例 URI；每天那轮的脚注已撤，
        // 见交付说明）。
        LinearLayout dl = card();
        LinearLayout dlHead = new LinearLayout(this);
        dlHead.setOrientation(LinearLayout.HORIZONTAL);
        dlHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView dlT = new TextView(this);
        dlT.setText("搜索深链");
        dlT.setTextSize(15);
        dlT.setTextColor(INK);
        dlT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        dlHead.addView(dlT,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView dlS = new TextView(this);
        dlS.setText("打开时探到 · 已存模板");
        dlS.setTextSize(12.5f);
        dlS.setTextColor(SUB);
        dlHead.addView(dlS);
        dl.addView(dlHead);
        buildDeepLinkRows1324(dl);
        // v1326: 优先顺序行（预览原样：手动教的 ＞
        // 探测到的 ＞ 内置表）。
        LinearLayout prio = card();
        prio.setGravity(Gravity.CENTER);
        android.text.SpannableStringBuilder prioSb =
                new android.text.SpannableStringBuilder();
        prioSb.append("优先顺序：");
        int ps = prioSb.length();
        prioSb.append("手动教的");
        prioSb.setSpan(new android.text.style.StyleSpan(
                Typeface.BOLD), ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        prioSb.setSpan(new android.text.style
                .ForegroundColorSpan(VIOLET1326),
                ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        prioSb.append(" ＞ ");
        ps = prioSb.length();
        prioSb.append("探测到的");
        prioSb.setSpan(new android.text.style.StyleSpan(
                Typeface.BOLD), ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        prioSb.setSpan(new android.text.style
                .ForegroundColorSpan(TEAL_D),
                ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        prioSb.append(" ＞ ");
        ps = prioSb.length();
        prioSb.append("内置表");
        prioSb.setSpan(new android.text.style.StyleSpan(
                Typeface.BOLD), ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        prioSb.setSpan(new android.text.style
                .ForegroundColorSpan(GHOST1326),
                ps, prioSb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView prioT = new TextView(this);
        prioT.setText(prioSb);
        prioT.setTextSize(12.5f);
        prioT.setTextColor(MUTED);
        prioT.setGravity(Gravity.CENTER);
        prio.addView(prioT);
        // 它怎么工作（预览四步原样）。
        LinearLayout how = card();
        TextView howT = new TextView(this);
        howT.setText("它怎么工作");
        howT.setTextSize(15);
        howT.setTextColor(INK);
        howT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        how.addView(howT);
        tagRow1286(how, "枚举你装的应用（系统应用不扫，"
                        + "输入法照样扫）",
                null,
                "第 1 步");
        tagRow1286(how, "看表结构认类型",
                null,
                "第 2 步");
        tagRow1286(how, "只抽习惯字段",
                null,
                "第 3 步");
        tagRow1286(how, "归进我的喜好，标清来源",
                null,
                "第 4 步");
        // 学什么。
        LinearLayout what = card();
        TextView whatT = new TextView(this);
        whatT.setText("学什么");
        whatT.setTextSize(15);
        whatT.setTextColor(INK);
        whatT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        what.addView(whatT);
        tagRow1286(what, "菜名、店名、点单时间",
                "美团订单库", "食");
        tagRow1286(what, "商品名、复购周期",
                "淘宝、京东订单库", "衣 · 住");
        tagRow1286(what, "常听的歌和歌手",
                "音乐应用播放历史", "娱乐");
        tagRow1286(what, "常搜什么",
                "浏览器浏览与搜索记录", "行 · 娱乐");
        tagRow1286(what, "常去地点",
                "高德地图，到店提醒用", "行");
        // 红线（预览七条，一字不改）。
        LinearLayout red = card();
        TextView redT = new TextView(this);
        redT.setText("红线先说清");
        redT.setTextSize(15);
        redT.setTextColor(INK);
        redT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        red.addView(redT);
        String[] reds = {
                "✕ 私聊不读——微信、QQ 跳过，聊天内容永远不读",
                "✕ 密码、验证码、支付凭证不记——认出来也丢掉",
                "✓ 只读不改——原来的库一字节不动",
                "✓ 本地加密存——学到的数据只存本机，绝不外送",
                "✓ 每个应用能单独关——关了就不再学它",
                "✕ 支付类整项跳过——支付宝不碰，记账走账本",
                "✕ 深链只试安全入口——只试搜索和打开，"
                        + "不试下单/支付链接"
        };
        for (String r : reds) {
            TextView tv = new TextView(this);
            tv.setText(r);
            tv.setTextSize(13);
            tv.setTextColor(INK);
            tv.setLineSpacing(0, 1.5f);
            tv.setPadding(0, dp(5), 0, dp(5));
            red.addView(tv);
        }
        // 每 App 开关。
        LinearLayout apps = card();
        TextView appsT = new TextView(this);
        appsT.setText("每个应用");
        appsT.setTextSize(15);
        appsT.setTextColor(INK);
        appsT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        apps.addView(appsT);
        TextView appsS = new TextView(this);
        appsS.setText("新装的应用打开时自动认出，默认开");
        appsS.setTextSize(12.5f);
        appsS.setTextColor(SUB);
        appsS.setPadding(0, dp(3), 0, dp(6));
        apps.addView(appsS);
        org.json.JSONArray list =
                RootAppDb.lastAppList(this);
        if (list.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("还没扫过，点上面的立即检测，"
                    + "扫完这里列出每个应用");
            empty.setTextSize(13);
            empty.setTextColor(MUTED);
            empty.setPadding(0, dp(6), 0, dp(6));
            apps.addView(empty);
        }
        for (int i = 0; i < list.length(); i++) {
            org.json.JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            final String pkg = o.optString("pkg", "");
            String label = o.optString("label", pkg);
            String kind = o.optString("kind", "");
            String link = o.optString("link", "");
            int fed = o.optInt("fed", 0);
            // v1295：跳过的系统应用整行不显示。
            if (o.optBoolean("sys", false)) {
                continue;
            }
            String sub = appDbKindText(kind) + " · 深链"
                    + link + (fed > 0
                            ? " · 学到了 " + fed + " 条"
                            : "");
            final boolean on = o.optBoolean("enabled",
                    true);
            switchRow(apps, label, sub, on,
                    new Runnable() {
                @Override
                public void run() {
                    RootAppDb.setAppEnabled(
                            XinyuEnhActivity.this, pkg,
                            !RootAppDb.isAppEnabled(
                                    XinyuEnhActivity.this,
                                    pkg));
                    render();
                }
            });
        }
        tagRow1286(apps, "微信", "私聊不读，库已加密，整项跳过",
                "已跳过");
        tagRow1286(apps, "支付宝", null,
                "已跳过");
        // 新发现。
        LinearLayout fresh = card();
        TextView freshT = new TextView(this);
        freshT.setText("新发现");
        freshT.setTextSize(15);
        freshT.setTextColor(INK);
        freshT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        fresh.addView(freshT);
        org.json.JSONArray news =
                RootAppDb.newAppsToday(this);
        for (int i = 0; i < news.length(); i++) {
            org.json.JSONObject o = news.optJSONObject(i);
            if (o == null) continue;
            tagRow1286(fresh, o.optString("label", ""),
                    "今天新装，已默认开启学习", "新");
        }
        // 诊断。
        LinearLayout diag = card();
        TextView diagT = new TextView(this);
        diagT.setText("诊断");
        diagT.setTextSize(15);
        diagT.setTextColor(INK);
        diagT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        diag.addView(diagT);
        if (sum != null) {
            tagRow1286(diag, "跳过的加密库",
                    null,
                    String.valueOf(sum.optInt("skipEnc", 0)));
            tagRow1286(diag, "认不出的表",
                    null,
                    String.valueOf(
                            sum.optInt("skipUnknown", 0)));
            tagRow1286(diag, "聊天/密码/支付表",
                    null,
                    String.valueOf(
                            sum.optInt("skipExcluded", 0)));
        }
    }

    // ---------- v1324: 搜索深链区 ----------

    private void buildDeepLinkRows1324(LinearLayout parent) {
        // 行：probe 记录＋已存模板合并（模板在、记录不在
        // 的是记忆本真链接学来的或旧版留下的，照样显示，
        // detail 只写「已测通」）。最近探的在前。
        java.util.Map<String, org.json.JSONObject> map =
                new java.util.HashMap<>();
        org.json.JSONArray recs =
                RootAppDb.probeRecords(this);
        for (int i = 0; i < recs.length(); i++) {
            org.json.JSONObject o = recs.optJSONObject(i);
            if (o == null) continue;
            String pkg = o.optString("pkg", "");
            if (!pkg.isEmpty()) map.put(pkg, o);
        }
        org.json.JSONArray pkgs =
                RootAppDb.deepLinkPkgs(this);
        for (int i = 0; i < pkgs.length(); i++) {
            String pkg = pkgs.optString(i, "");
            if (pkg.isEmpty()) continue;
            org.json.JSONObject e =
                    RootAppDb.deepLinkEntry(this, pkg);
            if (e == null) continue;
            // v1326: 模板在，行就是已测通——模板是
            // 准绳。探测记录若还写着未测通（手动教的
            // / 真实链接学的都不动探测记录），以模板
            // 为准改成 ok，from/scheme/host/path 也以
            // 模板为准；删掉模板就回到原探测状态。
            org.json.JSONObject have = map.get(pkg);
            if (have != null) {
                try {
                    have.put("link", "ok");
                    // 模板的 from/scheme/host/path 为准，
                    // 空的才留探测记录原来的值。
                    String f = e.optString("from", "");
                    if (!f.isEmpty()) have.put("from", f);
                    String sc = e.optString("scheme", "");
                    if (!sc.isEmpty()) {
                        have.put("scheme", sc);
                    }
                    String ho = e.optString("host", "");
                    if (!ho.isEmpty()) have.put("host", ho);
                    String pa = e.optString("path", "");
                    if (!pa.isEmpty()) have.put("path", pa);
                } catch (Throwable ignored) {
                }
                continue;
            }
            try {
                org.json.JSONObject o =
                        new org.json.JSONObject(
                                e.toString());
                o.put("pkg", pkg);
                o.put("link", "ok");
                map.put(pkg, o);
            } catch (Throwable ignored) {
            }
        }
        java.util.List<org.json.JSONObject> list =
                new java.util.ArrayList<>(map.values());
        java.util.Collections.sort(list,
                new java.util.Comparator<
                        org.json.JSONObject>() {
                    @Override
                    public int compare(
                            org.json.JSONObject a,
                            org.json.JSONObject b) {
                        long ta = a.optLong("ts", 0);
                        long tb = b.optLong("ts", 0);
                        return ta < tb ? 1
                                : (ta > tb ? -1 : 0);
                    }
                });
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没探过，打开 App 时顺手探");
            empty.setTextSize(13);
            empty.setTextColor(MUTED);
            empty.setPadding(0, dp(6), 0, dp(6));
            parent.addView(empty);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            org.json.JSONObject o = list.get(i);
            String pkg = o.optString("pkg", "");
            String label = RootAppDb.labelFor(this, pkg);
            if (label == null || label.isEmpty()) {
                label = pkg;
            }
            String link = o.optString("link", "");
            boolean ok = "ok".equals(link);
            String scheme = o.optString("scheme", "");
            String host = o.optString("host", "");
            String path = o.optString("path", "");
            String from = o.optString("from", "");
            String uriTpl = "";
            if (ok) {
                org.json.JSONObject e =
                        RootAppDb.deepLinkEntry(this, pkg);
                if (e != null) {
                    uriTpl = e.optString("uri", "");
                    if (host.isEmpty()) {
                        host = e.optString("host", "");
                    }
                    if (path.isEmpty()) {
                        path = e.optString("path", "");
                    }
                    if (from.isEmpty()) {
                        from = e.optString("from", "");
                    }
                }
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));
            TextView av = new TextView(this);
            av.setText(label.substring(0, 1));
            av.setTextSize(16);
            av.setTextColor(Color.WHITE);
            av.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            av.setGravity(Gravity.CENTER);
            GradientDrawable abg = new GradientDrawable();
            abg.setShape(GradientDrawable.OVAL);
            abg.setColor(dlAvatarColor1324(label, pkg));
            av.setBackground(abg);
            LinearLayout.LayoutParams alp =
                    new LinearLayout.LayoutParams(
                            dp(40), dp(40));
            row.addView(av, alp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams colp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            colp.leftMargin = dp(10);
            row.addView(col, colp);
            LinearLayout nameRow = new LinearLayout(this);
            nameRow.setOrientation(LinearLayout.HORIZONTAL);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            name.setText(label);
            name.setTextSize(15);
            name.setTextColor(INK);
            name.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            nameRow.addView(name);
            TextView pill = dlPill1324(ok, from);
            LinearLayout.LayoutParams plp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(6);
            nameRow.addView(pill, plp);
            col.addView(nameRow);
            TextView detail = new TextView(this);
            detail.setText(dlDetail1324(link, from, scheme,
                    host, path));
            detail.setTextSize(12.5f);
            detail.setTextColor(SUB);
            detail.setPadding(0, dp(3), 0, 0);
            col.addView(detail);
            if (ok && uriTpl != null && !uriTpl.isEmpty()) {
                TextView uri = dlUriView1324(uriTpl, host,
                        from);
                LinearLayout.LayoutParams ulp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                ulp.topMargin = dp(6);
                col.addView(uri, ulp);
            }
            // v1326: 未测通的行上「手动教一个」；手动
            // 教完的行上「改」「删」。
            final String fPkg = pkg;
            final String fLabel = label;
            final String fFrom = from;
            if (!ok) {
                LinearLayout acts = new LinearLayout(this);
                acts.setOrientation(
                        LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams actLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                actLp.topMargin = dp(9);
                acts.setLayoutParams(actLp);
                TextView teach = dlTeachBtn1326("手动教一个",
                        VIOLET_SOFT1326, VIOLET1326);
                teach.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlTeachPkg1326 = fPkg;
                        dlTeachScheme1326 = "";
                        dlTeachHost1326 = "";
                        dlTeachPath1326 = "";
                        render();
                    }
                });
                acts.addView(teach);
                col.addView(acts);
            } else if ("manual".equals(fFrom)) {
                LinearLayout acts = new LinearLayout(this);
                acts.setOrientation(
                        LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams actLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                actLp.topMargin = dp(9);
                acts.setLayoutParams(actLp);
                TextView edit = dlTeachBtn1326("改",
                        GHOST_BG1326, GHOST1326);
                edit.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        org.json.JSONObject e =
                                RootAppDb.deepLinkEntry(
                                        XinyuEnhActivity.this,
                                        fPkg);
                        dlTeachPkg1326 = fPkg;
                        dlTeachScheme1326 = e == null ? ""
                                : e.optString("scheme", "");
                        dlTeachHost1326 = e == null ? ""
                                : e.optString("host", "");
                        dlTeachPath1326 = e == null ? ""
                                : e.optString("path", "");
                        render();
                    }
                });
                acts.addView(edit);
                TextView del = dlTeachBtn1326("删",
                        RED_SOFT1326, RED1326);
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
                        RootAppDb.deleteDeepLink(
                                XinyuEnhActivity.this, fPkg);
                        if (fPkg.equals(dlTeachPkg1326)) {
                            dlTeachPkg1326 = null;
                        }
                        Toast.makeText(XinyuEnhActivity.this,
                                "已删掉，回到未测通",
                                Toast.LENGTH_SHORT).show();
                        render();
                    }
                });
                acts.addView(del);
                col.addView(acts);
            }
            // v1326: 这行正展开的教表单（草稿存在字段
            // 里，render 重建也不丢）。
            if (fPkg.equals(dlTeachPkg1326)) {
                dlTeachForm1326(col, fPkg, fLabel);
            }
            parent.addView(row);
        }
    }

    /** v1324: 深链行 detail（预览文案原样：Manifest 那档
     * 写清 scheme+host+path，值加粗；真链接学的只写
     * 「已测通」；声明了但打不开写「声明了但真打不开，
     * 不硬编」；没声明写「Manifest 里没声明深链」）。 */
    private CharSequence dlDetail1324(String link,
            String from, String scheme, String host,
            String path) {
        if ("ok".equals(link) && "manifest".equals(from)) {
            android.text.SpannableStringBuilder sb =
                    new android.text.SpannableStringBuilder();
            sb.append("打开时探到 · Manifest 声明：scheme ");
            appendDlBold1324(sb,
                    scheme == null ? "" : scheme);
            if (host != null && !host.isEmpty()) {
                sb.append(" + host ");
                appendDlBold1324(sb, host);
            }
            if (path != null && !path.isEmpty()) {
                sb.append(" + path ");
                appendDlBold1324(sb, path);
            }
            return sb;
        }
        // v1326: 手动教的行只写这一句。
        if ("ok".equals(link) && "manual".equals(from)) {
            return "你手动教的，记下来一直用";
        }
        if ("ok".equals(link)) return "已测通";
        if ("fail".equals(link)) {
            return "声明了但真打不开，不硬编";
        }
        return "Manifest 里没声明深链";
    }

    private void appendDlBold1324(
            android.text.SpannableStringBuilder sb,
            String v) {
        int s = sb.length();
        sb.append(v);
        sb.setSpan(new android.text.style.StyleSpan(
                Typeface.BOLD), s, sb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** v1324: 深链行状态 pill（预览配色：测通青绿底＋
     * 青绿字，未测通灰底＋灰字）。v1326：三种来源三
     * 种颜色——Manifest 青绿、真实链接学的蓝、手动
     * 教的紫（预览原样）。 */
    private TextView dlPill1324(boolean ok, String from) {
        TextView pill = new TextView(this);
        int fg;
        int bgc;
        String text;
        if (!ok) {
            text = "未测通";
            fg = GREY_TXT1326;
            bgc = GREY_PILL1326;
        } else if ("manual".equals(from)) {
            text = "已测通 · 手动教的";
            fg = VIOLET1326;
            bgc = VIOLET_SOFT1326;
        } else if ("link".equals(from)) {
            text = "已测通 · 真实链接学的";
            fg = BLUE1326;
            bgc = BLUE_SOFT1326;
        } else {
            text = "已测通 · Manifest 测通";
            fg = TEAL_D;
            bgc = TEAL_SOFT1326;
        }
        pill.setText(text);
        pill.setTextSize(12);
        pill.setTextColor(fg);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgc);
        bg.setCornerRadius(dp(999));
        pill.setBackground(bg);
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        return pill;
    }

    /** v1324: 深链行头像底色（预览五色按名匹配，其余按
     * 包名哈希取色）。 */
    private int dlAvatarColor1324(String label, String pkg) {
        if (label != null) {
            if (label.contains("美团外卖")) {
                return 0xFFE8B400;
            }
            if (label.contains("美团")) return 0xFFF2A900;
            if (label.contains("淘宝")) return 0xFFE85D1F;
            if (label.contains("哔哩哔哩")
                    || label.contains("B站")) {
                return 0xFFE06A8A;
            }
            if (label.contains("京东")) return 0xFFC81623;
        }
        int[] palette = {0xFFF2A900, 0xFFE85D1F, 0xFFE06A8A,
                0xFFC81623, 0xFFE8B400, 0xFF0D9F8A, 0xFF3B82F6,
                0xFF8B5CF6, 0xFF10B981, 0xFFF97316, 0xFF64748B};
        int h = pkg == null ? 0 : pkg.hashCode();
        return palette[(h & 0x7fffffff) % palette.length];
    }

    /** v1324: 深链模板行（预览样式：浅底＋圆角＋等宽字，
     * host 加粗青绿；{q} 占位去掉，显示成「…?q=」）。
     * v1326：手动教的行用紫底＋紫字，host 加粗紫。 */
    private TextView dlUriView1324(String uriTpl,
            String host, String from) {
        TextView tv = new TextView(this);
        String show = uriTpl.replace("{q}", "");
        android.text.SpannableStringBuilder sb =
                new android.text.SpannableStringBuilder(show);
        boolean manual = "manual".equals(from);
        int hostColor = manual ? VIOLET1326 : TEAL_D;
        if (host != null && !host.isEmpty()) {
            int i = show.indexOf(host);
            if (i >= 0) {
                sb.setSpan(new android.text.style.StyleSpan(
                        Typeface.BOLD), i, i + host.length(),
                        android.text.Spanned
                                .SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(
                        new android.text.style
                                .ForegroundColorSpan(hostColor),
                        i, i + host.length(),
                        android.text.Spanned
                                .SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        tv.setText(sb);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextColor(manual ? VIOLET_URI1326
                : 0xFF41606B);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(manual ? VIOLET_URI_BG1326 : 0xFFF2F7F9);
        bg.setCornerRadius(dp(8));
        tv.setBackground(bg);
        tv.setPadding(dp(8), dp(5), dp(8), dp(5));
        return tv;
    }

    /** v1326: 深链行小按钮（预览样式：圆角 pill，
     * 13.5 号粗体，40dp 高）。 */
    private TextView dlTeachBtn1326(String text, int bgc,
            int fg) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13.5f);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgc);
        bg.setCornerRadius(dp(999));
        b.setBackground(bg);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setMinHeight(dp(40));
        return b;
    }

    /** v1326: 手动教表单（预览原样，展开在未测通行
     * 下面）：scheme / host（可不填）/ path 三格，
     * 底下实时拼出完整地址；「试一下」「保存」「取
     * 消」。草稿存在字段里，render 重建也不丢。 */
    private void dlTeachForm1326(LinearLayout col,
            final String pkg, String label) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable fbg = new GradientDrawable();
        fbg.setColor(FORM_BG1326);
        fbg.setCornerRadius(dp(16));
        fbg.setStroke(dp(2), FORM_LINE1326);
        form.setBackground(fbg);
        form.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams flp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(8);
        form.setLayoutParams(flp);
        TextView ft = new TextView(this);
        ft.setText("手动教一个深链 · " + label);
        ft.setTextSize(14.5f);
        ft.setTextColor(VIOLET1326);
        ft.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        form.addView(ft);
        TextView fs = new TextView(this);
        fs.setText("填完先试一下，落在搜索页再保存。");
        fs.setTextSize(12.5f);
        fs.setTextColor(SUB);
        fs.setPadding(0, dp(2), 0, dp(12));
        form.addView(fs);
        final EditText schemeIn = dlTeachField1326(form,
                "scheme · 开头那段", null,
                ":// 前面那截，App 的「门牌名」，必填",
                dlTeachScheme1326, "比如 imeituan");
        final EditText hostIn = dlTeachField1326(form,
                "host · 中间那段", "（可不填）",
                "有些 App 要求带，像美团的 www.meituan.com；没有就空着",
                dlTeachHost1326, "没有就空着");
        final EditText pathIn = dlTeachField1326(form,
                "path · 后面的路径", null,
                "搜索页那截，搜索词接在最后，= 后面留空",
                dlTeachPath1326, "/search?keyword=");
        // 实时拼出的地址。
        final TextView composed = new TextView(this);
        composed.setTextSize(12);
        composed.setTextColor(GHOST1326);
        composed.setPadding(dp(11), dp(9), dp(11), dp(9));
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(0xFFF2F7F9);
        cbg.setCornerRadius(dp(10));
        composed.setBackground(cbg);
        LinearLayout.LayoutParams clp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(2);
        clp.bottomMargin = dp(12);
        composed.setLayoutParams(clp);
        form.addView(composed);
        final Runnable recompose = new Runnable() {
            @Override
            public void run() {
                dlTeachScheme1326 =
                        schemeIn.getText().toString();
                dlTeachHost1326 =
                        hostIn.getText().toString();
                dlTeachPath1326 =
                        pathIn.getText().toString();
                String tpl = RootAppDb
                        .composeManualTemplate(
                                dlTeachScheme1326,
                                dlTeachHost1326,
                                dlTeachPath1326);
                android.text.SpannableStringBuilder sb =
                        new android.text.SpannableStringBuilder();
                sb.append("拼出来是这样（末尾接测试词）：\n");
                if (tpl.isEmpty()) {
                    sb.append("scheme 填上，这里就拼出地址");
                } else {
                    String show = tpl.replace("{q}", "");
                    sb.append(show);
                    int s = sb.length();
                    sb.append("测试");
                    sb.setSpan(new android.text.style
                            .StyleSpan(Typeface.BOLD),
                            s, sb.length(),
                            android.text.Spanned
                                    .SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new android.text.style
                            .ForegroundColorSpan(VIOLET1326),
                            s, sb.length(),
                            android.text.Spanned
                                    .SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                composed.setText(sb);
            }
        };
        android.text.TextWatcher watcher =
                new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int st, int c, int a) {
            }
            @Override
            public void onTextChanged(CharSequence s,
                    int st, int b, int c) {
            }
            @Override
            public void afterTextChanged(Editable s) {
                recompose.run();
            }
        };
        schemeIn.addTextChangedListener(watcher);
        hostIn.addTextChangedListener(watcher);
        pathIn.addTextChangedListener(watcher);
        recompose.run();
        // 结果区（平时藏着）。
        final TextView result = new TextView(this);
        result.setTextSize(12.5f);
        result.setVisibility(View.GONE);
        result.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(11);
        result.setLayoutParams(rlp);
        // 试一下 / 保存。
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView tryBtn = new TextView(this);
        tryBtn.setText("试一下");
        tryBtn.setTextSize(13.5f);
        tryBtn.setTextColor(TEAL_D);
        tryBtn.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        tryBtn.setGravity(Gravity.CENTER);
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(Color.WHITE);
        tbg.setCornerRadius(dp(999));
        tbg.setStroke(dp(2), TEAL);
        tryBtn.setBackground(tbg);
        tryBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        tryBtn.setMinHeight(dp(44));
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        btns.addView(tryBtn, tlp);
        TextView saveBtn = new TextView(this);
        saveBtn.setText("保存");
        saveBtn.setTextSize(13.5f);
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        saveBtn.setGravity(Gravity.CENTER);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(TEAL);
        sbg.setCornerRadius(dp(999));
        saveBtn.setBackground(sbg);
        saveBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        saveBtn.setMinHeight(dp(44));
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        slp.leftMargin = dp(8);
        btns.addView(saveBtn, slp);
        form.addView(btns);
        form.addView(result);
        tryBtn.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String err = RootAppDb.validateManual(
                        dlTeachScheme1326,
                        dlTeachHost1326, dlTeachPath1326);
                if (err != null) {
                    dlTeachResult1326(result, false, err);
                    return;
                }
                String tpl = RootAppDb
                        .composeManualTemplate(
                                dlTeachScheme1326,
                                dlTeachHost1326,
                                dlTeachPath1326);
                String show = tpl.replace("{q}", "");
                // 预览定：真机上点它会真跳进那个 App
                // 搜「测试」，落在搜索页才算教对。
                dlTeachResult1326(result, true,
                        "会这样打开：\n" + show + "测试");
                try {
                    String probe = tpl.replace("{q}",
                            java.net.URLEncoder.encode(
                                    "测试", "UTF-8"));
                    android.content.Intent it =
                            new android.content.Intent(
                                    android.content.Intent
                                            .ACTION_VIEW,
                                    android.net.Uri.parse(
                                            probe));
                    it.addFlags(android.content.Intent
                            .FLAG_ACTIVITY_NEW_TASK);
                    startActivity(it);
                } catch (Throwable ignored) {
                }
            }
        });
        saveBtn.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String err = RootAppDb.validateManual(
                        dlTeachScheme1326,
                        dlTeachHost1326, dlTeachPath1326);
                if (err != null) {
                    dlTeachResult1326(result, false, err);
                    return;
                }
                boolean ok = RootAppDb.saveManualDeepLink(
                        XinyuEnhActivity.this, pkg,
                        dlTeachScheme1326,
                        dlTeachHost1326, dlTeachPath1326);
                if (!ok) {
                    dlTeachResult1326(result, false,
                            "这个地址没有 App 接，scheme 可能"
                            + "填错了，没保存。");
                    return;
                }
                dlTeachPkg1326 = null;
                Toast.makeText(XinyuEnhActivity.this,
                        "已保存，记下来一直用",
                        Toast.LENGTH_SHORT).show();
                render();
            }
        });
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(13);
        cancel.setTextColor(MUTED);
        cancel.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(8), dp(8), dp(8), dp(8));
        cancel.setMinHeight(dp(40));
        LinearLayout.LayoutParams clp2 =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp2.topMargin = dp(4);
        cancel.setLayoutParams(clp2);
        cancel.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlTeachPkg1326 = null;
                render();
            }
        });
        form.addView(cancel);
        LinearLayout.LayoutParams flp2 =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        flp2.topMargin = dp(8);
        col.addView(form, flp2);
    }

    /** v1326: 教表单的一格（标题＋等宽输入框＋提示）。 */
    private EditText dlTeachField1326(LinearLayout form,
            String label, String opt, String hint,
            String value, String placeholder) {
        TextView lab = new TextView(this);
        android.text.SpannableStringBuilder sb =
                new android.text.SpannableStringBuilder(label);
        if (opt != null) {
            int s = sb.length();
            sb.append(" " + opt);
            sb.setSpan(new android.text.style
                    .ForegroundColorSpan(MUTED),
                    s, sb.length(),
                    android.text.Spanned
                            .SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        lab.setText(sb);
        lab.setTextSize(13);
        lab.setTextColor(INK);
        lab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        lab.setPadding(0, 0, 0, dp(5));
        form.addView(lab);
        final EditText in = new EditText(this);
        in.setText(value == null ? "" : value);
        in.setHint(placeholder);
        in.setTextSize(14.5f);
        in.setTypeface(Typeface.MONOSPACE);
        in.setTextColor(INK);
        in.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        in.setSingleLine(true);
        in.setPadding(dp(12), dp(10), dp(12), dp(10));
        in.setMinHeight(dp(44));
        final GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.WHITE);
        normal.setCornerRadius(dp(11));
        normal.setStroke(dp(2), INPUT_LINE1326);
        final GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.WHITE);
        focused.setCornerRadius(dp(11));
        focused.setStroke(dp(2), VIOLET1326);
        in.setBackground(normal);
        in.setOnFocusChangeListener(
                new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v,
                    boolean hasFocus) {
                in.setBackground(hasFocus ? focused
                        : normal);
            }
        });
        LinearLayout.LayoutParams ilp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        form.addView(in, ilp);
        TextView h = new TextView(this);
        h.setText(hint);
        h.setTextSize(11.5f);
        h.setTextColor(MUTED);
        h.setPadding(0, dp(4), 0, dp(11));
        // 提示紧贴输入框下面，下一格靠它的底边距隔开。
        form.addView(h);
        return in;
    }

    /** v1326: 教表单的结果行（ok 青绿底／err 红底）。 */
    private void dlTeachResult1326(TextView result,
            boolean ok, String text) {
        result.setVisibility(View.VISIBLE);
        result.setText(text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ok ? TEAL_SOFT1326 : RED_SOFT1326);
        bg.setCornerRadius(dp(11));
        result.setBackground(bg);
        result.setTextColor(ok ? 0xFF14544A : 0xFF7A1A15);
    }

    private String appDbKindText(String kind) {
        if ("order".equals(kind)) return "订单库";
        if ("play".equals(kind)) return "播放历史";
        if ("search".equals(kind)) return "搜索记录";
        if ("fav".equals(kind)) return "收藏";
        if ("cart".equals(kind)) return "购物车";
        if ("browse".equals(kind)) return "浏览记录";
        return "还没认出类型";
    }

    // ---------- v1318: 状态条（绿卡撤掉） ----------

    private void buildStatusStrip1318(int totalCount,
            int openTodos, int pendingOnlyCount,
            int waitCount) {
        // v1318: 绿卡撤掉，改顶栏下一行小字状态条
        // （预览 ji-yi-ben-zheng-ti-zhong-she-ji-yu-lan
        // 改后：共 N 条 · 待你确认 N 条 › · 待办未完 N 件；
        // 待你确认可点，点法与原来绿卡那格一样）。
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(12);
        strip.setLayoutParams(lp);
        TextView total = new TextView(this);
        android.text.SpannableString ss =
                new android.text.SpannableString(
                        "共 " + totalCount + " 条");
        ss.setSpan(
                new android.text.style.StyleSpan(
                        Typeface.BOLD), 2, ss.length() - 2,
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(
                new android.text.style.ForegroundColorSpan(
                        INK), 2, ss.length() - 2,
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        total.setText(ss);
        total.setTextSize(12.5f);
        total.setTextColor(SUB);
        strip.addView(total);
        strip.addView(stripDot1318());
        TextView pend = new TextView(this);
        pend.setText("待你确认 " + waitCount + " 条 ›");
        pend.setTextSize(12.5f);
        pend.setTextColor(TEAL_D);
        pend.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        pend.setPadding(dp(2), dp(6), dp(2), dp(6));
        // 点法与原来绿卡「待你确认」格一样：切回全
        // 部条目、复位分类筛、滚动到待确认区并闪一下
        // （0 条时只切页签，不闪；见 buildAll1247）。
        pend.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                memTab = "all";
                memCat1247 = "all";
                flashPending1286 = true;
                render();
            }
        });
        strip.addView(pend);
        strip.addView(stripDot1318());
        TextView todo = new TextView(this);
        todo.setText("待办未完 "
                + (openTodos + pendingOnlyCount) + " 件");
        todo.setTextSize(12.5f);
        todo.setTextColor(SUB);
        strip.addView(todo);
        box.addView(strip);
    }

    private TextView stripDot1318() {
        TextView dot = new TextView(this);
        dot.setText("·");
        dot.setTextSize(12.5f);
        dot.setTextColor(MUTED);
        dot.setPadding(dp(6), 0, dp(6), 0);
        return dot;
    }

    /** v1318: 本月收支合计（原来绿卡底下那行的算
     * 法，原样搬出来给账本页用）。 */
    private double[] monthMoney1318() {
        double expMonth = 0;
        double incMonth = 0;
        Calendar now = Calendar.getInstance();
        int y = now.get(Calendar.YEAR);
        int mo = now.get(Calendar.MONTH);
        for (MoneyLedger.Entry e
                : MoneyLedger.expenses(this)) {
            if (e.ts > 0) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(e.ts);
                if (c.get(Calendar.YEAR) == y
                        && c.get(Calendar.MONTH) == mo) {
                    expMonth += e.amount;
                }
            }
        }
        for (MoneyLedger.Entry e
                : MoneyLedger.incomes(this)) {
            if (e.ts > 0) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(e.ts);
                if (c.get(Calendar.YEAR) == y
                        && c.get(Calendar.MONTH) == mo) {
                    incMonth += e.amount;
                }
            }
        }
        return new double[]{expMonth, incMonth};
    }

    private void buildTabs1247(
            XinyuPeopleTodo.PeopleView pv, int openTodos,
            int totalCount) {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SEG_BG);
        bg.setCornerRadius(dp(15));
        tabs.setBackground(bg);
        tabs.setPadding(dp(5), dp(5), dp(5), dp(5));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        tabs.setLayoutParams(lp);
        // v1286: 我的喜好并到账本后边（批准预
        // 览：全部条目 / 按人 / 待办 / 账本 /
        // 我的喜好）。
        String[][] defs = {{"all", "全部条目"},
                {"people", "按人"}, {"todo", "待办"},
                {"ledger", "账本"}, {"fav", "我的喜好"}};
        for (int i = 0; i < defs.length; i++) {
            final String key = defs[i][0];
            TextView b = new TextView(this);
            // v1317: 「全部条目」页签带总数（预览：
            // 「全部条目 68」，68 小一号、青绿）。
            if ("all".equals(key)) {
                android.text.SpannableString ss =
                        new android.text.SpannableString(
                                "全部条目 " + totalCount);
                ss.setSpan(
                        new android.text.style.RelativeSizeSpan(
                                0.82f), 5, ss.length(),
                        android.text.Spanned
                                .SPAN_EXCLUSIVE_EXCLUSIVE);
                ss.setSpan(
                        new android.text.style.ForegroundColorSpan(
                                TEAL), 5, ss.length(),
                        android.text.Spanned
                                .SPAN_EXCLUSIVE_EXCLUSIVE);
                b.setText(ss);
            } else {
                b.setText(defs[i][1]);
            }
            b.setTextSize(14);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(2), dp(9), dp(2), dp(9));
            boolean sel = key.equals(memTab);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(sel ? Color.WHITE
                    : Color.TRANSPARENT);
            bbg.setCornerRadius(dp(11));
            b.setBackground(bbg);
            b.setTextColor(sel ? INK : Color.rgb(82, 101, 122));
            if (sel) {
                b.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
                b.setElevation(dp(2));
            }
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (i > 0) blp.leftMargin = dp(6);
            b.setLayoutParams(blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    memTab = key;
                    render();
                }
            });
            tabs.addView(b);
        }
        box.addView(tabs);
    }

    /** v1318: 分组选择器里的组计数（与分组标题行
     * 的计数同口径：待办组不含暂定条目）。 */
    private int groupCount1318(String cat, JSONObject mem,
            List<MemEntry> entries,
            List<XinyuPeopleTodo.Todo> todos) {
        List<MemCard1247> cards =
                cardsForGroup1247(cat, mem, entries, todos);
        if ("待办".equals(cat)) {
            int n = 0;
            for (MemCard1247 c : cards) {
                if (!c.isPending) n++;
            }
            return n;
        }
        return cards.size();
    }

    private String groupSelectorLabel1318() {
        if ("all".equals(memCat1247)) return "全部类 ▾";
        return memCat1247 + " ▾";
    }

    /** v1318: 分组选择器下拉（PopupMenu）：全部类
     * + 八组，每项带计数；点一个只看该组（与原来
     * chips 一样改 memCat1247 后 render）。 */
    private void showGroupSelector1318(final TextView sel,
            final JSONObject mem, final List<MemEntry> entries,
            final List<XinyuPeopleTodo.Todo> todos,
            final int totalCount) {
        android.widget.PopupMenu pm =
                new android.widget.PopupMenu(this, sel);
        android.view.Menu m = pm.getMenu();
        final String[] order = {"衣", "食", "住", "行",
                "娱乐", "待办", "人", "其他"};
        m.add(0, 0, 0, "全部类 · " + totalCount + " 条");
        for (int i = 0; i < order.length; i++) {
            m.add(0, i + 1, i + 1, order[i] + " · "
                    + groupCount1318(order[i], mem, entries,
                            todos) + " 条");
        }
        pm.setOnMenuItemClickListener(
                new android.widget.PopupMenu
                        .OnMenuItemClickListener() {
                    @Override
                    public boolean onMenuItemClick(
                            android.view.MenuItem item) {
                        int id = item.getItemId();
                        memCat1247 = (id == 0)
                                ? "all" : order[id - 1];
                        render();
                        return true;
                    }
                });
        pm.show();
    }

    /** v1318: 搜索框行（预览改后）：全部条目页签下
     * 左边加「全部类 ▾」分组选择器，搜索框占剩下
     * 的宽；其余页签搜索框独占一行（与原来一样）。 */
    private void buildSearch1247(final JSONObject mem,
            final List<MemEntry> entries,
            final List<XinyuPeopleTodo.Todo> todos,
            final int totalCount) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(10);
        row.setLayoutParams(rowLp);
        final boolean hasSelector = "all".equals(memTab);
        if (hasSelector) {
            final TextView sel = new TextView(this);
            sel.setText(groupSelectorLabel1318());
            sel.setTextSize(14);
            sel.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            sel.setTextColor(Color.WHITE);
            GradientDrawable sbg = new GradientDrawable();
            sbg.setColor(INK);
            sbg.setCornerRadius(dp(14));
            sel.setBackground(sbg);
            sel.setPadding(dp(14), dp(11), dp(14), dp(11));
            LinearLayout.LayoutParams slp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.rightMargin = dp(8);
            sel.setLayoutParams(slp);
            sel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showGroupSelector1318(sel, mem, entries,
                            todos, totalCount);
                }
            });
            row.addView(sel);
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        bg.setStroke(1, Color.rgb(223, 231, 240));
        wrap.setBackground(bg);
        wrap.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        hasSelector ? 0
                                : ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        hasSelector ? 1f : 0f);
        wrap.setLayoutParams(lp);
        TextView icon = new TextView(this);
        icon.setText("⌕");
        icon.setTextSize(16);
        icon.setTextColor(SUB);
        icon.setPadding(0, 0, dp(8), 0);
        wrap.addView(icon);
        final EditText input = new EditText(this);
        input.setHint("搜条目、店名、人名…");
        input.setTextSize(14);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setPadding(0, dp(10), 0, dp(10));
        restoringSearch1247 = true;
        input.setText(memQuery1247);
        restoringSearch1247 = false;
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s,
                    int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s,
                    int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (restoringSearch1247) return;
                memQuery1247 = s.toString();
                render();
                if (memSearchInput1247 != null) {
                    memSearchInput1247.requestFocus();
                    memSearchInput1247.setSelection(
                            memQuery1247.length());
                }
            }
        });
        wrap.addView(input, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        memSearchInput1247 = input;
        row.addView(wrap);
        box.addView(row);
    }

    // ---------- 全部条目 ----------

    private List<MemEntry> pendingOnlyEntries(
            List<MemEntry> entries,
            List<XinyuPeopleTodo.Todo> todos) {
        List<MemEntry> out = new ArrayList<>();
        for (MemEntry me : entries) {
            if (!"pending".equals(me.group)) continue;
            boolean mirrored = false;
            for (XinyuPeopleTodo.Todo t : todos) {
                if ("deleted".equals(t.status)
                        || "rejected".equals(t.status)) {
                    continue;
                }
                String pt = t.pendingText == null ? ""
                        : t.pendingText.trim();
                String tt = t.title == null ? ""
                        : t.title.trim();
                if (me.text.trim().equals(pt)
                        || me.text.trim().equals(tt)) {
                    mirrored = true;
                    break;
                }
            }
            if (!mirrored) out.add(me);
        }
        return out;
    }

    private void buildAll1247(JSONObject mem,
            List<MemEntry> entries,
            List<XinyuPeopleTodo.Todo> todos) {
        // v1318: 分类 chips 整行删掉（预览改后：
        // 筛选只剩搜索框左边一个「全部类 ▾」选择器，
        // 见 buildSearch1247；分组逻辑不动）。


        // v1286: 待你确认区（预览：刚学到的记忆点
        // 先放暂定，置顶）。只在「全部类」筛下出
        // 现；待办组里不再重复放暂定条目（下面
        // 待办组过滤掉 isPending 的卡）。
        pendingSectionView1286 = null;
        if ("all".equals(memCat1247)) {
            List<MemCard1247> pendVisible =
                    new ArrayList<>();
            for (MemEntry me : pendingOnly1247) {
                MemCard1247 c = memCard1247(me, "todo",
                        true);
                if (matchesQuery1247(c)) {
                    pendVisible.add(c);
                }
            }
            if (!pendVisible.isEmpty()) {
                addGroupHead1247("待你确认",
                        pendVisible.size());
                TextView pendHint = new TextView(this);
                pendHint.setText("刚学到的记忆点，"
                        + "先放暂定——确认后才转正、"
                        + "才拿去推荐。");
                pendHint.setTextSize(12.5f);
                pendHint.setTextColor(SUB);
                pendHint.setPadding(dp(4), 0, dp(4),
                        dp(8));
                box.addView(pendHint);
                for (MemCard1247 c : pendVisible) {
                    View pv = addEntryCard1247(c, false);
                    if (pendingSectionView1286 == null) {
                        pendingSectionView1286 = pv;
                    }
                }
            }
        }

        int shown = 0;
        // v1316: 八组顺序固定（衣、食、住、行、娱
        // 乐、待办、人、其他）。
        String[] order = {"衣", "食", "住", "行", "娱乐",
                "待办", "人", "其他"};
        for (String cat : order) {
            if (!"all".equals(memCat1247)
                    && !memCat1247.equals(cat)) {
                continue;
            }
            List<MemCard1247> cards =
                    cardsForGroup1247(cat, mem, entries,
                            todos);
            // v1286: 暂定条目已在顶部待确认区单列，
            // 待办组里不再重复。
            if ("待办".equals(cat)) {
                List<MemCard1247> noPend =
                        new ArrayList<>();
                for (MemCard1247 c : cards) {
                    if (!c.isPending) noPend.add(c);
                }
                cards = noPend;
            }
            List<MemCard1247> visible =
                    new ArrayList<>();
            for (MemCard1247 c : cards) {
                if (matchesQuery1247(c)) visible.add(c);
            }
            // v1372: 食组没记忆条目、但有学到的点单时间时，组也要出来（只放点单时间卡）。
            if (visible.isEmpty()
                    && !("食".equals(cat)
                            && hasFoodOrderRows1372())) {
                continue;
            }
            addGroupSection1318(cat, cards, visible);
            shown += visible.size()
                    + ("食".equals(cat) && hasFoodOrderRows1372()
                            ? 1 : 0);
        }
        if (shown == 0 && entries.isEmpty()) {
            LinearLayout e = entryShell1247();
            TextView t = new TextView(this);
            t.setText("记忆本还是空的——点右下角「教它记一件事」加一条，或者等它慢慢学。");
            t.setTextSize(14);
            t.setTextColor(SUB);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(20), 0, dp(20));
            e.addView(t);
            box.addView(e);
        }
        // v1318: 口径灰字与「清空记忆本」撤出列表页
        // （预览改后：口径进设置·数据「关于记忆本」
        // 行，清空进设置·数据「清空记忆本」行）。
        // v1286: 待你确认点按后的滚动 + 闪一下。
        // 标记一次只消费一次；没待确认区时只清标
        // 记，不滚不闪。
        if (flashPending1286) {
            flashPending1286 = false;
            if (pendingSectionView1286 != null) {
                final View target =
                        pendingSectionView1286;
                box.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            android.widget.ScrollView sv =
                                    (android.widget
                                            .ScrollView)
                                            box.getParent();
                            sv.smoothScrollTo(0,
                                    target.getTop());
                            GradientDrawable flash =
                                    new GradientDrawable();
                            flash.setColor(Color.argb(28,
                                    13, 159, 138));
                            flash.setCornerRadius(dp(16));
                            target.setBackground(flash);
                            box.postDelayed(
                                    new Runnable() {
                                @Override
                                public void run() {
                                    if (!isFinishing()) {
                                        render();
                                    }
                                }
                            }, 1200);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
    }

    /** v1372: 记忆本·食组里有没有点单时间行——三餐里至少一餐有样本。 */
    private boolean hasFoodOrderRows1372() {
        android.content.SharedPreferences p =
                getSharedPreferences("flymebobo_places",
                        MODE_PRIVATE);
        return p.getInt("orderLunchSamples", 0) > 0
                || p.getInt("orderDinnerSamples", 0) > 0
                || p.getInt("orderSnackSamples", 0) > 0;
    }

    /** v1372: 记忆本·食组里的「点单时间（自动学习）」卡——三餐各一行
     * （午/晚/夜宵），读 flymebobo_places 的 order* 键，样式照组内
     * 现有行。删除＝删两键＋清历史该餐样本＋拦截防学回
     * （MorningReceiver.clearFoodOrderTime），删完重新学。 */
    private View foodOrderCard1372() {
        final android.content.SharedPreferences p =
                getSharedPreferences("flymebobo_places",
                        MODE_PRIVATE);
        LinearLayout card = entryShell1247();
        TextView title = new TextView(this);
        title.setText("点单时间（自动学习）");
        title.setTextSize(16.5f);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);
        TextView sub = new TextView(this);
        sub.setText("美团下单时间自己记的，到点推美食就按这个点；删了重新学。");
        sub.setTextSize(13.5f);
        sub.setTextColor(DETAIL);
        sub.setPadding(0, dp(5), 0, 0);
        card.addView(sub);
        String[][] meals = {
                {"午餐", "lunch", "orderLunchUsualMin",
                        "orderLunchSamples"},
                {"晚餐", "dinner", "orderDinnerUsualMin",
                        "orderDinnerSamples"},
                {"夜宵", "snack", "orderSnackUsualMin",
                        "orderSnackSamples"},
        };
        for (int i = 0; i < meals.length; i++) {
            final String kind = meals[i][1];
            int usual = p.getInt(meals[i][2], -1);
            int n = p.getInt(meals[i][3], 0);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(9), 0, dp(9));
            TextView t = new TextView(this);
            if (usual >= 0 && n >= 3) {
                t.setText(meals[i][0] + "  "
                        + MorningReceiver.hhmm(usual)
                        + " 左右 · 已学 " + n + " 次");
            } else if (n > 0) {
                t.setText(meals[i][0] + "  还在学 · 再点 "
                        + (3 - n) + " 次就定点");
            } else {
                t.setText(meals[i][0] + "  还没点过");
            }
            t.setTextSize(14);
            t.setTextColor(INK);
            row.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (n > 0) {
                TextView del = new TextView(this);
                del.setText("删除");
                del.setTextSize(13);
                del.setTextColor(SUB);
                del.setPadding(dp(10), dp(4), 0, dp(4));
                del.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        MorningReceiver.clearFoodOrderTime(
                                XinyuEnhActivity.this, kind);
                        render();
                    }
                });
                row.addView(del);
            }
            card.addView(row);
        }
        return card;
    }

    /** v1318: 分组区块（预览改后）：标题行带计数，
     * 点标题折叠/展开该组；卡片挂进组容器里。「+ 登记
     * 常去地」仍在行组下面（在组容器里）。折叠态只记
     * 在本页会话里，不落盘；默认全展开。 */
    private void addGroupSection1318(final String cat,
            List<MemCard1247> cards,
            List<MemCard1247> visible) {
        final boolean collapsed =
                collapsedGroups1318.contains(cat);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(16);
        hlp.bottomMargin = dp(8);
        head.setLayoutParams(hlp);
        TextView h = new TextView(this);
        h.setText(catLabel1247(cat));
        h.setTextSize(16);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        head.addView(h, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView n = new TextView(this);
        // v1372: 食组的点单时间卡也算一条。
        int foodN1372 = "食".equals(cat)
                && hasFoodOrderRows1372() ? 1 : 0;
        n.setText((cards.size() + foodN1372) + " 条");
        n.setTextSize(12);
        n.setTextColor(SUB);
        head.addView(n);
        final TextView chev = new TextView(this);
        chev.setText(collapsed ? "▸" : "▾");
        chev.setTextSize(13);
        chev.setTextColor(MUTED);
        chev.setPadding(dp(8), 0, 0, 0);
        head.addView(chev);
        box.addView(head);
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(collapsed
                ? View.GONE : View.VISIBLE);
        for (MemCard1247 c : visible) {
            View cv = addEntryCard1247(c, false);
            box.removeView(cv);
            body.addView(cv);
        }
        if ("食".equals(cat) && hasFoodOrderRows1372()) {
            body.addView(foodOrderCard1372());
        }
        if ("行".equals(cat)) {
            body.addView(addFreqPlaceRow1247());
        }
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (collapsedGroups1318.contains(cat)) {
                    collapsedGroups1318.remove(cat);
                    body.setVisibility(View.VISIBLE);
                    chev.setText("▾");
                } else {
                    collapsedGroups1318.add(cat);
                    body.setVisibility(View.GONE);
                    chev.setText("▸");
                }
            }
        });
        box.addView(body);
    }

    private String catLabel1247(String cat) {
        // v1316: 八组名即标签（旧 habit/place/daily/
        // person/todo 兼容保留，走不到也无害）。
        if ("habit".equals(cat)) return "习惯";
        if ("place".equals(cat)) return "位置";
        if ("daily".equals(cat)) return "日常";
        if ("person".equals(cat)) return "按人";
        if ("todo".equals(cat)) return "待办";
        return cat;
    }

    private String catGroup1247(String cat) {
        if ("habit".equals(cat)) return "habits";
        if ("place".equals(cat)) return "places";
        if ("daily".equals(cat)) return "daily";
        if ("person".equals(cat)) return "people";
        return "";
    }

    /** v1248: 卡片的小类——待办走 todoSubOfTodo，
     * 记忆条目走 subOfText（标题文本派生）。v1316：
     * 直接用条目存储组，不再经 cat 转组。 */
    private String subOfCard1247(MemCard1247 mc) {
        if (mc == null) return "";
        if (mc.todo != null) {
            return MemorySub.todoSubOfTodo(mc.todo);
        }
        if ("todo".equals(mc.cat) || mc.isPending) {
            return MemorySub.todoSubOfText(mc.title);
        }
        if (mc.me == null) return "";
        return MemorySub.subOfText(mc.me.group, mc.me.text);
    }

    private int[] catTag1247(String cat) {
        // v1316: 存储组与旧分类名都认（卡片标签色按
        // 条目来源组走，不按统一组）。
        if ("habit".equals(cat) || "habits".equals(cat)) {
            return new int[]{Color.rgb(226, 244, 240), TEAL_D};
        }
        if ("place".equals(cat) || "places".equals(cat)) {
            return new int[]{TAG_BLUE_BG, TAG_BLUE};
        }
        if ("daily".equals(cat)) {
            return new int[]{TAG_DAILY_BG, TAG_DAILY};
        }
        if ("person".equals(cat) || "people".equals(cat)) {
            return new int[]{TAG_VIOLET_BG, TAG_VIOLET};
        }
        return new int[]{TAG_AMBER_BG, TAG_AMBER};
    }

    private String useOf1247(String cat) {
        if ("habit".equals(cat)) return "心语 · 早报";
        if ("place".equals(cat)) return "判定 · 心语 · 早报";
        if ("daily".equals(cat)) return "心语 · 摘要";
        if ("person".equals(cat)) return "摘要 · 心语";
        return "待办 · 面板卡 · 早报";
    }

    /** v1316: 记忆卡片的用处按条目存储组走（习惯→
     * 心语·早报，位置→判定·心语·早报，日常→心语·
     * 摘要，按人→摘要·心语），不按统一组。 */
    private String useOfGroup1247(String group) {
        if ("habits".equals(group)) return "心语 · 早报";
        if ("places".equals(group)) {
            return "判定 · 心语 · 早报";
        }
        if ("daily".equals(group)) return "心语 · 摘要";
        if ("people".equals(group)) return "摘要 · 心语";
        return "待办 · 面板卡 · 早报";
    }

    /** 预览口径：旧条目不再出现「来源未标注」，
     * 展示时补标为「早先记下的」。 */
    private String displaySrc1247(String src) {
        if (src == null || src.isEmpty()) {
            return "早先记下的";
        }
        if (src.contains("来源未标注")) {
            return "早先记下的";
        }
        return src;
    }

    private String fmtSince1247(String since) {
        if (since == null || since.isEmpty()) return "";
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd",
                    Locale.US).parse(since);
            return new SimpleDateFormat("M月d日",
                    Locale.CHINA).format(d);
        } catch (Throwable t) {
            return since;
        }
    }

    /** 刚亲手教的条目，日期行写「刚刚记下」
     *（meta.ts 一小时内且来源是你亲手教的）。 */
    private String sinceLabel1247(JSONObject meta,
            String since, String src) {
        if (meta != null
                && "你亲手教的".equals(
                        meta.optString("src", ""))
                && meta.optLong("ts", 0) > 0
                && System.currentTimeMillis()
                        - meta.optLong("ts", 0) < 3600000L) {
            return "刚刚记下";
        }
        String f = fmtSince1247(since);
        return f.isEmpty() ? since : f;
    }

    private String memDetail1247(MemEntry me,
            JSONObject meta) {
        if (me.detail != null && !me.detail.isEmpty()) {
            return me.detail;
        }
        StringBuilder sb = new StringBuilder();
        int obs = meta == null ? 0 : meta.optInt("obs", 0);
        if (obs > 1) {
            sb.append("已出现 ").append(obs).append(" 次");
        }
        String f = fmtSince1247(me.since);
        if (!f.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            if ("habits".equals(me.group)
                    || "places".equals(me.group)) {
                sb.append("最近 ");
            } else {
                sb.append("记于 ");
            }
            sb.append(f);
        }
        if (sb.length() == 0) {
            sb.append("已转正");
        }
        // v1316: 购买周期（约 N 天一买）跟在次数/日
        // 期后面，标题不再嵌后缀后周期信息不丢。
        int iv = meta == null ? 0
                : meta.optInt("intervalDays", 0);
        if (iv > 0) {
            sb.append(" · 约 ").append(iv).append(" 天一买");
        }
        return sb.toString();
    }

    private String memEvidence1247(MemEntry me,
            JSONObject meta) {
        StringBuilder sb = new StringBuilder();
        // v1361: 并过条目来源行同时保留各来源与日期（已带日期，不再补「某日记下」）。
        String merged = XinyuEnh.mergedSourceLine(
                this, me.group, me.text);
        sb.append("来源 ").append(!merged.isEmpty()
                ? merged : displaySrc1247(
                XinyuEnh.sourceOf(this, me.group, me.text)));
        String f = fmtSince1247(me.since);
        if (merged.isEmpty() && !f.isEmpty()) {
            sb.append(" · ").append(f).append("记下");
        }
        int obs = meta == null ? 0 : meta.optInt("obs", 0);
        if (obs > 1) {
            sb.append(" · 已出现 ").append(obs)
                    .append(" 次");
        }
        if (me.detail != null && !me.detail.isEmpty()) {
            sb.append(" · ").append(me.detail);
        }
        return sb.toString();
    }

    /** v1316: 八组取卡——待办（暂定条目＋待办）与人
     * （按人条目）直取存储组；衣/食/住/行/娱乐/其
     * 他取 habits/places/daily 里统一组是该组的条
     * 目。家锚点卡放住组首、工作锚点卡放行组首。 */
    private List<MemCard1247> cardsForGroup1247(String cat,
            JSONObject mem, List<MemEntry> entries,
            List<XinyuPeopleTodo.Todo> todos) {
        List<MemCard1247> out = new ArrayList<>();
        if ("待办".equals(cat)) {
            for (MemEntry me : pendingOnly1247) {
                out.add(memCard1247(me, "todo", true));
            }
            for (XinyuPeopleTodo.Todo t : todos) {
                if ("done".equals(t.status)
                        || "deleted".equals(t.status)
                        || "rejected".equals(t.status)) {
                    continue;
                }
                out.add(todoCard1247(t));
            }
            return out;
        }
        if ("人".equals(cat)) {
            for (MemEntry me : entries) {
                if (!"people".equals(me.group)) continue;
                out.add(memCard1247(me, cat, false));
            }
            return out;
        }
        if ("住".equals(cat)) {
            out.add(anchorCard1247(
                    XinyuEnh.homePlace(this), "home"));
        }
        if ("行".equals(cat)) {
            out.add(anchorCard1247(
                    XinyuEnh.workPlace(this), "work"));
        }
        for (MemEntry me : entries) {
            if (!MemorySub.G_HABITS.equals(me.group)
                    && !MemorySub.G_PLACES.equals(me.group)
                    && !MemorySub.G_DAILY.equals(me.group)) {
                continue;
            }
            if (!cat.equals(XinyuEnh.unifiedGroupOf(this,
                    me.group, me.text))) {
                continue;
            }
            out.add(memCard1247(me, cat, false));
        }
        return out;
    }

    private MemCard1247 memCard1247(MemEntry me,
            String cat, boolean isPending) {
        MemCard1247 c = new MemCard1247();
        c.me = me;
        c.cat = cat;
        c.isPending = isPending;
        c.title = me.text;
        JSONObject meta = XinyuEnh.metaOf(this, me.group,
                me.text);
        c.tentative = XinyuEnh.isTentative(this, me.group,
                me.text);
        c.corrected = XinyuEnh.isCorrected(this, me.group,
                me.text);
        c.obs = meta == null ? 0 : meta.optInt("obs", 0);
        c.source = displaySrc1247(XinyuEnh.sourceOf(this,
                me.group, me.text));
        c.since = sinceLabel1247(meta, me.since, c.source);
        c.detail = memDetail1247(me, meta);
        c.use = useOfGroup1247(me.group);
        c.evidence = memEvidence1247(me, meta);
        if (c.corrected) {
            c.evidence += "（已手动矫正，留痕）";
        }
        c.key = "m:" + me.group + "" + me.text;
        return c;
    }

    private MemCard1247 todoCard1247(
            XinyuPeopleTodo.Todo t) {
        MemCard1247 c = new MemCard1247();
        c.todo = t;
        c.cat = "todo";
        c.title = t.title;
        c.tentative = "tentative".equals(t.status);
        StringBuilder detail = new StringBuilder();
        detail.append("到期 ")
                .append(XinyuPeopleTodo.dueLabel(t.dueAt))
                .append(" · 面板已挂");
        if (t.lead != null && !t.lead.isEmpty()) {
            detail.append(" · ").append(t.lead);
        }
        if (t.person != null && !t.person.isEmpty()) {
            detail.append(" · ").append(t.person);
        }
        c.detail = detail.toString();
        c.source = t.sourceKind == null
                || t.sourceKind.isEmpty()
                ? "手动添加" : t.sourceKind;
        c.since = t.createdAt > 0
                ? fmtTime(t.createdAt) : "";
        c.use = useOf1247("todo");
        StringBuilder ev = new StringBuilder();
        if (t.sourceText != null
                && !t.sourceText.isEmpty()
                && !t.sourceText.equals(t.title)) {
            ev.append("原话：").append(t.sourceText)
                    .append("。");
        }
        ev.append("为什么算待办：有时间、有动作，"
                + "所以摘进来盯着。取件码不进记忆、"
                + "也不外送。");
        c.evidence = ev.toString();
        c.key = "t:" + t.id;
        return c;
    }

    private MemCard1247 anchorCard1247(
            XinyuEnh.PlaceAnchor a, String prefix) {
        MemCard1247 c = new MemCard1247();
        c.anchor = a;
        c.anchorPrefix = prefix;
        // v1316: 家锚点卡进「住」组，工作锚点卡进「行」组。
        c.cat = "home".equals(prefix) ? "住" : "行";
        boolean home = "home".equals(prefix);
        c.title = a.label + " · "
                + (a.has && a.text != null
                        && !a.text.isEmpty()
                        ? a.text
                        : (a.has ? a.label + "（地名未读到）"
                                : "还没定"));
        c.detail = home ? "在家场景判定以此为准"
                : "工作场景判定以此为准";
        c.source = !a.has ? "未设定"
                : (a.manual ? "你手动设的" : "位置采样学习");
        c.since = "";
        c.tentative = false;
        c.use = a.use;
        if (!a.has) {
            c.evidence = "还没设定——点「设定」马上记住。";
        } else if (a.manual) {
            c.evidence = "手动设的"
                    + a.label + "点永不被自动学习顶掉；"
                    + "不存门牌细节。"
                    + (a.wifiSsid != null
                            && !a.wifiSsid.isEmpty()
                            ? " WiFi " + a.wifiSsid + " 也记上了。"
                            : "")
                    + (a.learnedText != null
                            && !a.learnedText.isEmpty()
                            && !a.learnedText.equals(a.text)
                            ? "自动学习：" + a.learnedText
                                    + "（仅作参考，判定以手动设定为准）。"
                            : "");
        } else {
            c.evidence = "";
        }
        c.key = "a:" + prefix;
        return c;
    }

    private boolean matchesQuery1247(MemCard1247 c) {
        String q = memQuery1247 == null ? ""
                : memQuery1247.trim();
        if (q.isEmpty()) return true;
        String hay = (c.title == null ? "" : c.title)
                + (c.detail == null ? "" : c.detail)
                + (c.source == null ? "" : c.source);
        return hay.contains(q);
    }

    private void addGroupHead1247(String name, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        TextView h = new TextView(this);
        h.setText(name);
        h.setTextSize(16);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(h, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView n = new TextView(this);
        n.setText(count + " 条");
        n.setTextSize(12);
        n.setTextColor(SUB);
        row.addView(n);
        box.addView(row);
    }

    private LinearLayout entryShell1247() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(1, CARD_BORDER);
        c.setBackground(bg);
        c.setPadding(dp(14), dp(13), dp(14), dp(13));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        c.setLayoutParams(lp);
        return c;
    }

    private View addEntryCard1247(final MemCard1247 mc,
            final boolean inTodoTab) {
        final LinearLayout card = entryShell1247();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.TOP);
        TextView title = new TextView(this);
        title.setText(mc.title);
        title.setTextSize(16.5f);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setLineSpacing(0, 1.35f);
        top.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v1316: 标签色按条目来源组走（记忆卡用存储
        // 组，锚点卡按位置组），标签字仍是统一组名。
        String tagCat = mc.cat;
        if (mc.me != null && mc.me.group != null
                && !mc.me.group.isEmpty()) {
            tagCat = mc.me.group;
        } else if (mc.anchor != null) {
            tagCat = "places";
        }
        int[] tag = catTag1247(tagCat);
        TextView tagView = pill(catLabel1247(mc.cat),
                tag[0], tag[1]);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(8);
        tagView.setLayoutParams(tlp);
        top.addView(tagView);
        // v1248: 小类 pill——条目上的 sub 字段（派生
        // 规则现算，人工改过的值优先）。只拆小类，
        // 大类布局与 v1247 一致。
        String sub1248 = subOfCard1247(mc);
        if (sub1248 != null && !sub1248.isEmpty()) {
            // v1286: 一套分类管两边——小类 pill 前
            // 加喜好层归属（如「娱乐·常玩」「住·
            // 身体与健康」）；归不进去的只显示小
            // 类本身，不猜。
            String subLabel = sub1248;
            if (mc.me != null) {
                String dom = MemorySub.tasteDomainOf(
                        mc.me.group, sub1248, mc.me.text);
                if (dom != null && !dom.isEmpty()) {
                    subLabel = dom + "·" + sub1248;
                }
            }
            TextView subView = pill(subLabel,
                    tag[0], tag[1]);
            LinearLayout.LayoutParams slp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = dp(6);
            subView.setLayoutParams(slp);
            top.addView(subView);
        }
        card.addView(top);
        if (mc.detail != null && !mc.detail.isEmpty()) {
            TextView d = new TextView(this);
            d.setText(mc.detail);
            d.setTextSize(13.5f);
            d.setTextColor(DETAIL);
            d.setPadding(0, dp(5), 0, 0);
            card.addView(d);
        }
        String state = mc.tentative ? "暂定 · 待确认"
                : "已转正";
        if (mc.corrected) state += " · 已矫正";
        String metaText = "来源 " + mc.source
                + (mc.since == null || mc.since.isEmpty()
                        ? "" : " · " + mc.since)
                + " · ";
        android.text.SpannableString ss =
                new android.text.SpannableString(
                        metaText + state);
        int st = metaText.length();
        int stateColor = mc.tentative ? TAG_AMBER : TEAL_D;
        ss.setSpan(
                new android.text.style.ForegroundColorSpan(
                        stateColor),
                st, ss.length(),
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(
                new android.text.style.StyleSpan(
                        Typeface.BOLD),
                st, ss.length(),
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView meta = new TextView(this);
        meta.setText(ss);
        meta.setTextSize(12);
        meta.setTextColor(SUB);
        meta.setPadding(0, dp(7), 0, 0);
        card.addView(meta);
        if (entryOpen1247.contains(mc.key)) {
            View dash = new View(this);
            GradientDrawable db = new GradientDrawable();
            db.setColor(Color.TRANSPARENT);
            db.setStroke(1, HAIR, dp(4), dp(3));
            dash.setBackground(db);
            LinearLayout.LayoutParams dlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            1);
            dlp.topMargin = dp(11);
            dash.setLayoutParams(dlp);
            card.addView(dash);
            TextView ex = new TextView(this);
            ex.setText(android.text.Html.fromHtml(
                    "<b>怎么来的：</b>" + escHtml1247(mc.evidence)
                            + "<br><b>谁在用：</b>"
                            + escHtml1247(mc.use)
                            + "<br><b>规矩：</b>不自动删；"
                            + "改走矫正留痕，删要你确认。",
                    android.text.Html.FROM_HTML_MODE_LEGACY));
            ex.setTextSize(13);
            ex.setTextColor(DETAIL);
            ex.setPadding(0, dp(10), 0, 0);
            ex.setLineSpacing(0, 1.4f);
            card.addView(ex);
        }
        LinearLayout actsTop = new LinearLayout(this);
        actsTop.setOrientation(LinearLayout.HORIZONTAL);
        actsTop.setPadding(0, dp(10), 0, 0);
        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setPadding(0, dp(4), 0, 0);
        if (mc.tentative && mc.me != null) {
            actsTop.addView(entryAction1247("是这样", true,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            XinyuEnh.confirmMem(
                                    XinyuEnhActivity.this,
                                    mc.me.group, mc.me.text);
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "已转正，之后可以正常取用",
                                    Toast.LENGTH_SHORT).show();
                            render();
                        }
                    }));
            actsTop.addView(entryAction1247("不是", false,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            rejectMemEntry1247(mc.me);
                            render();
                        }
                    }));
        }
        if (mc.tentative && mc.todo != null) {
            actsTop.addView(entryAction1247("是这样", true,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            XinyuPeopleTodo.confirmTodo(
                                    XinyuEnhActivity.this,
                                    mc.todo.id);
                            MorningReceiver
                                    .notifyTodoChanged(
                                            XinyuEnhActivity.this);
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "已转正，之后可以正常取用",
                                    Toast.LENGTH_SHORT).show();
                            render();
                        }
                    }));
            actsTop.addView(entryAction1247("不是", false,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            XinyuPeopleTodo.reject(
                                    XinyuEnhActivity.this,
                                    mc.todo.id);
                            MorningReceiver
                                    .notifyTodoChanged(
                                            XinyuEnhActivity.this);
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "记下了，类似的不再摘",
                                    Toast.LENGTH_SHORT).show();
                            render();
                        }
                    }));
        }
        if (mc.todo != null || mc.isPending) {
            actsTop.addView(entryAction1247("做完了", true,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (mc.todo != null) {
                                XinyuPeopleTodo.done(
                                        XinyuEnhActivity.this,
                                        mc.todo.id,
                                        "你点的做完了");
                                MorningReceiver
                                        .notifyTodoChanged(
                                                XinyuEnhActivity.this);
                            } else {
                                removeMemEntry1247(mc.me.group,
                                        mc.me.text);
                            }
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    mc.todo != null
                                            ? "待办完成，面板同步撤下"
                                            : "已了结，不再盯着",
                                    Toast.LENGTH_SHORT).show();
                            render();
                        }
                    }));
        }
        acts.addView(entryAction1247("详情", false, false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (entryOpen1247.contains(mc.key)) {
                            entryOpen1247.remove(mc.key);
                        } else {
                            entryOpen1247.add(mc.key);
                        }
                        render();
                    }
                }));
        if (mc.anchor != null) {
            acts.addView(entryAction1247("设定", true,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            onSetPlace1221(mc.anchorPrefix);
                        }
                    }));
        } else {
            acts.addView(entryAction1247("改", false, false,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            editSheet1247(mc);
                        }
                    }));
            acts.addView(entryAction1247("删", false, true,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            deleteSheet1247(mc);
                        }
                    }));
        }
        if (inTodoTab && mc.todo != null
                && !"done".equals(mc.todo.status)) {
            acts.addView(entryAction1247("晚点再提", false,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            rescheduleDialog(mc.todo);
                        }
                    }));
        }
        if (actsTop.getChildCount() > 0) {
            card.addView(actsTop);
        }
        card.addView(acts);
        box.addView(card);
        return card;
    }

    private TextView entryAction1247(String text,
            boolean primary, boolean danger,
            View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13.5f);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        if (primary) {
            bg.setColor(TEAL);
            bg.setStroke(1, TEAL);
            b.setTextColor(Color.WHITE);
        } else if (danger) {
            bg.setColor(Color.WHITE);
            bg.setStroke(1, Color.rgb(223, 231, 240));
            b.setTextColor(TAG_RED);
        } else {
            bg.setColor(ACT_BG);
            bg.setStroke(1, Color.rgb(223, 231, 240));
            b.setTextColor(INK);
        }
        bg.setCornerRadius(dp(11));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(4);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private String escHtml1247(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private TextView addFreqPlaceRow1247() {
        TextView add = new TextView(this);
        add.setText("＋ 登记常去地");
        add.setTextSize(13.5f);
        add.setTextColor(TEAL_D);
        add.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add.setPadding(dp(4), dp(4), dp(4), dp(4));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addFreqPlaceDialog1221();
            }
        });
        return add;
    }

    private int findMemIndex1247(String group,
            String text) {
        JSONObject mem = AiMemory.load(this);
        JSONArray a = mem.optJSONArray(group);
        if (a == null) return -1;
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e != null
                    && text.equals(e.optString("text"))) {
                return i;
            }
        }
        return -1;
    }

    private boolean removeMemEntry1247(String group,
            String text) {
        int idx = findMemIndex1247(group, text);
        if (idx < 0) return false;
        try {
            JSONObject mem = AiMemory.load(this);
            JSONArray a = mem.optJSONArray(group);
            if (a == null) return false;
            a.remove(idx);
            AiMemory.save(this, mem);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void rejectMemEntry1247(MemEntry me) {
        removeMemEntry1247(me.group, me.text);
        XinyuEnh.deleteMemMark(this, me.group, me.text);
        XinyuEnh.noteCorrection(this, me.group, me.text,
                "", "你说不是，矫正撤下");
        Toast.makeText(this, "已矫正撤下，不会再学回来",
                Toast.LENGTH_SHORT).show();
    }

    // ---------- 按人 ----------

    private void buildPeople1247(
            XinyuPeopleTodo.PeopleView pv, JSONObject mem) {
        addGroupHead1247("按人看", pv.people.size());
        for (final XinyuPeopleTodo.Person p : pv.people) {
            String q = memQuery1247 == null ? ""
                    : memQuery1247.trim();
            if (!q.isEmpty()) {
                String hay = p.name
                        + (p.relation == null ? ""
                                : p.relation)
                        + (p.entryText == null ? ""
                                : p.entryText);
                for (XinyuPeopleTodo.Fact f : p.facts) {
                    hay += f.text;
                }
                if (!hay.contains(q)) continue;
            }
            LinearLayout card = entryShell1247();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView av = new TextView(this);
            av.setText(p.name.isEmpty() ? "?"
                    : p.name.substring(0, 1));
            av.setTextSize(18);
            av.setTextColor(TAG_VIOLET);
            av.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            av.setGravity(Gravity.CENTER);
            GradientDrawable abg = new GradientDrawable();
            abg.setColor(TAG_VIOLET_BG);
            abg.setCornerRadius(dp(999));
            av.setBackground(abg);
            LinearLayout.LayoutParams alp =
                    new LinearLayout.LayoutParams(dp(44),
                            dp(44));
            alp.rightMargin = dp(11);
            av.setLayoutParams(alp);
            head.addView(av);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            name.setText(p.name);
            name.setTextSize(16.5f);
            name.setTextColor(INK);
            name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            col.addView(name);
            TextView rel = new TextView(this);
            rel.setText(p.relation == null
                    || p.relation.isEmpty() ? "关系未定"
                    : p.relation);
            rel.setTextSize(12.5f);
            rel.setTextColor(SUB);
            col.addView(rel);
            head.addView(col, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (p.tentative || p.relationTentative) {
                head.addView(pill("暂定", TAG_AMBER_BG,
                        TAG_AMBER));
            }
            card.addView(head);
            List<String> items = new ArrayList<>();
            if (p.entryText != null
                    && !p.entryText.isEmpty()) {
                items.add(p.entryText + "（" + p.source
                        + (p.since == null || p.since.isEmpty()
                                ? "" : " · "
                                        + fmtSince1247(p.since))
                        + "）");
            }
            for (XinyuPeopleTodo.Fact f : p.facts) {
                items.add(f.text + "（" + f.source
                        + (f.since == null || f.since.isEmpty()
                                ? "" : " · "
                                        + fmtSince1247(f.since))
                        + "）");
            }
            for (String item : items) {
                TextView li = new TextView(this);
                li.setText("·  " + item);
                li.setTextSize(13.5f);
                li.setTextColor(DETAIL);
                li.setPadding(0, dp(5), 0, 0);
                li.setLineSpacing(0, 1.35f);
                card.addView(li);
            }
            LinearLayout acts = new LinearLayout(this);
            acts.setOrientation(LinearLayout.HORIZONTAL);
            acts.setPadding(0, dp(10), 0, 0);
            acts.addView(entryAction1247(
                    "教它记关于" + p.name + "的事", true,
                    false, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            teachSheet1247(p.name);
                        }
                    }));
            card.addView(acts);
            box.addView(card);
        }
        // 「我自己」卡：日常与习惯归这里看。
        LinearLayout me = entryShell1247();
        LinearLayout mhead = new LinearLayout(this);
        mhead.setOrientation(LinearLayout.HORIZONTAL);
        mhead.setGravity(Gravity.CENTER_VERTICAL);
        TextView mav = new TextView(this);
        mav.setText("我");
        mav.setTextSize(18);
        mav.setTextColor(TAG_VIOLET);
        mav.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        mav.setGravity(Gravity.CENTER);
        GradientDrawable mabg = new GradientDrawable();
        mabg.setColor(TAG_VIOLET_BG);
        mabg.setCornerRadius(dp(999));
        mav.setBackground(mabg);
        LinearLayout.LayoutParams malp =
                new LinearLayout.LayoutParams(dp(44), dp(44));
        malp.rightMargin = dp(11);
        mav.setLayoutParams(malp);
        mhead.addView(mav);
        LinearLayout mcol = new LinearLayout(this);
        mcol.setOrientation(LinearLayout.VERTICAL);
        TextView mname = new TextView(this);
        mname.setText("我自己");
        mname.setTextSize(16.5f);
        mname.setTextColor(INK);
        mname.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        mcol.addView(mname);
        TextView mrel = new TextView(this);
        mrel.setText("日常与习惯归这里看");
        mrel.setTextSize(12.5f);
        mrel.setTextColor(SUB);
        mcol.addView(mrel);
        mhead.addView(mcol);
        me.addView(mhead);
        int dailyShown = 0;
        JSONArray daily = mem.optJSONArray("daily");
        if (daily != null) {
            for (int i = 0; i < daily.length()
                    && dailyShown < 2; i++) {
                JSONObject e = daily.optJSONObject(i);
                if (e == null) continue;
                String t = e.optString("text", "");
                if (t.isEmpty()) continue;
                me.addView(meItem1247(t + "（"
                        + displaySrc1247(XinyuEnh.sourceOf(
                                this, "daily", t))
                        + " · "
                        + fmtSince1247(e.optString("since",
                                "")) + "）"));
                dailyShown++;
            }
        }
        JSONArray habits = mem.optJSONArray("habits");
        if (habits != null) {
            for (int i = 0; i < habits.length(); i++) {
                JSONObject e = habits.optJSONObject(i);
                if (e == null) continue;
                String t = e.optString("text", "");
                if (t.isEmpty()) continue;
                me.addView(meItem1247(t + "（"
                        + displaySrc1247(XinyuEnh.sourceOf(
                                this, "habits", t))
                        + " · "
                        + fmtSince1247(e.optString("since",
                                "")) + "）"));
                break;
            }
        }
        LinearLayout macts = new LinearLayout(this);
        macts.setOrientation(LinearLayout.HORIZONTAL);
        macts.setPadding(0, dp(10), 0, 0);
        macts.addView(entryAction1247("教它记关于我的事",
                true, false, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        teachSheet1247("我自己");
                    }
                }));
        me.addView(macts);
        box.addView(me);
        LinearLayout note = noteCard1247();
        TextView nt = new TextView(this);
        nt.setText("按人只记偏好、重要日子、要紧事；"
                + "聊天整句不进本，推断的先暂定问你。");
        nt.setTextSize(13);
        nt.setTextColor(NOTE_FG);
        note.addView(nt);
        box.addView(note);
        if (pv.unknownCount > 0) {
            TextView unk = new TextView(this);
            unk.setText("还不认识的人：有 " + pv.unknownCount
                    + " 个人只出现过一两次，先不硬记。"
                    + "出现够多、或你亲手教了，才会进上面。");
            unk.setTextSize(12.5f);
            unk.setTextColor(MUTED);
            unk.setPadding(dp(4), dp(10), dp(4), 0);
            box.addView(unk);
        }
    }

    private TextView meItem1247(String text) {
        TextView li = new TextView(this);
        li.setText("·  " + text);
        li.setTextSize(13.5f);
        li.setTextColor(DETAIL);
        li.setPadding(0, dp(5), 0, 0);
        li.setLineSpacing(0, 1.35f);
        return li;
    }

    private LinearLayout noteCard1247() {
        LinearLayout n = new LinearLayout(this);
        n.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NOTE_BG);
        bg.setCornerRadius(dp(15));
        bg.setStroke(1, NOTE_BORDER);
        n.setBackground(bg);
        n.setPadding(dp(13), dp(11), dp(13), dp(11));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        n.setLayoutParams(lp);
        return n;
    }

    // ---------- 待办 ----------

    private void buildTodos1247(
            List<XinyuPeopleTodo.Todo> todos, int doneTodos) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(16);
        hlp.bottomMargin = dp(8);
        head.setLayoutParams(hlp);
        TextView h = new TextView(this);
        h.setText("待办区");
        h.setTextSize(16);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        head.addView(h, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView hn = new TextView(this);
        hn.setText("即时挂面板 · 询问合卡");
        hn.setTextSize(12);
        hn.setTextColor(SUB);
        head.addView(hn);
        box.addView(head);
        LinearLayout note = noteCard1247();
        TextView nt = new TextView(this);
        nt.setText("本地识别到就先挂上面板，AI 确认不是再撤；"
                + "做完点「做完了」，不自动消失、不攒着等。");
        nt.setTextSize(13);
        nt.setTextColor(NOTE_FG);
        note.addView(nt);
        box.addView(note);
        LinearLayout add = entryShell1247();
        LinearLayout.LayoutParams alp =
                (LinearLayout.LayoutParams) add.getLayoutParams();
        alp.topMargin = dp(10);
        add.setLayoutParams(alp);
        TextView at = new TextView(this);
        at.setText("＋ 手动加一件");
        at.setTextSize(15);
        at.setTextColor(TEAL_D);
        at.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add.addView(at);
        TextView ah = new TextView(this);
        ah.setText("手动加的和通知里摘的进同一本待办账。"
                + "广告、群聊闲话、没时间没动作的不摘；"
                + "拿不准的先暂定，你确认一次才催。");
        ah.setTextSize(12);
        ah.setTextColor(MUTED);
        ah.setPadding(0, dp(4), 0, dp(8));
        add.addView(ah);
        TextView ab = actionBtn("加待办 ›", TEAL_D);
        ab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTodoDialog();
            }
        });
        add.addView(ab);
        box.addView(add);

        int shown = 0;
        for (MemEntry me : pendingOnly1247) {
            MemCard1247 c = memCard1247(me, "todo", true);
            if (!matchesQuery1247(c)) continue;
            addEntryCard1247(c, true);
            shown++;
        }
        for (XinyuPeopleTodo.Todo t : todos) {
            if ("done".equals(t.status)
                    || "deleted".equals(t.status)
                    || "rejected".equals(t.status)) {
                continue;
            }
            MemCard1247 c = todoCard1247(t);
            if (!matchesQuery1247(c)) continue;
            addEntryCard1247(c, true);
            shown++;
        }
        if (shown == 0) {
            LinearLayout e = entryShell1247();
            TextView t = new TextView(this);
            t.setText("还没有待办\n通知里出现有时间、有动作的事"
                    + "（取件、开会、答应回电），会摘到这里盯着。");
            t.setTextSize(14);
            t.setTextColor(SUB);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(20), 0, dp(20));
            e.addView(t);
            box.addView(e);
        }
        if (doneTodos > 0) {
            addGroupHead1247("已销账", doneTodos);
            LinearLayout c = entryShell1247();
            boolean first = true;
            for (XinyuPeopleTodo.Todo t : todos) {
                if (!"done".equals(t.status)) continue;
                final XinyuPeopleTodo.Todo ft = t;
                if (!first) c.addView(hairline());
                first = false;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(6), 0, dp(6));
                TextView tt = new TextView(this);
                tt.setText(t.title);
                tt.setTextSize(14);
                tt.setTextColor(MUTED);
                tt.setPaintFlags(tt.getPaintFlags()
                        | android.graphics.Paint
                                .STRIKE_THRU_TEXT_FLAG);
                row.addView(tt, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                TextView undo = actionBtn("撤销销账", TEAL_D);
                undo.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                XinyuPeopleTodo.undoDone(
                                        XinyuEnhActivity.this,
                                        ft.id);
                                MorningReceiver
                                        .notifyTodoChanged(
                                                XinyuEnhActivity.this);
                                render();
                            }
                        });
                row.addView(undo);
                c.addView(row);
            }
            box.addView(c);
        }
        JSONArray rejected =
                XinyuPeopleTodo.rejectedTodos(this);
        if (rejected.length() > 0) {
            LinearLayout c = entryShell1247();
            LinearLayout.LayoutParams clp =
                    (LinearLayout.LayoutParams)
                            c.getLayoutParams();
            clp.topMargin = dp(10);
            c.setLayoutParams(clp);
            tv(c, "不是待办 · 已学会不摘", 15, INK, true);
            TextView n2 = tv(c,
                    "你说过不是待办的，类似的之后不再摘。"
                            + "点恢复可以撤销这条学习。",
                    12.5f, SUB, false);
            n2.setPadding(0, dp(4), 0, 0);
            for (int i = 0; i < rejected.length(); i++) {
                JSONObject o = rejected.optJSONObject(i);
                if (o == null) continue;
                final String rtitle = o.optString("title");
                c.addView(hairline());
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = new TextView(this);
                t.setText(rtitle);
                t.setTextSize(14);
                t.setTextColor(INK);
                row.addView(t, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                TextView restore = actionBtn("恢复", TEAL_D);
                restore.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                XinyuPeopleTodo.restoreRejected(
                                        XinyuEnhActivity.this,
                                        rtitle);
                                render();
                            }
                        });
                row.addView(restore);
                c.addView(row);
            }
            box.addView(c);
        }
    }

    // ---------- 账本 ----------

    private void buildLedger1247() {
        LinearLayout tog = new LinearLayout(this);
        tog.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SEG_BG);
        bg.setCornerRadius(dp(14));
        tog.setBackground(bg);
        tog.setPadding(dp(5), dp(5), dp(5), dp(5));
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(2);
        tlp.bottomMargin = dp(10);
        tog.setLayoutParams(tlp);
        String[][] defs = {{"out", "支出账"}, {"inn", "收入账"}};
        for (int i = 0; i < defs.length; i++) {
            final String key = defs[i][0];
            TextView b = new TextView(this);
            b.setText(defs[i][1]);
            b.setTextSize(14);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(2), dp(9), dp(2), dp(9));
            boolean sel = key.equals(ledgerTab1247);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(sel ? Color.WHITE
                    : Color.TRANSPARENT);
            bbg.setCornerRadius(dp(10));
            b.setBackground(bbg);
            b.setTextColor(sel ? INK
                    : Color.rgb(82, 101, 122));
            if (sel) {
                b.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
                b.setElevation(dp(2));
            }
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (i > 0) blp.leftMargin = dp(6);
            b.setLayoutParams(blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ledgerTab1247 = key;
                    render();
                }
            });
            tog.addView(b);
        }
        box.addView(tog);
        // v1318: 收支行从记忆本页绿卡收到账本页
        // （预览改后：本月支出/收入合在一行）。
        double[] mm1318 = monthMoney1318();
        TextView moneyLine = new TextView(this);
        moneyLine.setText("本月支出 ¥"
                + String.format(Locale.US, "%,.2f", mm1318[0])
                + " · 收入 ¥"
                + String.format(Locale.US, "%,.2f", mm1318[1])
                + "（分开记，只在 App 内看）");
        moneyLine.setTextSize(12.5f);
        moneyLine.setTextColor(SUB);
        moneyLine.setPadding(0, dp(2), 0, dp(8));
        box.addView(moneyLine);
        // v1364: 待确认的账（AI 没定下来的先放这
        // 里，点一下再进账；不算进本月金额。旧的垃
        // 圾店名条目也在这里列出来等他确认了再改）。
        buildLedgerPending1364();
        boolean out = "out".equals(ledgerTab1247);
        java.util.List<MoneyLedger.Entry> rows = out
                ? MoneyLedger.expenses(this)
                : MoneyLedger.incomes(this);
        // v1248: 两维筛——默认按渠道筛、用途作二级
        // 筛；合计与列表都按筛后算。
        TextView chLab = new TextView(this);
        chLab.setText("按渠道筛");
        chLab.setTextSize(12.5f);
        chLab.setTextColor(SUB);
        chLab.setPadding(0, dp(2), 0, dp(6));
        box.addView(chLab);
        ledgerFilterRow1247(true, out);
        TextView puLab = new TextView(this);
        puLab.setText(out ? "按用途筛（二级）"
                : "按类型筛（二级）");
        puLab.setTextSize(12.5f);
        puLab.setTextColor(SUB);
        puLab.setPadding(0, dp(2), 0, dp(6));
        box.addView(puLab);
        ledgerFilterRow1247(false, out);
        // v1248: 筛后列表（渠道 + 用途/类型 + 搜索
        // 词三者都过才留）；合计按筛后算。
        java.util.List<MoneyLedger.Entry> shown1248 =
                new ArrayList<>();
        for (MoneyLedger.Entry e : rows) {
            String q = memQuery1247 == null ? ""
                    : memQuery1247.trim();
            if (!q.isEmpty()
                    && !(e.shop + e.src).contains(q)) {
                continue;
            }
            String[] dims = ledgerDims1247(e, out);
            if (!"全部".equals(ledgerChannel1247)
                    && !ledgerChannel1247.equals(dims[0])) {
                continue;
            }
            if (!"全部".equals(ledgerPurpose1247)
                    && !ledgerPurpose1247.equals(dims[1])) {
                continue;
            }
            shown1248.add(e);
        }
        Calendar now = Calendar.getInstance();
        int y = now.get(Calendar.YEAR);
        int mo = now.get(Calendar.MONTH);
        double monthTotal = 0;
        for (MoneyLedger.Entry e : shown1248) {
            if (e.ts > 0) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(e.ts);
                if (c.get(Calendar.YEAR) == y
                        && c.get(Calendar.MONTH) == mo) {
                    monthTotal += e.amount;
                }
            }
        }
        LinearLayout total = entryShell1247();
        TextView small = new TextView(this);
        small.setText(out ? "本月支出" : "本月收入");
        small.setTextSize(12.5f);
        small.setTextColor(SUB);
        total.addView(small);
        TextView big = new TextView(this);
        big.setText("¥" + String.format(Locale.US, "%,.2f",
                monthTotal));
        big.setTextSize(28);
        big.setTextColor(INK);
        big.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        big.setPadding(0, dp(2), 0, 0);
        total.addView(big);
        box.addView(total);
        int shown = 0;
        for (int i = shown1248.size() - 1; i >= 0; i--) {
            MoneyLedger.Entry e = shown1248.get(i);
            LinearLayout card = entryShell1247();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(e.shop);
            t.setTextSize(16.5f);
            t.setTextColor(INK);
            t.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            top.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView amt = new TextView(this);
            amt.setText((out ? "−¥" : "+¥") + e.amountText);
            amt.setTextSize(17);
            amt.setTextColor(out ? TAG_RED : TEAL_D);
            amt.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            top.addView(amt);
            card.addView(top);
            String link = ledgerLink1247(e, out);
            String[] dims = ledgerDims1247(e, out);
            String dimText = " · " + dims[0] + " · "
                    + dims[1]
                    + (dims[2].isEmpty() ? ""
                            : " · " + dims[2]);
            TextView src = new TextView(this);
            src.setText("来源 " + (e.src == null
                    || e.src.isEmpty() ? "美团外卖付款通知"
                    : e.src)
                    + (e.date == null || e.date.isEmpty()
                            ? "" : " · " + e.date)
                    + dimText
                    + (link.isEmpty() ? "" : " · " + link));
            src.setTextSize(12);
            src.setTextColor(MUTED);
            src.setPadding(0, dp(7), 0, 0);
            card.addView(src);
            box.addView(card);
            shown++;
        }
        LinearLayout note = noteCard1247();
        TextView nt = new TextView(this);
        nt.setText("金额只出现在这里。习惯条目不带钱；"
                + "退款挂钩原支出，不把原记录冲掉。");
        nt.setTextSize(13);
        nt.setTextColor(NOTE_FG);
        note.addView(nt);
        box.addView(note);
        LinearLayout weekly = buildWeeklyCard1247();
        if (weekly != null) box.addView(weekly);
    }

    /** v1364: 待确认的账——两部分：① AI 核验完说不
     * 清的（商家/付款平台原文里没有、或 AI 没回），
     * 点“确认记账”才进账（不算进本月金额，直到确
     * 认）；② 已在账本里的旧垃圾店名条目（“已扣
     * 费”“点击领取”这类），点一行改店名，不自动
     * 改、也不删。两部分都空时什么都不画。 */
    private void buildLedgerPending1364() {
        java.util.List<JSONObject> pending =
                LedgerVerify.pendingItems(this);
        java.util.List<MoneyLedger.Entry> garbageExp =
                new ArrayList<>();
        java.util.List<MoneyLedger.Entry> garbageInc =
                new ArrayList<>();
        for (MoneyLedger.Entry e
                : MoneyLedger.expenses(this)) {
            // v1366: 平台名占位不是垃圾店名，不列进
            // 来改（“美团”是按规则填的，不是错）。
            if (!e.shopPlaceholder
                    && LedgerNotify.isGarbageShop(e.shop)) {
                garbageExp.add(e);
            }
        }
        for (MoneyLedger.Entry e
                : MoneyLedger.incomes(this)) {
            // v1366: 平台名占位不是垃圾店名，不列进
            // 来改（“美团”是按规则填的，不是错）。
            if (!e.shopPlaceholder
                    && LedgerNotify.isGarbageShop(e.shop)) {
                garbageInc.add(e);
            }
        }
        if (pending.isEmpty() && garbageExp.isEmpty()
                && garbageInc.isEmpty()) return;
        TextView head = new TextView(this);
        head.setText("待确认的账");
        head.setTextSize(15);
        head.setTextColor(INK);
        head.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        head.setPadding(0, dp(4), 0, dp(2));
        box.addView(head);
        TextView sub = new TextView(this);
        sub.setText("AI 没定下来的先放这里，点一下再"
                + "进账；不算进本月金额。");
        sub.setTextSize(12);
        sub.setTextColor(MUTED);
        sub.setPadding(0, 0, 0, dp(8));
        box.addView(sub);
        for (int i = pending.size() - 1; i >= 0; i--) {
            final JSONObject o = pending.get(i);
            final String id = o.optString("id", "");
            final boolean exp = o.optInt("kind",
                    LedgerNotify.KIND_EXPENSE)
                    == LedgerNotify.KIND_EXPENSE;
            final boolean refund = o.optBoolean("refund",
                    false);
            String shop = o.optString("shop", "");
            final double amt = o.optDouble("amount", 0);
            LinearLayout card = entryShell1247();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(shop.isEmpty() ? "商家未确认" : shop);
            t.setTextSize(16.5f);
            t.setTextColor(INK);
            t.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            top.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView amtV = new TextView(this);
            amtV.setText((exp ? "−¥" : "+¥")
                    + String.format(Locale.US, "%,.2f",
                            amt));
            amtV.setTextSize(17);
            amtV.setTextColor(exp ? TAG_RED : TEAL_D);
            amtV.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            top.addView(amtV);
            card.addView(top);
            String reason = pendingReasonText1364(
                    o.optString("pendingReason", ""));
            String pay = LedgerNotify.payDisplay(
                    o.optString("pay", ""));
            TextView src = new TextView(this);
            src.setText("来源 " + o.optString("src", "")
                    + " · 付款平台 " + pay
                    + " · " + (exp
                            ? o.optString("category", "其他")
                            : (refund ? "退款" : "收入"))
                    + " · " + reason);
            src.setTextSize(12);
            src.setTextColor(MUTED);
            src.setPadding(0, dp(7), 0, dp(10));
            card.addView(src);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView ok = new TextView(this);
            ok.setText("确认记账");
            ok.setTextSize(14);
            ok.setTextColor(Color.WHITE);
            ok.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            ok.setGravity(Gravity.CENTER);
            ok.setPadding(dp(10), dp(9), dp(10), dp(9));
            GradientDrawable okBg = new GradientDrawable();
            okBg.setColor(TEAL_D);
            okBg.setCornerRadius(dp(10));
            ok.setBackground(okBg);
            ok.setOnClickListener(
                    new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmPendingLedger1364(id);
                }
            });
            row.addView(ok, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView drop = new TextView(this);
            drop.setText("丢弃");
            drop.setTextSize(14);
            drop.setTextColor(INK);
            drop.setGravity(Gravity.CENTER);
            drop.setPadding(dp(10), dp(9), dp(10), dp(9));
            GradientDrawable drBg = new GradientDrawable();
            drBg.setColor(Color.WHITE);
            drBg.setCornerRadius(dp(10));
            drBg.setStroke(1, Color.rgb(223, 231, 240));
            drop.setBackground(drBg);
            LinearLayout.LayoutParams dlp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            dlp.leftMargin = dp(8);
            drop.setOnClickListener(
                    new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    LedgerVerify.removePending(
                            XinyuEnhActivity.this, id);
                    FileLog.i("LedgerNotify pending drop"
                            + " id=" + id);
                    render();
                }
            });
            row.addView(drop, dlp);
            card.addView(row);
            box.addView(card);
        }
        if (!garbageExp.isEmpty() || !garbageInc.isEmpty()) {
            TextView gLab = new TextView(this);
            gLab.setText("店名不对的老账（点一行改店名）");
            gLab.setTextSize(12.5f);
            gLab.setTextColor(SUB);
            gLab.setPadding(0, dp(6), 0, dp(6));
            box.addView(gLab);
            for (int i = garbageExp.size() - 1; i >= 0;
                    i--) {
                addGarbageCard1364(garbageExp.get(i), true);
            }
            for (int i = garbageInc.size() - 1; i >= 0;
                    i--) {
                addGarbageCard1364(garbageInc.get(i), false);
            }
        }
    }

    /** v1364: 一条旧垃圾店名卡片（点开改名弹层）。 */
    private void addGarbageCard1364(
            final MoneyLedger.Entry e, final boolean exp) {
        LinearLayout card = entryShell1247();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(e.shop.isEmpty() ? "（店名是空的）"
                : e.shop);
        t.setTextSize(16.5f);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        top.addView(t,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView amtV = new TextView(this);
        amtV.setText("¥" + e.amountText);
        amtV.setTextSize(17);
        amtV.setTextColor(INK);
        amtV.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        top.addView(amtV);
        card.addView(top);
        TextView src = new TextView(this);
        src.setText("来源 " + e.src
                + (e.date == null || e.date.isEmpty()
                        ? "" : " · " + e.date));
        src.setTextSize(12);
        src.setTextColor(MUTED);
        src.setPadding(0, dp(7), 0, 0);
        card.addView(src);
        card.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openFixShopSheet1364(e, exp);
            }
        });
        box.addView(card);
    }

    /** v1364: 待确认原因码翻成人话。 */
    private String pendingReasonText1364(String reason) {
        if ("ai-no-reply".equals(reason)) {
            return "AI 没回，等你确认";
        }
        if ("ai-bad-json".equals(reason)) {
            return "AI 回包看不懂，等你确认";
        }
        if ("shop-unknown".equals(reason)) {
            return "商家原文里没有";
        }
        if ("pay-unknown".equals(reason)) {
            return "付款平台原文里没有";
        }
        if (reason == null || reason.isEmpty()) {
            return "AI 没法确认";
        }
        return reason;
    }

    /** v1364: 待确认条目“确认记账”——取出后按核
     * 验流程记账（付款平台与分类用条目里已有的；
     * 收入类型退款记「退款」）；不管记没记上（完
     * 全相同那道守卫拦下的也算），都从待确认里
     * 拿掉，不留着反复确认。 */
    private void confirmPendingLedger1364(String id) {
        JSONObject o = LedgerVerify.takePending(this, id);
        if (o == null) {
            render();
            return;
        }
        double amt = o.optDouble("amount", 0);
        String shop = o.optString("shop", "");
        // v1366: 店名空着时按发通知的平台名填
        // （预览例 6：确认是付款后，店名写“微信支
        // 付”直接记，不拿 shopBad 里的按钮字当店
        // 名）。
        boolean shopPlaceholder = false;
        if (shop == null || shop.isEmpty()) {
            shop = LedgerNotify.platformNameOf(
                    o.optString("pkg", ""),
                    o.optString("label", ""),
                    o.optString("text", ""),
                    LedgerNotify.smsPackage);
            shopPlaceholder =
                    LedgerNotify.isPlaceholderShop(shop,
                            o.optString("pkg", ""),
                            o.optString("label", ""),
                            o.optString("text", ""),
                            LedgerNotify.smsPackage);
        }
        String pay = o.optString("pay", "");
        String channel = LedgerNotify.payDisplay(pay);
        String src = o.optString("src", "");
        long recTs = o.optLong("payTimeMs", -1);
        if (recTs <= 0) recTs = o.optLong("notifyTs", 0);
        int kind = o.optInt("kind",
                LedgerNotify.KIND_EXPENSE);
        boolean refund = o.optBoolean("refund", false);
        boolean ok;
        if (kind == LedgerNotify.KIND_EXPENSE) {
            String cat = o.optString("category", "其他");
            if (!LedgerNotify.isLedgerCategory(cat)) {
                cat = "其他";
            }
            ok = MoneyLedger.recordExpenseVerified(this,
                    amt, "¥" + amt, shop, recTs, src,
                    channel, cat, shopPlaceholder);
        } else {
            String type = refund ? "退款"
                    : MemorySub.deriveIncomeType(
                            o.optString("text", ""));
            ok = MoneyLedger.recordIncomeVerified(this,
                    amt, "¥" + amt, shop, recTs, src,
                    channel, type, shopPlaceholder);
        }
        FileLog.i("LedgerNotify pending confirm id=" + id
                + " recorded=" + ok + " amt=" + amt
                + " shop=" + shop);
        render();
    }

    /** v1364: 旧垃圾店名改名弹层（复用底部弹层）——
     * 输入框预填当前店名，保存后只改这一条的店
     * 名，金额/时间/来源不动。 */
    private void openFixShopSheet1364(
            final MoneyLedger.Entry e, final boolean exp) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(sheetLabel1247(
                "这条的店名不对，改成："));
        final EditText in = sheetInput1247("店名");
        in.setText(e.shop == null ? "" : e.shop);
        in.setSelection(in.getText().length());
        content.addView(in);
        final android.app.Dialog d =
                openSheet1247(content);
        content.addView(sheetActions1247(d, "保存店名",
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String ns = in.getText().toString().trim();
                if (ns.isEmpty()) return;
                boolean ok = MoneyLedger.updateShop(
                        XinyuEnhActivity.this, exp, e.ts,
                        e.amount, ns);
                FileLog.i("LedgerNotify fix-shop"
                        + " recorded=" + ok + " amt="
                        + e.amount + " shop=" + ns);
                d.dismiss();
                render();
            }
        }));
    }

    /** 账本行挂钩：支出行找标题里含店名的习惯；
     * 退款行挂钩原支出。不硬凑，没有就不写。 */
    private String ledgerLink1247(MoneyLedger.Entry e,
            boolean out) {
        if (!out) {
            String s = (e.shop == null ? "" : e.shop)
                    + (e.src == null ? "" : e.src);
            if (s.contains("退款")) {
                return "挂钩原支出，不冲掉原记录";
            }
            return "";
        }
        if (e.shop == null || e.shop.isEmpty()) return "";
        JSONObject mem = AiMemory.load(this);
        JSONArray habits = mem.optJSONArray("habits");
        if (habits == null) return "";
        for (int i = 0; i < habits.length(); i++) {
            JSONObject h = habits.optJSONObject(i);
            if (h == null) continue;
            String t = h.optString("text", "");
            if (!t.isEmpty() && t.contains(e.shop)) {
                return "挂钩习惯「" + t + "」";
            }
        }
        return "";
    }

    /** v1248: 账本行两维——已存字段优先，老条目
     * 缺字段时按规则现派生（渠道/用途/周期）。 */
    private String[] ledgerDims1247(MoneyLedger.Entry e,
            boolean out) {
        String ch = e.channel == null ? "" : e.channel;
        String pu = e.purpose == null ? "" : e.purpose;
        String pe = e.period == null ? "" : e.period;
        if (ch.isEmpty()) {
            ch = MemorySub.deriveExpenseChannel(e.src,
                    e.shop);
        }
        if (out) {
            if (pu.isEmpty()) {
                String hay = (e.shop == null ? "" : e.shop)
                        + " " + (e.amountText == null
                                ? "" : e.amountText);
                pu = MemorySub.deriveExpensePurpose(hay);
            }
            if (pe.isEmpty()) {
                String hay = (e.shop == null ? "" : e.shop)
                        + " " + (e.amountText == null
                                ? "" : e.amountText);
                pe = MemorySub.deriveExpensePeriod(hay);
            }
        } else {
            if (pu.isEmpty()) {
                String hay = (e.shop == null ? "" : e.shop)
                        + " " + (e.amountText == null
                                ? "" : e.amountText)
                        + " " + (e.src == null ? "" : e.src);
                pu = MemorySub.deriveIncomeType(hay);
            }
            pe = "";
        }
        return new String[]{ch, pu, pe};
    }

    /** v1248: 账本两维筛 chips 行（横滑）——渠道行
     * 与用途/类型行各一，点 chips 切筛后重渲染。 */
    private void ledgerFilterRow1247(final boolean isChannel,
            final boolean out) {
        String[] values;
        if (isChannel) {
            values = out
                    ? new String[]{"全部", "银行卡", "支付宝",
                            "微信"}
                    : new String[]{"全部", "银行卡", "微信",
                            "支付宝"};
        } else {
            values = out
                    ? new String[]{"全部", "餐饮", "出行",
                            "购物", "生活", "住房", "医疗",
                            "娱乐", "其他"}
                    : new String[]{"全部", "工资", "奖金",
                            "补贴", "报销", "退款", "转账进账",
                            "其他收入"};
        }
        String cur = isChannel ? ledgerChannel1247
                : ledgerPurpose1247;
        android.widget.HorizontalScrollView sv =
                new android.widget.HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (final String v : values) {
            TextView b = new TextView(this);
            b.setText(v);
            b.setTextSize(13);
            b.setPadding(dp(12), dp(7), dp(12), dp(7));
            boolean sel = v.equals(cur);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? INK : Color.WHITE);
            bg.setCornerRadius(dp(999));
            bg.setStroke(dp(1),
                    Color.rgb(229, 236, 243));
            b.setBackground(bg);
            b.setTextColor(sel ? Color.WHITE : SUB);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            lp.bottomMargin = dp(8);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v2) {
                    if (isChannel) {
                        ledgerChannel1247 = v;
                    } else {
                        ledgerPurpose1247 = v;
                    }
                    render();
                }
            });
            row.addView(b);
        }
        sv.addView(row);
        box.addView(sv);
    }

    /** v1246: 周结卡——读 weekly_speak.txt（周一
     * 昨日线生成，AI 版优先、否则规则版），只在
     * App 内展示；无内容不挂卡。v1247: 从页首移
     * 到账本页签最底部（预览账本合计卡写明“周结
     * 只在 App 内展示”，账本页签是预览里唯一提
     * 到周结的手机界面位置）。 */
    private LinearLayout buildWeeklyCard1247() {
        try {
            String text = PublicLedgerFile.get(
                    "weekly_speak.txt", "speakText", "");
            if (text == null || text.isEmpty()) {
                return null;
            }
            String dateStr = PublicLedgerFile.get(
                    "weekly_speak.txt", "dateStr", "");
            LinearLayout c = entryShell1247();
            LinearLayout.LayoutParams lp =
                    (LinearLayout.LayoutParams)
                            c.getLayoutParams();
            lp.topMargin = dp(10);
            c.setLayoutParams(lp);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView h = new TextView(this);
            h.setText("上周小结");
            h.setTextSize(16);
            h.setTextColor(INK);
            h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            head.addView(h, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            if (dateStr != null && !dateStr.isEmpty()) {
                TextView d = new TextView(this);
                d.setText(dateStr);
                d.setTextSize(12);
                d.setTextColor(MUTED);
                head.addView(d);
            }
            c.addView(head);
            TextView b = new TextView(this);
            b.setText(text);
            b.setTextSize(14);
            b.setTextColor(INK);
            b.setPadding(0, dp(6), 0, 0);
            c.addView(b);
            TextView n = new TextView(this);
            n.setText("每周一生成，只在 App 内展示，"
                    + "不上面板、不播报。");
            n.setTextSize(12);
            n.setTextColor(MUTED);
            n.setPadding(0, dp(6), 0, 0);
            c.addView(n);
            return c;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---------- 底部弹层：教它 / 改 / 删 ----------

    private android.app.Dialog openSheet1247(
            LinearLayout content) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadii(new float[]{dp(26), dp(26),
                dp(26), dp(26), 0, 0, 0, 0});
        content.setBackground(bg);
        content.setPadding(dp(20), dp(20), dp(20), dp(26));
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(content);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
        }
        d.setCanceledOnTouchOutside(true);
        d.show();
        return d;
    }

    private TextView sheetLabel1247(String text) {
        TextView l = new TextView(this);
        l.setText(text);
        l.setTextSize(13);
        l.setTextColor(INK);
        l.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        l.setPadding(0, dp(12), 0, dp(6));
        return l;
    }

    private EditText sheetInput1247(String hint) {
        EditText in = new EditText(this);
        in.setHint(hint);
        in.setTextSize(14);
        in.setTextColor(INK);
        in.setHintTextColor(MUTED);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(248, 250, 252));
        bg.setCornerRadius(dp(13));
        bg.setStroke(1, Color.rgb(223, 231, 240));
        in.setBackground(bg);
        in.setPadding(dp(12), dp(11), dp(12), dp(11));
        return in;
    }

    private LinearLayout sheetActions1247(
            final android.app.Dialog d, String saveText,
            View.OnClickListener save) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        row.setLayoutParams(lp);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setTextColor(INK);
        cancel.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(Color.WHITE);
        cbg.setCornerRadius(dp(14));
        cbg.setStroke(1, Color.rgb(223, 231, 240));
        cancel.setBackground(cbg);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        row.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sv = new TextView(this);
        sv.setText(saveText);
        sv.setTextSize(15);
        sv.setTextColor(Color.WHITE);
        sv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sv.setGravity(Gravity.CENTER);
        sv.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(TEAL);
        sbg.setCornerRadius(dp(14));
        sv.setBackground(sbg);
        sv.setOnClickListener(save);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1.4f);
        slp.leftMargin = dp(9);
        row.addView(sv, slp);
        return row;
    }

    private void teachSheet1247(final String personName) {
        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        TextView h = new TextView(this);
        h.setText("教它记一件事");
        h.setTextSize(20);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sheet.addView(h);
        TextView desc = new TextView(this);
        desc.setText("你亲手教的直接转正，来源标「你手动教的」。"
                + "标题写干净一句，不带金额；钱的事去账本记。");
        desc.setTextSize(13.5f);
        desc.setTextColor(SUB);
        desc.setPadding(0, dp(4), 0, 0);
        sheet.addView(desc);
        sheet.addView(sheetLabel1247("记什么"));
        final EditText titleIn = sheetInput1247(
                "如：不吃香菜 / 妈妈不吃辣");
        if (personName != null && !personName.isEmpty()) {
            titleIn.setText(personName + " · ");
            titleIn.setSelection(titleIn.getText().length());
        }
        sheet.addView(titleIn);
        sheet.addView(sheetLabel1247("归哪一类"));
        final String[] teachCat = {
                personName != null ? "person" : "daily"};
        final String[][] pickDefs = {{"person", "按人"},
                {"habit", "习惯"}, {"place", "位置"},
                {"daily", "日常"}, {"todo", "待办"}};
        final LinearLayout picks = new LinearLayout(this);
        picks.setOrientation(LinearLayout.HORIZONTAL);
        final java.util.List<TextView> pickViews =
                new ArrayList<>();
        for (int i = 0; i < pickDefs.length; i++) {
            final String key = pickDefs[i][0];
            TextView b = new TextView(this);
            b.setText(pickDefs[i][1]);
            b.setTextSize(13);
            b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams blp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = dp(7);
            blp.topMargin = dp(4);
            b.setLayoutParams(blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    teachCat[0] = key;
                    refreshPicks1247(pickDefs, pickViews,
                            teachCat[0]);
                }
            });
            picks.addView(b);
            pickViews.add(b);
        }
        refreshPicks1247(pickDefs, pickViews, teachCat[0]);
        sheet.addView(picks);
        sheet.addView(sheetLabel1247("补充（可不填）"));
        final EditText detailIn = sheetInput1247(
                "如：点外卖时提醒备注");
        detailIn.setMinLines(2);
        sheet.addView(detailIn);
        final android.app.Dialog d = openSheet1247(sheet);
        sheet.addView(sheetActions1247(d, "记下",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String title = titleIn.getText()
                                .toString().trim();
                        if (title.isEmpty()) {
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "先写要记什么",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (title.matches(
                                ".*([0-9]+(\\.[0-9]+)?\\s*元"
                                        + "|¥|￥).*")) {
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "标题不带金额，钱去账本记",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String detail = detailIn.getText()
                                .toString().trim();
                        saveTeach1247(title, detail,
                                teachCat[0]);
                        d.dismiss();
                    }
                }));
    }

    private void refreshPicks1247(String[][] defs,
            java.util.List<TextView> views, String sel) {
        for (int i = 0; i < views.size(); i++) {
            TextView b = views.get(i);
            boolean on = defs[i][0].equals(sel);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(on ? TEAL : Color.WHITE);
            bg.setCornerRadius(dp(999));
            if (!on) {
                bg.setStroke(1,
                        Color.rgb(223, 231, 240));
            }
            b.setBackground(bg);
            b.setTextColor(on ? Color.WHITE : INK);
        }
    }

    private void saveTeach1247(String title, String detail,
            String cat) {
        if ("todo".equals(cat)) {
            XinyuPeopleTodo.Todo todo =
                    XinyuPeopleTodo.addTodo(this, title, 0,
                            "手动添加",
                            detail.isEmpty() ? title : detail,
                            "", true);
            if (todo == null) {
                Toast.makeText(this,
                        "这条没加进去（像广告/闲话或说过不是待办）",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            MorningReceiver.notifyTodoChanged(this);
            memTab = "todo";
            Toast.makeText(this, "记下了，已转正",
                    Toast.LENGTH_SHORT).show();
            render();
            return;
        }
        String group = catGroup1247(cat);
        try {
            JSONObject m = AiMemory.load(this);
            JSONArray a = m.optJSONArray(group);
            if (a == null) {
                a = new JSONArray();
                m.put(group, a);
            }
            JSONObject e = new JSONObject();
            e.put("text", title);
            e.put("since", new SimpleDateFormat("yyyy-MM-dd",
                    Locale.US).format(new Date()));
            if (!detail.isEmpty()) {
                e.put("detail", detail);
            }
            JSONArray b = new JSONArray();
            b.put(e);
            for (int i = 0; i < a.length(); i++) {
                b.put(a.optJSONObject(i));
            }
            m.put(group, b);
            AiMemory.save(this, m);
            XinyuEnh.markTaught(this, group, title);
            // v1316: 亲手教的也记统一组（按内容派生，
            // 人/待办组不记——统一组由存储组定）。
            String ug = XinyuEnh.unifiedGroupOf(this,
                    group, title);
            if (XinyuEnh.isValidUgroup(ug)) {
                XinyuEnh.setUgroup(this, group, title, ug);
            }
            memTab = "all";
            memCat1247 = "all";
            Toast.makeText(this, "记下了，已转正",
                    Toast.LENGTH_SHORT).show();
            render();
        } catch (Throwable ignored) {
        }
    }

    private void editSheet1247(final MemCard1247 mc) {
        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        TextView h = new TextView(this);
        h.setText("改这条");
        h.setTextSize(20);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sheet.addView(h);
        TextView desc = new TextView(this);
        desc.setText("改完记一笔矫正痕迹，学错的不会再学回来。"
                + "来源保留原来的，不改出处。");
        desc.setTextSize(13.5f);
        desc.setTextColor(SUB);
        desc.setPadding(0, dp(4), 0, 0);
        sheet.addView(desc);
        sheet.addView(sheetLabel1247("标题"));
        final EditText titleIn = sheetInput1247("");
        titleIn.setText(mc.title);
        titleIn.setSelection(mc.title.length());
        sheet.addView(titleIn);
        sheet.addView(sheetLabel1247("副行"));
        final EditText detailIn = sheetInput1247("");
        String curDetail = mc.todo != null
                ? XinyuPeopleTodo.dueLabel(mc.todo.dueAt)
                : mc.detail;
        detailIn.setText(curDetail);
        sheet.addView(detailIn);
        TextView ro = new TextView(this);
        ro.setText("来源 " + mc.source
                + (mc.since == null || mc.since.isEmpty()
                        ? "" : " · " + mc.since)
                + " · " + catLabel1247(mc.cat));
        ro.setTextSize(13);
        ro.setTextColor(SUB);
        ro.setPadding(0, dp(12), 0, 0);
        sheet.addView(ro);
        final android.app.Dialog d = openSheet1247(sheet);
        sheet.addView(sheetActions1247(d, "保存矫正",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nt = titleIn.getText()
                                .toString().trim();
                        if (nt.isEmpty()) {
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "标题不能为空",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String nd = detailIn.getText()
                                .toString().trim();
                        saveEdit1247(mc, nt, nd);
                        d.dismiss();
                    }
                }));
    }

    private void saveEdit1247(MemCard1247 mc,
            String newTitle, String newDetail) {
        if (mc.todo != null) {
            XinyuPeopleTodo.Todo t = mc.todo;
            if (!newTitle.equals(t.title)) {
                XinyuPeopleTodo.renameTodo(this, t.id,
                        newTitle);
            }
            long due = XinyuPeopleTodo.parseDue(newDetail,
                    System.currentTimeMillis());
            if (due > 0 && due != t.dueAt) {
                XinyuPeopleTodo.reschedule(this, t.id, due);
            }
            MorningReceiver.notifyTodoChanged(this);
            Toast.makeText(this, "已矫正，痕迹留下了",
                    Toast.LENGTH_SHORT).show();
            render();
            return;
        }
        if (mc.me == null) return;
        MemEntry me = mc.me;
        try {
            int idx = findMemIndex1247(me.group, me.text);
            if (idx < 0) return;
            JSONObject m = AiMemory.load(this);
            JSONArray a = m.optJSONArray(me.group);
            JSONObject e = a.optJSONObject(idx);
            if (e == null) return;
            String oldText = me.text;
            if (!newTitle.equals(oldText)) {
                e.put("text", newTitle);
                XinyuEnh.renameMem(this, me.group, oldText,
                        newTitle);
            }
            if (!newDetail.isEmpty()
                    && !newDetail.equals(mc.detail)) {
                e.put("detail", newDetail);
            } else if (newDetail.isEmpty()
                    && me.detail != null
                    && !me.detail.isEmpty()) {
                e.remove("detail");
            }
            AiMemory.save(this, m);
            if (newTitle.equals(oldText)) {
                XinyuEnh.markCorrected(this, me.group,
                        oldText);
            }
            XinyuEnh.noteCorrection(this, me.group, oldText,
                    newTitle, "你亲手改的");
            XinyuEnh.deleteMemMark(this, me.group, oldText);
            Toast.makeText(this, "已矫正，痕迹留下了",
                    Toast.LENGTH_SHORT).show();
            render();
        } catch (Throwable ignored) {
        }
    }

    private void deleteSheet1247(final MemCard1247 mc) {
        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        TextView h = new TextView(this);
        h.setText("删掉这条？");
        h.setTextSize(20);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sheet.addView(h);
        TextView desc = new TextView(this);
        desc.setText("「" + mc.title + "」\n"
                + "条目不会自动删，只有你手动删才删。"
                + "删掉后它不会再学回来。");
        desc.setTextSize(13.5f);
        desc.setTextColor(SUB);
        desc.setPadding(0, dp(4), 0, 0);
        desc.setLineSpacing(0, 1.5f);
        sheet.addView(desc);
        final android.app.Dialog d = openSheet1247(sheet);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        row.setLayoutParams(lp);
        TextView keep = new TextView(this);
        keep.setText("留着");
        keep.setTextSize(15);
        keep.setTextColor(INK);
        keep.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        keep.setGravity(Gravity.CENTER);
        keep.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable kbg = new GradientDrawable();
        kbg.setColor(Color.WHITE);
        kbg.setCornerRadius(dp(14));
        kbg.setStroke(1, Color.rgb(223, 231, 240));
        keep.setBackground(kbg);
        keep.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        row.addView(keep, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView del = new TextView(this);
        del.setText("确认删除");
        del.setTextSize(15);
        del.setTextColor(Color.WHITE);
        del.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        del.setGravity(Gravity.CENTER);
        del.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable dbg = new GradientDrawable();
        dbg.setColor(TAG_RED);
        dbg.setCornerRadius(dp(14));
        del.setBackground(dbg);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mc.todo != null) {
                    XinyuPeopleTodo.delete(
                            XinyuEnhActivity.this,
                            mc.todo.id);
                    MorningReceiver.notifyTodoChanged(
                            XinyuEnhActivity.this);
                } else if (mc.me != null) {
                    removeMemEntry1247(mc.me.group,
                            mc.me.text);
                    XinyuEnh.deleteMemMark(
                            XinyuEnhActivity.this,
                            mc.me.group, mc.me.text);
                }
                Toast.makeText(XinyuEnhActivity.this,
                        "已手动删除，不会再学回来",
                        Toast.LENGTH_SHORT).show();
                d.dismiss();
                render();
            }
        });
        LinearLayout.LayoutParams dlp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1.4f);
        dlp.leftMargin = dp(9);
        row.addView(del, dlp);
        sheet.addView(row);
    }
    private void teachDialog() {
        // v1323: 教入口改八组——选项就是记忆本八组，
        // 顺序与 XinyuEnh.UNIFIED_GROUPS 一致。人走
        // 教人表单，待办进 pending，其余进 habits 并
        // 记 ugroup，展示立刻落在所选组，不等重分。
        final String[] opts = XinyuEnh.UNIFIED_GROUPS;
        new AlertDialog.Builder(this)
                .setTitle("教它记住")
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if ("人".equals(opts[which])) {
                            final EditText name = new EditText(
                                    XinyuEnhActivity.this);
                            name.setHint("名字，比如：陈工");
                            final EditText rel = new EditText(
                                    XinyuEnhActivity.this);
                            rel.setHint("关系，比如：同事");
                            LinearLayout form = new LinearLayout(
                                    XinyuEnhActivity.this);
                            form.setOrientation(LinearLayout.VERTICAL);
                            form.setPadding(dp(20), dp(8), dp(20), 0);
                            form.addView(name);
                            form.addView(rel);
                            new AlertDialog.Builder(
                                    XinyuEnhActivity.this)
                                    .setTitle("谁是谁")
                                    .setView(form)
                                    .setNegativeButton("取消", null)
                                    .setPositiveButton("记住",
                                            new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(
                                                        DialogInterface dd,
                                                        int w) {
                                                    XinyuPeopleTodo.teachPerson(
                                                            XinyuEnhActivity.this,
                                                            name.getText()
                                                                    .toString(),
                                                            rel.getText()
                                                                    .toString());
                                                    Toast.makeText(
                                                            XinyuEnhActivity.this,
                                                            "记下了，立刻转正",
                                                            Toast.LENGTH_SHORT)
                                                            .show();
                                                    render();
                                                }
                                            }).show();
                        } else if ("待办".equals(opts[which])) {
                            teachThingDialog("pending", "待办");
                        } else {
                            teachThingDialog("habits",
                                    opts[which]);
                        }
                    }
                }).show();
    }

    private void teachThingDialog(final String group,
            final String ugroup) {
        final EditText input = new EditText(this);
        input.setHint("pending".equals(group)
                ? "比如：周五要交周报" : "比如：下雨天提醒我带伞");
        new AlertDialog.Builder(this)
                .setTitle("pending".equals(group)
                        ? "教它一件待办" : "教它一个习惯")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("记住",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                String t = input.getText().toString().trim();
                                if (t.isEmpty()) return;
                                try {
                                    JSONObject m = AiMemory.load(
                                            XinyuEnhActivity.this);
                                    JSONArray a = m.optJSONArray(group);
                                    if (a == null) {
                                        a = new JSONArray();
                                        m.put(group, a);
                                    }
                                    JSONObject e = new JSONObject();
                                    e.put("text", t);
                                    e.put("since", new SimpleDateFormat(
                                            "yyyy-MM-dd", Locale.US)
                                            .format(new Date()));
                                    a.put(e);
                                    AiMemory.save(
                                            XinyuEnhActivity.this, m);
                                    XinyuEnh.markTaught(
                                            XinyuEnhActivity.this,
                                            group, t);
                                    // v1323: 所选组同时记进
                                    // 元数据 ugroup——展示分
                                    // 组读的就是它，教完立
                                    // 刻落在所选组，不等重分。
                                    if (ugroup != null
                                            && XinyuEnh
                                                    .isValidUgroup(
                                                            ugroup)) {
                                        XinyuEnh.setUgroup(
                                                XinyuEnhActivity.this,
                                                group, t, ugroup);
                                    }
                                    Toast.makeText(
                                            XinyuEnhActivity.this,
                                            "记下了，立刻转正",
                                            Toast.LENGTH_SHORT).show();
                                    render();
                                } catch (Throwable ignored) {
                                }
                            }
                        }).show();
    }

    private void buildTeachPage() {
        header("心语 · 教它记住", null);
        LinearLayout c = card();
        tv(c, "教它一条", 15, INK, true);
        TextView s = tv(c,
                "写进去立刻转正。教人会更新同一个人，不重复记；验证码、票证不进记忆。",
                13, SUB, false);
        s.setPadding(0, dp(4), 0, dp(8));
        TextView open = actionBtn("开始教 ›", TEAL_D);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                teachDialog();
            }
        });
        c.addView(open);
    }

    private void buildCorrectionsPage() {
        header("心语 · 矫正记录", null);
        List<String[]> corr = correctionRows();
        LinearLayout c = card();
        tv(c, "矫正记录", 15, INK, true);
        if (corr.isEmpty()) {
            TextView e = tv(c,
                    "还没有矫正过——学错了被新证据推翻时，旧条目会在这里留痕，不偷偷改。学错的不会再学回来。",
                    13, SUB, false);
            e.setPadding(0, dp(8), 0, 0);
        }
        for (String[] r : corr) {
            c.addView(hairline());
            TextView old = new TextView(this);
            old.setText(r[0]);
            old.setTextSize(14);
            old.setTextColor(MUTED);
            old.setPaintFlags(old.getPaintFlags()
                    | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            c.addView(old);
            tv(c, "→", 13, MUTED, false);
            tv(c, r[1], 14.5f, INK, true);
            TextView why = tv(c, r[2], 12, SUB, false);
            why.setPadding(0, dp(3), 0, 0);
        }
    }

    /** v1246: 账本页签——支出一本、收入一本，分开
     * 存（MoneyLedger：flymebobo_expense /
     * flymebobo_income），不跟习惯/记忆本其他条目
     * 混；每笔一行（店名或事/金额/来源/日期），头
     * 上给合计。收入账 v1246 暂无自动信号，先建
     * 空账备着。 */
    private void addTodoDialog() {
        final EditText input = new EditText(this);
        input.setHint("比如：明天下午三点给陈工回电");
        new AlertDialog.Builder(this)
                .setTitle("手动加待办")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("加进去",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                String t = input.getText().toString().trim();
                                if (t.isEmpty()) return;
                                XinyuPeopleTodo.Todo todo =
                                        XinyuPeopleTodo.addTodo(
                                                XinyuEnhActivity.this,
                                                t, 0, "手动添加", t, "",
                                                true);
                                Toast.makeText(
                                        XinyuEnhActivity.this,
                                        todo == null
                                                ? "这条没加进去（像广告/闲话或说过不是待办）"
                                                : "加进待办了",
                                        Toast.LENGTH_SHORT).show();
                                render();
                            }
                        }).show();
    }

    private void rescheduleDialog(
            final XinyuPeopleTodo.Todo t) {
        final String[] opts = {"今晚", "明早", "明天", "明天下午",
                "后天", "周末", "自己选…"};
        new AlertDialog.Builder(this)
                .setTitle("改到什么时候")
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == opts.length - 1) {
                            final EditText input = new EditText(
                                    XinyuEnhActivity.this);
                            input.setHint("比如：5月20日 15:00 / 明天上午9点");
                            new AlertDialog.Builder(
                                    XinyuEnhActivity.this)
                                    .setTitle("自己选")
                                    .setView(input)
                                    .setNegativeButton("取消", null)
                                    .setPositiveButton("改期",
                                            new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(
                                                        DialogInterface dd,
                                                        int w) {
                                                    long due =
                                                            XinyuPeopleTodo.parseDue(
                                                                    input.getText()
                                                                            .toString(),
                                                                    System.currentTimeMillis());
                                                    if (due > 0) {
                                                        XinyuPeopleTodo.reschedule(
                                                                XinyuEnhActivity.this,
                                                                t.id, due);
                                                    } else {
                                                        Toast.makeText(
                                                                XinyuEnhActivity.this,
                                                                "没认出时间，换个说法试试",
                                                                Toast.LENGTH_SHORT)
                                                                .show();
                                                    }
                                                    render();
                                                }
                                            }).show();
                            return;
                        }
                        Calendar c = Calendar.getInstance();
                        switch (which) {
                            case 0:
                                c.set(Calendar.HOUR_OF_DAY, 20);
                                break;
                            case 1:
                                c.add(Calendar.DAY_OF_YEAR, 1);
                                c.set(Calendar.HOUR_OF_DAY, 9);
                                break;
                            case 2:
                                c.add(Calendar.DAY_OF_YEAR, 1);
                                c.set(Calendar.HOUR_OF_DAY, 9);
                                break;
                            case 3:
                                c.add(Calendar.DAY_OF_YEAR, 1);
                                c.set(Calendar.HOUR_OF_DAY, 15);
                                break;
                            case 4:
                                c.add(Calendar.DAY_OF_YEAR, 2);
                                c.set(Calendar.HOUR_OF_DAY, 9);
                                break;
                            default:
                                int dow = c.get(Calendar.DAY_OF_WEEK);
                                int add = (Calendar.SATURDAY - dow + 7) % 7;
                                if (add == 0) add = 7;
                                c.add(Calendar.DAY_OF_YEAR, add);
                                c.set(Calendar.HOUR_OF_DAY, 9);
                                break;
                        }
                        c.set(Calendar.MINUTE, 0);
                        c.set(Calendar.SECOND, 0);
                        if (c.getTimeInMillis()
                                <= System.currentTimeMillis()) {
                            c.add(Calendar.DAY_OF_YEAR, 1);
                        }
                        XinyuPeopleTodo.reschedule(
                                XinyuEnhActivity.this, t.id,
                                c.getTimeInMillis());
                        render();
                    }
                }).show();
    }

    // ---------- v1221 记忆本一层平铺 ----------
    private JSONArray freqPlaces1221(SharedPreferences p) {
        try {
            return new JSONArray(p.getString("manualFreqPlaces", "[]"));
        } catch (Throwable t) { return new JSONArray(); }
    }

    private void addFreqPlaceDialog1221() {
        final EditText input = new EditText(this);
        input.setHint("比如：菜市场 / 健身房");
        new AlertDialog.Builder(this)
                .setTitle("登记常去地")
                .setMessage("只记地名，不传坐标。")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("记住", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String name = input.getText().toString().trim();
                        if (name.isEmpty()) return;
                        try {
                            SharedPreferences p = getSharedPreferences(
                                    "flymebobo_places", MODE_PRIVATE);
                            JSONArray a = freqPlaces1221(p);
                            for (int i = 0; i < a.length(); i++) {
                                JSONObject o = a.optJSONObject(i);
                                if (o != null && name.equals(o.optString("name"))) {
                                    Toast.makeText(XinyuEnhActivity.this,
                                            "已经记过了", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                            }
                            JSONObject o = new JSONObject();
                            o.put("name", name);
                            o.put("ts", System.currentTimeMillis());
                            a.put(o);
                            p.edit().putString("manualFreqPlaces",
                                    a.toString()).apply();
                            JSONObject m = AiMemory.load(XinyuEnhActivity.this);
                            JSONArray places = m.optJSONArray("places");
                            if (places == null) {
                                places = new JSONArray();
                                m.put("places", places);
                            }
                            String text = "常去地：" + name + "（手动登记）";
                            JSONObject e = new JSONObject();
                            e.put("text", text);
                            e.put("since", new SimpleDateFormat(
                                    "yyyy-MM-dd", Locale.US).format(new Date()));
                            places.put(e);
                            AiMemory.save(XinyuEnhActivity.this, m);
                            XinyuEnh.markTaught(XinyuEnhActivity.this,
                                    "places", text);
                            Toast.makeText(XinyuEnhActivity.this,
                                    "记下了", Toast.LENGTH_SHORT).show();
                            render();
                        } catch (Throwable ignored) {}
                    }
                }).show();
    }

    private void deleteFreqPlace1221(int idx, String name) {
        try {
            SharedPreferences p = getSharedPreferences(
                    "flymebobo_places", MODE_PRIVATE);
            JSONArray a = freqPlaces1221(p);
            if (idx >= 0 && idx < a.length()) a.remove(idx);
            p.edit().putString("manualFreqPlaces", a.toString()).apply();
            JSONObject m = AiMemory.load(this);
            JSONArray places = m.optJSONArray("places");
            if (places != null) {
                String text = "常去地：" + name + "（手动登记）";
                for (int i = places.length() - 1; i >= 0; i--) {
                    JSONObject e = places.optJSONObject(i);
                    if (e != null && text.equals(e.optString("text"))) {
                        places.remove(i);
                    }
                }
                AiMemory.save(this, m);
            }
            render();
        } catch (Throwable ignored) {}
    }

    /** v1221: 家/公司锚点「设定」——点一下当场登
     * 记。v1251: 收进 PlaceRegister 共用 helper
     * （与 MainActivity 地址行、MemoryActivity 设
     * 家/设工作同一份）；旧 homeHint1221 /
     * workHint1221 / settingHome1221 /
     * settingWork1221 四个字段是死反馈（只写不
     * 读），一并删掉——结果改用 Toast 回一句，
     * 锚点卡随后 render() 重读。 */
    private void onSetPlace1221(final String prefix) {
        PlaceRegister.register(this, prefix,
                new PlaceRegister.Callback() {
                    @Override public void onSetting() {
                    }

                    @Override public void onNeedPermission(
                            String hint) {
                        android.widget.Toast.makeText(
                                XinyuEnhActivity.this, hint,
                                android.widget.Toast.LENGTH_LONG)
                                .show();
                    }

                    @Override public void onDone(int code,
                            MorningReceiver.HomeHere out,
                            int[] reg, String hint) {
                        android.widget.Toast.makeText(
                                XinyuEnhActivity.this, hint,
                                android.widget.Toast.LENGTH_LONG)
                                .show();
                        render();
                    }
                });
    }

    private TextView actionBtn(String text, int color) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13.5f);
        b.setTextColor(color);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setPadding(dp(10), dp(6), dp(2), dp(6));
        return b;
    }

    /** 矫正留痕合并两账：本账 memCorrections +
     * 既有 flymebobo_places/xinyuCorrections（学习
     * 结论矫正，只读展示）。[from,to,when+why] */
    private List<String[]> correctionRows() {
        List<Object[]> raw = new ArrayList<>();
        JSONArray a = XinyuEnh.corrections(this);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) {
                raw.add(new Object[]{o.optLong("ts"),
                        o.optString("from"),
                        o.optString("to"),
                        o.optString("why")});
            }
        }
        try {
            SharedPreferences p = getSharedPreferences(
                    "flymebobo_places", MODE_PRIVATE);
            JSONArray b = new JSONArray(p.getString(
                    "xinyuCorrections", "[]"));
            for (int i = 0; i < b.length(); i++) {
                JSONObject o = b.optJSONObject(i);
                if (o != null) {
                    String label = o.optString("label");
                    raw.add(new Object[]{o.optLong("ts"),
                            (label.isEmpty() ? ""
                                    : label + "：")
                                    + o.optString("from"),
                            o.optString("to"),
                            o.optString("why")});
                }
            }
        } catch (Throwable ignored) {
        }
        java.util.Collections.sort(raw,
                new java.util.Comparator<Object[]>() {
                    @Override
                    public int compare(Object[] x,
                            Object[] y) {
                        return Long.compare(
                                (Long) y[0], (Long) x[0]);
                    }
                });
        List<String[]> out = new ArrayList<>();
        for (Object[] r : raw) {
            out.add(new String[]{(String) r[1],
                    (String) r[2],
                    fmtTime((Long) r[0]) + "矫正 · "
                            + r[3]});
        }
        return out;
    }


    // ---------- 02 开口时机 ----------

    private void buildTiming() {
        SharedPreferences places = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        int fired = MorningReceiver.xinyuFireCount(places);
        header("心语 · 开口时机", "只管时机，不管次数");
        LinearLayout c1 = card();
        tv(c1, "今日已开口", 13, SUB, false);
        TextView big = tv(c1, fired + " 次", 26, INK, true);
        big.setPadding(0, dp(4), 0, dp(6));
        TextView note = tv(c1,
                "只展示、不拦它。每日次数和冷却都取消了；主动提醒不限次数，限的是时机——免打扰、安静时段、游戏影视场景照常拦。",
                12, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);

        LinearLayout c3 = card();
        switchRow(c3, "安静时段",
                MorningReceiver.hhmm(
                        MorningReceiver.effectiveQuietStartMin(
                                this, places))
                        + " – "
                        + MorningReceiver.hhmm(
                                MorningReceiver.effectiveQuietEndMin(
                                        this, places))
                        + " 不主动开口，早上汇总",
                XinyuEnh.quietOn(this),
                new Runnable() {
                    @Override
                    public void run() {
                        XinyuEnh.setQuietOn(
                                XinyuEnhActivity.this,
                                !XinyuEnh.quietOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });

        // v1263: 安静开始/结束两行（安静时段开关行下
        // 面，照 MainActivity 睡点行样式）＋跟随说明。
        box.addView(buildQuietStartRow1263());
        box.addView(buildQuietEndRow1263());
        TextView quietNote = tv(box,
                "开始跟学到的睡点、结束跟学到的起床时间走（心语页「自动学习」开关管）；手动改了按手动的，点「清除」回自动学。",
                12, MUTED, false);
        quietNote.setPadding(dp(16), dp(8), dp(16), 0);


        LinearLayout charge = card();
        tv(charge, "充电提醒", 15, INK, true);
        TextView chargeNote = tv(charge,
                "归心语管、没有单独开关：心语总开关开着就提醒。低电量提醒充电，充到设定值提醒拔掉；免打扰、安静时段、游戏影视场景里先憋着。",
                12.5f, SUB, false);
        chargeNote.setPadding(0, dp(4), 0, dp(10));
        tv(charge, "低电量提醒", 13, SUB, true);
        charge.addView(thresholdChips(
                new int[]{10, 15, 20, 25, 30},
                XinyuPeopleTodo.batteryLowPct(this), true));
        TextView fullLabel = tv(charge, "充满提醒", 13, SUB, true);
        fullLabel.setPadding(0, dp(12), 0, 0);
        charge.addView(thresholdChips(
                new int[]{80, 90, 95, 100},
                XinyuPeopleTodo.batteryFullPct(this), false));

        List<String> blocks = speakBlocks(places);
        LinearLayout c4 = card();
        if (blocks.isEmpty()) {
            tv(c4, "现在可以开口", 16, TEAL_D, true);
            TextView r = tv(c4,
                    "没有抑制条件，有事就能说。游戏影视场景在面板侧把关，你在设置页时不在全屏场景里。",
                    13, SUB, false);
            r.setPadding(0, dp(4), 0, 0);
        } else {
            tv(c4, "现在先憋着", 16, AMBER, true);
            for (String b : blocks) {
                TextView r = tv(c4, "· " + b, 13, SUB, false);
                r.setPadding(0, dp(4), 0, 0);
            }
            TextView r = tv(c4,
                    "憋着不等于丢了：待办和充电提醒不会消失，拦截过去后还会提；闲话不逐条补弹。",
                    12, MUTED, false);
            r.setPadding(0, dp(8), 0, 0);
        }
    }

    /** v1263: 「安静开始」/「安静结束」行（开口时机
     * 组，安静时段开关行下面）——照 MainActivity 睡
     * 点行样式（白底圆角卡：标题 15 粗＋副文案 12.5
     * 灰＋「清除」小字＋来源徽标＋右端 ›）。点行弹
     * 时间选择器（24 小时制，初始值 = 当前生效值），
     * 选完记手动值；手动设过才现「清除」，点一下清
     * 空调回自动学（没学到之前回落 23:00/07:00 暂
     * 设）。改完调 render() 重建本页，安静时段行副
     * 文案与诊断行随之刷新。isStart = true 管开始，
     * false 管结束。 */
    private View buildQuietEdgeRow1263(final boolean isStart) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        row.setBackground(bg);
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(isStart ? "安静开始" : "安静结束");
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(t);
        TextView s2 = new TextView(this);
        s2.setTextSize(12.5f);
        s2.setTextColor(SUB);
        s2.setPadding(0, dp(2), dp(10), 0);
        col.addView(s2);
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = new TextView(this);
        clear.setText("清除");
        clear.setTextSize(12);
        clear.setTextColor(TEAL_D);
        clear.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        clear.setPadding(dp(8), dp(2), dp(8), dp(2));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isStart) {
                    QuietHoursFile.clearManualStart(
                            XinyuEnhActivity.this);
                } else {
                    QuietHoursFile.clearManualEnd(
                            XinyuEnhActivity.this);
                }
                render();
            }
        });
        row.addView(clear);
        TextView badge = new TextView(this);
        badge.setTextSize(11);
        badge.setTextColor(TEAL_D);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(Color.rgb(224, 243, 239));
        bbg.setCornerRadius(dp(999));
        badge.setBackground(bbg);
        row.addView(badge);
        TextView chev = new TextView(this);
        chev.setText(" ›");
        chev.setTextSize(18);
        chev.setTextColor(Color.rgb(138, 153, 169));
        row.addView(chev);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showQuietEdgePicker1263(isStart);
            }
        });
        // 副文案与徽标随值填。
        try {
            SharedPreferences places = getSharedPreferences(
                    "flymebobo_places", MODE_PRIVATE);
            int cur = isStart
                    ? MorningReceiver.effectiveQuietStartMin(
                            this, places)
                    : MorningReceiver.effectiveQuietEndMin(
                            this, places);
            int src = isStart
                    ? MorningReceiver.quietStartSource(
                            this, places)
                    : MorningReceiver.quietEndSource(
                            this, places);
            if (src == 1) {
                s2.setText("当前生效 "
                        + MorningReceiver.hhmm(cur)
                        + " · 手动设定");
                badge.setText("手动");
            } else if (src == 2) {
                s2.setText("当前生效 "
                        + MorningReceiver.hhmm(cur)
                        + (isStart ? " · 已更新为学到的睡点"
                                : " · 已更新为学到的起床时间"));
                badge.setText("已学到");
            } else {
                s2.setText("当前生效 "
                        + MorningReceiver.hhmm(cur)
                        + " · 暂设，未学到");
                badge.setText("暂设");
            }
            clear.setVisibility(src == 1 ? View.VISIBLE
                    : View.GONE);
        } catch (Throwable ignored) {
        }
        return row;
    }

    private View buildQuietStartRow1263() {
        return buildQuietEdgeRow1263(true);
    }

    private View buildQuietEndRow1263() {
        return buildQuietEdgeRow1263(false);
    }

    /** v1263: 安静开始/结束时间选择器（24 小时制）
     * ——初始值为当前生效值；选完记手动值、重建本
     * 页。 */
    private void showQuietEdgePicker1263(
            final boolean isStart) {
        try {
            SharedPreferences places = getSharedPreferences(
                    "flymebobo_places", MODE_PRIVATE);
            int cur = isStart
                    ? MorningReceiver.effectiveQuietStartMin(
                            this, places)
                    : MorningReceiver.effectiveQuietEndMin(
                            this, places);
            android.app.TimePickerDialog dlg =
                    new android.app.TimePickerDialog(this,
                            new android.app.TimePickerDialog
                                    .OnTimeSetListener() {
                                @Override
                                public void onTimeSet(
                                        android.widget.TimePicker
                                                v,
                                        int h, int m) {
                                    if (isStart) {
                                        QuietHoursFile
                                                .setManualStart(
                                                        XinyuEnhActivity.this,
                                                        h * 60 + m);
                                    } else {
                                        QuietHoursFile
                                                .setManualEnd(
                                                        XinyuEnhActivity.this,
                                                        h * 60 + m);
                                    }
                                    render();
                                }
                            }, cur / 60, cur % 60, true);
            dlg.setTitle(isStart ? "安静开始" : "安静结束");
            dlg.show();
        } catch (Throwable ignored) {
        }
    }

    /** v1261: 休息日（自主选择）——通勤提醒按这张
     * 表走，不走学习机制。休息日：那天不上班，通
     * 勤不提；调休工作日：那天上班，通勤照提（哪
     * 怕周末）。空表时只认周一至周五（与 v1260 一
     * 致）；同一天只能在一边，加进一边就从另一边
     * 拿掉（撞上休息优先）。两张表存独立键文件
     * flymebobo_restday。 */
    private void buildRestDay() {
        header("休息日",
                "通勤提醒按这张表走：休息日不提，调休工作日照提");
        LinearLayout c0 = card();
        tv(c0, "空表时只认周一至周五。法定节假日不用联网查：放假那天标进休息日，调休上班那天标进调休工作日。",
                12, MUTED, false);
        buildRestDayGroup("休息日",
                RestDayFile.restDays(this), true);
        buildRestDayGroup("调休工作日",
                RestDayFile.workDays(this), false);
    }

    private void buildRestDayGroup(String title,
            java.util.TreeSet<String> days,
            final boolean rest) {
        LinearLayout c = card();
        tv(c, title, 15, INK, true);
        if (days.isEmpty()) {
            TextView e = tv(c, rest ? "还没标休息日"
                    : "还没标调休工作日", 13, SUB, false);
            e.setPadding(0, dp(6), 0, dp(4));
        } else {
            int i = 0;
            for (final String day : days) {
                if (i > 0) {
                    c.addView(hairline());
                }
                i++;
                LinearLayout row =
                        new LinearLayout(this);
                row.setOrientation(
                        LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(7), 0, dp(7));
                TextView t = new TextView(this);
                t.setText(RestDayFile.labelOf(day));
                t.setTextSize(14);
                t.setTextColor(INK);
                row.addView(t,
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1f));
                TextView del = new TextView(this);
                del.setText("删除");
                del.setTextSize(13);
                del.setTextColor(Color.rgb(198, 60, 60));
                del.setPadding(dp(10), dp(4),
                        dp(10), dp(4));
                del.setOnClickListener(
                        new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (rest) {
                            RestDayFile.removeRestDay(
                                    XinyuEnhActivity.this,
                                    day);
                        } else {
                            RestDayFile.removeWorkDay(
                                    XinyuEnhActivity.this,
                                    day);
                        }
                        render();
                    }
                });
                row.addView(del);
                c.addView(row);
            }
        }
        TextView add = new TextView(this);
        add.setText("＋ 加日期");
        add.setTextSize(14);
        add.setTextColor(TEAL_D);
        add.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        add.setPadding(0, dp(8), 0, dp(2));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickRestDay(rest);
            }
        });
        c.addView(add);
    }

    private void pickRestDay(final boolean rest) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        new android.app.DatePickerDialog(this,
                new android.app.DatePickerDialog
                        .OnDateSetListener() {
                    @Override
                    public void onDateSet(
                            android.widget.DatePicker view,
                            int y, int m, int d) {
                        String day = String.format(
                                java.util.Locale.US,
                                "%04d-%02d-%02d",
                                y, m + 1, d);
                        if (rest) {
                            RestDayFile.addRestDay(
                                    XinyuEnhActivity.this,
                                    day);
                        } else {
                            RestDayFile.addWorkDay(
                                    XinyuEnhActivity.this,
                                    day);
                        }
                        render();
                    }
                },
                c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH),
                c.get(java.util.Calendar.DAY_OF_MONTH))
                .show();
    }

    private LinearLayout thresholdChips(final int[] values,
            int selected, final boolean low) {
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams chLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        chLp.topMargin = dp(8);
        chips.setLayoutParams(chLp);
        for (int i = 0; i < values.length; i++) {
            final int v = values[i];
            TextView chip = new TextView(this);
            chip.setText(v + "%");
            chip.setTextSize(13);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(4), dp(8), dp(4), dp(8));
            boolean sel = selected == v;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? INK : Color.TRANSPARENT);
            bg.setCornerRadius(dp(999));
            if (!sel) {
                bg.setStroke(Math.max(1, dp(1) / 2), HAIR);
            }
            chip.setBackground(bg);
            chip.setTextColor(sel ? Color.WHITE : SUB);
            if (sel) {
                chip.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            }
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(8);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    int lo = low ? v
                            : XinyuPeopleTodo.batteryLowPct(
                                    XinyuEnhActivity.this);
                    int full = low
                            ? XinyuPeopleTodo.batteryFullPct(
                                    XinyuEnhActivity.this) : v;
                    XinyuPeopleTodo.setBatteryThresholds(
                            XinyuEnhActivity.this, lo, full);
                    render();
                }
            });
            chips.addView(chip);
        }
        return chips;
    }

    /** 实时抑制原因（真查）：总闸/免打扰/安静时段。
     * v1207 次数与冷却整项取消，不再列。游戏影视
     * 场景判定在面板侧，设置页如实说明。 */
    private List<String> speakBlocks(
            SharedPreferences places) {
        List<String> out = new ArrayList<>();
        try {
            SharedPreferences f = getSharedPreferences(
                    "flymebobo_features", MODE_PRIVATE);
            if (!f.getBoolean("aiEnabled", true)) {
                out.add("AI 总开关是关的");
            } else if (!f.getBoolean("aiTodayLine", true)) {
                out.add("心语总闸是关的");
            }
            TempSilence.State st = TempSilence.readState(this);
            boolean dnd = st.active()
                    || TempSilence.isSystemDndOn(this);
            if (dnd) {
                out.add("免打扰开着（含系统免打扰联动）");
            }
            if (XinyuEnh.inQuietHours(this)) {
                // v1263: 安静时段自定义＋学习——诊断行
                // 显示生效起止，不再写死 23:00–07:00。
                out.add("正处在安静时段（"
                        + MorningReceiver.hhmm(
                                MorningReceiver
                                        .effectiveQuietStartMin(
                                                this, places))
                        + "–"
                        + MorningReceiver.hhmm(
                                MorningReceiver
                                        .effectiveQuietEndMin(
                                                this, places))
                        + "）");
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void switchRow(LinearLayout parent,
            String title, String sub, boolean on,
            final Runnable toggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(SUB);
            s.setPadding(0, dp(3), dp(12), 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        KaiSwitch sw = new KaiSwitch(this);
        sw.setOn(on);
        sw.setLayoutParams(new LinearLayout.LayoutParams(
                dp(46), dp(27)));
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle.run();
            }
        });
        parent.addView(row);
    }

    // ---------- 03 素材透明 ----------

    private void buildMaterial() {
        // v1259: 历史列表撤掉（wei 2026-12-15 02:20 纠正）——
        // 今日心语历史条目只留在反馈学习页，这里只剩
        // 联网新鲜事与面板问答卡。
        header("素材与联网", null);
        LinearLayout web = card();
        switchRow(web, "联网新鲜事",
                "默认关，你亲手开才搜新闻 / 新歌 / 新剧",
                XinyuEnh.webOn(this), new Runnable() {
                    @Override
                    public void run() {
                        XinyuEnh.setWebOn(
                                XinyuEnhActivity.this,
                                !XinyuEnh.webOn(
                                        XinyuEnhActivity.this));
                        render();
                    }
                });
        TextView note = tv(web,
                "默认不主动送：不开，心语只用本机素材（天气 / 日程 / 通知 / 记忆本 / 关系素材）；你亲手打开，下一条起才联网搜索。",
                12, MUTED, false);
        note.setPadding(0, dp(10), 0, 0);
        // v1262: 早上播报新闻段的类型多选（wei
        // 2026-12-15 04:21 定）——五类默认全选，只管
        // 早上播报里的新闻段；闲话线的新鲜事（新闻/
        // 新歌/影视三方向）不动。没选中的类型不取
        // （按选中类型分别查 Bing，省搜索次数）。
        TextView typeLabel = tv(web,
                "新闻类型（只管早上播报）",
                13, SUB, false);
        typeLabel.setPadding(0, dp(10), 0, dp(4));
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        final java.util.List<String> curTypes =
                XinyuEnh.newsTypes(this);
        for (int i = 0; i < XinyuEnh.NEWS_TYPES.length; i++) {
            final String type = XinyuEnh.NEWS_TYPES[i];
            TextView b = actionBtn(type,
                    curTypes.contains(type) ? TEAL_D : MUTED);
            if (curTypes.contains(type)) {
                b.setTypeface(
                        android.graphics.Typeface.DEFAULT,
                        android.graphics.Typeface.BOLD);
            }
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    java.util.HashSet<String> sel =
                            new java.util.HashSet<>(
                                    XinyuEnh.newsTypes(
                                            XinyuEnhActivity.this));
                    if (sel.contains(type)) {
                        sel.remove(type);
                    } else {
                        sel.add(type);
                    }
                    XinyuEnh.setNewsTypes(
                            XinyuEnhActivity.this, sel);
                    render();
                }
            });
            typeRow.addView(b);
        }
        web.addView(typeRow);
        // v1227: 面板问答卡每日上限（wei 定有问题
        // 就问、排队一张张问；上限只排队不压没，
        // 超限留到明天继续问）。
        LinearLayout ask = card();
        tv(ask, "面板问答卡", 15, INK, true);
        TextView askSub = tv(ask,
                "有问题就问，没问题主动学习；实在拿不定才在面板里问你。每日上限默认 2 张，超了排队到明天，不会压没。",
                12.5f, SUB, false);
        askSub.setPadding(0, dp(4), 0, dp(8));
        LinearLayout askRow = new LinearLayout(this);
        askRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] caps = {2, 5, 10, PanelAsk.CAP_UNLIMITED};
        String[] capLabels = {"2 张", "5 张", "10 张", "不限"};
        int curCap = PanelAsk.dailyCap(this);
        for (int i = 0; i < caps.length; i++) {
            final int capVal = caps[i];
            TextView b = actionBtn(capLabels[i],
                    curCap == capVal ? TEAL_D : MUTED);
            if (curCap == capVal) {
                b.setTypeface(android.graphics.Typeface.DEFAULT,
                        android.graphics.Typeface.BOLD);
            }
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    PanelAsk.setDailyCap(
                            XinyuEnhActivity.this, capVal);
                    render();
                }
            });
            askRow.addView(b);
        }
        ask.addView(askRow);
    }

    private String srcLabel(String src) {
        if ("paid".equals(src)) {
            return "付费通道";
        }
        if ("shared".equals(src)) {
            return "共享通道";
        }
        return "免费通道";
    }

    private void historyCard(final JSONObject o,
            boolean withMaterials) {
        LinearLayout c = card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText("心语");
        name.setTextSize(13);
        name.setTextColor(TEAL_D);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        head.addView(name,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        String src = o.optString("src");
        head.addView(pill(srcLabel(src),
                "paid".equals(src) ? AMBER_BG
                        : "shared".equals(src)
                                ? PURPLE_BG : TINT,
                "paid".equals(src) ? AMBER
                        : "shared".equals(src)
                                ? PURPLE : TEAL_D));
        c.addView(head);
        TextView body = tv(c, o.optString("text"),
                15.5f, INK, false);
        body.setPadding(0, dp(8), 0, 0);
        body.setLineSpacing(0, 1.25f);
        TextView meta = tv(c, fmtTime(o.optLong("ts"))
                + " · 题材 · " + o.optString("topic"),
                12, MUTED, false);
        meta.setPadding(0, dp(6), 0, 0);
        if (withMaterials) {
            final long ts = o.optLong("ts");
            JSONObject mats = o.optJSONObject(
                    "materials");
            int used = 0;
            String[] keys = {"weather", "schedule",
                    "notif", "web", "memory", "relation", "scene"};
            if (mats != null) {
                for (String k : keys) {
                    if (!mats.optString(k).isEmpty()) {
                        used++;
                    }
                }
            }
            c.addView(hairline());
            LinearLayout mHead = new LinearLayout(this);
            mHead.setOrientation(
                    LinearLayout.HORIZONTAL);
            mHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView mt = new TextView(this);
            mt.setText("用了什么素材");
            mt.setTextSize(13.5f);
            mt.setTextColor(INK);
            mt.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            mHead.addView(mt,
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            mHead.addView(pill("用了 " + used + " 类",
                    TINT, TEAL_D));
            TextView chev = new TextView(this);
            chev.setText(matOpen.contains(ts)
                    ? " ▾" : " ▸");
            chev.setTextColor(MUTED);
            mHead.addView(chev);
            mHead.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (matOpen.contains(ts)) {
                                matOpen.remove(ts);
                            } else {
                                matOpen.add(ts);
                            }
                            render();
                        }
                    });
            c.addView(mHead);
            if (matOpen.contains(ts)) {
                String[][] rows = {
                        {"weather", "天气"},
                        {"schedule", "日程"},
                        {"notif", "通知"},
                        {"web", "联网新鲜事"},
                        {"memory", "记忆本"},
                        {"relation", "关系素材"},
                        {"scene", "场景素材"}};
                for (String[] r : rows) {
                    String v = mats == null ? ""
                            : mats.optString(r[0]);
                    if ("scene".equals(r[0])
                            && v.isEmpty()) {
                        continue;
                    }
                    LinearLayout mr = new LinearLayout(
                            this);
                    mr.setOrientation(
                            LinearLayout.HORIZONTAL);
                    mr.setPadding(0, dp(8), 0, 0);
                    TextView k = new TextView(this);
                    k.setText(r[1]);
                    k.setTextSize(12.5f);
                    k.setTextColor(TEAL_D);
                    k.setTypeface(Typeface.DEFAULT,
                            Typeface.BOLD);
                    k.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                    dp(76),
                                    ViewGroup.LayoutParams
                                            .WRAP_CONTENT));
                    mr.addView(k);
                    TextView val = new TextView(this);
                    if (!v.isEmpty()) {
                        val.setText(v);
                        val.setTextColor(SUB);
                    } else if ("web".equals(r[0])) {
                        boolean wasOn = mats != null
                                && mats.optBoolean(
                                        "_webOn", false);
                        val.setText(wasOn
                                ? "开了联网，但这条没搜到新鲜事，只用本机素材"
                                : "未开（默认关）：这条没联网，只用本机素材");
                        val.setTextColor(MUTED);
                    } else {
                        val.setText("这条没用上");
                        val.setTextColor(MUTED);
                    }
                    val.setTextSize(12.5f);
                    mr.addView(val,
                            new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams
                                            .WRAP_CONTENT,
                                    1f));
                    c.addView(mr);
                }
            }
        }
        feedbackRow(c, o);
    }

    private void feedbackRow(LinearLayout c,
            final JSONObject o) {
        c.addView(hairline());
        tv(c, "这条心语怎么样？", 12.5f, SUB, false);
        final String topic = o.optString("topic");
        final long ts = o.optLong("ts");
        String fb = o.optString("feedback");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        String[][] btns = {{"good", "有用"},
                {"bad", "没用"},
                {"silence", "别再提这类"}};
        for (int i = 0; i < btns.length; i++) {
            final String kind = btns[i][0];
            TextView b = new TextView(this);
            b.setText(btns[i][1]);
            b.setTextSize(13);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(4), dp(8), dp(4), dp(8));
            boolean sel = kind.equals(fb);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? ("silence".equals(kind)
                    ? ROSE_BG : TINT) : BG);
            bg.setCornerRadius(dp(999));
            if (sel) {
                bg.setStroke(Math.max(1, dp(1)),
                        "silence".equals(kind) ? ROSE
                                : TEAL);
            }
            b.setBackground(bg);
            b.setTextColor(sel
                    ? ("silence".equals(kind) ? ROSE
                            : TEAL_D)
                    : SUB);
            if (sel) {
                b.setTypeface(Typeface.DEFAULT,
                        Typeface.BOLD);
            }
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(8);
            }
            b.setLayoutParams(lp);
            b.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if ("silence".equals(kind)) {
                                XinyuEnh.silenceTopic(
                                        XinyuEnhActivity.this,
                                        topic);
                                Toast.makeText(
                                        XinyuEnhActivity.this,
                                        "「" + topic
                                                + "」已静默，随时能在下面恢复",
                                        Toast.LENGTH_SHORT)
                                        .show();
                            } else {
                                XinyuEnh.noteFeedback(
                                        XinyuEnhActivity.this,
                                        topic,
                                        "good".equals(
                                                kind));
                                Toast.makeText(
                                        XinyuEnhActivity.this,
                                        "good".equals(kind)
                                                ? "记下了，这类下次更敢开口"
                                                : "记下了，这类少说",
                                        Toast.LENGTH_SHORT)
                                        .show();
                            }
                            XinyuEnh.markHistoryFeedback(
                                    XinyuEnhActivity.this,
                                    ts, kind);
                            render();
                        }
                    });
            row.addView(b);
        }
        c.addView(row);
    }

    // ---------- 04 反馈学习 ----------

    private void buildFeedback() {
        header("今日心语", null);
        JSONArray hist = XinyuEnh.history(this);
        if (hist.length() == 0) {
            LinearLayout c = card();
            tv(c, "还没有心语记录", 15, INK, true);
            TextView s = tv(c,
                    "心语开口后，这里能点有用 / 没用 / 别再提这类——它只调整下次说的时机和题材，不删记忆、不改闸门。",
                    13, SUB, false);
            s.setPadding(0, dp(4), 0, 0);
        } else {
            JSONObject latest = hist.optJSONObject(
                    hist.length() - 1);
            if (latest != null) {
                historyCard(latest, true);
            }
            if (hist.length() > 1) {
                TextView h = tv(box, "更早的心语", 13,
                        SUB, true);
                h.setPadding(dp(4), dp(16), 0, 0);
                int from = Math.max(0,
                        hist.length() - 6);
                for (int i = hist.length() - 2;
                        i >= from; i--) {
                    JSONObject o = hist.optJSONObject(i);
                    if (o != null) {
                        historyCard(o, true);
                    }
                }
            }
        }
        // 反馈账
        JSONObject st = XinyuEnh.fbStats(this);
        JSONArray names = st.names();
        if (names != null && names.length() > 0) {
            LinearLayout c = card();
            tv(c, "它学到的分寸", 15, INK, true);
            for (int i = 0; i < names.length(); i++) {
                String topic = names.optString(i);
                JSONObject o = st.optJSONObject(topic);
                if (o == null) {
                    continue;
                }
                c.addView(hairline());
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(
                        LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = new TextView(this);
                t.setText(topic);
                t.setTextSize(14);
                t.setTextColor(INK);
                row.addView(t,
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT,
                                1f));
                row.addView(pill("有用 "
                        + o.optInt("good", 0)
                        + " · 没用 "
                        + o.optInt("bad", 0),
                        BG, SUB));
                c.addView(row);
            }
        }
        // 静默名单
        LinearLayout c = card();
        tv(c, "已静默的题材", 15, INK, true);
        TextView note = tv(c,
                "静默只管「别拿这事开口」，记忆一条不删。要紧事（恶劣天气这类突破级）不受静默影响。",
                12, MUTED, false);
        note.setPadding(0, dp(3), 0, 0);
        JSONArray sil = XinyuEnh.silentTopics(this);
        if (sil.length() == 0) {
            TextView e = tv(c, "没有静默的题材了。",
                    13.5f, SUB, false);
            e.setPadding(0, dp(10), 0, 0);
        }
        for (int i = 0; i < sil.length(); i++) {
            JSONObject o = sil.optJSONObject(i);
            if (o == null) {
                continue;
            }
            final String topic = o.optString("topic");
            c.addView(hairline());
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(topic);
            t.setTextSize(14.5f);
            t.setTextColor(INK);
            row.addView(t, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            TextView restore = new TextView(this);
            restore.setText("恢复");
            restore.setTextSize(13);
            restore.setTextColor(TEAL_D);
            restore.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            restore.setPadding(dp(14), dp(6), dp(14),
                    dp(6));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(TINT);
            bg.setCornerRadius(dp(999));
            restore.setBackground(bg);
            restore.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            XinyuEnh.unsilenceTopic(
                                    XinyuEnhActivity.this,
                                    topic);
                            Toast.makeText(
                                    XinyuEnhActivity.this,
                                    "「" + topic
                                            + "」恢复了",
                                    Toast.LENGTH_SHORT)
                                    .show();
                            render();
                        }
                    });
            row.addView(restore);
            c.addView(row);
        }
    }
}
