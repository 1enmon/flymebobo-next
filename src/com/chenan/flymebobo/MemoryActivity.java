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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 记忆本页。v635 初版（分组平铺）；v909 数据侧加
 * 第五组 people；v910 按 wei 批准预览（ji-yi-ben-
 * yu-ti-shi-ci-ye-mian-zhong-xin-she-ji-yu-lan 最终
 * 版）重做版式：页头（标题 + 状态 + 记忆本总开关本
 * 体）/「教它记一句」浅青卡（分类 chips 选组写入）/
 * 「它从哪学」来源卡（状态读真实文件与授权）/ 五组
 * 各一张可折叠白卡 / 页底清空。数据与功能口径不变：
 * 只读写本机 ai_memory.json，删改立即落盘。
 * v913：全沉浸（去系统标题栏大黑边、状态栏透明沉
 * 浸 + 顶部补状态栏高、页头补返回箭头）+ 进入动画
 * （整页上滑 12dp/淡入 280ms，页内元素自 30ms 起
 * 每张延迟 45ms 上浮 8dp 淡入，只播首次创建）。
 * v926：按预览 ji-yi-ben-ke-shi-hua-yu-lan 在页头
 * 下加总览卡「它眼里的你」（五组分布横条 / 作息
 * 时间带 / 常去地点 chips / 记住的人物，全读真数
 * 据，推不出就整段隐藏）。「新学」口径：条目本身
 * 无可靠时间戳可比对，不硬造「本周」——本地存一
 * 份上次打开本页时的条目集合快照（flymebobo_
 * memview/baseline_v1），与快照比对出的新增条目
 * 计入「新学 N 条」并在条目行带「新」小标；首次
 * 打开只建快照、徽标显「共 N 条」。 */
