package com.chenan.flymebobo;

import android.app.Activity;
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
    private static final int TINT = Color.rgb(230, 245, 241);
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int HAIR = SettingsUi.LINE;
    private static final int PAGE_BG = SettingsUi.BG;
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
    /** v1136: 定位权限一次性重申请专用码。 */
    private static final int REQ_LOC_REASK = 6352;

    private ScrollView root;
    private boolean enterPlayed;
    private LinearLayout box;
    private LinearLayout body;
    private TextView statusTv;
    private KaiSwitch switchTrack;
    private JSONObject mem;
    private boolean memOn;
    private final Set<String> openGroups = new HashSet<>();
    /** v1203: 组折叠开合统一入口——内存集合 +
     *  uistate 小账同步落，程序化展开（教一句/
     *  设家等）也记住。v1205: 五组手风琴互斥——
     *  展开一组自动收起其余组（落盘同步），点开
     *  着的组照旧收起，全收起允许。 */
    private void setGroupOpen(String key, boolean open) {
        if (open) {
            for (String k : AiMemory.KEYS) {
                if (!k.equals(key)
                        && openGroups.remove(k)) {
                    SettingsUi.foldPut(this,
                            "mem_" + k, false);
                }
            }
            openGroups.add(key);
        } else {
            openGroups.remove(key);
        }
        SettingsUi.foldPut(this, "mem_" + key, open);
    }

    private String teachKey = "pending";
    // v1323: 教入口改八组——teachKey 仍是存储组，
    // 所选组另记 teachUgroup，写进元数据 ugroup
    //（展示分组读它）。默认待办，与 teachKey 一致。
    private String teachUgroup = "待办";
    private String teachDraft = "";
    private EditText teachInput;
    private TextView[] chipViews;

    // v1086: 手动设家的行内提示（点按钮后异步回
    // 填，render 重建时由位置组家行区读取）与防
    // 重复点标志。
    private String homeHint;
    private boolean settingHome;

    // v1141: 手动设工作同款（行内提示 + 防重复
    // 点标志），见 buildWorkSection。
    private String workHint;
    private boolean settingWork;

    // v1165: 「登记当前环境」同款行内反馈（家/
    // 工作各一份），见 onRegisterEnvClicked。
    private String homeRegHint;
    private boolean registeringHome;
    private String workRegHint;
    private boolean registeringWork;

    // v1136: 家地名补名触发守卫（本页实例内只起
    // 一次后台补名线程，真节流在 MorningReceiver
    // 补名内部的进行中/冷却守卫）。
    private boolean homeBackfillKicked;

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
        // v1203: 五组折叠状态落 uistate 小账记住
        // （存量优先；无存量默认 pending 开）。
        // v1205: 手风琴——旧版多开存量只留 KEYS 序
        // 第一个开着的，其余收起落盘。
        for (String k : AiMemory.KEYS) {
            if (SettingsUi.foldGet(this, "mem_" + k,
                    "pending".equals(k))) {
                if (openGroups.isEmpty()) {
                    openGroups.add(k);
                } else {
                    SettingsUi.foldPut(this,
                            "mem_" + k, false);
                }
            }
        }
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
        maybeReaskLocationPerm1136();
        playEnterAnimation();
    }

    /** v1136（wei 令）：定位权限一次性重申请——
     * 升到本版后首次进记忆本页时，若还没拿到精
     * 确定位授权，主动走一次 FINE+COARSE 申请。
     * 一次性标记落 flymebobo_features 先写后弹：
     * 只跑一次，进程被杀/被「不再询问」压住都不
     * 重复弹；已持有精确的（如刚授过）只记一行
     * 回执、不弹。被压住时不硬弹，位置源行与设
     * 家行既有的可点申请入口仍在。 */
    private void maybeReaskLocationPerm1136() {
        try {
            SharedPreferences f =
                    getSharedPreferences(
                            "flymebobo_features",
                            MODE_PRIVATE);
            if (f.getBoolean("locReask1136Done",
                    false)) {
                return;
            }
            f.edit().putBoolean("locReask1136Done",
                    true).apply();
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED) {
                FileLog.i("LocPerm reask1136 skip: "
                        + "fine already granted");
                return;
            }
            FileLog.i("LocPerm reask1136: requesting"
                    + " FINE+COARSE one-time");
            requestPermissions(
                    new String[]{android.Manifest
                            .permission
                            .ACCESS_FINE_LOCATION,
                            android.Manifest.permission
                                    .ACCESS_COARSE_LOCATION},
                    REQ_LOC_REASK);
        } catch (Throwable ignored) {
        }
    }

    /** v1136: 家条目在场时顺手起一次后台补名
     * （无名/旧区级粗名 → 全址回填，逻辑与守卫
     * 在 MorningReceiver.backfillHomeName）；
     * 补上后回主线程重渲染，家行即时换新名。 */
    private void maybeBackfillHomeName() {
        if (homeBackfillKicked) {
            return;
        }
        homeBackfillKicked = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean filled = MorningReceiver
                        .backfillHomeName(
                                getApplicationContext());
                if (filled) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            render();
                        }
                    });
                }
            }
        }, "home-name-fill").start();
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
        // v1286: 页底喜好层卡已撤——v1285 的卡加
        // 在这个页（MemoryActivity）上，但用户实
        // 际打开的记忆本是 XinyuEnhActivity，卡
        // 在死页上、用户看不到（wei 2026-12-16
        // 报「记忆本里面怎么感觉没有变化」的根
        // 因）。喜好内容改成 XinyuEnhActivity 记
        // 忆本里的「我的喜好」页签（账本后边），
        // 这里不留第二份。
        if (totalCount() > 0) {
            buildClearButton();
        }
        applyGrey();
    }

    // ————— 页头 —————

    private void buildHeader() {
        // v1203: 页头换 SettingsUi.header 形态
        // （36 白返回钮 + 20 标题 + 12.5 状态副文），
        // 右侧总开关保留；状态副文是活的，单独
        // 挂 statusTv 进标题列（header 的副题是
        // 静态文本、装不下实时状态）。
        LinearLayout row = SettingsUi.header(this,
                "记忆本", null);
        statusTv = new TextView(this);
        statusTv.setTextSize(12.5f);
        statusTv.setTextColor(SUB);
        // header 结构：[返回钮, 标题列(weight1)]，
        // 状态副文补进标题列第二行。
        ((LinearLayout) row.getChildAt(1))
                .addView(statusTv);
        // 记忆本总开关本体：与设置页同一键、同一落盘
        // 与广播口径（flymebobo_features/aiMemory）。
        // v1097: 开关收编 KaiSwitch 单一组件。
        // v1203: 尺寸对齐预览 48×28。
        switchTrack = new KaiSwitch(this);
        switchTrack.setLayoutParams(
                new LinearLayout.LayoutParams(
                        dp(46), dp(27) /*v1206 A案46x27*/));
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
        switchTrack.setOn(memOn);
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
        // v1203: 白卡 r20 无描边（预览定版）。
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
     * （「：」前），最多 6 个，横滑兜底。
     * v1246 按人记事深化：整区是入口——头像点开
     * 直达那个人，下方「按人记事」行进列表页
     * （XinyuPeopleActivity：搜人/教新人/详情页）；
     * 没记住人时也留入口（0 个人），不然新人无
     * 处教。 */
    private void buildPeopleSection(LinearLayout card) {
        final java.util.List<XinyuPeopleTodo.PersonRow>
                rows = XinyuPeopleTodo.rows(this);
        card.addView(sectionLabel("记住的人"));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(2), dp(16), dp(2));
        int n = Math.min(rows.size(), 6);
        for (int i = 0; i < n; i++) {
            final String name = rows.get(i).name;
            String shortName = shortPlace(name);
            if (shortName.length() > 6) {
                shortName = shortName.substring(0, 6);
            }
            final String showName = shortName;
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
            av.setText(showName.isEmpty() ? "?"
                    : showName.substring(0, 1));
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
            nm.setText(showName);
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
            col.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            android.content.Intent it =
                                    new android.content.Intent(
                                            MemoryActivity.this,
                                            XinyuPeopleActivity.class);
                            it.putExtra("person", name);
                            startActivity(it);
                        }
                    });
            row.addView(col);
        }
        if (n > 0) {
            android.widget.HorizontalScrollView hs =
                    new android.widget.HorizontalScrollView(
                            this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(row);
            card.addView(hs);
        }
        LinearLayout open = new LinearLayout(this);
        open.setOrientation(LinearLayout.HORIZONTAL);
        open.setGravity(Gravity.CENTER_VERTICAL);
        open.setPadding(dp(16), dp(10), dp(16), dp(2));
        TextView lab = new TextView(this);
        lab.setText(rows.isEmpty()
                ? "按人记事 · 还没记住人，教它认识一个"
                : "按人记事 · " + rows.size() + " 个人");
        lab.setTextSize(13);
        lab.setTextColor(TEAL);
        lab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        open.addView(lab, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(18);
        chev.setTextColor(TEAL);
        open.addView(chev);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(
                        MemoryActivity.this,
                        XinyuPeopleActivity.class));
            }
        });
        card.addView(open);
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
        // v1203: teach 卡改白卡 r20 无描边。
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(SettingsUi.cardBg(this));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams clp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(14);
        card.setLayoutParams(clp);
        TextView h = new TextView(this);
        h.setText("教它记一句");
        h.setTextSize(15);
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
        // v1203: 输入框换 styledInput（白底圆角
        // 12 + 细边，不用系统下划线）。
        teachInput = SettingsUi.styledInput(this,
                "比如：我家在渝中区");
        teachInput.setText(teachDraft);
        teachInput.setSingleLine(true);
        LinearLayout.LayoutParams tilp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        tilp.rightMargin = dp(8);
        row.addView(teachInput, tilp);
        // v1203: 「记住」换 primaryBtn 青绿实心胶囊。
        TextView add = SettingsUi.primaryBtn(this,
                "记住");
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
                    // v1202: 亲手教的立刻转正、来源标明。
                    XinyuEnh.markTaught(
                            MemoryActivity.this,
                            teachKey, t);
                    // v1323: 所选组记进元数据 ugroup。
                    if (XinyuEnh.isValidUgroup(teachUgroup)) {
                        XinyuEnh.setUgroup(
                                MemoryActivity.this,
                                teachKey, t, teachUgroup);
                    }
                    sessionNewIds.add(
                            entryId(teachKey, t));
                    AiMemory.save(MemoryActivity.this,
                            mem);
                    teachDraft = "";
                    setGroupOpen(teachKey, true);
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
        // v1323: 教入口改八组——芯片就是记忆本八组，
        // 与 XinyuEnh.UNIFIED_GROUPS 同序；teachKey
        // 仍是存储组（人→people、待办→pending、其
        // 余→habits），所选组另记 teachUgroup。
        chipViews = new TextView[
                XinyuEnh.UNIFIED_GROUPS.length];
        for (int g = 0; g < XinyuEnh.UNIFIED_GROUPS.length; g++) {
            final String ug = XinyuEnh.UNIFIED_GROUPS[g];
            final String key = "人".equals(ug) ? "people"
                    : "待办".equals(ug) ? "pending" : "habits";
            // v1203: 芯片换 SettingsUi.chip 底座，
            // 选中态 paintChip（未选白底细边）。
            TextView chip = SettingsUi.chip(this, ug);
            chip.setTextSize(12.5f);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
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
                            teachUgroup = ug;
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
            boolean sel = XinyuEnh.UNIFIED_GROUPS[g]
                    .equals(teachUgroup);
            // v1203: 选中青绿实心白字、未选白底
            // 细边灰字（paintChip 预览定版）。
            SettingsUi.paintChip(this, chipViews[g],
                    sel);
        }
    }

    // ————— 它从哪学 —————

    private void buildSourcesCard() {
        LinearLayout card = whiteCard();
        TextView h = new TextView(this);
        h.setText("它从哪学");
        h.setTextSize(15);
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
        // v1135: 精确或粗任一授权都算有定位权限
        // （只给大概时采样走粗值兜底）。
        boolean locGranted = checkSelfPermission(
                android.Manifest.permission
                        .ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager
                        .PERMISSION_GRANTED
                || checkSelfPermission(
                        android.Manifest.permission
                                .ACCESS_COARSE_LOCATION)
                        == android.content.pm
                                .PackageManager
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
                                            .ACCESS_FINE_LOCATION,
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
        n.setTextSize(15);
        n.setTextColor(INK);
        n.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        texts.addView(n);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12.5f);
        d.setTextColor(SUB);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        // v1203: 来源行状态改 badge（接入=青绿浅
        // 底、未接入=页底灰字），可点行补 ›。
        TextView s = ok
                ? SettingsUi.badge(this, status)
                : SettingsUi.badge(this, status,
                        SettingsUi.BG, SUB);
        row.addView(s);
        if (click != null) {
            TextView chev = new TextView(this);
            chev.setText("›");
            chev.setTextSize(18);
            chev.setTextColor(SettingsUi.MUTED);
            chev.setPadding(dp(6), 0, 0, 0);
            row.addView(chev);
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
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        head.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        // v1203: 组条数改 badge。
        head.addView(SettingsUi.badge(this, n + " 条"));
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
        // v1086: 位置组在 AI 条目之外另挂台账
        // 「家」行与手动设家按钮（见
        // buildHomeSection），空组时不显通用空
        // 文案（家行自带状态说明）。
        boolean placesGroup = "places".equals(key);
        if (n == 0 && !placesGroup) {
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
            if (placesGroup) {
                if (n > 0) {
                    entries.addView(hairline());
                }
                buildHomeSection(entries);
                entries.addView(hairline());
                buildWorkSection(entries);
                entries.addView(hairline());
                buildXinyuSection(entries);
            }
        }
        // v1143: 心语台账按五组归位——日常组挂作
        // 息/账单/订阅/关注/追更，人物组挂常联系
        // 人基线（位置组在上面的 places 分支）。
        if ("daily".equals(key)) {
            entries.addView(hairline());
            buildLedgerSection(entries);
        }
        if ("people".equals(key)) {
            entries.addView(hairline());
            buildPeopleLedgerSection(entries);
            // v1246: 人物组里也留按人记事入口——记忆
            // 本全空时总览卡不建，入口不能只挂总览。
            LinearLayout open = new LinearLayout(this);
            open.setOrientation(LinearLayout.HORIZONTAL);
            open.setGravity(Gravity.CENTER_VERTICAL);
            open.setPadding(0, dp(10), 0, dp(4));
            TextView lab = new TextView(this);
            lab.setText("打开按人记事");
            lab.setTextSize(13.5f);
            lab.setTextColor(TEAL);
            lab.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            open.addView(lab,
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT,
                            1f));
            TextView chev2 = new TextView(this);
            chev2.setText("›");
            chev2.setTextSize(18);
            chev2.setTextColor(TEAL);
            open.addView(chev2);
            open.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivity(
                                    new android.content.Intent(
                                            MemoryActivity.this,
                                            XinyuPeopleActivity.class));
                        }
                    });
            entries.addView(open);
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
                // v1203: 折叠开合落 uistate 记住。
                setGroupOpen(key, open[0]);
                paint.run();
            }
        });
        body.addView(card);
    }

    private void buildHomeSection(LinearLayout box) {
        SharedPreferences p = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        String homeKey = p.getString("homeKey", "");
        String homeText = p.getString("homeText", "");
        String wifiBssid = p.getString(
                "homeWifiBssid", "");
        String wifiSsid = p.getString("homeWifiSsid",
                "");
        boolean hasHome = homeKey != null
                && !homeKey.isEmpty();
        boolean manual = hasHome && homeKey.equals(
                p.getString("homeManualKey", ""));
        boolean wifiRec = manual && wifiBssid != null
                && !wifiBssid.isEmpty();
        if (hasHome) {
            // v1136: 家在但名空/粗时后台补全址名。
            maybeBackfillHomeName();
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView t = new TextView(this);
        StringBuilder sb = new StringBuilder();
        if (hasHome) {
            sb.append("家：");
            if (homeText != null
                    && !homeText.isEmpty()) {
                sb.append(homeText);
            } else {
                sb.append(manual ? "家（手动）"
                        : "家（地名未读到）");
            }
            if (wifiRec) {
                sb.append("\nWiFi：");
                sb.append(wifiSsid != null
                        && !wifiSsid.isEmpty()
                        ? wifiSsid
                        : "已记下（名称未读到）");
            }
        } else {
            sb.append("家：还没定——靠凌晨样本慢慢"
                    + "学，也可以用下面的按钮马上定");
        }
        t.setText(sb.toString());
        t.setTextSize(14);
        t.setTextColor(INK);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        if (manual) {
            // 「手动设定」小标，与条目行「新」标同
            // 款式（青绿圆角白字）。
            TextView nb = new TextView(this);
            nb.setText("手动设定");
            nb.setTextSize(10.5f);
            nb.setTextColor(Color.WHITE);
            nb.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            nb.setPadding(dp(6), dp(1), dp(6), dp(1));
            GradientDrawable nbg =
                    new GradientDrawable();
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
        box.addView(row);
        // v1140: 学习成果辅助行——学习家与判定家
        // 不是同一点时才显示（无手动家时学习家就
        // 是判定家本体、已在上面家行里，不重复）；
        // 有手动家时它只是台账参考，判定不读它。
        String learnKey = p.getString(
                "learnedHomeKey", "");
        if (learnKey != null && !learnKey.isEmpty()
                && !learnKey.equals(homeKey)) {
            String learnText = p.getString(
                    "learnedHomeText", "");
            TextView lt = new TextView(this);
            lt.setText("自动学习："
                    + (learnText != null
                            && !learnText.isEmpty()
                            ? learnText
                            : "（地名未读到）")
                    + (manual ? "（仅作参考，判定以"
                            + "手动设定为准）" : ""));
            lt.setTextSize(12);
            lt.setTextColor(SUB);
            lt.setPadding(0, dp(1), 0, dp(2));
            box.addView(lt);
        }
        // v1146: 证据制判定的学习成果可见可删：
        // 双频补记的 BSSID 集合（可清除，主
        // BSSID 是手动设家时记的、不在此列）+
        // 基站/蓝牙指纹转正数（只展示）。
        {
            String extraBssids = p.getString(
                    "homeWifiBssidSet", "");
            int extraN = 0;
            if (extraBssids != null
                    && !extraBssids.isEmpty()) {
                for (String s : extraBssids
                        .split(",")) {
                    if (!s.trim().isEmpty()) {
                        extraN++;
                    }
                }
            }
            int cellFpN = 0;
            String cellDays = p.getString(
                    "homeCellDays", "");
            if (cellDays != null
                    && !cellDays.isEmpty()) {
                for (String e : cellDays
                        .split(";")) {
                    int eq = e.indexOf('=');
                    if (eq > 0 && e.substring(eq + 1)
                            .split(",")
                            .length >= 3) {
                        cellFpN++;
                    }
                }
            }
            int btFpN = 0;
            String btFp = p.getString("homeBtFp",
                    "");
            if (btFp != null && !btFp.isEmpty()) {
                for (String e : btFp.split(",")) {
                    int eq = e.lastIndexOf('=');
                    if (eq > 0) {
                        try {
                            if (Integer.parseInt(
                                    e.substring(eq + 1)
                                            .trim())
                                    >= 3) {
                                btFpN++;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            if (extraN > 0 || cellFpN > 0
                    || btFpN > 0) {
                LinearLayout erow =
                        new LinearLayout(this);
                erow.setOrientation(
                        LinearLayout.HORIZONTAL);
                erow.setGravity(
                        Gravity.CENTER_VERTICAL);
                erow.setPadding(0, dp(1), 0, dp(2));
                TextView et = new TextView(this);
                StringBuilder esb = new StringBuilder(
                        "到家判定学习：");
                boolean wrote = false;
                if (extraN > 0) {
                    esb.append("多记了 ")
                            .append(extraN)
                            .append(" 个家里 WiFi"
                                    + " 频段");
                    wrote = true;
                }
                if (cellFpN > 0) {
                    if (wrote) {
                        esb.append("；");
                    }
                    esb.append("基站指纹 ")
                            .append(cellFpN)
                            .append(" 个");
                    wrote = true;
                }
                if (btFpN > 0) {
                    if (wrote) {
                        esb.append("；");
                    }
                    esb.append("蓝牙指纹 ")
                            .append(btFpN)
                            .append(" 个");
                }
                et.setText(esb.toString());
                et.setTextSize(12);
                et.setTextColor(SUB);
                erow.addView(et,
                        new LinearLayout.LayoutParams(
                                0, ViewGroup
                                        .LayoutParams
                                        .WRAP_CONTENT,
                                1f));
                if (extraN > 0) {
                    TextView del =
                            new TextView(this);
                    del.setText("清除频段");
                    del.setTextSize(12);
                    del.setTextColor(TEAL);
                    del.setPadding(dp(8), dp(2), 0,
                            dp(2));
                    del.setOnClickListener(
                            new View.OnClickListener() {
                                @Override
                                public void onClick(
                                        View v) {
                                    getSharedPreferences(
                                            "flymebobo_places",
                                            MODE_PRIVATE)
                                            .edit()
                                            .remove(
                                                    "homeWifiBssidSet")
                                            .remove(
                                                    "homeBssidCand")
                                            .commit();
                                    render();
                                }
                            });
                    erow.addView(del);
                }
                box.addView(erow);
            }
        }
        buildRegisterEnvRows(box, p, "home");
        TextView btn = new TextView(this);
        btn.setText(settingHome ? "正在取当前位置…"
                : "将当前位置设为家");
        btn.setTextSize(13.5f);
        btn.setTextColor(TEAL);
        btn.setPadding(0, dp(6), 0, dp(4));
        if (!settingHome) {
            btn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            onSetHomeClicked();
                        }
                    });
        }
        box.addView(btn);
        if (homeHint != null && !homeHint.isEmpty()) {
            TextView h = new TextView(this);
            h.setText(homeHint);
            h.setTextSize(12);
            h.setTextColor(SUB);
            h.setPadding(0, dp(2), 0, dp(8));
            box.addView(h);
        }
    }

    /** v1165: 「登记当前环境」区（家/工作共用，
     * 紧挨判定学习行）：手动登记计数行（与学习
     * 计数分开列，基线只会被重登刷新/重设地点
     * 清除、学习侧删不掉）+ 登记按钮 + 行内反
     * 馈。采集与落盘在 VoiceAnnouncer
     * .registerPlaceEnv（与判定三组取数同源）。 */
    private void buildRegisterEnvRows(
            LinearLayout box, SharedPreferences p,
            final String prefix) {
        // v1169: Man* 键改走 ManRegFile 文件
        // 直读——v1168 收口到 placesPrefs 后
        // 真机实证读侧快照仍旧（见 ManRegFile
        // 头注），绕开 SharedPreferences 内存
        // 视图直接解析盘上 XML；直读失败才
        // 回落 prefs。
        // v1170: 登记账迁册 flymebobo_
        // manreg——直读目标随迁（ManRegFile
        // 内部，含旧册一次性迁移），回落链
        // 改走新册 prefs；传入的 p 是旧册
        // （places），不再作 Man* 回落。
        long regAt;
        String manCell;
        String manWifi;
        String manBt;
        ManRegFile.Reg manFile =
                ManRegFile.read(this, prefix);
        if (manFile != null) {
            regAt = manFile.regAt;
            manCell = manFile.cellFp;
            manWifi = manFile.wifiFp;
            manBt = manFile.btFp;
        } else {
            SharedPreferences mp =
                    ManRegFile.prefs(this);
            if (mp == null) {
                mp = getSharedPreferences(
                        "flymebobo_manreg",
                        MODE_PRIVATE);
            }
            regAt = mp.getLong(
                    prefix + "ManRegAt", 0);
            manCell = mp.getString(
                    prefix + "ManCellFp", "");
            manWifi = mp.getString(
                    prefix + "ManWifiFp", "");
            manBt = mp.getString(
                    prefix + "ManBtFp", "");
        }
        if (regAt > 0) {
            TextView mt = new TextView(this);
            mt.setText("手动登记：基站 "
                    + countCsv(manCell)
                    + " 个、WiFi "
                    + countCsv(manWifi)
                    + " 个、蓝牙 "
                    + countCsv(manBt)
                    + " 个（"
                    + new java.text.SimpleDateFormat(
                            "MM-dd HH:mm",
                            java.util.Locale.US)
                            .format(new java.util.Date(
                                    regAt))
                    + " 登记，判定时直接算数）");
            mt.setTextSize(12);
            mt.setTextColor(SUB);
            mt.setPadding(0, dp(1), 0, dp(2));
            box.addView(mt);
        }
        final boolean busy = "home".equals(prefix)
                ? registeringHome : registeringWork;
        TextView btn = new TextView(this);
        btn.setText(busy ? "正在登记当前环境…"
                : "登记当前环境");
        btn.setTextSize(13.5f);
        btn.setTextColor(TEAL);
        btn.setPadding(0, dp(6), 0, dp(4));
        if (!busy) {
            btn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            onRegisterEnvClicked(
                                    prefix);
                        }
                    });
        }
        box.addView(btn);
        String hint = "home".equals(prefix)
                ? homeRegHint : workRegHint;
        if (hint != null && !hint.isEmpty()) {
            TextView h = new TextView(this);
            h.setText(hint);
            h.setTextSize(12);
            h.setTextColor(SUB);
            h.setPadding(0, dp(2), 0, dp(8));
            box.addView(h);
        }
    }

    private static int countCsv(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        int n = 0;
        for (String e : s.split(",")) {
            if (!e.trim().isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** v1165: 点「登记当前环境」——后台线程采
     * 集落盘，回来把逐组计数写进行内反馈：采
     * 到几个写几个，某组 0 就如实说没采到并
     * 给可能原因，不许含糊成一句「已登记」。 */
    private void onRegisterEnvClicked(
            final String prefix) {
        final boolean home = "home".equals(prefix);
        if (home) {
            registeringHome = true;
            homeRegHint = null;
        } else {
            registeringWork = true;
            workRegHint = null;
        }
        setGroupOpen("places", true);
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int[] r = VoiceAnnouncer
                        .registerPlaceEnv(
                                MemoryActivity.this,
                                prefix);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        String text;
                        if (r == null) {
                            text = "登记没成功，等一会"
                                    + "儿再点一次";
                        } else {
                            StringBuilder sb =
                                    new StringBuilder(
                                            "已登记当前"
                                                    + "环境：基站 ");
                            sb.append(r[0])
                                    .append(" 个、WiFi ")
                                    .append(r[1])
                                    .append(" 个、蓝牙 ")
                                    .append(r[2])
                                    .append(" 个");
                            if (r[0] == 0) {
                                sb.append("；基站没采"
                                        + "到（可能没信号"
                                        + "或缺定位权限）");
                            }
                            if (r[1] == 0) {
                                sb.append("；WiFi 没"
                                        + "采到（可能没开 "
                                        + "WiFi 或附近没"
                                        + "信号）");
                            }
                            if (r[2] == 0) {
                                sb.append("；蓝牙没采"
                                        + "到（附近没有已"
                                        + "连接或可见的设"
                                        + "备）");
                            }
                            text = sb.toString();
                        }
                        if (home) {
                            registeringHome = false;
                            homeRegHint = text;
                        } else {
                            registeringWork = false;
                            workRegHint = text;
                        }
                        setGroupOpen("places", true);
                        render();
                    }
                });
            }
        }, "register-env").start();
    }

    /** v1086: 点「将当前位置设为家」——没定位权
     * 限先申请（授权后需再点一次，行内提示说
     * 清）；有权限则后台线程调 MorningReceiver
     * .setHomeHere（取点 + 反查地名 + 记 WiFi +
     * 落台账），回来刷行内提示并重渲染，家行即
     * 时可见。
     * v1171: 设家与登记二合一（wei 定）——
     * setHomeHere 成功落账后在同一后台线程
     * 里紧接着 registerPlaceEnv("home")，
     * 先设身份（清旧基线照旧）再登记新基
     * 线，中间不留空窗；反馈一行合并。设
     * 家失败则不登记、沿原失败文案。
     * v1251: 收进 PlaceRegister 共用 helper（与
     * MainActivity 地址行、XinyuEnhActivity 锚点
     * 「设定」同一份：精确定位校验 → 后台登记 →
     * 回主线程回调）；行内提示/设定中态照旧。 */
    private void onSetHomeClicked() {
        PlaceRegister.register(this, "home",
                new PlaceRegister.Callback() {
                    @Override public void onSetting() {
                        settingHome = true;
                        homeHint = null;
                        setGroupOpen("places", true);
                        render();
                    }

                    @Override public void onNeedPermission(
                            String hint) {
                        homeHint = hint;
                        render();
                    }

                    @Override public void onDone(int code,
                            MorningReceiver.HomeHere out,
                            int[] reg, String hint) {
                        settingHome = false;
                        homeHint = hint;
                        setGroupOpen("places", true);
                        render();
                    }
                });
    }

    /** v1141: 位置组里的「工作」行 + 「将当前
     * 位置设为工作」按钮 + 学到的下班/通勤数
     * ——与家行同构：工作真账在 flymebobo_
     * places 台账（workKey 等，与下班学习/通
     * 勤/下班提醒判定同源）。手动设的工作带
     * 「手动设定」标并显示记下的 WiFi；学习成
     * 果（learnedWorkKey）与判定工作不是同一
     * 点时以「自动学习」辅助行展示，不冒充、
     * 不覆盖手动条目（与家同一套手动优先规
     * 矩）。通常下班与通勤数是活估计（近 14
     * 天，样本 <3 天只报进度、不下结论）。 */
    private void buildWorkSection(LinearLayout box) {
        SharedPreferences p = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        String workKey = p.getString("workKey", "");
        String workText = p.getString("workText",
                "");
        String wifiBssid = p.getString(
                "workWifiBssid", "");
        String wifiSsid = p.getString(
                "workWifiSsid", "");
        boolean hasWork = workKey != null
                && !workKey.isEmpty();
        boolean manual = hasWork && workKey.equals(
                p.getString("workManualKey", ""));
        boolean wifiRec = manual && wifiBssid != null
                && !wifiBssid.isEmpty();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView t = new TextView(this);
        StringBuilder sb = new StringBuilder();
        if (hasWork) {
            sb.append("工作：");
            if (workText != null
                    && !workText.isEmpty()) {
                sb.append(workText);
            } else {
                sb.append(manual ? "工作（手动）"
                        : "工作（地名未读到）");
            }
            if (wifiRec) {
                sb.append("\nWiFi：");
                sb.append(wifiSsid != null
                        && !wifiSsid.isEmpty()
                        ? wifiSsid
                        : "已记下（名称未读到）");
            }
        } else {
            sb.append("工作：还没定——白天常驻的"
                    + "地点会慢慢学，也可以用下面的"
                    + "按钮马上定");
        }
        t.setText(sb.toString());
        t.setTextSize(14);
        t.setTextColor(INK);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        if (manual) {
            TextView nb = new TextView(this);
            nb.setText("手动设定");
            nb.setTextSize(10.5f);
            nb.setTextColor(Color.WHITE);
            nb.setTypeface(Typeface.DEFAULT,
                    Typeface.BOLD);
            nb.setPadding(dp(6), dp(1), dp(6), dp(1));
            GradientDrawable nbg =
                    new GradientDrawable();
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
        box.addView(row);
        // 学习成果辅助行（与家同规矩）。
        String learnKey = p.getString(
                "learnedWorkKey", "");
        if (learnKey != null && !learnKey.isEmpty()
                && !learnKey.equals(workKey)) {
            String learnText = p.getString(
                    "learnedWorkText", "");
            TextView lt = new TextView(this);
            lt.setText("自动学习："
                    + (learnText != null
                            && !learnText.isEmpty()
                            ? learnText
                            : "（地名未读到）")
                    + (manual ? "（仅作参考，判定以"
                            + "手动设定为准）" : ""));
            lt.setTextSize(12);
            lt.setTextColor(SUB);
            lt.setPadding(0, dp(1), 0, dp(2));
            box.addView(lt);
        }
        // 学到的下班时间（活估计，样本门槛 3 天）。
        int offSamples = p.getInt("workOffSamples",
                0);
        int offUsual = p.getInt("workOffUsualMin",
                -1);
        if (offSamples >= 3 && offUsual >= 0) {
            TextView ot = new TextView(this);
            ot.setText("通常下班："
                    + minHhmm(offUsual)
                    + " 左右（近 14 天 " + offSamples
                    + " 天样本）");
            ot.setTextSize(12);
            ot.setTextColor(SUB);
            ot.setPadding(0, dp(1), 0, dp(2));
            box.addView(ot);
        } else if (offSamples > 0) {
            TextView ot = new TextView(this);
            ot.setText("通常下班：还在学（已记 "
                    + offSamples + " 天，满 3 天开始"
                    + "估）");
            ot.setTextSize(12);
            ot.setTextColor(SUB);
            ot.setPadding(0, dp(1), 0, dp(2));
            box.addView(ot);
        }
        // 学到的通勤数（同门槛；本版只展示）。
        int cSamples = p.getInt("commuteSamples",
                0);
        if (cSamples >= 3) {
            StringBuilder cb = new StringBuilder(
                    "通勤：");
            int out = p.getInt("commuteOutUsualMin",
                    -1);
            int hwDur = p.getInt("commuteHwDurMin",
                    -1);
            int whDur = p.getInt("commuteWhDurMin",
                    -1);
            int homeArr = p.getInt(
                    "commuteHomeArrUsualMin", -1);
            boolean any = false;
            if (out >= 0) {
                cb.append("通常 ").append(
                        minHhmm(out)).append(" 出发");
                any = true;
            }
            if (hwDur > 0) {
                cb.append(any ? " · " : "")
                        .append("约 ").append(hwDur)
                        .append(" 分钟到公司");
                any = true;
            }
            if (homeArr >= 0) {
                cb.append(any ? "；" : "")
                        .append("通常 ")
                        .append(minHhmm(homeArr))
                        .append(" 到家");
                any = true;
            }
            if (whDur > 0) {
                cb.append(any ? " · " : "")
                        .append("路上约 ").append(whDur)
                        .append(" 分钟");
                any = true;
            }
            if (any) {
                cb.append("（近 14 天 ")
                        .append(cSamples)
                        .append(" 天样本）");
                TextView ct = new TextView(this);
                ct.setText(cb.toString());
                ct.setTextSize(12);
                ct.setTextColor(SUB);
                ct.setPadding(0, dp(1), 0, dp(2));
                box.addView(ct);
            }
        } else if (cSamples > 0) {
            TextView ct = new TextView(this);
            ct.setText("通勤：还在学（已记 "
                    + cSamples + " 天）");
            ct.setTextSize(12);
            ct.setTextColor(SUB);
            ct.setPadding(0, dp(1), 0, dp(2));
            box.addView(ct);
        }
        buildRegisterEnvRows(box, p, "work");
        TextView btn = new TextView(this);
        btn.setText(settingWork ? "正在取当前位置…"
                : "将当前位置设为工作");
        btn.setTextSize(13.5f);
        btn.setTextColor(TEAL);
        btn.setPadding(0, dp(6), 0, dp(4));
        if (!settingWork) {
            btn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            onSetWorkClicked();
                        }
                    });
        }
        box.addView(btn);
        if (workHint != null && !workHint.isEmpty()) {
            TextView h = new TextView(this);
            h.setText(workHint);
            h.setTextSize(12);
            h.setTextColor(SUB);
            h.setPadding(0, dp(2), 0, dp(8));
            box.addView(h);
        }
    }

    private static String minHhmm(int min) {
        if (min < 0) {
            return "--:--";
        }
        return String.format(
                java.util.Locale.US, "%02d:%02d",
                min / 60, min % 60);
    }

    /** v1141: 点「将当前位置设为工作」——与设
     * 家同一套流程（没精确授权先拦下明说；有
     * 权限后台线程调 MorningReceiver.setWork-
     * Here），回来刷行内提示并重渲染。结果码
     * 与设家共用。 */
    private void onSetWorkClicked() {
        // v1251: 收进 PlaceRegister 共用 helper（与
        // 设家同款：设工作成功后同一线程紧接着登记
        // 当前环境，失败不登记；行内提示/设定中态照旧）。
        PlaceRegister.register(this, "work",
                new PlaceRegister.Callback() {
                    @Override public void onSetting() {
                        settingWork = true;
                        workHint = null;
                        setGroupOpen("places", true);
                        render();
                    }

                    @Override public void onNeedPermission(
                            String hint) {
                        workHint = hint;
                        render();
                    }

                    @Override public void onDone(int code,
                            MorningReceiver.HomeHere out,
                            int[] reg, String hint) {
                        settingWork = false;
                        workHint = hint;
                        setGroupOpen("places", true);
                        render();
                    }
                });
    }



    // ---------- v1143: 心语台账在记忆本的账面 ----------

    private String ledgerDate(long ts) {
        if (ts <= 0) {
            return "";
        }
        return new SimpleDateFormat("M月d日",
                java.util.Locale.CHINA)
                        .format(new java.util.Date(ts));
    }

    private void ledgerHead(LinearLayout box, String text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextSize(14);
        h.setTextColor(INK);
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        h.setPadding(0, dp(10), 0, dp(2));
        box.addView(h);
    }

    private View ledgerRow(String title, String sub,
            final Runnable onDelete) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView t = new TextView(this);
        t.setText(title + (sub == null || sub.isEmpty()
                ? "" : "\n" + sub));
        t.setTextSize(14);
        t.setTextColor(INK);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        if (onDelete != null) {
            TextView del = new TextView(this);
            del.setText("删除");
            del.setTextSize(13);
            del.setTextColor(SUB);
            del.setPadding(dp(10), dp(4), 0, dp(4));
            del.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            onDelete.run();
                            render();
                        }
                    });
            row.addView(del);
        }
        return row;
    }

    private org.json.JSONArray placesArr(
            SharedPreferences p, String key) {
        try {
            return new org.json.JSONArray(
                    p.getString(key, "[]"));
        } catch (Throwable t) {
            return new org.json.JSONArray();
        }
    }

    private void placesSaveArr(SharedPreferences p,
            String key, org.json.JSONArray arr) {
        p.edit().putString(key, arr.toString()).apply();
    }

    /** 位置组尾：心语学到的总览 + 取件点 + 纠正账。 */
    private void buildXinyuSection(LinearLayout box) {
        SharedPreferences p = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        ledgerHead(box, "心语学到的");
        String facts = MorningReceiver.xinyuFactsText(
                this);
        TextView ov = new TextView(this);
        ov.setText(facts.isEmpty()
                ? "心语引擎还在学（样本攒够才会开口，学到的都记在这里）"
                : facts);
        ov.setTextSize(13.5f);
        ov.setTextColor(SUB);
        ov.setPadding(0, dp(2), 0, dp(6));
        box.addView(ov);
        final org.json.JSONArray points = placesArr(p,
                "pickupPoints");
        for (int i = 0; i < points.length(); i++) {
            final org.json.JSONObject pt =
                    points.optJSONObject(i);
            if (pt == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow(
                    "取件点 · " + pt.optString("name"),
                    "用过 " + pt.optInt("uses", 0)
                            + " 次 · 最近 "
                            + ledgerDate(pt.optLong(
                                    "lastTs", 0)),
                    new Runnable() {
                        @Override
                        public void run() {
                            String nm = pt.optString(
                                    "name");
                            points.remove(idx);
                            placesSaveArr(
                                    getSharedPreferences(
                                            "flymebobo_places",
                                            MODE_PRIVATE),
                                    "pickupPoints", points);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "pickup", nm);
                        }
                    }));
        }
        org.json.JSONArray corr = placesArr(p,
                "xinyuCorrections");
        if (corr.length() > 0) {
            ledgerHead(box, "已自动纠正");
            for (int i = corr.length() - 1; i >= 0;
                    i--) {
                org.json.JSONObject co =
                        corr.optJSONObject(i);
                if (co == null) {
                    continue;
                }
                box.addView(ledgerRow(
                        co.optString("label") + "："
                                + co.optString("from")
                                + " → "
                                + co.optString("to"),
                        ledgerDate(co.optLong("ts", 0))
                                + " · "
                                + co.optString("why"),
                        null));
            }
        }
    }

    /** 日常组尾：作息结论 + 账单/订阅/关注/追更台账。 */
    private void buildLedgerSection(LinearLayout box) {
        final SharedPreferences p = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        ledgerHead(box, "心语台账（自动学习）");
        int ml = p.getInt("mealLunchUsualMin", -1);
        if (ml >= 0) {
            box.addView(ledgerRow("午饭点 "
                            + MorningReceiver.hhmm(ml),
                    "样本 " + p.getInt("mealLunchSamples", 0)
                            + " 次 · 在司外出段学得",
                    new Runnable() {
                        @Override
                        public void run() {
                            p.edit().remove(
                                    "mealLunchUsualMin")
                                    .remove("mealLunchSamples")
                                    .apply();
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "routine", "mealLunch");
                        }
                    }));
        }
        int md = p.getInt("mealDinnerUsualMin", -1);
        if (md >= 0) {
            box.addView(ledgerRow("晚饭点 "
                            + MorningReceiver.hhmm(md),
                    "样本 " + p.getInt("mealDinnerSamples",
                            0) + " 次 · 傍晚外出段学得",
                    new Runnable() {
                        @Override
                        public void run() {
                            p.edit().remove(
                                    "mealDinnerUsualMin")
                                    .remove(
                                            "mealDinnerSamples")
                                    .apply();
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "routine", "mealDinner");
                        }
                    }));
        }
        int bed = MorningReceiver.learnedBedtimeMin(p);
        if (bed > 0) {
            box.addView(ledgerRow("通常睡点 "
                            + MorningReceiver.hhmm(
                                    bed % 1440),
                    "由活跃节奏学得（样本不足时不驱动提醒）",
                    null));
        }
        final org.json.JSONArray bills = placesArr(p,
                "billLedger");
        for (int i = 0; i < bills.length(); i++) {
            final org.json.JSONObject b =
                    bills.optJSONObject(i);
            if (b == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow("账单 · "
                            + b.optString("obj"),
                    "每月约 " + b.optInt("dueDay", 0)
                            + " 号 · " + b.optInt("months", 0)
                            + " 期样本 · 最近 "
                            + ledgerDate(b.optLong("lastTs",
                                    0)),
                    new Runnable() {
                        @Override
                        public void run() {
                            String obj = b.optString(
                                    "obj");
                            bills.remove(idx);
                            placesSaveArr(p, "billLedger",
                                    bills);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "bill", obj);
                        }
                    }));
        }
        final org.json.JSONArray subs = placesArr(p,
                "subLedger");
        for (int i = 0; i < subs.length(); i++) {
            final org.json.JSONObject s =
                    subs.optJSONObject(i);
            if (s == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow("订阅 · "
                            + s.optString("obj"),
                    "金额 " + s.optString("amount")
                            + " · 约 " + s.optInt(
                                    "intervalDays", 0)
                            + " 天一期 · 下一期 "
                            + ledgerDate(s.optLong(
                                    "nextTs", 0)),
                    new Runnable() {
                        @Override
                        public void run() {
                            String obj = s.optString(
                                    "obj");
                            subs.remove(idx);
                            placesSaveArr(p, "subLedger",
                                    subs);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "sub", obj);
                        }
                    }));
        }
        final org.json.JSONArray watch = placesArr(p,
                "watchLedger");
        for (int i = 0; i < watch.length(); i++) {
            final org.json.JSONObject w =
                    watch.optJSONObject(i);
            if (w == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow("关注商品 · "
                            + w.optString("name"),
                    w.optString("platform") + " · 关注自 "
                            + ledgerDate(w.optLong(
                                    "firstTs", 0))
                            + " · 已降 " + w.optInt("drops",
                                    0)
                            + " 次 · 累计降幅约 "
                            + Math.round(w.optDouble(
                                    "cumDropPct", 0))
                            + "%",
                    new Runnable() {
                        @Override
                        public void run() {
                            String key = w.optString(
                                    "key");
                            watch.remove(idx);
                            placesSaveArr(p, "watchLedger",
                                    watch);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "watch", key);
                        }
                    }));
        }
        final org.json.JSONArray follows = placesArr(p,
                "followLedger");
        for (int i = 0; i < follows.length(); i++) {
            final org.json.JSONObject f =
                    follows.optJSONObject(i);
            if (f == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow(
                    ("singer".equals(f.optString("kind"))
                            ? "常听歌手 · " : "在追的剧 · ")
                            + f.optString("name"),
                    "信号 " + countEvents(f) + " 次 · 最近 "
                            + ledgerDate(f.optLong("lastTs",
                                    0)),
                    new Runnable() {
                        @Override
                        public void run() {
                            String nm = f.optString(
                                    "name");
                            follows.remove(idx);
                            placesSaveArr(p, "followLedger",
                                    follows);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "follow", nm);
                        }
                    }));
        }
        org.json.JSONArray returns = placesArr(p,
                "returnLedger");
        for (int i = 0; i < returns.length(); i++) {
            org.json.JSONObject r =
                    returns.optJSONObject(i);
            if (r == null || r.optBoolean("acted")) {
                continue;
            }
            box.addView(ledgerRow("退货期 · "
                            + r.optString("label"),
                    "期限 " + ledgerDate(r.optLong(
                            "deadline", 0))
                            + "（照订单通知原文）",
                    null));
        }
    }

    private int countEvents(org.json.JSONObject e) {
        org.json.JSONArray ev = e.optJSONArray("events");
        return ev == null ? 0 : ev.length();
    }

    /** 人物组尾：常联系人基线（消息+通话频次）。 */
    private void buildPeopleLedgerSection(
            LinearLayout box) {
        final SharedPreferences p = getSharedPreferences(
                "flymebobo_places", MODE_PRIVATE);
        final org.json.JSONArray people = placesArr(p,
                "peopleLedger");
        if (people.length() == 0) {
            return;
        }
        ledgerHead(box, "常联系人基线（心语学到的）");
        for (int i = 0; i < people.length(); i++) {
            final org.json.JSONObject pe =
                    people.optJSONObject(i);
            if (pe == null) {
                continue;
            }
            final int idx = i;
            box.addView(ledgerRow(pe.optString("name"),
                    "往来 " + pe.optInt("count", 0)
                            + " 次 · 通常约 "
                            + Math.round(pe.optDouble(
                                    "medianGapH", 0))
                            + " 小时一回 · 最近 "
                            + ledgerDate(pe.optLong("lastTs",
                                    0)),
                    new Runnable() {
                        @Override
                        public void run() {
                            String nm = pe.optString(
                                    "name");
                            people.remove(idx);
                            placesSaveArr(p, "peopleLedger",
                                    people);
                            MorningReceiver.xinyuBlock(
                                    MemoryActivity.this,
                                    "people", nm);
                        }
                    }));
        }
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
                    // v1143: 购物习惯条目删除联动——
                    // 台账同步摘除 + 进纠正拦截账，
                    // 学习侧不许把同一条学回来。
                    JSONObject cur = a.optJSONObject(idx);
                    String shopKey = cur == null ? ""
                            : cur.optString("shopKey", "");
                    // v1202: 删过不学回（拦截账）。
                    if (cur != null) {
                        XinyuEnh.deleteMemMark(
                                MemoryActivity.this, key,
                                cur.optString("text", ""));
                    }
                    a.remove(idx);
                    AiMemory.save(MemoryActivity.this,
                            mem);
                    if (!shopKey.isEmpty()) {
                        SharedPreferences pl =
                                getSharedPreferences(
                                        "flymebobo_places",
                                        MODE_PRIVATE);
                        org.json.JSONArray sl =
                                placesArr(pl, "shopLedger");
                        for (int i = sl.length() - 1;
                                i >= 0; i--) {
                            org.json.JSONObject so =
                                    sl.optJSONObject(i);
                            if (so != null && shopKey
                                    .equals(so.optString(
                                            "key"))) {
                                sl.remove(i);
                            }
                        }
                        placesSaveArr(pl, "shopLedger",
                                sl);
                        MorningReceiver.xinyuBlock(
                                MemoryActivity.this,
                                "shop", shopKey);
                    }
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
                // v1203: 清空确认换底部弹窗
                // showConfirm(danger)。
                SettingsUi.showConfirm(
                        MemoryActivity.this,
                        "清空记忆本",
                        "记下的事会全部删掉，"
                                + "删了找不回来。",
                        "清空", true,
                        new Runnable() {
                            @Override
                            public void run() {
                                AiMemory.save(
                                        MemoryActivity.this,
                                        AiMemory.empty());
                                render();
                                Toast.makeText(
                                        MemoryActivity.this,
                                        "已清空",
                                        Toast.LENGTH_SHORT)
                                        .show();
                            }
                        });
            }
        });
        body.addView(clear);
    }

    @Override
    public void onRequestPermissionsResult(int req,
            String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms,
                results);
        if (req == REQ_LOC_REASK) {
            // v1136: 一次性重申请结果回执一行（授
            // 予/拒绝/被压住都记，便于对账）。
            boolean fine = checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED;
            boolean coarse = checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED;
            FileLog.i("LocPerm reask1136 result fine="
                    + (fine ? "granted" : "denied")
                    + " coarse="
                    + (coarse ? "granted" : "denied"));
            render();
            return;
        }
        if (req == REQ_LOCATION || req == REQ_CALENDAR) {
            render();
        }
    }
}
