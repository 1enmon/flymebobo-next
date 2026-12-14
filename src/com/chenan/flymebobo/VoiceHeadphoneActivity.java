package com.chenan.flymebobo;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * flymebobo v1029 — 指定耳机选择页（wei 定版：
 * 语音播报「只在戴耳机时播报」的指定对象）。
 * v1203 设置页全统一：套 SettingsUi 共用件（页
 * 头、白卡 r20 无描边、发丝线、选中行浅底 +
 * 「已选」badge + ✓、「任何耳机」加「推荐」
 * badge、空态/权限提示入白卡），功能/键/默认
 * 值/行为一字不改。
 *
 * 名单 = 「任何耳机」一项 + 已配对的蓝牙音频设
 * 备（BluetoothClass 大类为 AUDIO_VIDEO 的才
 * 列：耳机/耳麦/音箱类都属之，靠名字区分）。
 * 选「任何耳机」= addr 存空，播报侧任一耳机
 * （含有线/USB）连着都算；选某副 = 存它的名字
 * + 地址（蓝牙 MAC），播报侧只有连上这一副才
 * 算数。落盘走音色同口径：flymebobo_features
 * 的 voiceHeadphoneAddr/voiceHeadphoneName 两
 * 键 commit → SettingsStore 备份 →
 * FEATURE_TOGGLE 广播（key=voiceHeadphone-
 * Device，带 addr/name extra），SystemUI 侧
 * VoiceAnnouncer 下一条判定即按新指定。
 *
 * Android 12+ 列配对设备与读设备名要
 * BLUETOOTH_CONNECT 运行时权限：进页没权限先
 * 申请一次；被拒/蓝牙没开时名单只剩「任何耳
 * 机」+ 一行说明，不崩不装哑。
 */
public class VoiceHeadphoneActivity extends Activity {

    // v1203: 令牌全走 SettingsUi（预览定版）。
    private static final int TEAL = SettingsUi.TEAL;
    private static final int INK = SettingsUi.INK;
    private static final int SUB = SettingsUi.SUB;
    private static final int PAGE_BG = SettingsUi.BG;
    private static final int REQ_BT_CONNECT = 1029;