public class MemoryActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int TINT = Color.rgb(230, 245, 242);
    private static final int INK = Color.rgb(30, 41, 59);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int HAIR = Color.rgb(226, 232, 240);
    private static final int PAGE_BG = Color.rgb(245, 247, 250);
    private static final int RED = Color.rgb(220, 38, 38);
    private static final int CHIP_OFF = Color.rgb(238, 238, 238);
    private static final int TRACK_OFF =
            Color.rgb(203, 213, 225);

    /** 页面展示用短组名，与 AiMemory.KEYS 同序（存
     * 储与提示词仍用 AiMemory.LABELS，不动）。 */
    private static final String[] SHORT_LABELS = {
            "还没了结的事", "人物", "习惯", "位置",
            "日常"};

    private static final int REQ_CALENDAR = 9091;
    private static final int REQ_LOCATION = 6351;

    private ScrollView root;
    private boolean enterPlayed;
    private LinearLayout box;
    private LinearLayout body;
    private TextView statusTv;
    private FrameLayout switchTrack;
    private View switchDot;
    private JSONObject mem;
    private boolean memOn;
    private final Set<String> openGroups = new HashSet<>();
    private String teachKey = "pending";
    private String teachDraft = "";
    private EditText teachInput;
    private TextView[] chipViews;

    // v926 总览卡「新学」基线：baselineIds = 上次打
    // 开本页时的条目集合（render 首次计算时载入并
    // 立即以当前集合覆写存盘）；sessionNewIds = 本
    // 次打开内经「教它记一句」新加的条目（覆写后
    // 它们已在新基线里，靠这个集合在本页内继续带
    // 「新」标）。条目 id = 组键 + \u0001 + 正文。
    private boolean baselineLoaded;
    private boolean baselineExisted;
    private final Set<String> baselineIds =
            new HashSet<>();
    private final Set<String> sessionNewIds =
            new HashSet<>();
    private final Set<String> newIds = new HashSet<>();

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
        setTitle("记忆本");
        openGroups.add("pending");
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
     * 后教记卡、来源卡、五组卡自上而下每张延迟约
     * 45ms、上浮约 8dp 淡入，页底清空钮最后。只在
     * 首次创建播一次，onResume / 页内重渲染不重播。 */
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
        List<View> items = new ArrayList<>();
        if (box != null && box.getChildCount() > 0) {
            items.add(box.getChildAt(0));
        }
        if (body != null) {
            for (int i = 0; i < body.getChildCount();
                    i++) {
                items.add(body.getChildAt(i));
            }
        }
        for (int i = 0; i < items.size(); i++) {
            View v = items.get(i);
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

    private boolean readMemOn() {
        return getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).getBoolean("aiMemory", true);
    }

    private int totalCount() {
        int n = 0;
        for (String k : AiMemory.KEYS) {
            n += AiMemory.count(mem, k);
        }
        return n;
    }

    // ————— v926 新学基线 —————

    private static String entryId(String key,
            String text) {
        return key + "" + text;
    }

    private Set<String> currentIdSet() {
        Set<String> out = new HashSet<>();
        for (String k : AiMemory.KEYS) {
            JSONArray a = mem.optJSONArray(k);
            if (a == null) {
                continue;
            }
            for (int i = 0; i < a.length(); i++) {
                JSONObject e = a.optJSONObject(i);
                if (e != null) {
                    out.add(entryId(k,
                            e.optString("text", "")));
                }
            }
        }
        return out;
    }

    /** 首次 render 时：载入上次打开存下的集合快照
     * 作基线，随即把当前集合覆写存盘作下次基线；
     * 本页后续 render 沿用同一基线，只重算 newIds。
     * newIds = 当前有而基线没有的条目，加上本次打
     * 开内手动教记的新条目。 */
    private void refreshBaseline() {
        Set<String> cur = currentIdSet();
        if (!baselineLoaded) {
            baselineLoaded = true;
            try {
                SharedPreferences p =
                        getSharedPreferences(
                                "flymebobo_memview",
                                MODE_PRIVATE);
                Set<String> stored = p.getStringSet(
                        "baseline_v1", null);
                baselineExisted = stored != null;
                if (stored != null) {
                    baselineIds.addAll(stored);
                }
                p.edit().putStringSet("baseline_v1",
                        new HashSet<>(cur)).commit();
            } catch (Throwable ignored) {
            }
        }
        newIds.clear();
        for (String id : cur) {
            if (!baselineIds.contains(id)
                    || sessionNewIds.contains(id)) {
                newIds.add(id);
            }
        }
    }

    private void render() {
        if (teachInput != null) {
            teachDraft = teachInput.getText().toString();
        }
        box.removeAllViews();
        mem = AiMemory.load(this);
        memOn = readMemOn();
        refreshBaseline();
        buildHeader();
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        box.addView(body);
        buildOverviewCard();
        buildTeachCard();
        buildSourcesCard();
        for (int g = 0; g < AiMemory.KEYS.length; g++) {
            buildGroupCard(SHORT_LABELS[g],
                    AiMemory.KEYS[g]);
        }
        if (totalCount() > 0) {
            buildClearButton();
        }
        applyGrey();
    }

    // ————— 页头 —————

    private void buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // v913: 标题栏去掉后页头左侧补轻量返回箭头。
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
        title.setText("记忆本");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(title);
        statusTv = new TextView(this);
        statusTv.setTextSize(12.5f);
        statusTv.setTextColor(SUB);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        statusTv.setLayoutParams(slp);
        texts.addView(statusTv);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // 记忆本总开关本体：与设置页同一键、同一落盘
        // 与广播口径（flymebobo_features/aiMemory）。
        switchTrack = new FrameLayout(this);
        switchTrack.setLayoutParams(
                new LinearLayout.LayoutParams(
                        dp(46), dp(26)));
        switchDot = new View(this);
        FrameLayout.LayoutParams dlp =
                new FrameLayout.LayoutParams(
                        dp(20), dp(20));
        dlp.gravity = Gravity.CENTER_VERTICAL;
        switchDot.setLayoutParams(dlp);
        switchTrack.addView(switchDot);
        switchTrack.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleMemSwitch();
                    }
                });
        row.addView(switchTrack);
        box.addView(row);
        paintSwitch();
        updateStatus();
    }

    private void paintSwitch() {
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(memOn ? TEAL : TRACK_OFF);
        tbg.setCornerRadius(dp(999));
        switchTrack.setBackground(tbg);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setColor(Color.WHITE);
        dbg.setCornerRadius(dp(999));
        switchDot.setBackground(dbg);
        FrameLayout.LayoutParams p =
                (FrameLayout.LayoutParams)
                        switchDot.getLayoutParams();
        p.gravity = Gravity.CENTER_VERTICAL
                | (memOn ? Gravity.END : Gravity.START);
        p.leftMargin = memOn ? 0 : dp(3);
        p.rightMargin = memOn ? dp(3) : 0;
        switchDot.setLayoutParams(p);
    }

    private void updateStatus() {
        statusTv.setText((memOn ? "已开启" : "已关闭")
                + " · 共 " + totalCount() + " 条");
    }

    private void toggleMemSwitch() {
        boolean now = !memOn;
        // 与 MainActivity.buildSubSwitch 拨动口径一
        // 字对齐：commit 落盘 → SettingsStore 同步 →
        // FEATURE_TOGGLE 广播；拨开时按 v909 口径申
        // 请一次日历权限。
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putBoolean("aiMemory", now).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "aiMemory");
        i.putExtra("enabled", now);
        sendBroadcast(i);
        memOn = now;
        paintSwitch();
        updateStatus();
        applyGrey();
        if (now) {
            maybeRequestCalendar();
        }
    }

    private void maybeRequestCalendar() {
        try {
            if (checkSelfPermission(
                    android.Manifest.permission
                            .READ_CALENDAR)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest
                                .permission.READ_CALENDAR},
                        REQ_CALENDAR);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 开关关时整页（除页头）变灰且不可点（Ai 卡
     * v873 全灰先例）。 */
    private void applyGrey() {
        if (body == null) {
            return;
        }
        body.setAlpha(memOn ? 1f : 0.45f);
        setEnabledRecursive(body, memOn);
    }

    private void setEnabledRecursive(View v,
            boolean enabled) {
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                setEnabledRecursive(vg.getChildAt(i),
                        enabled);
            }
        }
    }

    // ————— 通用小件 —————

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
        h.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return h;
    }

    // ————— v926 总览卡：它眼里的你 —————

    /** 数据全读真口径：五组条数 = ai_memory.json；
     * 作息段读 usage_facts 昨日 span/night，推不出
     * 整段隐藏；地点/人物取对应组条目。整本为空时
     * 不出卡（分组卡已有空态文案）。卡在 body 内，
     * 记忆本关时随整页置灰（applyGrey 同口径）。 */
    private void buildOverviewCard() {
        int total = totalCount();
        if (total == 0) {
            return;
        }
        LinearLayout card = whiteCard();
        card.setPadding(0, 0, 0, dp(8));
        // 卡头：标题 + 徽标（首次只建基线 → 共 N 条；
        // 之后有新增 → 新学 N 条，无新增回落共 N 条）。
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), 0);
        TextView title = new TextView(this);
        title.setText("它眼里的你");
        title.setTextSize(15);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView badge = new TextView(this);
        badge.setText(baselineExisted && !newIds.isEmpty()
                ? "新学 " + newIds.size() + " 条"
                : "共 " + total + " 条");
        badge.setTextSize(11.5f);
        badge.setTextColor(TEAL);
        badge.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(TINT);
        bbg.setCornerRadius(dp(999));
        badge.setBackground(bbg);
        head.addView(badge);
        card.addView(head);
        TextView sub = new TextView(this);
        sub.setText("它从你的通知、日常使用里慢慢记住的"
                + "这些事，哪条不对，删掉就行。");
        sub.setTextSize(12.5f);
        sub.setTextColor(SUB);
        sub.setPadding(dp(16), dp(5), dp(16), 0);
        card.addView(sub);
        buildBarsSection(card);
        buildRoutineSection(card);
        buildPlacesSection(card);
        buildPeopleSection(card);
        body.addView(card);
    }

    private TextView sectionLabel(String text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextSize(13);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        h.setPadding(dp(16), dp(14), dp(16), dp(6));
        return h;
    }

    /** 五组分布横条：长度按条数占最大组的比例。 */
    private void buildBarsSection(LinearLayout card) {
        card.addView(sectionLabel("记住了什么"));
        int max = 1;
        for (String k : AiMemory.KEYS) {
            max = Math.max(max, AiMemory.count(mem, k));
        }
        for (int g = 0; g < AiMemory.KEYS.length; g++) {
            int n = AiMemory.count(mem,
                    AiMemory.KEYS[g]);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(3), dp(16), dp(3));
            TextView lab = new TextView(this);
            lab.setText(SHORT_LABELS[g]);
            lab.setTextSize(13);
            lab.setTextColor(INK);
            lab.setLayoutParams(
                    new LinearLayout.LayoutParams(dp(80),
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT));
            row.addView(lab);
            LinearLayout track = new LinearLayout(this);
            track.setOrientation(
                    LinearLayout.HORIZONTAL);
            GradientDrawable tbg = new GradientDrawable();
            tbg.setColor(CHIP_OFF);
            tbg.setCornerRadius(dp(4));
            track.setBackground(tbg);
            LinearLayout.LayoutParams tlp =
                    new LinearLayout.LayoutParams(0,
                            dp(8), 1f);
            track.setLayoutParams(tlp);
            View fill = new View(this);
            GradientDrawable fbg = new GradientDrawable();
            fbg.setColor(TEAL);
            fbg.setCornerRadius(dp(4));
            fill.setBackground(fbg);
            fill.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            n));
            track.addView(fill);
            View rest = new View(this);
            rest.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            max - n));
            track.addView(rest);
            row.addView(track);
            TextView cnt = new TextView(this);
            cnt.setText(String.valueOf(n));
            cnt.setTextSize(12.5f);
            cnt.setTextColor(SUB);
            cnt.setGravity(Gravity.END);
            cnt.setLayoutParams(
                    new LinearLayout.LayoutParams(dp(28),
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT));
            row.addView(cnt);
            card.addView(row);
        }
    }

    /** 作息时间带：只用 usage_facts 昨日 span（首末
     * 活跃）与 night（23–05 还在用的应用）两项真数
     * 据；两项都空 → 整段不出。 */
    private void buildRoutineSection(LinearLayout card) {
        String span = "", night = "";
        try {
            String yday = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new Date(
                            System.currentTimeMillis()
                                    - 86400000L));
            String s = SettingsStore.readTextRobust(
                    UsageFacts.path());
            if (s != null && s.startsWith(
                    "date=" + yday)) {
                for (String ln : s.split("\n")) {
                    if (ln.startsWith("span=")) {
                        span = ln.substring(5).trim();
                    } else if (ln.startsWith(
                            "night=")) {
                        night = ln.substring(6).trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (span.isEmpty() && night.isEmpty()) {
            return;
        }
        card.addView(sectionLabel("你的作息"));
        float startH = -1, endH = -1;
        if (!span.isEmpty()) {
            String[] parts = span.split("[–-]");
            if (parts.length == 2) {
                startH = hourOf(parts[0].trim());
                endH = hourOf(parts[1].trim());
            }
        }
        LinearLayout band = new LinearLayout(this);
        band.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(14));
        blp.leftMargin = dp(16);
        blp.rightMargin = dp(16);
        band.setLayoutParams(blp);
        for (int h = 0; h < 24; h++) {
            boolean on = false;
            if (startH >= 0 && endH > startH) {
                on = h >= Math.floor(startH)
                        && h < Math.ceil(endH);
            }
            if (!night.isEmpty()
                    && (h >= 23 || h < 5)) {
                on = true;
            }
            View seg = new View(this);
            GradientDrawable sg = new GradientDrawable();
            sg.setColor(on ? TEAL : CHIP_OFF);
            sg.setCornerRadius(dp(3));
            seg.setBackground(sg);
            LinearLayout.LayoutParams slp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT, 1f);
            slp.leftMargin = h == 0 ? 0 : dp(1);
            seg.setLayoutParams(slp);
            band.addView(seg);
        }
        card.addView(band);
        LinearLayout ticks = new LinearLayout(this);
        ticks.setOrientation(LinearLayout.HORIZONTAL);
        ticks.setPadding(dp(16), dp(3), dp(16), 0);
        String[] tickTexts = {
                "0 点", "6 点", "12 点", "18 点", "24 点"};
        int[] tickGrav = {Gravity.START, Gravity.CENTER,
                Gravity.CENTER, Gravity.CENTER,
                Gravity.END};
        for (int i = 0; i < tickTexts.length; i++) {
            TextView t = new TextView(this);
            t.setText(tickTexts[i]);
            t.setTextSize(10.5f);
            t.setTextColor(SUB);
            t.setGravity(tickGrav[i]);
            t.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            ticks.addView(t);
        }
        card.addView(ticks);
        StringBuilder cap = new StringBuilder();
        if (!span.isEmpty()) {
            cap.append("昨日活动时段约 ").append(span)
                    .append("。");
        }
        if (!night.isEmpty()) {
            cap.append("深夜（23 点到 5 点）还在用：")
                    .append(night).append("。");
        }
        TextView capTv = new TextView(this);
        capTv.setText(cap.toString());
        capTv.setTextSize(12.5f);
        capTv.setTextColor(SUB);
        capTv.setPadding(dp(16), dp(5), dp(16), dp(2));
        card.addView(capTv);
    }

    private float hourOf(String hm) {
        try {
            String[] p = hm.split(":");
            return Integer.parseInt(p[0])
                    + Integer.parseInt(p[1]) / 60f;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 地点 chips：取 places 组条目，「：」前作短名，
     * 没有就整条截断；最多 6 个。 */
    private void buildPlacesSection(LinearLayout card) {
        JSONArray a = mem.optJSONArray("places");
        if (a == null || a.length() == 0) {
            return;
        }
        card.addView(sectionLabel("常去的地方"));
        FlowLayout flow = new FlowLayout(this,
                dp(8), dp(8));
        flow.setPadding(dp(16), 0, dp(16), dp(2));
        int n = Math.min(a.length(), 6);
        for (int i = 0; i < n; i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) {
                continue;
            }
            TextView chip = new TextView(this);
            chip.setText(shortPlace(
                    e.optString("text", "")));
            chip.setTextSize(12.5f);
            chip.setTextColor(INK);
            chip.setPadding(dp(10), dp(5), dp(10),
                    dp(5));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(TINT);
            bg.setCornerRadius(dp(999));
            chip.setBackground(bg);
            flow.addView(chip);
        }
        card.addView(flow);
    }

    private static String shortPlace(String text) {
        String t = text == null ? "" : text.trim();
        int cut = t.length();
        int i1 = t.indexOf('：');
        int i2 = t.indexOf(':');
        if (i1 > 0) {
            cut = i1;
        }
        if (i2 > 0 && i2 < cut) {
            cut = i2;
        }
        String s = t.substring(0, cut);
        if (s.length() > 12) {
            s = s.substring(0, 12) + "…";
        }
        return s;
    }

    /** 人物：取 people 组条目，首字圆圈头像 + 短名
     * （「：」前），最多 6 个，横滑兜底。 */
    private void buildPeopleSection(LinearLayout card) {
        JSONArray a = mem.optJSONArray("people");
        if (a == null || a.length() == 0) {
            return;
        }
        card.addView(sectionLabel("记住的人"));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(2), dp(16), dp(2));
        int n = Math.min(a.length(), 6);
        for (int i = 0; i < n; i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) {
                continue;
            }
            String name = shortPlace(
                    e.optString("text", ""));
            if (name.length() > 6) {
                name = name.substring(0, 6);
            }
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            dp(52),
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            if (i > 0) {
                clp.leftMargin = dp(6);
            }
            col.setLayoutParams(clp);
            TextView av = new TextView(this);
            av.setText(name.isEmpty() ? "?"
                    : name.substring(0, 1));
            av.setTextSize(16);
            av.setTextColor(TEAL);
            av.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            av.setGravity(Gravity.CENTER);
            av.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            dp(40), dp(40)));
            GradientDrawable abg = new GradientDrawable();
            abg.setColor(TINT);
            abg.setCornerRadius(dp(999));
            av.setBackground(abg);
            col.addView(av);
            TextView nm = new TextView(this);
            nm.setText(name);
            nm.setTextSize(11);
            nm.setTextColor(SUB);
            nm.setSingleLine(true);
            nm.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nlp =
                    new LinearLayout.LayoutParams(
                            dp(52),
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            nlp.topMargin = dp(4);
            nm.setLayoutParams(nlp);
            col.addView(nm);
            row.addView(col);
        }
        android.widget.HorizontalScrollView hs =
                new android.widget.HorizontalScrollView(
                        this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        card.addView(hs);
    }

    /** 简单换行流式布局（地点 chips 用）。 */
    private static class FlowLayout extends ViewGroup {
        private final int hGap;
        private final int vGap;

        FlowLayout(android.content.Context ctx,
                int hGap, int vGap) {
            super(ctx);
            this.hGap = hGap;
            this.vGap = vGap;
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int avail = MeasureSpec.getSize(wSpec)
                    - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                measureChild(c, wSpec, hSpec);
                int cw = c.getMeasuredWidth();
                int ch = c.getMeasuredHeight();
                if (x > 0 && x + cw > avail) {
                    x = 0;
                    y += lineH + vGap;
                    lineH = 0;
                }
                x += cw + hGap;
                lineH = Math.max(lineH, ch);
            }
            setMeasuredDimension(
                    MeasureSpec.getSize(wSpec),
                    y + lineH + getPaddingTop()
                            + getPaddingBottom());
        }

        @Override
        protected void onLayout(boolean changed, int l,
                int t, int r, int b) {
            int avail = r - l - getPaddingLeft()
                    - getPaddingRight();
            int x = getPaddingLeft();
            int y = getPaddingTop();
            int lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                int cw = c.getMeasuredWidth();
                int ch = c.getMeasuredHeight();
                if (x > getPaddingLeft()
                        && x - getPaddingLeft() + cw
                                > avail) {
                    x = getPaddingLeft();
                    y += lineH + vGap;
                    lineH = 0;
                }
                c.layout(x, y, x + cw, y + ch);
                x += cw + hGap;
                lineH = Math.max(lineH, ch);
            }
        }
    }

    // ————— 教它记一句 —————

    private void buildTeachCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TINT);
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams clp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(14);
        card.setLayoutParams(clp);
        TextView h = new TextView(this);
        h.setText("教它记一句");
        h.setTextSize(13);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(h);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        teachInput = new EditText(this);
        teachInput.setHint("比如：我家在渝中区");
        teachInput.setText(teachDraft);
        teachInput.setSingleLine(true);
        teachInput.setTextSize(14);
        teachInput.setTextColor(INK);
        row.addView(teachInput,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView add = new TextView(this);
        add.setText("记住");
        add.setTextSize(14);
        add.setTextColor(TEAL);
        add.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add.setPadding(dp(10), dp(4), 0, dp(4));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = teachInput.getText()
                        .toString().trim();
                if (t.isEmpty()) {
                    return;
                }
                try {
                    JSONArray a = mem.optJSONArray(
                            teachKey);
                    if (a == null) {
                        a = new JSONArray();
                        mem.put(teachKey, a);
                    }
                    JSONObject e = new JSONObject();
                    e.put("text", t);
                    e.put("since", new SimpleDateFormat(
                            "yyyy-MM-dd", Locale.US)
                            .format(new Date()));
                    a.put(e);
                    sessionNewIds.add(
                            entryId(teachKey, t));
                    AiMemory.save(MemoryActivity.this,
                            mem);
                    teachDraft = "";
                    openGroups.add(teachKey);
                    render();
                    Toast.makeText(MemoryActivity.this,
                            "记下了", Toast.LENGTH_SHORT)
                            .show();
                } catch (Throwable ignored) {
                }
            }
        });
        row.addView(add);
        card.addView(row);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams chlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.topMargin = dp(10);
        chips.setLayoutParams(chlp);
        chipViews = new TextView[AiMemory.KEYS.length];
        for (int g = 0; g < AiMemory.KEYS.length; g++) {
            final String key = AiMemory.KEYS[g];
            TextView chip = new TextView(this);
            chip.setText(SHORT_LABELS[g]);
            chip.setTextSize(12.5f);
            chip.setPadding(dp(10), dp(5), dp(10), dp(5));
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            if (g > 0) {
                lp.leftMargin = dp(6);
            }
            chip.setLayoutParams(lp);
            chip.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            teachKey = key;
                            paintChips();
                        }
                    });
            chipViews[g] = chip;
            chips.addView(chip);
        }
        paintChips();
        card.addView(chips);
        body.addView(card);
    }

    private void paintChips() {
        for (int g = 0; g < chipViews.length; g++) {
            boolean sel = AiMemory.KEYS[g]
                    .equals(teachKey);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? TEAL : CHIP_OFF);
            bg.setCornerRadius(dp(999));
            chipViews[g].setBackground(bg);
            chipViews[g].setTextColor(sel
                    ? Color.WHITE : SUB);
        }
    }

    // ————— 它从哪学 —————

    private void buildSourcesCard() {
        LinearLayout card = whiteCard();
        TextView h = new TextView(this);
        h.setText("它从哪学");
        h.setTextSize(13);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        h.setPadding(dp(16), dp(12), dp(16), 0);
        card.addView(h);
        addSourceRow(card, "通知流水", "每天的通知内容",
                "已接入", true, null);
        card.addView(hairline());
        addSourceRow(card, "应用使用情况",
                "哪个应用几点用了多久，只在本机统计成文字",
                usageOk() ? "已接入" : "未采到",
                usageOk(), null);
        card.addView(hairline());
        boolean calGranted = checkSelfPermission(
                android.Manifest.permission.READ_CALENDAR)
                == android.content.pm.PackageManager
                        .PERMISSION_GRANTED;
        addSourceRow(card, "日历", "固定安排和将到的事",
                calGranted ? "已接入" : "未授权",
                calGranted,
                calGranted ? null
                        : new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                maybeRequestCalendar();
                            }
                        });
        card.addView(hairline());
        boolean musicHas = new File(getFilesDir(),
                "music_plays.txt").exists();
        addSourceRow(card, "音乐", "在听的歌和歌手",
                musicHas ? "已接入" : "暂无记录",
                musicHas, null);
        card.addView(hairline());
        boolean infoHas = new File(getFilesDir(),
                "info_facts.txt").exists();
        addSourceRow(card, "信息卡", "票、订单、快递沉淀",
                infoHas ? "已接入" : "暂无记录",
                infoHas, null);
        card.addView(hairline());
        boolean locGranted = checkSelfPermission(
                android.Manifest.permission
                        .ACCESS_COARSE_LOCATION)
                == android.content.pm.PackageManager
                        .PERMISSION_GRANTED;
        String placeStatus;
        boolean placeOk;
        View.OnClickListener placeClick = null;
        if (!locGranted) {
            placeStatus = "未授权";
            placeOk = false;
            placeClick = new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    requestPermissions(
                            new String[]{
                                    android.Manifest
                                            .permission
                                            .ACCESS_COARSE_LOCATION},
                            REQ_LOCATION);
                }
            };
        } else if (hasPlaceFacts()) {
            placeStatus = "已接入";
            placeOk = true;
        } else {
            placeStatus = "暂无记录";
            placeOk = false;
        }
        addSourceRow(card, "位置", "只学地名，不传坐标",
                placeStatus, placeOk, placeClick);
        body.addView(card);
    }

    private void addSourceRow(LinearLayout card,
            String name, String desc, String status,
            boolean ok, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(14);
        n.setTextColor(INK);
        texts.addView(n);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(SUB);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView s = new TextView(this);
        s.setText(status);
        s.setTextSize(12.5f);
        s.setTextColor(ok ? TEAL : SUB);
        row.addView(s);
        if (click != null) {
            row.setOnClickListener(click);
        }
        card.addView(row);
    }

    /** 使用情况：文件在且日期对得上昨日（与 NS 读
     * 取同一验真口径）才算采到。 */
    private boolean usageOk() {
        try {
            String yday = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new Date(
                            System.currentTimeMillis()
                                    - 86400000L));
            return !UsageFacts.factsTextFor(yday)
                    .isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean hasPlaceFacts() {
        try {
            SharedPreferences p = getSharedPreferences(
                    "flymebobo_places", MODE_PRIVATE);
            return !p.getString("placeNow", "").isEmpty()
                    || !p.getString("homeText", "")
                            .isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    // ————— 分组卡 —————

    private void buildGroupCard(String label,
            final String key) {
        JSONArray arr = mem.optJSONArray(key);
        final int n = arr == null ? 0 : arr.length();
        LinearLayout card = whiteCard();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(15);
        name.setTextColor(INK);
        head.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView cnt = new TextView(this);
        cnt.setText(n + " 条");
        cnt.setTextSize(12.5f);
        cnt.setTextColor(SUB);
        head.addView(cnt);
        final TextView chev = new TextView(this);
        chev.setText("▾");
        chev.setTextSize(13);
        chev.setTextColor(SUB);
        chev.setPadding(dp(8), 0, 0, 0);
        head.addView(chev);
        card.addView(head);
        final LinearLayout entries = new LinearLayout(
                this);
        entries.setOrientation(LinearLayout.VERTICAL);
        entries.setPadding(dp(16), 0, dp(16), dp(6));
        if (n == 0) {
            TextView empty = new TextView(this);
            empty.setText("还没有这类记忆");
            empty.setTextSize(13.5f);
            empty.setTextColor(SUB);
            empty.setPadding(0, dp(2), 0, dp(10));
            entries.addView(empty);
        } else {
            for (int i = 0; i < n; i++) {
                JSONObject e = arr.optJSONObject(i);
                if (e == null) {
                    continue;
                }
                if (i > 0) {
                    entries.addView(hairline());
                }
                entries.addView(buildEntryRow(key, i, e,
                        newIds.contains(entryId(key,
                                e.optString("text",
                                        "")))));
            }
        }
        card.addView(entries);
        final boolean[] open = {
                openGroups.contains(key)};
        Runnable paint = new Runnable() {
            @Override
            public void run() {
                entries.setVisibility(open[0]
                        ? View.VISIBLE : View.GONE);
                chev.setRotation(open[0] ? 0f : -90f);
            }
        };
        paint.run();
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open[0] = !open[0];
                if (open[0]) {
                    openGroups.add(key);
                } else {
                    openGroups.remove(key);
                }
                paint.run();
            }
        });
        body.addView(card);
    }

    private View buildEntryRow(final String key,
            final int idx, JSONObject e, boolean isNew) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView t = new TextView(this);
        String since = e.optString("since", "");
        t.setText(e.optString("text", "")
                + (since.isEmpty() ? ""
                        : "\n" + since + " 记下"));
        t.setTextSize(14);
        t.setTextColor(INK);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        if (isNew) {
            // v926: 与上次打开基线比对出的新增条目。
            TextView nb = new TextView(this);
            nb.setText("新");
            nb.setTextSize(10.5f);
            nb.setTextColor(Color.WHITE);
            nb.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            nb.setPadding(dp(6), dp(1), dp(6), dp(1));
            GradientDrawable nbg = new GradientDrawable();
            nbg.setColor(TEAL);
            nbg.setCornerRadius(dp(999));
            nb.setBackground(nbg);
            LinearLayout.LayoutParams nlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            nlp.leftMargin = dp(6);
            nb.setLayoutParams(nlp);
            row.addView(nb);
        }
        TextView del = new TextView(this);
        del.setText("删除");
        del.setTextSize(13);
        del.setTextColor(SUB);
        del.setPadding(dp(10), dp(4), 0, dp(4));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                JSONArray a = mem.optJSONArray(key);
                if (a != null) {
                    a.remove(idx);
                    AiMemory.save(MemoryActivity.this,
                            mem);
                    render();
                }
            }
        });
        row.addView(del);
        return row;
    }

    // ————— 清空 —————

    private void buildClearButton() {
        TextView clear = new TextView(this);
        clear.setText("清空记忆本");
        clear.setTextSize(14);
        clear.setTextColor(RED);
        clear.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        clear.setLayoutParams(lp);
        clear.setPadding(0, dp(6), 0, dp(6));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(
                        MemoryActivity.this)
                        .setTitle("清空记忆本")
                        .setMessage("记下的事会全部删掉，"
                                + "删了找不回来。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("清空",
                                new DialogInterface
                                        .OnClickListener() {
                                    @Override
                                    public void onClick(
                                            DialogInterface d,
                                            int w) {
                                        AiMemory.save(
                                                MemoryActivity
                                                        .this,
                                                AiMemory
                                                        .empty());
                                        render();
                                        Toast.makeText(
                                                MemoryActivity
                                                        .this,
                                                "已清空",
                                                Toast.LENGTH_SHORT)
                                                .show();
                                    }
                                })
                        .show();
            }
        });
        body.addView(clear);
    }

    @Override
    public void onRequestPermissionsResult(int req,
            String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms,
                results);
        if (req == REQ_LOCATION || req == REQ_CALENDAR) {
            render();
        }
    }
}
