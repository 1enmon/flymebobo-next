package com.chenan.flymebobo;

import android.content.Context;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.InputChannel;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.MotionEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * v816: 横屏手势监听（wei 2026-11-30 拍板试一版）——
 * 横屏全屏视频里从左边缘起手的竖划调亮度，会被呼吸
 * 灯细条窗口（贴左上、12dp 宽 × 约 120dp 高）吃掉
 * DOWN、整串手势到不了视频应用。改法：横屏时呼吸灯
 * 窗口与呼出带都改 FLAG_NOT_TOUCHABLE 只显示，手势
 * 改走系统级手势监听（InputManager.monitorGesture-
 * Input，本代码跑在 SystemUI 进程内、反射接入）：动
 * 作先原样给应用，我们在旁边看——
 * · DOWN 落在药丸上：立刻 pilfer，整串回灌呼吸灯根
 *   的触摸监听，药丸点按/外划消掉与今天逐字一致；
 * · DOWN 落在细条/呼出带上：先观察（WATCH），向内
 *   横划够格才 pilfer——细条回灌根监听走既有横划呼
 *   出判定，呼出带直接走既有呼出路径；先竖划够格就
 *   整串放行（PASS），亮度/音量原生不受影响；
 * · 细条上的普通点按什么都不做（点细条本来就是设计
 *   内的无操作，v687/v702）。
 * 竖屏永不 pilfer（宿主 gate 里带横屏判定）。任何一
 * 步反射/注册失败都记一行 unavailable 并整体回退到
 * 现状（窗口保持可触），不影响其他功能。
 */
final class LandGestureMonitor {

    /** 宿主（BubbleWindow）提供的状态与动作出口。
     * rect 类回调在监听线程被调用，只读视图位置/尺
     * 寸；forward/summon 在宿主内部 post 回主线程。 */
    interface Host {
        /** 横屏 && 轻气泡开 && 面板没开 && （呼吸灯
         * 窗口或呼出带至少一个在场）。 */
        boolean gateOpen();

        /** 药丸列的屏幕矩形 {l,t,r,b}；没有药丸在显
         * 示时返回 null。 */
        int[] pillRect();

        /** 呼吸灯窗口的屏幕矩形；窗口没挂时 null。 */
        int[] stripRect();

        /** 呼出带的屏幕矩形；带没挂时 null。 */
        int[] bandRect();

        /** 呼出带是否贴在右边缘（决定向内方向）。 */
        boolean bandRight();

        /** 把一份事件拷贝转交宿主回灌呼吸灯根（所有
         * 权移交，宿主负责 recycle）。 */
        void forwardToDot(MotionEvent copy);

        /** 呼出带横划成立：宿主走既有呼出路径。 */
        void summonFromBand();

        int dp(int v);
    }

    private static final int IDLE = 0;
    private static final int WATCH_STRIP = 1;
    private static final int WATCH_BAND = 2;
    private static final int FORWARD = 3;
    private static final int PASS = 4;
    private static final int BAND_DONE = 5;
    private static final int BUFFER_CAP = 64;

    private final Host host;
    private HandlerThread thread;
    private Receiver receiver;
    private Object monitorObj;
    private Method pilferMethod;
    private volatile boolean ok;

    // 以下状态只在监听线程碰。
    private int state = IDLE;
    private float downX;
    private float downY;
    private boolean watchBandRight;
    private final ArrayList<MotionEvent> buffer =
            new ArrayList<>();

    LandGestureMonitor(Host host) {
        this.host = host;
    }

    boolean isOk() {
        return ok;
    }

    /** 注册监听；成功返回 true 并记 on，任何一步失
     * 败记 unavailable、清理干净并返回 false（宿主
     * 据此不给窗口加 NOT_TOUCHABLE，行为回退现状）。 */
    boolean start(Context app) {
        try {
            thread = new HandlerThread("flymebobo-landmon");
            thread.start();
            Object im = app.getSystemService(
                    Context.INPUT_SERVICE);
            if (im == null) {
                throw new IllegalStateException("no input svc");
            }
            Method mgi = lookup(im.getClass(),
                    "monitorGestureInput",
                    String.class, int.class);
            Object mon = mgi.invoke(im, "flymebobo-land", 0);
            if (mon == null) {
                throw new IllegalStateException(
                        "monitorGestureInput null");
            }
            Method gic = lookup(mon.getClass(),
                    "getInputChannel");
            Object chObj = gic.invoke(mon);
            if (!(chObj instanceof InputChannel)) {
                throw new IllegalStateException(
                        "no input channel");
            }
            pilferMethod = lookup(mon.getClass(),
                    "pilferPointers");
            monitorObj = mon;
            receiver = new Receiver((InputChannel) chObj,
                    thread.getLooper());
            ok = true;
            FileLog.i("Light land monitor on");
            return true;
        } catch (Throwable t) {
            FileLog.i("Light land monitor unavailable " + t);
            cleanupQuietly();
            ok = false;
            return false;
        }
    }

    /** 注销（常态不调——注册后常驻，靠 gate 自守卫；
     * 留作整体回退/调试出口）。 */
    void stop() {
        boolean was = ok;
        ok = false;
        cleanupQuietly();
        if (was) {
            FileLog.i("Light land monitor off");
        }
    }