    private ScrollView root;
    private LinearLayout box;
    private boolean enterPlayed;
    private String currentAddr = "";
    private final List<TextView> checkViews =
            new ArrayList<>();
    private final List<String> checkAddrs =
            new ArrayList<>();
    // v1203: 选中行浅底 + 「已选」badge 的行视图
    // 与 badge 视图（与 checkViews 同序）。
    private final List<View> rowViews = new ArrayList<>();
    private final List<TextView> nameViews =
            new ArrayList<>();
    private final List<TextView> selBadges =
            new ArrayList<>();

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        applyEdgeToEdge();
        getWindow().setBackgroundDrawable(
                new ColorDrawable(PAGE_BG));
        setTitle("指定耳机");
        currentAddr = readCurrentAddr();
        root = new ScrollView(this);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真，内容滚不进状态
        // 栏下；原 box 内边距滚上去即重叠）。
        root.setPadding(0, statusBarHeight(), 0, 0);
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                dp(14), dp(16),
                navigationBarHeight() + dp(20));
        root.addView(box);
        setContentView(root);
        buildHeader(box);
        buildList();
        playEnterAnimation();
        // Android 12+ 没蓝牙权限时申请一次，授权
        // 回来在 onRequestPermissionsResult 里重建
        // 名单。
        if (!hasBtPermission()) {
            try {
                requestPermissions(new String[]{
                        "android.permission.BLUETOOTH_CONNECT"},
                        REQ_BT_CONNECT);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req,
            String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms,
                results);
        if (req == REQ_BT_CONNECT) {
            buildList();
        }
    }

    private boolean hasBtPermission() {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        try {
            return checkSelfPermission(
                    "android.permission.BLUETOOTH_CONNECT")
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private String readCurrentAddr() {
        String a = getSharedPreferences(
                "flymebobo_features", MODE_PRIVATE)
                .getString("voiceHeadphoneAddr", "");
        return a == null ? "" : a;
    }

    // ————— 页头 —————

    private void buildHeader(LinearLayout box) {
        // v1203: SettingsUi 页头（36 白返回钮 +
        // 20 标题 + 12.5 副题）。
        box.addView(SettingsUi.header(this, "指定耳机",
                "选一副蓝牙耳机，只有连上它才播报"));
    }

    // ————— 名单 —————

    /** （重）建名单卡：先摘旧卡再按当前权限/蓝牙
     *  状态重建（授权回调里会再调一次）。 */
    private void buildList() {
        // 页头之后若已有旧名单卡，先清掉。
        while (box.getChildCount() > 1) {
            box.removeViewAt(1);
        }
        checkViews.clear();
        checkAddrs.clear();
        rowViews.clear();
        nameViews.clear();
        selBadges.clear();
        LinearLayout card = whiteCard();
        card.addView(buildRow("", "任何耳机",
                "有线 / 蓝牙 / USB 任一耳机连着都算"));
        List<String[]> devs = pairedAudioDevices();
        String hint = null;
        if (devs == null) {
            hint = "蓝牙不可用，只能用「任何耳机」";
        } else if (devs.isEmpty()) {
            hint = hasBtPermission()
                    ? "没有已配对的蓝牙音频设备"
                    : "需要蓝牙权限才能列出已配对的耳机，"
                            + "请在系统提示里允许";
        }
        for (String[] d : devs == null
                ? new ArrayList<String[]>() : devs) {
            card.addView(hairline());
            card.addView(buildRow(d[0], d[1], d[0]));
        }
        if (hint != null) {
            // v1203: 空态/权限提示入白卡（卡内发丝
            // 线下的一行副文，不再裸挂页底）。
            card.addView(hairline());
            TextView h = SettingsUi.tv(this, hint, 12.5f,
                    SUB, false);
            h.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.addView(h);
        }
        box.addView(card);
    }

    /** 已配对的蓝牙音频设备：返回 [地址, 名字]
     *  列表（按名字排序）；蓝牙不可用返回 null，
     *  没权限/没设备返回空表。 */
    private List<String[]> pairedAudioDevices() {
        try {
            BluetoothAdapter ad =
                    BluetoothAdapter.getDefaultAdapter();
            if (ad == null) {
                return null;
            }
            if (!hasBtPermission()) {
                return new ArrayList<>();
            }
            Set<BluetoothDevice> bonded =
                    ad.getBondedDevices();
            if (bonded == null) {
                return new ArrayList<>();
            }
            List<String[]> out = new ArrayList<>();
            for (BluetoothDevice d : bonded) {
                if (d == null) {
                    continue;
                }
                BluetoothClass cls = d.getBluetoothClass();
                if (cls != null && cls.getMajorDeviceClass()
                        != BluetoothClass.Device.Major
                                .AUDIO_VIDEO) {
                    continue;
                }
                String addr = d.getAddress();
                if (addr == null || addr.isEmpty()) {
                    continue;
                }
                String name = null;
                try {
                    name = d.getName();
                } catch (Throwable ignored) {
                }
                if (name == null || name.isEmpty()) {
                    name = addr;
                }
                out.add(new String[]{addr, name});
            }
            Collections.sort(out, new Comparator<String[]>() {
                @Override
                public int compare(String[] a, String[] b) {
                    return a[1].compareToIgnoreCase(b[1]);
                }
            });
            return out;
        } catch (Throwable t) {
            return new ArrayList<>();
        }
    }

    private View buildRow(final String addr,
            final String name, String subText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(13), dp(14), dp(13));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(15);
        nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        texts.addView(nm);
        if (subText != null && !subText.equals(name)) {
            TextView sb = new TextView(this);
            sb.setText(subText);
            sb.setTextSize(12.5f);
            sb.setTextColor(SUB);
            texts.addView(sb);
        }
        row.addView(texts);
        // v1203: 「任何耳机」常挂「推荐」badge。
        if (addr.isEmpty()) {
            TextView rec = SettingsUi.badge(this, "推荐");
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.rightMargin = dp(8);
            rec.setLayoutParams(rlp);
            row.addView(rec);
        }
        // v1203: 选中行「已选」badge（paintChecks
        // 随选中态显隐，与浅底 + ✓ 同步）。
        TextView sel = SettingsUi.badge(this, "已选");
        LinearLayout.LayoutParams selLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        selLp.rightMargin = dp(8);
        sel.setLayoutParams(selLp);
        row.addView(sel);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(16);
        check.setTextColor(TEAL);
        check.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(check);
        checkViews.add(check);
        checkAddrs.add(addr);
        rowViews.add(row);
        nameViews.add(nm);
        selBadges.add(sel);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectDevice(addr, name);
            }
        });
        paintRow(rowViews.size() - 1);
        return row;
    }

    /** v1203: 单行选中态——浅底（ICON_BG 内缩圆
     *  角，不顶卡边）+ 名深青绿 + 「已选」badge +
     *  ✓；未选全退。 */
    private void paintRow(int i) {
        boolean sel = checkAddrs.get(i).equals(currentAddr);
        rowViews.get(i).setBackground(sel
                ? new InsetDrawable(SettingsUi.rounded(
                        SettingsUi.ICON_BG, dp(14)),
                        dp(8), dp(4), dp(8), dp(4))
                : null);
        nameViews.get(i).setTextColor(
                sel ? SettingsUi.TEAL_D : INK);
        selBadges.get(i).setVisibility(
                sel ? View.VISIBLE : View.GONE);
        checkViews.get(i).setVisibility(
                sel ? View.VISIBLE : View.INVISIBLE);
    }

    private void paintChecks() {
        for (int i = 0; i < checkViews.size(); i++) {
            paintRow(i);
        }
    }

    /** 选中落盘 + 广播（音色同口径）：两键
     *  commit → SettingsStore 备份 →
     *  FEATURE_TOGGLE 带 addr/name extra；
     *  选完即返回设置页。 */
    private void selectDevice(String addr, String name) {
        currentAddr = addr;
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putString("voiceHeadphoneAddr", addr)
                .putString("voiceHeadphoneName",
                        addr.isEmpty() ? "" : name)
                .commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voiceHeadphoneDevice");
        i.putExtra("enabled", true);
        i.putExtra("addr", addr);
        i.putExtra("name", addr.isEmpty() ? "" : name);
        sendBroadcast(i);
        paintChecks();
        FileLog.i("Voice headphone pick -> "
                + (addr.isEmpty() ? "any"
                        : name + " (" + addr + ")"));
        finish();
    }

    // ————— 通用小件（音色页同款） —————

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
        View h = SettingsUi.hairline(this);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1);
        lp.leftMargin = dp(14);
        lp.rightMargin = dp(14);
        h.setLayoutParams(lp);
        return h;
    }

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
