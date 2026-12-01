package com.chenan.flymebobo;

import android.content.Context;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.InputChannel;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.MotionEvent;

import java.lang.reflect.Method;

/**
 * v915: 细边形态栈空呼出带的穿透实现（wei
 * 2026-12-02 定）——呼出带不再用吃触摸的实体窗
 * 口，改系统级手势监听（InputManager.monitor-
 * GestureInput，与 v816 LandGestureMonitor 同
 * 路，本类只管呼出带一条、横竖屏同口径）：监听
 * 只在旁边看，DOWN 落在判定区内才进入观察；轨
 * 迹满足呼出形状（向内滑过 18dp 即触发，不限
 * 纵向偏移——wei 2026-12-02 01:14 定，跟系统返
 * 回手势同口径，纵向随便偏）才 pilfer 截下手势
 * 并呼出面板；其余点按滑动全程
 * 不 pilfer、原样漏给下面的应用，监听不消费无
 * 关手势。判定在 MOVE 流上做——监听看的是完整
 * 事件流，不存在实体窗口「MOVE 被系统吃掉」的
 * 饥饿问题，故不设 UP 兜底判定（实体带的 v676
 * 兜底是窗口投递问题，监听口径不需要）。注册任
 * 一步失败整体回退（宿主回落实体带窗口，与小签
 * 形态同路），不影响其他功能。
 */
final class BandSwipeMonitor {

    /** 宿主（BubbleWindow）提供的状态与动作出口。
     * bandRect 在监听线程被调用，只返回主线程算好
     * 的快照；summon 在宿主内部 post 回主线程。 */
    interface Host {
        /** 带已武装（栈空该呼）且面板没开。 */
        boolean gateOpen();

        /** 判定区屏幕矩形 {l,t,r,b}；没武装时 null。 */
        int[] bandRect();

        /** 判定区是否贴右边缘（决定向内方向）。 */
        boolean bandRight();

        /** 横划呼出成立：宿主走既有呼出路径。 */
        void summonFromBand();

        int dp(int v);
    }

    private static final int IDLE = 0;
    private static final int WATCH = 1;
    private static final int DONE = 2;
    private static final int PASS = 3;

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
    private boolean watchRight;

    BandSwipeMonitor(Host host) {
        this.host = host;
    }

    boolean isOk() {
        return ok;
    }

    /** 注册监听；成功返回 true，任何一步失败记
     * unavailable、清理干净并返回 false（宿主据此
     * 回落实体带窗口）。 */
    boolean start(Context app) {
        try {
            thread = new HandlerThread("flymebobo-bandmon");
            thread.start();
            Object im = app.getSystemService(
                    Context.INPUT_SERVICE);
            if (im == null) {
                throw new IllegalStateException("no input svc");
            }
            Method mgi = lookup(im.getClass(),
                    "monitorGestureInput",
                    String.class, int.class);
            Object mon = mgi.invoke(im, "flymebobo-band", 0);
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
            FileLog.i("Light band monitor on");
            return true;
        } catch (Throwable t) {
            FileLog.i("Light band monitor unavailable " + t);
            cleanupQuietly();
            ok = false;
            return false;
        }
    }

    /** 注销（常态不调——注册后常驻，靠 gate 自守
     * 卫；留作整体回退/调试出口）。 */
    void stop() {
        boolean was = ok;
        ok = false;
        cleanupQuietly();
        if (was) {
            FileLog.i("Light band monitor off");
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
            FileLog.i("Light band pilfer failed " + t);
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
            case MotionEvent.ACTION_POINTER_DOWN:
                if (state == WATCH) {
                    // 第二指落下：不猜了，整串放行。
                    state = PASS;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                state = IDLE;
                break;
            default:
                break;
        }
    }

    private void onDown(MotionEvent e) {
        state = IDLE;
        if (!host.gateOpen()) {
            return;
        }
        int[] band = host.bandRect();
        if (band == null) {
            return;
        }
        float x = e.getRawX();
        float y = e.getRawY();
        if (!inside(band, x, y)) {
            return;
        }
        downX = x;
        downY = y;
        watchRight = host.bandRight();
        state = WATCH;
    }

    private void onMove(MotionEvent e) {
        if (state != WATCH) {
            return;
        }
        float dx = e.getRawX() - downX;
        float inward = watchRight ? -dx : dx;
        // wei 定（2026-12-02 01:14）：只看向内横移
        // 过 18dp，不设纵向偏移限制（跟系统返回手
        // 势同口径）；不成立就继续观察到手势结束
        // （全程不 pilfer，下面的应用照常收到整
        // 串——判定区不是死区）。
        if (inward > host.dp(18)) {
            if (!host.gateOpen() || !pilfer()) {
                state = PASS;
                return;
            }
            FileLog.i("Light band pilfer summon");
            state = DONE;
            host.summonFromBand();
        }
    }

    private static boolean inside(int[] r, float x, float y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }
}
