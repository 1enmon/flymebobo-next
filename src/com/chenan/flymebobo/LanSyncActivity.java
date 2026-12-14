package com.chenan.flymebobo;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * flymebobo v1081 — 局域网面板同步设置页（wei 定
 * 版，设计 = panel-sync-preview.html）：
 *
 * 同一 WiFi 下两台装了煤气泡的设备自动发现、互相
 * 同步普通通知的面板行：到达 / 已读 / 清除 / 收
 * 纳四种事件双向传播，离线重连补合。只局域网、
 * 不配对不绑定；信息卡、音乐不同步；同步来的行
 * 只进面板、不闪不响，标来源机型名，点开只标已
 * 读、不跨设备打开。
 *
 * 本页只有三件事：总开关（默认关，写 prefs
 * lanSync + 镜像 + ACTION_LANSYNC_TOGGLE 广播，
 * 引擎在 App 进程的 LanSync 里启停）、连接状态
 * 一行、已发现设备列表。关着时引擎不扫描不监
 * 听，本页状态行只报「未开启」。
 *
 * v1163: 总开关同卡新增「同步方向」行（双向 /
 * 只发送 / 只接收，写 prefs lanSyncDir，引擎每
 * 个门点现读）——只管通知同步链，配置共享段在
 * 动态区的自家卡里、不受方向影响。
 */
public class LanSyncActivity extends Activity {

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int HAIR = SettingsUi.LINE;
    private static final int PAGE_BG = SettingsUi.BG;
    private static final int CARD_BG = Color.WHITE;