    private void cleanupQuietly() {
        try {
            if (receiver != null) {
                receiver.dispose();
            }
        } catch (Throwable ignored) {
        }
        receiver = null;
        try {
            if (monitorObj != null) {
                lookup(monitorObj.getClass(), "dispose")
                        .invoke(monitorObj);
            }
        } catch (Throwable ignored) {
        }
        monitorObj = null;
        pilferMethod = null;
        try {
            if (thread != null) {
                thread.quitSafely();
            }
        } catch (Throwable ignored) {
        }
        thread = null;
    }

    private static Method lookup(Class<?> cls, String name,
            Class<?>... params) throws Exception {
        try {
            return cls.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            Method m = cls.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        }
    }

    private boolean pilfer() {
        try {
            pilferMethod.invoke(monitorObj);
            return true;
        } catch (Throwable t) {
            FileLog.i("Light land pilfer failed " + t);
            return false;
        }
    }

    private final class Receiver extends InputEventReceiver {
        Receiver(InputChannel channel, Looper looper) {
            super(channel, looper);
        }

        @Override
        public void onInputEvent(InputEvent event) {
            try {
                if (event instanceof MotionEvent) {
                    handleMotion((MotionEvent) event);
                }
            } catch (Throwable ignored) {
            } finally {
                finishInputEvent(event, false);
            }
        }
    }

    // ---------------- 状态机（监听线程） ----------------

    private void handleMotion(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onDown(e);
                break;
            case MotionEvent.ACTION_MOVE:
                onMove(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (state == FORWARD) {
                    host.forwardToDot(MotionEvent.obtain(e));
                }
                resetStream();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (state == WATCH_STRIP
                        || state == WATCH_BAND) {
                    // 第二指落下：不猜了，整串放行。
                    resetStream();
                    state = PASS;
                } else if (state == FORWARD) {
                    host.forwardToDot(MotionEvent.obtain(e));
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (state == FORWARD) {
                    host.forwardToDot(MotionEvent.obtain(e));
                }
                break;
            default:
                break;
        }
    }

    private void onDown(MotionEvent e) {
        resetStream();
        if (!host.gateOpen()) {
            state = IDLE;
            return;
        }
        float x = e.getRawX();
        float y = e.getRawY();
        downX = x;
        downY = y;
        int[] pill = host.pillRect();
        if (pill != null && inside(pill, x, y)) {
            // 药丸在场：立刻抢下整串回灌，药丸的点按/
            // 横划消掉走根监听的既有判定，分毫不差。
            if (host.gateOpen() && pilfer()) {
                FileLog.i("Light land pilfer pill");
                state = FORWARD;
                host.forwardToDot(MotionEvent.obtain(e));
            } else {
                state = IDLE;
            }
            return;
        }
        int[] strip = host.stripRect();
        if (strip != null && inside(strip, x, y)) {
            state = WATCH_STRIP;
            buffer.add(MotionEvent.obtain(e));
            return;
        }
        int[] band = host.bandRect();
        if (band != null && inside(band, x, y)) {
            state = WATCH_BAND;
            watchBandRight = host.bandRight();
            buffer.add(MotionEvent.obtain(e));
            return;
        }
        state = IDLE;
    }

    private void onMove(MotionEvent e) {
        if (state == FORWARD) {
            host.forwardToDot(MotionEvent.obtain(e));
            return;
        }
        if (state != WATCH_STRIP && state != WATCH_BAND) {
            return;
        }
        if (buffer.size() >= BUFFER_CAP) {
            // 观察太久没结论：放行，别攒内存。
            resetStream();
            state = PASS;
            return;
        }
        buffer.add(MotionEvent.obtain(e));
        float dxRaw = e.getRawX() - downX;
        float dyRaw = e.getRawY() - downY;
        float inward = (state == WATCH_BAND && watchBandRight)
                ? -dxRaw : dxRaw;
        int slop = host.dp(24);
        if (inward > slop && inward > 2f * Math.abs(dyRaw)) {
            if (!host.gateOpen() || !pilfer()) {
                resetStream();
                state = PASS;
                return;
            }
            if (state == WATCH_STRIP) {
                FileLog.i("Light land pilfer strip dx="
                        + Math.round(inward));
                state = FORWARD;
                flushBufferToDot();
            } else {
                FileLog.i("Light land pilfer band");
                state = BAND_DONE;
                clearBuffer();
                host.summonFromBand();
            }
            return;
        }
        if (Math.abs(dyRaw) > slop
                && Math.abs(dyRaw) > 2f * Math.abs(dxRaw)) {
            // 先竖划够格：整串放行，亮度/音量原生处理。
            FileLog.i("Light land pass vertical");
            resetStream();
            state = PASS;
        }
    }

    private void flushBufferToDot() {
        for (MotionEvent c : buffer) {
            host.forwardToDot(c);
        }
        buffer.clear();
    }

    private void clearBuffer() {
        for (MotionEvent c : buffer) {
            try {
                c.recycle();
            } catch (Throwable ignored) {
            }
        }
        buffer.clear();
    }

    private void resetStream() {
        clearBuffer();
        state = IDLE;
    }

    private static boolean inside(int[] r, float x, float y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }
}
