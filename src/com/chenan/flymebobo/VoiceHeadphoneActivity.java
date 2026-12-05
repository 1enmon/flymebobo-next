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
import android.graphics.drawable.GradientDrawable;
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
 * 语音播报「只在戴耳机时播报」的指定对象）。按
 * App 自家设计语言做整页（与音色选择页同套视
 * 觉：浅蓝灰底 #EDF2F8、白卡大圆角、青绿
 * #0D9F8A 点缀、沉浸口径）。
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

    private static final int TEAL = Color.rgb(13, 159, 138);
    private static final int INK = Color.rgb(15, 23, 42);
    private static final int SUB = Color.rgb(100, 116, 139);
    private static final int HAIR = Color.rgb(226, 232, 240);
    private static final int PAGE_BG = Color.rgb(237, 242, 248);
    private static final int REQ_BT_CONNECT = 1029;

    private ScrollView root;
    private LinearLayout box;
    private boolean enterPlayed;
    private String currentAddr = "";
    private final List<TextView> checkViews =
            new ArrayList<>();
    private final List<String> checkAddrs =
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
        root.setBackgroundColor(PAGE_BG);
        root.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),
                statusBarHeight() + dp(14), dp(16),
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
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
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
        title.setText("指定耳机");
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT,
                Typeface.BOLD);
        texts.addView(title);
        TextView sub = new TextView(this);
        sub.setText("选一副蓝牙耳机，只有连上它才播报");
        sub.setTextSize(12.5f);
        sub.setTextColor(SUB);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        sub.setLayoutParams(slp);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(row);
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
        box.addView(card);
        if (hint != null) {
            TextView h = new TextView(this);
            h.setText(hint);
            h.setTextSize(12);
            h.setTextColor(SUB);
            LinearLayout.LayoutParams hlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = dp(10);
            hlp.leftMargin = dp(4);
            h.setLayoutParams(hlp);
            box.addView(h);
        }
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
        nm.setTextColor(INK);
        texts.addView(nm);
        if (subText != null && !subText.equals(name)) {
            TextView sb = new TextView(this);
            sb.setText(subText);
            sb.setTextSize(12);
            sb.setTextColor(SUB);
            texts.addView(sb);
        }
        row.addView(texts);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(16);
        check.setTextColor(TEAL);
        check.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        check.setVisibility(addr.equals(currentAddr)
                ? View.VISIBLE : View.INVISIBLE);
        row.addView(check);
        checkViews.add(check);
        checkAddrs.add(addr);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectDevice(addr, name);
            }
        });
        return row;
    }

    private void paintChecks() {
        for (int i = 0; i < checkViews.size(); i++) {
            checkViews.get(i).setVisibility(
                    checkAddrs.get(i).equals(currentAddr)
                            ? View.VISIBLE
                            : View.INVISIBLE);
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