    private LinearLayout dynamicBox;
    private KaiSwitch toggleTrack;
    private final Handler ui = new Handler(
            Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            rebuildDynamic();
            ui.postDelayed(this, 2000);
        }
    };

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // v1082 打开路径日志锚：step 1→4 逐步打，
        // 哪一步之后断了就崩在哪一段（FileLog 与
        // 引擎同落点，导出日志可查）。
        FileLog.i("LanSync UI open step 1: onCreate");
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("面板同步");

        ScrollView root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);

        buildHeader(box);
        buildSwitchCard(box);
        dynamicBox = new LinearLayout(this);
        dynamicBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(dynamicBox);
        buildNoteCard(box);
        FileLog.i("LanSync UI open step 2: static built");
        FileLog.i("LanSync UI open step 3: rebuildDynamic");
        rebuildDynamic();
        FileLog.i("LanSync UI open step 4: onCreate done");
    }

    @Override
    protected void onResume() {
        super.onResume();
        paintToggle(LanSync.isEnabled(this));
        paintDirRow();
        rebuildDynamic();
        ui.removeCallbacks(ticker);
        ui.postDelayed(ticker, 2000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
    }

    // ————— 页头 —————

    private void buildHeader(LinearLayout box) {
        // v1203: 页头按 SettingsUi.header 重排
        // （36 白返回钮 + 标题列，副文进标题列）。
        LinearLayout row = SettingsUi.header(this,
                "面板同步",
                "同一 WiFi 下，与其他设备互通普通通知");
        row.setPadding(0, 0, 0, dp(14));
        box.addView(row);
    }

    // ————— 总开关卡 —————

    private void buildSwitchCard(LinearLayout box) {
        LinearLayout card = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("局域网同步");
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        texts.addView(t);
        TextView d = new TextView(this);
        d.setText("同网设备自动发现、互相同步，不用配对");
        d.setTextSize(12.5f);
        d.setTextColor(SUB);
        d.setPadding(0, dp(2), dp(8), 0);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v1097: 总开关收编 KaiSwitch 单一组件。
        toggleTrack = new KaiSwitch(this);
        toggleTrack.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setSyncEnabled(
                                !LanSync.isEnabled(
                                        LanSyncActivity.this));
                    }
                });
        // v1203: 开关 48×28（预览定版）。
        row.addView(toggleTrack,
                new LinearLayout.LayoutParams(
                        dp(46), dp(27) /*v1206 A案46x27*/));
        card.addView(row);
        // v1163: 同步方向行与总开关同卡（wei 定：
        // 方向限定就放在同步这张卡里）。
        card.addView(hairLine());
        buildDirRow(card);
        box.addView(card);
    }

    // ————— 同步方向（v1163） —————

    private TextView dirValue;
    private TextView dirDesc;

    private void buildDirRow(LinearLayout card) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("同步方向");
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        texts.addView(t);
        dirDesc = new TextView(this);
        dirDesc.setTextSize(12.5f);
        dirDesc.setTextColor(SUB);
        dirDesc.setPadding(0, dp(2), dp(8), 0);
        texts.addView(dirDesc);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dirValue = new TextView(this);
        dirValue.setTextSize(13);
        dirValue.setTextColor(TEAL);
        row.addView(dirValue);
        // v1203: 可点行右侧补 ›。
        row.addView(chev());
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDirection();
            }
        });
        row.setPadding(0, dp(4), 0, dp(4));
        paintDirRow();
        card.addView(row);
    }

    /** v1203: 可点行右侧 ›（弱字色）。 */
    private TextView chev() {
        TextView c = new TextView(this);
        c.setText("›");
        c.setTextSize(18);
        c.setTextColor(SettingsUi.MUTED);
        c.setPadding(dp(6), 0, 0, 0);
        return c;
    }

    private void paintDirRow() {
        if (dirValue == null || dirDesc == null) {
            return;
        }
        int d = LanSync.direction(this);
        dirValue.setText(d == LanSync.DIR_SEND_ONLY
                ? "只发送"
                : d == LanSync.DIR_RECV_ONLY
                        ? "只接收" : "双向");
        dirDesc.setText(d == LanSync.DIR_SEND_ONLY
                ? "只把本机通知发给对方，不收对方的"
                : d == LanSync.DIR_RECV_ONLY
                        ? "只收对方的通知进面板，本机的不发出去"
                        : "本机与对方的通知互相同步");
    }

    private void pickDirection() {
        // v1203: 方向选择换底部弹窗 showPicker——
        // 当前值标「当前」badge 置顶 + ✓，其余
        // 按原序跟后。方向常量同序：0 双向 /
        // 1 只发送 / 2 只接收（行为不变）。
        final String[] labels = {"双向", "只发送",
                "只接收"};
        final String[] subs = {"互相同步",
                "本机 → 对方", "对方 → 本机"};
        int cur = LanSync.direction(this);
        if (cur < 0 || cur > 2) {
            cur = 0;
        }
        List<SettingsUi.PickItem> items =
                new ArrayList<>();
        int[] order = {cur, (cur + 1) % 3,
                (cur + 2) % 3};
        // 置顶当前后其余恢复原序（0/1/2 序）。
        order[1] = cur == 0 ? 1 : 0;
        order[2] = cur == 2 ? 1 : 2;
        for (int idx : order) {
            final int which = idx;
            boolean isCur = which == cur;
            items.add(new SettingsUi.PickItem(
                    labels[which], subs[which],
                    isCur ? "当前" : "", isCur,
                    new Runnable() {
                        @Override
                        public void run() {
                            LanSync.setDirection(
                                    LanSyncActivity.this,
                                    which);
                            try {
                                SettingsStore.saveAll(
                                        LanSyncActivity.this);
                            } catch (Throwable ignored) {
                            }
                            paintDirRow();
                        }
                    }));
        }
        List<SettingsUi.PickSection> secs =
                new ArrayList<>();
        secs.add(new SettingsUi.PickSection("", items));
        SettingsUi.showPicker(this, "同步方向", null,
                secs, null, null);
    }

    private void paintToggle(boolean on) {
        if (toggleTrack == null) {
            return;
        }
        toggleTrack.setOn(on);
    }

    private void setSyncEnabled(boolean on) {
        try {
            getSharedPreferences("flymebobo_features",
                    MODE_PRIVATE).edit()
                    .putBoolean("lanSync", on).commit();
        } catch (Throwable ignored) {
        }
        try {
            SettingsStore.saveAll(this);
        } catch (Throwable ignored) {
        }
        try {
            Intent it = new Intent(
                    NotificationService.ACTION_LANSYNC_TOGGLE);
            it.setPackage(getPackageName());
            it.putExtra("on", on);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        paintToggle(on);
        rebuildDynamic();
    }

    // ————— 状态 + 设备（动态区，2 秒一刷） —————

    /** 行字段防御读取：契约外的短行/空值一律回空
     * 串，渲染永不因字段缺位抛异常（v1082）。 */
    private static String cell(String[] r, int i) {
        return r != null && i < r.length && r[i] != null
                ? r[i] : "";
    }

    private void rebuildDynamic() {
        if (dynamicBox == null) {
            return;
        }
        // v1082 fail-open：状态段与设备段各自包住，
        // 任一段读引擎状态抛了只降级成本段的兜底
        // 文案，整页与其余段落照常——本方法从此不
        // 向外抛（onCreate/onResume/2 秒 ticker 三
        // 个调用点同受益）。v1081 的真凶（peersForUi
        // 三元素 vs 本页四元素读 r[3] 越界）已在
        // LanSync 侧对齐契约，这里再加双保险。
        try {
            dynamicBox.removeAllViews();
            // 状态行
            LinearLayout statusCard = card();
            TextView st = new TextView(this);
            st.setText(LanSync.statusLine(this));
            st.setTextSize(13.5f);
            st.setTextColor(INK);
            statusCard.addView(st);
            TextView hint = new TextView(this);
            hint.setText(LanSync.isEnabled(this)
                    ? "把另一台设备也打开这个开关，通知就会互通。"
                    : "打开上面的开关才会开始扫描与同步。");
            hint.setTextSize(12);
            hint.setTextColor(SUB);
            hint.setPadding(0, dp(3), 0, 0);
            statusCard.addView(hint);
            dynamicBox.addView(statusCard);
        } catch (Throwable t) {
            FileLog.i("LanSync UI status fail: " + t);
            try {
                dynamicBox.removeAllViews();
                LinearLayout statusCard = card();
                TextView st = new TextView(this);
                st.setText("状态读取失败，稍后自动重试");
                st.setTextSize(13.5f);
                st.setTextColor(INK);
                statusCard.addView(st);
                dynamicBox.addView(statusCard);
            } catch (Throwable ignored) {
            }
        }
        try {
            // 设备列表
            TextView sec = new TextView(this);
            sec.setText("已发现的设备");
            // v1203: 节标签 14.5 粗。
            sec.setTextSize(14.5f);
            sec.setTextColor(INK);
            sec.setTypeface(android.graphics.Typeface
                    .DEFAULT_BOLD);
            sec.setPadding(dp(2), dp(14), 0, dp(6));
            dynamicBox.addView(sec);
            LinearLayout devCard = card();
            List<String[]> rows = LanSync.peersForUi(this);
            for (int i = 0; i < rows.size(); i++) {
                String[] r = rows.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView dot = new TextView(this);
                boolean online = "1".equals(cell(r, 2));
                dot.setText("●");
                dot.setTextSize(10);
                dot.setTextColor("self".equals(cell(r, 0))
                        ? TEAL
                        : online ? TEAL
                                : Color.rgb(203, 213, 225));
                dot.setPadding(0, 0, dp(8), 0);
                row.addView(dot);
                TextView name = new TextView(this);
                name.setText(cell(r, 1));
                name.setTextSize(14);
                name.setTextColor(INK);
                row.addView(name, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                TextView tail = new TextView(this);
                tail.setText(cell(r, 3));
                tail.setTextSize(12);
                tail.setTextColor(SUB);
                row.addView(tail);
                devCard.addView(row);
                if (i + 1 < rows.size()) {
                    View line = new View(this);
                    line.setBackgroundColor(HAIR);
                    LinearLayout.LayoutParams lp =
                            new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT, 1);
                    lp.topMargin = dp(9);
                    lp.bottomMargin = dp(9);
                    devCard.addView(line, lp);
                }
            }
            dynamicBox.addView(devCard);
        } catch (Throwable t) {
            FileLog.i("LanSync UI devices fail: " + t);
            try {
                LinearLayout devCard = card();
                TextView tv = new TextView(this);
                tv.setText("设备列表读取失败");
                tv.setTextSize(13.5f);
                tv.setTextColor(INK);
                devCard.addView(tv);
                dynamicBox.addView(devCard);
            } catch (Throwable ignored) {
            }
        }
        buildShareSection();
    }

    // ————— 配置共享（v1150） —————

    private LinearLayout actionRow(String title,
            String value, String desc,
            View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(INK);
        t.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        texts.addView(t);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12.5f);
        d.setTextColor(SUB);
        d.setPadding(0, dp(2), dp(8), 0);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(13);
        v.setTextColor(TEAL);
        row.addView(v);
        if (click != null) {
            // v1203: 可点行右侧补 ›。
            row.addView(chev());
            row.setOnClickListener(click);
        }
        row.setPadding(0, dp(4), 0, dp(4));
        return row;
    }

    private View hairLine() {
        View line = new View(this);
        line.setBackgroundColor(HAIR);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1);
        lp.topMargin = dp(9);
        lp.bottomMargin = dp(9);
        line.setLayoutParams(lp);
        return line;
    }

    private void pickPrimary() {
        // v1203: 主设备选择换底部弹窗 showPicker
        // ——当前主设备标「当前」badge 置顶 + ✓，
        // 其余按发现序跟后（选择行为不变：选
        // self = 本机作主、存空串）。
        final List<String[]> rows =
                LanSync.peersForUi(this);
        String prim = CfgShare.primaryDev(this);
        List<SettingsUi.PickItem> curItems =
                new ArrayList<>();
        List<SettingsUi.PickItem> restItems =
                new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            final String[] r = rows.get(i);
            final String mark = cell(r, 0);
            boolean self = "self".equals(mark);
            boolean isCur = self
                    ? (prim == null || prim.isEmpty()
                            || prim.equals(
                                    LanSync.myDevId(
                                            this)))
                    : mark.equals(prim);
            String sub = self ? "本机"
                    : ("1".equals(cell(r, 2))
                            ? "" : "离线");
            SettingsUi.PickItem item =
                    new SettingsUi.PickItem(
                            cell(r, 1), sub,
                            isCur ? "当前" : "", isCur,
                            new Runnable() {
                                @Override
                                public void run() {
                                    CfgShare.setPrimaryDev(
                                            LanSyncActivity
                                                    .this,
                                            "self".equals(mark)
                                                    ? "" : mark);
                                    rebuildDynamic();
                                }
                            });
            if (isCur) {
                curItems.add(item);
            } else {
                restItems.add(item);
            }
        }
        List<SettingsUi.PickItem> items =
                new ArrayList<>(curItems);
        items.addAll(restItems);
        List<SettingsUi.PickSection> secs =
                new ArrayList<>();
        secs.add(new SettingsUi.PickSection("", items));
        SettingsUi.showPicker(this, "选择主设备", null,
                secs, null, null);
    }

    private void editPassphrase() {
        // v1203: 口令换底部弹窗 showForm +
        // styledInput（密码型不变）。原「清除」
        // 中立钮 showForm 无对应位，改表单内一颗
        // 次钮保留清除功能（点后即清并刷新动态
        // 区，弹窗以「取消」关闭）；清空输入框
        // 点保存同样是清除（原行为）。
        final android.widget.EditText et =
                SettingsUi.styledInput(this,
                        "各台设备设同一串口令");
        et.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams etlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        etlp.topMargin = dp(8);
        content.addView(et, etlp);
        if (CfgShare.hasPassphrase(this)) {
            final TextView clear = SettingsUi.softBtn(
                    this, "清除口令");
            clear.setTextColor(SettingsUi.ROSE);
            clear.setBackground(SettingsUi.rounded(
                    SettingsUi.ROSE_BG, dp(999)));
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            clp.topMargin = dp(10);
            clear.setLayoutParams(clp);
            clear.setPadding(0, dp(10), 0, dp(10));
            clear.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            CfgShare.setPassphrase(
                                    LanSyncActivity.this,
                                    "");
                            et.setText("");
                            clear.setText("已清除");
                            clear.setEnabled(false);
                            rebuildDynamic();
                            android.widget.Toast.makeText(
                                    LanSyncActivity.this,
                                    "口令已清除",
                                    android.widget.Toast
                                            .LENGTH_SHORT)
                                    .show();
                        }
                    });
            content.addView(clear);
        }
        SettingsUi.showForm(this, "同步口令",
                "各台设备设同一串口令，读共享配置"
                        + "与数据服务都要过口令",
                content, "保存",
                new Runnable() {
                    @Override
                    public void run() {
                        CfgShare.setPassphrase(
                                LanSyncActivity.this,
                                et.getText().toString()
                                        .trim());
                        rebuildDynamic();
                    }
                });
    }

    private void buildShareSection() {
        try {
            TextView sec = new TextView(this);
            sec.setText("配置共享");
            // v1203: 节标签 14.5 粗。
            sec.setTextSize(14.5f);
            sec.setTextColor(INK);
            sec.setTypeface(android.graphics.Typeface
                    .DEFAULT_BOLD);
            sec.setPadding(dp(2), dp(14), 0, dp(6));
            dynamicBox.addView(sec);
            LinearLayout card = card();
            final boolean reader = CfgShare.isReader(
                    this);
            card.addView(actionRow("主设备",
                    reader ? "共享自："
                            + CfgShare.primaryLabel(this)
                            : "本机（自己作主设备）",
                    "点选一台已发现的设备作主设备；共享"
                            + "配置（天气源与钥匙）只存主"
                            + "设备一份",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            pickPrimary();
                        }
                    }));
            card.addView(hairLine());
            card.addView(actionRow("同步口令",
                    CfgShare.hasPassphrase(this)
                            ? "已设置" : "未设置",
                    "各台设同一串口令，读共享配置与数"
                            + "据服务都要过口令",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            editPassphrase();
                        }
                    }));
            // v1151/v1153: 本处原有「数据走主设备」
            // 拨动开关行（显形跟安全开关）。v1155:
            // wei 改定——开关行整行摘除，启停直接
            // 跟安全开关走：安全关（开放）+ 本机是
            // 从设备 = 委托启用，判定收口在
            // CfgShare.dataViaPrimary。上面的「主
            // 设备」选择行是选择不是开关、保留。
            dynamicBox.addView(card);
            TextView note = new TextView(this);
            note.setText("共享段在从设备上只读（要改在"
                    + "主设备上改）；主设备离线时，从设"
                    + "备用上次读到的共享配置继续工作。");
            note.setTextSize(12);
            note.setTextColor(SUB);
            note.setPadding(dp(2), dp(2), 0, 0);
            dynamicBox.addView(note);
        } catch (Throwable t) {
            FileLog.i("LanSync UI share fail: " + t);
        }
    }

    // ————— 边界说明 —————

    private void buildNoteCard(LinearLayout box) {
        TextView sec = new TextView(this);
        sec.setText("同步的边界");
        // v1203: 节标签 14.5 粗。
        sec.setTextSize(14.5f);
        sec.setTextColor(INK);
        sec.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        sec.setPadding(dp(2), dp(14), 0, dp(6));
        box.addView(sec);
        LinearLayout card = card();
        String[] lines = {
                "· 只走局域网，不经过任何服务器",
                "· 只同步普通通知，信息卡与音乐不同步",
                "· 同步来的通知只能看与清，不跨设备打开",
                "· 任一台上标已读、清除或收纳，其他台跟着变",
                "· 同步方向设为单向时，只按所选方向传播",
                "· 断网期间的动作会先记下，重连后自动补齐",
        };
        for (String s : lines) {
            TextView tv = new TextView(this);
            tv.setText(s);
            tv.setTextSize(12.5f);
            tv.setTextColor(SUB);
            tv.setPadding(0, dp(2), 0, dp(2));
            card.addView(tv);
        }
        box.addView(card);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        // v1203: 白卡 r20 无描边（预览定版）。
        card.setBackground(SettingsUi.cardBg(this));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        card.setLayoutParams(lp);
        return card;
    }

    // ————— 窗口 —————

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
}
